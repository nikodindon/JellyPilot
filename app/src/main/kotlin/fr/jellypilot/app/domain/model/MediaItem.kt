package fr.jellypilot.app.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
enum class MediaKind { Movie, Series, Season, Episode, Album, Audio, Other }

@Serializable
@Immutable
data class MediaPerson(
    val id: String,
    val name: String,
    val role: String? = null,
    val imageUrl: String? = null,
)

@Serializable
@Immutable
data class MediaItem(
    val id: String,
    val name: String,
    val kind: MediaKind,
    val overview: String? = null,
    val year: Int? = null,
    val runtimeTicks: Long? = null,
    val communityRating: Float? = null,
    val officialRating: String? = null,
    val seriesName: String? = null,
    val indexNumber: Int? = null,
    val parentIndexNumber: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val progress: Float? = null,
    val played: Boolean = false,
    val genres: List<String> = emptyList(),
    val people: List<MediaPerson> = emptyList(),
    val studios: List<String> = emptyList(),
    val taglines: List<String> = emptyList(),
    val albumId: String? = null,
    val artist: String? = null,
    val favorite: Boolean = false,
    val parentId: String? = null,
    val albumName: String? = null,
    val seriesId: String? = null,
) {
    val isPlayable: Boolean get() = kind == MediaKind.Movie || kind == MediaKind.Episode
}

@Immutable
data class HomeData(
    val hero: MediaItem? = null,
    val resume: List<MediaItem> = emptyList(),
    val nextUp: List<MediaItem> = emptyList(),
    val latest: List<MediaItem> = emptyList(),
) {
    val isEmpty: Boolean get() = resume.isEmpty() && nextUp.isEmpty() && latest.isEmpty()
}
