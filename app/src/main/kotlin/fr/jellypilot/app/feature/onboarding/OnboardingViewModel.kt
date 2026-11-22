package fr.jellypilot.app.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.jellypilot.app.core.datastore.SettingsDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel
    @Inject
    constructor(
        private val settings: SettingsDataStore,
    ) : ViewModel() {
        private val _completed = MutableStateFlow(false)
        val completed: StateFlow<Boolean> = _completed.asStateFlow()

        fun complete() {
            if (_completed.value) return
            viewModelScope.launch {
                settings.setOnboardingDone()
                _completed.value = true
            }
        }
    }
