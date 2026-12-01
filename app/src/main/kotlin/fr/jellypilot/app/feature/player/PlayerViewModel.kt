package fr.jellypilot.app.feature.player

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.jellypilot.app.BuildConfig
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.network.ImageUrls
import fr.jellypilot.app.core.playback.ExternalSubtitleRenderersFactory
import fr.jellypilot.app.core.playback.PlaybackMath
import fr.jellypilot.app.core.playback.RandomVideoQueue
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.data.repository.PlaybackReporter
import fr.jellypilot.app.data.repository.PlaybackRepository
import fr.jellypilot.app.domain.model.PlaybackMode
import fr.jellypilot.app.domain.model.PlaybackPlan
import fr.jellypilot.app.domain.model.PlaybackSubtitleTrack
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
) {
    val nextPlaybackItem: DomainMediaItem? get() = if (randomPlayback) nextVideo else nextEpisode
    val canPlayNext: Boolean get() = isEnded && nextPlaybackItem != null && !queueEditing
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
    ) : ViewModel() {
        private val itemId: String = requireNotNull(savedStateHandle.get<String>("itemId"))
        private val randomParentId: String? = savedStateHandle.get<String>("randomParentId")
        private val authHeaders: Map<String, String> =
            sessionManager.current()?.let { session ->
                mapOf(
                    "Authorization" to
                        ImageUrls.authHeader(session.token, session.deviceId, session.deviceName),
                )
            } ?: emptyMap()
        private val dataSourceFactory =
            DefaultHttpDataSource
                .Factory()
                .setDefaultRequestProperties(authHeaders)
                .setUserAgent("JellyPilot/${BuildConfig.VERSION_NAME}")
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(30_000)
                .setAllowCrossProtocolRedirects(true)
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

        private val _state = MutableStateFlow(PlayerUiState(randomPlayback = randomParentId != null))
        val state: StateFlow<PlayerUiState> = _state.asStateFlow()
        val mediaPlayer: Player get() = player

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
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
                player.play()
                return
            }
            if (player.isPlaying) player.pause() else player.play()
        }

        fun seekTo(positionMs: Long) {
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

        /** Pause when the host activity leaves the foreground; no background playback in v0.2. */
        fun onHostStop() {
            if (player.isPlaying) {
                player.pause()
                reportProgress(isPaused = true)
            }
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
            setState { it.copy(isLoading = false, isBuffering = false, playerError = PlayerErrorKind.Network) }
        }

        private fun loadPlan() {
            setState { it.copy(isLoading = true, error = null) }
            viewModelScope.launch {
                when (val result = playbackRepository.prepare(itemId)) {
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
                        if (randomParentId == null) loadNextEpisode()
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
        ) {
            val url = if (mode == PlaybackMode.Transcode) plan.transcodeUrl else plan.directUrl
            if (url == null) {
                setState {
                    it.copy(
                        isLoading = false,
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
                runCatching { buildMediaSource(plan, mode, url) }
                    .getOrElse {
                        setState {
                            it.copy(
                                isLoading = false,
                                playerError = PlayerErrorKind.Unknown,
                            )
                        }
                        return
                    }
            player.setMediaSource(source, positionMs.coerceAtLeast(0L))
            player.prepare()
            player.playWhenReady = true
        }

        fun loadVideoQueue() {
            if (randomParentId == null || _state.value.queueLoading) return
            setState { it.copy(queueLoading = true, queueError = null) }
            viewModelScope.launch {
                when (val result = resolveVideoQueue()) {
                    is AppResult.Success -> {
                        val queue = result.data
                        savedStateHandle["queueId"] = queue.id
                        setState {
                            it.copy(
                                queueId = queue.id,
                                queueLoading = false,
                                queueError = null,
                                queuePosition = queue.position(itemId),
                                queueSize = queue.entries.size,
                                queueEntries = queue.entries,
                                nextVideo = queue.next(itemId),
                            )
                        }
                    }
                    is AppResult.Failure -> setState { it.copy(queueLoading = false, queueError = result.error) }
                }
            }
        }

        fun removeQueuedVideo(id: String) = editQueue { it.removeUpcoming(itemId, id) }

        fun moveQueuedVideo(
            id: String,
            delta: Int,
        ) = editQueue { it.moveUpcoming(itemId, id, delta) }

        private fun editQueue(transform: (RandomVideoQueue) -> RandomVideoQueue) {
            val queueId = _state.value.queueId ?: return
            if (_state.value.queueEditing || released.get()) return
            setState { it.copy(queueEditing = true, queueEditError = false) }
            viewModelScope.launch {
                val result =
                    fr.jellypilot.app.core.network.runCatchingApi {
                        val session = sessionManager.require()
                        val queue = settings.readVideoQueue()
                        if (queue == null ||
                            !queue.matches(queueId, "${session.serverUrl}|${session.userId}", itemId)
                        ) {
                            return@runCatchingApi AppResult.Failure(AppError.NotFound)
                        }
                        val updated = transform(queue)
                        settings.saveVideoQueue(updated)
                        AppResult.Success(updated)
                    }
                when (result) {
                    is AppResult.Success ->
                        setState {
                            it.copy(
                                queueEditing = false,
                                queueEditError = false,
                                queueEntries = result.data.entries,
                                queueSize = result.data.entries.size,
                                nextVideo = result.data.next(itemId),
                            )
                        }
                    is AppResult.Failure -> setState { it.copy(queueEditing = false, queueEditError = true) }
                }
            }
        }

        private suspend fun resolveVideoQueue(): AppResult<fr.jellypilot.app.core.playback.RandomVideoQueue> =
            fr.jellypilot.app.core.network.runCatchingApi {
                val session = sessionManager.require()
                val owner = "${session.serverUrl}|${session.userId}"
                val queueId = savedStateHandle.get<String>("queueId")
                if (queueId != null) {
                    val stored = settings.readVideoQueue()
                    if (stored == null || !stored.matches(queueId, owner, itemId)) {
                        return@runCatchingApi AppResult.Failure(AppError.NotFound)
                    }
                    return@runCatchingApi AppResult.Success(stored)
                }
                val options =
                    fr.jellypilot.app.domain.model.LibraryOptions(
                        favoritesOnly = savedStateHandle.get<Boolean>("favoritesOnly") ?: false,
                        unplayedOnly = savedStateHandle.get<Boolean>("unplayedOnly") ?: false,
                    )
                when (val entries = items.videoQueue(requireNotNull(randomParentId), options)) {
                    is AppResult.Success -> {
                        val title = _state.value.plan?.title ?: itemId
                        val first =
                            entries.data.firstOrNull { it.id == itemId } ?: fr.jellypilot.app.domain.model.MediaItem(
                                id = itemId,
                                name = title,
                                kind = fr.jellypilot.app.domain.model.MediaKind.Movie,
                            )
                        val queue =
                            fr.jellypilot.app.core.playback.RandomVideoQueue
                                .create(owner, first, entries.data)
                        settings.saveVideoQueue(queue)
                        AppResult.Success(queue)
                    }
                    is AppResult.Failure -> entries
                }
            }

        private fun loadNextEpisode() {
            viewModelScope.launch {
                val detail = items.detail(itemId)
                if (detail !is AppResult.Success ||
                    detail.data.kind != fr.jellypilot.app.domain.model.MediaKind.Episode
                ) {
                    return@launch
                }
                val parent = detail.data.parentId ?: return@launch
                val children = items.children(parent)
                if (children is AppResult.Success) {
                    val episodes = children.data.filter { it.kind == fr.jellypilot.app.domain.model.MediaKind.Episode }
                    val index = episodes.indexOfFirst { it.id == itemId }
                    val next = if (index >= 0) episodes.getOrNull(index + 1) else null
                    setState { it.copy(nextEpisode = next) }
                }
            }
        }

        @Suppress("SpreadOperator")
        private fun buildMediaSource(
            plan: PlaybackPlan,
            mode: PlaybackMode,
            url: String,
        ): MediaSource {
            val mediaItem =
                MediaItem
                    .Builder()
                    .setMediaId("jellypilot-${plan.itemId}-${mode.name}")
                    .setUri(url)
                    .build()
            val base =
                if (mode == PlaybackMode.Transcode) {
                    HlsMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
                } else {
                    ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
                }
            val subtitles = plan.subtitleTracks.map(::buildSubtitleSource)
            return if (subtitles.isEmpty()) {
                base
            } else {
                MergingMediaSource(base, *subtitles.toTypedArray())
            }
        }

        private fun buildSubtitleSource(track: PlaybackSubtitleTrack): MediaSource {
            val config =
                MediaItem.SubtitleConfiguration
                    .Builder(Uri.parse(track.url))
                    .setId("subtitle-${track.index}")
                    .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                    .setLanguage(track.language)
                    .setLabel(track.label)
                    .setSelectionFlags(if (track.isDefault) C.SELECTION_FLAG_DEFAULT else 0)
                    .build()
            return SingleSampleMediaSource
                .Factory(dataSourceFactory)
                .setTrackId("subtitle-${track.index}")
                .setTreatLoadErrorsAsEndOfStream(true)
                .createMediaSource(config, C.TIME_UNSET)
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
            if (!watchedReported && PlaybackMath.shouldMarkWatched(position, duration)) {
                watchedReported = true
                reporter.markPlayed(plan.itemId)
            }
        }

        private fun reportProgress(isPaused: Boolean) {
            val plan = _state.value.plan ?: return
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

        private fun selectedAudioStreamIndex(): Int? {
            val groups = player.currentTracks.groups
            groups.forEachIndexed { groupIndex, group ->
                if (group.type != C.TRACK_TYPE_AUDIO) return@forEachIndexed
                for (trackIndex in 0 until group.length) {
                    if (group.isTrackSelected(trackIndex)) {
                        return streamIndexFromId(group.getTrackFormat(trackIndex).id)
                            ?: _state.value.plan?.defaultAudioIndex
                    }
                }
            }
            return _state.value.plan?.defaultAudioIndex
        }

        private fun selectedSubtitleStreamIndex(): Int? =
            _state.value.subtitleTracks
                .firstOrNull { it.isSelected }
                ?.streamIndex

        private fun updateTracks(tracks: Tracks) {
            val audio = mutableListOf<PlayerAudioOption>()
            val subtitles = mutableListOf<PlayerSubtitleOption>()
            tracks.groups.forEachIndexed { groupIndex, group ->
                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> {
                        for (trackIndex in 0 until group.length) {
                            val format = group.getTrackFormat(trackIndex)
                            audio +=
                                PlayerAudioOption(
                                    id = "$groupIndex:$trackIndex",
                                    groupIndex = groupIndex,
                                    trackIndex = trackIndex,
                                    streamIndex = streamIndexFromId(format.id),
                                    label = format.label ?: format.language?.uppercase() ?: "Audio ${audio.size + 1}",
                                    language = format.language,
                                    isSelected = group.isTrackSelected(trackIndex),
                                )
                        }
                    }
                    C.TRACK_TYPE_TEXT -> {
                        for (trackIndex in 0 until group.length) {
                            val format = group.getTrackFormat(trackIndex)
                            val streamIndex =
                                streamIndexFromId(format.id)
                                    ?: streamIndexFromId(group.mediaTrackGroup.id)
                            subtitles +=
                                PlayerSubtitleOption(
                                    id = "$groupIndex:$trackIndex",
                                    groupIndex = groupIndex,
                                    trackIndex = trackIndex,
                                    streamIndex = streamIndex,
                                    label = format.label ?: format.language?.uppercase() ?: "Subtitles",
                                    language = format.language,
                                    isSelected = group.isTrackSelected(trackIndex),
                                )
                        }
                    }
                }
            }
            setState {
                it.copy(
                    audioTracks = audio,
                    subtitleTracks = subtitles,
                    selectedSubtitleId = subtitles.firstOrNull { option -> option.isSelected }?.id,
                )
            }
        }

        private fun streamIndexFromId(id: String?): Int? =
            id
                ?.substringAfterLast('-')
                ?.toIntOrNull()
                ?: id?.toIntOrNull()

        private val playerListener =
            object : Player.Listener {
                override fun onTracksChanged(tracks: Tracks) {
                    updateTracks(tracks)
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    setState { it.copy(isPlaying = isPlaying) }
                    if (!isPlaying && startedReporting) reportProgress(isPaused = true)
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_READY -> {
                            setState { it.copy(isLoading = false, isBuffering = false) }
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
                prepare(currentPlan, PlaybackMode.Transcode, position)
                return
            }
            setState {
                it.copy(
                    isLoading = false,
                    isBuffering = false,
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
