package com.ajv009.bandaid

import com.ajv009.bandaid.faces.BrowseModel
import com.ajv009.bandaid.faces.Cancel
import com.ajv009.bandaid.faces.FaceCache
import com.ajv009.bandaid.faces.FaceCommands
import com.ajv009.bandaid.faces.FacesHub
import com.ajv009.bandaid.faces.ImageLoader
import com.ajv009.bandaid.faces.NetReply
import com.ajv009.bandaid.faces.RateLimitedException
import com.ajv009.bandaid.faces.Sent
import com.ajv009.bandaid.faces.SortBy
import com.ajv009.bandaid.faces.UrlZeppNet
import com.ajv009.bandaid.faces.ZeppClient
import com.ajv009.bandaid.faces.ZeppFace
import com.ajv009.bandaid.faces.ZeppNet
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private val PNG9 = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 0)

/** Image URLs containing "hang" block until cancelled; the first [firstCode] image answer is used for the first call only. */
private class SlowNet(val delayMs: Long = 0, val firstCode: Int = 200) : ZeppNet {
    val urls: MutableList<String> = Collections.synchronizedList(mutableListOf())
    val cancelled = AtomicInteger()
    private val n = AtomicInteger()
    override fun get(url: String, maxBytes: Int, cancel: Cancel?): NetReply {
        urls += url
        if ("hang" in url) {
            while (cancel?.isCancelled != true) Thread.sleep(5)
            cancelled.incrementAndGet(); throw IOException("cancelled")
        }
        if (delayMs > 0) Thread.sleep(delayMs)
        return NetReply(if (n.getAndIncrement() == 0) firstCode else 200, PNG9)
    }
    override fun postJson(url: String, json: String): NetReply { urls += url; return NetReply(200, """{"items":[],"totalCount":0}""".toByteArray()) }
}

private class NoCommands : FaceCommands {
    override fun request() = Sent.SENT
    override fun set(id: Int) = Sent.SENT
    override fun delete(id: Int) = Sent.SENT
}

private fun zface(release: Int, icon: String = "/dl/$release/icon$release.png") =
    ZeppFace(release, 2, 3, release, "n", "p", "c", "1", 254, iconUrl = icon)

/** Back-off after queueing, shared in-flight downloads, cancellation, redirects and the Browse fixes of 0.3.3. */
class FacesImageTest {
    @Test fun queuedFetchesDoNotGoOutAfterA429() = runBlocking {
        val net = SlowNet(delayMs = 60, firstCode = 429); val loader = ImageLoader(net, parallel = 2)
        val results = (1..12).map { i -> async(Dispatchers.IO) { runCatching { loader.fetch(zface(i)) } } }.awaitAll()
        assertTrue("queued ones stayed home: ${net.urls.size} of 12 went out", net.urls.size <= 4) // 2 slots, plus a race at the instant the first 429 lands
        assertTrue(results.all { it.exceptionOrNull() is RateLimitedException || it.isSuccess })
        assertTrue(loader.blocked)
    }

    @Test fun cancellingAFetchFreesItsSlot() = runBlocking {
        val net = SlowNet(); val loader = ImageLoader(net, parallel = 1)
        val stuck = launch(Dispatchers.IO) { loader.fetch(zface(1, "/dl/hang/icon1.png")) }
        while (net.urls.isEmpty()) Thread.sleep(5)
        stuck.cancelAndJoin()
        val bytes = withTimeout(2_000) { loader.fetch(zface(2)) } // would time out if the slot were still held
        assertTrue(bytes.isNotEmpty())
        Thread.sleep(100)
        assertEquals("the stuck connection was dropped", 1, net.cancelled.get())
    }

    private fun hub(net: ZeppNet, dir: File, scope: CoroutineScope) =
        FacesHub(NoCommands(), ZeppClient(net, pauseMs = 0), ImageLoader(net), FaceCache(dir), scope)

