package com.ajv009.bandaid.ui.buttons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ajv009.bandaid.routing.Hook
import com.ajv009.bandaid.tree.Action
import com.ajv009.bandaid.tree.Does
import com.ajv009.bandaid.tree.Folder
import com.ajv009.bandaid.tree.Safety
import com.ajv009.bandaid.tree.Tree
import com.ajv009.bandaid.trigger.Outcome
import com.ajv009.bandaid.trigger.PressRunner
import com.ajv009.bandaid.ui.Hint
import com.ajv009.bandaid.ui.UiRules
import kotlinx.coroutines.launch

/**
 * Edits one button: label, what it does (a server's own action or a webhook call), colour, icon and how to
 * press it. Lowering the safety of a risky server action only shows a warning. Test runs the draft for real
 * from the phone and shows the answer as the band would. [onDelete] is null for a button not saved yet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionEditor(
    initial: Action, servers: List<Hook>, onSave: (Action) -> Unit, onCancel: () -> Unit, onDelete: (() -> Unit)?,
) {
    val id = initial.id
    val sa = initial.does as? Does.ServerAction
    val wh = initial.does as? Does.Webhook
    var label by rememberSaveable(id) { mutableStateOf(initial.label) }
    var color by rememberSaveable(id) { mutableStateOf(initial.color) }
    var icon by rememberSaveable(id) { mutableStateOf(initial.icon) }
    var safety by rememberSaveable(id) { mutableStateOf(initial.safety) }
    var isServer by rememberSaveable(id) { mutableStateOf(wh == null) }
    var serverId by rememberSaveable(id) { mutableStateOf(sa?.serverId ?: wh?.serverId ?: "") }
    var actionId by rememberSaveable(id) { mutableStateOf(sa?.actionId ?: "") }
    var risky by rememberSaveable(id) { mutableStateOf(sa?.risky ?: false) }
    var method by rememberSaveable(id) { mutableStateOf(wh?.method ?: "POST") }
    var path by rememberSaveable(id) { mutableStateOf(wh?.path ?: "") }
    var body by rememberSaveable(id) { mutableStateOf(wh?.body ?: "") }
    var reply by rememberSaveable(id) { mutableStateOf(wh?.replyPath ?: "") }
    var autoLabel by rememberSaveable(id) { mutableStateOf("") }
    var confirmDelete by rememberSaveable(id) { mutableStateOf(false) }
    var confirmTest by rememberSaveable(id) { mutableStateOf(false) }
    var testing by rememberSaveable(id) { mutableStateOf(false) }
    var outcome by remember(id) { mutableStateOf<Outcome?>(null) }
    val scope = rememberCoroutineScope()
    val pool = if (isServer) servers.filter { it.kind == Hook.Kind.TRIGGER } else servers
    val server = servers.firstOrNull { it.id == serverId }

    fun draft(): Action = initial.copy(
        label = label.trim(), color = color, icon = icon, safety = safety,
        does = if (isServer) Does.ServerAction(serverId, actionId, risky)
        else Does.Webhook(serverId, method, path.trim(), body, reply.trim().ifEmpty { null }),
    )
    val ready = label.isNotBlank() && server != null && (!isServer || actionId.isNotBlank())

    /** Runs the current draft for real against its server. */
    fun runTest() {
        testing = true; outcome = null
        val a = draft()
        scope.launch {
            outcome = PressRunner({ Tree(1, Folder("root", "test", children = listOf(a))) }, { servers }).test(a.id)
            testing = false
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(label, { label = it }, label = { Text("Name on the band") }, placeholder = { Text("Lights") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(true to "Server action", false to "Webhook").forEachIndexed { i, (v, text) ->
                SegmentedButton(isServer == v, { if (isServer != v) { isServer = v; serverId = servers.firstOrNull { !v || it.kind == Hook.Kind.TRIGGER }?.id ?: ""; actionId = ""; outcome = null } },
                    SegmentedButtonDefaults.itemShape(i, 2)) { Text(text, maxLines = 1) }
            }
        }
        ServerDropdown(pool, serverId) { serverId = it.id; actionId = ""; outcome = null }
        if (pool.isEmpty()) Hint(if (isServer) "No trigger server yet. Add one in Setup, kind Trigger." else "No server yet. Add one in Setup.")
        if (isServer && server != null) ServerActionPicker(server, actionId) { a ->
            // The label follows the picked action until the user types their own
            val follow = label.isBlank() || label == autoLabel
            actionId = a.id; risky = a.risky; autoLabel = a.label
            if (follow) label = a.label
            if (a.risky && safety == Safety.NONE) safety = Safety.HOLD
        }
        if (!isServer) {
            MethodPicker(method) { method = it }
            OutlinedTextField(path, { path = it }, label = { Text("Path") }, placeholder = { Text("/api/webhook/lights") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            if (method != "GET") OutlinedTextField(body, { body = it }, label = { Text("JSON body") }, placeholder = { Text("{}") },
                minLines = 2, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(reply, { reply = it }, label = { Text("Reply to show") }, placeholder = { Text("Whole reply, or a path like \$.text") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        AppearancePicker(color, icon, { color = it }, { icon = it })
        SafetyPicker(safety) { safety = it }
        if (isServer && risky && safety != Safety.HOLD) Text(
            "The server marks this risky and a hold is the default. It's your call, but a stray touch can now run it.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(enabled = ready && !testing, modifier = Modifier.heightIn(min = 48.dp), onClick = {
                if (UiRules.testNeedsConfirm(safety, risky)) confirmTest = true else runTest()
            }) { Text("Test now") }
            if (testing) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            else Text("Runs it for real", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        outcome?.let { ResultPreview(it) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            onDelete?.let { TextButton({ confirmDelete = true }) { Text("Delete", color = MaterialTheme.colorScheme.error) } }
            Spacer(Modifier.weight(1f))
            TextButton(onCancel) { Text("Cancel") }
            Button({ onSave(draft()) }, enabled = ready, modifier = Modifier.heightIn(min = 48.dp)) { Text("Save") }
        }
    }
    if (confirmTest) AlertDialog(
        onDismissRequest = { confirmTest = false }, title = { Text("Run ${label.ifBlank { "this button" }} now?") },
        text = { Text("This is a risky button. Test now runs it for real, straight away, without the band's hold or confirm.") },
        confirmButton = { TextButton({ confirmTest = false; runTest() }) { Text("Run it") } },
        dismissButton = { TextButton({ confirmTest = false }) { Text("Cancel") } },
    )
    if (confirmDelete && onDelete != null) AlertDialog(
        onDismissRequest = { confirmDelete = false }, title = { Text("Delete ${label.ifBlank { "this button" }}?") },
        confirmButton = { TextButton({ confirmDelete = false; onDelete() }) { Text("Delete") } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("Cancel") } },
    )
}
