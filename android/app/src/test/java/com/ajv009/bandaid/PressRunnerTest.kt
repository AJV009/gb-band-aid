package com.ajv009.bandaid

import com.ajv009.bandaid.routing.Hook
import com.ajv009.bandaid.tree.Action
import com.ajv009.bandaid.tree.Does
import com.ajv009.bandaid.tree.Folder
import com.ajv009.bandaid.tree.Label
import com.ajv009.bandaid.tree.PressStyle
import com.ajv009.bandaid.tree.Safety
import com.ajv009.bandaid.tree.Tree
import com.ajv009.bandaid.trigger.Http
import com.ajv009.bandaid.trigger.HttpReply
import com.ajv009.bandaid.trigger.PressRunner
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** The press runner against a fake network: guards, named failures, server text and reply paths. */
class PressRunnerTest {
    private class Fake(val answer: () -> HttpReply) : Http {
        val calls = mutableListOf<List<String?>>()
        override fun request(method: String, url: String, token: String, idem: String?, body: String?, timeoutMs: Int): HttpReply {
            calls += listOf(method, url, token, idem, body)
            return answer()
        }
    }

    private val server = Hook(id = "s1", name = "Srv", url = "http://h:1/", token = "tok", kind = Hook.Kind.TRIGGER)
    private val ping = Action("a_ping", "Ping", safety = Safety.HOLD, does = Does.ServerAction("s1", "act1", true))
    private val hook = Action("a_hook", "Hook", does = Does.Webhook("s1", "POST", "/x", "{\"a\":1}", "$.msg"))
    private val plain = Action("a_plain", "Plain", does = Does.ServerAction("s1", "act2"))
    private val tree = Tree(3, Folder("root", "R", children = listOf(ping, hook, plain, Folder("f", "F"))))

    private fun press(f: Fake, id: String, version: Int = 3, via: PressStyle = PressStyle.HOLD2, style: PressStyle = PressStyle.HOLD2) =
        runBlocking { PressRunner({ tree }, { listOf(server) }, f, style = { style }).press(id, version, via) }

    @Test fun staleVersionRefused() {
        val f = Fake { HttpReply(200, "{}") }
        assertEquals("Menu changed, try again", press(f, "a_plain", version = 2).text)
        assertTrue(f.calls.isEmpty())
    }

    @Test fun viaMismatchRefused() {
        val f = Fake { HttpReply(200, "{}") }
        assertEquals("Menu changed, try again", press(f, "a_ping", via = PressStyle.HOLD).text)
        assertEquals("Menu changed, try again", press(f, "a_plain", via = PressStyle.HOLD2, style = PressStyle.HOLD).text)
        assertTrue(f.calls.isEmpty())
    }

    @Test fun matchingViaRunsWhateverTheItemSafety() {
        val f = Fake { HttpReply(200, "{\"ok\":true,\"text\":\"Done\"}") }
        assertTrue(press(f, "a_ping").ok)
        assertTrue(press(f, "a_plain", via = PressStyle.HOLD, style = PressStyle.HOLD).ok)
    }

    @Test fun labelIsNotAButton() {
        val f = Fake { HttpReply(200, "{}") }
        val t = Tree(3, Folder("root", "R", children = listOf(Label("l_x", "Garage"), plain)))
        val o = runBlocking { PressRunner({ t }, { listOf(server) }, f).press("l_x", 3, PressStyle.HOLD2) }
        assertEquals("Not a button", o.text)
        assertTrue(f.calls.isEmpty())
    }

    @Test fun folderIsNotAButton() {
        assertEquals("Not a button", press(Fake { HttpReply(200, "{}") }, "f").text)
    }

    @Test fun serverErrorsNamed() {
        assertEquals("Server didn't answer", press(Fake { throw IOException("timeout") }, "a_plain").text)
        assertEquals("Server refused (500)", press(Fake { HttpReply(500, "") }, "a_plain").text)
        assertEquals("Wrong secret", press(Fake { HttpReply(401, "") }, "a_plain").text)
        assertEquals("Action gone on the server", press(Fake { HttpReply(404, "") }, "a_plain").text)
        assertEquals("Server didn't answer", press(Fake { HttpReply(200, "<html>") }, "a_plain").text)
    }

    @Test fun serverTextShownFor429And404() {
        assertEquals("Too soon", press(Fake { HttpReply(429, "{\"ok\":false,\"text\":\"Too soon\"}") }, "a_plain").text)
        assertEquals("No such", press(Fake { HttpReply(404, "{\"ok\":false,\"text\":\"No such\"}") }, "a_plain").text)
    }

