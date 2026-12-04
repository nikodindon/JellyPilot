package fr.jellypilot.app.feature.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.jellypilot.app.R
import fr.jellypilot.app.domain.model.RandomPlaybackSelection

@Composable
internal fun LibraryBrowseScreen(
    accountLabel: String,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onPlayRandom: (RandomPlaybackSelection) -> Unit,
    onOpenArtists: (String) -> Unit,
    onOpenPlaylists: () -> Unit = {},
) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TextButton(onBack, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.cd_back)) }
        Text(accountLabel, modifier = Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.labelLarge)
        SingleLibraryScreen(
            onOpenDetail,
            onPlayRandom,
            onOpenArtists,
            Modifier.weight(1f),
            onOpenPlaylists = onOpenPlaylists,
        )
    }
}

@Composable
fun LibraryScreen(
    onOpenDetail: (String) -> Unit,
    onPlayRandom: (RandomPlaybackSelection) -> Unit,
    onOpenArtists: (String) -> Unit,
    onOpenLibrary: (ScopedLibrary, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FederatedLibraryViewModel = hiltViewModel(),
    onOpenPlaylists: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    BackHandler(state.allServers && state.pending == null) { viewModel.selectAll(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (state.allServers && !state.loading) viewModel.refresh() }
    LaunchedEffect(state.opened) {
        state.opened?.let {
            onOpenLibrary(it, state.switchedAccount)
            viewModel.consumeOpen()
        }
    }
    state.pending?.let { pending ->
        AlertDialog(
            onDismissRequest = viewModel::dismissOpen,
            title = { Text(stringResource(R.string.library_switch_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.library_switch_body, pending.library.name, pending.account.label))
                    if (state.opening) CircularProgressIndicator()
                    if (state.openError) {
                        Text(
                            stringResource(R.string.search_switch_failed),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    viewModel::confirmOpen,
                    enabled = !state.opening,
                ) { Text(stringResource(R.string.search_switch_confirm)) }
            },
            dismissButton = {
                TextButton(
                    viewModel::dismissOpen,
                    enabled = !state.opening,
                ) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    Column(modifier.fillMaxSize().statusBarsPadding()) {
        FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!state.allServers, {
                viewModel.selectAll(false)
            }, label = {
                Text(
                    stringResource(R.string.home_active_account),
                )
            }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(state.allServers, {
                viewModel.selectAll(true)
            }, label = { Text(stringResource(R.string.search_all_servers)) }, modifier = Modifier.heightIn(min = 48.dp))
        }
        if (state.allServers) {
            FederatedLibraryContent(state, viewModel::refresh, viewModel::retry, viewModel::open)
        } else {
            SingleLibraryScreen(
                onOpenDetail,
                onPlayRandom,
                onOpenArtists,
                Modifier.weight(1f),
                onOpenPlaylists = onOpenPlaylists,
            )
        }
    }
}

@Composable
internal fun FederatedLibraryContent(
    state: FederatedLibraryState,
    onRefresh: () -> Unit,
    onRetry: (String) -> Unit,
    onOpen: (ScopedLibrary) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize().testTag("federated-library-list"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column {
                Text(stringResource(R.string.library_all_title), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.library_all_note), style = MaterialTheme.typography.bodySmall)
                TextButton(onRefresh, enabled = !state.loading) { Text(stringResource(R.string.home_refresh_accounts)) }
            }
        }
        if (state.loading && state.sources.isEmpty()) item { CircularProgressIndicator() }
        if (!state.loading && state.sources.isEmpty()) item { Text(stringResource(R.string.home_no_saved_accounts)) }
        state.sources.forEach { source ->
            item(key = "account:${source.account.key}") {
                Column {
                    Text(source.account.label, style = MaterialTheme.typography.titleLarge)
                    if (source.loading) CircularProgressIndicator()
                    if (source.error != null) {
                        Text(stringResource(R.string.home_account_failed))
                        TextButton(
                            { onRetry(source.account.key) },
                            enabled = !source.loading,
                        ) { Text(stringResource(R.string.action_retry)) }
                    } else if (!source.loading &&
                        source.libraries.isEmpty()
                    ) {
                        Text(stringResource(R.string.library_empty_title))
                    }
                }
            }
            items(source.libraries, key = { "library:${source.account.key}:${it.id}" }) { library ->
                OutlinedCard(
                    onClick = { onOpen(ScopedLibrary(source.account, library)) },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(
                                min = 64.dp,
                            ).testTag("library:${source.account.key}:${library.id}"),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(library.name, style = MaterialTheme.typography.titleMedium)
                        Text(source.account.label, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
