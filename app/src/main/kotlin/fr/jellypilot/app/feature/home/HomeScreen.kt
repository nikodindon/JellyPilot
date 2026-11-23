package fr.jellypilot.app.feature.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.jellypilot.app.R
import fr.jellypilot.app.core.designsystem.component.EmptyState
import fr.jellypilot.app.core.designsystem.component.ErrorState
import fr.jellypilot.app.core.designsystem.component.HeroBanner
import fr.jellypilot.app.core.designsystem.component.HomeSkeleton
import fr.jellypilot.app.core.designsystem.component.PosterCard
import fr.jellypilot.app.core.designsystem.component.SectionHeader
import fr.jellypilot.app.core.designsystem.component.WideCard
import fr.jellypilot.app.core.util.episodeLabel
import fr.jellypilot.app.core.util.mediaKindLabel
import fr.jellypilot.app.core.util.mediaMetaLine
import fr.jellypilot.app.domain.model.MediaItem
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenDetail: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val soonMessage = stringResource(R.string.detail_play_soon)
    val errorMessage = stringResource(R.string.home_error_body)
    val greetingHidden by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 120
        }
    }
    val greetingAlpha by animateFloatAsState(
        targetValue = if (greetingHidden) 0f else 1f,
        label = "homeGreetingAlpha",
    )

    LaunchedEffect(state.error, state.data) {
        if (state.error != null && state.data != null) {
            snackbarHostState.showSnackbar(errorMessage)
            viewModel.clearError()
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
    ) {
        val data = state.data
        when {
            state.isLoading && data == null -> HomeSkeleton()
            state.error != null && data == null -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(96.dp))
                    ErrorState(error = state.error!!, onRetry = viewModel::retry)
                }
            }
            data == null || data.isEmpty -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(96.dp))
                    EmptyState(
                        icon = Icons.Rounded.Explore,
                        title = stringResource(R.string.home_empty_title),
                        message = stringResource(R.string.home_empty_body),
                    )
                }
            }
            else -> {
                PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                    ) {
                        val hero = data.hero
                        if (hero != null) {
                            item(key = "hero-${hero.id}") {
                                HeroBanner(
                                    title = hero.name,
                                    metadata =
                                        buildString {
                                            append(mediaKindLabel(hero.kind))
                                            val meta = mediaMetaLine(hero)
                                            if (meta.isNotBlank()) append("  ·  ").append(meta)
                                        },
                                    imageUrl = hero.backdropUrl,
                                    primaryActionLabel =
                                        stringResource(
                                            if ((hero.progress ?: 0f) >
                                                0f
                                            ) {
                                                R.string.action_resume
                                            } else {
                                                R.string.action_play
                                            },
                                        ),
                                    onPrimaryAction = {
                                        scope.launch { snackbarHostState.showSnackbar(soonMessage) }
                                    },
                                    badge = mediaKindLabel(hero.kind),
                                    progress = hero.progress,
                                    imageContentDescription = stringResource(R.string.cd_backdrop, hero.name),
                                    parallaxFraction = {
                                        if (listState.firstVisibleItemIndex == 0) {
                                            listState.firstVisibleItemScrollOffset / 600f
                                        } else {
                                            1f
                                        }
                                    },
                                )
                            }
                        }
                        if (data.resume.isNotEmpty()) {
                            item(key = "resume") {
                                MediaRow(
                                    title = stringResource(R.string.home_resume),
                                    items = data.resume,
                                    wide = true,
                                    onOpenDetail = onOpenDetail,
                                )
                            }
                        }
                        if (data.nextUp.isNotEmpty()) {
                            item(key = "nextup") {
                                MediaRow(
                                    title = stringResource(R.string.home_next_up),
                                    items = data.nextUp,
                                    wide = true,
                                    onOpenDetail = onOpenDetail,
                                )
                            }
                        }
                        if (data.latest.isNotEmpty()) {
                            item(key = "latest") {
                                MediaRow(
                                    title = stringResource(R.string.home_latest),
                                    items = data.latest,
                                    wide = false,
                                    onOpenDetail = onOpenDetail,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (greetingAlpha > 0.01f) {
            HomeGreeting(
                userName = state.userName,
                serverName = state.serverName,
                showAvatar = data?.hero != null,
                modifier = Modifier.alpha(greetingAlpha),
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun HomeGreeting(
    userName: String,
    serverName: String,
    showAvatar: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.45f),
                        1f to Color.Transparent,
                    ),
                ).statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text =
                    if (userName.isBlank()) {
                        stringResource(R.string.home_hello)
                    } else {
                        stringResource(R.string.home_hello_name, userName)
                    },
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (serverName.isNotBlank() && showAvatar) {
                Text(
                    text = serverName,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.65f),
                    maxLines = 1,
                )
            }
        }
        if (showAvatar) {
            Box(
                modifier =
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = userName.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun MediaRow(
    title: String,
    items: List<MediaItem>,
    wide: Boolean,
    onOpenDetail: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(title = title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { it.id }) { item ->
                val subtitle =
                    listOfNotNull(
                        item.seriesName?.takeIf { item.kind == fr.jellypilot.app.domain.model.MediaKind.Episode },
                        episodeLabel(item),
                    ).joinToString(" · ").ifBlank { null }
                if (wide) {
                    WideCard(
                        title = item.name,
                        imageUrl = item.backdropUrl ?: item.posterUrl,
                        subtitle = subtitle,
                        progress = item.progress,
                        onClick = { onOpenDetail(item.id) },
                    )
                } else {
                    PosterCard(
                        title = item.name,
                        imageUrl = item.posterUrl,
                        subtitle = item.year?.toString(),
                        onClick = { onOpenDetail(item.id) },
                    )
                }
            }
        }
    }
}
