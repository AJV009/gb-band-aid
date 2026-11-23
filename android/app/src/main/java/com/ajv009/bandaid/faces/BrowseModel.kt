package com.ajv009.bandaid.faces

import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
    private val store: OptionStore? = null, private val cache: FaceCache? = null,
) {
    private val flow = MutableStateFlow(BrowseState(options = SearchOptions.decode(store?.saved)))
    private var job: Job? = null
    private var catJob: Job? = null
    private var attempted = false

    /** The screen state. */
    val state: StateFlow<BrowseState> = flow

    /** Loads page [page] of [query]; a load that fails keeps the previous items and page. */
    fun load(query: String, page: Int = 1) {
        attempted = true
        job?.cancel()
        flow.update { it.copy(loading = true, error = null) }
        val opts = flow.value.options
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

    /** Opens [face] in the detail page (null closes it). */
    fun select(face: ZeppFace?) = flow.update { it.copy(selected = face) }
}
