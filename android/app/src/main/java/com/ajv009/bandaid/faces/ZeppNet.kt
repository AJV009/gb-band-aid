package com.ajv009.bandaid.faces

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** One HTTP answer: status code, raw body and the `Retry-After` seconds when the server sent them (else 0). */
class NetReply(val code: Int, val body: ByteArray, val retryAfterSec: Int = 0)

/** Zepp Explorer said "too many requests" (HTTP 429). */
class RateLimitedException : IOException("rate limited")

/** Lets another thread abort a blocking [ZeppNet.get]: the network layer registers [hook] (which drops the connection) and polls [isCancelled]. */
class Cancel {
    @Volatile var isCancelled = false
        private set
    @Volatile private var hook: (() -> Unit)? = null

    /** Registers how to drop the running call; runs it at once when [cancel] already happened. */
    fun onCancel(h: () -> Unit) { hook = h; if (isCancelled) h() }

    /** Aborts the call: its thread gets an [IOException]. */
    fun cancel() { isCancelled = true; hook?.invoke() }
}

/** The network seam of the faces feature; tests fake it. Implementations throw [IOException] when nothing answered. */
interface ZeppNet {
    /** GET [url], reading at most [maxBytes] (more is an error); [cancel] aborts it from another thread. */
    fun get(url: String, maxBytes: Int, cancel: Cancel? = null): NetReply

    /** POST [json] to [url]. */
    fun postJson(url: String, json: String): NetReply
}

/** The real [ZeppNet] over HttpURLConnection. GET follows redirects only to https addresses on the same host. */
object UrlZeppNet : ZeppNet {
    private const val MAX_HOPS = 3

    override fun get(url: String, maxBytes: Int, cancel: Cancel?): NetReply {
        var at = url
        repeat(MAX_HOPS + 1) {
            val (reply, location) = call("GET", at, null, maxBytes, cancel)
            if (location == null) return reply
            at = redirectTarget(at, location) ?: throw IOException("redirect refused")
        }
        throw IOException("too many redirects")
    }

    override fun postJson(url: String, json: String) = call("POST", url, json, 1 shl 20, null).first

    /** [location] resolved against [from] when it stays on the same https host; null otherwise. */
    fun redirectTarget(from: String, location: String): String? = runCatching {
        val a = URI(from); val b = a.resolve(location)
        if (b.scheme == "https" && a.scheme == "https" && b.host == a.host) b.toString() else null
    }.getOrNull()

    /** The answer, plus the Location to follow when it was a GET redirect. */
    private fun call(method: String, url: String, json: String?, maxBytes: Int, cancel: Cancel?): Pair<NetReply, String?> {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            cancel?.onCancel { conn.disconnect() }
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
            if (method == "GET" && code in 301..308 && code != 304 && code != 305 && code != 306) {
                return NetReply(code, ByteArray(0)) to (conn.getHeaderField("Location") ?: throw IOException("redirect without Location"))
            }
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { read(it, maxBytes) } ?: ByteArray(0)
            return NetReply(code, body, conn.getHeaderField("Retry-After")?.trim()?.toIntOrNull() ?: 0) to null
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
