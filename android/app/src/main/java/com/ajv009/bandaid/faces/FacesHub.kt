package com.ajv009.bandaid.faces

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** What the store lookup found for one band face; [face] is null while unknown, [preview] while not downloaded. */
data class FaceInfo(val face: ZeppFace?, val preview: File?)

/**
 * State of the Faces tab: the band's face list from Gadgetbridge plus names and previews looked up on Zepp Explorer.
 * Lookups run only for ids with no cached answer; a rate limit keeps what is cached and sets [message].
 */
class FacesHub(
    private val commands: FaceCommands,
    private val client: ZeppClient,
    private val cache: FaceCache,
    private val scope: CoroutineScope,
    private val refreshTimeoutMs: Long = 8_000,
) {
    private val listingFlow = MutableStateFlow<FaceListing?>(null)
    private val infoFlow = MutableStateFlow<Map<Int, FaceInfo>>(emptyMap())
    private val messageFlow = MutableStateFlow<String?>(null)
    private val refreshingFlow = MutableStateFlow(false)
    private val notFound = mutableSetOf<Int>()
    private var resolving: Job? = null

    /** The band's faces, or null before Gadgetbridge answered. */
    val listing: StateFlow<FaceListing?> = listingFlow

    /** Store data per band face id (built-ins are not in here). */
    val infos: StateFlow<Map<Int, FaceInfo>> = infoFlow

    /** A line to show above the grid, or null. */
    val message: StateFlow<String?> = messageFlow

    /** True from a refresh request until the answer (or a timeout). */
    val refreshing: StateFlow<Boolean> = refreshingFlow

    /** Asks Gadgetbridge for the face list. */
    fun request() {
        if (!commands.request()) { messageFlow.value = NO_BAND; return }
        refreshingFlow.value = true
        scope.launch { delay(refreshTimeoutMs); refreshingFlow.value = false }
    }

    /** Switches to face [id] right away in the list; Gadgetbridge confirms with a new list. */
    fun set(id: Int) {
        if (!commands.set(id)) { messageFlow.value = NO_BAND; return }
        listingFlow.value = listingFlow.value?.let { l -> l.copy(faces = l.faces.map { it.copy(current = it.id == id) }) }
    }

    /** Deletes face [id] from the band; the list updates when Gadgetbridge answers. */
    fun delete(id: Int) {
        if (BuiltinFaces.isBuiltin(id)) return
        if (!commands.delete(id)) messageFlow.value = NO_BAND
    }

    /** Takes a face list from Gadgetbridge and looks up what is missing. */
    fun onListing(l: FaceListing) {
        listingFlow.value = l
        refreshingFlow.value = false
        messageFlow.value = null
        resolving?.cancel()
        resolving = scope.launch { resolve(l) }
    }

    private suspend fun resolve(l: FaceListing) {
        try {
            for (f in l.faces) {
                if (BuiltinFaces.isBuiltin(f.id) || f.id in notFound) continue
                val have = infoFlow.value[f.id]
                if (have?.preview != null) continue
                val face = have?.face ?: cache.lookup(f.id) ?: fetchLookup(f.id) ?: continue
                publish(f.id, FaceInfo(face, cache.preview(face.releaseId)))
                preview(face)?.let { publish(f.id, FaceInfo(face, it)) }
            }
        } catch (e: RateLimitedException) {
            messageFlow.value = RATE_LIMITED
        } catch (e: IOException) {
            messageFlow.value = OFFLINE
        }
    }

    private suspend fun fetchLookup(id: Int): ZeppFace? {
        val face = client.lookup(id)
        if (face == null) notFound += id else cache.putLookup(id, face)
        return face
    }

    private fun publish(id: Int, info: FaceInfo) { infoFlow.value = infoFlow.value + (id to info) }

    /** The preview of [face] from the cache or the store; null when it cannot be had (the reason lands in [message]). */
    suspend fun preview(face: ZeppFace): File? {
        cache.preview(face.releaseId)?.let { return it }
        return try {
            cache.putPreview(face.releaseId, client.preview(face))
        } catch (e: RateLimitedException) {
            messageFlow.value = RATE_LIMITED; null
        } catch (e: IOException) {
            null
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

    /** Clears [message]. */
    fun dismissMessage() { messageFlow.value = null }

    companion object {
        const val RATE_LIMITED = "Too many lookups, try again in a few minutes"
        const val NO_BAND = "Open Gadgetbridge and connect the band"
        const val OFFLINE = "Could not reach Zepp Explorer"
    }
}
