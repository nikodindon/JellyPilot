package fr.jellypilot.app.core.playback

import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.data.repository.ItemRepository
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import javax.inject.Inject

/** Ordinary series order, not Next Up: a watched episode must not be silently skipped. */
class NextEpisodeResolver
    @Inject
    constructor(
        private val items: ItemRepository,
        private val sessions: SessionManager,
    ) {
        suspend fun next(id: String): AppResult<MediaItem?> {
            val owner = sessions.current() ?: return AppResult.Failure(AppError.Unauthorized)
            val episode =
                when (val detail = items.detail(id)) {
                    is AppResult.Success -> detail.data
                    is AppResult.Failure -> return detail
                }
            if (episode.kind != MediaKind.Episode) return AppResult.Success(null)
            val parent = episode.parentId ?: return AppResult.Success(null)
            val siblings =
                when (val response = children(parent, owner)) {
                    is AppResult.Success -> orderedEpisodes(response.data)
                    is AppResult.Failure -> return response
                }
            val index = siblings.indexOfFirst { it.id == id }
            if (index < 0) return AppResult.Failure(AppError.NotFound)
            siblings.getOrNull(index + 1)?.let { return AppResult.Success(it) }
            return nextSeason(episode, owner, parent)
        }

        private suspend fun nextSeason(
            episode: MediaItem,
            owner: Session,
            parent: String,
        ): AppResult<MediaItem?> {
            val series = episode.seriesId ?: return AppResult.Success(null)
            val seasons =
                when (val response = children(series, owner)) {
                    is AppResult.Success -> response.data.filter { it.kind == MediaKind.Season }
                    is AppResult.Failure -> return response
                }
            val current = seasons.firstOrNull { it.id == parent }?.indexNumber ?: return AppResult.Success(null)
            if (current <= 0) return AppResult.Success(null)
            val upcoming = seasons.filter { (it.indexNumber ?: 0) > current }.sortedBy { it.indexNumber }
            for (season in upcoming) {
                when (val response = children(season.id, owner)) {
                    is AppResult.Success ->
                        orderedEpisodes(
                            response.data,
                        ).firstOrNull()?.let { return AppResult.Success(it) }
                    is AppResult.Failure -> return response
                }
            }
            return AppResult.Success(null)
        }

        private suspend fun children(
            id: String,
            owner: Session,
        ): AppResult<List<MediaItem>> {
            if (!sameOwner(owner)) return AppResult.Failure(AppError.Unauthorized)
            val result = items.children(id)
            return if (sameOwner(owner)) result else AppResult.Failure(AppError.Unauthorized)
        }

        private fun sameOwner(owner: Session): Boolean =
            sessions.current()?.let {
                it.serverUrl == owner.serverUrl && it.userId == owner.userId
            } ?: false
    }

internal fun orderedEpisodes(items: List<MediaItem>): List<MediaItem> =
    items
        .filter { it.kind == MediaKind.Episode }
        .distinctBy { it.id }
        .sortedWith(compareBy({ it.indexNumber ?: Int.MAX_VALUE }, { it.name }))
