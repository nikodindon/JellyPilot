package fr.jellypilot.app.feature.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.jellypilot.app.R
import fr.jellypilot.app.core.designsystem.component.CoverArtwork
import fr.jellypilot.app.core.playback.PlaybackMath
import fr.jellypilot.app.core.util.episodeLabel
import fr.jellypilot.app.core.util.formatPlaybackTime
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind

@Composable
internal fun DetailChildCard(
    item: MediaItem,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
) {
    val audio = item.kind == MediaKind.Audio
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (audio) {
                    Text(
                        item.indexNumber?.toString().orEmpty(),
                        modifier = Modifier.width(28.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    CoverArtwork(
                        item.posterUrl ?: item.backdropUrl,
                        music = false,
                        modifier = Modifier.width(100.dp).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        item.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta =
                        listOfNotNull(
                            episodeLabel(item),
                            item.runtimeTicks?.let { formatPlaybackTime(PlaybackMath.ticksToMs(it)) },
                            stringResource(R.string.content_watched).takeIf { item.played },
                        ).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!audio &&
                        !item.overview.isNullOrBlank()
                    ) {
                        Text(
                            item.overview,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (item.isPlayable || audio) {
                    IconButton(onClick = onPlay, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription =
                                stringResource(
                                    if ((item.progress ?: 0f) >
                                        0f
                                    ) {
                                        R.string.action_resume
                                    } else {
                                        R.string.action_play
                                    },
                                ),
                        )
                    }
                } else {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            if ((item.progress ?: 0f) >
                0f
            ) {
                LinearProgressIndicator(
                    progress = { item.progress ?: 0f },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                )
            }
        }
    }
}
