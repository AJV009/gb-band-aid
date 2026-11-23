package com.ajv009.bandaid.faces

import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** What the Browse screen shows: the current page of store faces or why there is none. */
data class BrowseState(
    val query: String = "", val page: Int = 1, val items: List<ZeppFace> = emptyList(),
    val hasNext: Boolean = false, val loading: Boolean = false, val error: String? = null,
)

/** Search + paging over Zepp Explorer's free Band 7 faces; one search at a time, the last one wins. */
class BrowseModel(private val client: ZeppClient, private val scope: CoroutineScope) {
    private val flow = MutableStateFlow(BrowseState())
    private var job: Job? = null

    /** The screen state. */
    val state: StateFlow<BrowseState> = flow

    /** Loads page [page] of [query]; a page that fails keeps the previous items. */
    fun load(query: String, page: Int = 1) {
        job?.cancel()
        flow.value = flow.value.copy(query = query, page = page, loading = true, error = null)
        job = scope.launch {
            try {
                val p = client.search(query.trim(), page)
                flow.value = flow.value.copy(items = p.items, hasNext = p.hasNext, loading = false)
            } catch (e: RateLimitedException) {
                flow.value = flow.value.copy(loading = false, error = FacesHub.RATE_LIMITED)
            } catch (e: IOException) {
                flow.value = flow.value.copy(loading = false, error = FacesHub.OFFLINE)
            }
        }
    }

    /** Loads the first page again if nothing has been loaded yet. */
    fun ensureLoaded() { if (flow.value.items.isEmpty() && !flow.value.loading) load(flow.value.query, flow.value.page) }
}
