package com.ajv009.bandaid

import com.ajv009.bandaid.faces.BrowseModel
import com.ajv009.bandaid.faces.Cancel
import com.ajv009.bandaid.faces.CategoryJson
import com.ajv009.bandaid.faces.ImageLoader
import com.ajv009.bandaid.faces.NetReply
import com.ajv009.bandaid.faces.OptionStore
import com.ajv009.bandaid.faces.RateLimitedException
import com.ajv009.bandaid.faces.SearchOptions
import com.ajv009.bandaid.faces.SortBy
import com.ajv009.bandaid.faces.ZeppClient
import com.ajv009.bandaid.faces.ZeppFace
import com.ajv009.bandaid.faces.ZeppNet
import java.io.IOException
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private val PNG8 = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 0)

/** Records every call; images answer [imageCode] after [imageDelay] ms while tracking how many run at once. */
private class ScriptNet(var imageCode: Int = 200, var apiCode: Int = 200, val imageDelay: Long = 0) : ZeppNet {
    val urls: MutableList<String> = Collections.synchronizedList(mutableListOf())
    val bodies: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val running = AtomicInteger()
    @Volatile var maxRunning = 0

    override fun get(url: String, maxBytes: Int, cancel: Cancel?): NetReply {
        urls += url
        if (".png" in url) {
            val n = running.incrementAndGet(); maxRunning = maxOf(maxRunning, n)
            try { if (imageDelay > 0) Thread.sleep(imageDelay) } finally { running.decrementAndGet() }
            return NetReply(imageCode, PNG8)
        }
        val body = if ("categories" in url) fixture("categories.json") else fixture("discover.json")
        return NetReply(apiCode, body.toByteArray())
    }

    override fun postJson(url: String, json: String): NetReply { urls += url; bodies += json; return NetReply(apiCode, fixture("search.json").toByteArray()) }
}

private class MemStore(override var saved: String? = null) : OptionStore

private fun face(icon: String, release: Int = 7) = ZeppFace(1, 2, 3, release, "n", "p", "c", "1", 254, iconUrl = icon)

/** Image loading, Browse sort / category options and their persistence. */
class FacesBrowseTest {
    private val base = "https://ze.mmk.pw"

    @Test fun iconAddressesAreResolvedAndForeignHostsRejected() {
        assertEquals("$base/dl/1/icon2.png", ImageLoader.resolveIcon(base, "https://ze.mmk.pw/dl/1/icon2.png"))
        assertEquals("$base/api/v1/app/prepareasset/icon8793.png", ImageLoader.resolveIcon(base, "/api/v1/app/prepareasset/icon8793.png"))
        assertNull(ImageLoader.resolveIcon(base, "https://evil.example/x.png"))
        assertNull(ImageLoader.resolveIcon(base, "https://ze.mmk.pw.evil.example/x.png"))
        assertNull(ImageLoader.resolveIcon(base, "http://ze.mmk.pw/dl/1/icon2.png"))
        assertNull(ImageLoader.resolveIcon(base, "//evil.example/x.png"))
        assertNull(ImageLoader.resolveIcon(base, ""))
    }

    @Test fun loaderUsesIconUrlFirstThenPrepareasset() = runBlocking {
        val net = ScriptNet(); val loader = ImageLoader(net)
        loader.fetch(face("/dl/9/icon7.png"))
        assertEquals(listOf("$base/dl/9/icon7.png"), net.urls)
        val net2 = ScriptNet(); val l2 = ImageLoader(net2)
        l2.fetch(face("https://evil.example/x.png", 42)) // foreign host is never requested
        assertEquals(listOf("$base/api/v1/app/prepareasset/icon42.png"), net2.urls)
    }

    @Test fun loaderRunsAtMostSixAtOnce() = runBlocking {
        val net = ScriptNet(imageDelay = 60); val loader = ImageLoader(net, parallel = 6)
        (1..24).map { i -> async(Dispatchers.IO) { loader.fetch(face("/dl/$i/icon$i.png", i)) } }.awaitAll()
        assertEquals(24, net.urls.size)
        assertTrue("max ${net.maxRunning}", net.maxRunning in 4..6)
    }

