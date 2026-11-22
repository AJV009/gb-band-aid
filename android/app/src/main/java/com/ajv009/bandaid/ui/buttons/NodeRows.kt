package com.ajv009.bandaid.ui.buttons

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.ajv009.bandaid.routing.Hook
import com.ajv009.bandaid.tree.Action
import com.ajv009.bandaid.tree.Does
import com.ajv009.bandaid.tree.Folder
import com.ajv009.bandaid.tree.Node
import com.ajv009.bandaid.tree.Label
import kotlin.math.roundToInt

private val ROW_HEIGHT = 64.dp

/** What the list does with a row. */
class RowActions(
    val open: (Node) -> Unit,
    val move: (Node) -> Unit,
    val delete: (Node) -> Unit,
    val edit: (Node) -> Unit,
    val reorder: (id: String, toIndex: Int) -> Unit,
)

/**
 * The items of one folder as fixed-height rows. The handle on the right drags a row up or down; the others
 * slide out of its way and the new place is saved on release. [problems] maps item id to why it can't work.
 */
@Composable
fun NodeRows(nodes: List<Node>, servers: List<Hook>, problems: Map<String, String>, actions: RowActions) {
    var dragging by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val rowPx = with(LocalDensity.current) { ROW_HEIGHT.toPx() }
    val from = nodes.indexOfFirst { it.id == dragging }
    val target = if (from < 0) -1 else (from + (offset / rowPx).roundToInt()).coerceIn(0, nodes.lastIndex)
    val currentNodes by rememberUpdatedState(nodes)
    val currentReorder by rememberUpdatedState(actions.reorder)
    Column {
        nodes.forEachIndexed { i, node ->
            val shift = when {
                from < 0 || node.id == dragging -> 0f
                target > from && i in (from + 1)..target -> -rowPx
                target < from && i in target until from -> rowPx
                else -> 0f
            }
            val handle = Modifier.pointerInput(node.id) {
                detectDragGestures(
                    onDragStart = { dragging = node.id; offset = 0f },
                    onDrag = { change, delta -> change.consume(); offset += delta.y },
                    onDragEnd = {
                        val idx = currentNodes.indexOfFirst { it.id == dragging }
                        val to = (idx + (offset / rowPx).roundToInt()).coerceIn(0, currentNodes.lastIndex)
                        val id = dragging
                        dragging = null; offset = 0f
                        if (id != null && idx >= 0 && to != idx) currentReorder(id, to)
                    },
                    onDragCancel = { dragging = null; offset = 0f },
                )
            }
            val lifted = node.id == dragging
            Box(
                Modifier.zIndex(if (lifted) 1f else 0f)
                    .graphicsLayer { translationY = if (lifted) offset else shift }
                    .then(if (lifted) Modifier.shadow(6.dp) else Modifier)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.takeIf { lifted } ?: Color.Transparent),
            ) { NodeRow(node, servers, problems[node.id], actions, handle, i, nodes.size) }
        }
    }
}

@Composable
private fun NodeRow(node: Node, servers: List<Hook>, problem: String?, actions: RowActions, handle: Modifier, index: Int, count: Int) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(ROW_HEIGHT)
            .clickable { if (node is Folder) actions.open(node) else actions.edit(node) }
            .alpha(if (node is Label) 0.55f else 1f)
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Badge(node)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(node.label.ifBlank { "Unnamed" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                problem?.replaceFirstChar { it.uppercase() } ?: subtitle(node, servers),
                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (node is Folder) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(handle.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.DragHandle, "Drag to reorder (or use Move up / Move down in the menu)", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
            DropdownMenu(menu, { menu = false }) {
                if (node !is Action) DropdownMenuItem({ Text(if (node is Label) "Rename" else "Rename or layout") }, { menu = false; actions.edit(node) })
                DropdownMenuItem({ Text("Move up") }, { menu = false; actions.reorder(node.id, index - 1) }, enabled = index > 0)
                DropdownMenuItem({ Text("Move down") }, { menu = false; actions.reorder(node.id, index + 1) }, enabled = index < count - 1)
                DropdownMenuItem({ Text("Move to…") }, { menu = false; actions.move(node) })
                DropdownMenuItem({ Text("Delete", color = MaterialTheme.colorScheme.error) }, { menu = false; actions.delete(node) })
            }
        }
    }
}

/** The round icon at the start of a row: the button's colour with its icon, or a folder. */
@Composable
private fun Badge(node: Node) {
    val action = node as? Action
    if (node is Label) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.TextFields, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        return
    }
    val bg = if (action == null) MaterialTheme.colorScheme.secondaryContainer else BandIcons.color(action.color)
    val fg = if (action == null) MaterialTheme.colorScheme.onSecondaryContainer else Color.White
    Box(Modifier.size(36.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        val custom = BandIcons.painter(action?.icon)
        if (custom != null) Icon(custom, null, tint = fg, modifier = Modifier.size(20.dp))
        else Icon(if (action == null) Icons.Filled.Folder else Icons.Filled.TouchApp, null, tint = fg, modifier = Modifier.size(20.dp))
    }
}

private fun subtitle(node: Node, servers: List<Hook>): String = when (node) {
    is Folder -> if (node.children.size == 1) "1 item" else "${node.children.size} items"
    is Label -> "Label, not pressable"
    is Action -> {
        val id = when (val d = node.does) { is Does.ServerAction -> d.serverId; is Does.Webhook -> d.serverId }
        servers.firstOrNull { it.id == id }?.label ?: "No server"
    }
}
