package fr.jellypilot.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import fr.jellypilot.app.core.datastore.AppSettings
import fr.jellypilot.app.core.datastore.SettingsDataStore
import fr.jellypilot.app.core.designsystem.theme.JellyPilotTheme
import fr.jellypilot.app.core.navigation.JellyPilotNavHost
import fr.jellypilot.app.core.security.SessionManager
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    val videoPip by lazy {
        fr.jellypilot.app.feature.player
            .VideoPipController(this)
    }

    @Inject
    lateinit var settingsDataStore: SettingsDataStore

    @Inject
    lateinit var sessionManager: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        videoPip.attach()
        enableEdgeToEdge()
        lifecycleScope.launch {
            // A restored NavHost can reopen a protected screen without going through Splash.
            // Restore credentials before its ViewModels capture authentication headers.
            if (sessionManager.current() == null) sessionManager.restore()
            showContent()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        videoPip.onUserLeaveHint()
    }

    override fun onPictureInPictureModeChanged(
        inPictureInPictureMode: Boolean,
        newConfig: android.content.res.Configuration,
    ) {
        super.onPictureInPictureModeChanged(inPictureInPictureMode, newConfig)
        videoPip.onModeChanged(inPictureInPictureMode)
    }

    override fun onDestroy() {
        videoPip.close()
        super.onDestroy()
    }

    private fun showContent() {
        setContent {
            val session by sessionManager.session.collectAsStateWithLifecycle()
            val settings by settingsDataStore.settings.collectAsStateWithLifecycle(
                initialValue = AppSettings(),
            )
            JellyPilotTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
            ) {
                JellyPilotNavHost(sessionKey = session?.let { "${it.serverUrl}|${it.userId}" })
            }
        }
    }
}
