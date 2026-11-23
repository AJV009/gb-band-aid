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

/**
 * Names and previews of the band's store faces from Zepp Explorer: one worker looks up the ids no cache knows, one at a time,
 * never twice; previews of one release share a download. Problems go to [report]; [retryDone] is called when an image back-off ended.
 */
class FacePreviews(
    private val client: ZeppClient, private val images: ImageLoader, private val cache: FaceCache, private val scope: CoroutineScope,
    private val listing: () -> FaceListing?, private val report: (String) -> Unit, private val retryDone: () -> Unit,
) {
    private val infoFlow = MutableStateFlow<Map<Int, FaceInfo>>(emptyMap())
    private val pending = LinkedHashSet<Int>()
    private var worker: Job? = null

    /** Store data per band face id (built-ins are not in here). */
    val infos: StateFlow<Map<Int, FaceInfo>> = infoFlow

    /** Queues lookups and previews for the store faces of [l] that no cache knows. */
    @Synchronized
    fun enqueue(l: FaceListing) {
        for (f in l.faces) if (!BuiltinFaces.isBuiltin(f.id) && infoFlow.value[f.id]?.preview == null && !cache.isNotFound(f.id)) pending += f.id
        if (worker?.isActive != true && pending.isNotEmpty()) worker = scope.launch { drain() }
    }

    @Synchronized
    private fun next(): Int? = pending.firstOrNull()?.also { pending.remove(it) }

    private suspend fun drain() {
        try {
            while (true) resolve(next() ?: return)
        } catch (e: RateLimitedException) {
            report(FacesHub.RATE_LIMITED); clearPending()
        } catch (e: IOException) {
            report(FacesHub.OFFLINE); clearPending()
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
            report(FacesHub.RATE_LIMITED); scheduleRetry(); null
        } catch (e: IOException) {
            cache.putPreviewFailed(face.releaseId); null
        }
    }

    /** When the image back-off ends: bump [imageEpoch], clear the rate-limit message and look up what is still missing. */
    private fun scheduleRetry() {
        if (retry?.isActive == true) return
        retry = scope.launch {
            delay(images.remainingMs + 100)
            retryDone()
            epochFlow.update { it + 1 }
            listing()?.let { enqueue(it) }
        }
    }

    /** Full detail of [face] for the install screen, or [face] itself when the store cannot be reached. */
    suspend fun detail(face: ZeppFace): ZeppFace = try {
        client.info(face)
    } catch (e: RateLimitedException) {
        report(FacesHub.RATE_LIMITED); face
    } catch (e: IOException) {
        face
    }
}
