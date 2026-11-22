package com.ajv009.bandaid.band

import android.content.Context
import android.content.Intent
import com.ajv009.bandaid.bridge.CallerGuard

/** Android wiring for [GbLink]: stored address, installed-package lookup and the real broadcast. */
object AndroidGb {
    /** Gadgetbridge builds seen in the wild; other builds are found by prefix; the manifest queries launchable apps so Android 11+ lets us see them. */
    private val KNOWN = listOf(
        "nodomain.freeyourgadget.gadgetbridge", "nodomain.freeyourgadget.gadgetbridge.nightly",
        "nodomain.freeyourgadget.gadgetbridge.nightly_nopebble"
    )

    /** A [GbLink] that stores the band address in SharedPreferences and broadcasts through [context]. */
    fun link(context: Context, callers: CallerGuard): GbLink {
        val prefs = context.getSharedPreferences("band", Context.MODE_PRIVATE)
        val store = object : BandAddressStore {
            override var address: String?
                get() = prefs.getString("bandAddress", null)
                set(v) { prefs.edit().putString("bandAddress", v).apply() }
        }
        val pm = context.packageManager
        val installed = {
            (KNOWN + pm.getInstalledPackages(0).map { it.packageName }).distinct().filter { pkg ->
                runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
            }
        }
        return GbLink(store, installed, callers::isAllowedPackage, { Thread(it).start() }) { t ->
            val intent = Intent(GbLink.ACTION_SEND).setPackage(t.pkg)
                .putExtra("appId", t.appId).putExtra("device", t.device)
                .putExtra("replyTo", WatchAppReceiver.replyTo(context))
            t.payload?.let { intent.putExtra("payload", it) }
            context.sendBroadcast(intent)
        }
    }
}
