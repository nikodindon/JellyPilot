package fr.jellypilot.app.feature.player

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks

internal data class PlayerTrackChoices(
    val audio: Int?,
    val subtitle: Int?,
)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal object PlayerTracks {
    fun selectedAudio(
        tracks: Tracks,
        fallback: Int?,
    ): Int? {
        tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.forEach { group ->
            val index = (0 until group.length).firstOrNull { group.isTrackSelected(it) }
            if (index != null) return streamIndex(group.getTrackFormat(index).id) ?: fallback
        }
        return fallback
    }

    fun read(
        tracks: Tracks,
        audioLabel: (Int) -> String,
        subtitleLabel: String,
    ): Pair<List<PlayerAudioOption>, List<PlayerSubtitleOption>> {
        val audio = mutableListOf<PlayerAudioOption>()
        val subtitles = mutableListOf<PlayerSubtitleOption>()
        tracks.groups.forEachIndexed { groupIndex, group ->
            for (index in 0 until group.length) {
                val format = group.getTrackFormat(index)
                when (group.type) {
                    C.TRACK_TYPE_AUDIO ->
                        audio.add(
                            PlayerAudioOption(
                                "$groupIndex:$index",
                                groupIndex,
                                index,
                                streamIndex(format.id),
                                format.label ?: format.language?.uppercase() ?: audioLabel(audio.size + 1),
                                format.language,
                                group.isTrackSelected(index),
                            ),
                        )
                    C.TRACK_TYPE_TEXT ->
                        subtitles.add(
                            PlayerSubtitleOption(
                                "$groupIndex:$index",
                                groupIndex,
                                index,
                                streamIndex(format.id) ?: streamIndex(group.mediaTrackGroup.id),
                                format.label ?: format.language?.uppercase() ?: subtitleLabel,
                                format.language,
                                group.isTrackSelected(index),
                            ),
                        )
                }
            }
        }
        return audio to subtitles
    }

    fun restore(
        player: Player,
        tracks: Tracks,
        choices: PlayerTrackChoices,
    ) {
        val builder =
            player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(
                C.TRACK_TYPE_TEXT,
                choices.subtitle == null,
            )
        tracks.groups.forEach { group ->
            val desired =
                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> choices.audio
                    C.TRACK_TYPE_TEXT -> choices.subtitle
                    else -> null
                }
            if (desired != null) {
                val index = (0 until group.length).firstOrNull { streamIndex(group.getTrackFormat(it).id) == desired }
                if (index != null) builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index))
            }
        }
        player.trackSelectionParameters = builder.build()
    }

    private fun streamIndex(id: String?): Int? = id?.substringAfterLast('-')?.toIntOrNull() ?: id?.toIntOrNull()
}
