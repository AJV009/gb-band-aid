package com.ajv009.bandaid.faces

import java.io.File
import org.json.JSONObject

/**
 * On-disk cache of store lookups and preview PNGs. Faces on the band keep their lookup and preview in [dir] (a face id never
 * changes its look); previews only seen while browsing live in [browseDir] (the system may clear it). Ids the store does not
 * know and previews that failed are remembered too, for [NOT_FOUND_TTL] and [PREVIEW_RETRY], so they are not asked again.
 */
class FaceCache(private val dir: File, private val browseDir: File = File(dir, "browse"), private val clock: () -> Long = System::currentTimeMillis) {
    private val lookups get() = File(dir, "lookup").apply { mkdirs() }
    private val previews get() = File(dir, "preview").apply { mkdirs() }
    private val browse get() = File(browseDir, "preview").apply { mkdirs() }

    /** The cached lookup for band id [id], or null. */
    fun lookup(id: Int): ZeppFace? =
        runCatching { ZeppJson.face(JSONObject(File(lookups, "$id.json").readText())) }.getOrNull()

    /** Remembers [face] as the answer for band id [id]. */
    fun putLookup(id: Int, face: ZeppFace) {
        val o = JSONObject().put("id", face.targetId).put("appId", face.appId).put("builtinId", face.builtinId)
            .put("releaseId", face.releaseId).put("name", face.name).put("version", face.version)
            .put("deviceSource", face.deviceSource).put("iconUrl", face.iconUrl)
            .put("publisher", JSONObject().put("name", face.publisher))
            .put("category", JSONObject().put("name", face.category))
        write(File(lookups, "$id.json"), o.toString().toByteArray())
    }

    /** True while the store is known not to have band id [id] (asked less than [NOT_FOUND_TTL] ago). */
    fun isNotFound(id: Int): Boolean = recent(File(lookups, "$id.none"), NOT_FOUND_TTL)

    /** Remembers that the store has no face for band id [id]. */
    fun putNotFound(id: Int) = stamp(File(lookups, "$id.none"))

    /** True while a preview download of [releaseId] failed less than [PREVIEW_RETRY] ago. */
    fun previewFailed(releaseId: Int): Boolean = recent(File(previews, "$releaseId.fail"), PREVIEW_RETRY)

    /** Remembers a failed preview download of [releaseId]. */
    fun putPreviewFailed(releaseId: Int) = stamp(File(previews, "$releaseId.fail"))

    /** The cached preview file of release [releaseId] (band or browse), or null. */
    fun preview(releaseId: Int): File? =
        listOf(File(previews, "$releaseId.png"), File(browse, "$releaseId.png")).firstOrNull { it.length() > 0 }

    /** Stores the preview PNG [bytes] of release [releaseId]; [forBand] keeps it in the app's files, else in the cache folder. */
    fun putPreview(releaseId: Int, bytes: ByteArray, forBand: Boolean): File =
        File(if (forBand) previews else browse, "$releaseId.png").also { write(it, bytes) }

    /** The face that was current before the current one (persisted), or null. */
    fun previousCurrent(): Int? = runCatching { File(dir, "previous-current").readText().trim().toInt() }.getOrNull()

    /** Remembers [id] as the previously current face. */
    fun putPreviousCurrent(id: Int) { dir.mkdirs(); write(File(dir, "previous-current"), id.toString().toByteArray()) }

    /** The category list text saved less than a day ago, or null. */
    fun categories(): String? = File(browseDir, "categories.json").takeIf { it.isFile && clock() - it.lastModified() < DAY }?.readText()

    /** Saves the category list text. */
    fun putCategories(text: String) { browseDir.mkdirs(); File(browseDir, "categories.json").also { write(it, text.toByteArray()); it.setLastModified(clock()) } }

    private fun recent(f: File, ttl: Long): Boolean {
        val at = runCatching { f.readText().trim().toLong() }.getOrNull() ?: return false
        return clock() - at < ttl
    }

    private fun stamp(f: File) = write(f, clock().toString().toByteArray())

    /** Writes through a uniquely named temp file and an atomic rename, so readers never see a partial file and writers never share a temp file. */
    private fun write(file: File, bytes: ByteArray) {
        val tmp = File.createTempFile(file.name + ".", ".tmp", file.parentFile)
        try {
            tmp.writeBytes(bytes)
            try {
                java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
                java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            tmp.delete()
        }
    }

    companion object {
        const val NOT_FOUND_TTL = 7L * 24 * 3_600_000
        private const val DAY = 24L * 3_600_000
        const val PREVIEW_RETRY = 3_600_000L
    }
}
