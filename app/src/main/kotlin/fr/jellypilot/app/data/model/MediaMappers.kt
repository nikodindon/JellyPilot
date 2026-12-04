package fr.jellypilot.app.data.model

import fr.jellypilot.app.core.network.ImageUrls
import fr.jellypilot.app.core.util.playbackProgress
import fr.jellypilot.app.domain.model.AuthUser
import fr.jellypilot.app.domain.model.CollectionType
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import fr.jellypilot.app.domain.model.MediaLibrary
import fr.jellypilot.app.domain.model.MediaPerson
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.PersonKind
import org.jellyfin.sdk.model.api.UserDto
import org.jellyfin.sdk.model.api.CollectionType as SdkCollectionType

/** Jellyfin DTO → domain mappings. Pure functions, unit-tested. */
fun BaseItemDto.toMediaItem(serverUrl: String): MediaItem {
    val primaryTag = imageTags?.get(ImageType.PRIMARY)
    val backdropTag = backdropImageTags?.firstOrNull()
    val poster =
        ImageUrls.item(serverUrl, id.toString(), "Primary", primaryTag, maxWidth = 400)
            ?: albumId?.let {
                ImageUrls.item(
                    serverUrl,
                    it.toString(),
                    "Primary",
                    albumPrimaryImageTag,
                    maxWidth = 400,
                )
            }
    val backdrop = ImageUrls.item(serverUrl, id.toString(), "Backdrop", backdropTag, maxWidth = 1280)
    return MediaItem(
        id = id.toString(),
        name = name.orEmpty(),
        kind = type.toMediaKind(),
        overview = overview?.takeIf { it.isNotBlank() },
        year = productionYear,
        runtimeTicks = runTimeTicks,
        communityRating = communityRating,
        officialRating = officialRating?.takeIf { it.isNotBlank() },
        seriesName = seriesName,
        indexNumber = indexNumber,
        parentIndexNumber = parentIndexNumber,
        posterUrl = poster,
        backdropUrl = backdrop ?: poster,
        progress = playbackProgress(userData?.playbackPositionTicks, runTimeTicks),
        played = userData?.played ?: false,
        favorite = userData?.isFavorite ?: false,
        genres = genres.orEmpty(),
        people =
            people
                .orEmpty()
                .filter {
                    it.type == PersonKind.ACTOR || it.type == PersonKind.DIRECTOR || it.type == PersonKind.WRITER
                }.map { person ->
                    MediaPerson(
                        id = person.id.toString(),
                        name = person.name.orEmpty(),
                        role = person.role,
                        imageUrl = ImageUrls.person(serverUrl, person.id.toString(), person.primaryImageTag),
                    )
                },
        studios = studios.orEmpty().mapNotNull { it.name },
        taglines = taglines.orEmpty(),
        albumId = albumId?.toString(),
        albumName = album,
        seriesId = seriesId?.toString(),
        parentId = parentId?.toString(),
        artist = artists.orEmpty().joinToString(", ").ifBlank { null },
    )
}

private fun BaseItemKind.toMediaKind(): MediaKind =
    when (this) {
        BaseItemKind.MOVIE -> MediaKind.Movie
        BaseItemKind.SERIES -> MediaKind.Series
        BaseItemKind.SEASON -> MediaKind.Season
        BaseItemKind.EPISODE -> MediaKind.Episode
        BaseItemKind.MUSIC_ALBUM -> MediaKind.Album
        BaseItemKind.AUDIO -> MediaKind.Audio
        else -> MediaKind.Other
    }

fun BaseItemDto.toMediaLibrary(): MediaLibrary =
    MediaLibrary(
        id = id.toString(),
        name = name.orEmpty(),
        collectionType =
            when (collectionType) {
                SdkCollectionType.MOVIES -> CollectionType.Movies
                SdkCollectionType.TVSHOWS -> CollectionType.TvShows
                SdkCollectionType.MUSIC -> CollectionType.Music
                else -> CollectionType.Other
            },
    )

fun UserDto.toAuthUser(serverUrl: String): AuthUser =
    AuthUser(
        id = id.toString(),
        name = name.orEmpty(),
        hasPassword = hasPassword,
        imageUrl = ImageUrls.item(serverUrl, id.toString(), "Primary", primaryImageTag, maxWidth = 240),
    )
