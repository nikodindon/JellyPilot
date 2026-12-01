package fr.jellypilot.app.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.jellypilot.app.R
import fr.jellypilot.app.core.designsystem.component.PlaybackQueueRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoQueueSheet(
    state: PlayerUiState,
    onDismiss: () -> Unit,
    onMove: (String, Int) -> Unit,
    onRemove: (String) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.8f)) {
            Text(
                stringResource(R.string.queue_count, state.queueSize),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
            Text(
                stringResource(R.string.video_queue_edit_note),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            if (state.queueEditError) {
                Text(
                    stringResource(R.string.queue_edit_error),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
            LazyColumn(
                state =
                    rememberLazyListState(
                        initialFirstVisibleItemIndex = (state.queuePosition - 1).coerceAtLeast(0),
                    ),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(state.queueEntries, key = { _, item -> item.id }) { index, item ->
                    val editable = index >= state.queuePosition && !state.queueEditing
                    val subtitle =
                        when {
                            index == state.queuePosition - 1 -> stringResource(R.string.queue_current)
                            index < state.queuePosition - 1 -> stringResource(R.string.queue_completed)
                            else -> item.seriesName
                        }
                    PlaybackQueueRow(
                        item.name,
                        subtitle,
                        index + 1,
                        index == state.queuePosition - 1,
                        onSelect = null,
                        onMoveUp =
                            if (editable && index > state.queuePosition) {
                                { onMove(item.id, -1) }
                            } else {
                                null
                            },
                        onMoveDown =
                            if (editable &&
                                index < state.queueEntries.lastIndex
                            ) {
                                { onMove(item.id, 1) }
                            } else {
                                null
                            },
                        onRemove =
                            if (editable) {
                                { onRemove(item.id) }
                            } else {
                                null
                            },
                    )
                }
            }
        }
    }
}
