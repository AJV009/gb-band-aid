package com.ajv009.bandaid.ui.buttons

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ajv009.bandaid.App
import com.ajv009.bandaid.tree.Action
import com.ajv009.bandaid.tree.Does
import com.ajv009.bandaid.tree.Folder
import com.ajv009.bandaid.tree.Label
import com.ajv009.bandaid.tree.Layout
import com.ajv009.bandaid.tree.Node
import com.ajv009.bandaid.tree.Tree
import com.ajv009.bandaid.ui.Hint
import com.ajv009.bandaid.ui.Page

private const val ROOT = "root"

/** The Buttons tab: one folder at a time with a breadcrumb, its items, add buttons and a preview of the band's screen. */
@Composable
fun ButtonsScreen() {
    val app = App.get(LocalContext.current)
    val tree by app.trees.state.collectAsStateWithLifecycle()
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val known by ServerActions.cache.collectAsStateWithLifecycle()
    var folderId by rememberSaveable { mutableStateOf(ROOT) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingIsNew by rememberSaveable { mutableStateOf(false) }
    var folderDialog by rememberSaveable { mutableStateOf<String?>(null) } // "new", or the id being edited
    var labelDialog by rememberSaveable { mutableStateOf<String?>(null) } // "new", or the id being edited
    var moveId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }

    val folder = tree.find(folderId) as? Folder ?: tree.root
    val editing = editingId?.let { id -> (tree.find(id) as? Action) ?: if (editingIsNew) newAction(id, settings.hooks) else null }
    val up = tree.parentOf(folder.id)
    BackHandler(enabled = editing != null) { editingId = null }
    BackHandler(enabled = editing == null && up != null) { folderId = up!!.id }

    if (editing != null) {
        Page {
            Text(if (editingIsNew) "New button" else "Edit button", style = MaterialTheme.typography.titleLarge)
            Card(Modifier.fillMaxWidth()) {
                Box(Modifier.padding(16.dp)) {
                    ActionEditor(editing, settings.hooks,
                        onSave = { a ->
                            app.trees.update { if (editingIsNew) it.add(folder.id, a) else it.update(a) }
                            editingId = null
                        },
                        onCancel = { editingId = null },
                        onDelete = if (editingIsNew) null else ({ app.trees.update { it.remove(editing.id) }; editingId = null }))
                }
            }
        }
        return
    }

    val problems = tree.problems(settings.hooks, known.mapValues { e -> e.value.map { it.id }.toSet() })
    Page {
        Crumbs(tree, folder, onGo = { folderId = it }, onEdit = { folderDialog = folder.id })
        Card(Modifier.fillMaxWidth()) {
            if (folder.children.isEmpty()) Hint("Nothing here yet. Add a button or a folder.")
            else NodeRows(folder.children, settings.hooks, problems, RowActions(
                open = { folderId = it.id },
                move = { moveId = it.id },
                delete = { deleteId = it.id },
                edit = { n -> if (n is Folder) folderDialog = n.id else if (n is Label) labelDialog = n.id else { editingIsNew = false; editingId = n.id } },
                reorder = { id, to -> app.trees.update { it.move(id, folder.id, to) } },
            ))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton({ folderDialog = "new" }) { Icon(Icons.Filled.CreateNewFolder, null); Text("  Folder") }
            OutlinedButton({ labelDialog = "new" }) { Text("Label") }
            Button({ editingIsNew = true; editingId = Tree.newId() }) { Icon(Icons.Filled.Add, null); Text("  Button") }
        }
        if (settings.hooks.isEmpty()) Hint("A button needs a server. Add one under Setup.")
        PressStyleCard(settings.pressStyle) { st -> app.settings.update { it.copy(pressStyle = st) } }
        Text("On the band", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, top = 12.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { BandPreview(folder) }
    }

    folderDialog?.let { key ->
        val existing = if (key == "new") null else tree.find(key) as? Folder
        FolderDialog(key, existing?.label ?: "", existing?.layout ?: Layout.ROWS, isNew = existing == null,
            onSave = { name, layout ->
                if (existing == null) app.trees.update { it.add(folder.id, Folder(Tree.newId(), name, layout)) }
                else app.trees.update { it.update(existing.copy(label = name, layout = layout)) }
                folderDialog = null
            }, onDismiss = { folderDialog = null })
    }
    labelDialog?.let { key ->
        val existing = if (key == "new") null else tree.find(key) as? Label
        LabelDialog(key, existing?.label ?: "", isNew = existing == null,
            onSave = { text ->
                if (existing == null) app.trees.update { it.add(folder.id, Label(Tree.newId(), text)) }
                else app.trees.update { it.update(existing.copy(label = text)) }
                labelDialog = null
            }, onDismiss = { labelDialog = null })
    }
    moveId?.let { id -> tree.find(id)?.let { node ->
        MovePicker(tree, node, onPick = { dest -> app.trees.update { it.move(id, dest, Int.MAX_VALUE) }; moveId = null }, onDismiss = { moveId = null })
    } }
    deleteId?.let { id -> tree.find(id)?.let { node ->
        val n = countBelow(node)
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text("Delete ${node.label.ifBlank { "this item" }}?") },
            text = if (n > 0) { { Text("This also deletes the $n ${if (n == 1) "item" else "items"} inside it.") } } else null,
            confirmButton = { TextButton({ app.trees.update { it.remove(id) }; deleteId = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ deleteId = null }) { Text("Cancel") } },
        )
    } }
}

/** Everything inside [node], all levels. */
private fun countBelow(node: Node): Int = (node as? Folder)?.children?.sumOf { 1 + countBelow(it) } ?: 0

private fun newAction(id: String, servers: List<com.ajv009.bandaid.routing.Hook>) =
    Action(id, "", does = Does.ServerAction(servers.firstOrNull { it.kind == com.ajv009.bandaid.routing.Hook.Kind.TRIGGER }?.id ?: "", ""))

/** Root > Garage > ...: tap a crumb to go there; the pencil edits the folder you're in. */
@Composable
private fun Crumbs(tree: Tree, folder: Folder, onGo: (String) -> Unit, onEdit: () -> Unit) {
    val chain = generateSequence(folder as Folder?) { tree.parentOf(it.id) }.toList().reversed()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            chain.forEachIndexed { i, f ->
                if (i > 0) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                val last = i == chain.lastIndex
                TextButton(onClick = { if (!last) onGo(f.id) }) {
                    Text(f.label.ifBlank { "Unnamed" }, style = if (last) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge, maxLines = 1)
                }
            }
        }
        IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, "Rename this folder or change its layout") }
    }
}
