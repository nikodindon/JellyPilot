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
    fun `loads detail and similar items`() =
        runTest {
            every { getItemDetail.cached(ITEM_ID) } returns flowOf(null)
            coEvery { getItemDetail(ITEM_ID) } returns AppResult.Success(ItemDetail(item, listOf(similar)))

            val viewModel = DetailViewModel(SavedStateHandle(mapOf("itemId" to ITEM_ID)), getItemDetail)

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

            val viewModel = DetailViewModel(SavedStateHandle(mapOf("itemId" to ITEM_ID)), getItemDetail)

            val state = viewModel.state.value
            assertEquals(AppError.Network, state.error)
            assertEquals(item, state.item)
            assertFalse(state.isLoading)
        }

    private companion object {
        const val ITEM_ID = "item-id"
    }
}
