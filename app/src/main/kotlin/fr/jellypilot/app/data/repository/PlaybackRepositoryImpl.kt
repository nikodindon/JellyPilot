package fr.jellypilot.app.data.repository

import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.common.IoDispatcher
import fr.jellypilot.app.core.network.JellyfinClient
import fr.jellypilot.app.core.network.runCatchingApi
import fr.jellypilot.app.core.playback.DeviceProfileFactory
import fr.jellypilot.app.core.playback.PlaybackMath
import fr.jellypilot.app.core.playback.PlaybackUrls
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.domain.model.PlaybackAudioTrack
import fr.jellypilot.app.domain.model.PlaybackMode
import fr.jellypilot.app.domain.model.PlaybackPlan
import fr.jellypilot.app.domain.model.PlaybackSubtitleTrack
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PlaybackInfoDto
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackRepositoryImpl
    @Inject
    constructor(
        private val client: JellyfinClient,
        private val sessionManager: SessionManager,
        private val deviceProfileFactory: DeviceProfileFactory,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) : PlaybackRepository {
        override suspend fun prepare(itemId: String): AppResult<PlaybackPlan> =
            withContext(io) {
                runCatchingApi {
                    val session = sessionManager.require()
                    val userId = UUID.fromString(session.userId)
                    val itemUuid = UUID.fromString(itemId)
                    val api = client.api(session.serverUrl, session.token)
                    val item =
                        api.userLibraryApi
                            .getItem(itemId = itemUuid, userId = userId)
                            .content
                    val runtimeTicks = item.runTimeTicks
                    val startPositionMs =
                        PlaybackMath.resumePositionMs(
                            positionTicks = item.userData?.playbackPositionTicks,
                            runtimeTicks = runtimeTicks,
                        )
                    val playbackInfo =
                        api.mediaInfoApi
                            .getPostedPlaybackInfo(
                                itemUuid,
                                PlaybackInfoDto(
                                    userId = userId,
                                    startTimeTicks = PlaybackMath.msToTicks(startPositionMs),
                                    deviceProfile = deviceProfileFactory.build(),
                                    enableDirectPlay = true,
                                    enableDirectStream = true,
                                    enableTranscoding = true,
                                    allowVideoStreamCopy = true,
                                    allowAudioStreamCopy = true,
                                    autoOpenLiveStream = false,
                                    alwaysBurnInSubtitleWhenTranscoding = false,
                                ),
                            ).content
                    val source =
                        playbackInfo.mediaSources
                            .firstOrNull { !it.id.isNullOrBlank() }
                            ?: return@runCatchingApi AppResult.Failure(AppError.NotFound)
                    val mediaSourceId = source.id ?: itemUuid.toString()
                    val playSessionId =
                        playbackInfo.playSessionId?.takeIf { it.isNotBlank() }
                            ?: UUID.randomUUID().toString()
                    val directUrl =
                        if (source.supportsDirectPlay || source.supportsDirectStream) {
                            PlaybackUrls.direct(session.serverUrl, itemId, mediaSourceId, playSessionId)
                        } else {
                            null
                        }
                    val transcodeUrl =
                        PlaybackUrls.absolute(session.serverUrl, source.transcodingUrl)
                            ?: PlaybackUrls.transcode(session.serverUrl, itemId, mediaSourceId, playSessionId)
                    val mode =
                        when {
                            source.supportsDirectPlay && directUrl != null -> PlaybackMode.DirectPlay
                            source.supportsDirectStream && directUrl != null -> PlaybackMode.DirectStream
                            else -> PlaybackMode.Transcode
                        }
                    if (directUrl == null && transcodeUrl == null) {
                        return@runCatchingApi AppResult.Failure(AppError.Unknown)
                    }
                    val streams = source.mediaStreams.orEmpty()
                    val audioTracks =
                        streams
                            .filter { it.type == MediaStreamType.AUDIO }
                            .sortedBy { it.index }
                            .map { stream ->
                                PlaybackAudioTrack(
                                    index = stream.index,
                                    label =
                                        stream.displayTitle?.takeIf { it.isNotBlank() }
                                            ?: stream.language?.uppercase()
                                            ?: "Audio ${stream.index + 1}",
                                    language = stream.language,
                                    codec = stream.codec,
                                    channels = stream.channels,
                                    isDefault =
                                        stream.isDefault || stream.index == source.defaultAudioStreamIndex,
                                )
                            }
                    val subtitleTracks =
                        streams
                            .filter { it.type == MediaStreamType.SUBTITLE && it.isTextSubtitleStream }
                            .sortedBy { it.index }
                            .mapNotNull { stream ->
                                val url =
                                    PlaybackUrls.subtitle(
                                        serverUrl = session.serverUrl,
                                        itemId = itemId,
                                        mediaSourceId = mediaSourceId,
                                        streamIndex = stream.index,
                                    ) ?: return@mapNotNull null
                                PlaybackSubtitleTrack(
                                    index = stream.index,
                                    label =
                                        stream.displayTitle?.takeIf { it.isNotBlank() }
                                            ?: stream.language?.uppercase()
                                            ?: "Subtitle ${stream.index + 1}",
                                    language = stream.language,
                                    codec = stream.codec,
                                    url = url,
                                    isDefault = stream.index == source.defaultSubtitleStreamIndex,
                                )
                            }
                    AppResult.Success(
                        PlaybackPlan(
                            itemId = itemId,
                            title = item.name.orEmpty(),
                            seriesName = item.seriesName,
                            seasonNumber = item.parentIndexNumber,
                            episodeNumber = item.indexNumber,
                            mediaSourceId = mediaSourceId,
                            playSessionId = playSessionId,
                            startMode = mode,
                            directUrl = directUrl,
                            transcodeUrl = transcodeUrl,
                            durationMs = PlaybackMath.ticksToMs(source.runTimeTicks ?: runtimeTicks),
                            startPositionMs = startPositionMs,
                            audioTracks = audioTracks,
                            subtitleTracks = subtitleTracks,
                            defaultAudioIndex =
                                source.defaultAudioStreamIndex
                                    ?: audioTracks.firstOrNull { it.isDefault }?.index,
                            defaultSubtitleIndex =
                                source.defaultSubtitleStreamIndex
                                    ?.takeIf { index -> subtitleTracks.any { it.index == index } },
                        ),
                    )
                }
            }
    }
