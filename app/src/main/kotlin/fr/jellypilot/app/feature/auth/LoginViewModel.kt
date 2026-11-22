package fr.jellypilot.app.feature.auth

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.datastore.SettingsDataStore
import fr.jellypilot.app.data.repository.AuthRepository
import fr.jellypilot.app.domain.model.AuthUser
import fr.jellypilot.app.domain.model.ServerInfo
import fr.jellypilot.app.domain.usecase.SignInUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class LoginError { Credentials, Server, Generic }

@Immutable
data class LoginUiState(
    val serverUrl: String = "",
    val serverName: String = "",
    val serverVersion: String = "",
    val users: List<AuthUser> = emptyList(),
    val selectedUserId: String? = null,
    val username: String = "",
    val password: String = "",
    val isSubmitting: Boolean = false,
    val error: LoginError? = null,
    val isSignedIn: Boolean = false,
    val quickConnectAvailable: Boolean = false,
    val quickConnectCode: String? = null,
    val quickConnectWaiting: Boolean = false,
    val quickConnectExpired: Boolean = false,
    val serverMissing: Boolean = false,
)

@HiltViewModel
class LoginViewModel
    @Inject
    constructor(
        private val settings: SettingsDataStore,
        private val authRepository: AuthRepository,
        private val signInUseCase: SignInUseCase,
    ) : ViewModel() {
        private val _state = MutableStateFlow(LoginUiState())
        val state: StateFlow<LoginUiState> = _state.asStateFlow()

        private var quickConnectJob: Job? = null

        init {
            viewModelScope.launch {
                val prefs = settings.current()
                val serverUrl = prefs.serverUrl
                _state.update {
                    it.copy(
                        serverUrl = serverUrl.orEmpty(),
                        serverName = prefs.serverName.orEmpty(),
                        serverVersion = prefs.serverVersion.orEmpty(),
                        serverMissing = !prefs.hasServer,
                    )
                }
                if (serverUrl == null) return@launch

                when (val users = authRepository.publicUsers(serverUrl)) {
                    is AppResult.Success ->
                        _state.update { state ->
                            val single = users.data.singleOrNull()
                            state.copy(
                                users = users.data,
                                username = single?.name.orEmpty(),
                                selectedUserId = single?.id,
                            )
                        }
                    is AppResult.Failure -> Unit
                }
                _state.update {
                    it.copy(quickConnectAvailable = authRepository.quickConnectEnabled(serverUrl))
                }
            }
        }

        fun selectUser(user: AuthUser) {
            _state.update { it.copy(selectedUserId = user.id, username = user.name, password = "", error = null) }
        }

        fun onUsernameChange(value: String) {
            _state.update { it.copy(username = value, selectedUserId = null, error = null) }
        }

        fun onPasswordChange(value: String) {
            _state.update { it.copy(password = value, error = null) }
        }

        fun signIn() {
            val current = _state.value
            if (current.isSubmitting || current.username.isBlank()) return
            viewModelScope.launch {
                _state.update { it.copy(isSubmitting = true, error = null) }
                val serverInfo =
                    ServerInfo(
                        name = current.serverName.ifBlank { current.serverUrl },
                        version = current.serverVersion,
                        id = null,
                    )
                when (
                    val result =
                        signInUseCase(
                            current.serverUrl,
                            serverInfo,
                            current.username.trim(),
                            current.password,
                        )
                ) {
                    is AppResult.Success -> _state.update { it.copy(isSubmitting = false, isSignedIn = true) }
                    is AppResult.Failure ->
                        _state.update {
                            it.copy(isSubmitting = false, error = result.error.toLoginError())
                        }
                }
            }
        }

        fun startQuickConnect() {
            val url = _state.value.serverUrl
            if (url.isBlank() || _state.value.quickConnectWaiting) return
            quickConnectJob?.cancel()
            viewModelScope.launch {
                _state.update { it.copy(quickConnectExpired = false, error = null) }
                when (val started = authRepository.quickConnectStart(url)) {
                    is AppResult.Success -> {
                        _state.update {
                            it.copy(quickConnectCode = started.data.code, quickConnectWaiting = true)
                        }
                        pollQuickConnect(url, started.data.secret)
                    }
                    is AppResult.Failure ->
                        _state.update {
                            it.copy(error = started.error.toLoginError(), quickConnectAvailable = false)
                        }
                }
            }
        }

        private fun pollQuickConnect(
            serverUrl: String,
            secret: String,
        ) {
            quickConnectJob?.cancel()
            quickConnectJob =
                viewModelScope.launch {
                    repeat(QUICK_CONNECT_ATTEMPTS) {
                        delay(QUICK_CONNECT_INTERVAL_MS)
                        when (val poll = authRepository.quickConnectPoll(serverUrl, secret)) {
                            is AppResult.Success -> {
                                if (poll.data) {
                                    completeQuickConnect(serverUrl, secret)
                                    return@launch
                                }
                            }
                            is AppResult.Failure -> {
                                if (poll.error == AppError.NotFound || poll.error == AppError.Unauthorized) {
                                    expireQuickConnect()
                                    return@launch
                                }
                            }
                        }
                    }
                    expireQuickConnect()
                }
        }

        private suspend fun completeQuickConnect(
            serverUrl: String,
            secret: String,
        ) {
            val current = _state.value
            val serverInfo =
                ServerInfo(
                    name = current.serverName.ifBlank { serverUrl },
                    version = current.serverVersion,
                    id = null,
                )
            when (val result = authRepository.signInQuickConnect(serverUrl, serverInfo, secret)) {
                is AppResult.Success ->
                    _state.update {
                        it.copy(isSignedIn = true, quickConnectWaiting = false, quickConnectCode = null)
                    }
                is AppResult.Failure ->
                    _state.update {
                        it.copy(quickConnectWaiting = false, error = result.error.toLoginError())
                    }
            }
        }

        private fun expireQuickConnect() {
            _state.update {
                it.copy(quickConnectWaiting = false, quickConnectCode = null, quickConnectExpired = true)
            }
        }

        fun cancelQuickConnect() {
            quickConnectJob?.cancel()
            _state.update {
                it.copy(quickConnectWaiting = false, quickConnectCode = null, quickConnectExpired = false)
            }
        }

        private fun AppError.toLoginError(): LoginError =
            when (this) {
                AppError.Unauthorized -> LoginError.Credentials
                AppError.Network, AppError.Tls -> LoginError.Server
                else -> LoginError.Generic
            }

        private companion object {
            const val QUICK_CONNECT_INTERVAL_MS = 2_000L
            const val QUICK_CONNECT_ATTEMPTS = 60
        }
    }
