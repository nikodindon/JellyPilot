package fr.jellypilot.app.feature.library

import androidx.lifecycle.SavedStateHandle
import fr.jellypilot.app.MainDispatcherExtension
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.LibraryRepository
import fr.jellypilot.app.domain.model.CollectionType
import fr.jellypilot.app.domain.model.MediaLibrary
import fr.jellypilot.app.domain.usecase.GetLibrariesUseCase
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcherExtension::class)
class LibrarySelectionTest {
    private val movies = MediaLibrary("movies", "Films", CollectionType.Movies)
    private val music = MediaLibrary("music", "Musiques", CollectionType.Music)

    private fun viewModel(id: String): LibraryViewModel {
        val repository =
            mockk<LibraryRepository> {
                coEvery { libraries() } returns AppResult.Success(listOf(movies, music))
            }
        return LibraryViewModel(
            GetLibrariesUseCase(repository),
            repository,
            mockk(),
            SavedStateHandle(
                mapOf(
                    "libraryId" to id,
                ),
            ),
        )
    }

    @Test
    fun `requested library wins over preferred movie library`() =
        runTest {
            val vm = viewModel("music")
            advanceUntilIdle()
            assertEquals(music, vm.state.value.selected)
        }

    @Test
    fun `missing requested library never silently opens a different library`() =
        runTest {
            val vm = viewModel("removed")
            advanceUntilIdle()
            assertNull(vm.state.value.selected)
            assertEquals(AppError.NotFound, vm.state.value.error)
        }
}
