package com.ajv009.bandaid

import com.ajv009.bandaid.faces.BrowseModel
import com.ajv009.bandaid.faces.Cancel
import com.ajv009.bandaid.faces.NetReply
import com.ajv009.bandaid.faces.SearchOptions
import com.ajv009.bandaid.faces.ZeppClient
import com.ajv009.bandaid.faces.ZeppNet
import java.util.Collections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Search answers: the 3-item fixture, or nothing when [empty]; every request body is kept. */
private class SearchNet(var empty: Boolean = false, var code: Int = 200, val delayMs: Long = 0) : ZeppNet {
    val bodies: MutableList<String> = Collections.synchronizedList(mutableListOf())
    override fun get(url: String, maxBytes: Int, cancel: Cancel?) = NetReply(200, "[]".toByteArray())
    override fun postJson(url: String, json: String): NetReply {
        bodies += json
        if (delayMs > 0) Thread.sleep(delayMs)
        return NetReply(code, (if (empty) """{"items":[],"totalCount":0}""" else fixture("search.json")).toByteArray())
    }
    val names get() = bodies.map { JSONObject(it).getString("name") }
}

/** Typing, the keyboard key and the buttons all end in the same search, rate-limited by a debounce. */
class FacesSearchTest {
    private fun model(net: SearchNet, debounce: Long = 80): Pair<BrowseModel, () -> Unit> {
        val job = SupervisorJob()
        val m = BrowseModel(ZeppClient(net, pauseMs = 0, backoffMs = 0), CoroutineScope(job + Dispatchers.IO), typeDebounceMs = debounce)
        return m to { runBlocking { repeat(3) { Thread.sleep(40); job.children.toList().forEach { it.join() } } } }
    }

    @Test fun rapidTypingMakesOneSearch() {
        val net = SearchNet(); val (m, wait) = model(net)
        for (t in listOf("pix", "pixe", "pixel")) { m.typed(t); Thread.sleep(20) }
        wait()
        assertEquals(listOf("pixel"), net.names)
    }

    @Test fun shortTextDoesNotSearchButAnEmptiedBoxDoes() {
        val net = SearchNet(); val (m, wait) = model(net)
        m.typed("pi"); wait()
        assertTrue(net.names.isEmpty())
        m.typed("pixel"); wait()
        m.typed(""); wait()
        assertEquals(listOf("pixel", ""), net.names)
    }

    @Test fun keyboardButtonAndTypingGiveTheSameSearch() {
        val a = SearchNet(); val (m1, w1) = model(a); m1.search("analog"); w1()
        val b = SearchNet(); val (m2, w2) = model(b); m2.typed("analog"); w2()
        assertEquals(a.bodies, b.bodies)
        assertEquals(1, a.bodies.size)
    }

    @Test fun theSameShownOrRunningSearchIsNotRepeated() {
        val net = SearchNet(delayMs = 150); val (m, wait) = model(net)
        m.search("pixel"); Thread.sleep(30); m.search("pixel") // still running
        wait(); m.search(" pixel "); wait() // already shown
        assertEquals(1, net.bodies.size)
        net.code = 500
        m.search("other"); wait()
        net.code = 200
        m.search("other"); wait() // a failed search is tried again
        assertEquals(listOf("pixel", "other", "other"), net.names)
    }

    @Test fun emptyResultNamesTheQueryAndTheFilter() {
        assertEquals("No faces found.", BrowseModel.noResultsText("  ", false))
        assertEquals("No faces match 'zzz'.", BrowseModel.noResultsText("zzz", false))
        assertEquals("No faces match 'zzz' in the selected categories.", BrowseModel.noResultsText("zzz", true))
        val net = SearchNet(empty = true); val (m, wait) = model(net)
        m.setOptions(SearchOptions(categories = setOf("27")), "zzz"); wait()
        assertEquals("No faces match 'zzz' in the selected categories.", m.emptyText())
        m.setOptions(SearchOptions(), "zzz"); wait()
        assertEquals("No faces match 'zzz'.", m.emptyText())
        assertEquals(listOf("27"), JSONObject(net.bodies[0]).getJSONArray("categories").let { a -> (0 until a.length()).map { a.getString(it) } })
    }
}
