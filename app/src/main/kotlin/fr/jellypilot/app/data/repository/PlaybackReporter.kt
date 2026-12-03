package fr.jellypilot.app.data.repository

import android.util.Log
import fr.jellypilot.app.BuildConfig
import fr.jellypilot.app.core.common.IoDispatcher
import fr.jellypilot.app.core.network.JellyfinClient
import fr.jellypilot.app.core.playback.PlaybackMath
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.domain.model.PlaybackMode
import fr.jellypilot.app.domain.model.PlaybackPlan
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.request.OnPlaybackProgressRequest
import org.jellyfin.sdk.model.api.request.OnPlaybackStartRequest
import org.jellyfin.sdk.model.api.request.OnPlaybackStoppedRequest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reports playback state to Jellyfin so resume points, dashboards and watched status stay
 * in sync. Requests are fire-and-forget and never block the player UI.
 */
@Singleton
class PlaybackReporter
    @Inject
    constructor(
        private val client: JellyfinClient,
        private val sessionManager: SessionManager,
        @IoDispatcher io: CoroutineDispatcher,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + io)
        private val reports = Channel<suspend () -> Unit>(Channel.UNLIMITED)

        init {
            scope.launch { for (report in reports) report() }
        }

        fun start(
            plan: PlaybackPlan,
            positionMs: Long,
            mode: PlaybackMode,
            audioStreamIndex: Int?,
            subtitleStreamIndex: Int?,
            isPaused: Boolean = false,
        ) {
            if (plan.offlineDownloadId != null) return
            report("start") { session ->
                client
                    .api(session.serverUrl, session.token)
                    .playStateApi
                    .onPlaybackStart(
                        OnPlaybackStartRequest(
                            itemId = UUID.fromString(plan.itemId),
                            mediaSourceId = plan.mediaSourceId,
                            audioStreamIndex = audioStreamIndex ?: plan.defaultAudioIndex,
                            subtitleStreamIndex = subtitleStreamIndex,
                            playMethod = mode.toPlayMethod(),
                            playSessionId = plan.playSessionId,
                            canSeek = true,
                        ),
                    )
                client
                    .api(session.serverUrl, session.token)
                    .playStateApi
                    .onPlaybackProgress(
                        OnPlaybackProgressRequest(
                            itemId = UUID.fromString(plan.itemId),
                            mediaSourceId = plan.mediaSourceId,
                            positionTicks = PlaybackMath.msToTicks(positionMs),
                            audioStreamIndex = audioStreamIndex ?: plan.defaultAudioIndex,
                            subtitleStreamIndex = subtitleStreamIndex,
                            volumeLevel = 100,
                            playMethod = mode.toPlayMethod(),
                            playSessionId = plan.playSessionId,
                            isPaused = isPaused,
                            isMuted = false,
                        ),
                    )
            }
        }

        fun progress(
            plan: PlaybackPlan,
            positionMs: Long,
            mode: PlaybackMode,
            audioStreamIndex: Int?,
            subtitleStreamIndex: Int?,
            isPaused: Boolean,
        ) {
            if (plan.offlineDownloadId != null) return
            report("progress") { session ->
                client
                    .api(session.serverUrl, session.token)
                    .playStateApi
                    .onPlaybackProgress(
                        OnPlaybackProgressRequest(
                            itemId = UUID.fromString(plan.itemId),
                            mediaSourceId = plan.mediaSourceId,
                            positionTicks = PlaybackMath.msToTicks(positionMs),
                            audioStreamIndex = audioStreamIndex ?: plan.defaultAudioIndex,
                            subtitleStreamIndex = subtitleStreamIndex,
                            volumeLevel = 100,
                            playMethod = mode.toPlayMethod(),
                            playSessionId = plan.playSessionId,
                            isPaused = isPaused,
                            isMuted = false,
                        ),
                    )
            }
        }

        fun stop(
            plan: PlaybackPlan,
            positionMs: Long,
        ) {
            if (plan.offlineDownloadId != null) return
            report("stop") { session ->
                client
                    .api(session.serverUrl, session.token)
                    .playStateApi
                    .onPlaybackStopped(
                        OnPlaybackStoppedRequest(
                            itemId = UUID.fromString(plan.itemId),
                            mediaSourceId = plan.mediaSourceId,
                            positionTicks = PlaybackMath.msToTicks(positionMs),
                            playSessionId = plan.playSessionId,
                        ),
                    )
            }
        }

        fun markPlayed(itemId: String) {
            report("watched") { session ->
                client
                    .api(session.serverUrl, session.token)
                    .playStateApi
                    .markPlayedItem(
                        userId = UUID.fromString(session.userId),
                        itemId = UUID.fromString(itemId),
                    )
            }
        }

        private fun report(
            label: String,
            block: suspend (Session) -> Unit,
        ) {
            val session = sessionManager.current() ?: return
            reports.trySend {
                runCatching { block(session) }
                    .onFailure {
                        if (BuildConfig.DEBUG) {
                            Log.d("JellyPilotPlayback", "Playback $label report failed: ${it.javaClass.simpleName}")
                        }
                    }
            }
        }
    }

private fun PlaybackMode.toPlayMethod(): PlayMethod =
    when (this) {
        PlaybackMode.DirectPlay -> PlayMethod.DIRECT_PLAY
        PlaybackMode.DirectStream -> PlayMethod.DIRECT_STREAM
        PlaybackMode.Transcode -> PlayMethod.TRANSCODE
    }
