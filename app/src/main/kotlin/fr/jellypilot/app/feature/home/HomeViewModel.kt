package fr.jellypilot.app.feature.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.domain.model.HomeData
import fr.jellypilot.app.domain.usecase.GetHomeRowsUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val data: HomeData? = null,
    val error: AppError? = null,
    val userName: String = "",
    val serverName: String = "",
)

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val getHomeRows: GetHomeRowsUseCase,
        sessionManager: SessionManager,
    ) : ViewModel() {
        private val _state =
            MutableStateFlow(
                HomeUiState(
                    userName = sessionManager.current()?.userName.orEmpty(),
                    serverName = sessionManager.current()?.serverName.orEmpty(),
                ),
            )
        val state: StateFlow<HomeUiState> = _state.asStateFlow()

        init {
            load(initial = true)
        }

        fun refresh() = load(initial = false)

        fun retry() = load(initial = true)

        fun clearError() {
            _state.update { it.copy(error = null) }
        }

        private fun load(initial: Boolean) {
            viewModelScope.launch {
                _state.update {
                    if (initial) {
                        it.copy(isLoading = it.data == null, error = null)
                    } else {
                        it.copy(isRefreshing = true, error = null)
                    }
                }
                when (val result = getHomeRows()) {
                    is AppResult.Success ->
                        _state.update {
                            it.copy(isLoading = false, isRefreshing = false, data = result.data, error = null)
                        }
                    is AppResult.Failure ->
                        _state.update {
                            it.copy(isLoading = false, isRefreshing = false, error = result.error)
                        }
                }
            }
        }
    }
