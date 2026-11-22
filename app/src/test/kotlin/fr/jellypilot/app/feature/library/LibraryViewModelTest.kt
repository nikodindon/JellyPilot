package fr.jellypilot.app.feature.library

import fr.jellypilot.app.MainDispatcherExtension
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.LibraryRepository
import fr.jellypilot.app.domain.model.CollectionType
import fr.jellypilot.app.domain.model.MediaLibrary
import fr.jellypilot.app.domain.usecase.GetLibrariesUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@ExtendWith(MainDispatcherExtension::class)
class LibraryViewModelTest {
    private val getLibraries = mockk<GetLibrariesUseCase>()
    private val libraryRepository = mockk<LibraryRepository>()

    private val movies = MediaLibrary("movies", "Films", CollectionType.Movies)
    private val shows = MediaLibrary("shows", "Séries", CollectionType.TvShows)

    @Test
    fun `prefers the movie library when loading`() =
        runTest {
            every { libraryRepository.pagingSource(any()) } returns mockk(relaxed = true)
            coEvery { getLibraries() } returns AppResult.Success(listOf(shows, movies))

            val viewModel = LibraryViewModel(getLibraries, libraryRepository)

            val state = viewModel.state.value
            assertFalse(state.isLoadingLibraries)
            assertEquals(listOf(shows, movies), state.libraries)
            assertEquals(movies, state.selected)
            assertNull(state.error)
        }

    @Test
    fun `selects another library and exposes a failure`() =
        runTest {
            every { libraryRepository.pagingSource(any()) } returns mockk(relaxed = true)
            coEvery { getLibraries() } returns AppResult.Success(listOf(movies, shows))
            val viewModel = LibraryViewModel(getLibraries, libraryRepository)

            viewModel.selectLibrary(shows)

            assertEquals(shows, viewModel.state.value.selected)
        }

    @Test
    fun `keeps libraries empty on error`() =
        runTest {
            coEvery { getLibraries() } returns AppResult.Failure(AppError.Network)

            val viewModel = LibraryViewModel(getLibraries, libraryRepository)

            assertEquals(emptyList<MediaLibrary>(), viewModel.state.value.libraries)
            assertEquals(AppError.Network, viewModel.state.value.error)
        }
}
