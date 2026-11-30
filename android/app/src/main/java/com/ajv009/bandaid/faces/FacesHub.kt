package com.ajv009.bandaid.faces

import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** How far the link to Gadgetbridge got: [OK] once a face list arrived, [NO_ANSWER] when a command got no reply in time. */
enum class LinkState { UNKNOWN, OK, NEEDS_ADDRESS, NO_GADGETBRIDGE, NOT_ALLOWED, NO_ANSWER }

/**
 * State of the Faces tab: the band's face list from Gadgetbridge plus names and previews ([FacePreviews]).
 *
 * Everything that changes state (commands from the UI, lists from Gadgetbridge, timers) runs under one lock, and timers check that
 * the operation they were set for is still the current one. Only one operation (switch, or delete) is pending at a time: while one is,
 * [busy] is true, further switches are ignored and deletes refused. The face on screen is never deleted directly: the band first
 * switches to a fallback and is deleted from only after Gadgetbridge reports that face as current.
 */
class FacesHub(
    private val commands: FaceCommands,
    private val client: ZeppClient,
    images: ImageLoader,
    cache: FaceCache,
    private val scope: CoroutineScope,
    private val answerTimeoutMs: Long = 8_000,
    private val debounceMs: Long = 500,
    private val deleteCheckMs: Long = 2_500,
    private val guardMs: Long = 3_000,
) {
    private enum class Stage { SWITCH, PLAN, DELETE_SENT }

    /**
     * The pending operation: [id] is the face to switch to (SWITCH) or to delete; [fallback] is -1 when unknown. For DELETE_SENT,
     * [listed] turns true once a list still holding [id] arrived, and [hinted] once "still deleting" is shown.
     */
    private class Op(val stage: Stage, val id: Int, val fallback: Int) { var listed = false; var hinted = false }

    private val lock = Any()
    private val listingFlow = MutableStateFlow<FaceListing?>(null)
    private val messageFlow = MutableStateFlow<String?>(null)
    private val refreshingFlow = MutableStateFlow(false)
    private val linkFlow = MutableStateFlow(LinkState.UNKNOWN)
    private val switchingFlow = MutableStateFlow<Int?>(null)
    private val deletingFlow = MutableStateFlow<Int?>(null)
    private val busyFlow = MutableStateFlow(false)
    private var op: Op? = null
    private var previous: Int? = cache.previousCurrent()
    private var guardFallback: Int? = null
    private var guardGen = 0
    private var refreshGen = 0
    private var opTimer: Job? = null
    private var deleteCheck: Job? = null
    private var debounce: Job? = null

    private val previews = FacePreviews(client, images, cache, scope, { listingFlow.value }, { messageFlow.value = it }) {
        if (messageFlow.value == RATE_LIMITED && !client.blocked) messageFlow.value = null
    }

    /** The band's faces, or null before Gadgetbridge answered. */
    val listing: StateFlow<FaceListing?> = listingFlow

    /** Store data per band face id (built-ins are not in here). */
    val infos: StateFlow<Map<Int, FaceInfo>> = previews.infos

    /** Counts up each time an image back-off has ended; tiles that lack a preview key on it to try again. */
    val imageEpoch: StateFlow<Int> = previews.imageEpoch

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

    /** True while a switch or delete waits for the band; then new switches are ignored and deletes refused. */
    val busy: StateFlow<Boolean> = busyFlow

    /** The face the band would switch to before [id] is deleted (null if there is none). */
    fun fallbackFor(id: Int): Int? = synchronized(lock) { DeletePlan.choose(listingFlow.value, id, previous) }

    /** The preview of [face] (see [FacePreviews.preview]). */
    suspend fun preview(face: ZeppFace, forBand: Boolean = false): File? = previews.preview(face, forBand)

    /** Full detail of [face] for the install screen (see [FacePreviews.detail]). */
    suspend fun detail(face: ZeppFace): ZeppFace = previews.detail(face)

    /** Asks Gadgetbridge for the face list. */
    fun request() {
        synchronized(lock) {
            if (!gate(commands.request())) return
            refreshingFlow.value = true
            val g = ++refreshGen
            scope.launch {
                delay(answerTimeoutMs)
                synchronized(lock) { if (g == refreshGen) { refreshingFlow.value = false; linkFlow.value = LinkState.NO_ANSWER } }
            }
        }
    }

    /** Asks the band to switch to face [id]; the outline moves only when Gadgetbridge reports it. Ignored while [busy]. */
    fun set(id: Int) {
        synchronized(lock) { if (op == null && gate(commands.set(id))) begin(Op(Stage.SWITCH, id, -1)) }
    }

    /**
     * Deletes face [id] from the band, using [fallback] (what the confirm dialog named) as the face to show meanwhile. Refused while
     * [busy], and while the band's current face is unknown or just changed ([message] says to wait; a fresh list is requested).
     */
    fun delete(id: Int, fallback: Int? = fallbackFor(id)) {
        synchronized(lock) {
            val l = listingFlow.value
            if (BuiltinFaces.isBuiltin(id) || op != null || l == null || l.faces.none { it.id == id }) return
            if (guardFallback != null || l.currentId == -1) { messageFlow.value = WAITING; request(); return }
            val fb = fallback?.takeIf { it != id && l.faces.any { f -> f.id == it } }
            if (l.currentId != id) return sendDelete(id, fb ?: -1)
            if (fb == null) { messageFlow.value = NO_FALLBACK; return }
            if (gate(commands.set(fb))) begin(Op(Stage.PLAN, id, fb))
        }
    }

    private fun sendDelete(id: Int, fallback: Int) { if (gate(commands.delete(id))) begin(Op(Stage.DELETE_SENT, id, fallback)) }

    /** Makes [o] the pending operation with one fixed deadline. */
    private fun begin(o: Op) {
        op = o
        switchingFlow.value = when (o.stage) { Stage.SWITCH -> o.id; Stage.PLAN -> o.fallback; else -> null }
        deletingFlow.value = if (o.stage == Stage.SWITCH) null else o.id
        busyFlow.value = true
        opTimer?.cancel()
        opTimer = scope.launch { delay(answerTimeoutMs); synchronized(lock) { if (op === o) expire(o) } }
    }

    private fun end() {
        op = null; switchingFlow.value = null; deletingFlow.value = null; busyFlow.value = false
        opTimer?.cancel(); deleteCheck?.cancel()
    }

    /** The deadline of [o] passed: say what went wrong. A delete counts as failed only here, never before the deadline. */
    private fun expire(o: Op) {
        clearHint()
        when {
            o.stage == Stage.PLAN -> messageFlow.value = SWITCH_FAILED
            o.stage == Stage.DELETE_SENT && o.listed -> messageFlow.value = DELETE_FAILED
            else -> linkFlow.value = LinkState.NO_ANSWER
        }
        end()
    }

    /** Takes a face list from Gadgetbridge and, after a short pause for the rest of the burst, looks up what is missing. */
    fun onListing(received: FaceListing) { synchronized(lock) { applyListing(received) } }

    private fun applyListing(received: FaceListing) {
        val old = listingFlow.value
        // A partial list may not carry the current face yet; keep the last known one while the ids match
        val l = if (received.currentId == -1 && old != null && old.currentId in received.faces.map { it.id })
            received.copy(faces = received.faces.map { it.copy(current = it.id == old.currentId) }, reported = if (received.reported == -1) old.currentId else received.reported) else received
        val pending = op
        val leaving = pending != null && pending.stage != Stage.SWITCH && pending.id == old?.currentId // the face being deleted, not a real "previous"
        if (old != null && old.currentId != -1 && received.currentId != -1 && received.currentId != old.currentId && !leaving) {
            previous = old.currentId; previousStore(old.currentId)
        }
        // Right after deleting the face on screen the band's own "current" can't be trusted; only our fallback counts
        val g = guardFallback
        listingFlow.value = if (g != null && l.currentId != g) l.copy(faces = l.faces.map { it.copy(current = false) }) else l
        refreshGen++
        refreshingFlow.value = false
        linkFlow.value = LinkState.OK
        if (!client.blocked) messageFlow.value = null
        advance(l)
        debounce?.cancel()
        debounce = scope.launch { delay(debounceMs); previews.enqueue(listingFlow.value ?: l) }
    }

    private val previousStore = cache::putPreviousCurrent

    private fun advance(l: FaceListing) {
        val o = op ?: return
        when (o.stage) {
            Stage.SWITCH -> if (l.currentId == o.id) end()
            Stage.PLAN -> if (l.currentId == o.fallback) {
                end()
                val gen = ++guardGen
                guardFallback = o.fallback
                scope.launch { delay(guardMs); synchronized(lock) { if (gen == guardGen) { guardFallback = null; commands.request() } } }
                sendDelete(o.id, o.fallback)
            }
            Stage.DELETE_SENT -> if (l.faces.none { it.id == o.id }) {
                end()
                clearHint()
                // The band may report the deleted face or a missing one as current (and show nothing): put it on a real face
                if (o.fallback != -1 && l.reported != -1 && l.faces.none { it.id == l.reported }) commands.set(o.fallback)
            } else {
                // Gadgetbridge's list after the delete can lag: keep the op (and its safety net) until the deadline, only hint now
                // The hint timer starts once, at the first stale list, so a burst of lists cannot push it back
                val first = !o.listed
                o.listed = true
                if (o.hinted) showHint()
                else if (first) deleteCheck = scope.launch {
                    delay(deleteCheckMs)
                    synchronized(lock) { if (op === o) { o.hinted = true; showHint() } }
                }
            }
        }
    }

    /** Shows "Still deleting…", unless the rate-limit message is up (that one matters longer). */
    private fun showHint() { if (messageFlow.value != RATE_LIMITED) messageFlow.value = STILL_DELETING }

    /** Removes "Still deleting…" once the delete is over; puts the rate-limit message back if lookups are still backed off. */
    private fun clearHint() { if (messageFlow.value == STILL_DELETING) messageFlow.value = if (client.blocked) RATE_LIMITED else null }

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

    companion object {
        const val RATE_LIMITED = "Too many lookups, try again in a few minutes"
        const val OFFLINE = "Could not reach Zepp Explorer"
        const val SWITCH_FAILED = "The band didn't switch faces, so nothing was deleted."
        const val NO_FALLBACK = "There is no other face to switch to."
        const val WAITING = "Waiting for the band, try again in a moment"
        const val STILL_DELETING = "Still deleting\u2026"
        const val DELETE_FAILED = "Gadgetbridge didn't delete it. Turn on App management (experimental) in Gadgetbridge's device settings."
    }
}
