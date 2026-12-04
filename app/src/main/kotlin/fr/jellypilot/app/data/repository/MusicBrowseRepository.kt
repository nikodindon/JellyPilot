package fr.jellypilot.app.data.repository

import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.common.IoDispatcher
import fr.jellypilot.app.core.network.JellyfinClient
import fr.jellypilot.app.core.network.runCatchingApi
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.data.model.toMediaItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.extensions.artistsApi
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemSortBy
import java.util.UUID
import javax.inject.Inject

class MusicBrowseRepository
    @Inject
    constructor(
        private val client: JellyfinClient,
        private val sessions: SessionManager,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) {
        suspend fun page(
            libraryId: String,
            artistId: String?,
            query: String,
            start: Int,
            limit: Int,
        ): AppResult<LibraryPage> =
            withContext(io) {
                runCatchingApi {
                    val owner = sessions.require()
                    val api = client.api(owner.serverUrl, owner.token)
                    val page =
                        if (artistId == null) {
                            api.artistsApi
                                .getAlbumArtists(
                                    userId = UUID.fromString(owner.userId),
                                    parentId = UUID.fromString(libraryId),
                                    searchTerm = query.trim().takeIf { it.isNotEmpty() },
                                    startIndex = start,
                                    limit = limit,
                                    sortBy = listOf(ItemSortBy.SORT_NAME),
                                    enableImages = true,
                                    enableTotalRecordCount = true,
                                ).content
                        } else {
                            api.itemsApi
                                .getItems(
                                    userId = UUID.fromString(owner.userId),
                                    parentId = UUID.fromString(libraryId),
                                    albumArtistIds = listOf(UUID.fromString(artistId)),
                                    includeItemTypes = listOf(BaseItemKind.MUSIC_ALBUM),
                                    recursive = true,
                                    searchTerm = query.trim().takeIf { it.isNotEmpty() },
                                    startIndex = start,
                                    limit = limit,
                                    sortBy = listOf(ItemSortBy.SORT_NAME),
                                    enableImages = true,
                                    enableTotalRecordCount = true,
                                ).content
                        }
                    AppResult.Success(
                        LibraryPage(page.items.map { it.toMediaItem(owner.serverUrl) }, page.totalRecordCount),
                    )
                }
            }
    }
