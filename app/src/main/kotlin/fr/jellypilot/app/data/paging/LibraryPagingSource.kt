package fr.jellypilot.app.data.paging

import androidx.paging.PagingSource
import androidx.paging.PagingState
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.LibraryPage
import fr.jellypilot.app.domain.model.MediaItem

class LibraryPagingSource(
    private val loadPage: suspend (start: Int, limit: Int) -> AppResult<LibraryPage>,
) : PagingSource<Int, MediaItem>() {
    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, MediaItem> {
        val start = params.key ?: 0
        return when (val result = loadPage(start, params.loadSize)) {
            is AppResult.Success -> {
                val page = result.data
                val nextKey = (start + page.items.size).takeIf { it < page.total }
                LoadResult.Page(
                    data = page.items,
                    prevKey = if (start == 0) null else (start - params.loadSize).coerceAtLeast(0),
                    nextKey = nextKey,
                )
            }
            is AppResult.Failure ->
                LoadResult.Error(
                    IllegalStateException("Failed to load library page: ${result.error.name}", result.cause),
                )
        }
    }

    override fun getRefreshKey(state: PagingState<Int, MediaItem>): Int? {
        val anchor = state.anchorPosition ?: return null
        return (anchor - state.config.initialLoadSize / 2).coerceAtLeast(0)
    }
}
