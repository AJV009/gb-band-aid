package com.ajv009.bandaid

import com.ajv009.bandaid.data.Delivery
import com.ajv009.bandaid.data.Entry
import com.ajv009.bandaid.data.Source
import com.ajv009.bandaid.tree.Action
import com.ajv009.bandaid.tree.Does
import com.ajv009.bandaid.tree.Folder
import com.ajv009.bandaid.tree.Tree
import com.ajv009.bandaid.trigger.Outcome
import com.ajv009.bandaid.trigger.PressLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Band presses become log entries with the label and the outcome, and nothing else. */
class PressLogTest {
    private val tree = Tree(2, Folder("root", "R", children = listOf(
        Action("a1", "Garage", does = Does.Webhook("s1", "POST", "/secret/path", "{\"k\":\"tok\"}")))))
    private val entries = mutableListOf<Entry>()
    private val log = PressLog({ tree }, { entries += it }, { 5000L })

    @Test fun successIsRecorded() {
        log.record("a1", Outcome(true, "", "Closed"), 420)
        val e = entries.single()
        assertEquals(Source.BAND_BUTTON, e.source)
        assertEquals("Garage", e.label)
        assertEquals(Delivery.SENT, e.delivery)
        assertEquals("Closed", e.serverReply)
        assertEquals(420L, e.durationMs)
        assertEquals(5000L, e.at)
    }

    @Test fun failureIsRecordedWithItsReason() {
        log.record("a1", Outcome.fail(Outcome.NO_ANSWER), 12_000)
        val e = entries.single()
        assertEquals(Delivery.FAILED, e.delivery)
        assertEquals("Server didn't answer", e.error)
        assertNull(e.serverReply)
    }

    @Test fun entryHoldsNoPathOrBody() {
        log.record("a1", Outcome(true, "", "ok"), 1)
        val json = entries.single().toJson().toString()
        assertTrue(!json.contains("secret") && !json.contains("tok"))
    }

    @Test fun unknownItemIsSkipped() {
        log.record("nope", Outcome(true, "", "x"), 1)
        assertTrue(entries.isEmpty())
    }
}
