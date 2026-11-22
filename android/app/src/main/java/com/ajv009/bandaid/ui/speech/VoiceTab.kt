package com.ajv009.bandaid.ui.speech

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ajv009.bandaid.ui.webhook.RoutesPage
import com.ajv009.bandaid.ui.webhook.WebhookPage
import com.ajv009.bandaid.ui.webhook.WebhookScreen

/** The two halves of the Voice tab. */
enum class VoicePart(val label: String) { SPEECH("Speech"), WEBHOOK("Webhook") }

/**
 * Voice tab: today's Speech screen and Webhook screens (with keyword routes as a sub-page of Webhook), unchanged
 * in behaviour. [openServers] jumps to the Servers list in Setup.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceTab(part: VoicePart, onPart: (VoicePart) -> Unit, page: WebhookPage, onPage: (WebhookPage) -> Unit, openServers: () -> Unit) {
    Column {
        if (page == WebhookPage.MAIN) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            VoicePart.entries.forEachIndexed { i, p ->
                SegmentedButton(part == p, { onPart(p) }, SegmentedButtonDefaults.itemShape(i, VoicePart.entries.size)) { Text(p.label) }
            }
        }
        when {
            part == VoicePart.SPEECH -> SpeechScreen()
            page == WebhookPage.MAIN -> WebhookScreen(open = onPage, openServers = openServers)
            else -> RoutesPage(onOpenHooks = openServers)
        }
    }
}
