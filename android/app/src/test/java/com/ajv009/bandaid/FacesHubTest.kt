package com.ajv009.bandaid

import com.ajv009.bandaid.faces.BrowseModel
import com.ajv009.bandaid.faces.Cancel
import com.ajv009.bandaid.faces.FaceCache
import com.ajv009.bandaid.faces.FaceCommands
import com.ajv009.bandaid.faces.FaceListing
import com.ajv009.bandaid.faces.FacesHub
import com.ajv009.bandaid.faces.GbSupport
import com.ajv009.bandaid.faces.ImageLoader
import com.ajv009.bandaid.faces.LinkState
import com.ajv009.bandaid.faces.NetReply
import com.ajv009.bandaid.faces.RateLimitedException
import com.ajv009.bandaid.faces.Sent
import com.ajv009.bandaid.faces.ZeppClient
import com.ajv009.bandaid.faces.ZeppNet
import java.io.File
import java.nio.file.Files
import java.util.Collections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private val PNG = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 0)

/** Scripted network: [code] answers every call, [calls] lists the URLs asked, [delayMs] makes each call slow. */
private class FakeNet(var code: Int = 200, var delayMs: Long = 0, var retryAfter: Int = 0, var unknown: Boolean = false) : ZeppNet {
    val calls: MutableList<String> = Collections.synchronizedList(mutableListOf())
    override fun get(url: String, maxBytes: Int, cancel: Cancel?): NetReply {
        calls += url
        if (delayMs > 0) Thread.sleep(delayMs)
        val body = when {
            "discover/search" in url -> (if (unknown) "[]" else fixture("discover.json")).toByteArray()
            "app/info" in url -> fixture("info.json").toByteArray()
            else -> PNG
        }
        return NetReply(code, body, retryAfter)
    }
    override fun postJson(url: String, json: String): NetReply {
        calls += url
        return NetReply(code, fixture("search.json").toByteArray(), retryAfter)
    }
}

private class FakeCommands(var result: Sent = Sent.SENT) : FaceCommands {
    val sent = mutableListOf<String>()
    private fun go(s: String) = result.also { if (it == Sent.SENT) sent += s }
    override fun request() = go("request")
    override fun set(id: Int) = go("set $id")
    override fun delete(id: Int) = go("delete $id")
}

/** The Faces state holder with a fake network, fake Gadgetbridge and real files in a temp folder. */
class FacesHubTest {
    private val ON_TIME = 1039400
    private fun tmp(): File = Files.createTempDirectory("faces").toFile()
    private fun listing(vararg ids: Int, current: Int = -1) =
        FaceListing.from("AA:BB", ids, current, Array(ids.size) { "1.0" }, Array(ids.size) { "" })!!

    private class Rig(net: FakeNet, dir: File, val cmds: FakeCommands = FakeCommands(), debounce: Long = 0, answer: Long = 8_000) {
        val job: Job = SupervisorJob()
        val client = ZeppClient(net, pauseMs = 0)
        val hub = FacesHub(cmds, client, ImageLoader(net), FaceCache(dir), CoroutineScope(job + Dispatchers.IO), answer, debounce, 50)
        /** Waits until every launched job has finished. */
        fun settle() = runBlocking {
            while (job.children.any { it.isActive }) { job.children.filter { it.isActive }.forEach { it.join() } }
        }
    }

    @Test fun threeBroadcastsCostOneLookupPerId() {
        val net = FakeNet(delayMs = 120); val r = Rig(net, tmp(), debounce = 60)
        val l = listing(ON_TIME, 107013)
        r.hub.onListing(l); Thread.sleep(20); r.hub.onListing(l); Thread.sleep(20); r.hub.onListing(l)
        r.settle()
        // fixture answers every query with the same face, so the second id is "not found" - but it is asked once
        assertEquals(2, net.calls.count { "discover/search" in it })
        assertEquals(1, net.calls.count { "query=$ON_TIME" in it })
    }

    @Test fun broadcastDuringALookupDoesNotRestartIt() {
        val net = FakeNet(delayMs = 300); val r = Rig(net, tmp())
        r.hub.onListing(listing(ON_TIME)); Thread.sleep(150) // lookup in flight
        r.hub.onListing(listing(ON_TIME)); r.settle()
        assertEquals(1, net.calls.count { "discover/search" in it })
        assertEquals("ON time", r.hub.infos.value[ON_TIME]!!.face!!.name)
        assertNotNull(r.hub.infos.value[ON_TIME]!!.preview)
    }

