package fr.jellypilot.app.feature.music

import androidx.media3.common.Player
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test

class MusicTransportTest {
    @Test
    fun `prepares stopped playback before restarting`() {
        val player = mockk<Player>(relaxed = true)
        every { player.playbackState } returns Player.STATE_IDLE
        toggleMusicPlayback(player)
        verify(exactly = 1) { player.prepare() }
        verify(exactly = 1) { player.play() }
    }

    @Test
    fun `pauses pending playback including buffering`() {
        val player = mockk<Player>(relaxed = true)
        every { player.playbackState } returns Player.STATE_BUFFERING
        every { player.playWhenReady } returns true
        toggleMusicPlayback(player)
        verify(exactly = 1) { player.pause() }
        verify(exactly = 0) { player.play() }
    }

    @Test
    fun `restarts the ended track before playing`() {
        val player = mockk<Player>(relaxed = true)
        every { player.playbackState } returns Player.STATE_ENDED
        toggleMusicPlayback(player)
        verify(exactly = 1) { player.seekToDefaultPosition() }
        verify(exactly = 1) { player.play() }
    }
}
