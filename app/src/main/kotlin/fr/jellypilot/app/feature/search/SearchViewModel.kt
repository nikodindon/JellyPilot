package fr.jellypilot.app.feature.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.ItemRepository
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val SEARCH_PAGE_SIZE = 40
private const val SEARCH_DELAY_MS = 350L

data class SearchUiState(
    val query: String = "",
    val kind: MediaKind? = null,
    val items: List<MediaItem> = emptyList(),
    val total: Int = 0,
    val loading: Boolean = false,
    val error: AppError? = null,
)

@HiltViewModel
class SearchViewModel
    @Inject
    constructor(
        private val repository: ItemRepository,
        private val savedState: SavedStateHandle,
        private val settings: fr.jellypilot.app.core.datastore.SettingsDataStore,
    ) : ViewModel() {
        private val _state = MutableStateFlow(SearchUiState(query = savedState["query"] ?: ""))
        val state = _state.asStateFlow()
        val history = settings.searchHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        fun rememberQuery() {
            viewModelScope.launch { settings.rememberSearch(_state.value.query) }
        }

        fun clearHistory() {
            viewModelScope.launch { settings.clearSearchHistory() }
        }

        private var job: Job? = null
        private var generation = 0

        init {
            if (_state.value.query.isNotBlank()) search()
        }

        fun setQuery(query: String) {
            savedState["query"] = query
            _state.update { it.copy(query = query) }
            search()
        }

        fun setKind(kind: MediaKind?) {
            _state.update { it.copy(kind = kind) }
            search()
        }

        fun search() {
            job?.cancel()
            generation++
            _state.update { it.copy(items = emptyList(), total = 0, error = null, loading = it.query.isNotBlank()) }
            if (_state.value.query.isBlank()) return
            val request = generation
            job =
                viewModelScope.launch {
                    delay(SEARCH_DELAY_MS)
                    fetch(request)
                }
        }

        fun loadMore() {
            if (_state.value.loading || _state.value.items.size >= _state.value.total) return
            _state.update { it.copy(loading = true) }
            val request = generation
            job = viewModelScope.launch { fetch(request) }
        }

        private suspend fun fetch(request: Int) {
            val current = _state.value
            val result = repository.search(current.query, current.kind, current.items.size, SEARCH_PAGE_SIZE)
            if (generation != request) return
            when (result) {
                is AppResult.Success ->
                    _state.update {
                        it.copy(
                            items =
                                (it.items + result.data.items).distinctBy { item ->
                                    item.id
                                },
                            total = result.data.total,
                            loading = false,
                            error = null,
                        )
                    }
                is AppResult.Failure -> _state.update { it.copy(loading = false, error = result.error) }
            }
        }
    }
