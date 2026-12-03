package fr.jellypilot.app.feature.music

import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dagger.hilt.android.AndroidEntryPoint
import fr.jellypilot.app.core.network.ImageUrls
import fr.jellypilot.app.core.security.SessionManager
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MusicService : MediaSessionService() {
    companion object {
        private const val CHECKPOINT_INTERVAL_MS = 5_000L
        private const val BUFFER_TIMEOUT_MS = 45_000L
        val currentTitle = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
        val playbackTimedOut = kotlinx.coroutines.flow.MutableStateFlow(false)
        private var localPlayer: java.lang.ref.WeakReference<androidx.media3.common.Player>? = null

        internal fun stopOfflineDownload(id: String) {
            val player = localPlayer?.get() ?: return
            if (player.currentMediaItem
                    ?.mediaMetadata
                    ?.extras
                    ?.getString("offlineDownloadId") == id
            ) {
                player.pause()
                player.stop()
                player.clearMediaItems()
            }
        }
    }

    @Inject lateinit var sessions: SessionManager

    @Inject lateinit var settings: fr.jellypilot.app.core.datastore.MusicQueueStore

    @Inject lateinit var downloads: fr.jellypilot.app.feature.downloads.DownloadRepository
    private var session: MediaSession? = null
    private var persistence: MusicQueuePersistence? = null
    private var ownerKey: String? = null
    private var scope =
        kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate,
        )

    override fun onCreate() {
        super.onCreate()
        createPlayback()
    }

    private fun createPlayback() {
        playbackTimedOut.value = false
        val credentials =
            sessions.current() ?: run {
                stopSelf()
                return
            }
        ownerKey = "${credentials.serverUrl}|${credentials.userId}"
        val headers =
            credentials
                .let {
                    mapOf("Authorization" to ImageUrls.authHeader(it.token, it.deviceId, it.deviceName))
                }
        val source = DefaultHttpDataSource.Factory().setDefaultRequestProperties(headers)
        val player =
            ExoPlayer
                .Builder(this)
                .setMediaSourceFactory(
                    DefaultMediaSourceFactory(
                        androidx.media3.datasource.DefaultDataSource
                            .Factory(this, source),
                    ),
                ).setAudioAttributes(
                    AudioAttributes
                        .Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    true,
                ).setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_LOCAL)
                .build()
        // The reference is used only on main when deleting a currently playing local file.
        localPlayer = java.lang.ref.WeakReference(player)
        player.addListener(
            object : androidx.media3.common.Player.Listener {
                override fun onEvents(
                    player: androidx.media3.common.Player,
                    events: androidx.media3.common.Player.Events,
                ) {
                    if (player.playbackState ==
                        androidx.media3.common.Player.STATE_READY
                    ) {
                        playbackTimedOut.value = false
                    }
                    currentTitle.value =
                        if (player.mediaItemCount == 0) {
                            null
                        } else {
                            player.mediaMetadata.title?.toString()
                        }
                }
            },
        )
        val activity =
            android.app.PendingIntent.getActivity(
                this,
                0,
                android.content.Intent(this, fr.jellypilot.app.MainActivity::class.java),
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
            )
        session = MediaSession.Builder(this, player).setSessionActivity(activity).build()
        credentials.let { owner ->
            val store = MusicQueuePersistence(settings, owner, downloads).also { persistence = it }
            scope.launch {
                try {
                    store.restore(player)
                } catch (_: java.io.IOException) {
                    // Empty resume state is safe.
                }
                player.addListener(
                    object : androidx.media3.common.Player.Listener {
                        override fun onEvents(
                            player: androidx.media3.common.Player,
                            events: androidx.media3.common.Player.Events,
                        ) {
                            if (events.containsAny(
                                    androidx.media3.common.Player.EVENT_TIMELINE_CHANGED,
                                    androidx.media3.common.Player.EVENT_MEDIA_ITEM_TRANSITION,
                                    androidx.media3.common.Player.EVENT_PLAY_WHEN_READY_CHANGED,
                                    androidx.media3.common.Player.EVENT_POSITION_DISCONTINUITY,
                                    androidx.media3.common.Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                                    androidx.media3.common.Player.EVENT_REPEAT_MODE_CHANGED,
                                )
                            ) {
                                store.checkpoint(
                                    player,
                                    events.contains(androidx.media3.common.Player.EVENT_TIMELINE_CHANGED),
                                )
                            }
                        }
                    },
                )
                var bufferingSince: Long? = null
                while (true) {
                    kotlinx.coroutines.delay(CHECKPOINT_INTERVAL_MS)
                    store.checkpoint(player)
                    if (player.playbackState == androidx.media3.common.Player.STATE_BUFFERING && player.playWhenReady) {
                        val now = android.os.SystemClock.elapsedRealtime()
                        val start = bufferingSince ?: now.also { bufferingSince = it }
                        if (now - start >= BUFFER_TIMEOUT_MS) {
                            player.pause()
                            player.stop()
                            playbackTimedOut.value = true
                            bufferingSince = null
                        }
                    } else {
                        bufferingSince = null
                    }
                }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        val active = sessions.current()
        val key = active?.let { "${it.serverUrl}|${it.userId}" }
        if (key != ownerKey) {
            releasePlayback()
            scope =
                kotlinx.coroutines.CoroutineScope(
                    kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate,
                )
            if (active != null) createPlayback()
        }
        return session
    }

    override fun onDestroy() {
        releasePlayback()
        super.onDestroy()
    }

    private fun releasePlayback() {
        localPlayer = null
        session?.run {
            persistence?.close(player)
            scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
            player.release()
            release()
        }
        session = null
        persistence = null
        ownerKey = null
        currentTitle.value = null
        playbackTimedOut.value = false
    }
}
