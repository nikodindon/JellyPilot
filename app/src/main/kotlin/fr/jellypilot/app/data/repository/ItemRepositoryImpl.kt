package fr.jellypilot.app.data.repository

import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.common.IoDispatcher
import fr.jellypilot.app.core.database.CachedItemDao
import fr.jellypilot.app.core.database.CachedItemEntity
import fr.jellypilot.app.core.network.JellyfinClient
import fr.jellypilot.app.core.network.runCatchingApi
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.data.model.toMediaItem
import fr.jellypilot.app.domain.model.MediaItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val CHILDREN_PAGE_SIZE = 100

@Singleton
class ItemRepositoryImpl
    @Inject
    constructor(
        private val client: JellyfinClient,
        private val sessionManager: SessionManager,
        private val cachedItemDao: CachedItemDao,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) : ItemRepository {
        override suspend fun videoQueue(
            parentId: String,
            options: fr.jellypilot.app.domain.model.LibraryOptions,
        ): AppResult<List<MediaItem>> =
            playableQueue(parentId, options, listOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE))

        override suspend fun musicQueue(
            parentId: String,
            options: fr.jellypilot.app.domain.model.LibraryOptions,
            onPage: suspend (List<MediaItem>) -> Unit,
        ): AppResult<List<MediaItem>> = playableQueue(parentId, options, listOf(BaseItemKind.AUDIO), onPage)

        private suspend fun playableQueue(
            parentId: String,
            options: fr.jellypilot.app.domain.model.LibraryOptions,
            kinds: List<BaseItemKind>,
            onPage: suspend (List<MediaItem>) -> Unit = {},
        ): AppResult<List<MediaItem>> =
            withContext(io) {
                runCatchingApi {
                    val session = sessionManager.require()
                    val api = client.api(session.serverUrl, session.token).itemsApi
                    val entries = mutableListOf<MediaItem>()
                    var start = 0
                    do {
                        val page =
                            api
                                .getItems(
                                    userId = UUID.fromString(session.userId),
                                    parentId = UUID.fromString(parentId),
                                    recursive = true,
                                    includeItemTypes = kinds,
                                    fields = rowFields,
                                    sortBy = listOf(org.jellyfin.sdk.model.api.ItemSortBy.SORT_NAME),
                                    startIndex = start,
                                    limit = CHILDREN_PAGE_SIZE,
                                    isFavorite = if (options.favoritesOnly) true else null,
                                    isPlayed = if (options.unplayedOnly) false else null,
                                    enableUserData = false,
                                ).content.items
                        val mapped = page.map { it.toMediaItem(session.serverUrl) }
                        entries.addAll(mapped)
                        onPage(mapped)
                        start += page.size
                    } while (page.size == CHILDREN_PAGE_SIZE)
                    AppResult.Success(entries.distinctBy { it.id })
                }
            }

        override suspend fun randomPlayable(
            parentId: String,
            options: fr.jellypilot.app.domain.model.LibraryOptions,
        ): AppResult<MediaItem> =
            withContext(io) {
                runCatchingApi {
                    val session = sessionManager.require()
                    val response =
                        client
                            .api(session.serverUrl, session.token)
                            .itemsApi
                            .getItems(
                                userId = UUID.fromString(session.userId),
                                parentId = UUID.fromString(parentId),
                                recursive = true,
                                includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE, BaseItemKind.AUDIO),
                                sortBy = listOf(org.jellyfin.sdk.model.api.ItemSortBy.RANDOM),
                                startIndex = 0,
                                limit = 1,
                                fields = rowFields,
                                enableUserData = true,
                                isFavorite = if (options.favoritesOnly) true else null,
                                isPlayed = if (options.unplayedOnly) false else null,
                            ).content
                    val selected = response.items.firstOrNull()
                    if (selected == null) {
                        AppResult.Failure(fr.jellypilot.app.core.common.AppError.NotFound)
                    } else {
                        AppResult.Success(selected.toMediaItem(session.serverUrl))
                    }
                }
            }

        override suspend fun setFavorite(
            itemId: String,
            favorite: Boolean,
        ): AppResult<MediaItem> =
            withContext(io) {
                runCatchingApi {
                    val session = sessionManager.require()
                    val api = client.api(session.serverUrl, session.token).userLibraryApi
                    if (favorite) {
                        api.markFavoriteItem(itemId = UUID.fromString(itemId), userId = UUID.fromString(session.userId))
                    } else {
                        api.unmarkFavoriteItem(
                            itemId = UUID.fromString(itemId),
                            userId = UUID.fromString(session.userId),
                        )
                    }
                    detail(itemId)
                }
            }

        override suspend fun setPlayed(
            itemId: String,
            played: Boolean,
        ): AppResult<MediaItem> =
            withContext(io) {
                runCatchingApi {
                    val session = sessionManager.require()
                    val api = client.api(session.serverUrl, session.token).playStateApi
                    if (played) {
                        api.markPlayedItem(itemId = UUID.fromString(itemId), userId = UUID.fromString(session.userId))
                    } else {
                        api.markUnplayedItem(itemId = UUID.fromString(itemId), userId = UUID.fromString(session.userId))
                    }
                    detail(itemId)
                }
            }

        override suspend fun search(
            query: String,
            kind: fr.jellypilot.app.domain.model.MediaKind?,
            start: Int,
            limit: Int,
        ): AppResult<LibraryPage> =
            withContext(io) {
                runCatchingApi {
                    val session = sessionManager.require()
                    val types =
                        when (kind) {
                            fr.jellypilot.app.domain.model.MediaKind.Movie -> listOf(BaseItemKind.MOVIE)
                            fr.jellypilot.app.domain.model.MediaKind.Series -> listOf(BaseItemKind.SERIES)
                            fr.jellypilot.app.domain.model.MediaKind.Album -> listOf(BaseItemKind.MUSIC_ALBUM)
                            fr.jellypilot.app.domain.model.MediaKind.Audio -> listOf(BaseItemKind.AUDIO)
                            else ->
                                listOf(
                                    BaseItemKind.MOVIE,
                                    BaseItemKind.SERIES,
                                    BaseItemKind.EPISODE,
                                    BaseItemKind.MUSIC_ALBUM,
                                    BaseItemKind.AUDIO,
                                )
                        }
                    val response =
                        client
                            .api(session.serverUrl, session.token)
                            .itemsApi
                            .getItems(
                                userId = UUID.fromString(session.userId),
                                searchTerm = query.trim(),
                                recursive = true,
                                startIndex = start,
                                limit = limit,
                                includeItemTypes = types,
                                fields = rowFields,
                                enableUserData = true,
                                enableTotalRecordCount = true,
                            ).content
                    AppResult.Success(
                        LibraryPage(
                            response.items.map { it.toMediaItem(session.serverUrl) },
                            response.totalRecordCount,
                        ),
                    )
                }
            }

        private val json =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            }

        override suspend fun children(parentId: String): AppResult<List<MediaItem>> =
            withContext(io) {
                runCatchingApi {
                    val session = sessionManager.require()
                    val api = client.api(session.serverUrl, session.token)
                    val items = mutableListOf<MediaItem>()
                    val pageSize = CHILDREN_PAGE_SIZE
                    var start = 0
                    do {
                        val page =
                            api.itemsApi
                                .getItems(
                                    userId = UUID.fromString(session.userId),
                                    parentId = UUID.fromString(parentId),
                                    recursive = false,
                                    startIndex = start,
                                    limit = pageSize,
                                    fields = rowFields,
                                    enableUserData = true,
                                ).content.items
                        items.addAll(page.map { it.toMediaItem(session.serverUrl) })
                        start += page.size
                    } while (page.size == pageSize)
                    AppResult.Success(
                        items.sortedWith(
                            compareBy({ it.parentIndexNumber ?: 0 }, {
                                it.indexNumber
                                    ?: Int.MAX_VALUE
                            }, { it.name }),
                        ),
                    )
                }
            }

        private val rowFields =
            listOf(
                ItemFields.OVERVIEW,
                ItemFields.GENRES,
                ItemFields.PEOPLE,
                ItemFields.PRIMARY_IMAGE_ASPECT_RATIO,
            )

        override suspend fun resume(limit: Int): AppResult<List<MediaItem>> =
            withContext(io) {
                runCatchingApi {
                    val session = sessionManager.require()
                    val response =
                        client
                            .api(session.serverUrl, session.token)
                            .itemsApi
                            .getResumeItems(
                                userId = UUID.fromString(session.userId),
                                limit = limit,
                                fields = rowFields,
                                enableUserData = true,
                                imageTypeLimit = 1,
                                enableImageTypes = listOf(ImageType.PRIMARY, ImageType.BACKDROP),
                            ).content
                    AppResult.Success(response.items.map { it.toMediaItem(session.serverUrl) })
                }
            }

        override suspend fun nextUp(limit: Int): AppResult<List<MediaItem>> =
            withContext(io) {
                runCatchingApi {
                    val session = sessionManager.require()
                    val response =
                        client
                            .api(session.serverUrl, session.token)
                            .tvShowsApi
                            .getNextUp(
                                userId = UUID.fromString(session.userId),
                                limit = limit,
                                fields = rowFields,
                                enableUserData = true,
                                enableImages = true,
                                imageTypeLimit = 1,
                                enableImageTypes = listOf(ImageType.PRIMARY, ImageType.BACKDROP),
                            ).content
                    AppResult.Success(response.items.map { it.toMediaItem(session.serverUrl) })
                }
            }

        override suspend fun latest(limit: Int): AppResult<List<MediaItem>> =
            withContext(io) {
                runCatchingApi {
                    val session = sessionManager.require()
                    val response =
                        client
                            .api(session.serverUrl, session.token)
                            .userLibraryApi
                            .getLatestMedia(
                                userId = UUID.fromString(session.userId),
                                limit = limit,
                                fields = rowFields,
                                enableImages = true,
                                imageTypeLimit = 1,
                                enableImageTypes = listOf(ImageType.PRIMARY, ImageType.BACKDROP),
                                enableUserData = true,
                                groupItems = false,
                            ).content
                    AppResult.Success(response.map { it.toMediaItem(session.serverUrl) })
                }
            }

        override suspend fun detail(itemId: String): AppResult<MediaItem> =
            withContext(io) {
                runCatchingApi {
                    val session = sessionManager.require()
                    val uuid = UUID.fromString(itemId)
                    val item =
                        client
                            .api(session.serverUrl, session.token)
                            .userLibraryApi
                            .getItem(
                                itemId = uuid,
                                userId = UUID.fromString(session.userId),
                            ).content
                            .toMediaItem(session.serverUrl)
                    cache(item, session)
                    AppResult.Success(item)
                }
            }

        override suspend fun similar(
            itemId: String,
            limit: Int,
        ): AppResult<List<MediaItem>> =
            withContext(io) {
                runCatchingApi {
                    val session = sessionManager.require()
                    val uuid = UUID.fromString(itemId)
                    val response =
                        client
                            .api(session.serverUrl, session.token)
                            .libraryApi
                            .getSimilarItems(
                                itemId = uuid,
                                userId = UUID.fromString(session.userId),
                                limit = limit,
                                fields = rowFields,
                            ).content
                    AppResult.Success(
                        response.items
                            .filterNot { it.id.toString() == itemId }
                            .map { it.toMediaItem(session.serverUrl) },
                    )
                }
            }

        override fun observeCachedDetail(itemId: String): Flow<MediaItem?> =
            flow {
                val session = sessionManager.current() ?: return@flow
                emitAll(
                    cachedItemDao.observe(itemId, "${session.serverUrl}|${session.userId}").map { entity ->
                        entity?.let { runCatching { json.decodeFromString<MediaItem>(it.payload) }.getOrNull() }
                    },
                )
            }.flowOn(io)

        private suspend fun cache(
            item: MediaItem,
            session: fr.jellypilot.app.core.security.Session,
        ) = withContext(io) {
            cachedItemDao.upsert(
                CachedItemEntity(
                    itemId = item.id,
                    serverUrl = "${session.serverUrl}|${session.userId}",
                    payload = json.encodeToString(MediaItem.serializer(), item),
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            cachedItemDao.purgeOlderThan(System.currentTimeMillis() - CACHE_MAX_AGE_MS)
        }

        private companion object {
            const val CACHE_MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000
        }
    }
