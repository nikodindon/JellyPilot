package fr.jellypilot.app.feature.music

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.data.repository.ItemRepository
import fr.jellypilot.app.domain.model.MediaKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import javax.inject.Inject

@HiltViewModel
class MusicViewModel
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val savedStateHandle: SavedStateHandle,
        private val repository: ItemRepository,
        private val sessions: SessionManager,
        private val downloads: fr.jellypilot.app.feature.downloads.DownloadRepository,
        private val playlists: fr.jellypilot.app.data.repository.PlaylistRepository,
    ) : ViewModel() {
        private val itemId = requireNotNull(savedStateHandle.get<String>("itemId"))
        private val shuffle = savedStateHandle.get<Boolean>("shuffle") ?: false
        private val randomParentId = savedStateHandle.get<String>("randomParentId")
        private val playlistId = savedStateHandle.get<String>("playlistId")
        private val playlistOwner = playlists.owner()
        private val randomOptions =
            fr.jellypilot.app.domain.model.LibraryOptions(
                favoritesOnly = savedStateHandle.get<Boolean>("favoritesOnly") ?: false,
                unplayedOnly = savedStateHandle.get<Boolean>("unplayedOnly") ?: false,
            )
        private val _controller = MutableStateFlow<MediaController?>(null)
        val controller = _controller.asStateFlow()
        private val _error = MutableStateFlow(false)
        val error = _error.asStateFlow()
        private val _loading = MutableStateFlow(itemId.isNotBlank())
        val loading = _loading.asStateFlow()
        private val _queueLoading = MutableStateFlow(false)
        val queueLoading = _queueLoading.asStateFlow()
        private val _queueError = MutableStateFlow(false)
        val queueError = _queueError.asStateFlow()
        private var loadJob: kotlinx.coroutines.Job? = null
        private val future =
            MediaController
                .Builder(
                    context,
                    SessionToken(context, ComponentName(context, MusicService::class.java)),
                ).buildAsync()

        init {
            future.addListener({
                runCatching { future.get() }
                    .onSuccess {
                        _controller.value = it
                        load(it)
                    }.onFailure {
                        _error.value = true
                        _loading.value = false
                    }
            }, ContextCompat.getMainExecutor(context))
        }

        private fun load(player: MediaController) {
            if (itemId.isBlank()) return
            if (loadJob?.isActive == true) return
            if (savedStateHandle.get<Boolean>("musicStarted") == true && !_queueError.value) {
                _loading.value = false
                return
            }
            _loading.value = true
            _queueLoading.value = randomParentId != null
            _queueError.value = false
            loadJob =
                viewModelScope.launch {
                    try {
                        withTimeoutOrNull(QUEUE_TIMEOUT_MS) {
                            if (playlistId != null) loadPlaylist(player, playlistId) else loadQueue(player)
                        } ?: run { markLoadError() }
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: IllegalStateException) {
                        markLoadError()
                    } finally {
                        _loading.value = false
                        _queueLoading.value = false
                    }
                }
        }

        private fun markLoadError() {
            if (randomParentId != null && savedStateHandle.get<Boolean>("musicStarted") == true) {
                _queueError.value = true
            } else {
                _error.value = true
            }
        }

        private suspend fun loadQueue(player: MediaController) {
            savedStateHandle.get<String>("offlineDownloadId")?.let { id ->
                loadOffline(player, id)
                return
            }
            val result = repository.detail(itemId)
            if (result !is AppResult.Success) {
                markLoadError()
                _loading.value = false
                return
            }
            val selected = result.data
            if (randomParentId != null &&
                selected.kind == MediaKind.Audio &&
                savedStateHandle.get<Boolean>("musicStarted") != true
            ) {
                val session = sessions.require()
                val uri =
                    session.serverUrl
                        .toHttpUrl()
                        .newBuilder()
                        .addPathSegment("Audio")
                        .addPathSegment(
                            selected.id,
                        ).addPathSegment("stream")
                        .addQueryParameter("static", "true")
                        .build()
                player.setMediaItem(
                    MediaItem
                        .Builder()
                        .setMediaId(selected.id)
                        .setUri(uri.toString())
                        .setMediaMetadata(
                            MediaMetadata
                                .Builder()
                                .setTitle(selected.name)
                                .setArtist(selected.artist)
                                .setAlbumTitle(selected.albumName)
                                .setArtworkUri(selected.posterUrl?.let(Uri::parse))
                                .build(),
                        ).build(),
                )
                player.shuffleModeEnabled = shuffle
                player.prepare()
                player.play()
                savedStateHandle["musicStarted"] = true
                _loading.value = false
            }
            if (savedStateHandle.get<Boolean>("musicStarted") == true) _loading.value = false
            val parent = if (selected.kind == MediaKind.Album) selected.id else selected.albumId
            val album =
                if (randomParentId != null) {
                    null
                } else if (selected.kind ==
                    MediaKind.Album
                ) {
                    selected
                } else {
                    parent?.let { (repository.detail(it) as? AppResult.Success)?.data }
                }
            val children =
                if (randomParentId != null) {
                    repository.musicQueue(randomParentId, randomOptions) { page ->
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            val existing =
                                (0 until player.mediaItemCount)
                                    .map {
                                        player
                                            .getMediaItemAt(
                                                it,
                                            ).mediaId
                                    }.toSet()
                            val session = sessions.require()
                            player.addMediaItems(
                                page.filterNot { it.id in existing }.map { track ->
                                    val uri =
                                        session.serverUrl
                                            .toHttpUrl()
                                            .newBuilder()
                                            .addPathSegment("Audio")
                                            .addPathSegment(
                                                track.id,
                                            ).addPathSegment("stream")
                                            .addQueryParameter("static", "true")
                                            .build()
                                    MediaItem
                                        .Builder()
                                        .setMediaId(track.id)
                                        .setUri(uri.toString())
                                        .setMediaMetadata(
                                            MediaMetadata
                                                .Builder()
                                                .setTitle(track.name)
                                                .setArtist(track.artist)
                                                .setAlbumTitle(track.albumName)
                                                .setArtworkUri(track.posterUrl?.let(Uri::parse))
                                                .build(),
                                        ).build()
                                },
                            )
                        }
                    }
                } else {
                    parent?.let { repository.children(it) }
                }
            if (randomParentId != null && children !is AppResult.Success) {
                markLoadError()
                _loading.value = false
                return
            }
            if (randomParentId != null) return
            val tracks =
                (children as? AppResult.Success)
                    ?.data
                    ?.filter { it.kind == MediaKind.Audio }
                    ?.takeIf { it.isNotEmpty() } ?: listOf(selected).filter { it.kind == MediaKind.Audio }
            val session = sessions.current()
            if (session == null || tracks.isEmpty()) {
                _error.value = true
                _loading.value = false
                return
            }
            if (randomParentId == null && player.currentMediaItem?.mediaId == itemId) {
                _loading.value = false
                return
            }
            player.shuffleModeEnabled = shuffle
            val mediaItems =
                tracks.map { track ->
                    val uri =
                        session.serverUrl
                            .toHttpUrl()
                            .newBuilder()
                            .addPathSegment("Audio")
                            .addPathSegment(track.id)
                            .addPathSegment("stream")
                            .addQueryParameter("static", "true")
                            .build()
                            .toString()
                    MediaItem
                        .Builder()
                        .setMediaId(track.id)
                        .setUri(uri)
                        .setMediaMetadata(
                            MediaMetadata
                                .Builder()
                                .setTitle(track.name)
                                .setArtist(track.artist)
                                .setArtworkUri(
                                    (
                                        track.posterUrl
                                            ?: album?.takeIf { it.id == track.albumId }?.posterUrl
                                    )?.let(Uri::parse),
                                ).setAlbumTitle(album?.takeIf { it.id == track.albumId }?.name ?: track.albumName)
                                .setExtras(
                                    android.os.Bundle().apply {
                                        putLong(
                                            "durationMs",
                                            fr.jellypilot.app.core.playback.PlaybackMath
                                                .ticksToMs(track.runtimeTicks),
                                        )
                                    },
                                ).build(),
                        ).build()
                }
            player.setMediaItems(mediaItems, tracks.indexOfFirst { it.id == itemId }.coerceAtLeast(0), 0L)
            player.prepare()
            player.play()
            savedStateHandle["musicStarted"] = true
            _loading.value = false
        }

        private suspend fun loadPlaylist(
            player: MediaController,
            id: String,
        ) {
            val owner =
                playlistOwner ?: run {
                    markLoadError()
                    return
                }
            val result = playlists.tracks(owner, id)
            val session = sessions.current()
            if (result !is AppResult.Success || session == null) {
                markLoadError()
                return
            }
            if (session.serverUrl != owner.serverUrl || session.userId != owner.userId) {
                markLoadError()
                return
            }
            val tracks = result.data
            val requested = savedStateHandle.get<Int>("playlistStartIndex") ?: 0
            val index =
                if (tracks.getOrNull(requested)?.id ==
                    itemId
                ) {
                    requested
                } else {
                    tracks.indexOfFirst { it.id == itemId }
                }
            if (index < 0) {
                markLoadError()
                return
            }
            val queue =
                tracks.map { track ->
                    val uri =
                        session.serverUrl
                            .toHttpUrl()
                            .newBuilder()
                            .addPathSegment("Audio")
                            .addPathSegment(track.id)
                            .addPathSegment("stream")
                            .addQueryParameter("static", "true")
                            .build()
                    MediaItem
                        .Builder()
                        .setMediaId(track.id)
                        .setUri(uri.toString())
                        .setMediaMetadata(
                            MediaMetadata
                                .Builder()
                                .setTitle(track.name)
                                .setArtist(track.artist)
                                .setAlbumTitle(track.albumName)
                                .setArtworkUri(track.posterUrl?.let(Uri::parse))
                                .setExtras(
                                    android.os.Bundle().apply {
                                        putLong(
                                            "durationMs",
                                            fr.jellypilot.app.core.playback.PlaybackMath
                                                .ticksToMs(track.runtimeTicks),
                                        )
                                    },
                                ).build(),
                        ).build()
                }
            player.shuffleModeEnabled = shuffle
            player.setMediaItems(queue, index, 0L)
            player.prepare()
            player.play()
            savedStateHandle["musicStarted"] = true
        }

        private suspend fun loadOffline(
            player: MediaController,
            id: String,
        ) {
            val local = downloads.local(id)
            if (local == null || local.first.item.id != itemId) {
                _error.value = true
                return
            }
            val item = local.first.item
            player.setMediaItem(
                MediaItem
                    .Builder()
                    .setMediaId(item.id)
                    .setUri(local.second)
                    .setMediaMetadata(
                        MediaMetadata
                            .Builder()
                            .setTitle(item.name)
                            .setArtist(item.artist)
                            .setAlbumTitle(item.albumName)
                            .setArtworkUri(local.first.localArtworkUri?.let(Uri::parse))
                            .setExtras(
                                android.os.Bundle().apply {
                                    putString("offlineDownloadId", id)
                                    putLong(
                                        "durationMs",
                                        fr.jellypilot.app.core.playback.PlaybackMath
                                            .ticksToMs(item.runtimeTicks),
                                    )
                                },
                            ).build(),
                    ).build(),
                fr.jellypilot.app.core.playback.PlaybackMath.resumePositionMs(
                    fr.jellypilot.app.core.playback.PlaybackMath
                        .msToTicks(local.first.positionMs),
                    item.runtimeTicks,
                ),
            )
            player.shuffleModeEnabled = false
            player.prepare()
            player.play()
            savedStateHandle["musicStarted"] = true
        }

        private companion object {
            const val QUEUE_TIMEOUT_MS = 180_000L
        }

        fun retry() {
            _error.value = false
            _controller.value?.let {
                if (it.playerError != null ||
                    it.playbackState == androidx.media3.common.Player.STATE_IDLE &&
                    it.mediaItemCount > 0
                ) {
                    it.prepare()
                    it.play()
                } else {
                    load(it)
                }
            }
        }

        override fun onCleared() {
            MediaController.releaseFuture(future)
            super.onCleared()
        }
    }
