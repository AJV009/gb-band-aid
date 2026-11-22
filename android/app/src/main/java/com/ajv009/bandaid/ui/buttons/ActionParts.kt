package com.ajv009.bandaid.ui.buttons

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ajv009.bandaid.routing.Hook
import com.ajv009.bandaid.tree.Safety

private val COLOR_NAMES = mapOf<String?, String>(null to "Default colour", "#0061FE" to "Blue", "#21C96D" to "Green",
    "#7A4DFF" to "Purple", "#F9BF39" to "Amber", "#FE394E" to "Red")

/** Drop-down of saved servers (no "Nothing" choice); [selectedId] that no longer exists reads as removed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerDropdown(servers: List<Hook>, selectedId: String, onSelect: (Hook) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val shown = servers.firstOrNull { it.id == selectedId }?.label ?: if (selectedId.isBlank()) "Choose a server" else "Server removed, choose another"
    ExposedDropdownMenuBox(open, { open = it }) {
        OutlinedTextField(
            shown, {}, readOnly = true, singleLine = true, label = { Text("Server") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(open, { open = false }) {
            servers.forEach { s -> DropdownMenuItem({ Text(s.label) }, { onSelect(s); open = false }) }
            if (servers.isEmpty()) DropdownMenuItem({ Text("Add a server in Setup") }, {}, enabled = false)
        }
    }
}

/** Colour swatches (the first is the band's default tile colour) and the icon set, each tap-sized at 48 dp. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearancePicker(color: String?, icon: String?, onColor: (String?) -> Unit, onIcon: (String?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Colour", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BandIcons.colors.forEach { c ->
                Box(
                    Modifier.size(48.dp).selectable(selected = c == color, role = Role.RadioButton) { onColor(c) }
                        .semantics { contentDescription = COLOR_NAMES[c] ?: "Colour" },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(BandIcons.color(c))
                            .border(if (c == color) 3.dp else 1.dp, if (c == color) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
                    )
                }
            }
        }
        Text("Icon", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf<String?>(null) .plus(BandIcons.all.keys).forEach { name ->
                val on = name == icon
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .selectable(selected = on, role = Role.RadioButton) { onIcon(name) }
                        .semantics { contentDescription = "Icon " + (name ?: "none") },
                    contentAlignment = Alignment.Center,
                ) {
                    if (name == null) Text("None", style = MaterialTheme.typography.labelSmall)
                    else Icon(BandIcons.all.getValue(name), null, tint = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

/** Tap / Confirm / Hold; the warning (when a risky server action is set below hold) is the caller's job. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafetyPicker(safety: Safety, onSelect: (Safety) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("How to press it on the band", style = MaterialTheme.typography.labelLarge)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            Safety.entries.forEachIndexed { i, s ->
                SegmentedButton(safety == s, { onSelect(s) }, SegmentedButtonDefaults.itemShape(i, Safety.entries.size),
                    icon = { if (safety == s) Icon(Icons.Filled.Check, null) }) {
                    Text(when (s) { Safety.NONE -> "Tap"; Safety.CONFIRM -> "Confirm"; Safety.HOLD -> "Hold" })
                }
            }
        }
    }
}

/** GET / POST / PUT / DELETE as a row of choices. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MethodPicker(method: String, onSelect: (String) -> Unit) {
    val methods = listOf("GET", "POST", "PUT", "DELETE")
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        methods.forEachIndexed { i, m ->
            SegmentedButton(method == m, { onSelect(m) }, SegmentedButtonDefaults.itemShape(i, methods.size)) { Text(m, maxLines = 1) }
        }
    }
}
