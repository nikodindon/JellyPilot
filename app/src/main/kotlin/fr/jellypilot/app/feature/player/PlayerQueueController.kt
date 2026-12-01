package fr.jellypilot.app.feature.player

import androidx.lifecycle.SavedStateHandle
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.datastore.SettingsDataStore
import fr.jellypilot.app.core.network.runCatchingApi
import fr.jellypilot.app.core.playback.RandomVideoQueue
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.data.repository.ItemRepository
import fr.jellypilot.app.domain.model.LibraryOptions
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Queue persistence and editing are independent of ExoPlayer source/quality changes. */
internal class PlayerQueueController(
    private val scope: CoroutineScope,
    private val savedState: SavedStateHandle,
    private val settings: SettingsDataStore,
    private val items: ItemRepository,
    private val sessions: SessionManager,
    private val state: () -> PlayerUiState,
    private val update: ((PlayerUiState) -> PlayerUiState) -> Unit,
    private val released: () -> Boolean,
) {
    private val itemId = requireNotNull(savedState.get<String>("itemId"))
    private val parentId = savedState.get<String>("randomParentId")

    fun load() {
        if (parentId == null || state().queueLoading) return
        update { it.copy(queueLoading = true, queueError = null) }
        scope.launch {
            when (val result = resolve()) {
                is AppResult.Success -> {
                    val queue = result.data
                    savedState["queueId"] = queue.id
                    update {
                        it.copy(
                            queueId = queue.id,
                            queueLoading = false,
                            queueError = null,
                            queuePosition = queue.position(itemId),
                            queueSize = queue.entries.size,
                            queueEntries = queue.entries,
                            nextVideo = queue.next(itemId),
                        )
                    }
                }
                is AppResult.Failure -> update { it.copy(queueLoading = false, queueError = result.error) }
            }
        }
    }

    fun remove(id: String) = edit { it.removeUpcoming(itemId, id) }

    fun move(
        id: String,
        delta: Int,
    ) = edit { it.moveUpcoming(itemId, id, delta) }

    private fun edit(transform: (RandomVideoQueue) -> RandomVideoQueue) {
        val queueId = state().queueId ?: return
        if (state().queueEditing || released()) return
        update { it.copy(queueEditing = true, queueEditError = false) }
        scope.launch {
            val result =
                runCatchingApi {
                    val session = sessions.require()
                    val queue = settings.readVideoQueue()
                    if (queue == null || !queue.matches(queueId, "${session.serverUrl}|${session.userId}", itemId)) {
                        return@runCatchingApi AppResult.Failure(AppError.NotFound)
                    }
                    val updated = transform(queue)
                    settings.saveVideoQueue(updated)
                    AppResult.Success(updated)
                }
            when (result) {
                is AppResult.Success ->
                    update {
                        it.copy(
                            queueEditing = false,
                            queueEditError = false,
                            queueEntries = result.data.entries,
                            queueSize = result.data.entries.size,
                            nextVideo = result.data.next(itemId),
                        )
                    }
                is AppResult.Failure -> update { it.copy(queueEditing = false, queueEditError = true) }
            }
        }
    }

    private suspend fun resolve(): AppResult<RandomVideoQueue> =
        runCatchingApi {
            val session = sessions.require()
            val owner = "${session.serverUrl}|${session.userId}"
            val queueId = savedState.get<String>("queueId")
            if (queueId != null) {
                val stored = settings.readVideoQueue()
                if (stored == null ||
                    !stored.matches(queueId, owner, itemId)
                ) {
                    return@runCatchingApi AppResult.Failure(AppError.NotFound)
                }
                return@runCatchingApi AppResult.Success(stored)
            }
            val options =
                LibraryOptions(
                    favoritesOnly = savedState.get<Boolean>("favoritesOnly") ?: false,
                    unplayedOnly = savedState.get<Boolean>("unplayedOnly") ?: false,
                )
            when (val entries = items.videoQueue(requireNotNull(parentId), options)) {
                is AppResult.Success -> {
                    val first =
                        entries.data.firstOrNull { it.id == itemId }
                            ?: MediaItem(itemId, state().plan?.title ?: itemId, MediaKind.Movie)
                    val queue = RandomVideoQueue.create(owner, first, entries.data)
                    settings.saveVideoQueue(queue)
                    AppResult.Success(queue)
                }
                is AppResult.Failure -> entries
            }
        }
}
