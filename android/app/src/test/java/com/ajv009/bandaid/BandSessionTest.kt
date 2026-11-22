package com.ajv009.bandaid

import com.ajv009.bandaid.band.BandMessage
import com.ajv009.bandaid.band.BandSession
import com.ajv009.bandaid.band.ReRegisterWorker
import com.ajv009.bandaid.tree.Folder
import com.ajv009.bandaid.tree.PressStyle
import com.ajv009.bandaid.tree.Tree
import com.ajv009.bandaid.trigger.Outcome
import androidx.work.ExistingPeriodicWorkPolicy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Band messages and the session that answers them, with a fake runner, clock and key source. */
class BandSessionTest {
    private val tree = Tree(5, Folder("root", "Band-Aid"))
    private var calls = mutableListOf<List<Any?>>()
    private var now = 0L
    private var keys = 0
    private var gate: CompletableDeferred<Unit>? = null
    private val ok = Outcome(true, "Done", "ok")
    private val session = BandSession({ tree }, { id, v, via, n -> calls += listOf(id, v, via, n); gate?.await(); ok }, { now }, { "key${keys++}" }, style = { style })
    private var style = PressStyle.HOLD2

    private fun run(m: BandMessage, verified: Boolean = false) = runBlocking { session.onMessage(m, verified) }
    private fun hello(): String = (run(BandMessage.Hello(5), true).single() as BandMessage.Ok).k
    private fun press(k: String, n: Int = 7, id: String = "a", v: Int = 5, via: PressStyle? = PressStyle.HOLD2) = BandMessage.Press(id, v, n, via, k)

    @Test fun parseAndSerialise() {
        assertEquals(BandMessage.Hello(4), BandMessage.parse("{\"t\":\"hello\",\"v\":4}"))
        assertEquals(BandMessage.Press("a_x", 5, 9, PressStyle.HOLD, "kk"), BandMessage.parse("{\"t\":\"press\",\"id\":\"a_x\",\"v\":5,\"n\":9,\"via\":\"hold\",\"k\":\"kk\"}"))
        assertEquals("", (BandMessage.parse("{\"t\":\"press\",\"id\":\"a\",\"v\":1,\"n\":1}") as BandMessage.Press).k)
        assertEquals(null, (BandMessage.parse("{\"t\":\"press\",\"id\":\"a\",\"v\":1,\"n\":1,\"via\":\"confirm\"}") as BandMessage.Press).via)
        assertNull(BandMessage.parse("nonsense"))
        assertNull(BandMessage.parse("{\"t\":\"zzz\"}"))
        assertEquals("{\"t\":\"ok\",\"k\":\"q\"}", BandMessage.Ok("q").toJson())
        assertEquals("{\"t\":\"busy\",\"n\":2}", BandMessage.Busy(2).toJson())
        val r = org.json.JSONObject(BandMessage.Result(2, Outcome(false, "T", "Garage 🚗 गेट")).toJson())
        assertEquals("Garage 🚗 गेट", r.getString("text")); assertEquals(false, r.getBoolean("ok"))
        val t = org.json.JSONObject(BandMessage.TreeMsg(tree, "q").toJson())
        assertEquals("tree", t.getString("t")); assertEquals(5, t.getInt("v")); assertEquals("q", t.getString("k")); assertTrue(t.has("root"))
    }

    @Test fun treeMessageCarriesPressStyle() {
        val t = org.json.JSONObject(BandMessage.TreeMsg(tree, "q", PressStyle.HOLD).toJson())
        assertEquals("hold", t.getString("press")); assertEquals(-5, t.getInt("v"))
        val d = org.json.JSONObject(BandMessage.TreeMsg(tree, "q").toJson())
        assertEquals("hold2", d.getString("press")); assertEquals(5, d.getInt("v"))
    }

    @Test fun viaMismatchRefusedWithFreshTree() {
        val k = hello()
        val out = run(press(k, via = PressStyle.HOLD))
        assertEquals(BandMessage.Result(7, Outcome.fail(Outcome.STALE)), out[0])
        assertEquals(BandMessage.TreeMsg(tree, k, PressStyle.HOLD2), out[1])
        assertTrue(calls.isEmpty())
        assertEquals(1, run(press(k, n = 8, via = null)).count { it is BandMessage.Result && it.outcome.text == Outcome.STALE })
    }

