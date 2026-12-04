package fr.jellypilot.app.feature.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.FederatedCatalogRepository
import fr.jellypilot.app.data.repository.LibraryPage
import fr.jellypilot.app.domain.model.MediaKind
import fr.jellypilot.app.domain.model.SearchAccount
import fr.jellypilot.app.domain.model.SearchHit
import fr.jellypilot.app.domain.model.SearchSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

private const val SEARCH_PAGE_SIZE = 40
private const val SEARCH_DELAY_MS = 350L

data class SearchUiState(
    val query: String = "",
    val kind: MediaKind? = null,
    val items: List<SearchHit> = emptyList(),
    val total: Int = 0,
    val loading: Boolean = false,
    val error: AppError? = null,
    val accounts: List<SearchAccount> = emptyList(),
    val selectedAccountKey: String? = null,
    val allServers: Boolean = false,
    val sources: List<SearchSource> = emptyList(),
    val pendingHit: SearchHit? = null,
    val opening: Boolean = false,
    val openError: Boolean = false,
    val openedHit: SearchHit? = null,
    val switchedAccount: Boolean = false,
) {
    val hasMore: Boolean get() = sources.any { it.hasMore }
}

@HiltViewModel
class SearchViewModel
    @Inject
    constructor(
        private val repository: FederatedCatalogRepository,
        private val savedState: SavedStateHandle,
        private val settings: fr.jellypilot.app.core.datastore.SettingsDataStore,
    ) : ViewModel() {
        private val _state =
            MutableStateFlow(
                SearchUiState(
                    query = savedState["query"] ?: "",
                    allServers = savedState["allServers"] ?: false,
                    selectedAccountKey = savedState["searchAccount"],
                ),
            )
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
        private val accounts = viewModelScope.async { repository.accounts() }

        init {
            viewModelScope.launch {
                val available = accounts.await()
                _state.update {
                    it.copy(
                        accounts = available,
                        selectedAccountKey =
                            it.selectedAccountKey?.takeIf { key -> available.any { account -> account.key == key } }
                                ?: available.firstOrNull()?.key,
                    )
                }
                if (_state.value.query.isNotBlank()) search()
            }
        }

        fun selectAccount(key: String?) {
            savedState["allServers"] = key == null
            savedState["searchAccount"] = key
            _state.update { it.copy(allServers = key == null, selectedAccountKey = key) }
            search()
        }

        fun open(hit: SearchHit) {
            if (_state.value.opening) return
            if (repository.isActive(hit.account)) {
                _state.update { it.copy(openedHit = hit, switchedAccount = false) }
            } else {
                _state.update { it.copy(pendingHit = hit, openError = false) }
            }
        }

        fun dismissOpen() {
            if (!_state.value.opening) _state.update { it.copy(pendingHit = null, openError = false) }
        }

        fun confirmOpen() {
            val hit = _state.value.pendingHit ?: return
            if (_state.value.opening) return
            _state.update { it.copy(opening = true, openError = false) }
            viewModelScope.launch {
                val result = repository.activate(hit.account)
                if (result is AppResult.Success) {
                    _state.update {
                        it.copy(
                            opening = false,
                            pendingHit = null,
                            openedHit = hit,
                            switchedAccount = true,
                        )
                    }
                } else {
                    _state.update { it.copy(opening = false, openError = true) }
                }
            }
        }

        fun consumeOpen() {
            _state.update { it.copy(openedHit = null) }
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
            _state.update {
                it.copy(
                    items = emptyList(),
                    sources = emptyList(),
                    total = 0,
                    error = null,
                    loading = it.query.isNotBlank(),
                )
            }
            if (_state.value.query.isBlank()) return
            val request = generation
            job =
                viewModelScope.launch {
                    delay(SEARCH_DELAY_MS)
                    fetch(request)
                }
        }

        fun loadMore() {
            if (_state.value.loading || !_state.value.hasMore) return
            _state.update { it.copy(loading = true) }
            val request = generation
            job = viewModelScope.launch { fetch(request) }
        }

        fun retrySource(key: String) {
            if (_state.value.loading) return
            _state.update { it.copy(loading = true) }
            val request = generation
            job = viewModelScope.launch { fetch(request, key) }
        }

        private suspend fun fetch(
            request: Int,
            onlyKey: String? = null,
        ) {
            val current = _state.value
            val available = accounts.await()
            val selected =
                if (current.allServers) {
                    available
                } else {
                    available.filter {
                        it.key == (current.selectedAccountKey ?: available.firstOrNull()?.key)
                    }
                }
            val sources = current.sources.ifEmpty { selected.map { SearchSource(it) } }
            if (generation != request) return
            _state.update { it.copy(sources = sources) }
            coroutineScope {
                sources
                    .filter { it.hasMore && (onlyKey == null || it.account.key == onlyKey) }
                    .map { source ->
                        async {
                            val result =
                                withTimeoutOrNull(SERVER_TIMEOUT_MS) {
                                    repository.search(
                                        source.account,
                                        current.query,
                                        current.kind,
                                        source.offset,
                                        SEARCH_PAGE_SIZE,
                                    )
                                } ?: AppResult.Failure(AppError.Network)
                            applyPage(request, source, result)
                        }
                    }.awaitAll()
            }
            if (generation != request) return
            _state.update { it.copy(loading = false) }
        }

        private fun applyPage(
            request: Int,
            source: SearchSource,
            result: AppResult<LibraryPage>,
        ) {
            if (generation != request) return
            val updatedSource =
                when (result) {
                    is AppResult.Success -> source.received(result.data.items.size, result.data.total)
                    is AppResult.Failure -> source.copy(error = result.error)
                }
            val hits =
                if (result is AppResult.Success) {
                    result.data.items.map {
                        SearchHit(
                            source.account,
                            it,
                        )
                    }
                } else {
                    emptyList()
                }
            val updated = _state.value.sources.map { if (it.account.key == source.account.key) updatedSource else it }
            _state.update {
                it.copy(
                    items = (it.items + hits).distinctBy { hit -> hit.key },
                    sources = updated,
                    total = updated.sumOf { entry -> entry.total ?: 0 },
                    error =
                        if (updated.isNotEmpty() &&
                            updated.all { source -> source.error != null }
                        ) {
                            updated.first().error
                        } else {
                            null
                        },
                )
            }
        }

        private companion object {
            const val SERVER_TIMEOUT_MS = 15_000L
        }
    }
