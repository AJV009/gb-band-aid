package com.ajv009.bandaid.faces

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Downloads face preview PNGs, up to [parallel] at once. It is separate from [ZeppClient]: images are static files, so they
 * do not wait in the API queue and do not count against its rate limit. A 429 on an image blocks images only, for [backoffMs].
 * The row's own `iconUrl` is tried first, the API's `prepareasset` address second; only https://ze.mmk.pw addresses are used.
 */
class ImageLoader(
    private val net: ZeppNet, private val base: String = ZeppClient.BASE, parallel: Int = 6,
    private val backoffMs: Long = 5 * 60_000, private val clock: () -> Long = System::currentTimeMillis,
) {
    private val slots = Semaphore(parallel)
    @Volatile private var blockedUntil = 0L

    /** True after an image 429 until the back-off ends. */
    val blocked: Boolean get() = clock() < blockedUntil

    /** The preview PNG of [face]; throws [RateLimitedException] while blocked, [IOException] when no address gave a PNG. */
    suspend fun fetch(face: ZeppFace): ByteArray {
        var last: IOException = IOException("no image address")
        for (url in listOfNotNull(resolveIcon(base, face.iconUrl), "$base/api/v1/app/prepareasset/icon${face.releaseId}.png").distinct()) {
            try {
                return get(url)
            } catch (e: RateLimitedException) {
                throw e
            } catch (e: IOException) {
                last = e
            }
        }
        throw last
    }

    private suspend fun get(url: String): ByteArray {
        if (blocked) throw RateLimitedException()
        val reply = slots.withPermit { withContext(Dispatchers.IO) { net.get(url, 2 shl 20) } }
        if (reply.code == 429) {
            blockedUntil = clock() + maxOf(backoffMs, reply.retryAfterSec * 1000L)
            throw RateLimitedException()
        }
        if (reply.code !in 200..299) throw IOException("HTTP ${reply.code}")
        val b = reply.body
        if (b.size < 8 || b[0] != 0x89.toByte() || b[1] != 'P'.code.toByte() || b[2] != 'N'.code.toByte()) throw IOException("not a PNG")
        return b
    }

    companion object {
        /** [iconUrl] as an absolute https address on [base]'s host (a path is prefixed with [base]); null for empty or foreign addresses. */
        fun resolveIcon(base: String, iconUrl: String): String? = when {
            iconUrl.startsWith("//") -> null
            iconUrl.startsWith("/") -> base + iconUrl
            iconUrl.startsWith("$base/") -> iconUrl
            else -> null
        }
    }
}
