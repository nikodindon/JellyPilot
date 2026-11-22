package fr.jellypilot.app.core.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class FormattersTest {
    @Test
    fun `converts Jellyfin ticks to hours and minutes`() {
        val ticksForTwoHoursTwelveMinutes = 2L * 60 * 60 * 10_000_000 + 12L * 60 * 10_000_000

        val parts = runtimeParts(ticksForTwoHoursTwelveMinutes)

        assertEquals(RuntimeParts(hours = 2, minutes = 12), parts)
    }

    @Test
    fun `returns null for missing or invalid runtimes`() {
        assertNull(runtimeParts(null))
        assertNull(runtimeParts(0))
        assertNull(runtimeParts(-1))
    }

    @Test
    fun `computes and clamps playback progress`() {
        assertEquals(0.5f, playbackProgress(positionTicks = 50, runtimeTicks = 100))
        assertEquals(1f, playbackProgress(positionTicks = 120, runtimeTicks = 100))
        assertEquals(0f, playbackProgress(positionTicks = -10, runtimeTicks = 100))
        assertNull(playbackProgress(positionTicks = null, runtimeTicks = 100))
        assertNull(playbackProgress(positionTicks = 10, runtimeTicks = 0))
    }

    @Test
    fun `formats ratings with one decimal`() {
        assertEquals("8,1", formatRating(8.14f).replace('.', ','))
    }
}