    @Test fun styleChangeRefreshesTheBand() {
        val k = hello()
        style = PressStyle.HOLD
        // a band still on hold2 says hello with v 5: the phone now offers the tree again, with the new style
        assertEquals(listOf<BandMessage>(BandMessage.TreeMsg(tree, "key1", PressStyle.HOLD)), run(BandMessage.Hello(5)))
        // and a press made under the old style is refused and answered with the fresh tree
        val out = run(press("key1", n = 9))
        assertEquals(Outcome.STALE, (out[0] as BandMessage.Result).outcome.text)
        assertEquals(PressStyle.HOLD, (out[1] as BandMessage.TreeMsg).press)
        assertTrue(calls.isEmpty())
        // a band that took the new tree (v -5, via hold) presses fine
        val k2 = (run(BandMessage.Hello(-5)).single() as BandMessage.Ok).k
        assertEquals(BandMessage.Result(7, ok), run(press(k2, v = -5, via = PressStyle.HOLD)).last())
        assertEquals(listOf<Any>("a", 5, PressStyle.HOLD, 7), calls.single())
    }

    @Test fun helloSameVersionGivesOkWithKey() = assertEquals(listOf<BandMessage>(BandMessage.Ok("key0")), run(BandMessage.Hello(5)))

    @Test fun helloOldVersionGivesTreeWithKey() = assertEquals(listOf<BandMessage>(BandMessage.TreeMsg(tree, "key0")), run(BandMessage.Hello(2)))

    @Test fun helloRotatesKey() {
        val first = hello(); val second = hello()
        assertNotEquals(first, second)
        val out = run(press(first))
        assertEquals(BandMessage.Result(7, Outcome.fail(Outcome.STALE)), out[0])
        assertTrue(calls.isEmpty())
    }

    @Test fun pressWithWrongOrMissingKeyRefused() {
        hello()
        for (k in listOf("", "nope")) {
            val out = run(press(k))
            assertEquals(listOf(BandMessage.Result(7, Outcome.fail(Outcome.STALE)), BandMessage.TreeMsg(tree, "key0")), out)
        }
        assertTrue(calls.isEmpty())
    }

    @Test fun pressOldVersion() {
        val k = hello()
        assertEquals(listOf(BandMessage.Result(1, Outcome.fail(Outcome.STALE)), BandMessage.TreeMsg(tree, k)), run(press(k, n = 1, v = 4)))
        assertTrue(calls.isEmpty())
    }

    @Test fun pressGivesBusyThenResult() {
        val k = hello()
        assertEquals(listOf(BandMessage.Busy(7), BandMessage.Result(7, ok)), run(press(k, via = PressStyle.HOLD2)))
        assertEquals(listOf<Any>("a", 5, PressStyle.HOLD2, 7), calls.single())
    }

    @Test fun duplicateSeqIgnored() {
        val k = hello(); run(press(k))
        assertEquals(listOf<BandMessage>(BandMessage.Result(7, ok)), run(press(k)))
        assertEquals(1, calls.size)
    }

    @Test fun relaunchedBandReusingSeqWithOtherButtonRuns() {
        val k = hello(); run(press(k, id = "a")); run(press(k, id = "b"))
        assertEquals(2, calls.size)
    }

    @Test fun cacheExpires() {
        val k = hello(); run(press(k)); now += 10 * 60_000L; run(press(k))
        assertEquals(2, calls.size)
    }

    @Test fun concurrentResendRunsOnce() = runBlocking {
        val k = hello(); gate = CompletableDeferred()
        val a = mutableListOf<BandMessage>(); val b = mutableListOf<BandMessage>()
        val j1 = launch { session.handle(press(k)) { a += it } }
        yield()
        val j2 = launch { session.handle(press(k)) { b += it } }
        yield(); gate!!.complete(Unit); j1.join(); j2.join()
        assertEquals(1, calls.size)
        assertEquals(BandMessage.Result(7, ok), a.last()); assertEquals(BandMessage.Result(7, ok), b.last())
    }

