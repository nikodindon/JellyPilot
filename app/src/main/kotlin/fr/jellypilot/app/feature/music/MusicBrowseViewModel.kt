package fr.jellypilot.app.feature.music

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.MusicBrowseRepository
import fr.jellypilot.app.domain.model.MediaItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MusicBrowseState(
    val query: String = "",
    val items: List<MediaItem> = emptyList(),
    val offset: Int = 0,
    val loading: Boolean = true,
    val ended: Boolean = false,
    val error: AppError? = null,
)

@HiltViewModel
class MusicBrowseViewModel
    @Inject
    constructor(
        private val repository: MusicBrowseRepository,
        private val saved: SavedStateHandle,
    ) : ViewModel() {
        val libraryId = requireNotNull(saved.get<String>("libraryId"))
        val artistId = saved.get<String>("artistId")
        val artistName = saved.get<String>("artistName").orEmpty()
        private val _state = MutableStateFlow(MusicBrowseState(query = saved["query"] ?: ""))
        val state = _state.asStateFlow()
        private var job: Job? = null
        private var generation = 0

        init {
            reload()
        }

        fun setQuery(query: String) {
            saved["query"] = query
            _state.update { it.copy(query = query) }
            reload(debounce = true)
        }

        fun reload(debounce: Boolean = false) {
            job?.cancel()
            val request = ++generation
            _state.update { MusicBrowseState(query = it.query) }
            job =
                viewModelScope.launch {
                    if (debounce) delay(DEBOUNCE_MS)
                    fetch(request)
                }
        }

        fun loadMore() {
            if (_state.value.loading || _state.value.ended) return
            _state.update { it.copy(loading = true, error = null) }
            val request = generation
            job = viewModelScope.launch { fetch(request) }
        }

        private suspend fun fetch(request: Int) {
            val current = _state.value
            val result = repository.page(libraryId, artistId, current.query, current.offset, PAGE_SIZE)
            if (generation != request) return
            when (result) {
                is AppResult.Success ->
                    _state.update {
                        it.copy(
                            items = (it.items + result.data.items).distinctBy { item -> item.id },
                            offset = current.offset + result.data.items.size,
                            loading = false,
                            ended =
                                result.data.items.isEmpty() ||
                                    current.offset + result.data.items.size >= result.data.total,
                            error = null,
                        )
                    }
                is AppResult.Failure -> _state.update { it.copy(loading = false, error = result.error) }
            }
        }

        private companion object {
            const val PAGE_SIZE = 40
            const val DEBOUNCE_MS = 350L
        }
    }
