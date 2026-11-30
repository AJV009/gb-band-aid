package com.ajv009.bandaid.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/** Requests and abandons audio focus; the Android version is [AndroidFocus], tests use a fake. */
interface FocusRequester {
    /** Asks for transient focus; true when granted. */
    fun request(): Boolean

    /** Gives focus back so a paused player can resume. */
    fun abandon()
}

/** Runs a block later; returns a function that cancels it. */
fun interface Delayer {
    fun after(ms: Long, block: () -> Unit): () -> Unit
}

/**
 * Pauses phone audio while the user speaks to the band: [start] when a voice session begins takes transient focus, [stop] gives
 * it back. Focus is never held longer than [timeoutMs]. [start] does nothing while [enabled] returns false. Calls may come from
 * any thread; every method is safe to call repeatedly.
 */
class SpeechFocus(
    private val requester: FocusRequester,
    private val delayer: Delayer,
    private val enabled: () -> Boolean,
    private val timeoutMs: Long = TIMEOUT_MS,
) {
    private var held = false
    private var cancelTimer: (() -> Unit)? = null

    /** True while Band-Aid holds focus. */
    val holding: Boolean @Synchronized get() = held

    /** A voice session started: take focus (if allowed and not held yet) and (re)arm the safety timeout. */
    @Synchronized
    fun start() {
        if (!enabled()) return
        if (!held) held = runCatching { requester.request() }.getOrDefault(false)
        if (!held) return
        cancelTimer?.invoke()
        cancelTimer = delayer.after(timeoutMs) { stop() }
    }

    /** Listening is over (or the session ended some other way): give focus back. */
    @Synchronized
    fun stop() {
        cancelTimer?.invoke(); cancelTimer = null
        if (!held) return
        held = false
        runCatching { requester.abandon() }
    }

    companion object {
        /** Longest time focus is held, even if Gadgetbridge never ends the session. */
        const val TIMEOUT_MS = 60_000L

        /** The production instance for [context]; [enabled] reads the user's setting. */
        fun android(context: Context, enabled: () -> Boolean): SpeechFocus {
            val handler = Handler(Looper.getMainLooper())
            val delayer = Delayer { ms, block ->
                val r = Runnable(block)
                handler.postDelayed(r, ms)
                ({ handler.removeCallbacks(r) })
            }
            return SpeechFocus(AndroidFocus(context), delayer, enabled)
        }
    }
}

/** Transient focus for speech: a playing app pauses (not ducks) and resumes when it is abandoned. */
class AndroidFocus(context: Context) : FocusRequester {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener { }
        .build()

    override fun request(): Boolean = audio?.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED

    override fun abandon() {
        audio?.abandonAudioFocusRequest(request)
    }
}
