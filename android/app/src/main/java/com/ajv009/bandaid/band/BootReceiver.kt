package com.ajv009.bandaid.band

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ajv009.bandaid.App

/** Registers (off the main thread, since it checks signatures) with Gadgetbridge after a reboot or an app update, and makes sure the periodic re-register is queued. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = App.get(context)
        val pending = goAsync()
        ReRegisterWorker.schedule(context)
        Thread { try { app.gb.register() } finally { pending.finish() } }.start()
    }
}
