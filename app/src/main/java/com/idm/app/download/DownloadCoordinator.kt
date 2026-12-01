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
    private val notifier: NotificationHelper,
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
        require(UrlUtils.isValidUrl(url)) { "URL tidak valid" }
        require(!UrlUtils.isHttp(url) || settings.current.allowHttp) {
            "HTTP tidak diizinkan. Aktifkan di Pengaturan."
        }
        val base = if (nameInput.isNullOrBlank()) UrlUtils.nameFromUrl(url) else UrlUtils.sanitize(nameInput)
        val fileName = uniqueNameForNew(base)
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

    /** Nama unik terhadap file di disk dan entri database (unduhan yang masih antre belum punya file). */
    private suspend fun uniqueNameForNew(base: String): String {
        val dot = base.lastIndexOf('.')
        val stem = if (dot > 0) base.substring(0, dot) else base
        val ext = if (dot > 0) base.substring(dot) else ""
        for (i in 0 until 1_000) {
            val candidate = if (i == 0) base else "$stem ($i)$ext"
            val path = File(files.downloadsDir, candidate).absolutePath
            val fileExists = File(path).exists() || File("$path.part").exists()
            val dbConflict = dao.countNameConflicts(path, candidate, 0L) > 0
            if (!fileExists && !dbConflict) return candidate
        }
        return files.uniqueName(base)
    }

    fun pause(id: Long) = scope.launch {
        tasks[id]?.stopAndWait()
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
        tasks[id]?.stopAndWait()
        val item = dao.getById(id) ?: return@launch
        dao.updateStatus(id, DownloadStatus.CANCELLED, null)
        dao.deleteSegments(id)
        files.deleteFiles(item.filePath, item.publicUri)
        notifier.cancel(NotificationHelper.notificationId(id))
        changed()
    }

    /**
     * Pindahkan hasil unduhan lama ke folder Download/IDMDownloader.
     * Dipakai untuk unduhan COMPLETED yang dibuat sebelum fitur folder publik ada.
     */
    suspend fun exportToPublic(id: Long): Result<Unit> {
        val item = dao.getById(id) ?: return Result.failure(java.io.IOException("Unduhan tidak ditemukan"))
        if (item.publicUri != null) return Result.success(Unit)
        if (item.status != DownloadStatus.COMPLETED) {
            return Result.failure(java.io.IOException("Unduhan belum selesai"))
        }
        val source = File(item.filePath)
        if (!source.exists()) return Result.failure(java.io.IOException("File unduhan tidak ditemukan"))
        return runCatching {
            val exported = files.exportToPublic(source, item.fileName, item.mimeType)
            source.delete()
            dao.updatePublicUri(id, exported.uri.toString())
            changed()
        }
    }

    fun retry(id: Long) = scope.launch {
        val item = dao.getById(id) ?: return@launch
        if (item.status == DownloadStatus.COMPLETED) return@launch
        tasks[id]?.stopAndWait()
        dao.updateStatus(id, DownloadStatus.QUEUED, null)
        changed()
        startService()
    }

    fun delete(id: Long) = scope.launch {
        tasks[id]?.stopAndWait()
        val item = dao.getById(id) ?: return@launch
        files.deleteFiles(item.filePath, item.publicUri)
        dao.delete(item)
        notifier.cancel(NotificationHelper.notificationId(id))
        changed()
    }

    fun clearFinished() = scope.launch {
        val removable = downloads.value.filter {
            it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.CANCELLED
        }
        removable.forEach {
            tasks[it.id]?.stopAndWait()
            files.deleteFiles(it.filePath, it.publicUri)
            dao.delete(it)
            notifier.cancel(NotificationHelper.notificationId(it.id))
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
