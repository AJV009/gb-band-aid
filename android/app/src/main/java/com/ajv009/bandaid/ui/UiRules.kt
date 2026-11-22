package com.ajv009.bandaid.ui

import com.ajv009.bandaid.routing.Hook

/** Small screen decisions kept out of Compose so they can be unit-tested. */
object UiRules {
    /** "Webhook servers show up here once you add them" is only true while there are none. */
    fun showAddWebhookHint(hooks: List<Hook>): Boolean = hooks.none { it.kind == Hook.Kind.WEBHOOK }

    /** "Test now" asks first for a button the server marks risky (it runs at once, without the band's hold). */
    fun testNeedsConfirm(risky: Boolean): Boolean = risky
}
