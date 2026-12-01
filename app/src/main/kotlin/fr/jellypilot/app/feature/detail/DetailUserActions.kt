package fr.jellypilot.app.feature.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.jellypilot.app.R
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind

@Composable
internal fun detailPlayLabel(item: MediaItem): String {
    val duration =
        fr.jellypilot.app.core.playback.PlaybackMath
            .ticksToMs(item.runtimeTicks)
    val progress = item.progress ?: 0f
    return if (progress > 0f && duration > 0L) {
        stringResource(
            R.string.detail_resume_at,
            fr.jellypilot.app.core.util
                .formatPlaybackTime((duration * progress).toLong()),
        )
    } else {
        stringResource(R.string.action_play)
    }
}

@Composable
internal fun DetailUserActions(
    item: MediaItem,
    state: DetailUiState,
    onFavorite: () -> Unit,
    onPlayed: () -> Unit,
    onRandom: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalIconButton(onClick = onFavorite, enabled = !state.updating, modifier = Modifier.size(48.dp)) {
                Icon(
                    if (item.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription =
                        stringResource(
                            if (item.favorite) R.string.detail_remove_favorite else R.string.detail_add_favorite,
                        ),
                )
            }
            if (item.isPlayable) {
                FilledTonalIconButton(onClick = onPlayed, enabled = !state.updating, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription =
                            stringResource(
                                if (item.played) R.string.detail_mark_unplayed else R.string.detail_mark_played,
                            ),
                        tint =
                            if (item.played) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
            }
            if (item.kind in
                listOf(MediaKind.Series, MediaKind.Season, MediaKind.Album)
            ) {
                TextButton(
                    onClick = onRandom,
                    enabled = !state.randomLoading,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null)
                    Text(
                        stringResource(if (state.randomLoading) R.string.random_loading else R.string.random_play),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
        if (state.actionError !=
            null
        ) {
            Text(stringResource(R.string.detail_action_error), color = MaterialTheme.colorScheme.error)
        }
    }
}
