package fr.jellypilot.app.feature.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import fr.jellypilot.app.R
import fr.jellypilot.app.core.util.formatPlaybackTime
import kotlinx.coroutines.delay

@Composable
fun MusicScreen(
    onBack: () -> Unit,
    viewModel: MusicViewModel = hiltViewModel(),
) {
    val controller by viewModel.controller.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    var revision by remember { mutableIntStateOf(0) }
    var position by remember { mutableLongStateOf(0L) }
    var playbackError by remember { mutableStateOf(false) }
    DisposableEffect(controller) {
        val listener =
            object : Player.Listener {
                override fun onEvents(
                    player: Player,
                    events: Player.Events,
                ) {
                    revision++
                    playbackError = player.playerError != null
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
    val player = controller
    val metadata = remember(player, revision) { player?.mediaMetadata }
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { TextButton(onClick = onBack) { Text(stringResource(R.string.cd_back)) } }
        item { Text(stringResource(R.string.music_player), style = MaterialTheme.typography.headlineMedium) }
        if (error || playbackError) {
            item { Text(stringResource(R.string.music_error), color = MaterialTheme.colorScheme.error) }
        } else if (player == null) {
            item { CircularProgressIndicator() }
        }
        item {
            AsyncImage(
                model = metadata?.artworkUri,
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().height(240.dp),
            )
            Text(metadata?.title?.toString().orEmpty(), style = MaterialTheme.typography.titleLarge)
            Text(metadata?.artist?.toString().orEmpty())
        }
        if (player != null) {
            item {
                val duration = player.duration.coerceAtLeast(1L)
                Slider(
                    value = position.coerceIn(0L, duration).toFloat(),
                    onValueChange = { player.seekTo(it.toLong()) },
                    valueRange =
                        0f..duration.toFloat(),
                )
                Text("${formatPlaybackTime(position)} / ${formatPlaybackTime(duration)}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        player.seekToPreviousMediaItem()
                    }, enabled = player.hasPreviousMediaItem()) { Text(stringResource(R.string.music_previous)) }
                    Button(onClick = { if (player.isPlaying) player.pause() else player.play() }) {
                        Text(stringResource(if (player.isPlaying) R.string.player_pause else R.string.player_play))
                    }
                    TextButton(onClick = {
                        player.seekToNextMediaItem()
                    }, enabled = player.hasNextMediaItem()) { Text(stringResource(R.string.music_next)) }
                }
                TextButton(onClick = { player.stop() }) { Text(stringResource(R.string.music_stop)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = player.shuffleModeEnabled, onClick = {
                        player.shuffleModeEnabled =
                            !player.shuffleModeEnabled
                    }, label = { Text(stringResource(R.string.music_shuffle)) })
                    FilterChip(selected = player.repeatMode != Player.REPEAT_MODE_OFF, onClick = {
                        player.repeatMode = nextRepeatMode(player.repeatMode)
                    }, label = {
                        Text(
                            stringResource(
                                when (player.repeatMode) {
                                    Player.REPEAT_MODE_ONE -> R.string.music_repeat_one
                                    Player.REPEAT_MODE_ALL -> R.string.music_repeat_all
                                    else -> R.string.music_repeat_off
                                },
                            ),
                        )
                    })
                }
            }
            item { Text(stringResource(R.string.music_queue), style = MaterialTheme.typography.titleMedium) }
            items((0 until player.mediaItemCount).toList()) { index ->
                TextButton(onClick = {
                    player.seekToDefaultPosition(index)
                    player.play()
                }) {
                    Text(
                        player
                            .getMediaItemAt(index)
                            .mediaMetadata.title
                            ?.toString()
                            .orEmpty(),
                    )
                }
            }
        }
    }
}

internal fun nextRepeatMode(current: Int): Int =
    when (current) {
        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
        else -> Player.REPEAT_MODE_OFF
    }
