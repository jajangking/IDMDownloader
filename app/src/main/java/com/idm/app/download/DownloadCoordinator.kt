package com.idm.app.download

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import com.idm.app.data.DownloadDao
import com.idm.app.data.DownloadEntity
import com.idm.app.data.DownloadStatus
import com.idm.app.data.Settings
import com.idm.app.service.DownloadService
import com.idm.app.util.FileUtils
import com.idm.app.util.NetworkUtils
import com.idm.app.util.UrlUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** Antrean unduhan: membatasi jumlah task paralel, mengatur prioritas, jeda/lanjut/batalkan. */
class DownloadCoordinator(
    private val app: Application,
    private val dao: DownloadDao,
    private val client: OkHttpClient,
    private val settings: Settings,
    val files: FileUtils
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val tasks = ConcurrentHashMap<Long, DownloadTask>()
    private val signal = Channel<Unit>(Channel.CONFLATED)
    private var pumpJob: kotlinx.coroutines.Job? = null

    val downloads = dao.observeAll()
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    suspend fun enqueue(urlInput: String, nameInput: String?, priority: Int): Long {
        val url = UrlUtils.normalize(urlInput)
        val base = if (nameInput.isNullOrBlank()) UrlUtils.nameFromUrl(url) else UrlUtils.sanitize(nameInput)
        val fileName = files.uniqueName(base)
        val entity = DownloadEntity(
            url = url,
            fileName = fileName,
            filePath = File(files.downloadsDir, fileName).absolutePath,
            priority = priority.coerceIn(1, 10),
            segmentCount = settings.current.segments,
            status = DownloadStatus.QUEUED
        )
        val id = dao.insert(entity)
        changed()
        startService()
        return id
    }

    fun pause(id: Long) = scope.launch {
        tasks[id]?.stop()
        dao.updateStatus(id, DownloadStatus.PAUSED, null)
        changed()
    }

    fun resume(id: Long) = scope.launch {
        val item = dao.getById(id) ?: return@launch
        if (item.status == DownloadStatus.COMPLETED) return@launch
        dao.updateStatus(id, DownloadStatus.QUEUED, null)
        changed()
        startService()
    }

    fun cancel(id: Long) = scope.launch {
        tasks[id]?.stop()
        val item = dao.getById(id) ?: return@launch
        dao.updateStatus(id, DownloadStatus.CANCELLED, null)
        dao.deleteSegments(id)
        files.deleteFiles(item.filePath)
        changed()
    }

    fun retry(id: Long) = scope.launch {
        val item = dao.getById(id) ?: return@launch
        if (item.status == DownloadStatus.COMPLETED) return@launch
        tasks[id]?.stop()
        dao.updateStatus(id, DownloadStatus.QUEUED, null)
        changed()
        startService()
    }

    fun delete(id: Long) = scope.launch {
        tasks[id]?.stop()
        val item = dao.getById(id) ?: return@launch
        files.deleteFiles(item.filePath)
        dao.delete(item)
        changed()
    }

    fun clearFinished() = scope.launch {
        val removable = downloads.value.filter {
            it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.CANCELLED
        }
        removable.forEach {
            tasks[it.id]?.stop()
            files.deleteFiles(it.filePath)
            dao.delete(it)
        }
        changed()
    }

    /** Dipanggil saat aplikasi dibuka / setelah reboot: task lama sudah mati, tandai jeda. */
    fun restore() = scope.launch {
        dao.pauseInterruptedDownloads()
        changed()
        if (dao.countPending() > 0) startService()
    }

    fun onNetworkAvailable() = changed()

    fun settingsChanged() = changed()

    private fun onFinished(id: Long) {
        tasks.remove(id)
        changed()
    }

    private fun changed() {
        signal.trySend(Unit)
        ensurePump()
    }

    private fun ensurePump() {
        if (pumpJob?.isActive == true) return
        pumpJob = scope.launch {
            while (true) {
                signal.receive()
                while (tasks.size < settings.current.maxConcurrent) {
                    if (settings.current.wifiOnly && !NetworkUtils.isUnmetered(app)) break
                    val next = dao.queuedDownloads().firstOrNull { !tasks.containsKey(it.id) } ?: break
                    val task = DownloadTask(next, dao, client, files) { id -> onFinished(id) }
                    tasks[next.id] = task
                    task.start()
                }
            }
        }
    }

    private fun startService() {
        runCatching {
            ContextCompat.startForegroundService(app, Intent(app, DownloadService::class.java))
        }
    }

    companion object {
        fun httpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", "Mozilla/5.0 (compatible; IDMDownloader/1.0)")
                    .build()
                chain.proceed(request)
            }
            .build()
    }
}
