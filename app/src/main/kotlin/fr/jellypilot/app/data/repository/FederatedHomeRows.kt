package fr.jellypilot.app.data.repository

import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.network.runCatchingApi
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.data.model.toMediaItem
import fr.jellypilot.app.domain.model.FederatedHomeData
import fr.jellypilot.app.domain.model.HomeData
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import java.util.UUID

internal suspend fun fetchFederatedHome(
    api: ApiClient,
    owner: Session,
): AppResult<FederatedHomeData> =
    coroutineScope {
        val user = UUID.fromString(owner.userId)
        val resume =
            async {
                runCatchingApi {
                    AppResult.Success(
                        api.itemsApi
                            .getResumeItems(
                                userId = user,
                                limit = HOME_ROW_SIZE,
                                enableUserData = true,
                            ).content.items
                            .map { it.toMediaItem(owner.serverUrl) },
                    )
                }
            }
        val next =
            async {
                runCatchingApi {
                    AppResult.Success(
                        api.tvShowsApi
                            .getNextUp(
                                userId = user,
                                limit = HOME_ROW_SIZE,
                                enableUserData = true,
                            ).content.items
                            .map { it.toMediaItem(owner.serverUrl) },
                    )
                }
            }
        val latest =
            async {
                runCatchingApi {
                    AppResult.Success(
                        api.userLibraryApi
                            .getLatestMedia(
                                userId = user,
                                limit = HOME_LATEST_SIZE,
                                enableUserData = true,
                            ).content
                            .map { it.toMediaItem(owner.serverUrl) },
                    )
                }
            }
        val resumed = resume.await()
        val upcoming = next.await()
        val added = latest.await()
        val results = listOf(resumed, upcoming, added)
        val failures = results.filterIsInstance<AppResult.Failure>()
        if (failures.size == results.size) return@coroutineScope failures.first()
        AppResult.Success(
            FederatedHomeData(
                HomeData(
                    resume = (resumed as? AppResult.Success)?.data.orEmpty(),
                    nextUp = (upcoming as? AppResult.Success)?.data.orEmpty(),
                    latest = (added as? AppResult.Success)?.data.orEmpty(),
                ),
                partial = failures.isNotEmpty(),
            ),
        )
    }

private const val HOME_ROW_SIZE = 12
private const val HOME_LATEST_SIZE = 24
