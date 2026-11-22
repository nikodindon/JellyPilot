package fr.jellypilot.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import fr.jellypilot.app.core.datastore.AppSettings
import fr.jellypilot.app.core.datastore.SettingsDataStore
import fr.jellypilot.app.core.designsystem.theme.JellyPilotTheme
import fr.jellypilot.app.core.navigation.JellyPilotNavHost
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var settingsDataStore: SettingsDataStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by settingsDataStore.settings.collectAsStateWithLifecycle(
                initialValue = AppSettings(),
            )
            JellyPilotTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
            ) {
                JellyPilotNavHost()
            }
        }
    }
}
