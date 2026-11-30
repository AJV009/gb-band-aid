package com.ajv009.bandaid

import com.ajv009.bandaid.audio.Delayer
import com.ajv009.bandaid.audio.FocusRequester
import com.ajv009.bandaid.audio.MediaKeys
import com.ajv009.bandaid.audio.SpeechFocus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pausing phone audio during a band voice session: take focus at the start, give it back exactly once. */
class SpeechFocusTest {
    private class FakeFocus(var grant: Boolean = true) : FocusRequester {
        val calls = mutableListOf<String>()
        override fun request() = grant.also { calls += "request" }
        override fun abandon() { calls += "abandon" }
    }

    /** Records media keys; [music] says whether something plays. */
    private class FakeKeys(var music: Boolean = false) : MediaKeys {
        val sent = mutableListOf<String>()
        override fun isMusicActive() = music
        override fun pause() { sent += "pause"; music = false }
        override fun play() { sent += "play"; music = true }
    }

    /** Timers that fire only when the test says so. */
    private class FakeDelayer : Delayer {
        val pending = mutableListOf<Pair<Long, () -> Unit>>()
        override fun after(ms: Long, block: () -> Unit): () -> Unit {
            val entry = ms to block
            pending += entry
            return { pending.remove(entry) }
        }
        fun fireAll() = pending.toList().forEach { it.second() }
    }

    private class Rig(grant: Boolean = true, var on: Boolean = true, music: Boolean = false) {
        val focus = FakeFocus(grant); val keys = FakeKeys(music); val timers = FakeDelayer()
        val speech = SpeechFocus(focus, keys, timers, { on })
    }

    @Test fun takesFocusAtStartAndGivesItBackAtEnd() {
        val r = Rig()
        r.speech.start()
        assertTrue(r.speech.holding)
        assertEquals(listOf(SpeechFocus.TIMEOUT_MS), r.timers.pending.map { it.first })
        r.speech.stop()
        assertFalse(r.speech.holding)
        assertEquals(listOf("request", "abandon"), r.focus.calls)
        assertTrue("timeout cancelled", r.timers.pending.isEmpty())
    }

    @Test fun stopIsIdempotentAndSafeWithoutStart() {
        val r = Rig()
        r.speech.stop() // e.g. onUnbind of a session that never got focus
        r.speech.start(); r.speech.stop(); r.speech.stop(); r.speech.stop() // VOICE_END, then onUnbind, then onDestroy
        assertEquals(listOf("request", "abandon"), r.focus.calls)
    }

    @Test fun secondStartDoesNotRequestAgainButRearmsTheTimeout() {
        val r = Rig()
        r.speech.start(); r.speech.start() // bind then rebind without an unbind in between
        assertEquals(listOf("request"), r.focus.calls)
        assertEquals(1, r.timers.pending.size)
    }

    @Test fun timeoutGivesFocusBack() {
        val r = Rig()
        r.speech.start()
        r.timers.fireAll()
        assertFalse(r.speech.holding)
        assertEquals(listOf("request", "abandon"), r.focus.calls)
    }

    @Test fun settingOffNeverTouchesFocus() {
        val r = Rig(on = false)
        r.speech.start(); r.speech.stop()
        assertTrue(r.focus.calls.isEmpty())
        assertTrue(r.timers.pending.isEmpty())
    }

    @Test fun deniedFocusIsNotAbandonedAndArmsNoTimer() {
        val r = Rig(grant = false)
        r.speech.start(); r.speech.stop()
        assertEquals(listOf("request"), r.focus.calls)
        assertTrue(r.timers.pending.isEmpty())
    }

    @Test fun turningTheSettingOffMidSessionStillResumesAudio() {
        val r = Rig()
        r.speech.start(); r.on = false; r.speech.stop()
        assertEquals(listOf("request", "abandon"), r.focus.calls)
    }

    @Test fun nextSessionWorksAfterTheFirst() {
        val r = Rig()
        r.speech.start(); r.speech.stop(); r.speech.start(); r.speech.stop()
        assertEquals(listOf("request", "abandon", "request", "abandon"), r.focus.calls)
    }

    @Test fun grantedFocusSendsNoKeys() {
        val r = Rig(music = true)
        r.speech.start(); r.speech.stop()
        assertTrue(r.keys.sent.isEmpty())
    }

    @Test fun refusedFocusWithMusicPausesThenPlays() {
        val r = Rig(grant = false, music = true)
        r.speech.start()
        assertEquals(listOf("pause"), r.keys.sent); assertTrue(r.speech.pausedByKey)
        assertEquals("timeout armed for the key pause too", 1, r.timers.pending.size)
        r.speech.stop()
        assertEquals(listOf("pause", "play"), r.keys.sent)
        assertEquals("focus was refused: never abandoned", listOf("request"), r.focus.calls)
    }

    @Test fun refusedFocusWithSilenceDoesNothing() {
        val r = Rig(grant = false, music = false)
        r.speech.start(); r.speech.stop()
        assertTrue(r.keys.sent.isEmpty()); assertTrue(r.timers.pending.isEmpty())
    }

    @Test fun releaseTwiceSendsOnePlay() {
        val r = Rig(grant = false, music = true)
        r.speech.start(); r.speech.stop(); r.speech.stop() // VOICE_END then onUnbind
        assertEquals(listOf("pause", "play"), r.keys.sent)
    }

    @Test fun secondStartAfterKeyPauseDoesNotPauseAgainAndTimeoutPlays() {
        val r = Rig(grant = false, music = true)
        r.speech.start(); r.keys.music = true; r.speech.start() // rebind while still paused by us
        assertEquals(listOf("pause"), r.keys.sent)
        r.timers.fireAll()
        assertEquals(listOf("pause", "play"), r.keys.sent)
    }

    @Test fun keyPauseStaysOffWhenTheSettingIsOff() {
        val r = Rig(grant = false, on = false, music = true)
        r.speech.start(); r.speech.stop()
        assertTrue(r.keys.sent.isEmpty()); assertTrue(r.focus.calls.isEmpty())
    }
}
