package com.ajv009.bandaid

import com.ajv009.bandaid.faces.Cancel
import com.ajv009.bandaid.faces.DeletePlan
import com.ajv009.bandaid.faces.FaceCache
import com.ajv009.bandaid.faces.FaceCommands
import com.ajv009.bandaid.faces.FaceListing
import com.ajv009.bandaid.faces.FacesHub
import com.ajv009.bandaid.faces.ImageLoader
import com.ajv009.bandaid.faces.NetReply
import com.ajv009.bandaid.faces.Sent
import com.ajv009.bandaid.faces.ZeppClient
import com.ajv009.bandaid.faces.ZeppNet
import java.io.File
import java.nio.file.Files
import java.util.Collections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private class NoNet : ZeppNet {
    override fun get(url: String, maxBytes: Int, cancel: Cancel?) = NetReply(404, ByteArray(0))
    override fun postJson(url: String, json: String) = NetReply(404, ByteArray(0))
}

private class Recorder : FaceCommands {
    val sent: MutableList<String> = Collections.synchronizedList(mutableListOf())
    override fun request() = Sent.SENT.also { sent += "request" }
    override fun set(id: Int) = Sent.SENT.also { sent += "set $id" }
    override fun delete(id: Int) = Sent.SENT.also { sent += "delete $id" }
    fun commands() = sent.filter { it != "request" }
}

/** Deleting the face on screen: switch first, delete after the band confirms, safety net and guard. */
class FacesDeleteTest {
    private val A = 0x2CF1; private val X = 1039400; private val Y = 107013; private val Z = 555
    private fun list(vararg ids: Int, current: Int) = FaceListing.from("AA", ids, current, null, null)!!
    private fun hub(rec: Recorder, dir: File = Files.createTempDirectory("fd").toFile(), answer: Long = 8_000, guard: Long = 3_000) =
        FacesHub(rec, ZeppClient(NoNet(), pauseMs = 0), ImageLoader(NoNet()), FaceCache(dir), CoroutineScope(SupervisorJob() + Dispatchers.IO),
            answer, 600_000, 50, guard) // no store lookups in these tests

    @Test fun fallbackOrder() {
        val l = list(X, A, Y, current = X)
        assertEquals("previous current, when still listed", Y, DeletePlan.choose(l, X, Y))
        assertEquals("previous gone: first built-in", A, DeletePlan.choose(l, X, 999))
        assertEquals("previous is the deleted one: ignored", A, DeletePlan.choose(l, X, X))
        assertEquals("no built-in: first other", Y, DeletePlan.choose(list(X, Y, Z, current = X), X, null))
        assertNull("only face", DeletePlan.choose(list(X, current = X), X, null))
    }

    @Test fun activeFaceIsSwitchedAwayFromBeforeItIsDeleted() {
        val rec = Recorder(); val h = hub(rec)
        h.onListing(list(X, A, Y, current = X))
        assertEquals("nothing is sent until delete() (the confirmation)", emptyList<String>(), rec.commands())
        h.delete(X)
        assertEquals(listOf("set $A"), rec.commands()); assertEquals(A, h.switching.value); assertEquals(X, h.deletingId.value)
        h.onListing(list(X, A, Y, current = X)) // band has not switched yet
        assertEquals(listOf("set $A"), rec.commands())
        h.onListing(list(X, A, Y, current = A))
        assertEquals(listOf("set $A", "delete $X"), rec.commands())
    }

    @Test fun noSwitchMeansNoDelete() {
        val rec = Recorder(); val h = hub(rec, answer = 60)
        h.onListing(list(X, A, current = X)); h.delete(X)
        Thread.sleep(250)
        assertEquals(listOf("set $A"), rec.commands())
        assertEquals(FacesHub.SWITCH_FAILED, h.message.value); assertNull(h.deletingId.value); assertNull(h.switching.value)
    }

    @Test fun nonCurrentDeleteIsUnchanged() {
        val rec = Recorder(); val h = hub(rec)
        h.onListing(list(X, A, Y, current = A)); h.delete(Y)
        assertEquals(listOf("delete $Y"), rec.commands())
    }

