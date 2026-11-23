package com.ajv009.bandaid.faces

import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Downloads face preview PNGs, up to [parallel] at once. It is separate from [ZeppClient]: images are static files, so they
 * do not wait in the API queue and do not count against its rate limit. A 429 on an image blocks images only, for [backoffMs]
 * (checked again once a download holds its slot, so queued ones do not go out after a 429). The row's own `iconUrl` is tried
 * first, the API's `prepareasset` address second (at most [fallbackParallel] at once); only https://ze.mmk.pw addresses are used.
 * Cancelling a fetch drops its connection, so the slot is free at once.
 */
class ImageLoader(
    private val net: ZeppNet, private val base: String = ZeppClient.BASE, parallel: Int = 6, fallbackParallel: Int = 2,
    private val backoffMs: Long = 5 * 60_000, private val clock: () -> Long = System::currentTimeMillis,
) {
    private val slots = Semaphore(parallel)
    private val fallbackSlots = Semaphore(fallbackParallel)
    @Volatile private var blockedUntil = 0L

    /** True after an image 429 until the back-off ends. */
    val blocked: Boolean get() = clock() < blockedUntil

    /** Milliseconds until images are allowed again (0 when not blocked). */
    val remainingMs: Long get() = maxOf(0L, blockedUntil - clock())

    /** The preview PNG of [face]; throws [RateLimitedException] while blocked, [IOException] when no address gave a PNG. */
    suspend fun fetch(face: ZeppFace): ByteArray {
        var last: IOException = IOException("no image address")
        val own = resolveIcon(base, face.iconUrl)
        for (url in listOfNotNull(own, "$base/api/v1/app/prepareasset/icon${face.releaseId}.png").distinct()) {
            try {
                return if (url == own) get(url) else fallbackSlots.withPermit { get(url) }
            } catch (e: RateLimitedException) {
                throw e
            } catch (e: IOException) {
                last = e
            }
        }
        throw last
    }

    private suspend fun get(url: String): ByteArray = slots.withPermit {
        if (blocked) throw RateLimitedException()
        val reply = blocking(url)
        if (reply.code == 429) {
            blockedUntil = clock() + maxOf(backoffMs, reply.retryAfterSec * 1000L)
            throw RateLimitedException()
        }
        if (reply.code !in 200..299) throw IOException("HTTP ${reply.code}")
        val b = reply.body
        if (b.size < 8 || b[0] != 0x89.toByte() || b[1] != 'P'.code.toByte() || b[2] != 'N'.code.toByte()) throw IOException("not a PNG")
        b
    }

    /** Runs the blocking GET on an IO thread; cancelling the caller drops the connection and returns at once. */
    private suspend fun blocking(url: String): NetReply = suspendCancellableCoroutine { cont ->
        val cancel = Cancel()
        cont.invokeOnCancellation { cancel.cancel() }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                cont.resume(net.get(url, 2 shl 20, cancel))
            } catch (e: CancellationException) {
                // the caller is gone
            } catch (e: Exception) {
                if (cont.isActive) cont.resumeWithException(e)
            }
        }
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
