package fr.jellypilot.app.feature.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import fr.jellypilot.app.R
import fr.jellypilot.app.core.designsystem.component.ErrorState
import fr.jellypilot.app.core.designsystem.component.PosterCard
import fr.jellypilot.app.core.designsystem.component.SectionHeader
import fr.jellypilot.app.core.designsystem.component.ShimmerBox
import fr.jellypilot.app.core.util.episodeLabel
import fr.jellypilot.app.core.util.mediaKindLabel
import fr.jellypilot.app.core.util.mediaMetaLine
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaPerson

private enum class DetailAction { Favorite, Played, Random }

@Composable
fun DetailScreen(
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onPlay: (String) -> Unit,
    onPlayMusic: (String) -> Unit,
    onPlayRandom: (fr.jellypilot.app.domain.model.RandomPlaybackSelection) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(state.randomItem) {
        state.randomItem?.let {
            viewModel.consumeRandom()
            state.item?.let { parent ->
                onPlayRandom(
                    fr.jellypilot.app.domain.model
                        .RandomPlaybackSelection(it, parent.id),
                )
            }
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding),
        ) {
            val item = state.item
            when {
                item == null && state.isLoading -> DetailSkeleton()
                item == null && state.error != null ->
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .statusBarsPadding(),
                    ) {
                        BackButton(onBack = onBack, modifier = Modifier.padding(8.dp))
                        ErrorState(error = state.error!!, onRetry = viewModel::retry)
                    }
                item == null ->
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                else ->
                    DetailContent(
                        item = item,
                        similar = state.similar,
                        onBack = onBack,
                        onOpenDetail = onOpenDetail,
                        onPlay = {
                            if (item.kind == fr.jellypilot.app.domain.model.MediaKind.Audio ||
                                item.kind == fr.jellypilot.app.domain.model.MediaKind.Album
                            ) {
                                onPlayMusic(item.id)
                            } else {
                                onPlay(item.id)
                            }
                        },
                        childrenState = state,
                        onRetryChildren = viewModel::loadChildren,
                        onPlayEpisode = onPlay,
                        onPlayMusic = onPlayMusic,
                        onToggleUserData = { action ->
                            when (action) {
                                DetailAction.Favorite -> viewModel.toggleFavorite()
                                DetailAction.Played -> viewModel.togglePlayed()
                                DetailAction.Random -> viewModel.playRandom()
                            }
                        },
                    )
            }
        }
    }
}

