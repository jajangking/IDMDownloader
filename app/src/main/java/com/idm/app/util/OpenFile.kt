package com.idm.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.idm.app.R
import com.idm.app.data.DownloadEntity
import java.io.File

fun openDownloadedFile(context: Context, item: DownloadEntity) {
    val uri = resolveUri(context, item)
    if (uri == null) {
        Toast.makeText(context, context.getString(R.string.file_not_found), Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, item.mimeType?.takeIf { it != "*/*" } ?: "*/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, context.getString(R.string.no_app_to_open), Toast.LENGTH_SHORT).show()
    }
}

/** Folder publik diutamakan; file staging lama tetap bisa dibuka lewat FileProvider. */
private fun resolveUri(context: Context, item: DownloadEntity): Uri? {
    val publicUri = item.publicUri?.let(Uri::parse)
    if (publicUri != null) {
        when (publicUri.scheme) {
            "content" -> if (contentExists(context, publicUri)) return publicUri
            "file" -> {
                val file = publicUri.path?.let(::File)
                if (file != null && file.exists()) return providerUri(context, file)
            }
        }
    }
    val file = File(item.filePath)
    if (!file.exists()) return null
    return providerUri(context, file)
}

private fun contentExists(context: Context, uri: Uri): Boolean = runCatching {
    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
}.getOrDefault(false)

private fun providerUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
