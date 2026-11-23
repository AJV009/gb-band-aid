package com.ajv009.bandaid.faces

import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the Browse screen shows: the shown page of store faces ([page] and [query] always describe [items]),
 * or why the last load failed. [selected] is the face open in the detail page.
 */
data class BrowseState(
    val query: String = "", val page: Int = 1, val items: List<ZeppFace> = emptyList(),
    val hasNext: Boolean = false, val loading: Boolean = false, val error: String? = null, val selected: ZeppFace? = null,
)

/** Search + paging over Zepp Explorer's free Band 7 faces; one search at a time, the last one wins. Lives as long as the app. */
class BrowseModel(private val client: ZeppClient, private val scope: CoroutineScope) {
    private val flow = MutableStateFlow(BrowseState())
    private var job: Job? = null

    /** The screen state. */
    val state: StateFlow<BrowseState> = flow

    /** Loads page [page] of [query]; a load that fails keeps the previous items and page. */
    fun load(query: String, page: Int = 1) {
        job?.cancel()
        flow.update { it.copy(loading = true, error = null) }
        job = scope.launch {
            try {
                val p = client.search(query.trim(), page)
                flow.update { it.copy(query = query, page = page, items = p.items, hasNext = p.hasNext, loading = false) }
            } catch (e: RateLimitedException) {
                flow.update { it.copy(loading = false, error = FacesHub.RATE_LIMITED) }
            } catch (e: IOException) {
                flow.update { it.copy(loading = false, error = FacesHub.OFFLINE) }
            }
        }
    }

    /** Loads the first page if nothing has been shown yet. */
    fun ensureLoaded() { if (flow.value.items.isEmpty() && !flow.value.loading) load(flow.value.query, flow.value.page) }

    /** Opens [face] in the detail page (null closes it). */
    fun select(face: ZeppFace?) = flow.update { it.copy(selected = face) }
}
