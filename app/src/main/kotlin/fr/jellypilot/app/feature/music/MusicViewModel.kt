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
import okhttp3.HttpUrl.Companion.toHttpUrl
import javax.inject.Inject

@HiltViewModel
class MusicViewModel
    @Inject
    constructor(
        @ApplicationContext context: Context,
        savedStateHandle: SavedStateHandle,
        private val repository: ItemRepository,
        private val sessions: SessionManager,
    ) : ViewModel() {
        private val itemId = requireNotNull(savedStateHandle.get<String>("itemId"))
        private val shuffle = savedStateHandle.get<Boolean>("shuffle") ?: false
        private val randomParentId = savedStateHandle.get<String>("randomParentId")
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
            _loading.value = true
            viewModelScope.launch {
                val result = repository.detail(itemId)
                if (result !is AppResult.Success) {
                    _error.value = true
                    _loading.value = false
                    return@launch
                }
                val selected = result.data
                val parent = if (selected.kind == MediaKind.Album) selected.id else selected.albumId
                val album =
                    if (selected.kind ==
                        MediaKind.Album
                    ) {
                        selected
                    } else {
                        parent?.let { (repository.detail(it) as? AppResult.Success)?.data }
                    }
                val children =
                    if (randomParentId != null) {
                        repository.musicQueue(randomParentId, randomOptions)
                    } else {
                        parent?.let { repository.children(it) }
                    }
                if (randomParentId != null && children !is AppResult.Success) {
                    _error.value = true
                    _loading.value = false
                    return@launch
                }
                val tracks =
                    (children as? AppResult.Success)
                        ?.data
                        ?.filter { it.kind == MediaKind.Audio }
                        ?.takeIf { it.isNotEmpty() } ?: listOf(selected).filter { it.kind == MediaKind.Audio }
                val session = sessions.current()
                if (session == null || tracks.isEmpty()) {
                    _error.value = true
                    _loading.value = false
                    return@launch
                }
                if (randomParentId == null && player.currentMediaItem?.mediaId == itemId) {
                    _loading.value = false
                    return@launch
                }
                player.shuffleModeEnabled = shuffle
                player.setMediaItems(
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
                                    ).setAlbumTitle(album?.takeIf { it.id == track.albumId }?.name)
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
                    },
                    tracks.indexOfFirst { it.id == itemId }.coerceAtLeast(0),
                    0L,
                )
                player.prepare()
                player.play()
                _loading.value = false
            }
        }

        fun retry() {
            _error.value = false
            _controller.value?.let {
                if (it.playerError != null) {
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
