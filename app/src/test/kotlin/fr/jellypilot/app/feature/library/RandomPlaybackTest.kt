package fr.jellypilot.app.feature.library

import fr.jellypilot.app.MainDispatcherExtension
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.ItemRepository
import fr.jellypilot.app.data.repository.LibraryRepository
import fr.jellypilot.app.domain.model.CollectionType
import fr.jellypilot.app.domain.model.LibraryOptions
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import fr.jellypilot.app.domain.model.MediaLibrary
import fr.jellypilot.app.domain.usecase.GetLibrariesUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@ExtendWith(MainDispatcherExtension::class)
class RandomPlaybackTest {
    private val getLibraries = mockk<GetLibrariesUseCase>()
    private val libraries = mockk<LibraryRepository>()
    private val items = mockk<ItemRepository>()
    private val library = MediaLibrary("library", "Films", CollectionType.Movies)

    private fun viewModel(): LibraryViewModel {
        coEvery { getLibraries() } returns AppResult.Success(listOf(library))
        return LibraryViewModel(getLibraries, libraries, items)
    }

    @Test
    fun `passes library filters and consumes a random selection once`() =
        runTest {
            val selected = MediaItem("film", "Movie", MediaKind.Movie)
            val options = LibraryOptions(favoritesOnly = true, unplayedOnly = true)
            coEvery { items.randomPlayable(library.id, options) } returns AppResult.Success(selected)
            val vm = viewModel()
            vm.setOptions(options)
            vm.playRandom()
            assertEquals(selected, vm.state.value.randomItem)
            assertFalse(vm.state.value.randomLoading)
            vm.consumeRandom()
            assertNull(vm.state.value.randomItem)
        }

    @Test
    fun `ignores selection after changing libraries and prevents double requests`() =
        runTest {
            val pending = CompletableDeferred<AppResult<MediaItem>>()
            coEvery { items.randomPlayable(any(), any()) } coAnswers { pending.await() }
            val vm = viewModel()
            vm.playRandom()
            vm.playRandom()
            vm.selectLibrary(library.copy(id = "other"))
            pending.complete(AppResult.Success(MediaItem("film", "Movie", MediaKind.Movie)))
            assertNull(vm.state.value.randomItem)
            coVerify(exactly = 1) { items.randomPlayable(any(), any()) }
        }

    @Test
    fun `shows empty selection errors without navigating`() =
        runTest {
            coEvery { items.randomPlayable(any(), any()) } returns AppResult.Failure(AppError.NotFound)
            val vm = viewModel()
            vm.playRandom()
            assertEquals(AppError.NotFound, vm.state.value.randomError)
            assertFalse(vm.state.value.randomLoading)
            assertNull(vm.state.value.randomItem)
        }
}
