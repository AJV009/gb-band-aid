package com.ajv009.bandaid.ui.buttons

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ajv009.bandaid.tree.Folder
import com.ajv009.bandaid.tree.Node
import com.ajv009.bandaid.tree.Tree

/** Folders that [node] could move into, with their depth: not itself or anything under it. */
internal fun moveTargets(tree: Tree, node: Node): List<Pair<Folder, Int>> {
    fun walk(f: Folder, depth: Int): List<Pair<Folder, Int>> =
        if (f.id == node.id) emptyList()
        else listOf(f to depth) + f.children.filterIsInstance<Folder>().flatMap { walk(it, depth + 1) }
    return walk(tree.root, 0)
}

/** "Move to…": the folder tree as a list; the folder the item is already in is shown but can't be picked. */
@Composable
fun MovePicker(tree: Tree, node: Node, onPick: (folderId: String) -> Unit, onDismiss: () -> Unit) {
    val here = tree.parentOf(node.id)?.id
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move ${node.label.ifBlank { "item" }} to") },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                moveTargets(tree, node).forEach { (f, depth) ->
                    val isHere = f.id == here
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = !isHere) { onPick(f.id) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(Modifier.width((depth * 16).dp))
                        Icon(Icons.Filled.Folder, null, tint = if (isHere) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary)
                        Text(
                            f.label.ifBlank { "Unnamed" } + if (isHere) "  (here)" else "",
                            Modifier.padding(start = 12.dp),
                            color = if (isHere) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
