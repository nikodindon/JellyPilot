package fr.jellypilot.app.core.playback

import org.jellyfin.sdk.model.api.DlnaProfileType
import org.jellyfin.sdk.model.api.MediaStreamProtocol
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DeviceProfileFactoryTest {
    @Test
    fun `builds direct play and hls profiles from supported codecs`() {
        val profile =
            DeviceProfileFactory().build(
                videoCodecs = setOf("hevc", "h264", "av1"),
                audioCodecs = setOf("aac", "eac3", "flac"),
            )

        val videoDirectPlay = profile.directPlayProfiles.first { it.type == DlnaProfileType.VIDEO }
        assertTrue(videoDirectPlay.videoCodec.orEmpty().contains("hevc"))
        assertTrue(videoDirectPlay.audioCodec.orEmpty().contains("eac3"))
        assertTrue(videoDirectPlay.container.orEmpty().contains("mkv"))

        val transcode = profile.transcodingProfiles.first()
        assertEquals(MediaStreamProtocol.HLS, transcode.protocol)
        assertEquals("ts", transcode.container)
        assertEquals("h264", transcode.videoCodec)
        assertEquals("aac", transcode.audioCodec)
    }

    @Test
    fun `falls back to h264 and aac when no codec is detected`() {
        val profile = DeviceProfileFactory().build(emptySet(), emptySet())
        val videoDirectPlay = profile.directPlayProfiles.first { it.type == DlnaProfileType.VIDEO }

        assertEquals("h264", videoDirectPlay.videoCodec)
        assertEquals("aac", videoDirectPlay.audioCodec)
    }
}
