package fr.jellypilot.app.feature.player

import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NextEpisodeStateTest {
    @Test
    fun `offers next episode only after current playback has ended`() {
        val next = MediaItem("next", "Episode", MediaKind.Episode)
        assertFalse(PlayerUiState(nextEpisode = next).canPlayNext)
        assertFalse(PlayerUiState(isEnded = true).canPlayNext)
        assertTrue(PlayerUiState(isEnded = true, nextEpisode = next).canPlayNext)
    }
}