    @Test fun rateLimit() {
        val k = hello()
        for (n in 1..5) run(press(k, n = n))
        assertEquals(listOf<BandMessage>(BandMessage.Result(6, Outcome.fail(Outcome.SLOW_DOWN))), run(press(k, n = 6)))
        assertEquals(5, calls.size)
        now += 11_000L
        run(press(k, n = 7))
        assertEquals(6, calls.size)
    }

    @Test fun unverifiedHelloAlsoRotatesKey() {
        val k = hello()
        assertEquals(listOf<BandMessage>(BandMessage.Ok("key1")), run(BandMessage.Hello(5), false))
        assertEquals(BandMessage.Result(7, Outcome.fail(Outcome.STALE)), run(press(k))[0])
        assertEquals(listOf(BandMessage.Busy(8), BandMessage.Result(8, ok)), run(press("key1", n = 8)))
    }

    @Test fun staleRunSendsFreshTree() {
        val s = BandSession({ tree }, { _, _, _, _ -> Outcome.fail(Outcome.STALE) }, { now }, { "kk" })
        runBlocking { s.onMessage(BandMessage.Hello(5), true) }
        assertEquals(listOf(BandMessage.Busy(7), BandMessage.Result(7, Outcome.fail(Outcome.STALE)), BandMessage.TreeMsg(tree, "kk")),
            runBlocking { s.onMessage(press("kk")) })
    }

    @Test fun refusalsAreRateLimitedAndStopSendingTree() {
        hello()
        for (n in 1..5) assertEquals(2, run(press("bad", n = n)).size)
        assertEquals(listOf<BandMessage>(BandMessage.Result(6, Outcome.fail(Outcome.SLOW_DOWN))), run(press("bad", n = 6)))
        now += 11_000L
        assertEquals(2, run(press("bad", n = 7)).size)
    }

    @Test fun refusalsDoNotUseUpPressSlots() {
        val k = hello()
        for (n in 1..5) run(press("bad", n = n)); for (n in 1..4) run(press(k, n = 10 + n, v = 4))
        for (n in 1..5) run(press(k, n = 20 + n))
        assertEquals(5, calls.size)
    }

    @Test fun throwingSendDoesNotHangResends() = runBlocking {
        val k = hello(); var boom = true
        try { session.handle(press(k)) { if (boom && it is BandMessage.Busy) throw IllegalStateException("x") } } catch (e: IllegalStateException) { }
        boom = false
        val out = mutableListOf<BandMessage>()
        session.handle(press(k)) { out += it }
        assertEquals(BandMessage.Result(7, ok), out.last())
    }

    @Test fun helloIsRateLimited() {
        for (i in 1..5) assertEquals(1, run(BandMessage.Hello(2), true).size)
        assertTrue(run(BandMessage.Hello(2), true).isEmpty())
        now += 11_000L
        assertEquals(1, run(BandMessage.Hello(2), true).size)
    }

    @Test fun pressKeySurvivesRestart() {
        var saved: String? = null
        val first = BandSession({ tree }, { _, _, _, _ -> ok }, { now }, { "kk" }, { saved }, { saved = it })
        runBlocking { first.onMessage(BandMessage.Hello(5), true) }
        assertEquals("kk", saved)
        val second = BandSession({ tree }, { _, _, _, _ -> ok }, { now }, { "other" }, { saved }, { saved = it })
        assertEquals(listOf(BandMessage.Busy(7), BandMessage.Result(7, ok)), runBlocking { second.onMessage(press("kk")) })
        assertEquals(listOf<BandMessage>(BandMessage.Ok("other")), runBlocking { second.onMessage(BandMessage.Hello(5), false) })
    }

    @Test fun reRegisterOnSchedule() {
        assertEquals(15L, ReRegisterWorker.INTERVAL_MINUTES)
        assertEquals(ExistingPeriodicWorkPolicy.KEEP, ReRegisterWorker.POLICY)
    }
}
