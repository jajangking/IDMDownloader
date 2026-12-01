package com.idm.app.download

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.idm.app.R
import com.idm.app.data.DownloadEntity
import com.idm.app.data.DownloadStatus
import com.idm.app.receiver.DownloadActionReceiver
import com.idm.app.ui.MainActivity
import com.idm.app.util.UrlUtils
import java.util.Locale

class NotificationHelper(private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannelCompat.Builder(CHANNEL_ID, android.app.NotificationManager.IMPORTANCE_LOW)
                .setName(context.getString(R.string.channel_name))
                .setDescription(context.getString(R.string.channel_description))
                .setShowBadge(false)
                .build()
            manager.createNotificationChannel(channel)
        }
    }

    @SuppressLint("MissingPermission") // Pengecekan izin ada di baris di bawah; notify juga dilindungi runCatching.
    fun post(id: Int, notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        // Izin bisa dicabut antara pengecekan dan pemanggilan; jangan sampai service crash.
        runCatching { manager.notify(id, notification) }
    }

    fun cancel(id: Int) = manager.cancel(id)

    fun buildSummary(active: List<DownloadEntity>): android.app.Notification {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val names = active.take(3).joinToString(", ") { it.fileName }
        val summary = if (active.isEmpty()) {
            context.getString(R.string.summary_ready)
        } else {
            context.resources.getQuantityString(R.plurals.summary_active, active.size, active.size, names)
        }
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(summary)
            .setContentIntent(pi)
            .setOngoing(active.isNotEmpty())
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(100, 0, active.isNotEmpty())
            .build()
    }

    fun buildFor(item: DownloadEntity): android.app.Notification {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context, item.id.toInt() + 10_000,
            intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val percent = if (item.totalBytes > 0) {
            ((item.downloadedBytes * 100) / item.totalBytes).coerceIn(0, 100).toInt()
        } else 0

        val totalText = if (item.totalBytes > 0) {
            formatBytes(item.totalBytes)
        } else {
            context.getString(R.string.unknown_size)
        }
        val statusText = when (item.status) {
            DownloadStatus.RUNNING -> context.getString(
                R.string.running_speed,
                formatSpeed(item.speedBps), formatBytes(item.downloadedBytes), totalText
            )
            DownloadStatus.QUEUED -> context.getString(R.string.queued_priority, item.priority)
            DownloadStatus.PAUSED -> context.getString(R.string.paused_bytes, formatBytes(item.downloadedBytes))
            DownloadStatus.FAILED -> item.error ?: context.getString(R.string.status_failed)
            else -> item.fileName
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(item.fileName)
            .setContentText(statusText)
            .setStyle(NotificationCompat.BigTextStyle().bigText("${UrlUtils.host(item.url)}\n$statusText"))
            .setContentIntent(pi)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.QUEUED)

        when (item.status) {
            DownloadStatus.RUNNING -> builder.setProgress(100, percent, false)
            DownloadStatus.QUEUED -> builder.setProgress(100, 0, true)
            else -> builder.setProgress(0, 0, false)
        }

        if (item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.QUEUED) {
            builder.addAction(
                R.drawable.ic_action_pause, context.getString(R.string.pause),
                actionPending(DownloadActionReceiver.ACTION_PAUSE, item.id, item.id.toInt() * 3 + 1)
            )
        }
        if (item.status == DownloadStatus.PAUSED || item.status == DownloadStatus.FAILED) {
            builder.addAction(
                R.drawable.ic_action_play, context.getString(R.string.resume),
                actionPending(DownloadActionReceiver.ACTION_RESUME, item.id, item.id.toInt() * 3 + 2)
            )
        }
        builder.addAction(
            R.drawable.ic_action_cancel, context.getString(R.string.cancel),
            actionPending(DownloadActionReceiver.ACTION_CANCEL, item.id, item.id.toInt() * 3 + 3)
        )

        return builder.build()
    }

    private fun actionPending(action: String, id: Long, requestCode: Int): PendingIntent {
        val intent = Intent(context, DownloadActionReceiver::class.java).setAction(action)
            .putExtra(DownloadActionReceiver.EXTRA_ID, id)
        return PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val CHANNEL_ID = "idm_downloads"
        const val SUMMARY_ID = 1000

        fun notificationId(downloadId: Long): Int = downloadId.toInt() + 2_000

        fun formatBytes(bytes: Long): String {
            if (bytes < 1024) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024) return "%.1f KB".format(Locale.US, kb)
            val mb = kb / 1024.0
            if (mb < 1024) return "%.1f MB".format(Locale.US, mb)
            return "%.2f GB".format(Locale.US, mb / 1024.0)
        }

        fun formatSpeed(bps: Long): String = if (bps <= 0) "0 B/s" else "${formatBytes(bps)}/s"
    }
}
