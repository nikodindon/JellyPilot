package fr.jellypilot.app.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.jellypilot.app.core.datastore.SettingsDataStore
import fr.jellypilot.app.core.security.SessionManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface StartDestination {
    data object Onboarding : StartDestination

    data object AddServer : StartDestination

    data object Login : StartDestination

    data object Home : StartDestination
}

@HiltViewModel
class SplashViewModel
    @Inject
    constructor(
        private val settings: SettingsDataStore,
        private val sessionManager: SessionManager,
    ) : ViewModel() {
        private val _destination = MutableStateFlow<StartDestination?>(null)
        val destination: StateFlow<StartDestination?> = _destination.asStateFlow()

        init {
            viewModelScope.launch {
                sessionManager.restore()
                val prefs = settings.current()
                val target =
                    when {
                        !prefs.onboardingDone -> StartDestination.Onboarding
                        sessionManager.current() != null -> StartDestination.Home
                        prefs.hasServer -> StartDestination.Login
                        else -> StartDestination.AddServer
                    }
                delay(SPLASH_MIN_DURATION_MS)
                _destination.value = target
            }
        }

        private companion object {
            const val SPLASH_MIN_DURATION_MS = 550L
        }
    }
