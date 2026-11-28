package fr.jellypilot.app.feature.detail

import androidx.lifecycle.SavedStateHandle
import fr.jellypilot.app.MainDispatcherExtension
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import fr.jellypilot.app.domain.usecase.GetItemDetailUseCase
import fr.jellypilot.app.domain.usecase.ItemDetail
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@ExtendWith(MainDispatcherExtension::class)
class DetailViewModelTest {
    private val getItemDetail = mockk<GetItemDetailUseCase>()
    private val item = MediaItem(id = ITEM_ID, name = "Dune", kind = MediaKind.Movie)
    private val similar = MediaItem(id = "similar", name = "Arrival", kind = MediaKind.Movie)

    @Test
    fun `updates favorite only after success and preserves state on failure`() =
        runTest {
            val repository = mockk<fr.jellypilot.app.data.repository.ItemRepository>()
            every { getItemDetail.cached(ITEM_ID) } returns flowOf(null)
            coEvery { getItemDetail(ITEM_ID) } returns AppResult.Success(ItemDetail(item, emptyList()))
            coEvery { repository.setFavorite(ITEM_ID, true) } returns AppResult.Success(item.copy(favorite = true))
            coEvery { repository.setPlayed(ITEM_ID, true) } returns AppResult.Failure(AppError.Network)
            val vm = DetailViewModel(SavedStateHandle(mapOf("itemId" to ITEM_ID)), getItemDetail, repository)
            vm.toggleFavorite()
            assertEquals(
                true,
                vm.state.value.item
                    ?.favorite,
            )
            vm.togglePlayed()
            assertEquals(
                false,
                vm.state.value.item
                    ?.played,
            )
            assertEquals(AppError.Network, vm.state.value.actionError)
            assertFalse(vm.state.value.updating)
        }

    @Test
    fun `loads seasons and retries failed children request`() =
        runTest {
            val repository = mockk<fr.jellypilot.app.data.repository.ItemRepository>()
            val series = item.copy(kind = MediaKind.Series)
            val season = item.copy(id = "season", kind = MediaKind.Season)
            every { getItemDetail.cached(ITEM_ID) } returns flowOf(null)
            coEvery { getItemDetail(ITEM_ID) } returns AppResult.Success(ItemDetail(series, emptyList()))
            coEvery { repository.children(ITEM_ID) } returns AppResult.Failure(AppError.Network)
            val viewModel = DetailViewModel(SavedStateHandle(mapOf("itemId" to ITEM_ID)), getItemDetail, repository)
            assertEquals(AppError.Network, viewModel.state.value.childrenError)
            coEvery { repository.children(ITEM_ID) } returns AppResult.Success(listOf(season))
            viewModel.loadChildren()
            assertEquals(listOf(season), viewModel.state.value.children)
            assertEquals(null, viewModel.state.value.childrenError)
            assertFalse(viewModel.state.value.childrenLoading)
        }

    @Test
    fun `loads detail and similar items`() =
        runTest {
            every { getItemDetail.cached(ITEM_ID) } returns flowOf(null)
            coEvery { getItemDetail(ITEM_ID) } returns AppResult.Success(ItemDetail(item, listOf(similar)))

            val viewModel = DetailViewModel(SavedStateHandle(mapOf("itemId" to ITEM_ID)), getItemDetail, mockk())

            val state = viewModel.state.value
            assertFalse(state.isLoading)
            assertEquals(item, state.item)
            assertEquals(listOf(similar), state.similar)
        }

    @Test
    fun `keeps cached content visible when the network fails`() =
        runTest {
            every { getItemDetail.cached(ITEM_ID) } returns flowOf(item)
            coEvery { getItemDetail(ITEM_ID) } returns AppResult.Failure(AppError.Network)

            val viewModel = DetailViewModel(SavedStateHandle(mapOf("itemId" to ITEM_ID)), getItemDetail, mockk())

            val state = viewModel.state.value
            assertEquals(AppError.Network, state.error)
            assertEquals(item, state.item)
            assertFalse(state.isLoading)
        }

    private companion object {
        const val ITEM_ID = "item-id"
    }
}
