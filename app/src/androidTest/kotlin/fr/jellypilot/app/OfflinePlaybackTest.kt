package fr.jellypilot.app

import android.content.Context
import android.content.ContextWrapper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.jellypilot.app.core.network.JellyfinClient
import fr.jellypilot.app.core.playback.DeviceProfileFactory
import fr.jellypilot.app.core.security.SavedSessionStore
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.data.repository.PlaybackRepositoryImpl
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import fr.jellypilot.app.domain.model.PlaybackRequest
import fr.jellypilot.app.feature.downloads.DownloadRepository
import fr.jellypilot.app.feature.downloads.DownloadStatus
import fr.jellypilot.app.feature.downloads.DownloadStore
import fr.jellypilot.app.feature.downloads.OfflineDownload
import fr.jellypilot.app.feature.player.PlayerMediaSources
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class OfflinePlaybackTest {
    @Test
    fun cancellingSelectedTransfersPreservesReadyFilesAndOtherAccounts() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val index = File(context.cacheDir, "cancel-test-${UUID.randomUUID()}.preferences_pb")
            val store = DownloadStore(PreferenceDataStoreFactory.create { index })
            val base =
                OfflineDownload(
                    "selected",
                    "https://one.example",
                    "alice",
                    "Alice",
                    "Server",
                    MediaItem("item", "Track", MediaKind.Audio),
                    bytes = 123L,
                )
            store.putAll(
                listOf(
                    base,
                    base.copy(id = "complete", status = DownloadStatus.Ready),
                    base.copy(id = "other-account", userId = "bob"),
                    base.copy(id = "new-request"),
                ),
            )
            val cancelled =
                store.cancelActive(
                    base.serverUrl,
                    base.userId,
                    setOf("selected", "complete", "other-account"),
                )
            assertEquals(listOf("selected"), cancelled)
            assertEquals(DownloadStatus.Cancelled, store.find("selected")?.status)
            assertEquals(123L, store.find("selected")?.bytes)
            assertEquals(DownloadStatus.Ready, store.find("complete")?.status)
            assertEquals(DownloadStatus.Queued, store.find("other-account")?.status)
            assertEquals(DownloadStatus.Queued, store.find("new-request")?.status)
        }

    @Test
    fun localVideoLoadsWithoutServerAndIsIsolatedFromOtherAccounts() =
        runBlocking {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val root =
                File(
                    instrumentation.targetContext.cacheDir,
                    "offline-test-${UUID.randomUUID()}",
                ).apply { mkdirs() }
            val context =
                object : ContextWrapper(instrumentation.targetContext) {
                    override fun getNoBackupFilesDir(): File = root

                    override fun getApplicationContext(): Context = instrumentation.targetContext
                }
            val store = DownloadStore(PreferenceDataStoreFactory.create { File(root, "index.preferences_pb") })
            val owner =
                Session("https://offline.invalid", "Offline", "10.11.11", "user", "user", "test", "fake-offline-token")
            var active = owner
            val sessions = mockk<SessionManager> { every { current() } answers { active } }
            val vault = mockk<SavedSessionStore> { every { read(any()) } returns null }
            val repository = DownloadRepository(context, store, sessions, vault)
            val id = UUID.randomUUID().toString()
            val item =
                MediaItem(UUID.randomUUID().toString(), "Offline fixture", MediaKind.Movie, runtimeTicks = 10_000_000L)
            val folder = File(root, "downloads").apply { mkdirs() }
            val file = File(folder, "$id.media")
            instrumentation.context.assets.open("offline-test.mp4").use { input ->
                file.outputStream().use { input.copyTo(it) }
            }
            val entry =
                OfflineDownload(
                    id,
                    owner.serverUrl,
                    owner.userId,
                    owner.userName,
                    owner.serverName,
                    item,
                    status = DownloadStatus.Ready,
                    bytes = file.length(),
                    total = file.length(),
                )
            store.put(entry)
            val client = mockk<JellyfinClient>()
            val playback = PlaybackRepositoryImpl(client, sessions, DeviceProfileFactory(), repository, Dispatchers.IO)
            val result = playback.prepare(item.id, PlaybackRequest(offlineDownloadId = id))
            val plan = (result as fr.jellypilot.app.core.common.AppResult.Success).data
            assertTrue(plan.directUrl.orEmpty().startsWith("file:"))
            assertEquals(id, plan.offlineDownloadId)
            coVerify(exactly = 0) { client.api(any(), any()) }
            withContext(Dispatchers.Main) {
                val player = ExoPlayer.Builder(context).build()
                try {
                    val ready = CompletableDeferred<Unit>()
                    player.addListener(
                        object : Player.Listener {
                            override fun onPlaybackStateChanged(state: Int) {
                                if (state ==
                                    Player.STATE_READY
                                ) {
                                    ready.complete(Unit)
                                }
                            }

                            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                                ready.completeExceptionally(error)
                            }
                        },
                    )
                    player.setMediaSource(
                        PlayerMediaSources.build(
                            plan,
                            plan.startMode,
                            requireNotNull(plan.directUrl),
                            DefaultDataSource.Factory(context),
                        ),
                    )
                    player.prepare()
                    withTimeout(10_000) { ready.await() }
                    assertTrue(player.duration > 0)
                } finally {
                    player.release()
                }
            }
            active = owner.copy(userId = "other")
            assertNull(repository.local(id))
            active = owner
            store.update(id) { it.copy(status = DownloadStatus.Running) }
            assertNull(repository.local(id))
            store.put(entry)
            File(folder, "$id.part").writeText("partial-test")
            repository.delete(id)
            assertFalse(file.exists())
            assertFalse(File(folder, "$id.part").exists())
            assertNull(store.find(id))
        }
}
