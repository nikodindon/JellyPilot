package fr.jellypilot.app.core.datastore

import androidx.compose.runtime.Immutable
import fr.jellypilot.app.core.designsystem.theme.ThemeMode
import fr.jellypilot.app.domain.model.PlaybackQuality

@Immutable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.Dark,
    val dynamicColor: Boolean = false,
    val onboardingDone: Boolean = false,
    val serverUrl: String? = null,
    val serverName: String? = null,
    val serverVersion: String? = null,
    val userId: String? = null,
    val userName: String? = null,
    val videoQuality: PlaybackQuality = PlaybackQuality.Original,
) {
    val hasServer: Boolean get() = !serverUrl.isNullOrBlank()
    val isSignedIn: Boolean get() = hasServer && !userId.isNullOrBlank()
}
