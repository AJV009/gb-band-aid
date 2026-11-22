package com.ajv009.bandaid.trigger

import com.ajv009.bandaid.data.Delivery
import com.ajv009.bandaid.data.Entry
import com.ajv009.bandaid.data.Source
import com.ajv009.bandaid.tree.Action
import com.ajv009.bandaid.tree.Tree
import java.util.UUID

/**
 * Turns band button presses into log entries: the button's label and what came of it. Only the label and the
 * outcome text are kept (fixed phrases or the server's own reply text), never a URL, secret or request body.
 */
class PressLog(
    private val tree: () -> Tree,
    private val add: (Entry) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** Records that [itemId] was pressed and ended in [outcome] after [tookMs]; unknown items are skipped. */
    fun record(itemId: String, outcome: Outcome, tookMs: Long) {
        val label = (tree().find(itemId) as? Action)?.label ?: return
        val text = outcome.text.take(300)
        add(Entry(
            id = UUID.randomUUID().toString(), at = clock(), source = Source.BAND_BUTTON, durationMs = tookMs,
            shown = text, delivery = if (outcome.ok) Delivery.SENT else Delivery.FAILED,
            serverReply = text.takeIf { outcome.ok && it.isNotBlank() }, error = text.takeIf { !outcome.ok },
            label = label,
        ))
    }
}
