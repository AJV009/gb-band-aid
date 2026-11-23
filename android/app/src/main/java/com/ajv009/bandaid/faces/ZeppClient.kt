package com.ajv009.bandaid.faces

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Client for the Zepp Explorer mirror (ze.mmk.pw). Calls run one at a time with [pauseMs] between them
 * (the service allows about 2 per second, 15 per 10 minutes). An HTTP 429 blocks all calls for [backoffMs]
 * (or the server's Retry-After, if longer): while [blocked], calls throw [RateLimitedException] without touching the network.
 */
class ZeppClient(
    private val net: ZeppNet, private val pauseMs: Long = 600, private val base: String = BASE,
    private val backoffMs: Long = 10 * 60_000, private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()
    private var lastEnd = 0L
    @Volatile private var blockedUntil = 0L

    /** True after a 429 until the back-off ends. */
    val blocked: Boolean get() = clock() < blockedUntil

    /** The face whose band id is [builtinId], or null when the mirror does not know it. */
    suspend fun lookup(builtinId: Int): ZeppFace? {
        val reply = send { net.get("$base/api/v1/discover/search?query=$builtinId", SMALL) }
        return ZeppJson.faces(String(reply.body)).firstOrNull { it.builtinId == builtinId }
    }

    /** Free Band 7 faces matching [query] (blank = all) on page [page], starting at 1, ordered and filtered by [opts]. */
    suspend fun search(query: String, page: Int, opts: SearchOptions = SearchOptions()): ZeppPage {
        val body = JSONObject().put("page", page).put("entryType", "watch").put("name", query).put("version", "")
            .put("deviceSources", JSONArray(listOf("252", "253", "254")))
            .put("categories", JSONArray(opts.categories.sorted())).put("publisherIds", JSONArray())
            .put("minZeppVersions", JSONArray()).put("isFree", true).put("isRemoved", false)
            .put("orderBy", opts.sort.field).put("orderDesc", opts.desc).put("viewLevel", "app").toString()
        return ZeppJson.page(String(send { net.postJson("$base/api/v1/search", body) }.body))
    }

    /** Full detail of [face] (description, download URL). */
    suspend fun info(face: ZeppFace): ZeppFace {
        val reply = send { net.get("$base/api/v1/app/info/${face.deviceSource}/${face.appId}/latest", SMALL) }
        return ZeppJson.face(JSONObject(String(reply.body)))
    }

    /** The raw `enum/categories` answer. */
    suspend fun categoriesText(): String = String(send { net.get("$base/api/v1/enum/categories", SMALL) }.body)

    /** The face package at [url] (a `store-cdn.zepp.com` address from [info]). */
    suspend fun download(url: String): ByteArray = send { net.get(url, MAX_ZIP) }.body

    private suspend fun send(call: () -> NetReply): NetReply = lock.withLock {
        if (blocked) throw RateLimitedException()
        val wait = lastEnd + pauseMs - clock()
        if (wait > 0) delay(wait)
        try {
            val reply = withContext(Dispatchers.IO) { call() }
            if (reply.code == 429) {
                blockedUntil = clock() + maxOf(backoffMs, reply.retryAfterSec * 1000L)
                throw RateLimitedException()
            }
            if (reply.code !in 200..299) throw IOException("HTTP ${reply.code}")
            reply
        } finally {
            lastEnd = clock()
        }
    }

    companion object {
        const val BASE = "https://ze.mmk.pw"
        private const val SMALL = 2 shl 20
        private const val MAX_ZIP = 16 shl 20
    }
}
