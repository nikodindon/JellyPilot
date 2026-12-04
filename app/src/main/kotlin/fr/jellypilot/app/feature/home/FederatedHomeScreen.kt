package fr.jellypilot.app.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import fr.jellypilot.app.core.designsystem.component.PosterCard
import fr.jellypilot.app.core.designsystem.component.WideCard
import fr.jellypilot.app.core.util.episodeLabel
import fr.jellypilot.app.domain.model.HomeAccountRows
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import fr.jellypilot.app.domain.model.SearchAccount
import fr.jellypilot.app.domain.model.SearchHit
import fr.jellypilot.app.feature.search.SearchAccountDialog

@Composable
fun HomeScreen(
    onOpenDetail: (String) -> Unit,
    onPlay: (String) -> Unit,
    onOpenScoped: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FederatedHomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    BackHandler(enabled = state.allServers && state.pendingHit == null) { viewModel.selectAll(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (state.allServers && !state.loading) viewModel.refresh() }
    LaunchedEffect(state.openedHit) {
        state.openedHit?.let { hit ->
            onOpenScoped(hit.item.id, state.switchedAccount)
            viewModel.consumeOpen()
        }
    }
    state.pendingHit?.let {
        SearchAccountDialog(
            it.account.label,
            state.opening,
            state.openError,
            viewModel::confirmOpen,
            viewModel::dismissOpen,
        )
    }
    Column(modifier.fillMaxSize().statusBarsPadding()) {
        HomeScopePicker(state.allServers, viewModel::selectAll)
        if (state.allServers) {
            FederatedHomeContent(state, viewModel::refresh, viewModel::retry, viewModel::open)
        } else {
            SingleHomeScreen(onOpenDetail, onPlay, Modifier.weight(1f))
        }
    }
}

@Composable
internal fun HomeScopePicker(
    all: Boolean,
    onSelect: (Boolean) -> Unit,
) {
    FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !all, onClick = {
            onSelect(false)
        }, label = { Text(stringResource(R.string.home_active_account)) }, modifier = Modifier.heightIn(min = 48.dp))
        FilterChip(selected = all, onClick = {
            onSelect(true)
        }, label = { Text(stringResource(R.string.search_all_servers)) }, modifier = Modifier.heightIn(min = 48.dp))
    }
}

@Composable
internal fun FederatedHomeContent(
    state: FederatedHomeState,
    onRefresh: () -> Unit,
    onRetry: (String) -> Unit,
    onOpen: (SearchHit) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize().testTag("federated-home-list"),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text(stringResource(R.string.home_all_accounts_title), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.home_all_accounts_note), style = MaterialTheme.typography.bodySmall)
                TextButton(
                    onClick = onRefresh,
                    enabled = !state.loading,
                ) { Text(stringResource(R.string.home_refresh_accounts)) }
            }
        }
        if (state.loading && state.sources.isEmpty()) item { CircularProgressIndicator(Modifier.padding(20.dp)) }
        if (!state.loading &&
            state.sources.isEmpty()
        ) {
            item { Text(stringResource(R.string.home_no_saved_accounts), Modifier.padding(20.dp)) }
        }
        items(state.sources, key = {
            it.account.key
        }) { source -> HomeAccountBlock(source, { onRetry(source.account.key) }, onOpen) }
    }
}

@Composable
internal fun HomeAccountBlock(
    source: HomeAccountRows,
    onRetry: () -> Unit,
    onOpen: (SearchHit) -> Unit,
) {
    Column(Modifier.testTag("home-source-${source.account.key}"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(source.account.label, style = MaterialTheme.typography.titleLarge)
            if (source.loading) CircularProgressIndicator()
            if (source.error != null || source.partial) {
                Text(
                    stringResource(if (source.partial) R.string.home_account_partial else R.string.home_account_failed),
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = onRetry, enabled = !source.loading) { Text(stringResource(R.string.action_retry)) }
            }
            val complete = !source.loading && source.error == null && !source.partial
            if (complete && source.data?.isEmpty == true) {
                Text(stringResource(R.string.home_account_empty))
            }
        }
        source.data?.let { data ->
            ScopedHomeRow(stringResource(R.string.home_resume), source.account, data.resume, true, onOpen)
            ScopedHomeRow(stringResource(R.string.home_next_up), source.account, data.nextUp, true, onOpen)
            ScopedHomeRow(stringResource(R.string.home_latest), source.account, data.latest, false, onOpen)
        }
    }
}

@Composable
private fun ScopedHomeRow(
    title: String,
    account: SearchAccount,
    items: List<MediaItem>,
    wide: Boolean,
    onOpen: (SearchHit) -> Unit,
) {
    if (items.isEmpty()) return
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp))
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(items.distinctBy { it.id }, key = { "${account.key}:${it.id}" }) { item ->
            val label = listOfNotNull(episodeLabel(item), item.name).joinToString(" · ")
            val url = if (wide) item.backdropUrl ?: item.posterUrl else item.posterUrl
            val artwork = scopedArtwork(url, account)
            if (wide) {
                WideCard(label, url, {
                    onOpen(SearchHit(account, item))
                }, subtitle = account.label, progress = item.progress, imageModel = artwork)
            } else {
                PosterCard(
                    label,
                    url,
                    { onOpen(SearchHit(account, item)) },
                    subtitle = account.label,
                    squareArtwork = item.kind == MediaKind.Album || item.kind == MediaKind.Audio,
                    imageModel = artwork,
                )
            }
        }
    }
}
