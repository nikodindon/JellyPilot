package fr.jellypilot.app.feature.auth

import fr.jellypilot.app.MainDispatcherExtension
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.datastore.AppSettings
import fr.jellypilot.app.core.datastore.SettingsDataStore
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.data.repository.AuthRepository
import fr.jellypilot.app.domain.usecase.SignInUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@ExtendWith(MainDispatcherExtension::class)
class LoginViewModelTest {
    private val settings = mockk<SettingsDataStore>()
    private val authRepository = mockk<AuthRepository>()
    private val signInUseCase = mockk<SignInUseCase>()

    private val session =
        Session(
            serverUrl = SERVER_URL,
            serverName = "jellyfin",
            serverVersion = "10.11.11",
            userId = "user-id",
            userName = "demo",
            deviceId = "device-id",
            token = "token",
        )

    @BeforeEach
    fun setUp() {
        coEvery { settings.current() } returns
            AppSettings(
                serverUrl = SERVER_URL,
                serverName = "jellyfin",
                serverVersion = "10.11.11",
            )
        coEvery { authRepository.publicUsers(any()) } returns AppResult.Success(emptyList())
        coEvery { authRepository.quickConnectEnabled(any()) } returns false
    }

    @Test
    fun `loads the selected server and signs in with credentials`() =
        runTest {
            coEvery { signInUseCase(any(), any(), any(), any()) } returns AppResult.Success(session)
            val viewModel = LoginViewModel(settings, authRepository, signInUseCase)

            assertEquals(SERVER_URL, viewModel.state.value.serverUrl)
            assertFalse(viewModel.state.value.serverMissing)

            viewModel.onUsernameChange("demo")
            viewModel.onPasswordChange("secret")
            viewModel.signIn()

            assertTrue(viewModel.state.value.isSignedIn)
            assertFalse(viewModel.state.value.isSubmitting)
            coVerify(exactly = 1) { signInUseCase(SERVER_URL, any(), "demo", "secret") }
        }

    @Test
    fun `maps invalid credentials to a clear login error`() =
        runTest {
            coEvery { signInUseCase(any(), any(), any(), any()) } returns
                AppResult.Failure(AppError.Unauthorized)
            val viewModel = LoginViewModel(settings, authRepository, signInUseCase)

            viewModel.onUsernameChange("demo")
            viewModel.onPasswordChange("wrong")
            viewModel.signIn()

            assertEquals(LoginError.Credentials, viewModel.state.value.error)
            assertFalse(viewModel.state.value.isSignedIn)
        }

    @Test
    fun `does not submit without a username`() =
        runTest {
            val viewModel = LoginViewModel(settings, authRepository, signInUseCase)

            viewModel.signIn()

            assertFalse(viewModel.state.value.isSubmitting)
            coVerify(exactly = 0) { signInUseCase(any(), any(), any(), any()) }
        }

    private companion object {
        const val SERVER_URL = "http://127.0.0.1:8096"
    }
}
