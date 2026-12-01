package fr.jellypilot.app.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import fr.jellypilot.app.R
import fr.jellypilot.app.core.designsystem.component.EmptyState
import fr.jellypilot.app.core.designsystem.component.ErrorState
import fr.jellypilot.app.core.designsystem.component.PosterCard
import fr.jellypilot.app.core.designsystem.component.ShimmerBox

@Composable
fun LibraryScreen(
    onOpenDetail: (String) -> Unit,
    onPlayRandom: (fr.jellypilot.app.domain.model.RandomPlaybackSelection) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val items = viewModel.items.collectAsLazyPagingItems()
    LaunchedEffect(state.randomItem) {
        state.randomItem?.let {
            viewModel.consumeRandom()
            state.selected?.let { library ->
                onPlayRandom(
                    fr.jellypilot.app.domain.model
                        .RandomPlaybackSelection(it, library.id, state.options),
                )
            }
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .statusBarsPadding(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            JsonHeader(
                title = stringResource(R.string.library_title),
                count = if (items.itemCount > 0) items.itemCount else null,
            )
        }

        if (state.libraries.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 10.dp),
            ) {
                items(state.libraries, key = { it.id }) { library ->
                    FilterChip(
                        selected = state.selected?.id == library.id,
                        onClick = { viewModel.selectLibrary(library) },
                        label = { Text(library.name) },
                    )
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(fr.jellypilot.app.domain.model.LibrarySort.entries) { sort ->
                val label =
                    when (sort) {
                        fr.jellypilot.app.domain.model.LibrarySort.Recent -> R.string.library_sort_recent
                        fr.jellypilot.app.domain.model.LibrarySort.Name -> R.string.library_sort_name
                        fr.jellypilot.app.domain.model.LibrarySort.Year -> R.string.library_sort_year
                        fr.jellypilot.app.domain.model.LibrarySort.Rating -> R.string.library_sort_rating
                    }
                FilterChip(selected = state.options.sort == sort, onClick = {
                    viewModel.setOptions(state.options.copy(sort = sort))
                }, label = { Text(stringResource(label)) })
            }
            item {
                FilterChip(selected = state.options.favoritesOnly, onClick = {
                    viewModel.setOptions(state.options.copy(favoritesOnly = !state.options.favoritesOnly))
                }, label = { Text(stringResource(R.string.library_favorites)) })
            }
            item {
                FilterChip(selected = state.options.unplayedOnly, onClick = {
                    viewModel.setOptions(state.options.copy(unplayedOnly = !state.options.unplayedOnly))
                }, label = { Text(stringResource(R.string.library_unplayed)) })
            }
        }

        TextButton(onClick = viewModel::playRandom, enabled = state.selected != null && !state.randomLoading) {
            Text(stringResource(if (state.randomLoading) R.string.random_loading else R.string.random_play))
        }
        if (state.randomError != null) {
            Text(
                stringResource(
                    if (state.randomError ==
                        fr.jellypilot.app.core.common.AppError.NotFound
                    ) {
                        R.string.random_empty
                    } else {
                        R.string.random_error
                    },
                ),
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }

        when {
            state.isLoadingLibraries -> LibrarySkeleton()
            state.error != null -> ErrorState(error = state.error!!, onRetry = viewModel::retry)
            state.libraries.isEmpty() ->
                EmptyState(
                    icon = Icons.Rounded.VideoLibrary,
                    title = stringResource(R.string.library_empty_title),
                    message = stringResource(R.string.library_empty_body),
                )
            else ->
                LibraryGrid(
                    pagingItems = items,
                    onOpenDetail = onOpenDetail,
                )
        }
    }
}

@Composable
private fun JsonHeader(
    title: String,
    count: Int?,
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
        )
        if (count != null) {
            Text(
                text = pluralStringResource(R.plurals.library_item_count, count, count),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LibraryGrid(
    pagingItems: androidx.paging.compose.LazyPagingItems<fr.jellypilot.app.domain.model.MediaItem>,
    onOpenDetail: (String) -> Unit,
) {
    val refresh = pagingItems.loadState.refresh
    when {
        refresh is LoadState.Loading && pagingItems.itemCount == 0 -> LibrarySkeleton()
        refresh is LoadState.Error && pagingItems.itemCount == 0 ->
            ErrorState(
                error = fr.jellypilot.app.core.common.AppError.Network,
                onRetry = pagingItems::retry,
            )
        pagingItems.itemCount == 0 ->
            EmptyState(
                icon = Icons.Rounded.VideoLibrary,
                title = stringResource(R.string.library_empty_title),
                message = stringResource(R.string.library_empty_body),
            )
        else ->
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 112.dp),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(
                    count = pagingItems.itemCount,
                    key = pagingItems.itemKey { it.id },
                ) { index ->
                    val item = pagingItems[index] ?: return@items
                    PosterCard(
                        title = item.name,
                        imageUrl = item.posterUrl,
                        subtitle = item.year?.toString(),
                        progress = item.progress,
                        width = null,
                        onClick = { onOpenDetail(item.id) },
                    )
                }
                if (pagingItems.loadState.append is LoadState.Loading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.height(24.dp))
                        }
                    }
                }
                if (pagingItems.loadState.append is LoadState.Error) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                            TextButton(onClick = pagingItems::retry) {
                                Text(stringResource(R.string.action_retry))
                            }
                        }
                    }
                }
            }
    }
}

@Composable
private fun LibrarySkeleton() {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 112.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(12) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ShimmerBox(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f),
                )
                ShimmerBox(modifier = Modifier.fillMaxWidth(0.75f).height(12.dp))
            }
        }
    }
}