    @Test fun imagesAndApiHaveSeparateRateLimits() = runBlocking {
        val net = ScriptNet(apiCode = 429)
        val client = ZeppClient(net, pauseMs = 0); val loader = ImageLoader(net)
        try { client.lookup(1); fail() } catch (e: RateLimitedException) { }
        assertTrue(client.blocked)
        loader.fetch(face("/dl/1/icon1.png")) // API back-off does not stop images
        net.imageCode = 429
        try { loader.fetch(face("/dl/2/icon2.png")); fail() } catch (e: RateLimitedException) { }
        assertTrue(loader.blocked)
        val api = ZeppClient(ScriptNet(), pauseMs = 0) // an image 429 leaves the API client untouched
        assertTrue(!api.blocked)
        try { loader.fetch(face("/dl/3/icon3.png")); fail() } catch (e: RateLimitedException) { }
        assertEquals("no image call while blocked", 2, net.urls.count { ".png" in it })
    }

    @Test fun apiLockDoesNotHoldBackImages() = runBlocking {
        val net = ScriptNet(); val client = ZeppClient(net, pauseMs = 400)
        client.lookup(1) // next API call has to wait 400 ms
        val loader = ImageLoader(net)
        val api = async(Dispatchers.IO) { client.lookup(1) }
        val t = System.currentTimeMillis()
        loader.fetch(face("/dl/1/icon1.png"))
        assertTrue("image waited for the API pause", System.currentTimeMillis() - t < 300)
        api.await(); Unit
    }

    @Test fun searchBodyCarriesSortAndCategories() = runBlocking {
        val net = ScriptNet(); val client = ZeppClient(net, pauseMs = 0)
        client.search("", 1)
        client.search("x", 2, SearchOptions(SortBy.PUBLISHER, false, setOf("6", "14")))
        val first = JSONObject(net.bodies[0]); val second = JSONObject(net.bodies[1])
        assertEquals("last_updated", first.getString("orderBy")); assertEquals(true, first.getBoolean("orderDesc"))
        assertEquals(0, first.getJSONArray("categories").length()); assertEquals(true, first.getBoolean("isFree"))
        assertEquals("publisher_name", second.getString("orderBy")); assertEquals(false, second.getBoolean("orderDesc"))
        val sent = (0 until 2).map { second.getJSONArray("categories").getString(it) }.toSet()
        assertEquals(setOf("6", "14"), sent); assertEquals(2, second.getInt("page"))
        assertEquals("watch", second.getString("entryType"))
    }

    @Test fun optionsRoundTripThroughThePreferences() {
        val o = SearchOptions(SortBy.NAME, false, setOf("14", "6"))
        assertEquals(o, SearchOptions.decode(o.encode()))
        assertEquals(SearchOptions(), SearchOptions.decode(null))
        assertEquals(SearchOptions(), SearchOptions.decode("junk"))
        assertEquals(SearchOptions(), SearchOptions.decode("NOPE|asc|1"))
        assertEquals(SortBy.LAST_UPDATED, SearchOptions().sort); assertTrue(SearchOptions().desc)
        val store = MemStore(); val job = SupervisorJob()
        val m = BrowseModel(ZeppClient(ScriptNet(), pauseMs = 0), CoroutineScope(job + Dispatchers.IO), store)
        m.load("pixel", 3); runBlocking { job.children.toList().forEach { it.join() } }
        m.setOptions(o); runBlocking { job.children.toList().forEach { it.join() } }
        assertEquals(o.encode(), store.saved)
        assertEquals("sort change reloads page 1", 1, m.state.value.page)
        val again = BrowseModel(ZeppClient(ScriptNet(), pauseMs = 0), CoroutineScope(SupervisorJob() + Dispatchers.IO), store)
        assertEquals(o, again.state.value.options)
    }

    @Test fun parsesCategoriesFixture() {
        val c = CategoryJson.parse(fixture("categories.json"))
        assertTrue(c.none { it.label == "All" })
        assertEquals(listOf("Animals", "Art"), c.take(2).map { it.label })
        assertEquals("14", c.first { it.label == "Games" }.id)
        assertEquals(c.map { it.label.lowercase() }, c.map { it.label.lowercase() }.sorted())
        assertTrue(CategoryJson.parse("not json").isEmpty())
    }
}
