package com.ajv009.bandaid

import com.ajv009.bandaid.routing.Hook
import com.ajv009.bandaid.tree.Action
import com.ajv009.bandaid.tree.Does
import com.ajv009.bandaid.tree.Folder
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

    private fun press(f: Fake, id: String, version: Int = 3, via: Safety = Safety.NONE, seq: Int = 1) =
        runBlocking { PressRunner({ tree }, { listOf(server) }, f).press(id, version, via, seq) }

    @Test fun staleVersionRefused() {
        val f = Fake { HttpReply(200, "{}") }
        assertEquals("Menu changed, try again", press(f, "a_plain", version = 2).text)
        assertTrue(f.calls.isEmpty())
    }

    @Test fun viaMismatchRefused() {
        val f = Fake { HttpReply(200, "{}") }
        assertEquals("Menu changed, try again", press(f, "a_ping", via = Safety.NONE).text)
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
        val o = press(f, "a_ping", via = Safety.HOLD)
        assertTrue(o.ok); assertEquals("Opened", o.text); assertEquals("Gate", o.title)
        assertEquals("http://h:1/trigger", f.calls[0][1]); assertEquals("{\"id\":\"act1\"}", f.calls[0][4])
    }

    @Test fun sameBandPressReusesKey() {
        val f = Fake { HttpReply(200, "{\"ok\":true,\"text\":\"k\"}") }
        press(f, "a_plain", seq = 7); press(f, "a_plain", seq = 7); press(f, "a_plain", seq = 8)
        assertEquals(f.calls[0][3], f.calls[1][3])
        assertTrue(f.calls[0][3] != f.calls[2][3])
    }

    @Test fun webhookReplyPathPicksValue() {
        val f = Fake { HttpReply(200, "{\"msg\":\"hello\",\"other\":1}") }
        assertEquals("hello", press(f, "a_hook").text)
        assertEquals("http://h:1/x", f.calls[0][1]); assertEquals("{\"a\":1}", f.calls[0][4])
    }
}
