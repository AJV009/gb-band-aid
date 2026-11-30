package com.ajv009.bandaid.audio

/** Requests and abandons audio focus; the Android version is [AndroidFocus], tests use a fake. */
interface FocusRequester {
    /** Asks for transient focus; true when granted. */
    fun request(): Boolean

    /** Gives focus back so a paused player can resume. */
    fun abandon()
}

/** Media keys sent to whichever app plays; the Android version is [AndroidMediaKeys], tests use a fake. */
interface MediaKeys {
    /** True while some app is playing audio. */
    fun isMusicActive(): Boolean

    /** Sends a pause key (down + up) to the active player. */
    fun pause()

    /** Sends a play key (down + up) to the active player. */
    fun play()
}

/** Runs a block later; returns a function that cancels it. */
fun interface Delayer {
    /** Runs [block] after [ms] milliseconds unless the returned function is called first. */
    fun after(ms: Long, block: () -> Unit): () -> Unit
}

/**
 * Pauses phone audio while the user speaks to the band: [start] when a voice session begins, [stop] when listening is over.
 *
 * First choice is transient audio focus. Android 15+ refuses focus to a background app (Band-Aid is only bound by Gadgetbridge),
 * so when the request is refused and music is playing, a media PAUSE key is sent instead, and [stop] sends PLAY, but only when
 * Band-Aid paused it itself. Nothing is held longer than [timeoutMs]. [start] does nothing while [enabled] returns false.
 * Calls may come from any thread; every method is safe to call repeatedly.
 */
class SpeechFocus(
    private val requester: FocusRequester,
    private val keys: MediaKeys,
    private val delayer: Delayer,
    private val enabled: () -> Boolean,
    private val timeoutMs: Long = TIMEOUT_MS,
) {
    private var held = false
    private var paused = false
    private var cancelTimer: (() -> Unit)? = null

    /** True while Band-Aid holds focus. */
    val holding: Boolean @Synchronized get() = held

    /** True while playback is paused by Band-Aid's own media key. */
    val pausedByKey: Boolean @Synchronized get() = paused

    /** A voice session started: take focus, else pause with a media key if music plays; (re)arm the safety timeout. */
    @Synchronized
    fun start() {
        if (!enabled()) return
        if (!held && !paused) {
            held = runCatching { requester.request() }.getOrDefault(false)
            if (!held && runCatching { keys.isMusicActive() }.getOrDefault(false)) {
                paused = runCatching { keys.pause() }.isSuccess
            }
        }
        if (!held && !paused) return
        cancelTimer?.invoke()
        cancelTimer = delayer.after(timeoutMs) { stop() }
    }

    /** Listening is over (or the session ended some other way): give focus back, or press PLAY if Band-Aid paused the player. */
    @Synchronized
    fun stop() {
        cancelTimer?.invoke(); cancelTimer = null
        if (held) { held = false; runCatching { requester.abandon() } }
        if (paused) { paused = false; runCatching { keys.play() } }
    }

    companion object {
        /** Longest time focus is held (or playback kept paused), even if Gadgetbridge never ends the session. */
        const val TIMEOUT_MS = 60_000L
    }
}
