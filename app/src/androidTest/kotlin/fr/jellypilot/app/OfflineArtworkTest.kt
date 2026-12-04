package fr.jellypilot.app

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.jellypilot.app.core.datastore.MusicQueueStore
import fr.jellypilot.app.core.playback.MusicQueueSnapshot
import fr.jellypilot.app.core.playback.SavedMusicTrack
import fr.jellypilot.app.core.security.SavedSessionStore
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import fr.jellypilot.app.feature.downloads.ArtworkStatus
import fr.jellypilot.app.feature.downloads.DownloadRepository
import fr.jellypilot.app.feature.downloads.DownloadStatus
import fr.jellypilot.app.feature.downloads.DownloadStore
import fr.jellypilot.app.feature.downloads.OfflineDownload
import fr.jellypilot.app.feature.downloads.artworkFiles
import fr.jellypilot.app.feature.downloads.validArtworkImage
import fr.jellypilot.app.feature.music.MusicQueuePersistence
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class OfflineArtworkTest {
    @Test
    fun localArtworkSurvivesQueueRestorationAndIsDeletedOnlyWithItsOwnedDownload() =
        runBlocking {
            val target = InstrumentationRegistry.getInstrumentation().targetContext
            val root = File(target.cacheDir, "artwork-test-${UUID.randomUUID()}").apply { mkdirs() }
            val context =
                object : ContextWrapper(target) {
                    override fun getNoBackupFilesDir(): File = root

                    override fun getApplicationContext(): Context = target
                }
            val store = DownloadStore(PreferenceDataStoreFactory.create { File(root, "index.preferences_pb") })
            val music = MusicQueueStore(PreferenceDataStoreFactory.create { File(root, "music.preferences_pb") })
            val owner =
                Session("https://offline.invalid", "Offline", "10.11.11", "user", "User", "device", "fake-token")
            var active = owner
            val sessions = mockk<SessionManager> { every { current() } answers { active } }
            val vault = mockk<SavedSessionStore> { every { read(any()) } returns null }
            val repository = DownloadRepository(context, store, sessions, vault)
            val id = UUID.randomUUID().toString()
            val directory = File(root, "downloads").apply { mkdirs() }
            val media = File(directory, "$id.media").apply { writeText("original-media") }
            val image = artworkFiles(directory, id).first()
            val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
            try {
                image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } finally {
                bitmap.recycle()
            }
            assertTrue(validArtworkImage(image))
            val item =
                MediaItem(
                    UUID.randomUUID().toString(),
                    "Track",
                    MediaKind.Audio,
                    posterUrl = "https://offline.invalid/Items/album/Images/Primary",
                )
            store.put(
                OfflineDownload(
                    id,
                    owner.serverUrl,
                    owner.userId,
                    owner.userName,
                    owner.serverName,
                    item,
                    status = DownloadStatus.Ready,
                    bytes = media.length(),
                    total = media.length(),
                    artworkStatus = ArtworkStatus.Ready,
                ),
            )
            val local = requireNotNull(repository.local(id))
            assertTrue(
                local.first.localArtworkUri
                    .orEmpty()
                    .startsWith("file:"),
            )
            val track = SavedMusicTrack(item.id, "Track", artworkItemId = "old-remote-artwork", offlineDownloadId = id)
            music.saveMusicQueue(MusicQueueSnapshot(owner.serverUrl, owner.userId, listOf(track), 0, 0, false, 0))
            withContext(Dispatchers.Main) {
                val player = ExoPlayer.Builder(target).build()
                val persistence = MusicQueuePersistence(music, owner, repository)
                try {
                    persistence.restore(player)
                    assertEquals(local.first.localArtworkUri, player.mediaMetadata.artworkUri.toString())
                    assertFalse(player.playWhenReady)
                } finally {
                    persistence.close(player)
                    player.release()
                }
            }
            image.writeText("corrupt-image")
            assertNull(repository.local(id)?.first?.localArtworkUri)
            assertEquals(ArtworkStatus.Missing, repository.local(id)?.first?.artworkStatus)
            active = owner.copy(userId = "other")
            assertNull(repository.local(id))
            repository.delete(id)
            assertTrue(image.exists())
            active = owner
            repository.delete(id)
            assertFalse(media.exists())
            assertTrue(artworkFiles(directory, id).none { it.exists() })
        }

    @Test
    fun invalidImagesDoNotBecomeOfflineArtwork() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val image = File(context.cacheDir, "invalid-artwork-${UUID.randomUUID()}")
        try {
            image.writeText("<html>not an image</html>")
            assertFalse(validArtworkImage(image))
        } finally {
            image.delete()
        }
    }
}
