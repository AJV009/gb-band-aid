package com.ajv009.bandaid.ui.faces

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ajv009.bandaid.App
import com.ajv009.bandaid.faces.BandFace
import com.ajv009.bandaid.faces.BrowseModel
import com.ajv009.bandaid.faces.BuiltinFaces
import com.ajv009.bandaid.faces.FacesHub
import com.ajv009.bandaid.faces.ZeppFace
import com.ajv009.bandaid.ui.Hint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The Faces tab: the faces on the band, with Browse and install reached from the button at the top. */
@Composable
fun FacesScreen() {
    val app = App.get(LocalContext.current)
    val hub = app.faces
    val browse = remember { BrowseModel(app.zepp, CoroutineScope(SupervisorJob() + Dispatchers.IO)) }
    var detail by remember { mutableStateOf<ZeppFace?>(null) }
    var browsing by remember { mutableStateOf(false) }
    BackHandler(enabled = detail != null || browsing) { if (detail != null) detail = null else browsing = false }
    val open = detail
    when {
        open != null -> FaceDetail(hub, open, onBack = { detail = null })
        browsing -> BrowseScreen(hub, browse, onOpen = { detail = it }, onBack = { browsing = false })
        else -> BandFaces(hub, onBrowse = { browsing = true })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BandFaces(hub: FacesHub, onBrowse: () -> Unit) {
    val listing by hub.listing.collectAsStateWithLifecycle()
    val infos by hub.infos.collectAsStateWithLifecycle()
    val refreshing by hub.refreshing.collectAsStateWithLifecycle()
    val message by hub.message.collectAsStateWithLifecycle()
    var sheetFor by remember { mutableStateOf<BandFace?>(null) }
    var confirm by remember { mutableStateOf<BandFace?>(null) }
    LaunchedEffect(Unit) { hub.request() }
    val faces = listing?.faces.orEmpty()
    PullToRefreshBox(isRefreshing = refreshing, onRefresh = hub::request, modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            GridCells.Fixed(2), Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(2) }) {
                Column {
                    Text("On your band", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    message?.let { Hint(it) }
                    OutlinedButton(onClick = onBrowse, Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 8.dp)) { Text("Browse faces") }
                }
            }
            if (faces.isEmpty()) item(span = { GridItemSpan(2) }) {
                Column(Modifier.padding(vertical = 24.dp)) {
                    Text("Open Gadgetbridge and connect the band", style = MaterialTheme.typography.titleSmall)
                    Hint("Then pull down here to load the faces on the band.")
                }
            }
            items(faces, key = { it.id }) { f ->
                val info = infos[f.id]
                val name = BuiltinFaces.name(f.id) ?: info?.face?.name ?: f.gbName.ifEmpty { BuiltinFaces.hex(f.id) }
                val shot by rememberPreview(info?.preview) { info?.preview }
                FaceTile(
                    title = name, subtitle = if (f.current) "Current" else BuiltinFaces.hex(f.id), placeholder = BuiltinFaces.hex(f.id),
                    bitmap = shot, drawable = if (BuiltinFaces.isBuiltin(f.id)) drawableId(BuiltinFaces.drawableName(f.id)) else 0,
                    highlighted = f.current, onClick = { if (!f.current) hub.set(f.id) },
                    onLongClick = if (f.deletable) ({ sheetFor = f }) else null,
                )
            }
        }
    }
    sheetFor?.let { f ->
        ModalBottomSheet(onDismissRequest = { sheetFor = null }) {
            ListItem(
                headlineContent = { Text("Delete from band") },
                leadingContent = { Icon(Icons.Filled.Delete, null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.heightIn(min = 56.dp).clickable { sheetFor = null; confirm = f },
            )
        }
    }
    confirm?.let { f ->
        val name = infos[f.id]?.face?.name ?: f.gbName.ifEmpty { BuiltinFaces.hex(f.id) }
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Delete $name?") },
            text = { Text("It is removed from the band. You can install it again from Browse.") },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
            confirmButton = { TextButton(onClick = { hub.delete(f.id); confirm = null }) { Text("Delete") } },
        )
    }
}
