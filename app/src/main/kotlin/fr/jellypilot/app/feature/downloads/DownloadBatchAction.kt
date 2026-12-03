package fr.jellypilot.app.feature.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.jellypilot.app.R
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind

@Composable
internal fun DownloadBatchAction(
    parent: MediaItem,
    viewModel: DownloadBatchViewModel = hiltViewModel(),
) {
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    var unmetered by rememberSaveable { mutableStateOf(true) }
    Column {
        OutlinedButton(
            onClick = { viewModel.prepare(parent) },
            enabled = !busy,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(
                stringResource(
                    if (parent.kind ==
                        MediaKind.Album
                    ) {
                        R.string.download_album
                    } else {
                        R.string.download_season
                    },
                ),
            )
        }
        result?.let { Text(stringResource(R.string.download_batch_result, it.added, it.skipped)) }
        if (error) Text(stringResource(R.string.download_action_failed))
    }
    preview?.let { pending ->
        DownloadBatchDialog(
            pending,
            unmetered,
            { unmetered = it },
            { viewModel.confirm(unmetered) },
            viewModel::dismiss,
            { viewModel.prepare(parent) },
        )
    }
}

@Composable
internal fun DownloadBatchDialog(
    preview: DownloadBatchPreview,
    unmetered: Boolean,
    onNetworkChange: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(preview.parent.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    preview.loading -> {
                        CircularProgressIndicator()
                        Text(stringResource(R.string.download_batch_loading))
                    }
                    preview.failed -> {
                        Text(stringResource(R.string.download_batch_failed))
                        TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
                    }
                    preview.items.isEmpty() -> Text(stringResource(R.string.download_batch_empty))
                    else -> {
                        Text(stringResource(R.string.download_batch_count, preview.items.size))
                        Text(stringResource(R.string.download_original_warning))
                        DownloadNetworkChoice(unmetered, onNetworkChange)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = preview.canConfirm,
            ) {
                Text(stringResource(R.string.download_batch_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
