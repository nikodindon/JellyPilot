package fr.jellypilot.app.core.playback

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlaybackMathTest {
    @Test
    fun `converts ticks to milliseconds`() {
        assertEquals(0L, PlaybackMath.ticksToMs(null))
        assertEquals(1_500L, PlaybackMath.ticksToMs(15_000_000L))
        assertEquals(15_000_000L, PlaybackMath.msToTicks(1_500L))
    }

    @Test
    fun `resumes from a meaningful position`() {
        assertEquals(
            1_200_000L,
            PlaybackMath.resumePositionMs(
                positionTicks = 12_000_000_000L,
                runtimeTicks = 60_000_000_000L,
            ),
        )
    }

    @Test
    fun `does not resume at the beginning or after ninety percent`() {
        assertEquals(0L, PlaybackMath.resumePositionMs(2_000_000L, 60_000_000L))
        assertEquals(0L, PlaybackMath.resumePositionMs(55_000_000_000L, 60_000_000_000L))
    }

    @Test
    fun `marks watched at ninety percent`() {
        assertFalse(PlaybackMath.shouldMarkWatched(8_999L, 10_000L))
        assertTrue(PlaybackMath.shouldMarkWatched(9_000L, 10_000L))
        assertFalse(PlaybackMath.shouldMarkWatched(20_000L, 0L))
    }
}
