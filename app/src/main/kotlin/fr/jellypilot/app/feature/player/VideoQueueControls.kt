package fr.jellypilot.app.feature.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.jellypilot.app.R

@Composable
internal fun VideoQueueErrorControls(
    state: PlayerUiState,
    modifier: Modifier,
    onNext: () -> Unit,
    onRetry: () -> Unit,
    onOpen: () -> Unit,
) {
    if (state.error != null || state.playerError != null) {
        Column(modifier) { VideoQueueControls(state, onNext, onRetry, onOpen) }
    }
}

@Composable
internal fun VideoQueueControls(
    state: PlayerUiState,
    onNext: () -> Unit,
    onRetry: () -> Unit,
    onOpen: () -> Unit,
) {
    if (!state.randomPlayback) {
        NextEpisodeStatus(state, onRetry)
        return
    }
    Column {
        val label =
            when {
                state.queueLoading -> R.string.video_queue_loading
                state.queueError != null -> R.string.video_queue_error
                state.isEnded && state.nextVideo == null -> R.string.video_queue_finished
                else -> R.string.video_queue_title
            }
        Text(stringResource(label), color = Color.White, style = MaterialTheme.typography.labelMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (state.queueSize > 0) {
                Text(
                    stringResource(R.string.video_queue_position, state.queuePosition, state.queueSize),
                    color = Color.White,
                )
            }
            if (state.queueError != null) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.action_retry)) }
            }
            TextButton(
                onClick = onNext,
                enabled = state.nextVideo != null && !state.queueEditing,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    stringResource(R.string.video_queue_next),
                    color =
                        if (state.nextVideo !=
                            null
                        ) {
                            Color.White
                        } else {
                            Color.Gray
                        },
                )
            }
            IconButton(
                onClick = onOpen,
                enabled = state.queueEntries.isNotEmpty(),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.QueueMusic, stringResource(R.string.queue_show), tint = Color.White)
            }
        }
    }
}

@Composable
internal fun NextEpisodeStatus(
    state: PlayerUiState,
    onRetry: () -> Unit,
) {
    if (state.plan?.episodeNumber == null || state.plan.offlineDownloadId != null) return
    if (!state.isEnded && !state.nextEpisodeError) return
    Column {
        when {
            state.nextEpisodeError -> {
                Text(stringResource(R.string.player_next_lookup_failed), color = Color.White)
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.action_retry)) }
            }
            state.nextEpisodeLoading -> Text(stringResource(R.string.player_next_lookup_loading), color = Color.White)
            state.nextEpisode == null -> Text(stringResource(R.string.player_series_finished), color = Color.White)
        }
    }
}

internal fun shouldOfferNextPlayback(
    state: PlayerUiState,
    cancelled: Boolean,
    sheetOpen: Boolean,
): Boolean = state.canPlayNext && !cancelled && !sheetOpen
