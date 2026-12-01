package com.idm.app

import android.app.Application
import com.idm.app.data.DownloadDatabase
import com.idm.app.data.Settings
import com.idm.app.download.DownloadCoordinator
import com.idm.app.download.NotificationHelper
import com.idm.app.util.FileUtils

class DownloadApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.coordinator.restore()
    }
}

class AppContainer(app: Application) {
    val dao = DownloadDatabase.get(app).dao()
    val settings = Settings(app)
    val files = FileUtils(app)
    val notifier = NotificationHelper(app)
    val coordinator = DownloadCoordinator(app, dao, DownloadCoordinator.httpClient(), settings, notifier, files)
}
