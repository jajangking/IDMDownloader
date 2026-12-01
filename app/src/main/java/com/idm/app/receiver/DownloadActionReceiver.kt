package com.idm.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.idm.app.DownloadApp

class DownloadActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val coordinator = (context.applicationContext as DownloadApp).container.coordinator
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        if (id < 0) return
        when (intent.action) {
            ACTION_PAUSE -> coordinator.pause(id)
            ACTION_RESUME -> coordinator.resume(id)
            ACTION_CANCEL -> coordinator.cancel(id)
        }
    }

    companion object {
        const val ACTION_PAUSE = "com.idm.app.action.PAUSE"
        const val ACTION_RESUME = "com.idm.app.action.RESUME"
        const val ACTION_CANCEL = "com.idm.app.action.CANCEL"
        const val EXTRA_ID = "extra_download_id"
    }
}
