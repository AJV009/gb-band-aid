package com.ajv009.bandaid.band

import com.ajv009.bandaid.tree.PressStyle
import com.ajv009.bandaid.tree.Tree
import com.ajv009.bandaid.trigger.Outcome
import kotlinx.coroutines.CompletableDeferred
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Answers band messages. Pure apart from the injected [tree], press [runner], [clock] and [newKey], so it is
 * testable without Android.
 *
 * Press key: any app can broadcast a forged band message, and the sender of a broadcast is not always
 * known. So the session has a random key that goes to the band only inside the `ok` / `tree` replies (and
 * [GbLink] sends those only to an allowed Gadgetbridge); a press without the current key is refused with a
 * fresh tree. EVERY `hello` rotates the key, verified sender or not: a forged hello costs the real band one
 * "Menu changed" (its next press is refused with the new key), and a key that leaked stops working at the next
 * hello. Presses that run are limited to 5 per 10 seconds, and refusals have their own limit (beyond it a
 * refusal gets a short "Slow down" and no tree), so forged traffic can't make the phone broadcast endlessly.
 *
 * Hellos are limited the same way (beyond 5 per 10 seconds they get no reply). The key is persisted through
 * [saveKey] / [loadKey] (private app storage) so a process restart doesn't refuse the band's next press.
 *
 * Resends: results are remembered for 5 minutes by (seq, item, version, key), and a resend that arrives while
 * the first press still runs waits for it, so a lost reply never runs a button twice.
 *
 * A run that comes back "Menu changed" (the item is gone, or the tree moved on mid-run) is followed by a fresh
 * tree, so the band redraws instead of offering the same dead button again.
 */
class BandSession(
    private val tree: () -> Tree,
    private val runner: suspend (id: String, version: Int, via: PressStyle?, seq: Int) -> Outcome,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newKey: () -> String = ::randomKey,
    private val loadKey: () -> String? = { null },
    private val saveKey: (String) -> Unit = {},
    private val style: () -> PressStyle = { PressStyle.HOLD2 },
) {
    private data class Id(val n: Int, val item: String, val v: Int, val k: String)
    private class Cached(val result: BandMessage.Result, val at: Long)
    private enum class Verdict { REFUSE, SLOW, CACHED, WAIT, RUN }

    private val lock = Any()
    private var key: String? = loadKey()
    private val hellos = ArrayDeque<Long>()
    private val recent = LinkedHashMap<Id, Cached>()
    private val running = HashMap<Id, CompletableDeferred<BandMessage.Result>>()
    private val starts = ArrayDeque<Long>()
    private val refusals = ArrayDeque<Long>()

    /**
     * Handles [msg], calling [send] for each reply as soon as it is ready. [verified] (the sender is a checked
     * Gadgetbridge) is informational: hellos rotate the key either way.
     */
    suspend fun handle(msg: BandMessage, verified: Boolean = false, send: suspend (BandMessage) -> Unit) {
        when (msg) {
            is BandMessage.Hello -> {
                val k = synchronized(lock) {
                    if (!within(hellos, clock())) return@handle
                    hellos.addLast(clock())
                    newKey().also(::setKey)
                }
                val st = style()
                send(if (msg.v == tree().wireVersion(st)) BandMessage.Ok(k) else BandMessage.TreeMsg(tree(), k, st))
            }
            is BandMessage.Press -> press(msg, send)
            else -> Unit
        }
    }

    /** Like [handle] but returns the replies in order. */
    suspend fun onMessage(msg: BandMessage, verified: Boolean = false): List<BandMessage> {
        val out = mutableListOf<BandMessage>()
        handle(msg, verified) { out += it }
        return out
    }

    /** Must be called with [lock] held; the key is also kept in private storage so a restart doesn't lose it. */
    private fun setKey(k: String) { key = k; saveKey(k) }

    private fun within(q: ArrayDeque<Long>, now: Long): Boolean {
        while (q.isNotEmpty() && now - q.first() > WINDOW_MS) q.removeFirst()
        return q.size < MAX_PRESSES
    }

    private suspend fun press(p: BandMessage.Press, send: suspend (BandMessage) -> Unit) {
        val id = Id(p.n, p.id, p.v, p.k)
        val current = tree()
        val st = style()
        var verdict = Verdict.RUN
        var cached: BandMessage.Result? = null
        var waitFor: CompletableDeferred<BandMessage.Result>? = null
        var mine: CompletableDeferred<BandMessage.Result>? = null
        var freshKey = ""
        synchronized(lock) {
            val now = clock()
            val good = key?.let { MessageDigest.isEqual(it.toByteArray(), p.k.toByteArray()) } == true
            recent.entries.removeAll { now - it.value.at > TTL_MS }
            when {
                good && recent[id] != null -> { verdict = Verdict.CACHED; cached = recent[id]!!.result }
                good && running[id] != null -> { verdict = Verdict.WAIT; waitFor = running[id] }
                !good || p.v != current.wireVersion(st) || p.via != st -> {
                    verdict = if (within(refusals, now)) Verdict.REFUSE else Verdict.SLOW
                    if (verdict == Verdict.REFUSE) refusals.addLast(now)
                    freshKey = key ?: newKey().also { setKey(it) }
                }
                !within(starts, now) -> verdict = Verdict.SLOW
                else -> { starts.addLast(now); mine = CompletableDeferred<BandMessage.Result>().also { running[id] = it } }
            }
        }
        when (verdict) {
            Verdict.CACHED -> send(cached!!)
            Verdict.WAIT -> { send(BandMessage.Busy(p.n)); send(waitFor!!.await()) }
            Verdict.SLOW -> send(BandMessage.Result(p.n, Outcome.fail(Outcome.SLOW_DOWN)))
            Verdict.REFUSE -> { send(BandMessage.Result(p.n, Outcome.fail(Outcome.STALE))); send(BandMessage.TreeMsg(current, freshKey, st)) }
            Verdict.RUN -> run(p, id, mine!!, send)
        }
    }

    /** Runs the press; the in-flight slot is always completed or removed, even if [send] throws. */
    private suspend fun run(p: BandMessage.Press, id: Id, slot: CompletableDeferred<BandMessage.Result>, send: suspend (BandMessage) -> Unit) {
        try {
            send(BandMessage.Busy(p.n))
            val result = BandMessage.Result(p.n, runner(p.id, kotlin.math.abs(p.v), p.via, p.n))
            synchronized(lock) {
                recent[id] = Cached(result, clock())
                while (recent.size > MAX_CACHED) recent.remove(recent.keys.first())
                running.remove(id)
            }
            slot.complete(result)
            send(result)
            if (result.outcome.text == Outcome.STALE) send(BandMessage.TreeMsg(tree(), synchronized(lock) { key ?: "" }, style()))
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
