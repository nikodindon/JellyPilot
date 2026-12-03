package fr.jellypilot.app.feature.downloads

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.jellypilot.app.R
import fr.jellypilot.app.domain.model.MediaItem

@Composable
internal fun DownloadMediaAction(
    item: MediaItem,
    viewModel: DownloadsViewModel = hiltViewModel(),
) {
    if (!item.canDownload()) return
    var confirm by rememberSaveable { mutableStateOf(false) }
    var unmetered by rememberSaveable { mutableStateOf(true) }
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val queued by viewModel.queued.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    Column {
        OutlinedButton(onClick = { confirm = true }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.download_action))
        }
        if (queued) Text(stringResource(R.string.download_added))
        if (error) Text(stringResource(R.string.download_action_failed))
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.download_action)) },
            text = {
                Column {
                    Text(stringResource(R.string.download_original_warning))
                    Row(
                        Modifier
                            .heightIn(
                                min = 48.dp,
                            ).toggleable(value = unmetered, role = Role.Checkbox, onValueChange = {
                                unmetered =
                                    it
                            }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = unmetered, onCheckedChange = null)
                        Text(stringResource(R.string.download_unmetered))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    viewModel.enqueue(item, unmetered)
                }) { Text(stringResource(R.string.download_action)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirm = false },
                ) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
