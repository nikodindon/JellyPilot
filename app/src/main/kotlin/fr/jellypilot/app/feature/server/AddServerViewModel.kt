package fr.jellypilot.app.feature.server

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.datastore.SettingsDataStore
import fr.jellypilot.app.core.network.ServerUrlValidator
import fr.jellypilot.app.domain.model.ServerInfo
import fr.jellypilot.app.domain.usecase.ValidateServerUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class AddServerUiState(
    val url: String = "",
    val isValidating: Boolean = false,
    val error: AppError? = null,
    val server: ServerInfo? = null,
    val showCleartextWarning: Boolean = false,
    val showLocalError: AppError? = null,
)

@HiltViewModel
class AddServerViewModel
    @Inject
    constructor(
        private val settings: SettingsDataStore,
        private val validateServer: ValidateServerUseCase,
    ) : ViewModel() {
        private val _state = MutableStateFlow(AddServerUiState())
        val state: StateFlow<AddServerUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                val storedUrl = settings.current().serverUrl
                if (!storedUrl.isNullOrBlank()) {
                    _state.update { it.copy(url = storedUrl, showCleartextWarning = storedUrl.startsWith("http://")) }
                }
            }
        }

        fun onUrlChange(value: String) {
            val local = ServerUrlValidator.validate(value)
            _state.update {
                it.copy(
                    url = value,
                    error = null,
                    server = null,
                    showCleartextWarning = local is AppResult.Success && local.data.isCleartext,
                    showLocalError =
                        (local as? AppResult.Failure)?.error?.takeIf { value.isNotBlank() }?.let { err ->
                            if (err == AppError.NotPrivateAddress) err else null
                        },
                )
            }
        }

        fun submit() {
            val current = _state.value
            if (current.isValidating) return
            if (current.server != null) return

            when (val local = ServerUrlValidator.validate(current.url)) {
                is AppResult.Failure -> _state.update { it.copy(error = local.error, showLocalError = null) }
                is AppResult.Success -> {
                    _state.update { it.copy(isValidating = true, error = null, showLocalError = null) }
                    viewModelScope.launch {
                        when (val result = validateServer(local.data)) {
                            is AppResult.Success -> {
                                settings.setServer(local.data.url, result.data.name, result.data.version)
                                _state.update {
                                    it.copy(
                                        isValidating = false,
                                        url = local.data.url,
                                        server = result.data,
                                        showCleartextWarning = false,
                                    )
                                }
                            }
                            is AppResult.Failure ->
                                _state.update {
                                    it.copy(isValidating = false, error = result.error)
                                }
                        }
                    }
                }
            }
        }
    }