    @Test fun safetyNetSetsAFaceOnceWhenTheBandReportsAMissingOne() {
        val rec = Recorder(); val h = hub(rec)
        h.onListing(list(X, A, Y, current = A)); h.delete(Y)
        h.onListing(list(X, A, Y, current = A)) // still listed: nothing yet
        h.onListing(list(X, A, current = Y)) // deleted face reported as current
        assertEquals(listOf("delete $Y", "set $A"), rec.commands())
        h.onListing(list(X, A, current = Y))
        assertEquals("only once", listOf("delete $Y", "set $A"), rec.commands())
    }

    @Test fun bandsImmediateCurrentIsNotShownRightAfterDeletingTheActiveFace() {
        val rec = Recorder(); val h = hub(rec, guard = 400)
        h.onListing(list(X, A, Y, current = X)); h.delete(X)
        h.onListing(list(X, A, Y, current = A)) // switched: delete goes out, guard starts
        h.onListing(list(A, Y, current = Y)) // band's bogus "first face" report
        assertEquals(-1, h.listing.value!!.currentId)
        h.onListing(list(A, Y, current = A))
        assertEquals(A, h.listing.value!!.currentId)
        Thread.sleep(600)
        assertEquals("guard over: a fresh state is asked for", "request", rec.sent.last())
    }

    @Test fun previousCurrentIsRememberedAcrossRestarts() {
        val dir = Files.createTempDirectory("fd").toFile()
        val h = hub(Recorder(), dir)
        h.onListing(list(X, A, Y, current = Y)); h.onListing(list(X, A, Y, current = X))
        val again = hub(Recorder(), dir)
        again.onListing(list(X, A, Y, current = X))
        assertEquals(Y, again.fallbackFor(X))
    }

    @Test fun aPendingSwitchBlocksDeleteAndFurtherSwitches() {
        val rec = Recorder(); val h = hub(rec)
        h.onListing(list(X, A, Y, current = A))
        h.set(X)
        assertEquals(true, h.busy.value)
        h.delete(X) // the face we are switching to: not "current" yet, but must not be deleted
        h.set(Y) // ignored
        assertEquals(listOf("set $X"), rec.commands())
        h.onListing(list(X, A, Y, current = X))
        assertEquals(false, h.busy.value)
    }

    @Test fun theFallbackCannotBeDeletedWhileTheSwitchIsPending() {
        val dir = Files.createTempDirectory("fd").toFile(); val rec = Recorder(); val h = hub(rec, dir)
        h.onListing(list(X, A, Y, current = Y)); h.onListing(list(X, A, Y, current = X)) // previous = Y
        h.delete(X)
        assertEquals(listOf("set $Y"), rec.commands())
        h.delete(Y)
        h.delete(X)
        assertEquals("nothing else goes out", listOf("set $Y"), rec.commands())
        h.onListing(list(X, A, Y, current = Y))
        assertEquals(listOf("set $Y", "delete $X"), rec.commands())
    }

    @Test fun unknownCurrentRefusesDeleteAndAsksForAFreshList() {
        val rec = Recorder(); val h = hub(rec)
        h.onListing(list(X, A, Y, current = -1))
        h.delete(Y)
        assertEquals(emptyList<String>(), rec.commands())
        assertEquals(FacesHub.WAITING, h.message.value)
        assertEquals("request", rec.sent.last())
    }

    @Test fun nothingIsDeletedInsideTheGuardWindow() {
        val rec = Recorder(); val h = hub(rec, guard = 2_000)
        h.onListing(list(X, A, Y, current = X)); h.delete(X)
        h.onListing(list(X, A, Y, current = A)); h.onListing(list(A, Y, current = A)) // X deleted, guard on
        rec.sent.clear()
        h.delete(Y)
        assertEquals(emptyList<String>(), rec.commands())
        assertEquals(FacesHub.WAITING, h.message.value)
    }

    @Test fun aLateConfirmationAfterTheTimeoutDeletesNothing() {
        val rec = Recorder(); val h = hub(rec, answer = 60)
        h.onListing(list(X, A, current = X)); h.delete(X)
        Thread.sleep(250)
        assertEquals(FacesHub.SWITCH_FAILED, h.message.value)
        h.onListing(list(X, A, current = A)) // band switched, too late
        assertEquals(listOf("set $A"), rec.commands())
        assertEquals(false, h.busy.value)
    }