    @Test fun cacheHitAvoidsNetworkInANewInstance() {
        val dir = tmp(); val net = FakeNet()
        val first = Rig(net, dir); first.hub.onListing(listing(ON_TIME)); first.settle()
        assertEquals(2, net.calls.size) // one lookup, one preview
        val net2 = FakeNet(); val second = Rig(net2, dir)
        second.hub.onListing(listing(ON_TIME, 0x2CF1)); second.settle()
        assertTrue("no calls expected, got ${net2.calls}", net2.calls.isEmpty())
        assertEquals("ON time", second.hub.infos.value[ON_TIME]!!.face!!.name)
    }

    @Test fun notFoundIsRememberedOnDisk() {
        val dir = tmp(); val net = FakeNet(unknown = true)
        val a = Rig(net, dir); a.hub.onListing(listing(555)); a.settle()
        assertEquals(1, net.calls.size)
        val net2 = FakeNet(unknown = true); val b = Rig(net2, dir)
        b.hub.onListing(listing(555)); b.settle()
        assertTrue("asked again: ${net2.calls}", net2.calls.isEmpty())
        assertNull(b.hub.infos.value[555])
    }

    @Test fun failedPreviewIsNotRetriedAtOnce() {
        val dir = tmp(); val net = FakeNet(); val r = Rig(net, dir)
        r.hub.onListing(listing(ON_TIME)); r.settle()
        File(dir, "preview").listFiles()!!.filter { it.name.endsWith(".png") }.forEach { it.delete() }
        val net2 = FakeNet(code = 404); val r2 = Rig(net2, dir)
        r2.hub.onListing(listing(ON_TIME)); r2.settle()
        val first = net2.calls.size
        r2.hub.onListing(listing(ON_TIME)); r2.settle()
        assertEquals("second pass makes no new calls", first, net2.calls.size)
    }

    @Test fun rateLimitBacksOffAndKeepsTheMessage() {
        val dir = tmp(); val net = FakeNet(); val r = Rig(net, dir)
        r.hub.onListing(listing(ON_TIME)); r.settle()
        net.code = 429; net.calls.clear()
        r.hub.onListing(listing(ON_TIME, 107013)); r.settle()
        assertEquals(FacesHub.RATE_LIMITED, r.hub.message.value)
        assertEquals("cached face survives", "ON time", r.hub.infos.value[ON_TIME]!!.face!!.name)
        assertEquals(1, net.calls.size)
        r.hub.onListing(listing(ON_TIME, 107013)); r.settle() // GB's next broadcast
        assertEquals("no network while blocked", 1, net.calls.size)
        assertEquals("message stays", FacesHub.RATE_LIMITED, r.hub.message.value)
    }

    @Test fun clientBlocksUntilBackoffOrRetryAfterEnds() {
        var now = 1_000_000L
        val net = FakeNet(code = 429, retryAfter = 1800)
        val c = ZeppClient(net, pauseMs = 0, backoffMs = 600_000, clock = { now })
        runBlocking {
            try { c.lookup(1); fail() } catch (e: RateLimitedException) { }
            assertTrue(c.blocked)
            net.code = 200
            now += 1_000_000 // past the 10 minute default, inside Retry-After
            try { c.lookup(1); fail() } catch (e: RateLimitedException) { }
            assertEquals(1, net.calls.size)
            now += 1_000_000
            assertEquals(ON_TIME, c.lookup(ON_TIME)!!.builtinId)
        }
    }

    @Test fun setWaitsForGadgetbridgeAndTimeoutSaysNoAnswer() {
        val r = Rig(FakeNet(), tmp(), answer = 80)
        r.hub.onListing(listing(0x2CF1, 0x2CF2, current = 0x2CF1))
        r.hub.set(0x2CF2)
        assertEquals("outline stays until GB confirms", 0x2CF1, r.hub.listing.value!!.currentId)
        assertEquals(0x2CF2, r.hub.switching.value)
        Thread.sleep(300); r.settle()
        assertEquals(LinkState.NO_ANSWER, r.hub.link.value)
        assertNull(r.hub.switching.value)
        r.hub.set(0x2CF2); r.hub.onListing(listing(0x2CF1, 0x2CF2, current = 0x2CF2)); r.settle()
        assertEquals(0x2CF2, r.hub.listing.value!!.currentId)
        assertEquals(LinkState.OK, r.hub.link.value)
    }

    @Test fun unansweredRequestShowsTheNoAnswerCardUntilAListArrives() {
        val r = Rig(FakeNet(), tmp(), answer = 80)
        r.hub.request()
        assertTrue(r.hub.refreshing.value)
        assertFalse("not before the timeout", GbSupport.showNoAnswerCard(0, r.hub.link.value))
        Thread.sleep(250); r.settle()
        assertEquals(LinkState.NO_ANSWER, r.hub.link.value); assertEquals(false, r.hub.refreshing.value)
        assertTrue(GbSupport.showNoAnswerCard(r.hub.listing.value?.faces?.size ?: 0, r.hub.link.value))
        r.hub.request() // Retry
        r.hub.onListing(listing(0x2CF1, current = 0x2CF1)); r.settle()
        assertFalse(GbSupport.showNoAnswerCard(r.hub.listing.value!!.faces.size, r.hub.link.value))
        assertFalse("faces already shown: only a hint, no card", GbSupport.showNoAnswerCard(1, LinkState.NO_ANSWER))
    }

