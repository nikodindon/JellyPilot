package fr.jellypilot.app.feature.home

import fr.jellypilot.app.MainDispatcherExtension
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.domain.model.HomeData
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import fr.jellypilot.app.domain.usecase.GetHomeRowsUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@ExtendWith(MainDispatcherExtension::class)
class HomeViewModelTest {
    private val getHomeRows = mockk<GetHomeRowsUseCase>()
    private val sessionManager = mockk<SessionManager>()

    private val item = MediaItem(id = "1", name = "Dune", kind = MediaKind.Movie)
    private val home = HomeData(hero = item, resume = listOf(item), latest = listOf(item))

    @Test
    fun `loads the home rows and user name`() =
        runTest {
            every { sessionManager.current() } returns session()
            coEvery { getHomeRows() } returns AppResult.Success(home)

            val viewModel = HomeViewModel(getHomeRows, sessionManager)

            val state = viewModel.state.value
            assertFalse(state.isLoading)
            assertEquals("demo", state.userName)
            assertEquals("jellyfin", state.serverName)
            assertEquals(home, state.data)
        }

    @Test
    fun `exposes a retryable error when every row fails`() =
        runTest {
            every { sessionManager.current() } returns session()
            coEvery { getHomeRows() } returns AppResult.Failure(AppError.Network)

            val viewModel = HomeViewModel(getHomeRows, sessionManager)

            val state = viewModel.state.value
            assertFalse(state.isLoading)
            assertEquals(AppError.Network, state.error)
            assertEquals(null, state.data)
            assertNotNull(viewModel.state.value)
        }

    private fun session() =
        Session(
            serverUrl = "http://127.0.0.1:8096",
            serverName = "jellyfin",
            serverVersion = "10.11.11",
            userId = "user-id",
            userName = "demo",
            deviceId = "device-id",
            token = "token",
        )
}
