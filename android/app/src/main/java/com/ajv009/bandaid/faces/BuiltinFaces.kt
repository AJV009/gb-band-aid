package com.ajv009.bandaid.faces

/** The eight faces in the band's firmware: known by name, previewed from bundled art, never deletable. */
object BuiltinFaces {
    private val NAMES = mapOf(
        0x2CF1 to "Big digits", 0x2CF2 to "Outline", 0x2CF3 to "Italic digits", 0x2CF4 to "Shimmer",
        0x2CF5 to "Colorful analog", 0x2CF6 to "Sport big digits", 0x2CF7 to "Color bars", 0x2CF8 to "Graphene",
    )

    /** True for the firmware faces 0x2CF1 to 0x2CF8. */
    fun isBuiltin(id: Int): Boolean = id in NAMES

    /** English name of a built-in face, or null for any other id. */
    fun name(id: Int): String? = NAMES[id]

    /** Name of the bundled drawable holding the preview of [id] (lower-case hex, like `face_2cf1`). */
    fun drawableName(id: Int): String = "face_%x".format(id)

    /** The id as Gadgetbridge shows it, e.g. `0x000F5D6E`. */
    fun hex(id: Int): String = "0x%08X".format(id)
}
