package fr.jellypilot.app.core.playback

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MusicQueueSnapshotTest {
    private val track = SavedMusicTrack("00000000-0000-0000-0000-000000000001", "Track", "Artist")
    private val saved = MusicQueueSnapshot("https://example.com", "user", listOf(track), 0, 12345L, true, 0)

    @Test
    fun `round trip preserves queue and resume point`() {
        assertEquals(saved, Json.decodeFromString<MusicQueueSnapshot>(Json.encodeToString(saved)))
        assertTrue(saved.isValid())
        assertTrue(saved.belongsTo("https://example.com", "user"))
        assertFalse(saved.belongsTo("https://other.example.com", "user"))
        assertFalse(saved.belongsTo("https://example.com", "other-user"))
    }

    @Test
    fun `invalid and empty snapshots cannot be restored`() {
        assertFalse(saved.copy(tracks = emptyList()).isValid())
        assertFalse(saved.copy(index = 1).isValid())
        assertFalse(saved.copy(positionMs = -1).isValid())
        assertFalse(saved.copy(repeat = 3).isValid())
        assertFalse(saved.copy(shuffleOrder = listOf(1)).isValid())
        assertTrue(saved.copy(shuffleOrder = listOf(0)).isValid())
        assertFalse(saved.copy(tracks = listOf(track.copy(id = "not-an-id"))).isValid())
    }
}
