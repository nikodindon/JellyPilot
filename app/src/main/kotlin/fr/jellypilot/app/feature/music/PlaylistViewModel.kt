package fr.jellypilot.app.feature.music

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.ItemRepository
import fr.jellypilot.app.data.repository.PlaylistEntry
import fr.jellypilot.app.data.repository.PlaylistRepository
import fr.jellypilot.app.data.repository.PlaylistSummary
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PlaylistState(
    val playlists: List<PlaylistSummary> = emptyList(),
    val total: Int = 0,
    val selected: PlaylistSummary? = null,
    val entries: List<PlaylistEntry> = emptyList(),
    val entryTotal: Int = 0,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: AppError? = null,
    val mutationFailed: Boolean = false,
    val added: Boolean = false,
    val source: MediaItem? = null,
)

@HiltViewModel
class PlaylistViewModel
    @Inject
    constructor(
        private val saved: SavedStateHandle,
        private val repository: PlaylistRepository,
        private val items: ItemRepository,
    ) : ViewModel() {
        val owner = repository.owner()
        val adding = saved.get<String>("addItemId") != null
        private val _state = MutableStateFlow(PlaylistState())
        val state = _state.asStateFlow()

        init {
            load()
        }

        private fun loadSource() {
            saved.get<String>("addItemId")?.let { id ->
                viewModelScope.launch {
                    if (repository.owner()?.key != owner?.key) {
                        _state.update { it.copy(error = AppError.Unauthorized) }
                        return@launch
                    }
                    when (val result = items.detail(id)) {
                        is AppResult.Success ->
                            if (result.data.kind in listOf(MediaKind.Audio, MediaKind.Album)) {
                                _state.update { it.copy(source = result.data) }
                            } else {
                                _state.update { it.copy(error = AppError.NotFound) }
                            }
                        is AppResult.Failure -> _state.update { it.copy(error = result.error) }
                    }
                }
            }
        }

        fun select(playlist: PlaylistSummary?) {
            if (_state.value.busy || _state.value.loading) return
            _state.update { it.copy(selected = playlist, entries = emptyList(), entryTotal = 0, error = null) }
            load()
        }

        fun load(more: Boolean = false) {
            val account =
                owner ?: run {
                    _state.update { it.copy(error = AppError.Unauthorized) }
                    return
                }
            val current = _state.value
            if (current.loading || current.busy) return
            _state.update { it.copy(loading = true, error = null) }
            if (adding && current.source == null) loadSource()
            viewModelScope.launch {
                val selected = current.selected
                if (selected == null) {
                    when (val result = repository.list(account, if (more) current.playlists.size else 0)) {
                        is AppResult.Success ->
                            _state.update {
                                it.copy(
                                    loading = false,
                                    playlists =
                                        ((if (more) current.playlists else emptyList()) + result.data.items)
                                            .distinctBy { value -> value.id },
                                    total = result.data.total,
                                )
                            }
                        is AppResult.Failure -> _state.update { it.copy(loading = false, error = result.error) }
                    }
                } else {
                    when (
                        val result =
                            repository.entries(
                                account,
                                selected.id,
                                if (more) current.entries.size else 0,
                            )
                    ) {
                        is AppResult.Success ->
                            _state.update {
                                it.copy(
                                    loading = false,
                                    entries =
                                        (if (more) current.entries else emptyList()) + result.data.items,
                                    entryTotal = result.data.total,
                                )
                            }
                        is AppResult.Failure -> _state.update { it.copy(loading = false, error = result.error) }
                    }
                }
            }
        }

        fun create(name: String) {
            val account = owner ?: return
            if (name.isBlank() || name.trim().length > PlaylistRepository.MAX_NAME) return
            mutate {
                val result = repository.create(account, name)
                if (result is AppResult.Success && !adding) {
                    _state.update {
                        it.copy(
                            selected = PlaylistSummary(result.data, name.trim()),
                            entries = emptyList(),
                        )
                    }
                }
                result
            }
        }

        fun add(playlist: PlaylistSummary) {
            val account = owner ?: return
            val source = _state.value.source ?: return
            mutate(added = true) { repository.add(account, playlist.id, listOf(source.id)) }
        }

        fun remove(entry: PlaylistEntry) {
            val account = owner ?: return
            val playlist = _state.value.selected ?: return
            mutate { repository.remove(account, playlist.id, entry.entryId) }
        }

        fun move(
            entry: PlaylistEntry,
            delta: Int,
        ) {
            val account = owner ?: return
            val current = _state.value
            val playlist = current.selected ?: return
            val index = current.entries.indexOf(entry)
            val target = index + delta
            if (index < 0 || target !in current.entries.indices || delta !in listOf(-1, 1)) return
            mutate { repository.move(account, playlist.id, entry.entryId, target) }
        }

        fun delete() {
            val account = owner ?: return
            val playlist = _state.value.selected ?: return
            mutate(deleted = true) { repository.delete(account, playlist.id) }
        }

        private fun mutate(
            added: Boolean = false,
            deleted: Boolean = false,
            action: suspend () -> AppResult<*>,
        ) {
            if (_state.value.busy || _state.value.loading) return
            _state.update { it.copy(busy = true, error = null, mutationFailed = false, added = false) }
            viewModelScope.launch {
                when (val result = action()) {
                    is AppResult.Success -> {
                        _state.update {
                            it.copy(
                                busy = false,
                                added = added,
                                selected = if (deleted) null else it.selected,
                                entries = if (deleted) emptyList() else it.entries,
                            )
                        }
                        load()
                    }
                    is AppResult.Failure ->
                        _state.update {
                            it.copy(
                                busy = false,
                                error = result.error,
                                mutationFailed = true,
                            )
                        }
                }
            }
        }
    }
