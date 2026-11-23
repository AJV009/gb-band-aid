package com.ajv009.bandaid.faces

import org.json.JSONArray

/** What Browse sorts by; [field] is the `orderBy` value of the search API. */
enum class SortBy(val field: String, val label: String) {
    LAST_UPDATED("last_updated", "Last updated"), NAME("app_name", "Name"), PUBLISHER("publisher_name", "Publisher");

    /** Text of the direction button for the current order: "Newest first" / "Oldest first" by date, "Z→A" / "A→Z" by text. */
    fun directionLabel(desc: Boolean): String = when {
        this == LAST_UPDATED -> if (desc) "Newest first" else "Oldest first"
        else -> if (desc) "Z\u2192A" else "A\u2192Z"
    }
}

/** One store category (`label` and its id as sent in the search body). */
data class ZeppCategory(val id: String, val label: String)

/** Sort order and category filter of Browse. Defaults: newest first, no category filter. Free faces only is fixed. */
data class SearchOptions(val sort: SortBy = SortBy.LAST_UPDATED, val desc: Boolean = true, val categories: Set<String> = emptySet()) {
    /** One line for the preferences: `sort|asc or desc|id,id`. */
    fun encode(): String = "${sort.name}|${if (desc) "desc" else "asc"}|${categories.sorted().joinToString(",")}"

    companion object {
        /** Reads [encode]'s output; anything unreadable gives the defaults. */
        fun decode(text: String?): SearchOptions {
            val p = text?.split("|") ?: return SearchOptions()
            if (p.size != 3) return SearchOptions()
            val sort = SortBy.entries.firstOrNull { it.name == p[0] } ?: return SearchOptions()
            return SearchOptions(sort, p[1] != "asc", p[2].split(",").filter { it.isNotBlank() }.toSet())
        }
    }
}

/** Where Browse's options are kept between runs (SharedPreferences on Android). */
interface OptionStore {
    /** The saved [SearchOptions.encode] text, or null. */
    var saved: String?
}

/** Parsing of `enum/categories`: a list of `{label, value}`, sorted by label; the catch-all "All" is dropped. */
object CategoryJson {
    /** The categories in [text], an empty list when it cannot be read. */
    fun parse(text: String): List<ZeppCategory> = runCatching {
        val a = JSONArray(text)
        (0 until a.length()).mapNotNull { a.optJSONObject(it) }
            .map { ZeppCategory(it.optString("value"), it.optString("label")) }
            .filter { it.id.isNotEmpty() && it.label.isNotEmpty() && !it.label.equals("All", ignoreCase = true) }
            .sortedBy { it.label.lowercase() }
    }.getOrDefault(emptyList())
}
