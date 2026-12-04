package fr.jellypilot.app.feature.home

import androidx.lifecycle.SavedStateHandle
import fr.jellypilot.app.MainDispatcherExtension
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.FederatedCatalogRepository
import fr.jellypilot.app.domain.model.FederatedHomeData
import fr.jellypilot.app.domain.model.HomeData
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import fr.jellypilot.app.domain.model.SearchAccount
import fr.jellypilot.app.domain.model.SearchHit
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcherExtension::class)
class FederatedHomeViewModelTest {
    private val first = SearchAccount("https://one.example", "alice", "One", "Alice")
    private val other = SearchAccount("https://two.example", "bob", "Two", "Bob")
    private val item = MediaItem("same-id", "Movie", MediaKind.Movie)
    private val data = FederatedHomeData(HomeData(latest = listOf(item)))
    private val repository =
        mockk<FederatedCatalogRepository> {
            coEvery { accounts() } returns listOf(first, other)
            every { isActive(any()) } answers { firstArg<SearchAccount>() == first }
        }

    @Test
    fun `active account mode does not request federated home rows`() =
        runTest {
            FederatedHomeViewModel(repository, SavedStateHandle())
            advanceUntilIdle()
            coVerify(exactly = 0) { repository.accounts() }
        }

    @Test
    fun `successful sources appear before a slow failure and retry remains per account`() =
        runTest {
            coEvery { repository.home(first) } returns AppResult.Success(data)
            coEvery { repository.home(other) } coAnswers {
                delay(1000)
                AppResult.Failure(AppError.Network)
            }
            val vm = FederatedHomeViewModel(repository, SavedStateHandle())
            vm.selectAll(true)
            advanceTimeBy(500)
            assertEquals(
                data.data,
                vm.state.value.sources
                    .first()
                    .data,
            )
            assertTrue(
                vm.state.value.sources
                    .last()
                    .loading,
            )
            advanceUntilIdle()
            coEvery { repository.home(other) } returns AppResult.Success(data)
            vm.retry(other.key)
            advanceUntilIdle()
            assertEquals(2, vm.state.value.sources.size)
            assertEquals(
                listOf(first, other),
                vm.state.value.sources
                    .map { it.account },
            )
            assertEquals(
                item.id,
                vm.state.value.sources
                    .last()
                    .data
                    ?.latest
                    ?.single()
                    ?.id,
            )
            coVerify(exactly = 1) { repository.home(first) }
            coVerify(exactly = 0) { repository.activate(any()) }
        }

    @Test
    fun `failed refresh preserves rows and removes accounts no longer saved`() =
        runTest {
            coEvery { repository.home(any()) } returns AppResult.Success(data)
            val vm = FederatedHomeViewModel(repository, SavedStateHandle(mapOf("homeAllServers" to true)))
            advanceUntilIdle()
            coEvery { repository.accounts() } returns listOf(first)
            coEvery { repository.home(first) } returns AppResult.Failure(AppError.Network)
            vm.refresh()
            advanceUntilIdle()
            assertEquals(1, vm.state.value.sources.size)
            assertEquals(
                data.data,
                vm.state.value.sources
                    .single()
                    .data,
            )
            assertEquals(
                AppError.Network,
                vm.state.value.sources
                    .single()
                    .error,
            )
        }

    @Test
    fun `leaving all server mode cancels stale loading results`() =
        runTest {
            coEvery { repository.home(any()) } coAnswers {
                delay(1000)
                AppResult.Success(data)
            }
            val vm = FederatedHomeViewModel(repository, SavedStateHandle())
            vm.selectAll(true)
            advanceTimeBy(100)
            vm.selectAll(false)
            advanceUntilIdle()
            assertFalse(vm.state.value.allServers)
            assertFalse(vm.state.value.loading)
            assertTrue(
                vm.state.value.sources
                    .all { it.data == null },
            )
        }

    @Test
    fun `remote home media requires verification before navigation`() =
        runTest {
            val vm = FederatedHomeViewModel(repository, SavedStateHandle())
            val hit = SearchHit(other, item)
            vm.open(hit)
            assertEquals(hit, vm.state.value.pendingHit)
            assertNull(vm.state.value.openedHit)
            coEvery { repository.activate(other) } returns AppResult.Failure(AppError.Unauthorized)
            vm.confirmOpen()
            advanceUntilIdle()
            assertTrue(vm.state.value.openError)
            assertNull(vm.state.value.openedHit)
            coEvery { repository.activate(other) } returns AppResult.Success(Unit)
            vm.confirmOpen()
            advanceUntilIdle()
            assertEquals(hit, vm.state.value.openedHit)
            assertTrue(vm.state.value.switchedAccount)
        }
}
