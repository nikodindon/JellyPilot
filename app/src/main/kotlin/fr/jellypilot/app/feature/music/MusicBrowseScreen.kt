package fr.jellypilot.app.feature.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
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
import fr.jellypilot.app.core.designsystem.component.PosterCard
import fr.jellypilot.app.domain.model.MediaItem

@Composable
fun MusicBrowseScreen(
    onBack: () -> Unit,
    onOpen: (MediaItem) -> Unit,
    viewModel: MusicBrowseViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    MusicBrowseContent(
        state,
        viewModel.artistName.takeIf { viewModel.artistId != null },
        onBack,
        onOpen,
        viewModel::setQuery,
        viewModel::loadMore,
    )
}

@Composable
internal fun MusicBrowseContent(
    state: MusicBrowseState,
    artistName: String?,
    onBack: () -> Unit,
    onOpen: (MediaItem) -> Unit,
    onQuery: (String) -> Unit,
    onMore: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.cd_back)) }
        Text(
            if (artistName == null) stringResource(R.string.music_artists) else artistName,
            style = MaterialTheme.typography.headlineMedium,
        )
        if (artistName == null) {
            Text(stringResource(R.string.music_artists_note), style = MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(
            value = state.query,
            onValueChange = onQuery,
            singleLine = true,
            label = {
                Text(
                    stringResource(
                        if (artistName == null) {
                            R.string.music_artist_search
                        } else {
                            R.string.music_album_search
                        },
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(140.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 20.dp),
        ) {
            items(state.items, key = { it.id }) { item ->
                PosterCard(
                    item.name,
                    item.posterUrl,
                    onClick = { onOpen(item) },
                    width = null,
                    squareArtwork = true,
                    subtitle = item.year?.toString(),
                    imageContentDescription = stringResource(R.string.cd_music_browse, item.name),
                )
            }
            if (state.error != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Text(stringResource(R.string.music_browse_failed))
                        TextButton(onClick = onMore) { Text(stringResource(R.string.action_retry)) }
                    }
                }
            }
            if (state.loading) item(span = { GridItemSpan(maxLineSpan) }) { CircularProgressIndicator() }
            if (!state.loading &&
                state.error == null &&
                state.items.isEmpty()
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) { Text(stringResource(R.string.search_empty)) }
            }
            if (!state.loading && !state.ended && state.error == null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    TextButton(onClick = onMore) { Text(stringResource(R.string.search_load_more)) }
                }
            }
        }
    }
}
