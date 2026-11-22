package com.ajv009.bandaid.ui

import com.ajv009.bandaid.routing.Hook
import com.ajv009.bandaid.tree.Safety

/** Small screen decisions kept out of Compose so they can be unit-tested. */
object UiRules {
    /** "Webhook servers show up here once you add them" is only true while there are none. */
    fun showAddWebhookHint(hooks: List<Hook>): Boolean = hooks.none { it.kind == Hook.Kind.WEBHOOK }

    /** "Test now" asks first for a button that needs a hold or confirm on the band, or that the server marks risky. */
    fun testNeedsConfirm(safety: Safety, risky: Boolean): Boolean = risky || safety != Safety.NONE
}
