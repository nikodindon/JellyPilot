package fr.jellypilot.app.data.repository

import androidx.paging.PagingSource
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaLibrary

interface LibraryRepository {
    suspend fun libraries(): AppResult<List<MediaLibrary>>

    fun pagingSource(
        library: MediaLibrary,
        options: fr.jellypilot.app.domain.model.LibraryOptions =
            fr.jellypilot.app.domain.model
                .LibraryOptions(),
    ): PagingSource<Int, MediaItem>
}

@Suppress("TooManyFunctions")
interface ItemRepository {
    suspend fun musicQueue(
        parentId: String,
        options: fr.jellypilot.app.domain.model.LibraryOptions,
        onPage: suspend (List<MediaItem>) -> Unit = {},
    ): AppResult<List<MediaItem>>

    suspend fun videoQueue(
        parentId: String,
        options: fr.jellypilot.app.domain.model.LibraryOptions,
    ): AppResult<List<MediaItem>>

    suspend fun randomPlayable(
        parentId: String,
        options: fr.jellypilot.app.domain.model.LibraryOptions =
            fr.jellypilot.app.domain.model
                .LibraryOptions(),
    ): AppResult<MediaItem>

    suspend fun setFavorite(
        itemId: String,
        favorite: Boolean,
    ): AppResult<MediaItem>

    suspend fun setPlayed(
        itemId: String,
        played: Boolean,
    ): AppResult<MediaItem>

    suspend fun search(
        query: String,
        kind: fr.jellypilot.app.domain.model.MediaKind?,
        start: Int,
        limit: Int,
    ): AppResult<LibraryPage>

    suspend fun children(parentId: String): AppResult<List<MediaItem>>

    suspend fun resume(limit: Int = 12): AppResult<List<MediaItem>>

    suspend fun nextUp(limit: Int = 12): AppResult<List<MediaItem>>

    suspend fun latest(limit: Int = 20): AppResult<List<MediaItem>>

    suspend fun detail(itemId: String): AppResult<MediaItem>

    suspend fun similar(
        itemId: String,
        limit: Int = 12,
    ): AppResult<List<MediaItem>>

    fun observeCachedDetail(itemId: String): kotlinx.coroutines.flow.Flow<MediaItem?>
}

data class LibraryPage(
    val items: List<MediaItem>,
    val total: Int,
)
