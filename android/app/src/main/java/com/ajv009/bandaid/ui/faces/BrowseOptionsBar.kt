package com.ajv009.bandaid.ui.faces

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ajv009.bandaid.faces.SearchOptions
import com.ajv009.bandaid.faces.SortBy
import com.ajv009.bandaid.faces.ZeppCategory

/** Sort menu, ascending / descending toggle and category picker of Browse; any change reloads page 1 through [onChange]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowseOptionsBar(options: SearchOptions, categories: List<ZeppCategory>, onChange: (SearchOptions) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box {
            OutlinedButton({ menu = true }, Modifier.heightIn(min = 48.dp)) { Text("Sort: ${options.sort.label}") }
            DropdownMenu(menu, { menu = false }) {
                SortBy.entries.forEach { s ->
                    DropdownMenuItem({ Text(s.label) }, { menu = false; onChange(options.copy(sort = s)) }, Modifier.heightIn(min = 48.dp))
                }
            }
        }
        OutlinedButton({ onChange(options.copy(desc = !options.desc)) }, Modifier.heightIn(min = 48.dp)) {
            Icon(if (options.desc) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward, null, Modifier.padding(end = 6.dp))
            Text(options.sort.directionLabel(options.desc))
        }
        if (categories.isNotEmpty()) {
            val n = options.categories.size
            OutlinedButton({ picking = true }, Modifier.heightIn(min = 48.dp)) { Text(if (n == 0) "Categories" else "Categories ($n)") }
        }
    }
    if (picking) CategoryDialog(options.categories, categories, { picking = false }) { onChange(options.copy(categories = it)) }
}

@Composable
private fun CategoryDialog(chosen: Set<String>, all: List<ZeppCategory>, onClose: () -> Unit, onDone: (Set<String>) -> Unit) {
    var picked by remember { mutableStateOf(chosen) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Categories") },
        text = {
            LazyColumn {
                items(all, key = { it.id }) { c ->
                    val on = c.id in picked
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { picked = if (on) picked - c.id else picked + c.id },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(on, onCheckedChange = null)
                        Text(c.label, Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        dismissButton = { TextButton({ onDone(emptySet()); onClose() }) { Text("Clear") } },
        confirmButton = { TextButton({ onDone(picked); onClose() }) { Text("Done") } },
    )
}
