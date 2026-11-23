package com.ajv009.bandaid

import com.ajv009.bandaid.faces.BuiltinFaces
import com.ajv009.bandaid.faces.FaceCache
import com.ajv009.bandaid.faces.FaceCommands
import com.ajv009.bandaid.faces.FaceListing
import com.ajv009.bandaid.faces.FacesHub
import com.ajv009.bandaid.faces.NetReply
import com.ajv009.bandaid.faces.ZeppClient
import com.ajv009.bandaid.faces.ZeppJson
import com.ajv009.bandaid.faces.ZeppNet
import java.io.File
import java.nio.file.Files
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
import org.junit.Test

private fun fixture(name: String) = File("src/test/resources/faces/$name").readText()

/** Scripted network: [code] answers every call, [calls] lists the URLs asked. */
private class FakeNet(var code: Int = 200) : ZeppNet {
    val calls = mutableListOf<String>()
    override fun get(url: String, maxBytes: Int): NetReply {
        calls += url
        val body = when {
            "discover/search" in url -> fixture("discover.json").toByteArray()
            "app/info" in url -> fixture("info.json").toByteArray()
            else -> byteArrayOf(1, 2, 3)
        }
        return NetReply(code, body)
    }
    override fun postJson(url: String, json: String): NetReply { calls += url; return NetReply(code, fixture("search.json").toByteArray()) }
}

private class FakeCommands(var ok: Boolean = true) : FaceCommands {
    val sent = mutableListOf<String>()
    override fun request() = ok.also { if (it) sent += "request" }
    override fun set(id: Int) = ok.also { if (it) sent += "set $id" }
    override fun delete(id: Int) = ok.also { if (it) sent += "delete $id" }
}

class FacesTest {
    private val ON_TIME = 1039400
    private fun tmp(): File = Files.createTempDirectory("faces").toFile()
    private fun listing(vararg ids: Int, current: Int = -1) =
        FaceListing.from("AA:BB", ids, current, Array(ids.size) { "1.0" }, Array(ids.size) { "" })!!

    private fun hub(net: FakeNet, cache: FaceCache, cmds: FaceCommands = FakeCommands(), job: Job = SupervisorJob()) =
        FacesHub(cmds, ZeppClient(net, pauseMs = 0), cache, CoroutineScope(job + Dispatchers.IO))

    private fun settle(job: Job) = runBlocking { job.children.forEach { it.join() } }

    @Test fun parsesDiscoverFixture() {
        val f = ZeppJson.faces(fixture("discover.json")).single()
        assertEquals(ON_TIME, f.builtinId)
        assertEquals(125378, f.appId)
        assertEquals(12330, f.releaseId)
        assertEquals("ON time", f.name)
        assertEquals("Henrique", f.publisher)
        assertEquals(254, f.deviceSource)
    }

    @Test fun parsesInfoAndSearchFixtures() {
        val info = ZeppJson.face(org.json.JSONObject(fixture("info.json")))
        assertTrue(info.downloadUrl!!.startsWith("https://store-cdn.zepp.com/"))
        assertEquals(507290L, info.downloadSize)
        assertTrue(info.description.startsWith("Simple digital time"))
        val page = ZeppJson.page(fixture("search.json"))
        assertEquals(3, page.items.size)
        assertFalse("a short page is the last one", page.hasNext)
        assertEquals("Pixel", page.items[0].name)
    }

    @Test fun builtinIdsAreRecognisedAndNotDeletable() {
        for (id in 0x2CF1..0x2CF8) {
            assertTrue(BuiltinFaces.isBuiltin(id)); assertNotNull(BuiltinFaces.name(id))
            assertEquals("face_%x".format(id), BuiltinFaces.drawableName(id))
        }
        assertEquals("Graphene", BuiltinFaces.name(0x2CF8))
        assertFalse(BuiltinFaces.isBuiltin(0x2CF0)); assertFalse(BuiltinFaces.isBuiltin(0x2CF9))
        val l = listing(0x2CF1, ON_TIME)
        assertEquals(listOf(false, true), l.faces.map { it.deletable })
        val cmds = FakeCommands(); val h = hub(FakeNet(), FaceCache(tmp()), cmds)
        h.delete(0x2CF3); h.delete(ON_TIME)
        assertEquals(listOf("delete $ON_TIME"), cmds.sent)
    }

    @Test fun gbBroadcastExtrasMapToState() {
        val l = FaceListing.from("AA:BB", intArrayOf(0x2CF1, ON_TIME, 7), ON_TIME, arrayOf("", "1.0.6"), arrayOf("", "", "Named"))!!
        assertEquals("AA:BB", l.device)
        assertEquals(ON_TIME, l.currentId)
        assertEquals(listOf(false, true, false), l.faces.map { it.current })
        assertEquals(listOf("", "1.0.6", ""), l.faces.map { it.version })
        assertEquals("Named", l.faces[2].gbName)
        assertEquals(-1, FaceListing.from("x", intArrayOf(1), -1, null, null)!!.currentId)
        assertNull(FaceListing.from("x", null, -1, null, null))
    }

    @Test fun cacheHitAvoidsNetwork() {
        val dir = tmp(); val net = FakeNet(); val job = SupervisorJob()
        val first = hub(net, FaceCache(dir), job = job)
        first.onListing(listing(ON_TIME)); settle(job)
        assertEquals(2, net.calls.size) // one lookup, one preview
        assertEquals("ON time", first.infos.value[ON_TIME]!!.face!!.name)
        assertNotNull(first.infos.value[ON_TIME]!!.preview)
        val net2 = FakeNet(); val job2 = SupervisorJob()
        val second = hub(net2, FaceCache(dir), job = job2) // a fresh run reads the disk
        second.onListing(listing(ON_TIME, 0x2CF1)); settle(job2)
        assertTrue("no calls expected, got ${net2.calls}", net2.calls.isEmpty())
        assertEquals("ON time", second.infos.value[ON_TIME]!!.face!!.name)
    }

    @Test fun rateLimitKeepsCacheAndShowsMessage() {
        val dir = tmp(); val job = SupervisorJob(); val net = FakeNet()
        val h = hub(net, FaceCache(dir), job = job)
        h.onListing(listing(ON_TIME)); settle(job)
        net.code = 429; net.calls.clear()
        h.onListing(listing(ON_TIME, 107013)); settle(job)
        assertEquals("Too many lookups, try again in a few minutes", h.message.value)
        assertEquals("cached face survives", "ON time", h.infos.value[ON_TIME]!!.face!!.name)
        assertEquals(1, net.calls.size) // only the unknown id was tried; the cached one was not
    }

    @Test fun setUpdatesCurrentAndNoBandShowsMessage() {
        val cmds = FakeCommands(); val h = hub(FakeNet(), FaceCache(tmp()), cmds)
        h.onListing(listing(0x2CF1, 0x2CF2, current = 0x2CF1))
        h.set(0x2CF2)
        assertEquals(0x2CF2, h.listing.value!!.currentId)
        assertEquals(listOf("set ${0x2CF2}"), cmds.sent)
        cmds.ok = false
        h.request()
        assertEquals("Open Gadgetbridge and connect the band", h.message.value)
    }
}
