package fr.jellypilot.app.feature.library

import androidx.lifecycle.SavedStateHandle
import fr.jellypilot.app.MainDispatcherExtension
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.FederatedCatalogRepository
import fr.jellypilot.app.domain.model.CollectionType
import fr.jellypilot.app.domain.model.MediaLibrary
import fr.jellypilot.app.domain.model.SearchAccount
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
class FederatedLibraryViewModelTest {
    private val first = SearchAccount("https://one.example", "alice", "One", "Alice")
    private val other = first.copy(userId = "bob", userName = "Bob")
    private val library = MediaLibrary("same-id", "Films", CollectionType.Movies)
    private val repository =
        mockk<FederatedCatalogRepository> {
            coEvery { accounts() } returns listOf(first, other)
            every { isActive(any()) } answers { firstArg<SearchAccount>() == first }
        }

    @Test
    fun `active mode makes no federated requests`() =
        runTest {
            FederatedLibraryViewModel(repository, SavedStateHandle())
            advanceUntilIdle()
            coVerify(exactly = 0) { repository.accounts() }
        }

    @Test
    fun `sources load independently and retry only the failed account`() =
        runTest {
            coEvery { repository.libraries(first) } returns AppResult.Success(listOf(library))
            coEvery { repository.libraries(other) } coAnswers {
                delay(1000)
                AppResult.Failure(AppError.Network)
            }
            val vm = FederatedLibraryViewModel(repository, SavedStateHandle())
            vm.selectAll(true)
            advanceTimeBy(500)
            assertEquals(
                listOf(library),
                vm.state.value.sources
                    .first()
                    .libraries,
            )
            assertTrue(
                vm.state.value.sources
                    .last()
                    .loading,
            )
            advanceUntilIdle()
            coEvery { repository.libraries(other) } returns AppResult.Success(listOf(library))
            vm.retry(other.key)
            advanceUntilIdle()
            assertEquals(2, vm.state.value.sources.size)
            assertEquals(
                listOf(library),
                vm.state.value.sources
                    .last()
                    .libraries,
            )
            coVerify(exactly = 1) { repository.libraries(first) }
            coVerify(exactly = 0) { repository.activate(any()) }
        }

    @Test
    fun `refresh preserves failed account rows and removes forgotten accounts`() =
        runTest {
            coEvery { repository.libraries(any()) } returns AppResult.Success(listOf(library))
            val vm = FederatedLibraryViewModel(repository, SavedStateHandle(mapOf("libraryAllServers" to true)))
            advanceUntilIdle()
            coEvery { repository.accounts() } returns listOf(first)
            coEvery { repository.libraries(first) } returns AppResult.Failure(AppError.Unauthorized)
            vm.refresh()
            advanceUntilIdle()
            assertEquals(1, vm.state.value.sources.size)
            assertEquals(
                listOf(library),
                vm.state.value.sources
                    .single()
                    .libraries,
            )
            assertEquals(
                AppError.Unauthorized,
                vm.state.value.sources
                    .single()
                    .error,
            )
        }

    @Test
    fun `timeout does not block another source`() =
        runTest {
            coEvery { repository.libraries(first) } coAnswers {
                delay(60_000)
                AppResult.Success(emptyList())
            }
            coEvery { repository.libraries(other) } returns AppResult.Success(listOf(library))
            val vm = FederatedLibraryViewModel(repository, SavedStateHandle())
            vm.selectAll(true)
            advanceUntilIdle()
            assertFalse(vm.state.value.loading)
            assertEquals(
                AppError.Network,
                vm.state.value.sources
                    .first()
                    .error,
            )
            assertEquals(
                listOf(library),
                vm.state.value.sources
                    .last()
                    .libraries,
            )
        }

    @Test
    fun `leaving cancels requests and clears stale sources`() =
        runTest {
            coEvery { repository.libraries(any()) } coAnswers {
                delay(1000)
                AppResult.Success(listOf(library))
            }
            val saved = SavedStateHandle()
            val vm = FederatedLibraryViewModel(repository, saved)
            vm.selectAll(true)
            advanceTimeBy(100)
            vm.selectAll(false)
            advanceUntilIdle()
            assertFalse(vm.state.value.loading)
            assertTrue(
                vm.state.value.sources
                    .isEmpty(),
            )
            assertEquals(false, saved.get<Boolean>("libraryAllServers"))
        }

    @Test
    fun `same library id on a different user requires confirmation and verified activation`() =
        runTest {
            val vm = FederatedLibraryViewModel(repository, SavedStateHandle())
            val selection = ScopedLibrary(other, library)
            vm.open(selection)
            assertEquals(selection, vm.state.value.pending)
            assertNull(vm.state.value.opened)
            coVerify(exactly = 0) { repository.activate(any()) }
            coEvery { repository.activate(other) } returns AppResult.Failure(AppError.Unauthorized)
            vm.confirmOpen()
            advanceUntilIdle()
            assertTrue(vm.state.value.openError)
            assertNull(vm.state.value.opened)
            coEvery { repository.activate(other) } returns AppResult.Success(Unit)
            vm.confirmOpen()
            advanceUntilIdle()
            assertEquals(selection, vm.state.value.opened)
            assertTrue(vm.state.value.switchedAccount)
        }

    @Test
    fun `cancel never changes account and active selection opens directly`() =
        runTest {
            val vm = FederatedLibraryViewModel(repository, SavedStateHandle())
            vm.open(ScopedLibrary(other, library))
            vm.dismissOpen()
            assertNull(vm.state.value.pending)
            vm.open(ScopedLibrary(first, library))
            assertEquals(
                first,
                vm.state.value.opened
                    ?.account,
            )
            assertFalse(vm.state.value.switchedAccount)
            coVerify(exactly = 0) { repository.activate(any()) }
        }
}
