package fr.jellypilot.app.feature.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.jellypilot.app.R
import fr.jellypilot.app.core.designsystem.component.PlaybackQueueRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MusicQueueSheet(
    snapshot: MusicSnapshot,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onDisableShuffle: () -> Unit,
    onStop: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.8f)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.queue_count, snapshot.tracks.size),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onStop,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.music_stop)) }
            }
            if (snapshot.shuffle) {
                Text(
                    stringResource(R.string.queue_shuffle_note),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                TextButton(onClick = onDisableShuffle) { Text(stringResource(R.string.queue_disable_shuffle)) }
            }
            LazyColumn(
                state = rememberLazyListState(initialFirstVisibleItemIndex = snapshot.index.coerceAtLeast(0)),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (snapshot.tracks.isEmpty()) item { Text(stringResource(R.string.queue_empty)) }
                itemsIndexed(snapshot.tracks, key = { index, track -> "${track.mediaId}:$index" }) { index, track ->
                    PlaybackQueueRow(
                        title =
                            track.mediaMetadata.title
                                ?.toString()
                                .orEmpty(),
                        subtitle = track.mediaMetadata.artist?.toString(),
                        number =
                            index + 1,
                        current = index == snapshot.index,
                        onSelect = { onSelect(index) },
                        onMoveUp =
                            if (index > 0 && !snapshot.shuffle) {
                                { onMove(index, index - 1) }
                            } else {
                                null
                            },
                        onMoveDown =
                            if (index < snapshot.tracks.lastIndex &&
                                !snapshot.shuffle
                            ) {
                                { onMove(index, index + 1) }
                            } else {
                                null
                            },
                        onRemove = { onRemove(index) },
                    )
                }
            }
        }
    }
}
