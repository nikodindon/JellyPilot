package fr.jellypilot.app.core.playback

import android.media.MediaCodecList
import fr.jellypilot.app.domain.model.PlaybackQuality
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.DlnaProfileType
import org.jellyfin.sdk.model.api.EncodingContext
import org.jellyfin.sdk.model.api.MediaStreamProtocol
import org.jellyfin.sdk.model.api.SubtitleDeliveryMethod
import org.jellyfin.sdk.model.deviceprofile.buildDeviceProfile
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Describes the device to Jellyfin using codecs reported by MediaCodecList.
 * Jellyfin then prefers direct play and only falls back to HLS transcoding when needed.
 */
@Singleton
@Suppress("SpreadOperator")
class DeviceProfileFactory
    @Inject
    constructor() {
        fun build(quality: PlaybackQuality = PlaybackQuality.Original): DeviceProfile =
            build(
                videoCodecs = detectCodecs(VIDEO_MIME_TO_JELLYFIN),
                audioCodecs = detectCodecs(AUDIO_MIME_TO_JELLYFIN),
                quality = quality,
            )

        internal fun build(
            videoCodecs: Set<String>,
            audioCodecs: Set<String>,
            quality: PlaybackQuality = PlaybackQuality.Original,
        ): DeviceProfile {
            val supportedVideo = videoCodecs.ifEmpty { FALLBACK_VIDEO_CODECS }.sorted()
            val supportedAudio = audioCodecs.ifEmpty { FALLBACK_AUDIO_CODECS }.sorted()

            val profile =
                buildDeviceProfile {
                    name = "JellyPilot Android"
                    maxStreamingBitrate = quality.bitrate ?: MAX_STREAMING_BITRATE
                    maxStaticBitrate = quality.bitrate ?: MAX_STREAMING_BITRATE
                    directPlayProfile {
                        type = DlnaProfileType.VIDEO
                        container(*DIRECT_CONTAINERS)
                        videoCodec(*supportedVideo.toTypedArray())
                        audioCodec(*supportedAudio.toTypedArray())
                    }
                    directPlayProfile {
                        type = DlnaProfileType.AUDIO
                        container(*AUDIO_CONTAINERS)
                        audioCodec(*supportedAudio.toTypedArray())
                    }
                    transcodingProfile {
                        type = DlnaProfileType.VIDEO
                        context = EncodingContext.STREAMING
                        protocol = MediaStreamProtocol.HLS
                        container = "ts"
                        videoCodec("h264")
                        audioCodec("aac")
                        maxAudioChannels = "2"
                        segmentLength = HLS_SEGMENT_LENGTH_SECONDS
                        minSegments = HLS_MIN_SEGMENTS
                        breakOnNonKeyFrames = false
                    }
                    subtitleProfile("srt", SubtitleDeliveryMethod.EXTERNAL)
                    subtitleProfile("subrip", SubtitleDeliveryMethod.EXTERNAL)
                    subtitleProfile("ass", SubtitleDeliveryMethod.EXTERNAL)
                    subtitleProfile("ssa", SubtitleDeliveryMethod.EXTERNAL)
                    subtitleProfile("vtt", SubtitleDeliveryMethod.EXTERNAL)
                    subtitleProfile("webvtt", SubtitleDeliveryMethod.EXTERNAL)
                }
            return profile
        }

        private fun detectCodecs(mimeToJellyfin: Map<String, String>): Set<String> {
            val codecs = mutableSetOf<String>()
            runCatching {
                val list = MediaCodecList(MediaCodecList.ALL_CODECS)
                list.codecInfos
                    .asSequence()
                    .filterNot { it.isEncoder }
                    .flatMap { it.supportedTypes.asSequence() }
                    .mapNotNull { mimeToJellyfin[it.lowercase()] }
                    .forEach(codecs::add)
            }
            return codecs
        }

        companion object {
            const val MAX_STREAMING_BITRATE = 120_000_000
            private const val HLS_SEGMENT_LENGTH_SECONDS = 6
            private const val HLS_MIN_SEGMENTS = 1
            private val DIRECT_CONTAINERS =
                arrayOf("mkv", "mp4", "m4v", "mov", "webm", "ts", "m2ts", "avi", "mpg", "mpeg")
            private val AUDIO_CONTAINERS =
                arrayOf("mp3", "aac", "m4a", "flac", "opus", "ogg", "wav", "webm", "mkv")
            internal val FALLBACK_VIDEO_CODECS = setOf("h264")
            internal val FALLBACK_AUDIO_CODECS = setOf("aac")

            internal val VIDEO_MIME_TO_JELLYFIN =
                mapOf(
                    "video/avc" to "h264",
                    "video/hevc" to "hevc",
                    "video/av01" to "av1",
                    "video/x-vnd.on2.vp9" to "vp9",
                    "video/mp4v-es" to "mpeg4",
                )
            internal val AUDIO_MIME_TO_JELLYFIN =
                mapOf(
                    "audio/mp4a-latm" to "aac",
                    "audio/ac3" to "ac3",
                    "audio/eac3" to "eac3",
                    "audio/vnd.dts" to "dts",
                    "audio/vnd.dts.hd" to "dts",
                    "audio/opus" to "opus",
                    "audio/flac" to "flac",
                    "audio/mpeg" to "mp3",
                    "audio/vorbis" to "vorbis",
                    "audio/alac" to "alac",
                    "audio/true-hd" to "truehd",
                )
        }
    }
