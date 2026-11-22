package com.ajv009.bandaid.band

import com.ajv009.bandaid.tree.Safety
import com.ajv009.bandaid.tree.Tree
import com.ajv009.bandaid.trigger.Outcome

/**
 * Answers band messages. Pure apart from the injected [tree], press [runner] and [clock], so it is testable
 * without Android. Recent press results are kept by sequence number so a resent press (a lost BLE reply) gets
 * the same answer without running twice.
 */
class BandSession(
    private val tree: () -> Tree,
    private val runner: suspend (id: String, version: Int, via: Safety, seq: Int) -> Outcome,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private class Cached(val result: BandMessage.Result, val at: Long)
    private val recent = LinkedHashMap<Int, Cached>()

    /** Handles [msg], calling [send] for each reply as soon as it is ready (so Busy goes out before a slow press ends). */
    suspend fun handle(msg: BandMessage, send: suspend (BandMessage) -> Unit) {
        when (msg) {
            is BandMessage.Hello -> send(if (msg.v == tree().version) BandMessage.Ok else BandMessage.TreeMsg(tree()))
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

    private suspend fun press(p: BandMessage.Press, send: suspend (BandMessage) -> Unit) {
        synchronized(recent) { cached(p.n) }?.let { send(it); return }
        val current = tree()
        if (p.v != current.version) {
            send(BandMessage.Result(p.n, Outcome.fail(Outcome.STALE)))
            send(BandMessage.TreeMsg(current))
            return
        }
        send(BandMessage.Busy(p.n))
        val result = BandMessage.Result(p.n, runner(p.id, p.v, p.via, p.n))
        synchronized(recent) {
            recent[p.n] = Cached(result, clock())
            while (recent.size > MAX_CACHED) recent.remove(recent.keys.first())
        }
        send(result)
    }

    private fun cached(n: Int): BandMessage.Result? {
        val now = clock()
        recent.entries.removeAll { now - it.value.at > TTL_MS }
        return recent[n]?.result
    }

    private companion object {
        const val MAX_CACHED = 32
        const val TTL_MS = 5 * 60_000L
    }
}
