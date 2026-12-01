package com.idm.app.util

import android.content.Context
import android.os.Environment
import java.io.File

class FileUtils(private val context: Context) {
    /** Folder kerja khusus aplikasi: /Android/data/<pkg>/files/Download (tanpa izin storage). */
    val downloadsDir: File = File(
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
        ""
    ).apply { mkdirs() }

    fun uniqueName(base: String): String {
        val file = File(downloadsDir, base)
        if (!file.exists() && !File(downloadsDir, "$base.part").exists()) return base
        val dot = base.lastIndexOf('.')
        val name = if (dot > 0) base.substring(0, dot) else base
        val ext = if (dot > 0) base.substring(dot) else ""
        var i = 1
        while (true) {
            val candidate = "$name ($i)$ext"
            if (!File(downloadsDir, candidate).exists() && !File(downloadsDir, "$candidate.part").exists()) {
                return candidate
            }
            i++
        }
    }

    fun partFile(finalPath: String): File = File("$finalPath.part")

    suspend fun exportToPublic(source: File, fileName: String, mime: String?): ExportedFile =
        PublicStorage.export(context, source, fileName, mime)

    fun deletePublic(uriString: String?) = PublicStorage.delete(context, uriString)

    fun deleteFiles(path: String, publicUri: String? = null) {
        File(path).delete()
        partFile(path).delete()
        deletePublic(publicUri)
    }
}
