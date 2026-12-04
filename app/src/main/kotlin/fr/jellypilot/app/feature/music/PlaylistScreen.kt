package fr.jellypilot.app.feature.music

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.jellypilot.app.R
import fr.jellypilot.app.data.repository.PlaylistEntry
import fr.jellypilot.app.data.repository.PlaylistRepository
import fr.jellypilot.app.data.repository.PlaylistSummary
import fr.jellypilot.app.domain.model.MediaKind

@Composable
fun PlaylistScreen(
    onBack: () -> Unit,
    onPlay: (String, String, Int, Boolean) -> Unit,
    viewModel: PlaylistViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var removeId by rememberSaveable { mutableStateOf<String?>(null) }
    var addId by rememberSaveable { mutableStateOf<String?>(null) }
    val back = { if (state.selected != null) viewModel.select(null) else onBack() }
    BackHandler { back() }
    if (deleting && state.selected != null) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.playlist_delete)) },
            text = { Text(stringResource(R.string.playlist_delete_body, state.selected!!.name)) },
            confirmButton = {
                TextButton({
                    viewModel.delete()
                    deleting = false
                }) { Text(stringResource(R.string.playlist_delete)) }
            },
            dismissButton = { TextButton({ deleting = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (creating) {
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text(stringResource(R.string.playlist_create)) },
            text = {
                OutlinedTextField(
                    name,
                    { name = it.take(PlaylistRepository.MAX_NAME) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.playlist_name)) },
                )
            },
            confirmButton = {
                TextButton({
                    viewModel.create(name)
                    creating = false
                    name = ""
                }, enabled = name.isNotBlank()) { Text(stringResource(R.string.playlist_create)) }
            },
            dismissButton = { TextButton({ creating = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    state.entries.firstOrNull { it.entryId == removeId }?.let { entry ->
        AlertDialog(
            onDismissRequest = { removeId = null },
            title = { Text(stringResource(R.string.playlist_remove_title)) },
            text = { Text(stringResource(R.string.playlist_remove_body, entry.item.name)) },
            confirmButton = {
                TextButton({
                    viewModel.remove(entry)
                    removeId = null
                }) { Text(stringResource(R.string.playlist_remove)) }
            },
            dismissButton = { TextButton({ removeId = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    state.playlists.firstOrNull { it.id == addId }?.let { playlist ->
        AlertDialog(
            onDismissRequest = { addId = null },
            title = { Text(stringResource(R.string.playlist_add)) },
            text = { Text(stringResource(R.string.playlist_add_body, state.source?.name.orEmpty(), playlist.name)) },
            confirmButton = {
                TextButton({
                    viewModel.add(playlist)
                    addId = null
                }) { Text(stringResource(R.string.playlist_add)) }
            },
            dismissButton = { TextButton({ addId = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    PlaylistContent(
        state,
        viewModel.owner?.label.orEmpty(),
        viewModel.adding,
        back,
        { viewModel.load() },
        { viewModel.load(true) },
        { if (state.selected == null) creating = true else deleting = true },
        { if (viewModel.adding) addId = it.id else viewModel.select(it) },
        { removeId = it.entryId },
        viewModel::move,
        { index, shuffle ->
            val entry = state.entries.getOrNull(index)
            if (entry != null && entry.item.kind == MediaKind.Audio) {
                onPlay(
                    entry.item.id,
                    requireNotNull(state.selected).id,
                    state.entries.take(index).count { it.item.kind == MediaKind.Audio },
                    shuffle,
                )
            }
        },
    )
}

@Composable
internal fun PlaylistContent(
    state: PlaylistState,
    ownerLabel: String,
    adding: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onMore: () -> Unit,
    onManagePlaylist: () -> Unit,
    onSelect: (PlaylistSummary) -> Unit,
    onRemove: (PlaylistEntry) -> Unit,
    onMove: (PlaylistEntry, Int) -> Unit,
    onPlay: (Int, Boolean) -> Unit,
) {
    val enabled = !state.loading && !state.busy
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                TextButton(onBack, enabled = !state.busy) { Text(stringResource(R.string.cd_back)) }
                Text(
                    state.selected?.name ?: stringResource(R.string.playlist_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(ownerLabel, style = MaterialTheme.typography.labelLarge)
                Text(stringResource(R.string.playlist_server_note), style = MaterialTheme.typography.bodySmall)
                if (adding) Text(stringResource(R.string.playlist_source, state.source?.name.orEmpty()))
                if (state.added) Text(stringResource(R.string.playlist_added))
                if (state.loading || state.busy) CircularProgressIndicator()
                PlaylistError(state)
                TextButton(onRefresh, enabled = enabled) { Text(stringResource(R.string.playlist_refresh)) }
                PlaylistPlaybackActions(state, enabled, onManagePlaylist, onPlay)
                if (state.selected !=
                    null
                ) {
                    TextButton(onManagePlaylist, enabled = enabled) { Text(stringResource(R.string.playlist_delete)) }
                }
            }
        }
        if (state.selected == null) {
            itemsIndexed(state.playlists, key = { _, value -> value.id }) { _, playlist ->
                OutlinedCard(
                    onClick = {
                        onSelect(playlist)
                    },
                    enabled = enabled && (!adding || state.source != null),
                    modifier =
                        Modifier.fillMaxWidth().heightIn(
                            min = 64.dp,
                        ),
                ) {
                    Text(playlist.name, Modifier.padding(16.dp))
                }
            }
            if (state.playlists.size <
                state.total
            ) {
                item { TextButton(onMore, enabled = enabled) { Text(stringResource(R.string.playlist_more)) } }
            }
            if (enabled && state.playlists.isEmpty()) item { Text(stringResource(R.string.playlist_empty)) }
        } else {
            itemsIndexed(state.entries) { index, entry ->
                Column(Modifier.fillMaxWidth()) {
                    Text("${index + 1}. ${entry.item.name}", style = MaterialTheme.typography.titleMedium)
                    TextButton({
                        onPlay(index, false)
                    }, enabled = enabled && entry.item.kind == MediaKind.Audio) {
                        Text(
                            stringResource(R.string.action_play),
                        )
                    }
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton({
                            onMove(entry, -1)
                        }, enabled = enabled && index > 0 && entry.entryId.isNotBlank()) {
                            Text(
                                stringResource(R.string.playlist_up),
                            )
                        }
                        TextButton(
                            { onMove(entry, 1) },
                            enabled =
                                enabled && index < state.entries.lastIndex && entry.entryId.isNotBlank(),
                        ) { Text(stringResource(R.string.playlist_down)) }
                        TextButton({
                            onRemove(entry)
                        }, enabled = enabled && entry.entryId.isNotBlank()) {
                            Text(
                                stringResource(R.string.playlist_remove),
                            )
                        }
                    }
                }
            }
            if (state.entries.size <
                state.entryTotal
            ) {
                item { TextButton(onMore, enabled = enabled) { Text(stringResource(R.string.playlist_more)) } }
            }
            if (enabled && state.entries.isEmpty()) item { Text(stringResource(R.string.playlist_no_tracks)) }
        }
    }
}

@Composable
private fun PlaylistError(state: PlaylistState) {
    if (state.error == null) return
    val message = if (state.mutationFailed) R.string.playlist_mutation_failed else R.string.playlist_load_failed
    Text(stringResource(message), color = MaterialTheme.colorScheme.error)
}

@Composable
private fun PlaylistPlaybackActions(
    state: PlaylistState,
    enabled: Boolean,
    onCreate: () -> Unit,
    onPlay: (Int, Boolean) -> Unit,
) {
    if (state.selected == null) {
        TextButton(onCreate, enabled = enabled) { Text(stringResource(R.string.playlist_create)) }
    } else {
        val first = state.entries.indexOfFirst { it.item.kind == MediaKind.Audio }
        TextButton(
            { onPlay(first, false) },
            enabled = enabled && first >= 0,
        ) { Text(stringResource(R.string.action_play)) }
        TextButton(
            { onPlay(first, true) },
            enabled = enabled && first >= 0,
        ) { Text(stringResource(R.string.random_play)) }
    }
}
