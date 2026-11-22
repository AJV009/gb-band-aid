package com.ajv009.bandaid.band

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ajv009.bandaid.App

/** Registers with Gadgetbridge after a reboot or an app update, and makes sure the periodic re-register is queued. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        App.get(context).gb.register()
        ReRegisterWorker.schedule(context)
    }
}
