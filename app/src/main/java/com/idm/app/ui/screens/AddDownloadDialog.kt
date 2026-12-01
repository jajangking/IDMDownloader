package com.idm.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.idm.app.R
import com.idm.app.util.UrlUtils

@Composable
fun AddDownloadDialog(
    initialUrl: String = "",
    allowHttp: Boolean = false,
    onDismiss: () -> Unit,
    onAdd: (url: String, name: String?, priority: Int) -> Unit
) {
    var url by rememberSaveable(initialUrl) { mutableStateOf(initialUrl) }
    var name by rememberSaveable { mutableStateOf("") }
    var priority by rememberSaveable { mutableIntStateOf(5) }

    val normalized = UrlUtils.normalize(url.trim())
    val invalid = url.isNotBlank() && !UrlUtils.isValidUrl(normalized)
    val httpBlocked = !invalid && UrlUtils.isHttp(normalized) && !allowHttp
    val errorText = when {
        invalid -> stringResource(R.string.invalid_url)
        httpBlocked -> stringResource(R.string.http_warning)
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_download)) },
        text = {
            Column {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.url_label)) },
                    placeholder = { Text("https://contoh.com/file.zip") },
                    singleLine = true,
                    isError = errorText != null,
                    supportingText = errorText?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                Text(stringResource(R.string.priority_label), modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                Row {
                    (1..5).forEach { value ->
                        FilterChip(
                            selected = priority == value,
                            onClick = { priority = value },
                            label = { Text("$value") },
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onAdd(normalized, name.trim().ifBlank { null }, priority)
                    onDismiss()
                },
                enabled = url.isNotBlank() && errorText == null
            ) { Text(stringResource(R.string.start)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
