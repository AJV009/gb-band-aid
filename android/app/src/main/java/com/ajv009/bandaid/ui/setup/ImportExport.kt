package com.ajv009.bandaid.ui.setup

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ajv009.bandaid.App
import com.ajv009.bandaid.data.Backup
import com.ajv009.bandaid.data.ImportResult
import com.ajv009.bandaid.data.Snapshot
import com.ajv009.bandaid.tree.Tree
import com.ajv009.bandaid.ui.Section
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Backup: write everything to a file you choose, or read one back. The file holds secrets in plain text. */
@Composable
fun ImportExport() {
    val context = LocalContext.current
    val app = App.get(context)
    var toImport by remember { mutableStateOf<ImportResult.Ok?>(null) }
    var confirmExport by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { write(context, uri, Backup.export(snapshot(app))) }
            toast(context, if (ok) "Backup saved" else "Couldn't write the file")
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val r = withContext(Dispatchers.IO) { read(context, uri)?.let { Backup.import(it, snapshot(app)) } ?: ImportResult.Refused(TOO_BIG) }
            when (r) {
                is ImportResult.Ok -> toImport = r
                is ImportResult.Refused -> toast(context, r.reason)
            }
        }
    }

    Section("Backup") {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, null, tint = Color(0xFFF9A825))
            Text(
                "The file holds your server secrets in plain text. Keep it somewhere private.",
                Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton({ open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, Modifier.heightIn(min = 48.dp)) { Text("Import") }
            OutlinedButton({ confirmExport = true }, Modifier.heightIn(min = 48.dp)) { Text("Export") }
        }
    }

    if (confirmExport) AlertDialog(
        onDismissRequest = { confirmExport = false },
        title = { Text("Export with secrets?") },
        text = { Text("Server secrets are written to the file as plain text. Anyone who gets the file can use them.") },
        confirmButton = {
            TextButton({
                confirmExport = false
                create.launch("bandaid-backup-" + SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date()) + ".json")
            }) { Text("Choose where to save") }
        },
        dismissButton = { TextButton({ confirmExport = false }) { Text("Cancel") } },
    )
    toImport?.let { ok ->
        AlertDialog(
            onDismissRequest = { toImport = null },
            title = { Text("Import this backup?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("This replaces:")
                    Backup.summary(ok).forEach { Text("· $it", style = MaterialTheme.typography.bodyMedium) }
                    Text("Allowed apps in the file are trusted from now on. Anything the file leaves out stays as it is.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton({ apply(app, ok); toImport = null; toast(context, "Imported") }) { Text("Import") } },
            dismissButton = { TextButton({ toImport = null }) { Text("Cancel") } },
        )
    }
}

private fun snapshot(app: App) = Snapshot(app.settings.current, app.trees.current, app.callers.allowed.value, app.history.entries.value)

/** Stores what the import replaced. The tree's version goes past the current one so the band notices the change. */
private fun apply(app: App, ok: ImportResult.Ok) {
    val s = ok.snapshot
    app.settings.update { s.settings }
    if ("callers" in ok.replaced) app.callers.replaceAllowed(s.callers)
    if ("tree" in ok.replaced) app.trees.update { Tree(maxOf(it.version + 1, s.tree.version), s.tree.root) }
    if ("history" in ok.replaced) app.history.replaceAll(s.history)
}

private fun write(context: Context, uri: Uri, text: String): Boolean = runCatching {
    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
}.isSuccess

private const val MAX_BYTES = 5 * 1024 * 1024
private const val TOO_BIG = "That file is too big or can't be read"

/** The file's text, or null when it can't be read or is over 5 MB. */
private fun read(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.openInputStream(uri)!!.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > MAX_BYTES) return@use null
        }
        out.toByteArray().decodeToString()
    }
}.getOrNull()

/** Shown on the main thread (callers run from the UI scope). */
private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
