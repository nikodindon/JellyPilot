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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.jellypilot.app.R
import fr.jellypilot.app.core.designsystem.component.ErrorState
import fr.jellypilot.app.domain.model.MediaKind

@Composable
fun SearchScreen(
    onOpenItem: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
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
            if (state.error != null) item { ErrorState(error = state.error!!, onRetry = viewModel::search) }
            if (!state.loading && state.error == null) {
                if (state.query.isNotBlank() && state.items.isEmpty()) {
                    item { Text(stringResource(R.string.search_empty)) }
                }
            }
            items(state.items, key = { it.id }) { item ->
                TextButton(onClick = {
                    viewModel.rememberQuery()
                    onOpenItem(item.id)
                }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth()) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            listOfNotNull(item.artist, item.seriesName, item.year?.toString()).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            if (state.loading) item { CircularProgressIndicator() }
            if (!state.loading && state.items.size < state.total) {
                item {
                    TextButton(onClick = viewModel::loadMore) { Text(stringResource(R.string.search_load_more)) }
                }
            }
        }
    }
}
