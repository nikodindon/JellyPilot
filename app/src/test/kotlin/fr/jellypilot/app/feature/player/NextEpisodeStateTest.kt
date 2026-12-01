package fr.jellypilot.app.feature.player

import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NextEpisodeStateTest {
    @Test
    fun `does not advance while editing or browsing the queue`() {
        val state =
            PlayerUiState(isEnded = true, randomPlayback = true, nextVideo = MediaItem("next", "Next", MediaKind.Movie))
        assertFalse(state.copy(queueEditing = true).canPlayNext)
        assertFalse(shouldOfferNextPlayback(state, cancelled = false, sheetOpen = true))
        assertFalse(shouldOfferNextPlayback(state, cancelled = true, sheetOpen = false))
        assertTrue(shouldOfferNextPlayback(state, cancelled = false, sheetOpen = false))
    }

    @Test
    fun `random queue takes precedence over normal episode ordering`() {
        val episode = MediaItem("episode", "Episode", MediaKind.Episode)
        val film = MediaItem("film", "Film", MediaKind.Movie)
        val state = PlayerUiState(isEnded = true, randomPlayback = true, nextEpisode = episode, nextVideo = film)
        org.junit.jupiter.api.Assertions
            .assertEquals(film, state.nextPlaybackItem)
        assertTrue(state.canPlayNext)
        assertFalse(state.copy(nextVideo = null).canPlayNext)
    }

    @Test
    fun `offers next episode only after current playback has ended`() {
        val next = MediaItem("next", "Episode", MediaKind.Episode)
        assertFalse(PlayerUiState(nextEpisode = next).canPlayNext)
        assertFalse(PlayerUiState(isEnded = true).canPlayNext)
        assertTrue(PlayerUiState(isEnded = true, nextEpisode = next).canPlayNext)
    }
}