    @Test fun stillDeletingIsClearedOnSuccessAndTheRateLimitComesBack() {
        val net = FakeNet(); val r = Rig(net, tmp(), debounce = 600_000, answer = 5_000) // no preview lookups in this test
        r.hub.onListing(listing(0x2CF1, ON_TIME, current = 0x2CF1))
        r.hub.delete(ON_TIME)
        r.hub.onListing(listing(0x2CF1, ON_TIME, current = 0x2CF1)); Thread.sleep(200)
        assertEquals(FacesHub.STILL_DELETING, r.hub.message.value)
        net.code = 429; runCatching { runBlocking { r.client.search("", 1) } } // Browse hits the rate limit meanwhile
        assertTrue(r.client.blocked)
        r.hub.onListing(listing(0x2CF1, current = 0x2CF1)) // deleted
        assertEquals(FacesHub.RATE_LIMITED, r.hub.message.value)
        assertEquals(false, r.hub.busy.value)
    }

    @Test fun stillDeletingNeverHidesTheRateLimit() {
        val net = FakeNet(code = 429); val r = Rig(net, tmp(), answer = 5_000)
        r.hub.onListing(listing(0x2CF1, ON_TIME, current = 0x2CF1))
        var waited = 0
        while (r.hub.message.value != FacesHub.RATE_LIMITED && waited < 2_000) { Thread.sleep(20); waited += 20 }
        assertEquals(FacesHub.RATE_LIMITED, r.hub.message.value)
        r.hub.delete(ON_TIME)
        r.hub.onListing(listing(0x2CF1, ON_TIME, current = 0x2CF1)); Thread.sleep(200)
        assertEquals(FacesHub.RATE_LIMITED, r.hub.message.value)
        r.hub.onListing(listing(0x2CF1, current = 0x2CF1))
        assertEquals(FacesHub.RATE_LIMITED, r.hub.message.value)
    }

    @Test fun commandFailuresMapToDistinctLinkStates() {
        val r = Rig(FakeNet(), tmp())
        for ((sent, state) in listOf(Sent.NEEDS_ADDRESS to LinkState.NEEDS_ADDRESS, Sent.NO_GADGETBRIDGE to LinkState.NO_GADGETBRIDGE, Sent.NOT_ALLOWED to LinkState.NOT_ALLOWED)) {
            r.cmds.result = sent; r.hub.request()
            assertEquals(state, r.hub.link.value); assertEquals(false, r.hub.refreshing.value)
        }
    }

    @Test fun deleteStillListedAtTheDeadlineSaysSo() {
        val r = Rig(FakeNet(), tmp(), answer = 150)
        r.hub.onListing(listing(0x2CF1, ON_TIME, current = 0x2CF1)); r.settle()
        r.hub.delete(0x2CF1) // built-in: refused, nothing sent
        assertTrue(r.cmds.sent.isEmpty())
        r.hub.delete(ON_TIME)
        r.hub.onListing(listing(0x2CF1, ON_TIME, current = 0x2CF1)); Thread.sleep(300); r.settle()
        assertEquals(FacesHub.DELETE_FAILED, r.hub.message.value)
        r.hub.delete(ON_TIME)
        r.hub.onListing(listing(0x2CF1, current = 0x2CF1)); Thread.sleep(200); r.settle()
        assertNull(r.hub.message.value)
    }

    @Test fun browsePagingKeepsTheShownPageOnFailure() {
        val net = FakeNet(); val client = ZeppClient(net, pauseMs = 0, backoffMs = 0)
        val job = SupervisorJob(); val m = BrowseModel(client, CoroutineScope(job + Dispatchers.IO))
        fun wait() = runBlocking { job.children.toList().forEach { it.join() } }
        m.load("pixel", 1); wait()
        assertEquals(3, m.state.value.items.size); assertEquals(1, m.state.value.page)
        net.code = 500
        m.load("pixel", 2); wait()
        assertEquals("page label matches the items", 1, m.state.value.page)
        assertEquals(3, m.state.value.items.size)
        assertEquals(FacesHub.OFFLINE, m.state.value.error)
        net.code = 429
        m.load("pixel", 2); wait()
        assertEquals(FacesHub.RATE_LIMITED, m.state.value.error); assertEquals(1, m.state.value.page)
        net.code = 200
        m.load("pixel", 2); wait()
        assertEquals(2, m.state.value.page); assertNull(m.state.value.error)
        m.select(m.state.value.items[0]); assertEquals("Pixel", m.state.value.selected!!.name)
    }
}
