package com.ajv009.bandaid.ui.faces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
fun BrowseScreen(hub: FacesHub, model: BrowseModel, onOpen: (ZeppFace) -> Unit, onBack: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf(state.query) }
    LaunchedEffect(Unit) { model.ensureLoaded() }
    LazyVerticalGrid(
        GridCells.Fixed(2), Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { GridItemSpan(2) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text("Browse faces", style = MaterialTheme.typography.titleMedium)
            }
        }
        item(span = { GridItemSpan(2) }) {
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Search faces") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { model.load(query, 1) }),
            )
        }
        state.error?.let { e -> item(span = { GridItemSpan(2) }) { Hint(e) } }
        if (state.loading) item(span = { GridItemSpan(2) }) { Hint("Loading...") }
        else if (state.items.isEmpty() && state.error == null) item(span = { GridItemSpan(2) }) { Hint("No faces found.") }
        items(state.items, key = { "${it.targetId}:${it.appId}:${it.deviceSource}" }) { f ->
            val shot by rememberPreview(f.releaseId) { hub.preview(f) }
            FaceTile(f.name, f.publisher, f.name, shot, 0, highlighted = false, onClick = { onOpen(f) })
        }
        item(span = { GridItemSpan(2) }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                Text("Page ${state.page}", Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium)
                OutlinedButton({ model.load(state.query, state.page - 1) }, Modifier.heightIn(min = 48.dp), enabled = state.page > 1 && !state.loading) { Text("Previous") }
                OutlinedButton({ model.load(state.query, state.page + 1) }, Modifier.heightIn(min = 48.dp), enabled = state.hasNext && !state.loading) { Text("Next") }
            }
        }
        item(span = { GridItemSpan(2) }) { Hint("Faces from Zepp Explorer (ze.mmk.pw)") }
    }
}
