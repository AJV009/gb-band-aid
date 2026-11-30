package com.ajv009.bandaid.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent

/** The production [SpeechFocus] for [context]; [enabled] reads the user's setting. Timers run on the main looper. */
fun androidSpeechFocus(context: Context, enabled: () -> Boolean): SpeechFocus {
    val handler = Handler(Looper.getMainLooper())
    val delayer = Delayer { ms, block ->
        val r = Runnable(block)
        handler.postDelayed(r, ms)
        ({ handler.removeCallbacks(r) })
    }
    return SpeechFocus(AndroidFocus(context), AndroidMediaKeys(context), delayer, enabled)
}

/** Transient focus for speech: a playing app pauses (not ducks) and resumes when it is abandoned. Logs every result. */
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

    override fun request(): Boolean {
        val result = audio?.requestAudioFocus(request)
        val text = when (result) {
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> "granted"
            AudioManager.AUDIOFOCUS_REQUEST_FAILED -> "failed"
            AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> "delayed"
            else -> "no AudioManager"
        }
        Log.i(TAG, "Audio focus request: $text")
        return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    override fun abandon() {
        audio?.abandonAudioFocusRequest(request)
        Log.i(TAG, "Audio focus abandoned")
    }

    private companion object { const val TAG = "BandAidFocus" }
}

/** Media keys through [AudioManager.dispatchMediaKeyEvent], which reaches the active media session even from the background. */
class AndroidMediaKeys(context: Context) : MediaKeys {
    private val audio = context.getSystemService(AudioManager::class.java)

    override fun isMusicActive(): Boolean = audio?.isMusicActive == true

    override fun pause() = press(KeyEvent.KEYCODE_MEDIA_PAUSE)

    override fun play() = press(KeyEvent.KEYCODE_MEDIA_PLAY)

    /** Sends [code] as a key down followed by a key up. */
    private fun press(code: Int) {
        val a = audio ?: error("no AudioManager")
        val now = SystemClock.uptimeMillis()
        a.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
        a.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0))
        Log.i(TAG, "Media key sent: ${KeyEvent.keyCodeToString(code)}")
    }

    private companion object { const val TAG = "BandAidFocus" }
}
