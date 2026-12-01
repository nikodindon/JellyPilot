package fr.jellypilot.app.feature.music

import android.content.ComponentName
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import fr.jellypilot.app.R
import fr.jellypilot.app.core.designsystem.component.CoverArtwork
import kotlinx.coroutines.delay

@Composable
fun MusicMiniPlayer(
    title: String,
    onOpen: () -> Unit,
) {
    val context = LocalContext.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var playing by remember { mutableStateOf(false) }
    var next by remember { mutableStateOf(false) }
    var metadata by remember { mutableStateOf(MediaMetadata.EMPTY) }
    var progress by remember { mutableFloatStateOf(0f) }
    DisposableEffect(context) {
        val future =
            MediaController
                .Builder(
                    context,
                    SessionToken(context, ComponentName(context, MusicService::class.java)),
                ).buildAsync()
        val listener =
            object : Player.Listener {
                override fun onEvents(
                    player: Player,
                    events: Player.Events,
                ) {
                    playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
                    metadata = player.mediaMetadata
                    next = player.hasNextMediaItem()
                }
            }
        var disposed = false
        future.addListener({
            if (!disposed) {
                runCatching { future.get() }.onSuccess {
                    controller = it
                    playing = it.playWhenReady
                    metadata = it.mediaMetadata
                    next = it.hasNextMediaItem()
                    it.addListener(listener)
                }
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            controller?.removeListener(listener)
            MediaController.releaseFuture(future)
            controller = null
        }
    }
    LaunchedEffect(controller) {
        while (true) {
            controller?.let {
                progress =
                    if (it.duration > 0) (it.currentPosition.toFloat() / it.duration).coerceIn(0f, 1f) else 0f
            }
            delay(500)
        }
    }
    Surface(onClick = onOpen, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverArtwork(metadata.artworkUri?.toString(), Modifier.size(48.dp).clip(MaterialTheme.shapes.small))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        metadata.title?.toString() ?: title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        metadata.artist?.toString().orEmpty(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = {
                    controller?.let(::toggleMusicPlayback)
                }, enabled = controller != null, modifier = Modifier.size(48.dp)) {
                    Icon(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        stringResource(if (playing) R.string.player_pause else R.string.player_play),
                    )
                }
                IconButton(
                    onClick = { controller?.seekToNextMediaItem() },
                    enabled = next,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Rounded.SkipNext, stringResource(R.string.music_next))
                }
            }
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(2.dp))
        }
    }
}
