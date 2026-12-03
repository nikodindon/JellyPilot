package fr.jellypilot.app.feature.downloads

import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OfflineDownloadTest {
    @Test
    fun `download index retains origin without an access token or media URL`() {
        val entry =
            OfflineDownload(
                "download",
                "https://server.example",
                "alice-id",
                "Alice",
                "Server",
                MediaItem("item", "Track", MediaKind.Audio),
            )
        assertTrue(entry.belongsTo("https://server.example", "alice-id"))
        assertFalse(entry.belongsTo("https://server.example", "bob-id"))
        assertFalse(entry.belongsTo("https://other.example", "alice-id"))
        assertEquals(entry, Json.decodeFromString<OfflineDownload>(Json.encodeToString(entry)))
        assertFalse(Json.encodeToString(entry).contains("stream?"))
    }

    @Test
    fun `only individual playable originals can be downloaded`() {
        assertTrue(MediaItem("id", "Track", MediaKind.Audio).canDownload())
        assertTrue(MediaItem("id", "Movie", MediaKind.Movie).canDownload())
        assertTrue(MediaItem("id", "Episode", MediaKind.Episode).canDownload())
        assertFalse(MediaItem("id", "Album", MediaKind.Album).canDownload())
        assertFalse(MediaItem("id", "Series", MediaKind.Series).canDownload())
    }
}
