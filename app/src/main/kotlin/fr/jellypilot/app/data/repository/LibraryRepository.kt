package fr.jellypilot.app.data.repository

import androidx.paging.PagingSource
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaLibrary

interface LibraryRepository {
    suspend fun libraries(): AppResult<List<MediaLibrary>>

    fun pagingSource(library: MediaLibrary): PagingSource<Int, MediaItem>
}

interface ItemRepository {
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
