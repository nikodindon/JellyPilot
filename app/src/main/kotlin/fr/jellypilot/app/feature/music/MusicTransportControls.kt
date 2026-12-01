package fr.jellypilot.app.feature.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import fr.jellypilot.app.R

@Composable
internal fun MusicTransportControls(
    player: Player,
    snapshot: MusicSnapshot,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { player.shuffleModeEnabled = !snapshot.shuffle }, modifier = Modifier.size(48.dp)) {
            Icon(
                Icons.Rounded.Shuffle,
                stringResource(R.string.music_shuffle),
                tint =
                    if (snapshot.shuffle) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
        IconButton(onClick = {
            player.seekToPreviousMediaItem()
        }, enabled = player.hasPreviousMediaItem(), modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.music_previous))
        }
        FilledIconButton(onClick = { toggleMusicPlayback(player) }, modifier = Modifier.size(72.dp)) {
            if (snapshot.buffering) {
                CircularProgressIndicator(
                    Modifier.size(28.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    if (snapshot.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    stringResource(if (snapshot.playing) R.string.player_pause else R.string.player_play),
                    modifier = Modifier.size(36.dp),
                )
            }
        }
        IconButton(onClick = {
            player.seekToNextMediaItem()
        }, enabled = player.hasNextMediaItem(), modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.SkipNext, stringResource(R.string.music_next))
        }
        IconButton(onClick = { player.repeatMode = nextRepeatMode(snapshot.repeat) }, modifier = Modifier.size(48.dp)) {
            Icon(
                if (snapshot.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                stringResource(
                    when (snapshot.repeat) {
                        Player.REPEAT_MODE_ONE -> R.string.music_repeat_one
                        Player.REPEAT_MODE_ALL -> R.string.music_repeat_all
                        else -> R.string.music_repeat_off
                    },
                ),
                tint =
                    if (snapshot.repeat !=
                        Player.REPEAT_MODE_OFF
                    ) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
    }
}

internal fun toggleMusicPlayback(player: Player) {
    if (player.playbackState == Player.STATE_IDLE) {
        player.prepare()
        player.play()
        return
    }
    if (player.playbackState == Player.STATE_ENDED) {
        player.seekToDefaultPosition()
        player.play()
    } else if (player.playWhenReady) {
        player.pause()
    } else {
        player.play()
    }
}

internal fun nextRepeatMode(current: Int): Int =
    when (current) {
        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
        else -> Player.REPEAT_MODE_OFF
    }