@Composable
@Suppress("CyclomaticComplexMethod")
private fun DetailContent(
    item: MediaItem,
    similar: List<MediaItem>,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onPlay: () -> Unit,
    childrenState: DetailUiState,
    onRetryChildren: () -> Unit,
    onPlayEpisode: (String) -> Unit,
    onPlayMusic: (String) -> Unit,
    onToggleUserData: (DetailAction) -> Unit,
) {
    var overviewExpanded by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier =
            Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        item(key = "header") {
            DetailHeader(item = item, onBack = onBack)
        }
        if (item.isPlayable ||
            item.kind == fr.jellypilot.app.domain.model.MediaKind.Audio ||
            item.kind == fr.jellypilot.app.domain.model.MediaKind.Album
        ) {
            item(key = "actions") {
                Button(
                    onClick = onPlay,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(top = 18.dp)
                            .height(52.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text =
                            stringResource(
                                if ((item.progress ?: 0f) > 0f) R.string.action_resume else R.string.action_play,
                            ),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }
        }
        if (item.kind == fr.jellypilot.app.domain.model.MediaKind.Series ||
            item.kind == fr.jellypilot.app.domain.model.MediaKind.Season ||
            item.kind == fr.jellypilot.app.domain.model.MediaKind.Album
        ) {
            item(key = "children") {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title =
                            stringResource(
                                if (item.kind ==
                                    fr.jellypilot.app.domain.model.MediaKind.Series
                                ) {
                                    R.string.series_seasons
                                } else {
                                    if (item.kind ==
                                        fr.jellypilot.app.domain.model.MediaKind.Album
                                    ) {
                                        R.string.music_tracks
                                    } else {
                                        R.string.series_episodes
                                    }
                                },
                            ),
                    )
                    TextButton(
                        onClick = { onToggleUserData(DetailAction.Random) },
                        enabled = !childrenState.randomLoading,
                    ) {
                        Text(
                            stringResource(
                                if (childrenState.randomLoading) R.string.random_loading else R.string.random_play,
                            ),
                        )
                    }
                    if (childrenState.actionError !=
                        null
                    ) {
                        Text(stringResource(R.string.random_error), color = MaterialTheme.colorScheme.error)
                    }
                    if (childrenState.childrenLoading) CircularProgressIndicator()
                    if (childrenState.childrenError !=
                        null
                    ) {
                        ErrorState(error = childrenState.childrenError, onRetry = onRetryChildren)
                    }
                    if (!childrenState.childrenLoading &&
                        childrenState.childrenError == null &&
                        childrenState.children.isEmpty()
                    ) {
                        Text(stringResource(R.string.series_empty))
                    }
                }
            }
            items(childrenState.children, key = { "child-${it.id}" }) { child ->
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                    TextButton(onClick = { onOpenDetail(child.id) }) {
                        Text(listOfNotNull(child.indexNumber?.toString(), child.name).joinToString(" · "))
                    }
                    if (child.isPlayable || child.kind == fr.jellypilot.app.domain.model.MediaKind.Audio) {
                        Text(child.overview.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Button(onClick = {
                            if (child.kind ==
                                fr.jellypilot.app.domain.model.MediaKind.Audio
                            ) {
                                onPlayMusic(child.id)
                            } else {
                                onPlayEpisode(child.id)
                            }
                        }) {
                            Text(
                                stringResource(
                                    if ((child.progress ?: 0f) >
                                        0f
                                    ) {
                                        R.string.action_resume
                                    } else {
                                        R.string.action_play
                                    },
                                ),
                            )
                        }
                    }
                }
            }
        }
        item(key = "user-actions") {
            Column(Modifier.padding(horizontal = 20.dp)) {
                TextButton(onClick = { onToggleUserData(DetailAction.Favorite) }, enabled = !childrenState.updating) {
                    Text(
                        stringResource(
                            if (item.favorite) R.string.detail_remove_favorite else R.string.detail_add_favorite,
                        ),
                    )
                }
                if (item.isPlayable) {
                    TextButton(onClick = { onToggleUserData(DetailAction.Played) }, enabled = !childrenState.updating) {
                        Text(
                            stringResource(
                                if (item.played) R.string.detail_mark_unplayed else R.string.detail_mark_played,
                            ),
                        )
                    }
                }
                if (childrenState.actionError !=
                    null
                ) {
                    Text(stringResource(R.string.detail_action_error), color = MaterialTheme.colorScheme.error)
                }
            }
        }
        item(key = "genres") {
            if (item.genres.isNotEmpty()) {
                Text(
                    text = item.genres.joinToString("  ·  "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                )
            }
        }
        item(key = "overview") {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                SectionHeader(
                    title = stringResource(R.string.detail_overview),
                    modifier = Modifier.padding(horizontal = 0.dp),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = item.overview ?: stringResource(R.string.detail_no_overview),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (overviewExpanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!item.overview.isNullOrBlank() && item.overview.length > 180) {
                    TextButton(
                        onClick = { overviewExpanded = !overviewExpanded },
                        contentPadding = PaddingValues(horizontal = 0.dp),
                    ) {
                        Text(
                            stringResource(if (overviewExpanded) R.string.action_less else R.string.action_more),
                        )
                    }
                }
            }
        }
        val cast = item.people.filter { it.role != null || it.imageUrl != null }.take(12)
        if (cast.isNotEmpty()) {
            item(key = "cast") {
                CastRow(cast)
            }
        }
        if (similar.isNotEmpty()) {
            item(key = "similar") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(title = stringResource(R.string.detail_similar))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(similar, key = { it.id }) { similarItem ->
                            PosterCard(
                                title = similarItem.name,
                                imageUrl = similarItem.posterUrl,
                                subtitle = similarItem.year?.toString(),
                                onClick = { onOpenDetail(similarItem.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailHeader(
    item: MediaItem,
    onBack: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(430.dp),
    ) {
        AsyncImage(
            model = item.backdropUrl,
            contentDescription = stringResource(R.string.cd_backdrop, item.name),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.45f),
                            0.45f to Color.Black.copy(alpha = 0.12f),
                            0.75f to Color.Black.copy(alpha = 0.65f),
                            1f to MaterialTheme.colorScheme.background,
                        ),
                    ),
        )
        BackButton(
            onBack = onBack,
            modifier =
                Modifier
                    .statusBarsPadding()
                    .padding(8.dp),
        )
        Row(
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .width(112.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                AsyncImage(
                    model = item.posterUrl,
                    contentDescription = stringResource(R.string.cd_poster, item.name),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (item.posterUrl.isNullOrBlank()) {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier =
                            Modifier
                                .align(Alignment.Center)
                                .size(32.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mediaKindLabel(item.kind),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                val episode = episodeLabel(item)
                if (episode != null) {
                    Text(
                        text = listOfNotNull(item.seriesName, episode).joinToString("  ·  "),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.75f),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = mediaMetaLine(item),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f),
                )
                if (item.studios.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = item.studios.take(2).joinToString("  ·  "),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun BackButton(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onBack,
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.45f),
        contentColor = Color.White,
        modifier = modifier.size(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
            )
        }
    }
}

@Composable
private fun CastRow(people: List<MediaPerson>) {
    Column(
        modifier = Modifier.padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionHeader(title = stringResource(R.string.detail_cast))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(people, key = { it.id }) { person ->
                Column(
                    modifier = Modifier.width(76.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = person.imageUrl,
                            contentDescription = stringResource(R.string.cd_avatar_of, person.name),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (person.imageUrl.isNullOrBlank()) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = person.name,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 2,
                        minLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    person.role?.let { role ->
                        Text(
                            text = role,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSkeleton() {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding(),
    ) {
        ShimmerBox(modifier = Modifier.fillMaxWidth().height(380.dp), shape = RoundedCornerShape(0.dp))
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ShimmerBox(modifier = Modifier.fillMaxWidth(0.65f).height(28.dp))
            ShimmerBox(modifier = Modifier.fillMaxWidth(0.4f).height(16.dp))
            ShimmerBox(modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(12.dp))
            ShimmerBox(modifier = Modifier.fillMaxWidth().height(90.dp))
        }
    }
}
