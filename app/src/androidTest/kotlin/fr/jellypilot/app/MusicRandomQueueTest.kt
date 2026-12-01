package fr.jellypilot.app

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MusicRandomQueueTest {
    @Test
    fun appendingLibraryPagesDoesNotRestartOrReplaceTheCurrentTrack() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val player = ExoPlayer.Builder(instrumentation.targetContext).build()
            try {
                val first =
                    MediaItem
                        .Builder()
                        .setMediaId("first")
                        .setUri("https://example.com/first.mp3")
                        .build()
                player.setMediaItem(first)
                player.seekTo(12_000L)
                player.playWhenReady = false
                player.shuffleModeEnabled = true
                repeat(3) { page ->
                    player.addMediaItems(
                        (0 until 10).map { index ->
                            MediaItem
                                .Builder()
                                .setMediaId("$page-$index")
                                .setUri("https://example.com/$page-$index.mp3")
                                .build()
                        },
                    )
                    assertEquals("first", player.currentMediaItem?.mediaId)
                    assertEquals(12_000L, player.currentPosition)
                    assertEquals(false, player.playWhenReady)
                }
                assertEquals(31, player.mediaItemCount)
            } finally {
                player.release()
            }
        }
    }

    @Test
    fun shuffledNextTraversesAllAlbumsWithoutRepeatingTheSelectedFirstTrack() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val player = ExoPlayer.Builder(instrumentation.targetContext).build()
            try {
                val tracks =
                    (0 until 12).map { index ->
                        MediaItem
                            .Builder()
                            .setMediaId("track-$index")
                            .setUri("https://example.com/track-$index.mp3")
                            .setMediaMetadata(MediaMetadata.Builder().setAlbumTitle("album-${index / 3}").build())
                            .build()
                    }
                player.shuffleModeEnabled = true
                player.repeatMode = androidx.media3.common.Player.REPEAT_MODE_ALL
                player.setMediaItems(tracks, 5, 0L)
                val visited = mutableListOf<String>()
                val albums = mutableSetOf<String>()
                do {
                    visited.add(requireNotNull(player.currentMediaItem).mediaId)
                    albums.add(player.mediaMetadata.albumTitle.toString())
                    if (!player.hasNextMediaItem()) break
                    player.seekToNextMediaItem()
                } while (visited.size < tracks.size)
                assertEquals("track-5", visited.first())
                assertEquals(tracks.map { it.mediaId }.toSet(), visited.toSet())
                assertEquals(tracks.size, visited.size)
                assertEquals(4, albums.size)
            } finally {
                player.release()
            }
        }
    }
}
