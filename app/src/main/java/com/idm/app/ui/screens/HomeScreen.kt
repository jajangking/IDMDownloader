package com.idm.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.idm.app.data.AppSettings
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

    val titles = listOf("Aktif", "Selesai", "Lainnya")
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
                title = { Text("IDM Downloader") },
                actions = {
                    IconButton(onClick = { vm.clearFinished() }) {
                        Icon(Icons.Default.Delete, contentDescription = "Hapus yang selesai")
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Pengaturan")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { initialUrl = ""; showAdd = true }) {
                Icon(Icons.Default.Add, contentDescription = "Tambah unduhan")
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
                        Text("Belum ada unduhan", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Tekan tombol + atau bagikan tautan dari browser.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 8.dp, vertical = 8.dp
                    )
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
            onWifiOnly = vm::setWifiOnly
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
        DownloadStatus.QUEUED -> "Dalam antrean"
        DownloadStatus.RUNNING -> "Mengunduh"
        DownloadStatus.PAUSED -> "Dijeda"
        DownloadStatus.COMPLETED -> "Selesai"
        DownloadStatus.FAILED -> "Gagal"
        DownloadStatus.CANCELLED -> "Dibatalkan"
    }
    val sizeText = if (item.totalBytes > 0) {
        "${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}"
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
                    "P${item.priority}",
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
                "$statusText · $sizeText · ${formatSpeed(item.speedBps)}"
            } else "$statusText · $sizeText"
            Text(detail, style = MaterialTheme.typography.bodySmall)
            if (!item.error.isNullOrBlank()) {
                Text(
                    item.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
                when (item.status) {
                    DownloadStatus.RUNNING, DownloadStatus.QUEUED -> IconButton(onClick = { vm.pause(item.id) }) {
                        Icon(Icons.Default.Pause, contentDescription = "Jeda")
                    }
                    DownloadStatus.PAUSED, DownloadStatus.FAILED -> IconButton(onClick = { vm.resume(item.id) }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Lanjutkan")
                    }
                    else -> Unit
                }
                if (item.status == DownloadStatus.FAILED) {
                    IconButton(onClick = { vm.retry(item.id) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Coba lagi")
                    }
                }
                if (item.status != DownloadStatus.COMPLETED && item.status != DownloadStatus.CANCELLED) {
                    IconButton(onClick = { vm.cancel(item.id) }) {
                        Icon(Icons.Default.Close, contentDescription = "Batalkan")
                    }
                }
                if (item.status == DownloadStatus.COMPLETED) {
                    IconButton(onClick = { openDownloadedFile(context, item) }) {
                        Icon(Icons.Default.OpenInNew, contentDescription = "Buka")
                    }
                }
                IconButton(onClick = { vm.delete(item.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Hapus")
                }
            }
        }
    }
}
