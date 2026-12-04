package fr.jellypilot.app.feature.player

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.jellypilot.app.BuildConfig
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.network.ImageUrls
import fr.jellypilot.app.core.playback.ExternalSubtitleRenderersFactory
import fr.jellypilot.app.core.playback.PlaybackMath
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.data.repository.PlaybackReporter
import fr.jellypilot.app.data.repository.PlaybackRepository
import fr.jellypilot.app.domain.model.PlaybackMode
import fr.jellypilot.app.domain.model.PlaybackPlan
import fr.jellypilot.app.domain.model.PlaybackQuality
import fr.jellypilot.app.domain.model.PlaybackRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import fr.jellypilot.app.domain.model.MediaItem as DomainMediaItem

@Immutable
data class PlayerAudioOption(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val streamIndex: Int?,
    val label: String,
    val language: String?,
    val isSelected: Boolean,
)

@Immutable
data class PlayerSubtitleOption(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val streamIndex: Int?,
    val label: String,
    val language: String?,
    val isSelected: Boolean,
)

enum class PlayerErrorKind { Network, Server, Codec, Unknown }

@Immutable
data class PlayerUiState(
    val isLoading: Boolean = true,
    val error: AppError? = null,
    val plan: PlaybackPlan? = null,
    val mode: PlaybackMode? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isEnded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val audioTracks: List<PlayerAudioOption> = emptyList(),
    val subtitleTracks: List<PlayerSubtitleOption> = emptyList(),
    val selectedSubtitleId: String? = null,
    val playbackSpeed: Float = 1f,
    val playerError: PlayerErrorKind? = null,
    val nextEpisode: fr.jellypilot.app.domain.model.MediaItem? = null,
    val nextEpisodeLoading: Boolean = false,
    val nextEpisodeError: Boolean = false,
    val randomPlayback: Boolean = false,
    val queueId: String? = null,
    val queueLoading: Boolean = false,
    val queueError: AppError? = null,
    val queuePosition: Int = 0,
    val queueSize: Int = 0,
    val nextVideo: fr.jellypilot.app.domain.model.MediaItem? = null,
    val queueEntries: List<DomainMediaItem> = emptyList(),
    val queueEditing: Boolean = false,
    val queueEditError: Boolean = false,
    val quality: PlaybackQuality = PlaybackQuality.Original,
    val qualityChanging: Boolean = false,
    val qualityError: AppError? = null,
) {
    val nextPlaybackItem: DomainMediaItem? get() = if (randomPlayback) nextVideo else nextEpisode
    val canPlayNext: Boolean get() = isEnded && nextPlaybackItem != null && !queueEditing
    val showLoading: Boolean get() = isLoading || isBuffering || qualityChanging
}

