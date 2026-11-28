package fr.jellypilot.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.datastore.AppSettings
import fr.jellypilot.app.core.datastore.SettingsDataStore
import fr.jellypilot.app.core.designsystem.theme.ThemeMode
import fr.jellypilot.app.core.network.ServerUrlValidator
import fr.jellypilot.app.data.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel
    @Inject
    constructor(
        private val settings: SettingsDataStore,
        private val authRepository: AuthRepository,
        @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    ) : ViewModel() {
        val appSettings: StateFlow<AppSettings> =
            settings.settings.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = AppSettings(),
            )

        val savedServers =
            settings.savedServers.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                emptyList(),
            )

        init {
            viewModelScope.launch {
                val current = settings.current()
                if (current.serverUrl != null && current.userName != null) {
                    settings.rememberServer(
                        fr.jellypilot.app.core.datastore.SavedServer(
                            current.serverUrl,
                            current.serverName.orEmpty(),
                            current.userName,
                        ),
                        onlyIfMissing = true,
                    )
                }
            }
        }

        fun forgetServer(server: fr.jellypilot.app.core.datastore.SavedServer) {
            viewModelScope.launch { settings.forgetServer(server) }
        }

        private val _signedOut = MutableStateFlow(false)
        val signedOut: StateFlow<Boolean> = _signedOut.asStateFlow()
        private val _connection = MutableStateFlow("")
        val connection: StateFlow<String> = _connection.asStateFlow()

        fun updateConnection(
            url: String,
            username: String,
            password: String,
        ) {
            if (_connection.value == "loading") return
            _connection.value = "loading"
            viewModelScope.launch {
                val address = ServerUrlValidator.validate(url)
                if (address !is AppResult.Success) {
                    _connection.value = "error"
                    return@launch
                }
                val server = authRepository.validateServer(address.data)
                if (server !is AppResult.Success) {
                    _connection.value = "error"
                    return@launch
                }
                val result = authRepository.signIn(address.data.url, server.data, username.trim(), password)
                if (result is AppResult.Success) stopMusic()
                _connection.value = if (result is AppResult.Success) "success" else "error"
            }
        }

        fun resetConnection() {
            _connection.value = ""
        }

        fun setThemeMode(mode: ThemeMode) {
            viewModelScope.launch { settings.setThemeMode(mode) }
        }

        fun setDynamicColor(enabled: Boolean) {
            viewModelScope.launch { settings.setDynamicColor(enabled) }
        }

        fun signOut() {
            viewModelScope.launch {
                stopMusic()
                authRepository.signOut()
                _signedOut.value = true
            }
        }

        private fun stopMusic() {
            context.stopService(
                android.content.Intent(context, fr.jellypilot.app.feature.music.MusicService::class.java),
            )
        }
    }
