package fr.jellypilot.app.domain.model

import androidx.compose.runtime.Immutable

/** How the current media source is delivered by the server. */
enum class PlaybackMode {
    DirectPlay,
    DirectStream,
    Transcode,
}

@Immutable
data class PlaybackAudioTrack(
    val index: Int?,
    val label: String,
    val language: String?,
    val codec: String?,
    val channels: Int?,
    val isDefault: Boolean,
)

@Immutable
data class PlaybackSubtitleTrack(
    val index: Int,
    val label: String,
    val language: String?,
    val codec: String?,
    val url: String,
    val isDefault: Boolean,
)

/** Everything needed to start playback, resolved from Jellyfin's PlaybackInfo endpoint. */
@Immutable
data class PlaybackPlan(
    val itemId: String,
    val title: String,
    val seriesName: String?,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val mediaSourceId: String,
    val playSessionId: String,
    val startMode: PlaybackMode,
    val directUrl: String?,
    val transcodeUrl: String?,
    val durationMs: Long,
    val startPositionMs: Long,
    val audioTracks: List<PlaybackAudioTrack>,
    val subtitleTracks: List<PlaybackSubtitleTrack>,
    val defaultAudioIndex: Int?,
    val defaultSubtitleIndex: Int?,
    val offlineDownloadId: String? = null,
) {
    val hasFallback: Boolean get() = startMode == PlaybackMode.Transcode || transcodeUrl != null
}
