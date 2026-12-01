package com.idm.app.util

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.idm.app.R
import com.idm.app.data.DownloadEntity
import java.io.File

fun openDownloadedFile(context: Context, item: DownloadEntity) {
    val file = File(item.filePath)
    if (!file.exists()) {
        Toast.makeText(context, context.getString(R.string.file_not_found), Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, item.mimeType?.takeIf { it != "*/*" } ?: "*/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, context.getString(R.string.no_app_to_open), Toast.LENGTH_SHORT).show()
    }
}
