package com.idm.app.service

import android.app.Service
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.IBinder
import com.idm.app.DownloadApp
import com.idm.app.data.DownloadStatus
import com.idm.app.download.DownloadCoordinator
import com.idm.app.download.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val container get() = (application as DownloadApp).container
    private val coordinator: DownloadCoordinator get() = container.coordinator
    private val notifier: NotificationHelper get() = container.notifier
    private val notifiedDone = mutableSetOf<Long>()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = coordinator.onNetworkAvailable()
        override fun onLost(network: Network) = coordinator.onNetworkAvailable()
    }

    override fun onCreate() {
        super.onCreate()
        startForeground(NotificationHelper.SUMMARY_ID, notifier.buildSummary(emptyList()))
        registerNetworkCallback()

        scope.launch {
            coordinator.downloads.collect { list ->
                val active = list.filter {
                    it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED
                }
                notifier.post(NotificationHelper.SUMMARY_ID, notifier.buildSummary(active))

                list.forEach { item ->
                    when (item.status) {
                        DownloadStatus.RUNNING,
                        DownloadStatus.QUEUED,
                        DownloadStatus.PAUSED,
                        DownloadStatus.FAILED -> notifier.post(
                            NotificationHelper.notificationId(item.id),
                            notifier.buildFor(item)
                        )

                        DownloadStatus.COMPLETED -> {
                            if (notifiedDone.add(item.id)) {
                                notifier.post(
                                    NotificationHelper.notificationId(item.id),
                                    notifier.buildFor(item)
                                )
                            }
                        }

                        DownloadStatus.CANCELLED -> {
                            notifiedDone.remove(item.id)
                            notifier.cancel(NotificationHelper.notificationId(item.id))
                        }
                    }
                }

                if (active.isEmpty() && list.none { it.status == DownloadStatus.QUEUED }) {
                    stopSelf()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NotificationHelper.SUMMARY_ID, notifier.buildSummary(emptyList()))
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.unregisterNetworkCallback(networkCallback)
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun registerNetworkCallback() {
        runCatching {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, networkCallback)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
