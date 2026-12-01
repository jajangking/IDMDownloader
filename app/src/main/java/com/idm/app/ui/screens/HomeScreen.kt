package com.idm.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import android.widget.Toast
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.idm.app.R
import com.idm.app.data.DownloadEntity
import com.idm.app.data.DownloadStatus
import com.idm.app.download.NotificationHelper.Companion.formatBytes
import com.idm.app.download.NotificationHelper.Companion.formatSpeed
import com.idm.app.ui.DownloadViewModel
import com.idm.app.util.UrlUtils
import com.idm.app.util.openDownloadedFile

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: DownloadViewModel) {
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val sharedUrl by vm.pendingShare.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(vm) {
        vm.messages.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var initialUrl by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(sharedUrl) {
        if (!sharedUrl.isNullOrBlank()) {
            initialUrl = sharedUrl!!
            showAdd = true
            vm.consumeShare()
        }
    }

    val titles = listOf(
        stringResource(R.string.tab_active),
        stringResource(R.string.tab_done),
        stringResource(R.string.tab_other)
    )
    val visible = when (tab) {
        0 -> downloads.filter {
            it.status in setOf(
                DownloadStatus.QUEUED, DownloadStatus.RUNNING,
                DownloadStatus.PAUSED, DownloadStatus.FAILED
            )
        }
        1 -> downloads.filter { it.status == DownloadStatus.COMPLETED }
        else -> downloads.filter { it.status == DownloadStatus.CANCELLED }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = { vm.clearFinished() }) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.clear_finished)
                        )
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = stringResource(R.string.settings)
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { initialUrl = ""; showAdd = true }) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = stringResource(R.string.add_download)
                )
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            TabRow(selectedTabIndex = tab) {
                titles.forEachIndexed { index, title ->
                    Tab(
                        selected = tab == index,
                        onClick = { tab = index },
                        text = { Text(title) }
                    )
                }
            }
            if (visible.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            stringResource(R.string.empty_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.empty_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    items(visible, key = { it.id }) { item ->
                        DownloadItem(item = item, vm = vm)
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddDownloadDialog(
            initialUrl = initialUrl,
            allowHttp = settings.allowHttp,
            onDismiss = { showAdd = false; initialUrl = "" },
            onAdd = { url, name, priority -> vm.add(url, name, priority) }
        )
    }
    if (showSettings) {
        SettingsDialog(
            settings = settings,
            onDismiss = { showSettings = false },
            onSegments = vm::setSegments,
            onConcurrent = vm::setConcurrent,
            onWifiOnly = vm::setWifiOnly,
            onAllowHttp = vm::setAllowHttp
        )
    }
}

@Composable
private fun DownloadItem(item: DownloadEntity, vm: DownloadViewModel) {
    val context = LocalContext.current
    val fraction = if (item.totalBytes > 0) {
        (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val statusText = when (item.status) {
        DownloadStatus.QUEUED -> stringResource(R.string.status_queued)
        DownloadStatus.RUNNING -> stringResource(R.string.status_running)
        DownloadStatus.PAUSED -> stringResource(R.string.status_paused)
        DownloadStatus.COMPLETED -> stringResource(R.string.status_completed)
        DownloadStatus.FAILED -> stringResource(R.string.status_failed)
        DownloadStatus.CANCELLED -> stringResource(R.string.status_cancelled)
    }
    val sizeText = if (item.totalBytes > 0) {
        stringResource(R.string.size_pair, formatBytes(item.downloadedBytes), formatBytes(item.totalBytes))
    } else formatBytes(item.downloadedBytes)

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.fileName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    stringResource(R.string.priority_value, item.priority),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                UrlUtils.host(item.url),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(6.dp)
            )
            Spacer(Modifier.height(6.dp))
            val detail = if (item.status == DownloadStatus.RUNNING && item.speedBps > 0) {
                stringResource(
                    R.string.detail_speed,
                    statusText, sizeText, formatSpeed(item.speedBps)
                )
            } else {
                stringResource(R.string.detail_plain, statusText, sizeText)
            }
            Text(detail, style = MaterialTheme.typography.bodySmall)
            if (item.status == DownloadStatus.COMPLETED && item.publicUri != null) {
                Text(
                    stringResource(R.string.saved_public),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (!item.error.isNullOrBlank()) {
                Text(
                    item.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                when (item.status) {
                    DownloadStatus.RUNNING, DownloadStatus.QUEUED ->
                        IconButton(onClick = { vm.pause(item.id) }) {
                            Icon(Icons.Default.Pause, contentDescription = stringResource(R.string.pause))
                        }
                    DownloadStatus.PAUSED, DownloadStatus.FAILED ->
                        IconButton(onClick = { vm.resume(item.id) }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.resume))
                        }
                    else -> Unit
                }
                if (item.status == DownloadStatus.FAILED) {
                    IconButton(onClick = { vm.retry(item.id) }) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.retry))
                    }
                }
                if (item.status != DownloadStatus.COMPLETED && item.status != DownloadStatus.CANCELLED) {
                    IconButton(onClick = { vm.cancel(item.id) }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
                    }
                }
                if (item.status == DownloadStatus.COMPLETED && item.publicUri == null) {
                    IconButton(onClick = { vm.exportToPublic(item.id) }) {
                        Icon(
                            Icons.Default.DriveFileMove,
                            contentDescription = stringResource(R.string.move_to_public)
                        )
                    }
                }
                if (item.status == DownloadStatus.COMPLETED) {
                    IconButton(onClick = { openDownloadedFile(context, item) }) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = stringResource(R.string.open)
                        )
                    }
                }
                IconButton(onClick = { vm.delete(item.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
                }
            }
        }
    }
}
