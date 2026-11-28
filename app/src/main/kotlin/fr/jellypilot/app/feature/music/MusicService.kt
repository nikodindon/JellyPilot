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
import javax.inject.Inject

@AndroidEntryPoint
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MusicService : MediaSessionService() {
    companion object {
        val currentTitle = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    }

    @Inject lateinit var sessions: SessionManager
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val credentials = sessions.current()
        val headers =
            credentials
                ?.let {
                    mapOf("Authorization" to ImageUrls.authHeader(it.token, it.deviceId, it.deviceName))
                }.orEmpty()
        val source = DefaultHttpDataSource.Factory().setDefaultRequestProperties(headers)
        val player =
            ExoPlayer
                .Builder(this)
                .setMediaSourceFactory(DefaultMediaSourceFactory(source))
                .setAudioAttributes(
                    AudioAttributes
                        .Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    true,
                ).setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_LOCAL)
                .build()
        player.addListener(
            object : androidx.media3.common.Player.Listener {
                override fun onEvents(
                    player: androidx.media3.common.Player,
                    events: androidx.media3.common.Player.Events,
                ) {
                    currentTitle.value =
                        if (player.playbackState ==
                            androidx.media3.common.Player.STATE_IDLE
                        ) {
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
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        currentTitle.value = null
        super.onDestroy()
    }
}
