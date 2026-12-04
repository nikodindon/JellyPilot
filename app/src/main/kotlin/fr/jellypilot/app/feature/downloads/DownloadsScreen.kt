package fr.jellypilot.app.feature.downloads

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import fr.jellypilot.app.R

@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
    onPlay: (OfflineDownload) -> Unit,
    viewModel: DownloadsViewModel = hiltViewModel(),
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    var removing by remember { mutableStateOf<OfflineDownload?>(null) }
    var pendingCancel by remember { mutableStateOf<List<String>?>(null) }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { TextButton(onClick = onBack) { Text(stringResource(R.string.cd_back)) } }
        item { Text(stringResource(R.string.downloads_title), style = MaterialTheme.typography.headlineMedium) }
        item { Text(stringResource(R.string.downloads_account_note), style = MaterialTheme.typography.bodySmall) }
        item { Text(stringResource(R.string.download_parallel_note), style = MaterialTheme.typography.bodySmall) }
        if (entries.any { it.status == DownloadStatus.Queued || it.status == DownloadStatus.Running }) {
            item {
                TextButton(onClick = {
                    pendingCancel =
                        entries
                            .filter {
                                it.status == DownloadStatus.Queued || it.status == DownloadStatus.Running
                            }.map { it.id }
                }, enabled = !busy) {
                    Text(stringResource(R.string.download_cancel_pending))
                }
            }
        }
        item { DownloadNotificationPermission() }
        if (error) item { Text(stringResource(R.string.download_action_failed)) }
        if (entries.isEmpty()) item { Text(stringResource(R.string.downloads_empty)) }
        items(entries, key = { it.id }) { entry ->
            DownloadRow(
                entry,
                busy,
                onPlay = { onPlay(entry) },
                onRetry = { viewModel.retry(entry.id) },
                onCancel = { viewModel.cancel(entry.id) },
                onDelete = { removing = entry },
                onRetryArtwork = { viewModel.retryArtwork(entry.id) },
            )
        }
    }
    removing?.let { entry ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.download_delete)) },
            text = { Text(stringResource(R.string.download_delete_body, entry.item.name)) },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    viewModel.delete(entry.id)
                }) { Text(stringResource(R.string.download_delete)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { removing = null },
                ) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    pendingCancel?.let { ids ->
        AlertDialog(
            onDismissRequest = { pendingCancel = null },
            title = { Text(stringResource(R.string.download_cancel_pending)) },
            text = { Text(stringResource(R.string.download_cancel_pending_body, ids.size)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingCancel = null
                    viewModel.cancelPending(ids)
                }) { Text(stringResource(R.string.download_cancel_pending)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingCancel = null },
                ) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
internal fun DownloadRow(
    entry: OfflineDownload,
    busy: Boolean,
    onPlay: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onRetryArtwork: () -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (entry.localArtworkUri != null) {
            AsyncImage(
                model = entry.localArtworkUri,
                contentDescription = stringResource(R.string.cd_poster, entry.item.name),
                modifier = Modifier.size(80.dp),
                contentScale = ContentScale.Crop,
            )
        }
        Text(entry.item.name, style = MaterialTheme.typography.titleMedium)
        val subtitle = listOfNotNull(entry.item.artist, entry.item.albumName, entry.item.seriesName).joinToString(" · ")
        if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall)
        Text(stringResource(statusLabel(entry.status)), style = MaterialTheme.typography.bodyMedium)
        Text(
            if (entry.total == null) {
                stringResource(R.string.download_bytes_unknown, entry.bytes / MEBIBYTE)
            } else {
                stringResource(R.string.download_bytes, entry.bytes / MEBIBYTE, entry.total / MEBIBYTE)
            },
            style = MaterialTheme.typography.bodySmall,
        )
        if (entry.status == DownloadStatus.Running && entry.total != null && entry.total > 0) {
            LinearProgressIndicator(progress = {
                (entry.bytes.toFloat() / entry.total).coerceIn(0f, 1f)
            }, modifier = Modifier.fillMaxWidth())
        }
        entry.failure?.let { Text(stringResource(failureLabel(it)), color = MaterialTheme.colorScheme.error) }
        if (entry.status ==
            DownloadStatus.Ready
        ) {
            DownloadArtworkAction(entry, busy, onRetryArtwork)
            TextButton(onClick = onPlay, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.download_play))
            }
        }
        if (entry.status == DownloadStatus.Failed || entry.status == DownloadStatus.Cancelled) {
            TextButton(onClick = onRetry, enabled = !busy) { Text(stringResource(R.string.action_retry)) }
        }
        if (entry.status == DownloadStatus.Running || entry.status == DownloadStatus.Queued) {
            TextButton(onClick = onCancel, enabled = !busy) { Text(stringResource(R.string.action_cancel)) }
        }
        TextButton(onClick = onDelete, enabled = !busy && entry.status != DownloadStatus.Deleting) {
            Text(stringResource(R.string.download_delete))
        }
    }
}

@Composable
private fun DownloadArtworkAction(
    entry: OfflineDownload,
    busy: Boolean,
    onRetry: () -> Unit,
) {
    if (entry.localArtworkUri != null) {
        Text(stringResource(R.string.download_artwork_ready), style = MaterialTheme.typography.bodySmall)
    } else if (entry.artworkStatus == ArtworkStatus.Queued || entry.artworkStatus == ArtworkStatus.Loading) {
        Text(stringResource(R.string.download_artwork_pending), style = MaterialTheme.typography.bodySmall)
    } else {
        TextButton(onRetry, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.download_artwork_retry))
        }
    }
}

@Composable
private fun DownloadNotificationPermission() {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    if (!granted) {
        TextButton(onClick = {
            request.launch(Manifest.permission.POST_NOTIFICATIONS)
        }) { Text(stringResource(R.string.download_notifications)) }
    }
}

private const val MEBIBYTE = 1024L * 1024

internal fun statusLabel(status: DownloadStatus): Int =
    when (status) {
        DownloadStatus.Queued -> R.string.download_status_queued
        DownloadStatus.Running -> R.string.download_status_running
        DownloadStatus.Ready -> R.string.download_status_ready
        DownloadStatus.Failed -> R.string.download_status_failed
        DownloadStatus.Cancelled -> R.string.download_status_cancelled
        DownloadStatus.Deleting -> R.string.download_status_deleting
    }

internal fun failureLabel(failure: DownloadFailure): Int =
    when (failure) {
        DownloadFailure.Access -> R.string.download_failure_access
        DownloadFailure.Missing -> R.string.download_failure_missing
        DownloadFailure.Storage -> R.string.download_failure_storage
        DownloadFailure.Network -> R.string.download_failure_network
        DownloadFailure.Server -> R.string.download_failure_server
        DownloadFailure.Unsupported -> R.string.download_failure_unsupported
    }
