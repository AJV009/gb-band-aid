package com.ajv009.bandaid.ui.setup

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ajv009.bandaid.App
import com.ajv009.bandaid.band.GbLink
import com.ajv009.bandaid.band.GbLink.Status
import com.ajv009.bandaid.ui.Format
import com.ajv009.bandaid.ui.Hint
import com.ajv009.bandaid.ui.Section
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The band link: what Gadgetbridge needs from you (an address, a one-time Allow), the band's address, when the
 * band last spoke, and Re-register. Amber marks something to do; green means linked.
 */
@Composable
fun LinkCard() {
    val context = LocalContext.current
    val app = App.get(context)
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val status by app.gb.status.collectAsStateWithLifecycle()
    val targets by app.gb.targets.collectAsStateWithLifecycle()
    val pending by app.callers.pending.collectAsStateWithLifecycle()
    val allowed by app.callers.allowed.collectAsStateWithLifecycle()
    val last by app.bandActivity.lastMessage.collectAsStateWithLifecycle()
    var saves by remember { mutableIntStateOf(0) }
    val stored = remember(status, last, saves) { app.gb.bandAddress.orEmpty() }
    var address by remember(stored) { mutableStateOf(stored) }
    val linked = targets.filter { t -> allowed.any { it.pkg == t } }.ifEmpty { targets }

    Section("Band link") {
        val (headline, good) = when (status) {
            Status.NEEDS_ADDRESS -> "Band address needed" to false
            Status.NO_GADGETBRIDGE -> "Gadgetbridge not found" to false
            Status.ALLOW_GADGETBRIDGE -> "Allow Gadgetbridge" to false
            Status.SENT -> "Linked to ${linked.joinToString { it.removePrefix("nodomain.freeyourgadget.") }.ifBlank { "Gadgetbridge" }}" to true
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).background(if (good) Color(0xFF2E7D32) else Color(0xFFF9A825), CircleShape))
            Text(headline, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMedium)
        }
        pending.filter { it.pkg.startsWith(GbLink.GB_PREFIX) }.forEach { c ->
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(c.label, style = MaterialTheme.typography.bodyLarge)
                    Text(c.pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton({ app.callers.dismiss(c) }) { Text("Dismiss") }
                Button({ app.callers.allow(c); Thread { app.gb.register() }.start() }, Modifier.heightIn(min = 48.dp)) { Text("Allow") }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            OutlinedTextField(
                address, { address = it }, Modifier.weight(1f), label = { Text("Band address") }, placeholder = { Text("AA:BB:CC:DD:EE:FF") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
            )
            Button({ focus.clearFocus(); app.gb.setBandAddress(address.trim().uppercase()); saves++ }, Modifier.padding(top = 8.dp).heightIn(min = 48.dp),
                enabled = address.trim().uppercase() != stored) { Text("Save") }
        }
        if (status == Status.NEEDS_ADDRESS) Hint("Copy it from Gadgetbridge (your band's card). It is also kept from the band's first message.")
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (last == 0L) "No band message yet" else "Last band message ${Format.time(last)}",
                Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton({
                scope.launch {
                    withContext(Dispatchers.IO) { app.gb.register() }
                    Toast.makeText(context, when (app.gb.status.value) {
                        Status.NEEDS_ADDRESS -> "Band address needed first"
                        Status.NO_GADGETBRIDGE -> "Gadgetbridge not found"
                        Status.ALLOW_GADGETBRIDGE -> "Allow Gadgetbridge first"
                        Status.SENT -> "Registered again"
                    }, Toast.LENGTH_SHORT).show()
                }
            }, Modifier.heightIn(min = 48.dp)) { Text("Re-register") }
        }
    }
}
