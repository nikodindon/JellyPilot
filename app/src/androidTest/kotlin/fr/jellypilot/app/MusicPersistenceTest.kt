package fr.jellypilot.app

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.jellypilot.app.core.datastore.MusicQueueStore
import fr.jellypilot.app.core.playback.MusicQueueSnapshot
import fr.jellypilot.app.core.playback.SavedMusicTrack
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.feature.music.MusicQueuePersistence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MusicPersistenceTest {
    @Test
    fun savedQueueRestoresPausedAndCannotCrossAccountBoundaries() =
        runBlocking {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            // Isolated cache file: never open the personal app's preferences or queue.
            val file =
                java.io.File(
                    instrumentation.targetContext.cacheDir,
                    "music-test-${java.util.UUID.randomUUID()}.preferences_pb",
                )
            val store =
                MusicQueueStore(
                    androidx.datastore.preferences.core.PreferenceDataStoreFactory
                        .create { file },
                )
            val owner =
                Session(
                    "https://example.com/jellyfin",
                    "Test",
                    "10.11.11",
                    "user",
                    "user",
                    "test",
                    "never-persist-this-token",
                )
            val track = SavedMusicTrack("00000000-0000-0000-0000-000000000001", "Title", "Artist", "Album")
            val snapshot =
                MusicQueueSnapshot(
                    owner.serverUrl,
                    owner.userId,
                    listOf(
                        track,
                        track.copy(id = "00000000-0000-0000-0000-000000000002"),
                        track.copy(id = "00000000-0000-0000-0000-000000000003"),
                    ),
                    0,
                    12000L,
                    true,
                    Player.REPEAT_MODE_ALL,
                    listOf(2, 0, 1),
                )
            try {
                store.saveMusicQueue(snapshot)
                withContext(Dispatchers.Main) {
                    val player = ExoPlayer.Builder(instrumentation.targetContext).build()
                    val persistence = MusicQueuePersistence(store, owner)
                    try {
                        persistence.restore(player)
                        assertEquals(3, player.mediaItemCount)
                        assertEquals(track.id, player.currentMediaItem?.mediaId)
                        assertEquals(12000L, player.currentPosition)
                        assertFalse(player.playWhenReady)
                        assertEquals(true, player.shuffleModeEnabled)
                        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
                        assertEquals(1, player.nextMediaItemIndex)
                        assertEquals(2, player.previousMediaItemIndex)
                        assertEquals(
                            "https://example.com/jellyfin/Audio/${track.id}/stream?static=true",
                            player.currentMediaItem
                                ?.localConfiguration
                                ?.uri
                                .toString(),
                        )
                        assertFalse(player.currentMediaItem.toString().contains(owner.token))
                    } finally {
                        persistence.close(player)
                        player.release()
                    }
                }
                withContext(Dispatchers.Main) {
                    val player = ExoPlayer.Builder(instrumentation.targetContext).build()
                    val persistence = MusicQueuePersistence(store, owner.copy(userId = "other"))
                    try {
                        persistence.restore(player)
                        assertEquals(0, player.mediaItemCount)
                    } finally {
                        persistence.close(player)
                        player.release()
                    }
                }
            } finally {
                store.clearMusicQueue()
            }
        }
}
