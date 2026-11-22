package fr.jellypilot.app.domain.usecase

import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.ItemRepository
import fr.jellypilot.app.domain.model.MediaItem
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

data class ItemDetail(
    val item: MediaItem,
    val similar: List<MediaItem>,
)

class GetItemDetailUseCase
    @Inject
    constructor(
        private val itemRepository: ItemRepository,
    ) {
        /** Cached detail emitted immediately while the network request runs. */
        fun cached(itemId: String): Flow<MediaItem?> = itemRepository.observeCachedDetail(itemId)

        suspend operator fun invoke(itemId: String): AppResult<ItemDetail> =
            coroutineScope {
                val detail = async { itemRepository.detail(itemId) }
                val similar = async { itemRepository.similar(itemId) }

                when (val item = detail.await()) {
                    is AppResult.Success -> {
                        val similarItems = (similar.await() as? AppResult.Success)?.data.orEmpty()
                        AppResult.Success(ItemDetail(item.data, similarItems))
                    }
                    is AppResult.Failure -> {
                        similar.await()
                        item
                    }
                }
            }
    }
