package fr.jellypilot.app.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import fr.jellypilot.app.R
import fr.jellypilot.app.core.designsystem.component.CoverArtwork
import fr.jellypilot.app.core.util.formatPlaybackTime
import kotlinx.coroutines.delay

internal data class MusicSnapshot(
    val metadata: MediaMetadata = MediaMetadata.EMPTY,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val duration: Long = 0L,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val index: Int = -1,
    val tracks: List<MediaItem> = emptyList(),
    val failed: Boolean = false,
)

private fun musicSnapshot(player: Player?): MusicSnapshot =
    if (player == null) {
        MusicSnapshot()
    } else {
        MusicSnapshot(
            metadata = player.mediaMetadata,
            playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED,
            buffering = player.playbackState == Player.STATE_BUFFERING,
            duration = player.duration.takeIf { it > 0L } ?: (player.mediaMetadata.extras?.getLong("durationMs") ?: 0L),
            shuffle = player.shuffleModeEnabled,
            repeat = player.repeatMode,
            index = player.currentMediaItemIndex,
            tracks = (0 until player.mediaItemCount).map(player::getMediaItemAt),
            failed =
                player.playerError != null,
        )
    }

@Composable
fun MusicScreen(
    onBack: () -> Unit,
    viewModel: MusicViewModel = hiltViewModel(),
) {
    val controller by viewModel.controller.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val queueLoading by viewModel.queueLoading.collectAsStateWithLifecycle()
    val queueError by viewModel.queueError.collectAsStateWithLifecycle()
    val playbackTimedOut by MusicService.playbackTimedOut.collectAsStateWithLifecycle()
    var revision by remember { mutableIntStateOf(0) }
    var position by remember { mutableLongStateOf(0L) }
    var showQueue by remember { mutableStateOf(false) }
    var scrub by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(controller) {
        val listener =
            object : Player.Listener {
                override fun onEvents(
                    player: Player,
                    events: Player.Events,
                ) {
                    revision++
                }
            }
        controller?.addListener(listener)
        onDispose { controller?.removeListener(listener) }
    }
    LaunchedEffect(controller) {
        while (true) {
            position = controller?.currentPosition ?: 0L
            delay(500)
        }
    }
    val snapshot = remember(controller, revision) { musicSnapshot(controller) }
    var tint by remember(snapshot.metadata.artworkUri) { mutableStateOf<Color?>(null) }
    val surface = MaterialTheme.colorScheme.background
    val accent = tint ?: MaterialTheme.colorScheme.primary
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(accent.copy(alpha = 0.22f).compositeOver(surface), surface)),
        ),
    ) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            contentPadding = PaddingValues(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back))
                    }
                    Text(
                        stringResource(R.string.music_now_playing),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    IconButton(
                        onClick = { showQueue = true },
                        modifier = Modifier.size(48.dp),
                        enabled = snapshot.tracks.isNotEmpty(),
                    ) {
                        Icon(Icons.Rounded.QueueMusic, stringResource(R.string.queue_show))
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    MusicQueueStatus(queueLoading, snapshot.tracks.size, queueError, viewModel::retry)
                    if (snapshot.metadata.extras?.getString("offlineDownloadId") != null) {
                        Text(
                            stringResource(R.string.download_offline_short),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    CoverArtwork(
                        snapshot.metadata.artworkUri?.toString(),
                        Modifier
                            .widthIn(
                                max = 280.dp,
                            ).fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(MaterialTheme.shapes.extraLarge),
                        onTint = {
                            tint =
                                it
                        },
                    )
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        snapshot.metadata.title
                            ?.toString()
                            .orEmpty(),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        snapshot.metadata.artist
                            ?.toString()
                            .orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    snapshot.metadata.albumTitle?.let {
                        Text(
                            it.toString(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (error || snapshot.failed || playbackTimedOut) {
                item {
                    Text(
                        stringResource(if (playbackTimedOut) R.string.music_network_timeout else R.string.music_error),
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = viewModel::retry, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.action_retry))
                    }
                }
            }
            if ((controller == null || loading) && !error) item { CircularProgressIndicator() }
            if (snapshot.tracks.isEmpty() && !loading) {
                if (controller != null && !error) item { Text(stringResource(R.string.queue_empty)) }
            }
            item {
                Slider(
                    value = scrub ?: position.coerceIn(0L, snapshot.duration.coerceAtLeast(1L)).toFloat(),
                    onValueChange = { scrub = it },
                    onValueChangeFinished = {
                        scrub?.let { controller?.seekTo(it.toLong()) }
                        scrub =
                            null
                    },
                    enabled = snapshot.duration > 0L,
                    valueRange = 0f..snapshot.duration.coerceAtLeast(1L).toFloat(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatPlaybackTime(scrub?.toLong() ?: position), style = MaterialTheme.typography.labelMedium)
                    Text(formatPlaybackTime(snapshot.duration), style = MaterialTheme.typography.labelMedium)
                }
            }
            controller?.takeIf { snapshot.tracks.isNotEmpty() }?.let { player ->
                item { MusicTransportControls(player, snapshot) }
                item {
                    TextButton(
                        onClick = { showQueue = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.QueueMusic, contentDescription = null)
                        Text(
                            stringResource(R.string.queue_count, snapshot.tracks.size),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }
    }
    if (showQueue && controller != null) {
        MusicQueueSheet(
            snapshot,
            onDismiss = { showQueue = false },
            onSelect = {
                controller?.seekToDefaultPosition(it)
                controller?.play()
            },
            onMove = { from, to -> controller?.moveMediaItem(from, to) },
            onRemove = { controller?.removeMediaItem(it) },
            onDisableShuffle = { controller?.shuffleModeEnabled = false },
            onStop = {
                controller?.stop()
                showQueue = false
            },
        )
    }
}
