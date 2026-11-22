package com.ajv009.bandaid.band

import com.ajv009.bandaid.tree.Safety
import com.ajv009.bandaid.tree.Tree
import com.ajv009.bandaid.trigger.Outcome
import kotlinx.coroutines.CompletableDeferred
import java.security.SecureRandom

/**
 * Answers band messages. Pure apart from the injected [tree], press [runner], [clock] and [newKey], so it is
 * testable without Android.
 *
 * Press key: any app can broadcast a forged band message, and the sender of a broadcast is not always
 * known. So each `hello` makes a fresh random key that goes to the band only inside the `ok` / `tree`
 * replies (phone to Gadgetbridge to band, which other apps can't read); a press without the current key is
 * refused and answered with a fresh tree. Presses are also limited to 5 per 10 seconds.
 *
 * Resends: results are remembered for 5 minutes by (seq, item, version, key), and a resend that arrives while
 * the first press still runs waits for it, so a lost reply never runs a button twice.
 */
class BandSession(
    private val tree: () -> Tree,
    private val runner: suspend (id: String, version: Int, via: Safety, seq: Int) -> Outcome,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newKey: () -> String = ::randomKey,
) {
    private data class Id(val n: Int, val item: String, val v: Int, val k: String)
    private class Cached(val result: BandMessage.Result, val at: Long)

    private val lock = Any()
    private var key: String? = null
    private val recent = LinkedHashMap<Id, Cached>()
    private val running = HashMap<Id, CompletableDeferred<BandMessage.Result>>()
    private val starts = ArrayDeque<Long>()

    /** Handles [msg], calling [send] for each reply as soon as it is ready (so Busy goes out before a slow press ends). */
    suspend fun handle(msg: BandMessage, send: suspend (BandMessage) -> Unit) {
        when (msg) {
            is BandMessage.Hello -> {
                val k = newKey().also { synchronized(lock) { key = it } }
                send(if (msg.v == tree().version) BandMessage.Ok(k) else BandMessage.TreeMsg(tree(), k))
            }
            is BandMessage.Press -> press(msg, send)
            else -> Unit
        }
    }

    /** Like [handle] but returns the replies in order. */
    suspend fun onMessage(msg: BandMessage): List<BandMessage> {
        val out = mutableListOf<BandMessage>()
        handle(msg) { out += it }
        return out
    }

    private suspend fun refuse(n: Int, send: suspend (BandMessage) -> Unit) {
        send(BandMessage.Result(n, Outcome.fail(Outcome.STALE)))
        send(BandMessage.TreeMsg(tree(), synchronized(lock) { key } ?: newKey().also { synchronized(lock) { key = it } }))
    }

    private suspend fun press(p: BandMessage.Press, send: suspend (BandMessage) -> Unit) {
        val id = Id(p.n, p.id, p.v, p.k)
        var mine: CompletableDeferred<BandMessage.Result>? = null
        var waitFor: CompletableDeferred<BandMessage.Result>? = null
        var cachedResult: BandMessage.Result? = null
        var slow = false
        var badKey = false
        synchronized(lock) {
            if (key == null || p.k != key) { badKey = true; return@synchronized }
            val now = clock()
            recent.entries.removeAll { now - it.value.at > TTL_MS }
            cachedResult = recent[id]?.result
            waitFor = running[id]
            if (cachedResult != null || waitFor != null) return@synchronized
            while (starts.isNotEmpty() && now - starts.first() > WINDOW_MS) starts.removeFirst()
            if (starts.size >= MAX_PRESSES) { slow = true; return@synchronized }
            starts.addLast(now)
            mine = CompletableDeferred<BandMessage.Result>().also { running[id] = it }
        }
        when {
            badKey -> refuse(p.n, send)
            cachedResult != null -> send(cachedResult!!)
            waitFor != null -> { send(BandMessage.Busy(p.n)); send(waitFor!!.await()) }
            slow -> send(BandMessage.Result(p.n, Outcome.fail(Outcome.SLOW_DOWN)))
            else -> run(p, id, mine!!, send)
        }
    }

    private suspend fun run(p: BandMessage.Press, id: Id, slot: CompletableDeferred<BandMessage.Result>, send: suspend (BandMessage) -> Unit) {
        val current = tree()
        if (p.v != current.version) {
            synchronized(lock) { running.remove(id) }
            val stale = BandMessage.Result(p.n, Outcome.fail(Outcome.STALE))
            slot.complete(stale)
            send(stale); send(BandMessage.TreeMsg(current, p.k))
            return
        }
        send(BandMessage.Busy(p.n))
        try {
            val result = BandMessage.Result(p.n, runner(p.id, p.v, p.via, p.n))
            synchronized(lock) {
                recent[id] = Cached(result, clock())
                while (recent.size > MAX_CACHED) recent.remove(recent.keys.first())
                running.remove(id)
            }
            slot.complete(result)
            send(result)
        } catch (e: Throwable) {
            synchronized(lock) { running.remove(id) }
            slot.completeExceptionally(e)
            throw e
        }
    }

    private companion object {
        const val MAX_CACHED = 32
        const val TTL_MS = 5 * 60_000L
        const val WINDOW_MS = 10_000L
        const val MAX_PRESSES = 5
        val random = SecureRandom()

        fun randomKey(): String = ByteArray(16).also(random::nextBytes).joinToString("") { "%02x".format(it) }
    }
}
