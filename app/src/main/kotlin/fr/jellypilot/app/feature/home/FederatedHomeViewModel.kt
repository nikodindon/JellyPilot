package fr.jellypilot.app.feature.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.FederatedCatalogRepository
import fr.jellypilot.app.domain.model.HomeAccountRows
import fr.jellypilot.app.domain.model.SearchAccount
import fr.jellypilot.app.domain.model.SearchHit
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

data class FederatedHomeState(
    val allServers: Boolean = false,
    val sources: List<HomeAccountRows> = emptyList(),
    val loading: Boolean = false,
    val pendingHit: SearchHit? = null,
    val opening: Boolean = false,
    val openError: Boolean = false,
    val openedHit: SearchHit? = null,
    val switchedAccount: Boolean = false,
)

@HiltViewModel
class FederatedHomeViewModel
    @Inject
    constructor(
        private val repository: FederatedCatalogRepository,
        private val saved: SavedStateHandle,
    ) : ViewModel() {
        private val _state = MutableStateFlow(FederatedHomeState(allServers = saved["homeAllServers"] ?: false))
        val state = _state.asStateFlow()
        private var job: Job? = null
        private val retries = mutableMapOf<String, Job>()
        private var generation = 0
        private val slots = Semaphore(2)

        init {
            if (_state.value.allServers) refresh()
        }

        fun selectAll(all: Boolean) {
            saved["homeAllServers"] = all
            _state.update { it.copy(allServers = all) }
            if (all) {
                refresh()
            } else {
                cancelRequests()
                _state.update { it.copy(loading = false) }
            }
        }

        fun refresh() {
            if (!_state.value.allServers) return
            cancelRequests()
            val request = generation
            _state.update { it.copy(loading = true) }
            job =
                viewModelScope.launch {
                    val accounts = repository.accounts()
                    if (generation != request) return@launch
                    val old = _state.value.sources.associateBy { it.account.key }
                    _state.update {
                        it.copy(
                            sources =
                                accounts.map { account ->
                                    HomeAccountRows(account, old[account.key]?.data)
                                },
                        )
                    }
                    coroutineScope {
                        accounts
                            .map { account ->
                                async { slots.withPermit { fetch(request, account) } }
                            }.awaitAll()
                    }
                    if (generation == request) _state.update { it.copy(loading = false) }
                }
        }

        fun retry(key: String) {
            val source = _state.value.sources.firstOrNull { it.account.key == key } ?: return
            if (source.loading || !_state.value.allServers) return
            updateSource(key) { it.copy(loading = true, error = null) }
            val request = generation
            retries[key] = viewModelScope.launch { slots.withPermit { fetch(request, source.account) } }
        }

        fun open(hit: SearchHit) {
            if (_state.value.opening) return
            if (repository.isActive(hit.account)) {
                _state.update { it.copy(openedHit = hit, switchedAccount = false) }
            } else {
                _state.update { it.copy(pendingHit = hit, openError = false) }
            }
        }

        fun confirmOpen() {
            val hit = _state.value.pendingHit ?: return
            if (_state.value.opening) return
            _state.update { it.copy(opening = true, openError = false) }
            viewModelScope.launch {
                when (repository.activate(hit.account)) {
                    is AppResult.Success ->
                        _state.update {
                            it.copy(opening = false, pendingHit = null, openedHit = hit, switchedAccount = true)
                        }
                    is AppResult.Failure -> _state.update { it.copy(opening = false, openError = true) }
                }
            }
        }

        fun dismissOpen() {
            if (!_state.value.opening) _state.update { it.copy(pendingHit = null, openError = false) }
        }

        fun consumeOpen() {
            _state.update { it.copy(openedHit = null) }
        }

        private suspend fun fetch(
            request: Int,
            account: SearchAccount,
        ) {
            val response =
                withTimeoutOrNull(SOURCE_TIMEOUT_MS) { repository.home(account) } ?: AppResult.Failure(AppError.Network)
            if (generation != request) return
            updateSource(account.key) { old ->
                when (response) {
                    is AppResult.Success ->
                        old.copy(
                            data = response.data.data,
                            partial = response.data.partial,
                            error = null,
                            loading = false,
                        )
                    is AppResult.Failure -> old.copy(error = response.error, loading = false)
                }
            }
        }

        private fun updateSource(
            key: String,
            change: (HomeAccountRows) -> HomeAccountRows,
        ) {
            _state.update {
                it.copy(
                    sources =
                        it.sources.map { source ->
                            if (source.account.key ==
                                key
                            ) {
                                change(source)
                            } else {
                                source
                            }
                        },
                )
            }
        }

        private fun cancelRequests() {
            generation++
            job?.cancel()
            retries.values.forEach { it.cancel() }
            retries.clear()
        }

        private companion object {
            const val SOURCE_TIMEOUT_MS = 20_000L
        }
    }
