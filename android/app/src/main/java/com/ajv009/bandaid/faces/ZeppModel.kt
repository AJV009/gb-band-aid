package com.ajv009.bandaid.faces

import org.json.JSONArray
import org.json.JSONObject

/** One face of the Zepp Explorer mirror. [builtinId] is the id the band reports; [appId] and [deviceSource] address the download. */
data class ZeppFace(
    val targetId: Int,
    val appId: Int,
    val builtinId: Int,
    val releaseId: Int,
    val name: String,
    val publisher: String,
    val category: String,
    val version: String,
    val deviceSource: Int,
    val iconUrl: String = "",
    val description: String = "",
    val downloadUrl: String? = null,
    val downloadSize: Long = 0,
)

/** One page of search results; [hasNext] is true when the page was full (the server's count is not reliable). */
data class ZeppPage(val items: List<ZeppFace>, val hasNext: Boolean)

/** Parsing of Zepp Explorer answers. */
object ZeppJson {
    /** Faces per search page. */
    const val PAGE_SIZE = 18

    /** One face object (a search row or the app info answer). */
    fun face(o: JSONObject) = ZeppFace(
        targetId = o.optInt("id"), appId = o.optInt("appId"), builtinId = o.optInt("builtinId"),
        releaseId = o.optInt("releaseId"), name = o.optString("name"),
        publisher = o.optJSONObject("publisher")?.optString("name").orEmpty(),
        category = o.optJSONObject("category")?.optString("name").orEmpty(),
        version = o.optString("version"), deviceSource = o.optInt("deviceSource"), iconUrl = o.optString("iconUrl"),
        description = o.optString("description"),
        downloadUrl = o.optString("downloadUrl").ifEmpty { null },
        downloadSize = o.optLong("downloadSize"),
    )

    /** The `discover/search` answer (a bare array) as faces. */
    fun faces(text: String): List<ZeppFace> = list(JSONArray(text))

    /** The `search` answer: `{items, totalCount}`. */
    fun page(text: String): ZeppPage {
        val items = list(JSONObject(text).optJSONArray("items") ?: JSONArray())
        return ZeppPage(items, items.size >= PAGE_SIZE)
    }

    private fun list(a: JSONArray) = (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::face) }
}
