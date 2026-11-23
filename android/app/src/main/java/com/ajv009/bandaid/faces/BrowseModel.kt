package com.ajv009.bandaid.faces

import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the Browse screen shows: the shown page of store faces ([page], [query] and [shown] always describe [items]),
 * the chosen [options], the [categories] to pick from, or why the last load failed. [selected] is the face open in the detail page.
 */
data class BrowseState(
    val query: String = "", val page: Int = 1, val items: List<ZeppFace> = emptyList(),
    val hasNext: Boolean = false, val loading: Boolean = false, val error: String? = null, val selected: ZeppFace? = null,
    val options: SearchOptions = SearchOptions(), val categories: List<ZeppCategory> = emptyList(),
)

/** Search, sort, category filter and paging over Zepp Explorer's free Band 7 faces; one search at a time, the last one wins. Lives as long as the app. */
class BrowseModel(
    private val client: ZeppClient, private val scope: CoroutineScope,
    private val store: OptionStore? = null, private val cache: FaceCache? = null, private val typeDebounceMs: Long = 1_000,
) {
    private val flow = MutableStateFlow(BrowseState(options = SearchOptions.decode(store?.saved)))
    private var job: Job? = null
    private var catJob: Job? = null
    private var attempted = false
    private var typing: Job? = null
    private var inFlight: Triple<String, Int, SearchOptions>? = null

    /** The screen state. */
    val state: StateFlow<BrowseState> = flow

    /** Loads page [page] of [query]; a load that fails keeps the previous items and page. */
    fun load(query: String, page: Int = 1) {
        attempted = true
        job?.cancel()
        flow.update { it.copy(loading = true, error = null) }
        val opts = flow.value.options
        inFlight = Triple(query.trim(), page, opts)
        job = scope.launch {
            try {
                val p = client.search(query.trim(), page, opts)
                flow.update { it.copy(query = query, page = page, items = p.items, hasNext = p.hasNext, loading = false) }
            } catch (e: RateLimitedException) {
                flow.update { it.copy(loading = false, error = FacesHub.RATE_LIMITED) }
            } catch (e: IOException) {
                flow.update { it.copy(loading = false, error = FacesHub.OFFLINE) }
            }
        }
    }

    /**
     * The search box changed to [text]: searches after [typeDebounceMs] without further typing, but only for 3 or more characters
     * (or an emptied box), so typing costs a few API calls, not one per key.
     */
    fun typed(text: String) {
        typing?.cancel()
        val q = text.trim()
        if (q.isNotEmpty() && q.length < MIN_TYPED) return
        typing = scope.launch { delay(typeDebounceMs); search(text) }
    }

    /** Searches [text] now (keyboard search key, magnifier or clear button, or [typed]); does nothing if page 1 of it is shown or loading. */
    fun search(text: String) {
        typing?.cancel()
        val q = text.trim(); val s = flow.value
        if (inFlight == Triple(q, 1, s.options) && s.loading) return
        if (attempted && !s.loading && s.error == null && s.query.trim() == q && s.page == 1) return
        load(text, 1)
    }

    /** Takes new sort / filter [options], remembers them and reloads page 1 of the search for [query] (the text in the search box). */
    fun setOptions(options: SearchOptions, query: String = flow.value.query) {
        if (options == flow.value.options) return
        store?.saved = options.encode()
        flow.update { it.copy(options = options) }
        load(query, 1)
    }

    /** Loads the first page (and the category list) the first time, or again after a failed load; an empty result is not asked again. */
    fun ensureLoaded() {
        if (flow.value.categories.isEmpty()) loadCategories()
        if (!flow.value.loading && (!attempted || flow.value.error != null)) load(flow.value.query, flow.value.page)
    }

    private fun loadCategories() {
        if (catJob?.isActive == true) return
        catJob = scope.launch {
            var list = cache?.categories()?.let(CategoryJson::parse).orEmpty() // an unreadable saved list counts as none
            if (list.isEmpty()) {
                val text = try { client.categoriesText() } catch (e: IOException) { return@launch } // the filter just stays hidden
                list = CategoryJson.parse(text)
                if (list.isNotEmpty()) cache?.putCategories(text)
            }
            flow.update { it.copy(categories = list) }
        }
    }

    /** The "nothing found" line for the current result. */
    fun emptyText(): String = noResultsText(flow.value.query, flow.value.options.categories.isNotEmpty())

    /** Opens [face] in the detail page (null closes it). */
    fun select(face: ZeppFace?) = flow.update { it.copy(selected = face) }

    companion object {
        /** Fewest characters that start a search by typing. */
        const val MIN_TYPED = 3

        /** What an empty result says: no query, a query, or a query inside a category filter. */
        fun noResultsText(query: String, filtered: Boolean): String {
            val q = query.trim()
            return if (q.isEmpty()) "No faces found." else "No faces match '$q'" + if (filtered) " in the selected categories." else "."
        }
    }
}
