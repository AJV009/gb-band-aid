package com.ajv009.bandaid.ui.buttons

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ajv009.bandaid.tree.Layout

/** Name and layout (rows or tiles) of a folder; used for a new folder and for editing one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderDialog(key: String, label: String, layout: Layout, isNew: Boolean, onSave: (String, Layout) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable(key) { mutableStateOf(label) }
    var lay by rememberSaveable(key) { mutableStateOf(layout) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "New folder" else "Folder") },
        text = {
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    Layout.entries.forEachIndexed { i, l ->
                        SegmentedButton(lay == l, { lay = l }, SegmentedButtonDefaults.itemShape(i, Layout.entries.size)) {
                            Text(if (l == Layout.ROWS) "Rows" else "Tiles")
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name.trim(), lay) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
