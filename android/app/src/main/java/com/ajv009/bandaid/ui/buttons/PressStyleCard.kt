package com.ajv009.bandaid.ui.buttons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ajv009.bandaid.tree.PressStyle

/** The one setting for how every band button is pressed: hold twice (default) or hold once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PressStyleCard(style: PressStyle, onSelect: (PressStyle) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("How to press a button on the band", style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                PressStyle.entries.forEachIndexed { i, s ->
                    SegmentedButton(style == s, { onSelect(s) }, SegmentedButtonDefaults.itemShape(i, PressStyle.entries.size)) {
                        Text(if (s == PressStyle.HOLD2) "Hold twice" else "Hold once", maxLines = 1)
                    }
                }
            }
            Text(
                if (style == PressStyle.HOLD2) "Hold the button, then hold again when asked. Taps never press."
                else "One hold presses the button. Taps never press.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
