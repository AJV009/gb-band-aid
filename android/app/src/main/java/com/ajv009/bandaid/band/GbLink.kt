package com.ajv009.bandaid.band

import android.content.Context
import android.content.Intent
import android.util.Log
import com.ajv009.bandaid.bridge.CallerGuard

/** Band app id (decimal text on the intent API); must match the id in the band app. */
const val BAND_APP_ID = 5271193

/**
 * The link to Gadgetbridge's watch-app intent API. Gadgetbridge builds and strips the transport frames itself,
 * so only base64 JSON bodies are exchanged. Messages go to every installed Gadgetbridge package the user
 * allowed under callers; Gadgetbridge treats the creator of the `replyTo` PendingIntent as the companion app.
 */
class GbLink(private val context: Context, private val callers: CallerGuard) {
    /** Registers as the companion for the band app (the send intent without a payload). */
    fun register() = broadcast(null, null)

    /** Sends [msg] to the band; [device] is its address, or null for Gadgetbridge's default device. */
    fun send(msg: BandMessage, device: String? = null) = broadcast(PayloadCodec.encode(msg.toJson()), device)

    /** True when [uid] belongs to an allowed, signature-checked Gadgetbridge package. */
    fun isGadgetbridgeUid(uid: Int): Boolean =
        callers.isAllowed(uid) && context.packageManager.getPackagesForUid(uid).orEmpty().any(::isGadgetbridge)

    private fun broadcast(payload: String?, device: String?) {
        val targets = callers.allowed.value.map { it.pkg }.filter { isGadgetbridge(it) && installed(it) }
        for (pkg in targets) {
            val intent = Intent(ACTION_SEND).setPackage(pkg)
                .putExtra("appId", BAND_APP_ID.toString())
                .putExtra("replyTo", WatchAppReceiver.replyTo(context))
            payload?.let { intent.putExtra("payload", it) }
            device?.let { intent.putExtra("device", it) }
            runCatching { context.sendBroadcast(intent) }.onFailure { Log.w(TAG, "send to $pkg failed: ${it.javaClass.simpleName}") }
        }
    }

    private fun installed(pkg: String) = runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
    private fun isGadgetbridge(pkg: String) = pkg.startsWith(GB_PREFIX)

    companion object {
        const val ACTION_SEND = "nodomain.freeyourgadget.gadgetbridge.command.SEND_WATCH_APP_MESSAGE"
        const val ACTION_RECEIVE = "nodomain.freeyourgadget.gadgetbridge.action.WATCH_APP_MESSAGE"
        private const val GB_PREFIX = "nodomain.freeyourgadget.gadgetbridge"
        private const val TAG = "GbLink"
    }
}
