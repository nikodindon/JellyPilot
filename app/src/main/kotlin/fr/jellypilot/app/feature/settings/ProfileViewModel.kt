package fr.jellypilot.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.jellypilot.app.core.datastore.AppSettings
import fr.jellypilot.app.core.datastore.SettingsDataStore
import fr.jellypilot.app.core.designsystem.theme.ThemeMode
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
    ) : ViewModel() {
        val appSettings: StateFlow<AppSettings> =
            settings.settings.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = AppSettings(),
            )

        private val _signedOut = MutableStateFlow(false)
        val signedOut: StateFlow<Boolean> = _signedOut.asStateFlow()

        fun setThemeMode(mode: ThemeMode) {
            viewModelScope.launch { settings.setThemeMode(mode) }
        }

        fun setDynamicColor(enabled: Boolean) {
            viewModelScope.launch { settings.setDynamicColor(enabled) }
        }

        fun signOut() {
            viewModelScope.launch {
                authRepository.signOut()
                _signedOut.value = true
            }
        }
    }
