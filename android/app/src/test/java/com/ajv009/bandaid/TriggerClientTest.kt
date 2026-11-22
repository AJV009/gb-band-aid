package com.ajv009.bandaid

import com.ajv009.bandaid.routing.Hook
import com.ajv009.bandaid.trigger.Http
import com.ajv009.bandaid.trigger.HttpReply
import com.ajv009.bandaid.trigger.TriggerClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** TriggerClient.list and the kind field of saved servers. */
class TriggerClientTest {
    private val server = Hook(id = "s1", url = "http://h:1/", token = "tok-SECRET", kind = Hook.Kind.TRIGGER)
    private fun client(reply: () -> HttpReply) = TriggerClient(object : Http {
        override fun request(method: String, url: String, token: String, idem: String?, body: String?, timeoutMs: Int) = reply()
    })

    @Test fun goodList() {
        val body = "{\"protocol\":\"bandaid-trigger/1\",\"name\":\"n\",\"actions\":[{\"id\":\"a\",\"label\":\"A\",\"risky\":true},{\"id\":\"b\"}]}"
        val r = client { HttpReply(200, body) }.list(server).getOrThrow()
        assertEquals(2, r.size); assertTrue(r[0].risky); assertEquals("b", r[1].label); assertFalse(r[1].risky)
    }

    @Test fun wrongProtocolRefused() {
        assertTrue(client { HttpReply(200, "{\"protocol\":\"x\",\"actions\":[]}") }.list(server).isFailure)
    }

    @Test fun unauthorisedNamed() {
        assertEquals("Wrong secret", client { HttpReply(401, "") }.list(server).exceptionOrNull()?.message)
    }

    @Test fun failuresNeverCarryRawMessages() {
        val c = client { throw IllegalArgumentException("Bearer tok-SECRET") }
        assertFalse(c.list(server).exceptionOrNull()?.message.orEmpty().contains("tok-SECRET"))
        val junk = client { HttpReply(200, "{\"protocol\":tok-SECRET") }
        assertFalse(junk.list(server).exceptionOrNull()?.message.orEmpty().contains("tok-SECRET"))
    }

    @Test fun hookKindJson() {
        val old = "[{\"id\":\"a\",\"name\":\"n\",\"url\":\"u\",\"token\":\"\"}]"
        assertEquals(Hook.Kind.WEBHOOK, Hook.listFromJson(old) { it }.single().kind)
        val back = Hook.listFromJson(Hook.listToJson(listOf(server), { it }), { it })
        assertEquals(Hook.Kind.TRIGGER, back.single().kind)
    }
}
