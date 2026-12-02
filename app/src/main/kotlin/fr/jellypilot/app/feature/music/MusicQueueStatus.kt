package fr.jellypilot.app.feature.music

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.jellypilot.app.R

@Composable
internal fun MusicQueueStatus(
    loading: Boolean,
    count: Int,
    failed: Boolean,
    onRetry: () -> Unit,
) {
    if (loading) {
        Text(
            stringResource(R.string.music_queue_loading_count, count),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    if (failed) {
        Text(stringResource(R.string.music_queue_load_failed), style = MaterialTheme.typography.bodyMedium)
        TextButton(
            onClick = onRetry,
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.action_retry)) }
    }
}
