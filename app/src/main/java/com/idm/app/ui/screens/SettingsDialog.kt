package com.idm.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.idm.app.R
import com.idm.app.data.AppSettings

@Composable
fun SettingsDialog(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onSegments: (Int) -> Unit,
    onConcurrent: (Int) -> Unit,
    onWifiOnly: (Boolean) -> Unit,
    onAllowHttp: (Boolean) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings)) },
        text = {
            Column {
                Text(stringResource(R.string.segments_title), modifier = Modifier.padding(bottom = 4.dp))
                Row {
                    listOf(1, 2, 4, 8, 16).forEach { value ->
                        FilterChip(
                            selected = settings.segments == value,
                            onClick = { onSegments(value) },
                            label = { Text("$value") },
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                }
                Text(
                    stringResource(R.string.concurrent_title),
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                )
                Row {
                    listOf(1, 2, 3, 4, 5).forEach { value ->
                        FilterChip(
                            selected = settings.maxConcurrent == value,
                            onClick = { onConcurrent(value) },
                            label = { Text("$value") },
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
                ) {
                    Text(stringResource(R.string.wifi_only_title), modifier = Modifier.weight(1f))
                    Switch(checked = settings.wifiOnly, onCheckedChange = onWifiOnly)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                ) {
                    Text(stringResource(R.string.allow_http_title), modifier = Modifier.weight(1f))
                    Switch(checked = settings.allowHttp, onCheckedChange = onAllowHttp)
                }
                Text(
                    stringResource(R.string.allow_http_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    stringResource(R.string.notification_permission_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    stringResource(R.string.public_folder_title),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 16.dp)
                )
                Text(
                    stringResource(R.string.public_folder_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } }
    )
}
