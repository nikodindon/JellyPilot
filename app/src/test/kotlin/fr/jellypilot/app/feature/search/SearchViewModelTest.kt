package fr.jellypilot.app.feature.search

import androidx.lifecycle.SavedStateHandle
import fr.jellypilot.app.MainDispatcherExtension
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.ItemRepository
import fr.jellypilot.app.data.repository.LibraryPage
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcherExtension::class)
class SearchViewModelTest {
    private val repository = mockk<ItemRepository>()
    private val settings =
        mockk<fr.jellypilot.app.core.datastore.SettingsDataStore> {
            every { searchHistory } returns flowOf(emptyList())
        }
    private val item = MediaItem("1", "Album", MediaKind.Album)

    @Test
    fun `debounces input and clears results when query is blank`() =
        runTest {
            coEvery { repository.search("album", null, 0, any()) } returns
                AppResult.Success(LibraryPage(listOf(item), 1))
            val vm = SearchViewModel(repository, SavedStateHandle(), settings)
            vm.setQuery("al")
            vm.setQuery("album")
            advanceUntilIdle()
            assertEquals(listOf(item), vm.state.value.items)
            coVerify(exactly = 0) { repository.search("al", any(), any(), any()) }
            vm.setQuery(" ")
            assertEquals(emptyList<MediaItem>(), vm.state.value.items)
            assertFalse(vm.state.value.loading)
        }

    @Test
    fun `filters and paginates results`() =
        runTest {
            coEvery { repository.search("album", null, 0, any()) } returns
                AppResult.Success(LibraryPage(listOf(item), 2))
            val second = item.copy(id = "2")
            coEvery { repository.search("album", null, 1, any()) } returns
                AppResult.Success(LibraryPage(listOf(second), 2))
            coEvery { repository.search("album", MediaKind.Audio, 0, any()) } returns
                AppResult.Success(LibraryPage(emptyList(), 0))
            val vm = SearchViewModel(repository, SavedStateHandle(), settings)
            vm.setQuery("album")
            advanceUntilIdle()
            vm.loadMore()
            advanceUntilIdle()
            assertEquals(listOf(item, second), vm.state.value.items)
            vm.setKind(MediaKind.Audio)
            advanceUntilIdle()
            assertEquals(emptyList<MediaItem>(), vm.state.value.items)
            assertEquals(MediaKind.Audio, vm.state.value.kind)
        }

    @Test
    fun `retries network errors`() =
        runTest {
            coEvery { repository.search(any(), any(), any(), any()) } returns AppResult.Failure(AppError.Network)
            val vm = SearchViewModel(repository, SavedStateHandle(), settings)
            vm.setQuery("album")
            advanceUntilIdle()
            assertEquals(AppError.Network, vm.state.value.error)
            coEvery { repository.search(any(), any(), any(), any()) } returns
                AppResult.Success(LibraryPage(listOf(item), 1))
            vm.search()
            advanceUntilIdle()
            assertEquals(null, vm.state.value.error)
            assertEquals(listOf(item), vm.state.value.items)
        }
}
