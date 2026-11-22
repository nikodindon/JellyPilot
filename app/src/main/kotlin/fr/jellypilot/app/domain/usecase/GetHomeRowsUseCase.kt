package fr.jellypilot.app.domain.usecase

import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.ItemRepository
import fr.jellypilot.app.domain.model.HomeData
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject

/**
 * Loads the three home rows concurrently. A partially failing server still yields
 * the rows that succeeded; the screen shows an error only when everything failed.
 */
class GetHomeRowsUseCase
    @Inject
    constructor(
        private val itemRepository: ItemRepository,
    ) {
        suspend operator fun invoke(): AppResult<HomeData> =
            coroutineScope {
                val resume = async { itemRepository.resume(limit = 12) }
                val nextUp = async { itemRepository.nextUp(limit = 12) }
                val latest = async { itemRepository.latest(limit = 24) }

                val resumeResult = resume.await()
                val nextUpResult = nextUp.await()
                val latestResult = latest.await()

                val resumeItems = (resumeResult as? AppResult.Success)?.data.orEmpty()
                val nextUpItems = (nextUpResult as? AppResult.Success)?.data.orEmpty()
                val latestItems = (latestResult as? AppResult.Success)?.data.orEmpty()

                if (resumeItems.isEmpty() && nextUpItems.isEmpty() && latestItems.isEmpty()) {
                    val failure =
                        (resumeResult as? AppResult.Failure)
                            ?: (nextUpResult as? AppResult.Failure)
                            ?: (latestResult as? AppResult.Failure)
                    return@coroutineScope failure ?: AppResult.Success(HomeData())
                }

                val hero =
                    resumeItems.firstOrNull { it.backdropUrl != null }
                        ?: latestItems.firstOrNull { it.backdropUrl != null }
                        ?: latestItems.firstOrNull()

                AppResult.Success(
                    HomeData(
                        hero = hero,
                        resume = resumeItems,
                        nextUp = nextUpItems,
                        latest = latestItems,
                    ),
                )
            }
    }
