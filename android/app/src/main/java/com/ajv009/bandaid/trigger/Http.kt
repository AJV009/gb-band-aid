package com.ajv009.bandaid.trigger

import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** One HTTP answer; non-2xx codes are answers too, not errors. */
data class HttpReply(val code: Int, val body: String, val contentType: String? = null)

/** The network seam: tests fake it. Implementations throw [IOException] when nothing answered. */
interface Http {
    /**
     * Sends [body] (when not null) with [method]; [token] becomes a bearer header, [idem] the Idempotency-Key.
     * [timeoutMs] is the whole request's budget (connect + send + read), not a per-read timeout.
     */
    fun request(method: String, url: String, token: String, idem: String?, body: String?, timeoutMs: Int): HttpReply
}

private const val MAX_BODY = 64 * 1024

/** Longest a connect may take; the rest of the budget is left for the answer. */
const val CONNECT_MS = 4_000

/** Ends requests that outlive their budget by disconnecting them (unblocks a read stuck mid-answer). */
private val watchdog = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "http-deadline").apply { isDaemon = true } }

/** Reads at most 64 KB of [input] as UTF-8 before [end] (epoch ms); a longer answer is cut, a slower one fails. */
private fun readCapped(input: java.io.InputStream, end: Long): String {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (out.size() < MAX_BODY) {
        if (System.currentTimeMillis() >= end) throw SocketTimeoutException("deadline")
        val n = input.read(buf, 0, minOf(buf.size, MAX_BODY - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toString("UTF-8")
}

/** The real [Http], over HttpURLConnection like the dictation webhook. One overall deadline per request. */
object UrlHttp : Http {
    override fun request(method: String, url: String, token: String, idem: String?, body: String?, timeoutMs: Int): HttpReply {
        val end = System.currentTimeMillis() + timeoutMs
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = minOf(timeoutMs, CONNECT_MS)
        conn.readTimeout = timeoutMs
        val expired = AtomicBoolean(false)
        val kill = watchdog.schedule({ expired.set(true); conn.disconnect() }, timeoutMs.toLong(), TimeUnit.MILLISECONDS)
        conn.requestMethod = method
        conn.setRequestProperty("User-Agent", "GB-Band-Aid")
        if (idem != null) conn.setRequestProperty("Idempotency-Key", idem)
        if (token.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer ${token.trim()}")
        try {
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { readCapped(it, end) } ?: ""
            if (expired.get()) throw SocketTimeoutException("deadline")
            return HttpReply(code, text, conn.contentType)
        } catch (e: Exception) {
            // A disconnect by the watchdog surfaces as an odd IOException (or worse); name it a timeout.
            if (expired.get()) throw SocketTimeoutException("deadline")
            throw e
        } finally {
            kill.cancel(false)
            conn.disconnect()
        }
    }
}
