package com.ajv009.bandaid.faces

import android.content.Context
import android.content.Intent
import com.ajv009.bandaid.band.GbLink
import com.ajv009.bandaid.band.WatchAppReceiver

/** Why a face command could (not) go out. */
enum class Sent { SENT, NEEDS_ADDRESS, NO_GADGETBRIDGE, NOT_ALLOWED }

/** What the Faces tab asks of Gadgetbridge. */
interface FaceCommands {
    /** Asks for the face list and the current face. */
    fun request(): Sent

    /** Switches the band to face [id]. */
    fun set(id: Int): Sent

    /** Deletes face [id] from the band. */
    fun delete(id: Int): Sent
}

/** One broadcast to make: [action] to [pkg] with the band address [device] and, for set and delete, the face [id]. */
data class FaceCommand(val action: String, val pkg: String, val device: String, val id: Int?)

/**
 * The commands to Gadgetbridge (same device + replyTo pattern as the watch-app messages), addressed to the package [GbLink]
 * allows. [transmit] does the actual broadcast ([broadcaster] on Android, a fake in tests).
 */
class GbFaces(private val gb: GbLink, private val transmit: (FaceCommand) -> Unit) : FaceCommands {
    override fun request() = send("WATCHFACES_REQUEST", null)
    override fun set(id: Int) = send("WATCHFACE_SET", id)
    override fun delete(id: Int) = send("WATCHFACE_DELETE", id)

    private fun send(command: String, id: Int?): Sent {
        val device = gb.bandAddress ?: return Sent.NEEDS_ADDRESS
        val pkg = gb.allowedPackage()
            ?: return if (gb.status.value == GbLink.Status.ALLOW_GADGETBRIDGE) Sent.NOT_ALLOWED else Sent.NO_GADGETBRIDGE
        transmit(FaceCommand(PREFIX + command, pkg, device, id))
        return Sent.SENT
    }

    companion object {
        private const val PREFIX = "nodomain.freeyourgadget.gadgetbridge.command."

        /** The real broadcast: `device`, `replyTo` (our explicit receiver) and, when set, the int extra `id`. */
        fun broadcaster(context: Context): (FaceCommand) -> Unit = { c ->
            val intent = Intent(c.action).setPackage(c.pkg).putExtra("device", c.device)
                .putExtra("replyTo", WatchAppReceiver.replyTo(context))
            c.id?.let { intent.putExtra("id", it) }
            context.sendBroadcast(intent)
        }
    }
}
