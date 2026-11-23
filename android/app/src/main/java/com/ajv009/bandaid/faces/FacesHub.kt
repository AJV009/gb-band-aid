package com.ajv009.bandaid.faces

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the store lookup found for one band face; [face] is null while unknown, [preview] while not downloaded. */
data class FaceInfo(val face: ZeppFace?, val preview: File?)

/** How far the link to Gadgetbridge got: [OK] once a face list arrived, [NO_ANSWER] when a command got no reply in time. */
enum class LinkState { UNKNOWN, OK, NEEDS_ADDRESS, NO_GADGETBRIDGE, NOT_ALLOWED, NO_ANSWER }

/**
 * State of the Faces tab: the band's face list from Gadgetbridge plus names and previews looked up on Zepp Explorer.
 * Gadgetbridge sends up to three lists per command, so lists are taken after a [debounceMs] pause and one worker looks up
 * the ids no cache knows, one at a time, never twice. A rate limit keeps what is cached and leaves [message] up while it lasts.
 */
class FacesHub(
    private val commands: FaceCommands,
    private val client: ZeppClient,
    private val images: ImageLoader,
    private val cache: FaceCache,
    private val scope: CoroutineScope,
    private val answerTimeoutMs: Long = 8_000,
    private val debounceMs: Long = 500,
    private val deleteCheckMs: Long = 2_500,
    private val guardMs: Long = 3_000,
) {
    private val listingFlow = MutableStateFlow<FaceListing?>(null)
    private val infoFlow = MutableStateFlow<Map<Int, FaceInfo>>(emptyMap())
    private val messageFlow = MutableStateFlow<String?>(null)
    private val refreshingFlow = MutableStateFlow(false)
    private val linkFlow = MutableStateFlow(LinkState.UNKNOWN)
    private val switchingFlow = MutableStateFlow<Int?>(null)
    private val pending = LinkedHashSet<Int>()
    private var worker: Job? = null
    private var debounce: Job? = null
    private var timeout: Job? = null
    private var deleteCheck: Job? = null
    private var deleting: Int? = null
    private val deletingFlow = MutableStateFlow<Int?>(null)
    private var previous: Int? = cache.previousCurrent()
    private var plan: Plan? = null // deleting the face on screen: switch first, then delete
    private var net: Plan? = null // a delete was sent; the safety net has not looked at the answer yet
    private var guardFallback: Int? = null
    private var guardJob: Job? = null

    private class Plan(val id: Int, val fallback: Int)

    /** The band's faces, or null before Gadgetbridge answered. */
    val listing: StateFlow<FaceListing?> = listingFlow

    /** Store data per band face id (built-ins are not in here). */
    val infos: StateFlow<Map<Int, FaceInfo>> = infoFlow

    /** A line to show above the grid (rate limit, offline, failed delete), or null. */
    val message: StateFlow<String?> = messageFlow

    /** True from a refresh request until the answer (or a timeout). */
    val refreshing: StateFlow<Boolean> = refreshingFlow

    /** The link to Gadgetbridge, for the empty states. */
    val link: StateFlow<LinkState> = linkFlow

    /** The face id asked for but not yet confirmed by Gadgetbridge, or null. */
    val switching: StateFlow<Int?> = switchingFlow

    /** The face id being deleted right now (switching away first, or waiting for the band), or null. */
    val deletingId: StateFlow<Int?> = deletingFlow

    /** The face the band would switch to before [id] is deleted (null if there is none). */
    fun fallbackFor(id: Int): Int? = DeletePlan.choose(listingFlow.value, id, previous)

    /** Asks Gadgetbridge for the face list. */
    fun request() { if (gate(commands.request())) { refreshingFlow.value = true; armTimeout() } }

    /** Asks the band to switch to face [id]; the outline moves only when Gadgetbridge reports the new current face. */
    fun set(id: Int) { if (gate(commands.set(id))) { switchingFlow.value = id; armTimeout() } }

    /**
     * Deletes face [id] from the band. The face on screen is never deleted directly: the band first switches to [fallbackFor] and is
     * deleted from only once Gadgetbridge reports that face as current (else nothing is deleted and [message] says so).
     */
    fun delete(id: Int) {
        if (BuiltinFaces.isBuiltin(id)) return
        if (listingFlow.value?.currentId != id) return sendDelete(id, fallbackFor(id))
        val fb = fallbackFor(id) ?: run { messageFlow.value = NO_FALLBACK; return }
        if (gate(commands.set(fb))) { plan = Plan(id, fb); switchingFlow.value = fb; deletingFlow.value = id; armTimeout() }
    }

    private fun sendDelete(id: Int, fallback: Int?) {
        if (!gate(commands.delete(id))) return
        deleting = id; deletingFlow.value = id; net = Plan(id, fallback ?: -1); armTimeout()
    }

    private fun advance(l: FaceListing) {
        plan?.let { p ->
            if (l.currentId == p.fallback) {
                plan = null; guardFallback = p.fallback
                guardJob?.cancel()
                guardJob = scope.launch { delay(guardMs); guardFallback = null; commands.request() }
                sendDelete(p.id, p.fallback)
            } else { switchingFlow.value = p.fallback; armTimeout() }
        }
        net?.let { n ->
            if (l.faces.any { it.id == n.id }) return
            net = null
            // The band may report the deleted face or a missing one as current (and show nothing): put it on a real face
            if (n.fallback != -1 && l.reported != -1 && l.faces.none { it.id == l.reported }) commands.set(n.fallback)
        }
    }

    /** Takes a face list from Gadgetbridge and, after a short pause for the rest of the burst, looks up what is missing. */
    fun onListing(received: FaceListing) {
        val old = listingFlow.value
        // A partial list may not carry the current face yet; keep the last known one while the ids match
        val l = if (received.currentId == -1 && old != null && old.currentId in received.faces.map { it.id })
            received.copy(faces = received.faces.map { it.copy(current = it.id == old.currentId) }) else received
        if (old != null && old.currentId != -1 && received.currentId != -1 && received.currentId != old.currentId) {
            previous = old.currentId; cache.putPreviousCurrent(old.currentId)
        }
        // Right after deleting the face on screen the band's own "current" can't be trusted; only our fallback counts
        val g = guardFallback
        listingFlow.value = if (g != null && l.currentId != g) l.copy(faces = l.faces.map { it.copy(current = false) }) else l
        timeout?.cancel()
        refreshingFlow.value = false
        switchingFlow.value = null
        linkFlow.value = LinkState.OK
        if (!client.blocked) messageFlow.value = null
        deleting?.let { id -> deleteCheck?.cancel(); deleteCheck = scope.launch { delay(deleteCheckMs); checkDeleted(id) } }
        debounce?.cancel()
        debounce = scope.launch { delay(debounceMs); enqueue(listingFlow.value ?: l) }
        advance(l)
    }

    private fun checkDeleted(id: Int) {
        deleting = null; deletingFlow.value = null
        if (listingFlow.value?.faces?.any { it.id == id } == true) messageFlow.value = DELETE_FAILED
    }

    private fun gate(result: Sent): Boolean {
        linkFlow.value = when (result) {
            Sent.SENT -> return true
            Sent.NEEDS_ADDRESS -> LinkState.NEEDS_ADDRESS
            Sent.NO_GADGETBRIDGE -> LinkState.NO_GADGETBRIDGE
            Sent.NOT_ALLOWED -> LinkState.NOT_ALLOWED
        }
        refreshingFlow.value = false
        return false
    }

    private fun armTimeout() {
        timeout?.cancel()
        timeout = scope.launch {
            delay(answerTimeoutMs)
            refreshingFlow.value = false
            switchingFlow.value = null
            deleting = null; deletingFlow.value = null; net = null
            if (plan != null) { plan = null; messageFlow.value = SWITCH_FAILED } else linkFlow.value = LinkState.NO_ANSWER
        }
    }

    @Synchronized
    private fun enqueue(l: FaceListing) {
        for (f in l.faces) if (!BuiltinFaces.isBuiltin(f.id) && infoFlow.value[f.id]?.preview == null && !cache.isNotFound(f.id)) pending += f.id
        if (worker?.isActive != true && pending.isNotEmpty()) worker = scope.launch { drain() }
    }

    @Synchronized
    private fun next(): Int? = pending.firstOrNull()?.also { pending.remove(it) }

    private suspend fun drain() {
        try {
            while (true) resolve(next() ?: return)
        } catch (e: RateLimitedException) {
            messageFlow.value = RATE_LIMITED; clearPending()
        } catch (e: IOException) {
            messageFlow.value = OFFLINE; clearPending()
        }
    }

    @Synchronized
    private fun clearPending() = pending.clear()

    private suspend fun resolve(id: Int) {
        val have = infoFlow.value[id]
        if (have?.preview != null) return
        val face = have?.face ?: cache.lookup(id) ?: fetchLookup(id) ?: return
        publish(id, FaceInfo(face, cache.preview(face.releaseId)))
        preview(face, forBand = true)?.let { publish(id, FaceInfo(face, it)) }
    }

    private suspend fun fetchLookup(id: Int): ZeppFace? {
        if (cache.isNotFound(id)) return null
        val face = client.lookup(id)
        if (face == null) cache.putNotFound(id) else cache.putLookup(id, face)
        return face
    }

    private fun publish(id: Int, info: FaceInfo) = infoFlow.update { it + (id to info) }

    private class Download(val job: Deferred<File?>, var waiters: Int = 0)

    private val downloads = HashMap<Int, Download>()
    private val epochFlow = MutableStateFlow(0)
    private var retry: Job? = null

    /** Counts up each time an image back-off has ended; tiles that lack a preview key on it to try again. */
    val imageEpoch: StateFlow<Int> = epochFlow

    /**
     * The preview of [face] from the cache or the store; null when it cannot be had. A failed download is not repeated for an
     * hour. [forBand] keeps the file with the app's data (faces on the band), else in the cache folder (browsing).
     * Callers asking for the same release share one download; it is dropped when the last of them is cancelled (tile scrolled away).
     */
    suspend fun preview(face: ZeppFace, forBand: Boolean = false): File? {
        cache.preview(face.releaseId)?.let { return it }
        val d = synchronized(downloads) {
            downloads.getOrPut(face.releaseId) { Download(scope.async(start = CoroutineStart.LAZY) { download(face, forBand) }) }.also { it.waiters++ }
        }
        d.job.start()
        try {
            return d.job.await()
        } finally {
            synchronized(downloads) {
                if (--d.waiters == 0) { if (!d.job.isCompleted) d.job.cancel(); downloads.remove(face.releaseId, d) }
            }
        }
    }

    private suspend fun download(face: ZeppFace, forBand: Boolean): File? {
        cache.preview(face.releaseId)?.let { return it }
        if (cache.previewFailed(face.releaseId)) return null
        return try {
            cache.putPreview(face.releaseId, images.fetch(face), forBand)
        } catch (e: RateLimitedException) {
            messageFlow.value = RATE_LIMITED; scheduleRetry(); null
        } catch (e: IOException) {
            cache.putPreviewFailed(face.releaseId); null
        }
    }

    /** When the image back-off ends: bump [imageEpoch], clear the rate-limit message and look up what is still missing. */
    private fun scheduleRetry() {
        if (retry?.isActive == true) return
        retry = scope.launch {
            delay(images.remainingMs + 100)
            if (messageFlow.value == RATE_LIMITED && !client.blocked) messageFlow.value = null
            epochFlow.update { it + 1 }
            listingFlow.value?.let { enqueue(it) }
        }
    }

    /** Full detail of [face] for the install screen, or [face] itself when the store cannot be reached. */
    suspend fun detail(face: ZeppFace): ZeppFace = try {
        client.info(face)
    } catch (e: RateLimitedException) {
        messageFlow.value = RATE_LIMITED; face
    } catch (e: IOException) {
        face
    }

    companion object {
        const val RATE_LIMITED = "Too many lookups, try again in a few minutes"
        const val OFFLINE = "Could not reach Zepp Explorer"
        const val SWITCH_FAILED = "The band didn't switch faces, so nothing was deleted."
        const val NO_FALLBACK = "There is no other face to switch to."
        const val DELETE_FAILED = "Gadgetbridge didn't delete it. Turn on App management (experimental) in Gadgetbridge's device settings."
    }
}
