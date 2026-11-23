package com.ajv009.bandaid.faces

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Client for the Zepp Explorer mirror (ze.mmk.pw). Calls run one at a time with [pauseMs] between them
 * (the service allows about 2 per second, 15 per 10 minutes); an HTTP 429 becomes [RateLimitedException].
 */
class ZeppClient(private val net: ZeppNet, private val pauseMs: Long = 600, private val base: String = BASE) {
    private val lock = Mutex()
    private var lastEnd = 0L

    /** The face whose band id is [builtinId], or null when the mirror does not know it. */
    suspend fun lookup(builtinId: Int): ZeppFace? {
        val reply = send { net.get("$base/api/v1/discover/search?query=$builtinId", SMALL) }
        val all = ZeppJson.faces(String(reply.body))
        return all.firstOrNull { it.builtinId == builtinId }
    }

    /** Free Band 7 faces matching [query] (blank = all) on page [page], starting at 1. */
    suspend fun search(query: String, page: Int): ZeppPage {
        val body = JSONObject().put("page", page).put("entryType", "watch").put("name", query).put("version", "")
            .put("deviceSources", org.json.JSONArray(listOf("252", "253", "254")))
            .put("categories", org.json.JSONArray()).put("publisherIds", org.json.JSONArray())
            .put("minZeppVersions", org.json.JSONArray()).put("isFree", true).put("isRemoved", false)
            .put("orderBy", "app_name").put("orderDesc", false).put("viewLevel", "app").toString()
        return ZeppJson.page(String(send { net.postJson("$base/api/v1/search", body) }.body))
    }

    /** Full detail of [face] (description, download URL). */
    suspend fun info(face: ZeppFace): ZeppFace {
        val reply = send { net.get("$base/api/v1/app/info/${face.deviceSource}/${face.appId}/latest", SMALL) }
        return ZeppJson.face(JSONObject(String(reply.body)))
    }

    /** The preview PNG of [face]. */
    suspend fun preview(face: ZeppFace): ByteArray =
        send { net.get("$base/api/v1/app/prepareasset/icon${face.releaseId}.png", SMALL) }.body

    /** The face package at [url] (a `store-cdn.zepp.com` address from [info]). */
    suspend fun download(url: String): ByteArray = send { net.get(url, MAX_ZIP) }.body

    private suspend fun send(call: () -> NetReply): NetReply = lock.withLock {
        val wait = lastEnd + pauseMs - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        try {
            val reply = withContext(Dispatchers.IO) { call() }
            if (reply.code == 429) throw RateLimitedException()
            if (reply.code !in 200..299) throw IOException("HTTP ${reply.code}")
            reply
        } finally {
            lastEnd = System.currentTimeMillis()
        }
    }

    companion object {
        const val BASE = "https://ze.mmk.pw"
        private const val SMALL = 2 shl 20
        private const val MAX_ZIP = 16 shl 20
    }
}
