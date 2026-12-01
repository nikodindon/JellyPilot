package fr.jellypilot.app.core.playback

import fr.jellypilot.app.domain.model.PlaybackQuality
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlaybackQualityTest {
    @Test
    fun `manual budgets include audio and force h264 encoding with resolution caps`() {
        PlaybackQuality.entries.filter { it.requiresTranscoding }.forEach { quality ->
            assertEquals(quality.bitrate, quality.videoBitrate!! + quality.audioBitrate)
            assertTrue(quality.videoBitrate!! > 0)
            val url =
                PlaybackUrls
                    .withQuality(
                        "https://example.com/jellyfin/Videos/id/master.m3u8?StartTimeTicks=123" +
                            "&PlaySessionId=session&AudioStreamIndex=2",
                        quality,
                    )!!
                    .toHttpUrl()
            assertEquals(quality.width.toString(), url.queryParameter("MaxWidth"))
            assertEquals(quality.height.toString(), url.queryParameter("MaxHeight"))
            assertEquals(quality.videoBitrate.toString(), url.queryParameter("VideoBitrate"))
            assertEquals(quality.audioBitrate.toString(), url.queryParameter("AudioBitrate"))
            assertEquals("false", url.queryParameter("AllowVideoStreamCopy"))
            assertEquals("false", url.queryParameter("AllowAudioStreamCopy"))
            assertEquals("h264", url.queryParameter("VideoCodec"))
            assertEquals("123", url.queryParameter("StartTimeTicks"))
            assertEquals("2", url.queryParameter("AudioStreamIndex"))
            assertEquals("session", url.queryParameter("PlaySessionId"))
            assertTrue(url.encodedPath.startsWith("/jellyfin/"))
        }
    }

    @Test
    fun `removes duplicate case variant caps and does not change original URLs`() {
        val source = "https://example.com/master.m3u8?videoBitrate=99000000&VideoBitrate=88000000&maxwidth=4096"
        val url = PlaybackUrls.withQuality(source, PlaybackQuality.VeryLow)!!.toHttpUrl()
        assertEquals(1, url.queryParameterNames.count { it.equals("VideoBitrate", ignoreCase = true) })
        assertEquals(1, url.queryParameterNames.count { it.equals("MaxWidth", ignoreCase = true) })
        assertEquals("336000", url.queryParameter("VideoBitrate"))
        assertEquals(source, PlaybackUrls.withQuality(source, PlaybackQuality.Original))
        assertNull(PlaybackUrls.withQuality(null, PlaybackQuality.Hd))
        assertFalse(PlaybackQuality.Original.requiresTranscoding)
        assertNull(PlaybackQuality.Original.bitrate)
    }

    @Test
    fun `unknown saved preferences safely default to original`() {
        assertEquals(PlaybackQuality.Original, PlaybackQuality.fromStored("removed-preset"))
        assertEquals(PlaybackQuality.Original, PlaybackQuality.fromStored(null))
        assertEquals(PlaybackQuality.Low, PlaybackQuality.fromStored("Low"))
    }
}
