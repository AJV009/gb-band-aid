package com.ajv009.bandaid.ui.faces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ajv009.bandaid.faces.BrowseModel
import com.ajv009.bandaid.faces.FacesHub
import com.ajv009.bandaid.faces.ZeppFace
import com.ajv009.bandaid.ui.Hint

/** Search and page through the free Band 7 faces of Zepp Explorer; tapping one opens its detail. */
@Composable
fun BrowseScreen(hub: FacesHub, model: BrowseModel, onOpen: (ZeppFace) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf(state.query) }
    val epoch by hub.imageEpoch.collectAsStateWithLifecycle()
    val hubMessage by hub.message.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { model.ensureLoaded() }
    LazyVerticalGrid(
        GridCells.Adaptive(FACE_COLUMN), Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            OutlinedTextField(
                query, { query = it; model.typed(it) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Search faces") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { model.search(query) }),
                trailingIcon = {
                    Row {
                        if (query.isNotEmpty()) IconButton({ query = ""; model.search("") }, Modifier.size(48.dp)) { Icon(Icons.Filled.Clear, "Clear search") }
                        IconButton({ model.search(query) }, Modifier.size(48.dp)) { Icon(Icons.Filled.Search, "Search") }
                    }
                },
            )
        }
        item(span = { GridItemSpan(maxLineSpan) }) { BrowseOptionsBar(state.options, state.categories) { model.setOptions(it, query) } }
        if (state.options.categories.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filtered: ${state.options.categories.size} categories", style = MaterialTheme.typography.bodySmall)
                TextButton({ model.setOptions(state.options.copy(categories = emptySet()), query) }, Modifier.heightIn(min = 48.dp)) { Text("Clear") }
            }
        }
        hubMessage?.let { m -> item(span = { GridItemSpan(maxLineSpan) }) { Hint(m) } }
        state.error?.let { e -> if (e != hubMessage) item(span = { GridItemSpan(maxLineSpan) }) { Hint(e) } }
        if (state.loading) item(span = { GridItemSpan(maxLineSpan) }) { Hint("Loading...") }
        else if (state.items.isEmpty() && state.error == null) item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Hint(model.emptyText())
                if (state.options.categories.isNotEmpty() && state.query.isNotBlank()) {
                    OutlinedButton({ model.setOptions(state.options.copy(categories = emptySet()), query) }, Modifier.heightIn(min = 48.dp)) { Text("Search all categories") }
                }
            }
        }
        items(state.items, key = { "${it.targetId}:${it.appId}:${it.deviceSource}" }) { f ->
            val shot by rememberPreview(f.releaseId to epoch) { hub.preview(f) }
            FaceTile(f.name, f.publisher, f.name, shot, 0, highlighted = false, onClick = { onOpen(f) })
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                Text("Page ${state.page}", Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium)
                OutlinedButton({ model.load(state.query, state.page - 1) }, Modifier.heightIn(min = 48.dp), enabled = state.page > 1 && !state.loading) { Text("Previous") }
                OutlinedButton({ model.load(state.query, state.page + 1) }, Modifier.heightIn(min = 48.dp), enabled = state.hasNext && !state.loading) { Text("Next") }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Hint("Faces from Zepp Explorer (ze.mmk.pw)") }
    }
}
