package fr.jellypilot.app.core.playback

import fr.jellypilot.app.domain.model.MediaItem
import kotlinx.serialization.Serializable
import java.util.UUID
import kotlin.random.Random

/** One shuffled snapshot. Items are consumed once; a new launch creates a new queue. */
@Serializable
data class RandomVideoQueue(
    val id: String,
    val owner: String,
    val entries: List<MediaItem>,
) {
    fun next(currentId: String): MediaItem? {
        val index = entries.indexOfFirst { it.id == currentId }
        return if (index >= 0) entries.getOrNull(index + 1) else null
    }

    fun position(currentId: String): Int = entries.indexOfFirst { it.id == currentId } + 1

    fun removeUpcoming(
        currentId: String,
        itemId: String,
    ): RandomVideoQueue {
        val current = entries.indexOfFirst { it.id == currentId }
        val target = entries.indexOfFirst { it.id == itemId }
        if (current < 0 || target <= current) return this
        return copy(entries = entries.filterNot { it.id == itemId })
    }

    fun moveUpcoming(
        currentId: String,
        itemId: String,
        delta: Int,
    ): RandomVideoQueue {
        val current = entries.indexOfFirst { it.id == currentId }
        val from = entries.indexOfFirst { it.id == itemId }
        val to = from + delta
        if (current < 0 || from <= current) return this
        if (to <= current || to !in entries.indices) return this
        val updated = entries.toMutableList()
        updated.add(to, updated.removeAt(from))
        return copy(entries = updated)
    }

    fun matches(
        queueId: String,
        sessionOwner: String,
        currentId: String,
    ): Boolean = id == queueId && owner == sessionOwner && position(currentId) > 0

    companion object {
        fun create(
            owner: String,
            first: MediaItem,
            candidates: List<MediaItem>,
            random: Random = Random.Default,
        ): RandomVideoQueue {
            require(first.isPlayable)
            val remaining =
                candidates.filter { it.isPlayable && it.id != first.id }.distinctBy { it.id }.shuffled(
                    random,
                )
            return RandomVideoQueue(UUID.randomUUID().toString(), owner, listOf(first) + remaining)
        }
    }
}
