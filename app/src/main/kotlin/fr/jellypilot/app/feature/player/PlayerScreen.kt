package fr.jellypilot.app.feature.player

import android.util.TypedValue
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import fr.jellypilot.app.R
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.util.formatPlaybackTime
import fr.jellypilot.app.core.util.playbackSpeedLabel
import fr.jellypilot.app.domain.model.PlaybackMode
import fr.jellypilot.app.domain.model.PlaybackPlan
import fr.jellypilot.app.domain.model.PlaybackQuality
import kotlinx.coroutines.delay

private enum class PlayerSheet { Audio, Subtitles, Speed, Queue, Quality }

private data class PlayerQueueActions(
    val next: () -> Unit,
    val retry: () -> Unit,
)

private const val BUFFER_TIMEOUT_MS = 60_000L
private const val NEXT_EPISODE_SECONDS = 10

@Composable
private fun BufferTimeoutEffect(
    buffering: Boolean,
    onTimeout: () -> Unit,
) {
    val timeout by androidx.compose.runtime.rememberUpdatedState(onTimeout)
    LaunchedEffect(buffering) {
        if (buffering) {
            delay(BUFFER_TIMEOUT_MS)
            timeout()
        }
    }
}

private data class SeekFeedback(
    val deltaMs: Long,
    val nonce: Long = System.nanoTime(),
)

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    onPlayNext: (String, String?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pip = rememberPlayerPip(viewModel, state)
    val inPip = pip.active
    var controlsVisible by rememberSaveable { mutableStateOf(true) }
    var activeSheet by remember { mutableStateOf<PlayerSheet?>(null) }
    val qualityAction: (() -> Unit)? =
        if (viewModel.isOffline) {
            null
        } else {
            { activeSheet = PlayerSheet.Quality }
        }
    var scrubPositionMs by remember { mutableStateOf<Long?>(null) }
    var seekFeedback by remember { mutableStateOf<SeekFeedback?>(null) }
    var nextCancelled by rememberSaveable { mutableStateOf(false) }
    val nextBlocked = nextPlaybackBlocked(inPip, activeSheet != null)
    LaunchedEffect(inPip) {
        activeSheet = null
        scrubPositionMs = null
        seekFeedback = null
        controlsVisible = true
    }

    BufferTimeoutEffect(state.isBuffering, viewModel::onBufferTimeout)

    fun leave() {
        viewModel.finish()
        onBack()
    }

    BackHandler(enabled = !inPip) { leave() }

    PlayerWindowEffect()

    PlayerLifecycleEffect(viewModel)

    PlayerControlsAutoHide(state.isPlaying, controlsVisible, activeSheet != null) { controlsVisible = false }

    LaunchedEffect(state.isPlaying, state.isEnded) {
        if (!state.isPlaying) controlsVisible = true
    }

    LaunchedEffect(seekFeedback) {
        if (seekFeedback != null) {
            delay(650)
            seekFeedback = null
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(Color.Black),
    ) {
        val plan = state.plan
        if (plan != null) {
            PlayerSurface(viewModel = viewModel, inPip = inPip)
            if (!controlsVisible && !inPip) {
                PlayerTapLayer(
                    onTap = { controlsVisible = true },
                    onDoubleTap = { deltaMs ->
                        viewModel.skipBy(deltaMs)
                        seekFeedback = SeekFeedback(deltaMs)
                        controlsVisible = true
                    },
                )
            }
        }

        if (!inPip) {
            when {
                state.error != null ->
                    PlayerPlanError(
                        error = state.error!!,
                        onRetry = viewModel::retry,
                        onBack = ::leave,
                        onQuality = qualityAction,
                    )
                state.playerError != null ->
                    PlayerPlaybackError(
                        kind = state.playerError!!,
                        onRetry = viewModel::retry,
                        onBack = ::leave,
                        onQuality = qualityAction,
                    )
                else -> {
                    if (state.showLoading) {
                        Column(
                            modifier =
                                Modifier
                                    .align(Alignment.Center)
                                    .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                    .padding(horizontal = 22.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(34.dp),
                            )
                            if (state.isLoading || state.qualityChanging) {
                                Text(
                                    text =
                                        stringResource(
                                            if (state.qualityChanging) {
                                                R.string.player_quality_changing
                                            } else {
                                                R.string.player_loading
                                            },
                                        ),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = controlsVisible && plan != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        PlayerControls(
                            state = state,
                            scrubPositionMs = scrubPositionMs,
                            onScrub = { scrubPositionMs = it },
                            onScrubFinished = {
                                scrubPositionMs?.let(viewModel::seekTo)
                                scrubPositionMs = null
                            },
                            onBack = ::leave,
                            onTogglePlayPause = {
                                viewModel.togglePlayPause()
                                controlsVisible = true
                            },
                            onSkip = viewModel::skipBy,
                            onOpenSheet = { activeSheet = it },
                            onTapBackground = { controlsVisible = false },
                            queueActions =
                                PlayerQueueActions(
                                    { playNextVideo(viewModel, onPlayNext) },
                                    viewModel::retryNavigation,
                                ),
                            onPip = pip.enter,
                        )
                    }

                    AnimatedVisibility(
                        visible = seekFeedback != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        SeekFeedbackPill(deltaMs = seekFeedback?.deltaMs ?: 0L)
                    }
                }
            }
            VideoQueueErrorControls(
                state = state,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(20.dp),
                onNext = { playNextVideo(viewModel, onPlayNext) },
                onRetry = viewModel::retryNavigation,
                onOpen = { activeSheet = PlayerSheet.Queue },
            )
        }
    }

    if (shouldOfferNextPlayback(state, nextCancelled, nextBlocked)) {
        NextEpisodeDialog(
            title =
                listOfNotNull(
                    fr.jellypilot.app.core.util
                        .episodeLabel(state.nextPlaybackItem!!),
                    state.nextPlaybackItem!!.name,
                ).joinToString(" · "),
            randomPlayback = state.randomPlayback,
            onCancel = { nextCancelled = true },
            onPlay = {
                nextCancelled = true
                playNextVideo(viewModel, onPlayNext)
            },
        )
    }
    if (!inPip && activeSheet != null) {
        PlayerOptionsSheet(
            sheet = activeSheet!!,
            state = state,
            onDismiss = { activeSheet = null },
            onSelectAudio = {
                viewModel.selectAudio(it)
                activeSheet = null
                controlsVisible = true
            },
            onSelectSubtitle = {
                viewModel.selectSubtitle(it)
                activeSheet = null
                controlsVisible = true
            },
            onDisableSubtitles = {
                viewModel.disableSubtitles()
                activeSheet = null
                controlsVisible = true
            },
            onSelectSpeed = {
                viewModel.setPlaybackSpeed(it)
                activeSheet = null
                controlsVisible = true
            },
            onMoveVideo = viewModel::moveQueuedVideo,
            onRemoveVideo = viewModel::removeQueuedVideo,
            onSelectQuality = {
                viewModel.selectQuality(it)
                activeSheet = null
            },
        )
    }
    QualityErrorDialog(!inPip && state.qualityError != null, viewModel::dismissQualityError)
}

private fun playNextVideo(
    viewModel: PlayerViewModel,
    onPlayNext: (String, String?) -> Unit,
) {
    viewModel.takeNextPlaybackTarget()?.let { (id, queueId) -> onPlayNext(id, queueId) }
}

@Composable
private fun NextEpisodeDialog(
    title: String,
    randomPlayback: Boolean,
    onCancel: () -> Unit,
    onPlay: () -> Unit,
) {
    var seconds by remember { mutableStateOf(NEXT_EPISODE_SECONDS) }
    val play by androidx.compose.runtime.rememberUpdatedState(onPlay)
    LaunchedEffect(Unit) {
        while (seconds > 0) {
            delay(1_000L)
            seconds--
        }
        play()
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Text(
                stringResource(if (randomPlayback) R.string.player_next_video else R.string.player_next_episode),
            )
        },
        text = { Text(stringResource(R.string.player_next_countdown, title, seconds)) },
        confirmButton = { TextButton(onClick = onPlay) { Text(stringResource(R.string.action_play)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun PlayerSurface(
    viewModel: PlayerViewModel,
    inPip: Boolean,
) {
    AndroidView(
        factory = { context ->
            (LayoutInflater.from(context).inflate(R.layout.view_player, null, false) as PlayerView).apply {
                useController = false
                keepScreenOn = true
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                subtitleView?.setStyle(
                    CaptionStyleCompat(
                        android.graphics.Color.WHITE,
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                        android.graphics.Color.BLACK,
                        null,
                    ),
                )
                subtitleView?.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            }
        },
        update = { playerView ->
            playerView.subtitleView?.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, if (inPip) 12f else 18f)
            if (playerView.player !== viewModel.mediaPlayer) {
                playerView.player = viewModel.mediaPlayer
            }
        },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun PlayerTapLayer(
    onTap: () -> Unit,
    onDoubleTap: (Long) -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onTap() },
                        onDoubleTap = { position ->
                            val width = size.width.toFloat()
                            when {
                                position.x < width * 0.4f -> onDoubleTap(-SEEK_STEP_MS)
                                position.x > width * 0.6f -> onDoubleTap(SEEK_STEP_MS)
                                else -> onTap()
                            }
                        },
                    )
                },
    )
}

@Composable
private fun PlayerControls(
    state: PlayerUiState,
    scrubPositionMs: Long?,
    onScrub: (Long) -> Unit,
    onScrubFinished: () -> Unit,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkip: (Long) -> Unit,
    onOpenSheet: (PlayerSheet) -> Unit,
    onTapBackground: () -> Unit,
    queueActions: PlayerQueueActions,
    onPip: (() -> Unit)?,
) {
    val plan = state.plan ?: return
    val position = scrubPositionMs ?: state.positionMs
    val duration = state.durationMs.coerceAtLeast(0L)

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.2f))
                .pointerInput(Unit) {
                    detectTapGestures { onTapBackground() }
                },
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent),
                        ),
                    ),
        )
        Box(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(260.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f)),
                        ),
                    ),
        )
        PlayerTopBar(
            plan = plan,
            mode = state.mode,
            onBack = onBack,
            quality = state.quality,
            onQuality = { onOpenSheet(PlayerSheet.Quality) },
            onPip = onPip,
        )
        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            VideoQueueControls(
                state,
                queueActions.next,
                queueActions.retry,
                onOpen = { onOpenSheet(PlayerSheet.Queue) },
            )
            Slider(
                enabled = !state.qualityChanging,
                value = position.coerceIn(0L, duration.coerceAtLeast(1L)).toFloat(),
                onValueChange = { onScrub(it.toLong()) },
                onValueChangeFinished = onScrubFinished,
                valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                colors =
                    SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                    ),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                PlayerTimeText(text = formatPlaybackTime(position))
                PlayerTimeText(text = playlistRemaining(position, duration))
            }
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerToolButton(
                    icon = Icons.Rounded.Audiotrack,
                    contentDescription = stringResource(R.string.player_audio),
                    onClick = { onOpenSheet(PlayerSheet.Audio) },
                )
                PlayerToolButton(
                    icon = Icons.Rounded.Replay10,
                    contentDescription = stringResource(R.string.player_rewind),
                    onClick = { onSkip(-SEEK_STEP_MS) },
                )
                FilledIconButton(
                    enabled = !state.qualityChanging,
                    onClick = onTogglePlayPause,
                    modifier = Modifier.size(64.dp),
                    colors =
                        androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black,
                        ),
                ) {
                    Icon(
                        imageVector =
                            when {
                                state.isEnded -> Icons.Rounded.Replay
                                state.isPlaying -> Icons.Rounded.Pause
                                else -> Icons.Rounded.PlayArrow
                            },
                        contentDescription =
                            stringResource(
                                when {
                                    state.isEnded -> R.string.player_replay
                                    state.isPlaying -> R.string.player_pause
                                    else -> R.string.player_play
                                },
                            ),
                        modifier = Modifier.size(34.dp),
                    )
                }
                PlayerToolButton(
                    icon = Icons.Rounded.Forward10,
                    contentDescription = stringResource(R.string.player_forward),
                    onClick = { onSkip(SEEK_STEP_MS) },
                )
                PlayerToolButton(
                    icon = Icons.Rounded.Subtitles,
                    contentDescription = stringResource(R.string.player_subtitles),
                    onClick = { onOpenSheet(PlayerSheet.Subtitles) },
                )
                TextButton(onClick = { onOpenSheet(PlayerSheet.Speed) }) {
                    Text(
                        text = playbackSpeedLabel(state.playbackSpeed),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerTopBar(
    plan: PlaybackPlan,
    mode: PlaybackMode?,
    onBack: () -> Unit,
    quality: PlaybackQuality,
    onQuality: () -> Unit,
    onPip: (() -> Unit)?,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier =
                Modifier
                    .size(48.dp)
                    .background(Color.Black.copy(alpha = 0.4f), CircleShape),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                tint = Color.White,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = plan.title,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val episode =
                if (plan.seasonNumber != null && plan.episodeNumber != null) {
                    stringResource(
                        R.string.detail_episode_number,
                        plan.seasonNumber,
                        plan.episodeNumber,
                    )
                } else {
                    null
                }
            val subtitle = listOfNotNull(plan.seriesName, episode).joinToString("  ·  ")
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        onPip?.let { action ->
            IconButton(onClick = action, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.PictureInPictureAlt, stringResource(R.string.player_pip), tint = Color.White)
            }
        }
        if (mode != null) {
            Surface(
                onClick = onQuality,
                enabled = plan.offlineDownloadId == null,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.42f),
                contentColor = Color.White,
            ) {
                Row(
                    Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Rounded.HighQuality,
                        contentDescription = stringResource(R.string.player_quality),
                        modifier = Modifier.size(24.dp),
                    )
                    Column {
                        Text(
                            stringResource(
                                if (plan.offlineDownloadId !=
                                    null
                                ) {
                                    R.string.download_offline_short
                                } else {
                                    qualityShortLabel(quality)
                                },
                            ),
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            stringResource(
                                if (mode ==
                                    PlaybackMode.Transcode
                                ) {
                                    R.string.player_mode_transcode
                                } else {
                                    R.string.player_mode_direct
                                },
                            ),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
        )
    }
}

@Composable
private fun PlayerTimeText(text: String) {
    Text(
        text = text,
        color = Color.White.copy(alpha = 0.82f),
        style = MaterialTheme.typography.labelSmall,
    )
}

private fun playlistRemaining(
    positionMs: Long,
    durationMs: Long,
): String {
    val remaining = (durationMs - positionMs).coerceAtLeast(0L)
    return "-${formatPlaybackTime(remaining)}"
}

@Composable
private fun SeekFeedbackPill(deltaMs: Long) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color.Black.copy(alpha = 0.62f),
        contentColor = Color.White,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (deltaMs < 0) Icons.Rounded.Replay10 else Icons.Rounded.Forward10,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text =
                    stringResource(
                        R.string.player_seek_seconds,
                        kotlin.math.abs(deltaMs) / 1_000L,
                    ),
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerOptionsSheet(
    sheet: PlayerSheet,
    state: PlayerUiState,
    onDismiss: () -> Unit,
    onSelectAudio: (PlayerAudioOption) -> Unit,
    onSelectSubtitle: (PlayerSubtitleOption) -> Unit,
    onDisableSubtitles: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onMoveVideo: (String, Int) -> Unit,
    onRemoveVideo: (String) -> Unit,
    onSelectQuality: (PlaybackQuality) -> Unit,
) {
    if (sheet == PlayerSheet.Quality) {
        VideoQualitySheet(state.quality, state.qualityChanging, onDismiss, onSelectQuality)
        return
    }
    if (sheet == PlayerSheet.Queue) {
        VideoQueueSheet(state, onDismiss, onMoveVideo, onRemoveVideo)
        return
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
        ) {
            Text(
                text =
                    stringResource(
                        when (sheet) {
                            PlayerSheet.Audio -> R.string.player_audio_title
                            PlayerSheet.Subtitles -> R.string.player_subtitles_title
                            PlayerSheet.Speed -> R.string.player_speed_title
                            PlayerSheet.Queue -> R.string.video_queue_title
                            PlayerSheet.Quality -> R.string.player_quality
                        },
                    ),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
            )
            when (sheet) {
                PlayerSheet.Audio ->
                    if (state.audioTracks.isEmpty()) {
                        SheetEmptyText()
                    } else {
                        state.audioTracks.forEach { option ->
                            OptionRow(
                                label = option.label,
                                detail = option.language?.uppercase(),
                                selected = option.isSelected,
                                onClick = { onSelectAudio(option) },
                            )
                        }
                    }
                PlayerSheet.Subtitles -> {
                    OptionRow(
                        label = stringResource(R.string.player_subtitles_off),
                        detail = null,
                        selected = state.selectedSubtitleId == null,
                        onClick = onDisableSubtitles,
                    )
                    if (state.subtitleTracks.isEmpty()) {
                        SheetEmptyText()
                    } else {
                        state.subtitleTracks.forEach { option ->
                            OptionRow(
                                label = option.label,
                                detail = option.language?.uppercase(),
                                selected = option.isSelected,
                                onClick = { onSelectSubtitle(option) },
                            )
                        }
                    }
                }
                PlayerSheet.Speed ->
                    SPEED_OPTIONS.forEach { speed ->
                        OptionRow(
                            label = playbackSpeedLabel(speed),
                            detail = null,
                            selected = state.playbackSpeed == speed,
                            onClick = { onSelectSpeed(speed) },
                        )
                    }
                PlayerSheet.Queue -> Unit
                PlayerSheet.Quality -> Unit
            }
        }
    }
}

@Composable
private fun SheetEmptyText() {
    Text(
        text = stringResource(R.string.player_track_none),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
    )
}

@Composable
private fun OptionRow(
    label: String,
    detail: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = stringResource(R.string.player_selected),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun PlayerPlanError(
    error: AppError,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onQuality: (() -> Unit)?,
) {
    PlayerErrorScaffold(
        title =
            stringResource(
                when (error) {
                    AppError.Network -> R.string.error_network_title
                    AppError.Unauthorized -> R.string.error_unauthorized_title
                    AppError.NotFound -> R.string.error_not_found_title
                    else -> R.string.error_unknown_title
                },
            ),
        body =
            stringResource(
                when (error) {
                    AppError.Network -> R.string.player_error_network
                    AppError.Unauthorized -> R.string.error_unauthorized_body
                    AppError.NotFound -> R.string.error_not_found_body
                    else -> R.string.player_error_unknown
                },
            ),
        onRetry = onRetry,
        onBack = onBack,
        onQuality = onQuality,
    )
}

@Composable
private fun PlayerPlaybackError(
    kind: PlayerErrorKind,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onQuality: (() -> Unit)?,
) {
    PlayerErrorScaffold(
        title = stringResource(R.string.player_error_title),
        body =
            stringResource(
                when (kind) {
                    PlayerErrorKind.Network -> R.string.player_error_network
                    PlayerErrorKind.Server -> R.string.player_error_server
                    PlayerErrorKind.Codec -> R.string.player_error_codec
                    PlayerErrorKind.Unknown -> R.string.player_error_unknown
                },
            ),
        onRetry = onRetry,
        onBack = onBack,
        onQuality = onQuality,
    )
}

@Composable
private fun PlayerErrorScaffold(
    title: String,
    body: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onQuality: (() -> Unit)? = null,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.88f))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(44.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            color = Color.White,
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            color = Color.White.copy(alpha = 0.72f),
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onRetry) {
            Text(stringResource(R.string.action_retry))
        }
        TextButton(onClick = onBack) {
            Text(
                text = stringResource(R.string.cd_back),
                color = Color.White,
            )
        }
        onQuality?.let { action ->
            TextButton(onClick = action, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.player_quality), color = Color.White)
            }
        }
    }
}

private const val SEEK_STEP_MS = 10_000L
private val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
