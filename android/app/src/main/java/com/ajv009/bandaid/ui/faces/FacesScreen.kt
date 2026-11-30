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
import com.ajv009.bandaid.faces.BuiltinFaces
import com.ajv009.bandaid.faces.FacesHub
import com.ajv009.bandaid.faces.GbSupport
import com.ajv009.bandaid.faces.LinkState
import com.ajv009.bandaid.ui.Hint

/** Where the Faces tab is; kept by the home screen so the top bar can show the title and Back. */
enum class FacesPage(val title: String?) { LIST(null), BROWSE("Browse faces"), DETAIL("Face") }

/** The Faces tab: the faces on the band, with Browse and install reached from the button at the top. */
@Composable
fun FacesScreen(page: FacesPage, onPage: (FacesPage) -> Unit) {
    val app = App.get(LocalContext.current)
    val browse = app.browse
    val selected by browse.state.collectAsStateWithLifecycle()
    val open = selected.selected
    when {
        page == FacesPage.DETAIL && open != null -> FaceDetail(app.faces, open)
        page != FacesPage.LIST -> BrowseScreen(app.faces, browse, onOpen = { browse.select(it); onPage(FacesPage.DETAIL) })
        else -> BandFaces(app.faces, onBrowse = { onPage(FacesPage.BROWSE) })
    }
}

/** What the empty grid tells the user, by what is actually missing. */
private fun emptyText(link: LinkState): Pair<String, String> = when (link) {
    LinkState.NO_GADGETBRIDGE -> "Gadgetbridge not found" to "Install Gadgetbridge, then pull down here."
    LinkState.NEEDS_ADDRESS -> "Band not linked yet" to "Open Band-Aid on the band once, or enter the band's address in Setup. Then pull down here."
    LinkState.NOT_ALLOWED -> "Gadgetbridge is not allowed yet" to "Allow it in Setup, then pull down here."
    LinkState.NO_ANSWER -> "No answer from Gadgetbridge" to "Is the band connected and watch-app messages switched on in Gadgetbridge? Then pull down here."
    else -> "Open Gadgetbridge and connect the band" to "Then pull down here to load the faces on the band."
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BandFaces(hub: FacesHub, onBrowse: () -> Unit) {
    val listing by hub.listing.collectAsStateWithLifecycle()
    val infos by hub.infos.collectAsStateWithLifecycle()
    val refreshing by hub.refreshing.collectAsStateWithLifecycle()
    val message by hub.message.collectAsStateWithLifecycle()
    val link by hub.link.collectAsStateWithLifecycle()
    val switching by hub.switching.collectAsStateWithLifecycle()
    val deleting by hub.deletingId.collectAsStateWithLifecycle()
    val busy by hub.busy.collectAsStateWithLifecycle()
    fun nameOf(f: BandFace) = BuiltinFaces.name(f.id) ?: infos[f.id]?.face?.name ?: f.gbName.ifEmpty { BuiltinFaces.hex(f.id) }
    var sheetFor by remember { mutableStateOf<BandFace?>(null) }
    var confirm by remember { mutableStateOf<Pair<BandFace, Int?>?>(null) } // the face and the fallback named in the dialog
    LaunchedEffect(Unit) { hub.request() }
    val faces = listing?.faces.orEmpty()
    PullToRefreshBox(isRefreshing = refreshing, onRefresh = hub::request, modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            GridCells.Adaptive(FACE_COLUMN), Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Text("On your band", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    message?.let { Hint(it) }
                    if (faces.isNotEmpty() && link != LinkState.OK && link != LinkState.UNKNOWN) Hint(emptyText(link).first)
                    OutlinedButton(onClick = onBrowse, Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 8.dp)) { Text("Browse faces") }
                }
            }
            if (GbSupport.showNoAnswerCard(faces.size, link)) item(span = { GridItemSpan(maxLineSpan) }) {
                NoAnswerCard(asking = refreshing, onRetry = hub::request)
            } else if (faces.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(vertical = 24.dp)) {
                    val (title, hint) = emptyText(link)
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Hint(hint)
                }
            }
            items(faces, key = { it.id }) { f ->
                val info = infos[f.id]
                val name = nameOf(f)
                val shot by rememberPreview(info?.preview) { info?.preview }
                FaceTile(
                    title = name, subtitle = if (deleting == f.id && switching == null) "Deleting..." else if (switching == f.id) "Switching..." else if (f.current) "Current" else BuiltinFaces.hex(f.id), placeholder = BuiltinFaces.hex(f.id),
                    bitmap = shot, drawable = builtinDrawable(f.id),
                    highlighted = f.current, onClick = { if (!f.current && !busy) hub.set(f.id) },
                    onLongClick = if (f.deletable) ({ sheetFor = f }) else null,
                )
            }
        }
    }
    sheetFor?.let { f ->
        ModalBottomSheet(onDismissRequest = { sheetFor = null }) {
            ListItem(
                headlineContent = { Text(if (busy) "Busy \u2014 wait for the band" else "Delete from band") },
                leadingContent = { Icon(Icons.Filled.Delete, null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.heightIn(min = 56.dp).clickable(enabled = !busy) { sheetFor = null; confirm = f to hub.fallbackFor(f.id) },
            )
        }
    }
    confirm?.let { (f, fbId) ->
        val name = nameOf(f)
        val fallback = if (f.current) fbId?.let { id -> faces.firstOrNull { it.id == id } } else null
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Delete $name?") },
            text = {
                Text(
                    if (f.current && fallback != null) "This is your current face. Band-Aid will switch to ${nameOf(fallback)} first, then delete it."
                    else "It is removed from the band. You can install it again from Browse.",
                )
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
            confirmButton = { TextButton(onClick = { hub.delete(f.id, fbId); confirm = null }) { Text("Delete") } },
        )
    }
}
