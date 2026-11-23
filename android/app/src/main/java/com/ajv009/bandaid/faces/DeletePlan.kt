package com.ajv009.bandaid.faces

/** Picking the face to show while another one is deleted. */
object DeletePlan {
    /**
     * The face to switch to before deleting [id]: the face that was current before ([previous], remembered by Band-Aid) if it is still
     * listed, else the first built-in in the list, else the first other face; null when [id] is the only face.
     */
    fun choose(listing: FaceListing?, id: Int, previous: Int?): Int? {
        val others = listing?.faces?.map { it.id }?.filter { it != id }.orEmpty()
        return previous?.takeIf { it in others } ?: others.firstOrNull { BuiltinFaces.isBuiltin(it) } ?: others.firstOrNull()
    }
}
