package com.idm.app.util

import android.Manifest
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream

data class ExportedFile(
    val uri: Uri,
    val name: String
)

/**
 * Menyalin file hasil unduhan ke folder publik `Download/IDMDownloader`.
 *
 * Android 10+ memakai MediaStore sehingga tidak perlu izin storage. Android 9 ke bawah
 * menulis langsung ke folder publik dan membutuhkan WRITE_EXTERNAL_STORAGE.
 */
object PublicStorage {
    const val FOLDER = "IDMDownloader"

    suspend fun export(
        context: Context,
        source: File,
        fileName: String,
        mime: String?
    ): ExportedFile {
        if (!source.exists()) throw IOException("File sumber tidak ditemukan")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exportToMediaStore(context, source, fileName, mime)
        } else {
            withContext(Dispatchers.IO) { exportLegacy(context, source, fileName) }
        }
    }

    fun delete(context: Context, uriString: String?) {
        if (uriString.isNullOrBlank()) return
        runCatching {
            val uri = Uri.parse(uriString)
            when (uri.scheme) {
                ContentResolver.SCHEME_CONTENT -> context.contentResolver.delete(uri, null, null)
                ContentResolver.SCHEME_FILE -> uri.path?.let { File(it).delete() }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun exportToMediaStore(
        context: Context,
        source: File,
        fileName: String,
        mime: String?
    ): ExportedFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val targetName = uniqueMediaStoreName(resolver, fileName)
        val type = mime?.takeIf { it.isNotBlank() && it != "*/*" } ?: guessMime(targetName)
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, targetName)
            put(MediaStore.Downloads.MIME_TYPE, type)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values)
            ?: throw IOException("Gagal membuat file di Download/$FOLDER")
        try {
            val output = resolver.openOutputStream(uri, "w")
                ?: throw IOException("Gagal membuka file tujuan")
            output.use { copy(source, it) }
            val finished = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(uri, finished, null, null)
            ExportedFile(uri, targetName)
        } catch (e: Exception) {
            // Jangan tinggalkan entri MediaStore yang menggantung.
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun uniqueMediaStoreName(resolver: ContentResolver, base: String): String {
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER/"
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val projection = arrayOf(MediaStore.Downloads._ID)
        val selection = "${MediaStore.Downloads.RELATIVE_PATH} = ? AND " +
            "${MediaStore.Downloads.DISPLAY_NAME} = ?"
        val stem = base.substringBeforeLast('.', base)
        val ext = if (base.contains('.')) base.substringAfterLast('.') else ""

        for (i in 0 until 1_000) {
            val candidate = if (i == 0) base else if (ext.isEmpty()) "$stem ($i)" else "$stem ($i).$ext"
            val exists = runCatching {
                resolver.query(
                    collection, projection, selection,
                    arrayOf(relativePath, candidate), null
                )?.use { it.count > 0 } ?: false
            }.getOrDefault(false)
            if (!exists) return candidate
        }
        return base
    }

    @Suppress("DEPRECATION")
    private suspend fun exportLegacy(
        context: Context,
        source: File,
        fileName: String
    ): ExportedFile {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) throw IOException("Izin penyimpanan belum diberikan")

        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            FOLDER
        )
        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException("Gagal membuat folder Download/$FOLDER")
        }
        val target = uniqueFile(dir, fileName)
        target.outputStream().use { output -> copy(source, output) }
        return ExportedFile(Uri.fromFile(target), target.name)
    }

    @Suppress("DEPRECATION")
    private fun uniqueFile(dir: File, base: String): File {
        val dot = base.lastIndexOf('.')
        val stem = if (dot > 0) base.substring(0, dot) else base
        val ext = if (dot > 0) base.substring(dot) else ""
        for (i in 0 until 1_000) {
            val candidate = File(dir, if (i == 0) base else "$stem ($i)$ext")
            if (!candidate.exists()) return candidate
        }
        return File(dir, base)
    }

    private suspend fun copy(source: File, output: OutputStream) {
        source.inputStream().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                // Salinan besar harus bisa dibatalkan saat pengguna menekan Jeda/Batal.
                currentCoroutineContext().ensureActive()
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
            }
        }
    }

    private fun guessMime(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
    }
}
