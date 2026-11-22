package com.ajv009.bandaid

import com.ajv009.bandaid.trigger.TriggerClient
import com.ajv009.bandaid.trigger.UrlHttp
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.ServerSocket
import kotlin.concurrent.thread

/** One overall deadline per request: a server that trickles bytes can't keep a press alive past it. */
class HttpDeadlineTest {
    @Test fun tricklingServerIsCutAtTheDeadline() {
        val server = ServerSocket(0)
        val t = thread(isDaemon = true) {
            runCatching {
                server.accept().use { s ->
                    val out = s.getOutputStream()
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 40\r\n\r\n".toByteArray()); out.flush()
                    repeat(40) { Thread.sleep(250); out.write('x'.code); out.flush() }
                }
            }
        }
        val started = System.currentTimeMillis()
        try {
            UrlHttp.request("GET", "http://127.0.0.1:${server.localPort}/", "", null, null, 1500)
            fail("expected the overall deadline to cut the request")
        } catch (e: IOException) {
            val took = System.currentTimeMillis() - started
            assertTrue("took $took ms", took < 4000)
        } finally {
            server.close(); t.interrupt()
        }
    }

    @Test fun pressBudgetFitsTheBandTimeout() {
        // The band gives up 15 s after its last busy; connect + read must end before that.
        assertTrue(TriggerClient.TIMEOUT_MS <= 12_000)
    }
}
