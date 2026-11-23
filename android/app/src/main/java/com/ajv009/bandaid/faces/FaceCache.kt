package com.ajv009.bandaid.faces

import java.io.File
import org.json.JSONObject

/** On-disk cache of store lookups and preview PNGs; a face id never changes its look, so entries never expire. */
class FaceCache(private val dir: File) {
    private val lookups get() = File(dir, "lookup").apply { mkdirs() }
    private val previews get() = File(dir, "preview").apply { mkdirs() }

    /** The cached lookup for band id [id], or null. */
    fun lookup(id: Int): ZeppFace? =
        runCatching { ZeppJson.face(JSONObject(File(lookups, "$id.json").readText())) }.getOrNull()

    /** Remembers [face] as the answer for band id [id]. */
    fun putLookup(id: Int, face: ZeppFace) {
        val o = JSONObject().put("id", face.targetId).put("appId", face.appId).put("builtinId", face.builtinId)
            .put("releaseId", face.releaseId).put("name", face.name).put("version", face.version)
            .put("deviceSource", face.deviceSource)
            .put("publisher", JSONObject().put("name", face.publisher))
            .put("category", JSONObject().put("name", face.category))
        write(File(lookups, "$id.json"), o.toString().toByteArray())
    }

    /** The cached preview file of release [releaseId], or null. */
    fun preview(releaseId: Int): File? = File(previews, "$releaseId.png").takeIf { it.length() > 0 }

    /** Stores the preview PNG [bytes] of release [releaseId] and returns its file. */
    fun putPreview(releaseId: Int, bytes: ByteArray): File = File(previews, "$releaseId.png").also { write(it, bytes) }

    private fun write(file: File, bytes: ByteArray) {
        val tmp = File(file.path + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(file)) { file.writeBytes(bytes); tmp.delete() }
    }
}
