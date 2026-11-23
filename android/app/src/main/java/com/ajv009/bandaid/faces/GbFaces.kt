package com.ajv009.bandaid.faces

import android.content.Context
import android.content.Intent
import com.ajv009.bandaid.band.GbLink
import com.ajv009.bandaid.band.WatchAppReceiver

/** What the Faces tab asks of Gadgetbridge; each returns false when nothing could be sent (no band address or no allowed Gadgetbridge). */
interface FaceCommands {
    /** Asks for the face list and the current face. */
    fun request(): Boolean

    /** Switches the band to face [id]. */
    fun set(id: Int): Boolean

    /** Deletes face [id] from the band. */
    fun delete(id: Int): Boolean
}

/** The broadcasts to Gadgetbridge (same device + replyTo pattern as the watch-app messages), sent to the package [GbLink] allows. */
class GbFaces(private val context: Context, private val gb: GbLink) : FaceCommands {
    override fun request() = send("WATCHFACES_REQUEST", null)
    override fun set(id: Int) = send("WATCHFACE_SET", id)
    override fun delete(id: Int) = send("WATCHFACE_DELETE", id)

    private fun send(command: String, id: Int?): Boolean {
        val pkg = gb.allowedPackage() ?: return false
        val device = gb.bandAddress ?: return false
        val intent = Intent("$PREFIX$command").setPackage(pkg).putExtra("device", device)
            .putExtra("replyTo", WatchAppReceiver.replyTo(context))
        id?.let { intent.putExtra("id", it) }
        context.sendBroadcast(intent)
        return true
    }

    companion object {
        private const val PREFIX = "nodomain.freeyourgadget.gadgetbridge.command."
    }
}
