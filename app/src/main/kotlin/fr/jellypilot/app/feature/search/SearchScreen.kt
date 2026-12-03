package fr.jellypilot.app.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.jellypilot.app.R
import fr.jellypilot.app.domain.model.MediaKind

@Composable
fun SearchScreen(
    onOpenItem: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    LaunchedEffect(state.openedHit) {
        state.openedHit?.let { hit ->
            onOpenItem(hit.item.id, state.switchedAccount)
            viewModel.consumeOpen()
        }
    }
    state.pendingHit?.let { hit ->
        SearchAccountDialog(
            hit.account.label,
            state.opening,
            state.openError,
            viewModel::confirmOpen,
            viewModel::dismissOpen,
        )
    }
    Column(
        modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.nav_search), style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::setQuery,
            label = { Text(stringResource(R.string.search_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        SearchAccountFilters(state.accounts, state.allServers, state.selectedAccountKey, viewModel::selectAccount)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val filters =
                listOf(
                    null to R.string.search_all,
                    MediaKind.Movie to R.string.detail_type_movie,
                    MediaKind.Series to R.string.detail_type_series,
                    MediaKind.Album to R.string.music_album,
                    MediaKind.Audio to R.string.music_tracks,
                )
            items(filters) { (kind, label) ->
                FilterChip(selected = state.kind == kind, onClick = {
                    viewModel.setKind(kind)
                }, label = { Text(stringResource(label)) })
            }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.query.isBlank()) item { Text(stringResource(R.string.search_prompt)) }
            if (state.query.isBlank() && history.isNotEmpty()) {
                item { Text(stringResource(R.string.search_history), style = MaterialTheme.typography.titleMedium) }
                items(history, key = { "history-$it" }) { query ->
                    TextButton(onClick = { viewModel.setQuery(query) }) { Text(query) }
                }
                item {
                    TextButton(
                        onClick = viewModel::clearHistory,
                    ) { Text(stringResource(R.string.search_clear_history)) }
                }
            }
            items(state.sources.filter { it.error != null }, key = { "error-${it.account.key}" }) { source ->
                SearchServerFailure(
                    source.account.label,
                    source.error == fr.jellypilot.app.core.common.AppError.Unauthorized,
                    state.loading,
                    { viewModel.retrySource(source.account.key) },
                )
            }
            if (!state.loading && state.sources.none { it.error != null }) {
                if (state.query.isNotBlank() && state.items.isEmpty()) {
                    item { Text(stringResource(R.string.search_empty)) }
                }
            }
            items(state.items, key = { it.key }) { hit ->
                val item = hit.item
                TextButton(onClick = {
                    viewModel.rememberQuery()
                    viewModel.open(hit)
                }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth()) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            hit.account.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            listOfNotNull(item.artist, item.seriesName, item.year?.toString()).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            if (state.loading) item { CircularProgressIndicator() }
            if (!state.loading && state.hasMore) {
                item {
                    TextButton(onClick = viewModel::loadMore) { Text(stringResource(R.string.search_load_more)) }
                }
            }
        }
    }
}
