package com.ajv009.bandaid

import com.ajv009.bandaid.band.BandMessage
import com.ajv009.bandaid.band.BandSession
import com.ajv009.bandaid.band.ReRegisterWorker
import com.ajv009.bandaid.tree.Folder
import com.ajv009.bandaid.tree.Safety
import com.ajv009.bandaid.tree.Tree
import com.ajv009.bandaid.trigger.Outcome
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Band messages and the session that answers them, with a fake runner and clock. */
class BandSessionTest {
    private val tree = Tree(5, Folder("root", "Band-Aid"))
    private var calls = mutableListOf<List<Any>>()
    private var now = 0L
    private val session = BandSession({ tree }, { id, v, via, n -> calls += listOf(id, v, via, n); Outcome(true, "Done", "ok") }) { now }

    private fun run(m: BandMessage) = runBlocking { session.onMessage(m) }

    @Test fun parseAndSerialise() {
        assertEquals(BandMessage.Hello(4), BandMessage.parse("{\"t\":\"hello\",\"v\":4}"))
        assertEquals(BandMessage.Press("a_x", 5, 9, Safety.HOLD), BandMessage.parse("{\"t\":\"press\",\"id\":\"a_x\",\"v\":5,\"n\":9,\"via\":\"hold\"}"))
        assertEquals(Safety.NONE, (BandMessage.parse("{\"t\":\"press\",\"id\":\"a\",\"v\":1,\"n\":1,\"via\":\"tap\"}") as BandMessage.Press).via)
        assertEquals(Safety.CONFIRM, (BandMessage.parse("{\"t\":\"press\",\"id\":\"a\",\"v\":1,\"n\":1,\"via\":\"confirm\"}") as BandMessage.Press).via)
        assertNull(BandMessage.parse("nonsense"))
        assertNull(BandMessage.parse("{\"t\":\"zzz\"}"))
        assertEquals("{\"t\":\"ok\"}", BandMessage.Ok.toJson())
        assertEquals("{\"t\":\"busy\",\"n\":2}", BandMessage.Busy(2).toJson())
        val r = org.json.JSONObject(BandMessage.Result(2, Outcome(false, "T", "Garage 🚗 गेट")).toJson())
        assertEquals("result", r.getString("t")); assertEquals(2, r.getInt("n")); assertEquals(false, r.getBoolean("ok"))
        assertEquals("Garage 🚗 गेट", r.getString("text"))
        val t = org.json.JSONObject(BandMessage.TreeMsg(tree).toJson())
        assertEquals("tree", t.getString("t")); assertEquals(5, t.getInt("v")); assertTrue(t.has("root"))
    }

    @Test fun helloSameVersion() = assertEquals(listOf<BandMessage>(BandMessage.Ok), run(BandMessage.Hello(5)))

    @Test fun helloOldVersion() = assertEquals(listOf<BandMessage>(BandMessage.TreeMsg(tree)), run(BandMessage.Hello(2)))

    @Test fun pressOldVersion() {
        val out = run(BandMessage.Press("a", 4, 1, Safety.NONE))
        assertEquals(listOf(BandMessage.Result(1, Outcome.fail(Outcome.STALE)), BandMessage.TreeMsg(tree)), out)
        assertTrue(calls.isEmpty())
    }

    @Test fun pressGivesBusyThenResult() {
        val out = run(BandMessage.Press("a", 5, 7, Safety.CONFIRM))
        assertEquals(listOf(BandMessage.Busy(7), BandMessage.Result(7, Outcome(true, "Done", "ok"))), out)
        assertEquals(listOf<Any>("a", 5, Safety.CONFIRM, 7), calls.single())
    }

    @Test fun duplicateSeqIgnored() {
        val p = BandMessage.Press("a", 5, 7, Safety.NONE)
        run(p)
        val second = run(p)
        assertEquals(listOf<BandMessage>(BandMessage.Result(7, Outcome(true, "Done", "ok"))), second)
        assertEquals(1, calls.size)
    }

    @Test fun cacheExpires() {
        val p = BandMessage.Press("a", 5, 7, Safety.NONE)
        run(p); now += 10 * 60_000L; run(p)
        assertEquals(2, calls.size)
    }

    @Test fun reRegisterOnSchedule() {
        assertEquals(15L, ReRegisterWorker.INTERVAL_MINUTES)
        assertEquals("keep", ReRegisterWorker.POLICY)
    }
}
