package fr.jellypilot.app.data.repository

import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.common.IoDispatcher
import fr.jellypilot.app.core.network.JellyfinClient
import fr.jellypilot.app.core.network.runCatchingApi
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.data.model.toMediaItem
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.SearchAccount
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.playlistsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CreatePlaylistDto
import org.jellyfin.sdk.model.api.MediaType
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class PlaylistSummary(
    val id: String,
    val name: String,
)

data class PlaylistEntry(
    val entryId: String,
    val item: MediaItem,
)

data class PlaylistPage<T>(
    val items: List<T>,
    val total: Int,
)

@Singleton
class PlaylistRepository
    @Inject
    constructor(
        private val client: JellyfinClient,
        private val sessions: SessionManager,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) {
        fun owner(): SearchAccount? =
            sessions.current()?.let {
                SearchAccount(it.serverUrl, it.userId, it.serverName, it.userName)
            }

        suspend fun list(
            owner: SearchAccount,
            start: Int,
        ): AppResult<PlaylistPage<PlaylistSummary>> =
            scoped(owner) { api, session ->
                val result =
                    api.itemsApi
                        .getItems(
                            userId = UUID.fromString(session.userId),
                            recursive = true,
                            includeItemTypes = listOf(BaseItemKind.PLAYLIST),
                            startIndex = start,
                            limit = PAGE_SIZE,
                            enableTotalRecordCount = true,
                        ).content
                AppResult.Success(
                    PlaylistPage(
                        result.items.map {
                            PlaylistSummary(it.id.toString(), it.name.orEmpty())
                        },
                        result.totalRecordCount,
                    ),
                )
            }

        suspend fun entries(
            owner: SearchAccount,
            id: String,
            start: Int,
        ): AppResult<PlaylistPage<PlaylistEntry>> =
            scoped(owner) { api, session ->
                val result =
                    api.playlistsApi
                        .getPlaylistItems(
                            playlistId = UUID.fromString(id),
                            userId = UUID.fromString(session.userId),
                            startIndex = start,
                            limit = PAGE_SIZE,
                            enableUserData = true,
                        ).content
                AppResult.Success(
                    PlaylistPage(
                        result.items.map {
                            PlaylistEntry(it.playlistItemId.orEmpty(), it.toMediaItem(session.serverUrl))
                        },
                        result.totalRecordCount,
                    ),
                )
            }

        suspend fun create(
            owner: SearchAccount,
            name: String,
        ): AppResult<String> =
            scoped(owner) { api, session ->
                if (name.isBlank() || name.trim().length > MAX_NAME) return@scoped AppResult.Failure(AppError.NotFound)
                val result =
                    api.playlistsApi
                        .createPlaylist(
                            CreatePlaylistDto(
                                name = name.trim(),
                                ids = emptyList(),
                                userId = UUID.fromString(session.userId),
                                mediaType = MediaType.AUDIO,
                                isPublic = false,
                                users = emptyList(),
                            ),
                        ).content
                AppResult.Success(requireNotNull(result.id))
            }

        suspend fun add(
            owner: SearchAccount,
            id: String,
            itemIds: List<String>,
        ): AppResult<Unit> =
            scoped(owner) { api, session ->
                api.playlistsApi.addItemToPlaylist(
                    playlistId = UUID.fromString(id),
                    ids = itemIds.map(UUID::fromString),
                    userId = UUID.fromString(session.userId),
                )
                AppResult.Success(Unit)
            }

        suspend fun remove(
            owner: SearchAccount,
            id: String,
            entryId: String,
        ): AppResult<Unit> =
            scoped(owner) { api, _ ->
                require(entryId.isNotBlank())
                api.playlistsApi.removeItemFromPlaylist(playlistId = id, entryIds = listOf(entryId))
                AppResult.Success(Unit)
            }

        suspend fun move(
            owner: SearchAccount,
            id: String,
            entryId: String,
            index: Int,
        ): AppResult<Unit> =
            scoped(owner) { api, _ ->
                require(entryId.isNotBlank() && index >= 0)
                api.playlistsApi.moveItem(playlistId = id, itemId = entryId, newIndex = index)
                AppResult.Success(Unit)
            }

        suspend fun tracks(
            owner: SearchAccount,
            id: String,
        ): AppResult<List<MediaItem>> {
            val tracks = mutableListOf<MediaItem>()
            var start = 0
            do {
                when (val result = entries(owner, id, start)) {
                    is AppResult.Failure -> return result
                    is AppResult.Success -> {
                        val page = result.data
                        tracks +=
                            page.items.map { it.item }.filter {
                                it.kind ==
                                    fr.jellypilot.app.domain.model.MediaKind.Audio
                            }
                        start += page.items.size
                        if (start >= page.total) break
                        if (page.items.isEmpty()) return AppResult.Failure(AppError.Network)
                    }
                }
            } while (true)
            return AppResult.Success(tracks)
        }

        private suspend fun <T> scoped(
            owner: SearchAccount,
            action: suspend (ApiClient, Session) -> AppResult<T>,
        ): AppResult<T> =
            withContext(io) {
                runCatchingApi {
                    val session =
                        sessions.current()?.takeIf { it.serverUrl == owner.serverUrl && it.userId == owner.userId }
                            ?: return@runCatchingApi AppResult.Failure(AppError.Unauthorized)
                    action(client.api(session.serverUrl, session.token), session)
                }
            }

        suspend fun delete(
            owner: SearchAccount,
            id: String,
        ): AppResult<Unit> =
            scoped(owner) { api, session ->
                val item =
                    api.userLibraryApi
                        .getItem(
                            userId = UUID.fromString(session.userId),
                            itemId = UUID.fromString(id),
                        ).content
                if (item.type != BaseItemKind.PLAYLIST) return@scoped AppResult.Failure(AppError.NotFound)
                api.libraryApi.deleteItem(itemId = UUID.fromString(id))
                AppResult.Success(Unit)
            }

        companion object {
            const val PAGE_SIZE = 50
            const val MAX_NAME = 100
        }
    }