    @Test fun sameReleaseIsDownloadedOnce() = runBlocking {
        val net = SlowNet(delayMs = 150); val job = SupervisorJob()
        val h = hub(net, Files.createTempDirectory("fi").toFile(), CoroutineScope(job + Dispatchers.IO))
        val f = zface(5)
        val files = (1..4).map { async(Dispatchers.IO) { h.preview(f) } }.awaitAll()
        assertEquals(1, net.urls.size)
        assertTrue(files.all { it != null && it.length() > 0 && it == files[0] })
        assertEquals("a later ask is a cache hit", 1, run { h.preview(f); net.urls.size })
    }

    @Test fun lastWaiterLeavingDropsTheDownload() = runBlocking {
        val net = SlowNet(); val job = SupervisorJob()
        val h = hub(net, Files.createTempDirectory("fi").toFile(), CoroutineScope(job + Dispatchers.IO))
        val f = zface(6, "/dl/hang/icon6.png")
        val a = launch(Dispatchers.IO) { h.preview(f) }; val b = launch(Dispatchers.IO) { h.preview(f) }
        while (net.urls.isEmpty()) Thread.sleep(5)
        a.cancelAndJoin()
        Thread.sleep(100); assertEquals("one waiter left, download goes on", 0, net.cancelled.get())
        b.cancelAndJoin(); Thread.sleep(200)
        assertEquals("nobody wants it, connection dropped", 1, net.cancelled.get())
    }

    @Test fun concurrentWritesOfOnePreviewStayWholeAndLeaveNoTempFiles() {
        val dir = Files.createTempDirectory("fc").toFile(); val cache = FaceCache(dir)
        val bytes = ByteArray(200_000) { (it % 251).toByte() }
        (1..8).map { Thread { repeat(20) { cache.putPreview(9, bytes, forBand = true) } }.also { it.start() } }.forEach { it.join() }
        assertTrue(cache.preview(9)!!.readBytes().contentEquals(bytes))
        assertEquals(emptyList<String>(), File(dir, "preview").list()!!.filter { it.endsWith(".tmp") })
    }

    @Test fun redirectsStayOnTheSameHttpsHost() {
        val from = "https://ze.mmk.pw/dl/1/icon.png"
        assertEquals("https://ze.mmk.pw/dl/2/icon.png", UrlZeppNet.redirectTarget(from, "/dl/2/icon.png"))
        assertEquals("https://ze.mmk.pw/x.png", UrlZeppNet.redirectTarget(from, "https://ze.mmk.pw/x.png"))
        assertNull(UrlZeppNet.redirectTarget(from, "https://evil.example/x.png"))
        assertNull(UrlZeppNet.redirectTarget(from, "http://ze.mmk.pw/x.png"))
        assertNull(UrlZeppNet.redirectTarget(from, "//evil.example/x.png"))
    }

    @Test fun directionButtonReadsAsAnAction() {
        assertEquals("Newest first", SortBy.LAST_UPDATED.directionLabel(true))
        assertEquals("Oldest first", SortBy.LAST_UPDATED.directionLabel(false))
        assertEquals("A→Z", SortBy.NAME.directionLabel(false))
        assertEquals("Z→A", SortBy.PUBLISHER.directionLabel(true))
    }

    @Test fun browseUsesTheBoxTextAndDoesNotReloadAnEmptyResult() {
        val net = SlowNet(); val job = SupervisorJob()
        val m = BrowseModel(ZeppClient(net, pauseMs = 0), CoroutineScope(job + Dispatchers.IO))
        fun wait() = runBlocking { job.children.toList().forEach { it.join() } }
        m.ensureLoaded(); wait(); m.ensureLoaded(); wait()
        assertEquals("empty result asked once", 1, net.urls.count { it.endsWith("/api/v1/search") })
        m.setOptions(m.state.value.options.copy(desc = false), "typed text"); wait()
        assertEquals("typed text", m.state.value.query)
    }
}
