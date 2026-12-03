package fr.jellypilot.app.feature.player

import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.domain.model.PlaybackPlan
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VideoPipTest {
    @Test
    fun `only prepared non-ended video can enter pip including when paused`() {
        val ready = PlayerUiState(plan = mockk<PlaybackPlan>(), isLoading = false)
        assertTrue(ready.canUsePip())
        assertFalse(ready.copy(plan = null).canUsePip())
        assertFalse(ready.copy(isLoading = true).canUsePip())
        assertFalse(ready.copy(qualityChanging = true).canUsePip())
        assertFalse(ready.copy(isEnded = true).canUsePip())
        assertFalse(ready.copy(error = AppError.Network).canUsePip())
        assertFalse(ready.copy(playerError = PlayerErrorKind.Network).canUsePip())
    }

    @Test
    fun `aspect ratio accounts for pixel shape and stays in android bounds`() {
        assertEquals(16f / 9f, pipVideoRatio(1920, 1080, 1f))
        assertEquals(2f, pipVideoRatio(1000, 1000, 2f))
        assertEquals(2.39f, pipVideoRatio(4000, 1000, 1f))
        assertEquals(1f / 2.39f, pipVideoRatio(1000, 4000, 1f))
    }

    @Test
    fun `unknown or invalid video sizes fall back safely`() {
        assertEquals(DEFAULT_PIP_RATIO, pipVideoRatio(0, 0, 1f))
        assertEquals(DEFAULT_PIP_RATIO, pipVideoRatio(1920, 1080, Float.NaN))
        assertEquals(DEFAULT_PIP_RATIO, pipVideoRatio(1920, 1080, 0f))
    }
}
