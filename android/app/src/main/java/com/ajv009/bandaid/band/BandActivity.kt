package com.ajv009.bandaid.band

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** When the band last sent a message (kept across restarts), for the Setup screen. */
class BandActivity(context: Context) {
    private val prefs = context.getSharedPreferences("band", Context.MODE_PRIVATE)
    private val flow = MutableStateFlow(prefs.getLong(KEY, 0L))

    /** Epoch millis of the last band message, or 0 when none arrived yet. */
    val lastMessage: StateFlow<Long> = flow

    /** Notes that a band message just arrived. */
    fun touch(now: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY, now).apply()
        flow.value = now
    }

    private companion object { const val KEY = "lastMessageAt" }
}
