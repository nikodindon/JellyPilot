package fr.jellypilot.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.datastore.AppSettings
import fr.jellypilot.app.core.datastore.SettingsDataStore
import fr.jellypilot.app.core.designsystem.theme.JellyPilotTheme
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.data.repository.AuthRepository
import fr.jellypilot.app.domain.usecase.SignInUseCase
import fr.jellypilot.app.feature.auth.LoginScreen
import fr.jellypilot.app.feature.auth.LoginViewModel
import io.mockk.coEvery
import io.mockk.mockk
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LoginFlowTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val settings = mockk<SettingsDataStore>()
    private val authRepository = mockk<AuthRepository>()
    private val signInUseCase = mockk<SignInUseCase>()

    private var signedIn = false

    @Test
    fun credentialsSubmitSignsIn() {
        coEvery { settings.current() } returns
            AppSettings(
                serverUrl = "http://127.0.0.1:8096",
                serverName = "jellyfin",
                serverVersion = "10.11.11",
            )
        coEvery { authRepository.publicUsers(any()) } returns AppResult.Success(emptyList())
        coEvery { authRepository.quickConnectEnabled(any()) } returns false
        coEvery { signInUseCase(any(), any(), any(), any()) } returns
            AppResult.Success(
                Session(
                    serverUrl = "http://127.0.0.1:8096",
                    serverName = "jellyfin",
                    serverVersion = "10.11.11",
                    userId = "user-id",
                    userName = "demo",
                    deviceId = "device-id",
                    token = "token",
                ),
            )

        val viewModel = LoginViewModel(settings, authRepository, signInUseCase)
        composeRule.setContent {
            JellyPilotTheme {
                LoginScreen(
                    onSignedIn = { signedIn = true },
                    onBack = {},
                    viewModel = viewModel,
                )
            }
        }

        composeRule.waitUntil(5_000) {
            viewModel.state.value.serverUrl
                .isNotBlank()
        }

        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("demo")
        composeRule.onAllNodes(hasSetTextAction())[1].performTextInput("secret")
        composeRule.onNodeWithText("Se connecter").performClick()

        composeRule.waitUntil(5_000) { signedIn }
        assertTrue(signedIn)
    }
}
