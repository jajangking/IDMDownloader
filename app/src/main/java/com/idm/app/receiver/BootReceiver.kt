package com.idm.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.idm.app.DownloadApp

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != "android.intent.action.QUICKBOOT_POWERON"
        ) return
        (context.applicationContext as DownloadApp).container.coordinator.restore()
    }
}
