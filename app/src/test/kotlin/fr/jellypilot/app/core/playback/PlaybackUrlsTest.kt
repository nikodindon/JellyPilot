package fr.jellypilot.app.core.playback

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlaybackUrlsTest {
    @Test
    fun `builds an authenticated direct stream url`() {
        val url = PlaybackUrls.direct("http://192.168.1.10:8096", "item-1", "source-1", "session-1")

        assertTrue(url.orEmpty().startsWith("http://192.168.1.10:8096/Videos/item-1/stream?"))
        assertTrue(url.orEmpty().contains("static=true"))
        assertTrue(url.orEmpty().contains("mediaSourceId=source-1"))
        assertTrue(url.orEmpty().contains("PlaySessionId=session-1"))
    }

    @Test
    fun `keeps a reverse proxy sub path`() {
        val url = PlaybackUrls.direct("https://example.com/jellyfin/", "item-1", "source-1", "session-1")

        assertTrue(url.orEmpty().startsWith("https://example.com/jellyfin/Videos/item-1/stream?"))
    }

    @Test
    fun `builds the hls transcode fallback`() {
        val url = PlaybackUrls.transcode("http://127.0.0.1:8096", "item-1", "source-1", "session-1")

        assertTrue(url.orEmpty().startsWith("http://127.0.0.1:8096/Videos/item-1/master.m3u8?"))
        assertTrue(url.orEmpty().contains("VideoCodec=h264"))
        assertTrue(url.orEmpty().contains("AudioCodec=aac"))
        assertTrue(url.orEmpty().contains("TranscodingProtocol=hls"))
    }

    @Test
    fun `builds a text subtitle url`() {
        val url = PlaybackUrls.subtitle("http://127.0.0.1:8096", "item-1", "source-1", 4)

        assertEquals(
            "http://127.0.0.1:8096/Videos/item-1/source-1/Subtitles/4/Stream.srt",
            url,
        )
    }

    @Test
    fun `resolves root relative and absolute server urls`() {
        assertEquals(
            "https://example.com/jellyfin/Videos/item/master.m3u8?x=1",
            PlaybackUrls.absolute(
                "https://example.com/jellyfin",
                "/Videos/item/master.m3u8?x=1",
            ),
        )
        assertEquals(
            "https://cdn.example.com/video.m3u8",
            PlaybackUrls.absolute("https://example.com", "https://cdn.example.com/video.m3u8"),
        )
        assertNull(PlaybackUrls.absolute("https://example.com", " "))
    }

    @Test
    fun `rejects invalid server urls`() {
        assertNull(PlaybackUrls.direct("not a url", "item", "source", "session"))
    }
}
