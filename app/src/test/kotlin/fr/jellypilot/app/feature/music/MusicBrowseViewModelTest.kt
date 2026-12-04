package fr.jellypilot.app.feature.music

import androidx.lifecycle.SavedStateHandle
import fr.jellypilot.app.MainDispatcherExtension
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.LibraryPage
import fr.jellypilot.app.data.repository.MusicBrowseRepository
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcherExtension::class)
class MusicBrowseViewModelTest {
    private val repository = mockk<MusicBrowseRepository>()
    private val artist = MediaItem("artist", "Artist", MediaKind.Other)

    @Test
    fun `artist searches debounce and retain library scope`() =
        runTest {
            coEvery { repository.page("library", null, "", 0, any()) } returns
                AppResult.Success(LibraryPage(emptyList(), 0))
            coEvery { repository.page("library", null, "Artist", 0, any()) } returns
                AppResult.Success(LibraryPage(listOf(artist), 1))
            val vm = MusicBrowseViewModel(repository, SavedStateHandle(mapOf("libraryId" to "library")))
            vm.setQuery("Ar")
            vm.setQuery("Artist")
            advanceUntilIdle()
            assertEquals(listOf(artist), vm.state.value.items)
            coVerify(exactly = 0) { repository.page(any(), any(), "Ar", any(), any()) }
        }

    @Test
    fun `pagination consumes raw offsets even if a page includes duplicate ids`() =
        runTest {
            coEvery { repository.page("library", "artist", "", 0, any()) } returns
                AppResult.Success(LibraryPage(listOf(artist, artist), 3))
            coEvery { repository.page("library", "artist", "", 2, any()) } returns
                AppResult.Success(LibraryPage(listOf(artist.copy(id = "second")), 3))
            val vm =
                MusicBrowseViewModel(
                    repository,
                    SavedStateHandle(
                        mapOf(
                            "libraryId" to "library",
                            "artistId" to "artist",
                        ),
                    ),
                )
            advanceUntilIdle()
            vm.loadMore()
            advanceUntilIdle()
            assertEquals(2, vm.state.value.items.size)
            assertTrue(vm.state.value.ended)
        }

    @Test
    fun `retry retains prior pages and an empty page ends pagination`() =
        runTest {
            coEvery { repository.page(any(), any(), "", 0, any()) } returns
                AppResult.Success(LibraryPage(listOf(artist), 5))
            coEvery { repository.page(any(), any(), "", 1, any()) } returns AppResult.Failure(AppError.Network)
            val vm = MusicBrowseViewModel(repository, SavedStateHandle(mapOf("libraryId" to "library")))
            advanceUntilIdle()
            vm.loadMore()
            advanceUntilIdle()
            assertEquals(listOf(artist), vm.state.value.items)
            coEvery { repository.page(any(), any(), "", 1, any()) } returns
                AppResult.Success(LibraryPage(emptyList(), 5))
            vm.loadMore()
            advanceUntilIdle()
            assertTrue(vm.state.value.ended)
        }
}
