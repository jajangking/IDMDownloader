package com.idm.app.download

import android.os.SystemClock
import com.idm.app.data.DownloadDao
import com.idm.app.data.DownloadEntity
import com.idm.app.data.DownloadStatus
import com.idm.app.data.SegmentEntity
import com.idm.app.util.FileUtils
import com.idm.app.util.SpeedTracker
import com.idm.app.util.UrlUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.Collections

/**
 * Satu unduhan. Jika server mendukung HTTP Range, file dibagi menjadi beberapa segmen
 * yang ditulis paralel ke satu file .part menggunakan RandomAccessFile pada offset berbeda.
 * Progres tiap segmen disimpan ke database sehingga bisa dilanjutkan setelah jeda/restart.
 */
class DownloadTask(
    private var entity: DownloadEntity,
    private val dao: DownloadDao,
    private val client: OkHttpClient,
    private val fileUtils: FileUtils,
    private val onFinished: (Long) -> Unit
) {
    private val job = Job()
    private val calls = Collections.synchronizedList(mutableListOf<Call>())
    private val speed = SpeedTracker()

    /** Selesai setelah status akhir ditulis, dipakai agar pembatalan tidak race dengan coordinator. */
    private val finished = CompletableDeferred<Unit>()

    @Volatile
    private var stopped = false

    fun start(): Job {
        val scope = CoroutineScope(job + Dispatchers.IO)
        val launched = scope.launch { run() }
        launched.invokeOnCompletion {
            finished.complete(Unit)
            onFinished(entity.id)
        }
        return launched
    }

    fun stop() {
        stopped = true
        job.cancel()
        synchronized(calls) { calls.toList() }.forEach { runCatching { it.cancel() } }
    }

    /** Hentikan task dan tunggu `finally` selesai menulis status sebelum status ditimpa panggilan. */
    suspend fun stopAndWait() {
        stop()
        finished.await()
    }

    private data class Meta(
        val length: Long,
        val ranges: Boolean,
        val mime: String?,
        val fileName: String?
    )

    private suspend fun run() {
        var finalStatus = DownloadStatus.FAILED
        var failure: String? = null

        try {
            if (stopped) return
            dao.updateStatus(entity.id, DownloadStatus.RUNNING, null)
            speed.reset()

            val meta = probe()
            val part = fileUtils.partFile(entity.filePath)

            // Gunakan nama dari Content-Disposition hanya saat unduhan benar-benar baru.
            if (!part.exists() && entity.downloadedBytes <= 0L) {
                val suggested = meta.fileName?.let { UrlUtils.sanitize(it) }
                if (suggested != null && suggested != entity.fileName) {
                    val newName = reserveName(suggested)
                    if (newName != null) {
                        val newPath = File(fileUtils.downloadsDir, newName).absolutePath
                        entity = entity.copy(fileName = newName, filePath = newPath)
                    }
                }
            }

            dao.updateMetadata(
                id = entity.id,
                status = DownloadStatus.RUNNING,
                total = meta.length,
                bytes = dao.sumSegments(entity.id),
                mime = meta.mime,
                ranges = meta.ranges,
                fileName = entity.fileName,
                filePath = entity.filePath,
                publicUri = entity.publicUri,
                completedAt = null,
                speed = 0L,
                error = null
            )

            ensureSegments(meta)
            if (stopped) return

            val segments = dao.getSegments(entity.id)
            coroutineScope {
                segments.map { segment ->
                    launch(Dispatchers.IO) { downloadSegment(segment, meta) }
                }.joinAll()
            }

            val downloaded = dao.sumSegments(entity.id)
            if (meta.length > 0 && downloaded < meta.length && !stopped) {
                throw IOException("Unduhan belum lengkap ($downloaded/${meta.length} byte)")
            }
            if (stopped) return

            val finalFile = File(entity.filePath)
            // Jika percobaan sebelumnya sudah selesai mengunduh tetapi gagal saat ekspor,
            // file final sudah ada dan `.part` sudah tidak ada.
            if (part.exists()) {
                if (finalFile.exists() && !finalFile.delete()) {
                    throw IOException("Gagal menimpa file yang sudah ada")
                }
                if (!part.renameTo(finalFile)) {
                    throw IOException("Gagal memindahkan file sementara ke folder unduhan")
                }
            }
            if (!finalFile.exists()) {
                throw IOException("File unduhan tidak ditemukan")
            }

            // Salin ke Download/IDMDownloader agar bisa diakses aplikasi lain.
            val exported = fileUtils.exportToPublic(
                finalFile, entity.fileName, meta.mime ?: entity.mimeType
            )
            if (stopped) {
                // Dijeda/dibatalkan saat ekspor: buang salinan publik, file staging
                // tetap disimpan agar bisa dilanjutkan tanpa mengunduh ulang.
                fileUtils.deletePublic(exported.uri.toString())
                return
            }
            // Salinan publik sudah aman; file staging tidak diperlukan lagi.
            finalFile.delete()

            entity = entity.copy(
                fileName = exported.name,
                publicUri = exported.uri.toString(),
                mimeType = meta.mime ?: entity.mimeType
            )

            finalStatus = DownloadStatus.COMPLETED
            dao.updateMetadata(
                id = entity.id,
                status = DownloadStatus.COMPLETED,
                total = if (meta.length > 0) meta.length else downloaded,
                bytes = downloaded,
                mime = meta.mime,
                ranges = meta.ranges,
                fileName = entity.fileName,
                filePath = entity.filePath,
                publicUri = entity.publicUri,
                completedAt = System.currentTimeMillis(),
                speed = 0L,
                error = null
            )
        } catch (e: CancellationException) {
            // Dihentikan pengguna / sistem; finally akan menyimpan progres.
        } catch (e: Exception) {
            failure = e.message?.take(240) ?: e.javaClass.simpleName
        } finally {
            withContext(NonCancellable) {
                val current = dao.getById(entity.id) ?: return@withContext
                if (finalStatus == DownloadStatus.COMPLETED ||
                    current.status == DownloadStatus.CANCELLED ||
                    current.status == DownloadStatus.COMPLETED
                ) return@withContext
                val bytes = dao.sumSegments(entity.id)
                if (stopped || current.status == DownloadStatus.PAUSED) {
                    dao.updateStatus(entity.id, DownloadStatus.PAUSED, null)
                } else {
                    dao.updateStatus(entity.id, DownloadStatus.FAILED, failure)
                }
                dao.updateProgress(entity.id, bytes, 0L)
            }
        }
    }

    /** Probe memakai GET Range 0-1: lebih andal daripada HEAD pada banyak server. */
    private suspend fun probe(): Meta = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(entity.url)
            .header("Range", "bytes=0-1")
            .build()

        execute(request).use { response ->
            if (response.code !in 200..299) {
                throw IOException("Server merespons HTTP ${response.code}")
            }
            val rangeOk = response.code == 206
            val contentRange = response.header("Content-Range")
            val totalFromRange = contentRange?.substringAfterLast('/', "")?.toLongOrNull()
            val length = when {
                totalFromRange != null && totalFromRange > 0 -> totalFromRange
                // `bytes 0-1/*`: server mendukung Range tetapi total ukurannya tidak diketahui.
                contentRange?.endsWith("/*") == true -> -1L
                // 206 tanpa Content-Range yang bisa dipakai juga tidak bisa dipastikan totalnya.
                rangeOk -> -1L
                else -> response.header("Content-Length")?.toLongOrNull() ?: -1L
            }

            Meta(
                length = length,
                ranges = rangeOk && contentRange?.endsWith("/*") != true && length > 1L,
                mime = response.header("Content-Type")?.substringBefore(';')?.trim(),
                fileName = UrlUtils.nameFromDisposition(response.header("Content-Disposition"))
            )
        }
    }

    private suspend fun ensureSegments(meta: Meta) {
        if (dao.getSegments(entity.id).isNotEmpty()) return

        val requested = entity.segmentCount.coerceAtLeast(1)
        val count = if (!meta.ranges || meta.length <= 1L) {
            1
        } else {
            minOf(requested, maxOf(1, (meta.length / 512_000L).toInt()))
        }

        val size = if (meta.length > 0) meta.length / count else -1L
        val list = mutableListOf<SegmentEntity>()
        for (i in 0 until count) {
            val start = if (size > 0) i * size else 0L
            val end = when {
                size <= 0 -> -1L
                i == count - 1 -> meta.length - 1
                else -> start + size - 1
            }
            list += SegmentEntity(
                downloadId = entity.id,
                index = i,
                start = start,
                end = end
            )
        }
        dao.insertSegments(list)
    }

    /** Cari nama yang belum dipakai file di disk MAUPUN entri lain di database. */
    private suspend fun reserveName(base: String): String? {
        val dot = base.lastIndexOf('.')
        val stem = if (dot > 0) base.substring(0, dot) else base
        val ext = if (dot > 0) base.substring(dot) else ""
        for (i in 0 until 1_000) {
            val candidate = if (i == 0) base else "$stem ($i)$ext"
            val path = File(fileUtils.downloadsDir, candidate).absolutePath
            val fileExists = File(path).exists() || File("$path.part").exists()
            val dbConflict = dao.countNameConflicts(path, candidate, entity.id) > 0
            if (!fileExists && !dbConflict) return candidate
        }
        return null
    }

    private suspend fun downloadSegment(segment: SegmentEntity, meta: Meta) {
        if (stopped) return

        val part = fileUtils.partFile(entity.filePath)
        var local = segment.downloaded
        val from = segment.start + local
        if (segment.end >= 0 && from > segment.end) return

        val endHeader = if (segment.end >= 0) segment.end.toString() else ""
        val request = Request.Builder()
            .url(entity.url)
            .header("Range", "bytes=$from-$endHeader")
            .build()

        execute(request).use { response ->
            if (response.code !in 200..299) {
                throw IOException("Segmen ${segment.index}: HTTP ${response.code}")
            }
            // Server mengabaikan Range -> unduhan paralel/resume tidak aman.
            // Khusus server tanpa Range (meta.ranges = false), segmen 0 boleh menerima 200 penuh.
            if (response.code == 200 && (from > 0 || meta.ranges)) {
                throw IOException("Server tidak mendukung HTTP Range. Set segmen = 1 di Pengaturan.")
            }
            // 206 dengan offset berbeda dari yang diminta berarti data akan ditulis di posisi salah.
            if (response.code == 206) {
                val actualStart = response.header("Content-Range")
                    ?.substringAfter("bytes ", "")
                    ?.substringBefore('-')
                    ?.trim()
                    ?.toLongOrNull()
                if (actualStart != null && actualStart != from) {
                    throw IOException("Server mengabaikan offset Range pada segmen ${segment.index}")
                }
            }

            var skip = 0L
            val input = response.body?.byteStream() ?: throw IOException("Respons tubuh kosong")

            RandomAccessFile(part, "rw").use { raf ->
                if (meta.length > 0 && raf.length() < meta.length) raf.setLength(meta.length)

                val buffer = ByteArray(64 * 1024)
                var lastSaved = local
                var lastSaveTime = SystemClock.elapsedRealtime()

                while (!stopped) {
                    val read = input.read(buffer)
                    if (read < 0) break

                    if (skip > 0) {
                        val skipped = minOf(skip, read.toLong()).toInt()
                        skip -= skipped
                        if (skipped == read) continue
                        val written = read - skipped
                        raf.seek(segment.start + local)
                        raf.write(buffer, skipped, written)
                        local += written
                        speed.add(written)
                    } else {
                        raf.seek(segment.start + local)
                        raf.write(buffer, 0, read)
                        local += read
                        speed.add(read)
                    }

                    val now = SystemClock.elapsedRealtime()
                    if (local - lastSaved >= 512 * 1024L || now - lastSaveTime >= 1_000L) {
                        persist(segment.id, local)
                        lastSaved = local
                        lastSaveTime = now
                    }
                }
                persist(segment.id, local)
            }
        }
    }

    private suspend fun persist(segmentId: Long, bytes: Long) {
        dao.updateSegmentProgress(segmentId, bytes)
        dao.updateProgress(entity.id, dao.sumSegments(entity.id), speed.speed())
    }

    private fun execute(request: Request): Response {
        val call = client.newCall(request)
        synchronized(calls) { calls.add(call) }
        return call.execute()
    }
}
