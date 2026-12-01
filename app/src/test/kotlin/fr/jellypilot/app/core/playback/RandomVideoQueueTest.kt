package fr.jellypilot.app.core.playback

import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class RandomVideoQueueTest {
    private val first = MediaItem("first", "First", MediaKind.Movie)
    private val episode = MediaItem("episode", "Episode", MediaKind.Episode)
    private val film = MediaItem("film", "Film", MediaKind.Movie)

    @Test
    fun `edits only upcoming videos and keeps consumed prefix unchanged`() {
        val last = first.copy(id = "last")
        val queue = RandomVideoQueue("queue", "owner", listOf(first, episode, film, last))
        val moved = queue.moveUpcoming(episode.id, last.id, -1)
        assertEquals(listOf(first, episode, last, film), moved.entries)
        assertEquals(last, moved.next(episode.id))
        assertEquals(listOf(first, episode, film), moved.removeUpcoming(episode.id, last.id).entries)
        assertEquals(queue, queue.removeUpcoming(episode.id, first.id))
        assertEquals(queue, queue.removeUpcoming(episode.id, episode.id))
        assertEquals(queue, queue.moveUpcoming(episode.id, film.id, -1))
        assertEquals(queue, queue.moveUpcoming(episode.id, last.id, 1))
        assertEquals(queue, queue.removeUpcoming("missing", film.id))
        assertEquals(queue, queue.moveUpcoming(episode.id, "missing", 1))
    }

    @Test
    fun `removing last upcoming video ends the queue`() {
        val queue = RandomVideoQueue("queue", "owner", listOf(first, episode))
        val edited = queue.removeUpcoming(first.id, episode.id)
        assertNull(edited.next(first.id))
        assertEquals(1, edited.position(first.id))
        assertEquals(queue.id, edited.id)
    }

    @Test
    fun `keeps chosen item first and shuffles every remaining video exactly once`() {
        val queue =
            RandomVideoQueue.create(
                "owner",
                first,
                listOf(episode, film, first, episode, MediaItem("audio", "Track", MediaKind.Audio)),
                Random(4),
            )
        assertEquals(first, queue.entries.first())
        assertEquals(setOf("first", "episode", "film"), queue.entries.map { it.id }.toSet())
        assertEquals(3, queue.entries.size)
        assertEquals(queue.entries[1], queue.next(first.id))
        assertNull(queue.next(queue.entries.last().id))
        assertNull(queue.next("missing"))
        assertEquals(0, queue.position("missing"))
    }

    @Test
    fun `persists exact ordering and rejects another user server or queue`() {
        val queue = RandomVideoQueue.create("server|user", first, listOf(episode, film), Random(4))
        val restored = Json.decodeFromString<RandomVideoQueue>(Json.encodeToString(queue))
        assertEquals(queue, restored)
        assertTrue(restored.matches(queue.id, "server|user", episode.id))
        assertFalse(restored.matches(queue.id, "other-server|user", episode.id))
        assertFalse(restored.matches(queue.id, "server|other-user", episode.id))
        assertFalse(restored.matches("other-queue", "server|user", episode.id))
        assertFalse(restored.matches(queue.id, "server|user", "missing"))
    }

    @Test
    fun `single item queue stops and cannot be created from audio`() {
        val queue = RandomVideoQueue.create("owner", first, emptyList())
        assertEquals(1, queue.entries.size)
        assertNull(queue.next(first.id))
        assertThrows(IllegalArgumentException::class.java) {
            RandomVideoQueue.create("owner", MediaItem("audio", "Track", MediaKind.Audio), emptyList())
        }
    }
}
