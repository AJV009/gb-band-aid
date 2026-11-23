package com.ajv009.bandaid.ui.faces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ajv009.bandaid.App
import com.ajv009.bandaid.faces.FaceInstaller
import com.ajv009.bandaid.faces.FacesHub
import com.ajv009.bandaid.faces.ZeppFace
import com.ajv009.bandaid.ui.Hint
import com.ajv009.bandaid.ui.Page
import kotlinx.coroutines.launch

/** One store face: big preview, details and the Install button (it opens Gadgetbridge's installer, which asks for the final tap). */
@Composable
fun FaceDetail(hub: FacesHub, face: ZeppFace, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val app = App.get(ctx)
    val installer = remember { FaceInstaller(ctx.applicationContext, hub, app.zepp) { app.gb.allowedPackage() } }
    val scope = rememberCoroutineScope()
    var full by remember { mutableStateOf(face) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(face) { full = hub.detail(face) }
    val shot by rememberPreview(face.releaseId) { hub.preview(face) }
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text(full.name, style = MaterialTheme.typography.titleMedium)
        }
        Box(Modifier.width(200.dp)) {
            FaceTile(full.name, "${full.publisher} · v${full.version}", full.name, shot, 0, highlighted = false, onClick = {})
        }
        if (full.category.isNotEmpty()) Hint(full.category)
        if (full.description.isNotBlank()) Text(full.description, style = MaterialTheme.typography.bodyMedium)
        status?.let { Hint(it) }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
            Button(
                onClick = {
                    busy = true; status = "Downloading..."
                    scope.launch {
                        status = when (installer.install(full)) {
                            FaceInstaller.Result.OPENED -> "Tap Install in Gadgetbridge to put it on the band."
                            FaceInstaller.Result.RATE_LIMITED -> FacesHub.RATE_LIMITED
                            FaceInstaller.Result.FAILED -> "Could not download this face."
                        }
                        busy = false
                    }
                },
                enabled = !busy, modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 120.dp),
            ) { Text("Install") }
        }
    }
}
