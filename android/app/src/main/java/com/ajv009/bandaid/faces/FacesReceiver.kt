package com.ajv009.bandaid.faces

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.ajv009.bandaid.App
import com.ajv009.bandaid.band.GbLink

/** Receives Gadgetbridge's face list; like [com.ajv009.bandaid.band.WatchAppReceiver], the sender must be an allowed Gadgetbridge when Android reveals it. */
class FacesReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != FaceListing.ACTION) return
        val app = App.get(context)
        if (Build.VERSION.SDK_INT >= 34) {
            val uid = getSentFromUid()
            val gbUid = uid >= 0 && context.packageManager.getPackagesForUid(uid).orEmpty().any { it.startsWith(GbLink.GB_PREFIX) }
            if (uid >= 0 && !(gbUid && app.callers.isAllowed(uid))) { Log.w(TAG, "face list from a sender that is not an allowed Gadgetbridge, ignored"); return }
        }
        val listing = FaceListing.from(
            intent.getStringExtra("device"), intent.getIntArrayExtra("ids"), intent.getIntExtra("current", -1),
            intent.getStringArrayExtra("versions"), intent.getStringArrayExtra("names"),
        ) ?: return
        app.gb.learnAddress(listing.device)
        app.faces.onListing(listing)
    }

    private companion object {
        const val TAG = "FacesReceiver"
    }
}
