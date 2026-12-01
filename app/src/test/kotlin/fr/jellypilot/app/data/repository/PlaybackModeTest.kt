package fr.jellypilot.app.data.repository

import fr.jellypilot.app.domain.model.PlaybackMode
import fr.jellypilot.app.domain.model.PlaybackQuality
import io.mockk.every
import io.mockk.mockk
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlaybackModeTest {
    @Test
    fun `manual caps cannot accidentally choose an unbounded direct stream`() {
        val source =
            mockk<MediaSourceInfo> {
                every { supportsDirectPlay } returns true
                every { supportsDirectStream } returns true
            }
        assertEquals(
            PlaybackMode.DirectPlay,
            playbackMode(source, "https://example.com/video", PlaybackQuality.Original),
        )
        assertEquals(PlaybackMode.Transcode, playbackMode(source, "https://example.com/video", PlaybackQuality.Low))
        assertEquals(PlaybackMode.Transcode, playbackMode(source, null, PlaybackQuality.Original))
    }
}
