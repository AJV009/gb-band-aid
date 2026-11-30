package com.ajv009.bandaid.ui.faces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.ajv009.bandaid.faces.GbSupport

/**
 * Shown instead of an empty grid when Gadgetbridge never answered the face-list request: most likely a Gadgetbridge without
 * watchface support, watch-app messages off, or the band not connected. [onRetry] asks again; it is disabled while [asking].
 */
@Composable
fun NoAnswerCard(asking: Boolean, onRetry: () -> Unit) {
    val uri = LocalUriHandler.current
    Card(Modifier.fillMaxWidth().padding(top = 16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Gadgetbridge didn't answer", style = MaterialTheme.typography.titleMedium)
            Text(
                "Make sure the band is connected in Gadgetbridge. If it is, check that \"Allow watch app messages\" is on in the " +
                    "band's settings in Gadgetbridge, and that your Gadgetbridge build has watchface support (${GbSupport.WATCHFACE_PR}).",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("Browse faces still works: installs go through Gadgetbridge's normal installer.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRetry, enabled = !asking, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (asking) "Asking…" else "Retry") }
                TextButton(
                    onClick = { runCatching { uri.openUri(GbSupport.WATCHFACE_SUPPORT_URL) } },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Open ${GbSupport.WATCHFACE_PR}") }
            }
        }
    }
}
