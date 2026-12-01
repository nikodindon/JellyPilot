package fr.jellypilot.app.feature.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import fr.jellypilot.app.domain.model.PlaybackMode
import fr.jellypilot.app.domain.model.PlaybackPlan
import fr.jellypilot.app.domain.model.PlaybackSubtitleTrack

@androidx.annotation.OptIn(UnstableApi::class)
internal object PlayerMediaSources {
    @Suppress("SpreadOperator")
    fun build(
        plan: PlaybackPlan,
        mode: PlaybackMode,
        url: String,
        factory: DataSource.Factory,
    ): MediaSource {
        val item =
            MediaItem
                .Builder()
                .setMediaId(
                    "jellypilot-${plan.itemId}-${mode.name}-${plan.playSessionId}",
                ).setUri(url)
                .build()
        val base =
            if (mode == PlaybackMode.Transcode) {
                HlsMediaSource.Factory(factory).createMediaSource(item)
            } else {
                ProgressiveMediaSource.Factory(factory).createMediaSource(item)
            }
        val subtitles = plan.subtitleTracks.map { subtitle(it, factory) }
        return if (subtitles.isEmpty()) base else MergingMediaSource(base, *subtitles.toTypedArray())
    }

    private fun subtitle(
        track: PlaybackSubtitleTrack,
        factory: DataSource.Factory,
    ): MediaSource {
        val config =
            MediaItem.SubtitleConfiguration
                .Builder(Uri.parse(track.url))
                .setId("subtitle-${track.index}")
                .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                .setLanguage(track.language)
                .setLabel(track.label)
                .setSelectionFlags(if (track.isDefault) C.SELECTION_FLAG_DEFAULT else 0)
                .build()
        return SingleSampleMediaSource
            .Factory(factory)
            .setTrackId("subtitle-${track.index}")
            .setTreatLoadErrorsAsEndOfStream(true)
            .createMediaSource(config, C.TIME_UNSET)
    }
}
