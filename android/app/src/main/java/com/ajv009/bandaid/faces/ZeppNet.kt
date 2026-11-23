package com.ajv009.bandaid.faces

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** One HTTP answer: status code, raw body and the `Retry-After` seconds when the server sent them (else 0). */
class NetReply(val code: Int, val body: ByteArray, val retryAfterSec: Int = 0)

/** Zepp Explorer said "too many requests" (HTTP 429). */
class RateLimitedException : IOException("rate limited")

/** The network seam of the faces feature; tests fake it. Implementations throw [IOException] when nothing answered. */
interface ZeppNet {
    /** GET [url], reading at most [maxBytes] (more is an error). */
    fun get(url: String, maxBytes: Int): NetReply

    /** POST [json] to [url]. */
    fun postJson(url: String, json: String): NetReply
}

/** The real [ZeppNet] over HttpURLConnection. */
object UrlZeppNet : ZeppNet {
    override fun get(url: String, maxBytes: Int) = call("GET", url, null, maxBytes)
    override fun postJson(url: String, json: String) = call("POST", url, json, 1 shl 20)

    private fun call(method: String, url: String, json: String?, maxBytes: Int): NetReply {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 20_000
            conn.requestMethod = method
            conn.setRequestProperty("User-Agent", "GB-Band-Aid")
            if (json != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            return NetReply(code, stream?.use { read(it, maxBytes) } ?: ByteArray(0), conn.getHeaderField("Retry-After")?.trim()?.toIntOrNull() ?: 0)
        } finally {
            conn.disconnect()
        }
    }

    private fun read(input: java.io.InputStream, max: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (out.size() + n > max) throw IOException("answer too large")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
