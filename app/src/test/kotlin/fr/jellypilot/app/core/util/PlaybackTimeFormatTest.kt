package fr.jellypilot.app.core.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlaybackTimeFormatTest {
    @Test
    fun `formats minutes and seconds`() {
        assertEquals("0:00", formatPlaybackTime(0L))
        assertEquals("2:05", formatPlaybackTime(125_000L))
        assertEquals("0:00", formatPlaybackTime(-4_000L))
    }

    @Test
    fun `formats long playback positions with hours`() {
        assertEquals("1:02:03", formatPlaybackTime(3_723_000L))
    }

    @Test
    fun `formats common playback speeds`() {
        assertEquals("1×", playbackSpeedLabel(1f))
        assertEquals("1.25×", playbackSpeedLabel(1.25f))
    }
}
