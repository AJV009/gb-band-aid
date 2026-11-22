package com.ajv009.bandaid

import com.ajv009.bandaid.routing.Hook
import com.ajv009.bandaid.tree.Safety
import com.ajv009.bandaid.ui.UiRules
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Screen rules: when hints show and when "Test now" asks first. */
class UiRulesTest {
    private fun hook(kind: Hook.Kind) = Hook(id = kind.name, name = "S", url = "http://h/", token = "", kind = kind)

    @Test fun addWebhookHintOnlyWithoutWebhookServers() {
        assertTrue(UiRules.showAddWebhookHint(emptyList()))
        assertTrue(UiRules.showAddWebhookHint(listOf(hook(Hook.Kind.TRIGGER))))
        assertFalse(UiRules.showAddWebhookHint(listOf(hook(Hook.Kind.TRIGGER), hook(Hook.Kind.WEBHOOK))))
    }

    @Test fun testNowAsksForRiskyHoldOrConfirm() {
        assertFalse(UiRules.testNeedsConfirm(Safety.NONE, false))
        assertTrue(UiRules.testNeedsConfirm(Safety.HOLD, false))
        assertTrue(UiRules.testNeedsConfirm(Safety.CONFIRM, false))
        assertTrue(UiRules.testNeedsConfirm(Safety.NONE, true))
    }
}