    @Test fun theFallbackNamedInTheDialogIsTheOneUsed() {
        val rec = Recorder(); val h = hub(rec)
        h.onListing(list(X, A, Y, current = X))
        h.delete(X, Y) // dialog named Y, although the built-in A would be the default
        assertEquals(listOf("set $Y"), rec.commands())
        val rec2 = Recorder(); val h2 = hub(rec2)
        h2.onListing(list(X, A, current = X))
        h2.delete(X, X) // never the face being deleted
        assertEquals(emptyList<String>(), rec2.commands()); assertEquals(FacesHub.NO_FALLBACK, h2.message.value)
    }

    @Test fun theDeletedFaceIsNotRememberedAsPrevious() {
        val dir = Files.createTempDirectory("fd").toFile(); val h = hub(Recorder(), dir)
        h.onListing(list(X, A, Y, current = Y)); h.onListing(list(X, A, Y, current = X)) // previous = Y
        h.delete(X)
        h.onListing(list(X, A, Y, current = Y)) // switched; DELETE goes out
        h.onListing(list(A, Y, current = Y))
        val again = hub(Recorder(), dir)
        again.onListing(list(A, Y, Z, current = Z))
        assertEquals("previous is still Y, not the deleted X", Y, again.fallbackFor(Z))
    }

    @Test fun deleteIsNotRepeatedIfTheBandNeverChanges() {
        val rec = Recorder(); val h = hub(rec, answer = 500)
        h.onListing(list(X, A, Y, current = A)); h.delete(Y)
        h.onListing(list(X, A, Y, current = A)); Thread.sleep(200)
        assertEquals("only a soft hint before the deadline", FacesHub.STILL_DELETING, h.message.value)
        assertEquals(true, h.busy.value); assertEquals(Y, h.deletingId.value)
        Thread.sleep(600)
        assertEquals(FacesHub.DELETE_FAILED, h.message.value); assertEquals(false, h.busy.value)
        h.onListing(list(X, A, current = Y)) // much later: no stale safety-net SET
        assertEquals(listOf("delete $Y"), rec.commands())
    }

    @Test fun lateListAfterTheHintStillCompletesTheDeleteWithItsSafetyNet() {
        val rec = Recorder(); val h = hub(rec)
        h.onListing(list(X, A, Y, current = A)); h.delete(Y)
        h.onListing(list(X, A, Y, current = A)) // Gadgetbridge's first list still has it
        Thread.sleep(200)
        assertEquals(FacesHub.STILL_DELETING, h.message.value)
        h.onListing(list(X, A, Y, current = A)) // another stale list: the hint stays, no flicker
        assertEquals(FacesHub.STILL_DELETING, h.message.value)
        h.onListing(list(X, A, current = Y)) // the real answer, later than the 2.5 s check but inside the 8 s deadline
        assertNull(h.message.value)
        assertEquals(false, h.busy.value); assertNull(h.deletingId.value)
        assertEquals("safety net still fired", listOf("delete $Y", "set $A"), rec.commands())
    }

    @Test fun noListAtAllBeforeTheDeadlineMeansNoAnswerNotFailed() {
        val rec = Recorder(); val h = hub(rec, answer = 150)
        h.onListing(list(X, A, Y, current = A)); h.delete(Y)
        Thread.sleep(400)
        assertNull(h.message.value)
        assertEquals(com.ajv009.bandaid.faces.LinkState.NO_ANSWER, h.link.value)
        assertEquals(false, h.busy.value)
    }

    @Test fun hintTimerStartsAtTheFirstStaleListNotTheLast() {
        val rec = Recorder(); val h = hub(rec)
        h.onListing(list(X, A, Y, current = A)); h.delete(Y)
        repeat(8) { h.onListing(list(X, A, Y, current = A)); Thread.sleep(30) } // a burst faster than the 50 ms hint time
        assertEquals(FacesHub.STILL_DELETING, h.message.value)
    }
}
