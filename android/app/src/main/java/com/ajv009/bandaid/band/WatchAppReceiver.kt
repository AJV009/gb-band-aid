package com.ajv009.bandaid.band

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.ajv009.bandaid.App
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Receives band messages forwarded by Gadgetbridge and sends the session's replies back.
 *
 * Sender check: a broadcast receiver can't see who sent it unless the sender opts in. On Android 14+
 * `getSentFromUid()` is used when it gives a real uid, and that uid must belong to an allowed Gadgetbridge
 * (by package and signing certificate). When it is unavailable (older Android, or -1) the message is
 * accepted and "sender unknown" is logged; the broadcast is addressed to this app only, and a press can only
 * run buttons the user already made. Payload content is never logged.
 */
class WatchAppReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != GbLink.ACTION_RECEIVE) return
        val app = App.get(context)
        val uid = if (Build.VERSION.SDK_INT >= 34) sentFromUid() else -1
        if (uid >= 0) {
            if (!app.gb.isGadgetbridgeUid(uid)) { Log.w(TAG, "message from a sender that is not an allowed Gadgetbridge, ignored"); return }
        } else {
            Log.i(TAG, "sender unknown")
        }
        if (intent.getStringExtra("appId") != BAND_APP_ID.toString()) return
        val msg = runCatching { BandMessage.parse(PayloadCodec.decode(intent.getStringExtra("payload").orEmpty())) }.getOrNull() ?: return
        val device = intent.getStringExtra("device")
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.session.handle(msg) { app.gb.send(it, device) }
            } finally {
                pending.finish()
            }
        }
    }

    private fun sentFromUid(): Int = if (Build.VERSION.SDK_INT >= 34) getSentFromUid() else -1

    companion object {
        private const val TAG = "WatchAppReceiver"

        /** The PendingIntent Gadgetbridge records as this app's reply address (immutable, to this receiver). */
        fun replyTo(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 0,
            Intent(GbLink.ACTION_RECEIVE).setComponent(ComponentName(context, WatchAppReceiver::class.java)),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
