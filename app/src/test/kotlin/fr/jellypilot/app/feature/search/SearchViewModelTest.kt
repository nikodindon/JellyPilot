package fr.jellypilot.app.feature.search

import androidx.lifecycle.SavedStateHandle
import fr.jellypilot.app.MainDispatcherExtension
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.FederatedCatalogRepository
import fr.jellypilot.app.data.repository.LibraryPage
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import fr.jellypilot.app.domain.model.SearchAccount
import fr.jellypilot.app.domain.model.SearchHit
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcherExtension::class)
class SearchViewModelTest {
    private val account = SearchAccount("https://one.example", "user", "One", "Alice")
    private val other = SearchAccount("https://two.example", "user", "Two", "Bob")
    private val repository =
        mockk<FederatedCatalogRepository> {
            coEvery { accounts() } returns listOf(account)
            every { isActive(any()) } answers { firstArg<SearchAccount>() == account }
        }
    private val settings =
        mockk<fr.jellypilot.app.core.datastore.SettingsDataStore> {
            every { searchHistory } returns flowOf(emptyList())
        }
    private val item = MediaItem("1", "Album", MediaKind.Album)

    @Test
    fun `identical item ids from different servers remain separate and pagination is per source`() =
        runTest {
            coEvery { repository.accounts() } returns listOf(account, other)
            coEvery { repository.search(account, "album", null, 0, any()) } returns
                AppResult.Success(LibraryPage(listOf(item), 2))
            coEvery { repository.search(other, "album", null, 0, any()) } returns
                AppResult.Success(LibraryPage(listOf(item), 1))
            coEvery { repository.search(account, "album", null, 1, any()) } returns
                AppResult.Success(LibraryPage(listOf(item.copy(id = "2")), 2))
            val vm = SearchViewModel(repository, SavedStateHandle(), settings)
            vm.selectAccount(null)
            vm.setQuery("album")
            advanceUntilIdle()
            assertEquals(2, vm.state.value.items.size)
            assertEquals(
                2,
                vm.state.value.items
                    .map { it.key }
                    .distinct()
                    .size,
            )
            vm.loadMore()
            advanceUntilIdle()
            assertEquals(3, vm.state.value.items.size)
            assertFalse(vm.state.value.hasMore)
            coVerify(exactly = 1) { repository.search(other, "album", null, 0, any()) }
        }

    @Test
    fun `a slow failed server does not hide successful results and can be retried independently`() =
        runTest {
            coEvery { repository.accounts() } returns listOf(account, other)
            coEvery { repository.search(account, any(), any(), 0, any()) } returns
                AppResult.Success(LibraryPage(listOf(item), 1))
            coEvery { repository.search(other, any(), any(), 0, any()) } coAnswers {
                kotlinx.coroutines.delay(2000)
                AppResult.Failure(AppError.Network)
            }
            val vm = SearchViewModel(repository, SavedStateHandle(), settings)
            vm.selectAccount(null)
            vm.setQuery("album")
            advanceTimeBy(1000)
            assertEquals(listOf(SearchHit(account, item)), vm.state.value.items)
            advanceUntilIdle()
            assertEquals(
                AppError.Network,
                vm.state.value.sources
                    .single { it.account == other }
                    .error,
            )
            coEvery { repository.search(other, any(), any(), 0, any()) } returns
                AppResult.Success(LibraryPage(listOf(item), 1))
            vm.retrySource(other.key)
            advanceUntilIdle()
            assertEquals(2, vm.state.value.items.size)
            coVerify(exactly = 1) { repository.search(account, any(), any(), any(), any()) }
        }

    @Test
    fun `single account scope never queries other accounts and blank input cancels results`() =
        runTest {
            coEvery { repository.accounts() } returns listOf(account, other)
            coEvery { repository.search(account, any(), any(), any(), any()) } coAnswers {
                kotlinx.coroutines.delay(2000)
                AppResult.Success(LibraryPage(listOf(item), 1))
            }
            val vm = SearchViewModel(repository, SavedStateHandle(), settings)
            vm.setQuery("album")
            advanceTimeBy(500)
            vm.setQuery("")
            advanceUntilIdle()
            assertEquals(emptyList<SearchHit>(), vm.state.value.items)
            coVerify(exactly = 0) { repository.search(other, any(), any(), any(), any()) }
        }

    @Test
    fun `remote hit requires confirmation and failed activation never opens it`() =
        runTest {
            val vm = SearchViewModel(repository, SavedStateHandle(), settings)
            val hit = SearchHit(other, item)
            vm.open(hit)
            advanceUntilIdle()
            assertEquals(hit, vm.state.value.pendingHit)
            coVerify(exactly = 0) { repository.activate(any()) }
            coEvery { repository.activate(other) } returns AppResult.Failure(AppError.Unauthorized)
            vm.confirmOpen()
            advanceUntilIdle()
            assertEquals(null, vm.state.value.openedHit)
            assertEquals(true, vm.state.value.openError)
            coEvery { repository.activate(other) } returns AppResult.Success(Unit)
            vm.confirmOpen()
            advanceUntilIdle()
            assertEquals(hit, vm.state.value.openedHit)
            assertEquals(true, vm.state.value.switchedAccount)
        }

    @Test
    fun `debounces input and clears results when query is blank`() =
        runTest {
            coEvery { repository.search(account, "album", null, 0, any()) } returns
                AppResult.Success(LibraryPage(listOf(item), 1))
            val vm = SearchViewModel(repository, SavedStateHandle(), settings)
            vm.setQuery("al")
            vm.setQuery("album")
            advanceUntilIdle()
            assertEquals(listOf(SearchHit(account, item)), vm.state.value.items)
            coVerify(exactly = 0) { repository.search(any(), "al", any(), any(), any()) }
            vm.setQuery(" ")
            assertEquals(emptyList<SearchHit>(), vm.state.value.items)
            assertFalse(vm.state.value.loading)
        }

    @Test
    fun `filters and paginates results`() =
        runTest {
            coEvery { repository.search(account, "album", null, 0, any()) } returns
                AppResult.Success(LibraryPage(listOf(item), 2))
            val second = item.copy(id = "2")
            coEvery { repository.search(account, "album", null, 1, any()) } returns
                AppResult.Success(LibraryPage(listOf(second), 2))
            coEvery { repository.search(account, "album", MediaKind.Audio, 0, any()) } returns
                AppResult.Success(LibraryPage(emptyList(), 0))
            val vm = SearchViewModel(repository, SavedStateHandle(), settings)
            vm.setQuery("album")
            advanceUntilIdle()
            vm.loadMore()
            advanceUntilIdle()
            assertEquals(listOf(SearchHit(account, item), SearchHit(account, second)), vm.state.value.items)
            vm.setKind(MediaKind.Audio)
            advanceUntilIdle()
            assertEquals(emptyList<SearchHit>(), vm.state.value.items)
            assertEquals(MediaKind.Audio, vm.state.value.kind)
        }

    @Test
    fun `retries network errors`() =
        runTest {
            coEvery { repository.search(any(), any(), any(), any(), any()) } returns AppResult.Failure(AppError.Network)
            val vm = SearchViewModel(repository, SavedStateHandle(), settings)
            vm.setQuery("album")
            advanceUntilIdle()
            assertEquals(AppError.Network, vm.state.value.error)
            coEvery { repository.search(any(), any(), any(), any(), any()) } returns
                AppResult.Success(LibraryPage(listOf(item), 1))
            vm.search()
            advanceUntilIdle()
            assertEquals(null, vm.state.value.error)
            assertEquals(listOf(SearchHit(account, item)), vm.state.value.items)
        }
}
