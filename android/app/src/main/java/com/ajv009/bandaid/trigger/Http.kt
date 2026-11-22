package com.ajv009.bandaid.trigger

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** One HTTP answer; non-2xx codes are answers too, not errors. */
data class HttpReply(val code: Int, val body: String, val contentType: String? = null)

/** The network seam: tests fake it. Implementations throw [IOException] when nothing answered. */
interface Http {
    /** Sends [body] (when not null) with [method]; [token] becomes a bearer header, [idem] the Idempotency-Key. */
    fun request(method: String, url: String, token: String, idem: String?, body: String?, timeoutMs: Int): HttpReply
}

private const val MAX_BODY = 64 * 1024

/** Reads at most 64 KB of [input] as UTF-8; a longer answer is cut. */
private fun readCapped(input: java.io.InputStream): String {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (out.size() < MAX_BODY) {
        val n = input.read(buf, 0, minOf(buf.size, MAX_BODY - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toString("UTF-8")
}

/** The real [Http], over HttpURLConnection like the dictation webhook. */
object UrlHttp : Http {
    override fun request(method: String, url: String, token: String, idem: String?, body: String?, timeoutMs: Int): HttpReply {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = minOf(timeoutMs, 10_000)
        conn.readTimeout = timeoutMs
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
            val text = stream?.use { readCapped(it) } ?: ""
            return HttpReply(code, text, conn.contentType)
        } finally {
            conn.disconnect()
        }
    }
}
