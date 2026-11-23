package com.ajv009.bandaid.faces

/** One face on the band. [gbName] is what Gadgetbridge knows (often empty); [current] marks the active face. */
data class BandFace(val id: Int, val version: String, val gbName: String, val current: Boolean) {
    /** Built-in faces cannot be deleted. */
    val deletable: Boolean get() = !BuiltinFaces.isBuiltin(id)
}

/** The faces on the band as Gadgetbridge last reported them; [reported] is the current id as sent, even if no listed face has it (-1 unknown). */
data class FaceListing(val device: String, val faces: List<BandFace>, val reported: Int = -1) {
    /** The id of the active face, or -1 when unknown. */
    val currentId: Int get() = faces.firstOrNull { it.current }?.id ?: -1

    companion object {
        /** Gadgetbridge's WATCHFACES broadcast. */
        const val ACTION = "nodomain.freeyourgadget.gadgetbridge.action.WATCHFACES"

        /** Maps the broadcast extras to a listing; arrays shorter than `ids` count as empty strings. Null without ids. */
        fun from(device: String?, ids: IntArray?, current: Int, versions: Array<String>?, names: Array<String>?): FaceListing? {
            if (ids == null) return null
            val faces = ids.indices.filter { ids.indexOf(ids[it]) == it }.map { i -> // an id listed twice counts once
                BandFace(ids[i], versions?.getOrNull(i).orEmpty(), names?.getOrNull(i).orEmpty(), ids[i] == current)
            }
            return FaceListing(device.orEmpty(), faces, current)
        }
    }
}