@androidx.annotation.OptIn(UnstableApi::class)
@Suppress("TooManyFunctions")
@HiltViewModel
class PlayerViewModel
    @Inject
    constructor(
        private val savedStateHandle: SavedStateHandle,
        @ApplicationContext private val context: Context,
        private val playbackRepository: PlaybackRepository,
        private val items: fr.jellypilot.app.data.repository.ItemRepository,
        private val reporter: PlaybackReporter,
        private val sessionManager: SessionManager,
        private val settings: fr.jellypilot.app.core.datastore.SettingsDataStore,
        private val downloads: fr.jellypilot.app.feature.downloads.DownloadRepository,
        private val episodeResolver: fr.jellypilot.app.core.playback.NextEpisodeResolver,
    ) : ViewModel() {
        private val itemId: String = requireNotNull(savedStateHandle.get<String>("itemId"))
        val isOffline: Boolean = savedStateHandle.get<String>("offlineDownloadId") != null
        private val randomParentId: String? = savedStateHandle.get<String>("randomParentId")
        private val authHeaders: Map<String, String> =
            sessionManager.current()?.let { session ->
                mapOf(
                    "Authorization" to
                        ImageUrls.authHeader(session.token, session.deviceId, session.deviceName),
                )
            } ?: emptyMap()
        private val httpDataSourceFactory =
            DefaultHttpDataSource
                .Factory()
                .setDefaultRequestProperties(authHeaders)
                .setUserAgent("JellyPilot/${BuildConfig.VERSION_NAME}")
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(30_000)
                .setAllowCrossProtocolRedirects(true)
        private val dataSourceFactory =
            androidx.media3.datasource.DefaultDataSource.Factory(
                context,
                httpDataSourceFactory,
            )
        private val player =
            ExoPlayer
                .Builder(context)
                .setRenderersFactory(ExternalSubtitleRenderersFactory(context))
                .build()
        private val released = AtomicBoolean(false)
        private var ticker: Job? = null
        private var activeMode: PlaybackMode? = null
        private var startedReporting = false
        private var fallbackAttempted = false
        private var watchedReported = false
        private var lastProgressReportAt = 0L
        private var hostStopped = false

        private var pendingTrackChoices: PlayerTrackChoices? = null

        private val _state = MutableStateFlow(PlayerUiState(randomPlayback = randomParentId != null))
        val state: StateFlow<PlayerUiState> = _state.asStateFlow()
        val mediaPlayer: Player get() = player
        private val videoQueue =
            PlayerQueueController(
                viewModelScope,
                savedStateHandle,
                settings,
                items,
                sessionManager,
                state = { _state.value },
                update = { transform -> setState(transform) },
                released = { released.get() },
            )

        fun retry() {
            val current = _state.value
            val plan = current.plan
            if (plan == null) {
                loadPlan()
                return
            }
            fallbackAttempted = false
            watchedReported = false
            setState {
                it.copy(
                    playerError = null,
                    isLoading = true,
                    isEnded = false,
                )
            }
            prepare(
                plan = plan,
                mode = plan.startMode,
                positionMs = if (current.isEnded) 0L else player.currentPosition,
            )
        }

        fun togglePlayPause() {
            if (_state.value.qualityChanging) return
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
                player.play()
                return
            }
            if (player.isPlaying) player.pause() else player.play()
        }

        fun seekTo(positionMs: Long) {
            if (_state.value.qualityChanging) return
            player.seekTo(positionMs.coerceIn(0L, durationMs()))
            reportProgress(isPaused = !player.isPlaying)
        }

        fun skipBy(deltaMs: Long) {
            seekTo((player.currentPosition + deltaMs).coerceAtLeast(0L))
        }

        fun selectAudio(option: PlayerAudioOption) {
            val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
            player.trackSelectionParameters =
                player.trackSelectionParameters
                    .buildUpon()
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
                    .build()
        }

        fun selectSubtitle(option: PlayerSubtitleOption) {
            val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
            player.trackSelectionParameters =
                player.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
                    .build()
        }

        fun disableSubtitles() {
            player.trackSelectionParameters =
                player.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .build()
        }

        fun setPlaybackSpeed(speed: Float) {
            player.setPlaybackSpeed(speed)
            setState { it.copy(playbackSpeed = speed) }
        }

        fun dismissQualityError() {
            setState { it.copy(qualityError = null) }
        }

        fun selectQuality(quality: PlaybackQuality) {
            if (_state.value.plan?.offlineDownloadId != null) return
            val current = _state.value
            if (released.get() || current.qualityChanging || current.quality == quality) return
            val previousPlan = current.plan
            val position = player.currentPosition.coerceAtLeast(0L)
            val resume = previousPlan == null || player.playWhenReady
            val choices =
                previousPlan?.let {
                    PlayerTrackChoices(
                        selectedAudioStreamIndex(),
                        selectedSubtitleStreamIndex(),
                    )
                }
            setState { it.copy(qualityChanging = true, qualityError = null) }
            player.pause()
            viewModelScope.launch {
                val request =
                    PlaybackRequest(
                        quality = quality,
                        positionMs =
                            if (previousPlan !=
                                null
                            ) {
                                position
                            } else {
                                null
                            },
                        audioStreamIndex = choices?.audio,
                        subtitleStreamIndex =
                            choices?.let {
                                it.subtitle ?: -1
                            },
                        mediaSourceId = previousPlan?.mediaSourceId,
                    )
                val result = playbackRepository.prepare(itemId, request)
                if (released.get()) return@launch
                when (result) {
                    is AppResult.Success -> {
                        if (previousPlan != null && startedReporting) reporter.stop(previousPlan, position)
                        pendingTrackChoices = choices
                        player.trackSelectionParameters =
                            player.trackSelectionParameters
                                .buildUpon()
                                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                .setTrackTypeDisabled(
                                    C.TRACK_TYPE_TEXT,
                                    choices != null && choices.subtitle == null,
                                ).build()
                        savedStateHandle["playbackQuality"] = quality.name
                        setState { it.copy(plan = result.data, quality = quality, error = null) }
                        prepare(result.data, result.data.startMode, result.data.startPositionMs, playWhenReady = resume)
                    }
                    is AppResult.Failure -> {
                        setState { it.copy(qualityChanging = false, qualityError = result.error) }
                        if (resume && !hostStopped) player.play()
                    }
                }
            }
        }

        /** Pause when the host activity leaves the foreground; no background playback in v0.2. */
        fun onHostStop() {
            hostStopped = true
            if (player.playWhenReady) {
                player.pause()
                reportProgress(isPaused = true)
            }
        }

        fun onHostStart() {
            hostStopped = false
        }

        /** Called by the back affordances before navigating away. */
        fun finish() {
            stopAndRelease()
        }

        fun takeNextPlaybackTarget(): Pair<String, String?>? {
            if (released.get() || _state.value.queueEditing) return null
            val current = _state.value
            val next = current.nextPlaybackItem ?: return null
            finish()
            return next.id to current.queueId
        }

        fun onBufferTimeout() {
            if (released.get() || !_state.value.isBuffering) return
            player.playWhenReady = false
            player.stop()
            setState {
                it.copy(
                    isLoading = false,
                    isBuffering = false,
                    qualityChanging = false,
                    playerError = PlayerErrorKind.Network,
                )
            }
        }

        private fun loadPlan() {
            setState { it.copy(isLoading = true, error = null) }
            viewModelScope.launch {
                val quality =
                    savedStateHandle.get<String>("playbackQuality")?.let(PlaybackQuality::fromStored)
                        ?: settings.current().videoQuality
                setState { it.copy(quality = quality) }
                when (
                    val result =
                        playbackRepository.prepare(
                            itemId,
                            PlaybackRequest(
                                quality = quality,
                                offlineDownloadId = savedStateHandle.get<String>("offlineDownloadId"),
                            ),
                        )
                ) {
                    is AppResult.Success -> {
                        val plan = result.data
                        setState {
                            it.copy(
                                plan = plan,
                                durationMs = plan.durationMs,
                                positionMs = plan.startPositionMs,
                            )
                        }
                        prepare(plan, plan.startMode, plan.startPositionMs)
                        if (randomParentId == null &&
                            plan.offlineDownloadId == null &&
                            plan.episodeNumber != null
                        ) {
                            loadNextEpisode()
                        }
                    }
                    is AppResult.Failure ->
                        setState {
                            it.copy(
                                isLoading = false,
                                error = result.error,
                            )
                        }
                }
            }
        }

        private fun prepare(
            plan: PlaybackPlan,
            mode: PlaybackMode,
            positionMs: Long,
            playWhenReady: Boolean = true,
        ) {
            val url = if (mode == PlaybackMode.Transcode) plan.transcodeUrl else plan.directUrl
            if (url == null) {
                setState {
                    it.copy(
                        isLoading = false,
                        qualityChanging = false,
                        playerError = PlayerErrorKind.Unknown,
                    )
                }
                return
            }
            activeMode = mode
            startedReporting = false
            setState {
                it.copy(
                    isLoading = true,
                    isBuffering = true,
                    isEnded = false,
                    mode = mode,
                    positionMs = positionMs,
                    playerError = null,
                )
            }
            val source =
                runCatching { PlayerMediaSources.build(plan, mode, url, dataSourceFactory) }
                    .getOrElse {
                        setState {
                            it.copy(
                                isLoading = false,
                                qualityChanging = false,
                                playerError = PlayerErrorKind.Unknown,
                            )
                        }
                        return
                    }
            player.setMediaSource(source, positionMs.coerceAtLeast(0L))
            player.prepare()
            player.playWhenReady = playWhenReady && !hostStopped
        }

        fun loadVideoQueue() = videoQueue.load()

        fun retryNavigation() {
            if (_state.value.randomPlayback) loadVideoQueue() else loadNextEpisode()
        }

        fun removeQueuedVideo(id: String) = videoQueue.remove(id)

        fun moveQueuedVideo(
            id: String,
            delta: Int,
        ) = videoQueue.move(id, delta)

        fun loadNextEpisode() {
            if (_state.value.nextEpisodeLoading || released.get()) return
            setState { it.copy(nextEpisodeLoading = true, nextEpisodeError = false) }
            viewModelScope.launch {
                when (val next = episodeResolver.next(itemId)) {
                    is AppResult.Success -> setState { it.copy(nextEpisode = next.data, nextEpisodeLoading = false) }
                    is AppResult.Failure -> setState { it.copy(nextEpisodeLoading = false, nextEpisodeError = true) }
                }
            }
        }

        private fun startTicker() {
            ticker =
                viewModelScope.launch {
                    while (isActive) {
                        updateProgress()
                        delay(TICK_MS)
                    }
                }
        }

        private fun updateProgress() {
            if (released.get()) return
            val plan = _state.value.plan ?: return
            val duration = durationMs()
            val position = player.currentPosition.coerceAtLeast(0L)
            val buffered = player.bufferedPosition.coerceAtLeast(0L).coerceAtMost(duration.coerceAtLeast(0L))
            setState {
                it.copy(
                    positionMs = position,
                    durationMs = duration,
                    bufferedMs = buffered,
                    isPlaying = player.isPlaying,
                    isBuffering =
                        player.playbackState == Player.STATE_BUFFERING ||
                            (player.playWhenReady && player.playbackState == Player.STATE_IDLE),
                    isEnded = player.playbackState == Player.STATE_ENDED,
                )
            }
            if (player.isPlaying && startedReporting) {
                val now = android.os.SystemClock.elapsedRealtime()
                if (now - lastProgressReportAt >= PROGRESS_INTERVAL_MS) {
                    lastProgressReportAt = now
                    reportProgress(isPaused = false)
                }
            }
            if (!watchedReported &&
                plan.offlineDownloadId == null &&
                PlaybackMath.shouldMarkWatched(position, duration)
            ) {
                watchedReported = true
                reporter.markPlayed(plan.itemId)
            }
        }

        private fun reportProgress(isPaused: Boolean) {
            val plan = _state.value.plan ?: return
            plan.offlineDownloadId?.let {
                downloads.rememberPosition(it, player.currentPosition.coerceAtLeast(0L))
                return
            }
            val mode = activeMode ?: plan.startMode
            reporter.progress(
                plan = plan,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                mode = mode,
                audioStreamIndex = selectedAudioStreamIndex(),
                subtitleStreamIndex = selectedSubtitleStreamIndex(),
                isPaused = isPaused,
            )
        }

        private fun selectedAudioStreamIndex(): Int? =
            PlayerTracks.selectedAudio(player.currentTracks, _state.value.plan?.defaultAudioIndex)

        private fun selectedSubtitleStreamIndex(): Int? =
            _state.value.subtitleTracks
                .firstOrNull { it.isSelected }
                ?.streamIndex

        private fun updateTracks(tracks: Tracks) {
            val (audio, subtitles) =
                PlayerTracks.read(
                    tracks,
                    audioLabel = { context.getString(fr.jellypilot.app.R.string.player_audio_track_fallback, it) },
                    subtitleLabel = context.getString(fr.jellypilot.app.R.string.player_subtitles_title),
                )
            setState {
                it.copy(
                    audioTracks = audio,
                    subtitleTracks = subtitles,
                    selectedSubtitleId = subtitles.firstOrNull { option -> option.isSelected }?.id,
                )
            }
        }

        private fun restoreTrackChoices(tracks: Tracks) {
            val choices = pendingTrackChoices ?: return
            val sessionId = _state.value.plan?.playSessionId ?: return
            if (player.currentMediaItem?.mediaId?.endsWith(sessionId) != true) return
            pendingTrackChoices = null
            PlayerTracks.restore(player, tracks, choices)
        }

        private val playerListener =
            object : Player.Listener {
                override fun onTracksChanged(tracks: Tracks) {
                    if (tracks.groups.isNotEmpty()) restoreTrackChoices(tracks)
                    updateTracks(tracks)
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    setState { it.copy(isPlaying = isPlaying) }
                    if (!isPlaying && startedReporting) reportProgress(isPaused = true)
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_READY -> {
                            setState { it.copy(isLoading = false, isBuffering = false, qualityChanging = false) }
                            viewModelScope.launch {
                                try {
                                    settings.setVideoQuality(_state.value.quality)
                                } catch (
                                    _: java.io.IOException,
                                ) {
                                    // Playback is independent of preference persistence.
                                }
                            }
                            val plan = _state.value.plan
                            val mode = activeMode
                            if (plan != null && mode != null && !startedReporting) {
                                startedReporting = true
                                lastProgressReportAt = android.os.SystemClock.elapsedRealtime()
                                reporter.start(
                                    plan = plan,
                                    positionMs = player.currentPosition.coerceAtLeast(0L),
                                    mode = mode,
                                    audioStreamIndex = selectedAudioStreamIndex(),
                                    subtitleStreamIndex = selectedSubtitleStreamIndex(),
                                    isPaused = !player.playWhenReady,
                                )
                            }
                        }
                        Player.STATE_BUFFERING ->
                            setState { it.copy(isBuffering = true, isLoading = true) }
                        Player.STATE_ENDED -> {
                            setState { it.copy(isPlaying = false, isBuffering = false, isEnded = true) }
                            _state.value.plan?.let { plan ->
                                reporter.stop(plan, player.currentPosition.coerceAtLeast(0L))
                            }
                        }
                    }
                }

                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo,
                    newPosition: Player.PositionInfo,
                    reason: Int,
                ) {
                    if (reason == Player.DISCONTINUITY_REASON_SEEK && startedReporting) {
                        reportProgress(isPaused = !player.isPlaying)
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    handlePlayerError(error)
                }
            }

        init {
            context.stopService(
                android.content.Intent(context, fr.jellypilot.app.feature.music.MusicService::class.java),
            )
            player.addListener(playerListener)
            player.playWhenReady = true
            startTicker()
            loadPlan()
            loadVideoQueue()
        }

        private fun canFallback(plan: PlaybackPlan?): Boolean =
            plan != null &&
                !fallbackAttempted &&
                plan.startMode != PlaybackMode.Transcode &&
                plan.transcodeUrl != null

        private fun handlePlayerError(error: PlaybackException) {
            val plan = _state.value.plan
            if (canFallback(plan)) {
                fallbackAttempted = true
                val currentPlan = plan ?: return
                val position = player.currentPosition.coerceAtLeast(currentPlan.startPositionMs)
                prepare(currentPlan, PlaybackMode.Transcode, position, playWhenReady = player.playWhenReady)
                return
            }
            setState {
                it.copy(
                    isLoading = false,
                    isBuffering = false,
                    qualityChanging = false,
                    playerError =
                        when (error.errorCode) {
                            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                            -> PlayerErrorKind.Network
                            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> PlayerErrorKind.Server
                            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                            PlaybackException.ERROR_CODE_DECODING_FAILED,
                            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
                            -> PlayerErrorKind.Codec
                            else -> PlayerErrorKind.Unknown
                        },
                )
            }
        }

        private fun durationMs(): Long {
            val playerDuration = player.duration
            return if (playerDuration > 0L && playerDuration != C.TIME_UNSET) {
                playerDuration
            } else {
                _state.value.plan?.durationMs ?: 0L
            }
        }

        private fun setState(transform: (PlayerUiState) -> PlayerUiState) {
            _state.update(transform)
        }

        private fun stopAndRelease() {
            if (!released.compareAndSet(false, true)) return
            ticker?.cancel()
            val plan = _state.value.plan
            plan?.offlineDownloadId?.let { downloads.rememberPosition(it, player.currentPosition.coerceAtLeast(0L)) }
            if (plan != null && startedReporting) {
                reporter.stop(plan, player.currentPosition.coerceAtLeast(0L))
            }
            player.removeListener(playerListener)
            player.release()
            setState { it.copy(isPlaying = false, isBuffering = false) }
        }

        override fun onCleared() {
            stopAndRelease()
            super.onCleared()
        }

        private companion object {
            const val TICK_MS = 500L
            const val PROGRESS_INTERVAL_MS = 10_000L
        }
    }
