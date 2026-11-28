package fr.jellypilot.app.data.repository

import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.common.IoDispatcher
import fr.jellypilot.app.core.network.JellyfinClient
import fr.jellypilot.app.core.network.runCatchingApi
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.data.model.toMediaItem
import fr.jellypilot.app.data.model.toMediaLibrary
import fr.jellypilot.app.data.paging.LibraryPagingSource
import fr.jellypilot.app.domain.model.CollectionType
import fr.jellypilot.app.domain.model.LibrarySort
import fr.jellypilot.app.domain.model.MediaLibrary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.userViewsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepositoryImpl
    @Inject
    constructor(
        private val client: JellyfinClient,
        private val sessionManager: SessionManager,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) : LibraryRepository {
        override suspend fun libraries(): AppResult<List<MediaLibrary>> =
            withContext(io) {
                runCatchingApi {
                    val session = sessionManager.require()
                    val response =
                        client
                            .api(session.serverUrl, session.token)
                            .userViewsApi
                            .getUserViews(userId = UUID.fromString(session.userId))
                            .content
                    val libraries =
                        response.items
                            .map { it.toMediaLibrary() }
                            .filter { it.name.isNotBlank() }
                            .sortedBy { it.collectionType.ordinal }
                    AppResult.Success(libraries)
                }
            }

        override fun pagingSource(
            library: MediaLibrary,
            options: fr.jellypilot.app.domain.model.LibraryOptions,
        ): LibraryPagingSource = LibraryPagingSource { start, limit -> loadPage(library, start, limit, options) }

        private suspend fun loadPage(
            library: MediaLibrary,
            start: Int,
            limit: Int,
            options: fr.jellypilot.app.domain.model.LibraryOptions,
        ): AppResult<LibraryPage> =
            withContext(io) {
                runCatchingApi {
                    val session = sessionManager.require()
                    val api = client.api(session.serverUrl, session.token)
                    val includeTypes =
                        when (library.collectionType) {
                            CollectionType.Movies -> listOf(BaseItemKind.MOVIE)
                            CollectionType.TvShows -> listOf(BaseItemKind.SERIES)
                            CollectionType.Music -> listOf(BaseItemKind.MUSIC_ALBUM)
                            else -> emptyList()
                        }
                    val response =
                        api.itemsApi
                            .getItems(
                                userId = UUID.fromString(session.userId),
                                parentId = UUID.fromString(library.id),
                                recursive = true,
                                startIndex = start,
                                limit = limit,
                                sortBy =
                                    listOf(
                                        when (options.sort) {
                                            LibrarySort.Name -> ItemSortBy.SORT_NAME
                                            LibrarySort.Year -> ItemSortBy.PRODUCTION_YEAR
                                            LibrarySort.Rating -> ItemSortBy.COMMUNITY_RATING
                                            else -> ItemSortBy.DATE_CREATED
                                        },
                                    ),
                                sortOrder =
                                    listOf(
                                        if (options.sort ==
                                            LibrarySort.Name
                                        ) {
                                            SortOrder.ASCENDING
                                        } else {
                                            SortOrder.DESCENDING
                                        },
                                    ),
                                isFavorite = if (options.favoritesOnly) true else null,
                                isPlayed = if (options.unplayedOnly) false else null,
                                includeItemTypes = includeTypes,
                                fields =
                                    listOf(
                                        ItemFields.OVERVIEW,
                                        ItemFields.GENRES,
                                        ItemFields.PRIMARY_IMAGE_ASPECT_RATIO,
                                    ),
                                enableUserData = true,
                                enableImages = true,
                                imageTypeLimit = 1,
                                enableImageTypes = listOf(ImageType.PRIMARY, ImageType.BACKDROP),
                                enableTotalRecordCount = true,
                            ).content
                    AppResult.Success(
                        LibraryPage(
                            items = response.items.map { it.toMediaItem(session.serverUrl) },
                            total = response.totalRecordCount,
                        ),
                    )
                }
            }
    }
