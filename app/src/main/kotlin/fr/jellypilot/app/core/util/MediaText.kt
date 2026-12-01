package fr.jellypilot.app.core.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.jellypilot.app.R
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import java.util.Locale

/** "2024 · 2 h 12 · ★ 8.1 · 16+" — assembled from localized pieces. */
@Composable
fun mediaMetaLine(item: MediaItem): String {
    val parts =
        buildList {
            item.year?.let { add(it.toString()) }
            runtimeLabel(item.runtimeTicks)?.let { add(it) }
            item.communityRating?.takeIf { it > 0f }?.let {
                add(stringResource(R.string.rating_value, formatRating(it)))
            }
            item.officialRating?.let { add(it) }
        }
    return parts.joinToString("  ·  ")
}

@Composable
fun mediaKindLabel(kind: MediaKind): String =
    when (kind) {
        MediaKind.Movie -> stringResource(R.string.detail_type_movie)
        MediaKind.Series -> stringResource(R.string.detail_type_series)
        MediaKind.Episode -> stringResource(R.string.detail_type_episode)
        MediaKind.Other -> stringResource(R.string.detail_type_other)
        MediaKind.Season -> stringResource(R.string.series_season)
        MediaKind.Album -> stringResource(R.string.music_album)
        MediaKind.Audio -> stringResource(R.string.music_track)
    }

@Composable
fun episodeLabel(item: MediaItem): String? {
    if (item.kind != MediaKind.Episode) return null
    val index = item.indexNumber
    val season = item.parentIndexNumber
    return if (index != null && season != null) {
        stringResource(R.string.detail_episode_number, season, index)
    } else {
        null
    }
}

fun formatRating(value: Float): String = String.format(Locale.getDefault(), "%.1f", value)
