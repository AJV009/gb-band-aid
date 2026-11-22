package com.ajv009.bandaid.ui.buttons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ajv009.bandaid.routing.Hook
import com.ajv009.bandaid.trigger.RemoteAction
import com.ajv009.bandaid.trigger.TriggerClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** The last fetched action list of each trigger server, in memory; the button list uses it to flag "action gone". */
object ServerActions {
    private val flow = MutableStateFlow<Map<String, List<RemoteAction>>>(emptyMap())

    /** Server id to the actions it offered last time we asked. */
    val cache: StateFlow<Map<String, List<RemoteAction>>> = flow

    /** Fetches [server]'s list off the main thread and remembers a successful answer. */
    suspend fun fetch(server: Hook): Result<List<RemoteAction>> =
        withContext(Dispatchers.IO) { TriggerClient().list(server) }.also { r ->
            r.getOrNull()?.let { list -> flow.update { it + (server.id to list) } }
        }
}

/** The actions [server] offers, fetched live; pick one by tapping it. Risky ones carry a "risky" tag. */
@Composable
fun ServerActionPicker(server: Hook, selectedId: String, onPick: (RemoteAction) -> Unit) {
    var list by remember(server.id) { mutableStateOf(ServerActions.cache.value[server.id]) }
    var error by remember(server.id) { mutableStateOf<String?>(null) }
    var loading by remember(server.id) { mutableStateOf(false) }
    var attempt by remember(server.id) { mutableIntStateOf(0) }

    LaunchedEffect(server.id, server.url, server.token, attempt) {
        loading = true
        ServerActions.fetch(server)
            .onSuccess { list = it; error = null }
            .onFailure { error = it.message ?: "Server didn't answer" }
        loading = false
    }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Actions on ${server.label}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            IconButton(onClick = { attempt++ }) { Icon(Icons.Filled.Refresh, "Reload the list") }
        }
        error?.let { Text("$it. ${if (list != null) "Showing the last list." else ""}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            list?.forEach { a ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .selectable(selected = a.id == selectedId, role = Role.RadioButton, onClick = { onPick(a) }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = a.id == selectedId, onClick = null)
                    Text(a.label, Modifier.padding(start = 12.dp).weight(1f))
                    if (a.risky) Text("risky", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                }
            }
            if (list?.isEmpty() == true) Text("This server offers no actions.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