    @Test fun serverActionOkShowsServerText() {
        val f = Fake { HttpReply(200, "{\"ok\":true,\"title\":\"Gate\",\"text\":\"Opened\"}") }
        val o = press(f, "a_ping")
        assertTrue(o.ok); assertEquals("Opened", o.text); assertEquals("Gate", o.title)
        assertEquals("http://h:1/trigger", f.calls[0][1]); assertEquals("{\"id\":\"act1\"}", f.calls[0][4])
    }

    @Test fun everyRunGetsItsOwnKey() {
        // A reinstalled band app can reuse item/version/seq; the phone dedups resends itself (BandSession), so each
        // real run must reach the server as a new request.
        val f = Fake { HttpReply(200, "{\"ok\":true,\"text\":\"k\"}") }
        press(f, "a_plain"); press(f, "a_plain")
        assertEquals(2, f.calls.size)
        assertTrue(f.calls[0][3] != f.calls[1][3])
    }

    @Test fun unknownIdIsStale() {
        val f = Fake { HttpReply(200, "{}") }
        assertEquals("Menu changed, try again", press(f, "gone").text)
        assertTrue(f.calls.isEmpty())
    }

    @Test fun webhookReplyPathPicksValue() {
        val f = Fake { HttpReply(200, "{\"msg\":\"hello\",\"other\":1}") }
        assertEquals("hello", press(f, "a_hook").text)
        assertEquals("http://h:1/x", f.calls[0][1]); assertEquals("{\"a\":1}", f.calls[0][4])
    }

    private fun hookPress(f: Fake) = press(f, "a_hook")

    @Test fun unexpectedExceptionsBecomeNamedOutcomes() {
        val secret = "tok-SECRET-123"
        val bad = Fake { throw IllegalArgumentException("Unexpected char in header: Bearer $secret") }
        val o = press(bad, "a_plain")
        assertEquals("Server address or secret is invalid", o.text)
        assertTrue(!o.text.contains(secret) && !o.title.contains(secret))
        assertEquals("Server address or secret is invalid", hookPress(bad).text)
        assertEquals("Server didn't answer", press(Fake { throw RuntimeException("boom $secret") }, "a_plain").text)
        assertEquals("Server address or secret is invalid", hookPress(Fake { throw ClassCastException() }).text)
    }

    @Test fun webhookFailureBranches() {
        assertEquals("Server didn't answer", hookPress(Fake { throw IOException("t") }).text)
        assertEquals("Wrong secret", hookPress(Fake { HttpReply(401, "") }).text)
        assertEquals("Server refused (404)", hookPress(Fake { HttpReply(404, "") }).text)
    }

    @Test fun webhookWithoutReplyPathUsesParseReply() {
        val noPath = Action("a_np", "NP", does = Does.Webhook("s1", "POST", "/y", "", null))
        val t = Tree(3, Folder("root", "R", children = listOf(noPath)))
        val f = Fake { HttpReply(200, "plain words", "text/plain") }
        val o = runBlocking { PressRunner({ t }, { listOf(server) }, f).press("a_np", 3, PressStyle.HOLD2) }
        assertEquals("plain words", o.text)
    }

    @Test fun missingServerNamed() {
        val o = runBlocking { PressRunner({ tree }, { emptyList() }, Fake { HttpReply(200, "{}") }).press("a_plain", 3, PressStyle.HOLD2) }
        assertEquals("Server removed", o.text)
    }

    @Test fun serverActionOnWebhookHookRefused() {
        val f = Fake { HttpReply(200, "{}") }
        val wh = server.copy(kind = Hook.Kind.WEBHOOK)
        val o = runBlocking { PressRunner({ tree }, { listOf(wh) }, f).press("a_plain", 3, PressStyle.HOLD2) }
        assertEquals("Not a trigger server", o.text)
        assertTrue(f.calls.isEmpty())
    }

    @Test fun okFalseWithoutTextSaysRefused() {
        assertEquals("Server refused", press(Fake { HttpReply(200, "{\"ok\":false}") }, "a_plain").text)
    }

    @Test fun testPressesUseDifferentKeys() {
        val f = Fake { HttpReply(200, "{\"ok\":true,\"text\":\"k\"}") }
        val r = PressRunner({ tree }, { listOf(server) }, f)
        runBlocking { r.test("a_plain"); r.test("a_plain") }
        assertTrue(f.calls[0][3] != f.calls[1][3])
    }
}
