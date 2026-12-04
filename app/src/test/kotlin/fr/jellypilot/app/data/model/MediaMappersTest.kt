package fr.jellypilot.app.data.model

import fr.jellypilot.app.domain.model.CollectionType
import fr.jellypilot.app.domain.model.MediaKind
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.UserDto
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID
import org.jellyfin.sdk.model.api.CollectionType as SdkCollectionType

class MediaMappersTest {
    @Test
    fun `episode series identity is retained for cross season navigation`() {
        val series = UUID.randomUUID()
        val season = UUID.randomUUID()
        val dto =
            BaseItemDto(
                id = UUID.randomUUID(),
                name = "Episode",
                type = BaseItemKind.EPISODE,
                seriesId = series,
                parentId = season,
                indexNumber = 6,
                parentIndexNumber = 1,
            )
        val item = dto.toMediaItem("https://example.com")
        assertEquals(series.toString(), item.seriesId)
        assertEquals(season.toString(), item.parentId)
        assertEquals(6, item.indexNumber)
    }

    @Test
    fun `maps music albums and tracks with artist and album identity`() {
        val albumId = UUID.randomUUID()
        val album = BaseItemDto(id = albumId, name = "Album", type = BaseItemKind.MUSIC_ALBUM)
        val track =
            BaseItemDto(
                id = UUID.randomUUID(),
                name = "Track",
                type = BaseItemKind.AUDIO,
                albumId = albumId,
                album = "Album",
                albumPrimaryImageTag = "album-art",
                artists = listOf("Artist"),
                indexNumber = 2,
            )
        assertEquals(MediaKind.Album, album.toMediaItem("https://example.com").kind)
        val mapped = track.toMediaItem("https://example.com")
        assertEquals(MediaKind.Audio, mapped.kind)
        assertEquals(albumId.toString(), mapped.albumId)
        assertEquals("Album", mapped.albumName)
        assertTrue(mapped.posterUrl.orEmpty().contains("/Items/$albumId/Images/Primary"))
        assertEquals("Artist", mapped.artist)
        assertEquals(2, mapped.indexNumber)
    }

    @Test
    fun `maps a movie with images, progress and people`() {
        val id = UUID.randomUUID()
        val dto =
            BaseItemDto(
                id = id,
                name = "Dune",
                type = BaseItemKind.MOVIE,
                overview = "A desert planet.",
                productionYear = 2021,
                runTimeTicks = 9_000_000_000,
                communityRating = 8.2f,
                officialRating = "12",
                imageTags = mapOf(ImageType.PRIMARY to "poster-tag"),
                backdropImageTags = listOf("backdrop-tag"),
                userData =
                    UserItemDataDto(
                        rating = null,
                        playedPercentage = null,
                        unplayedItemCount = null,
                        playbackPositionTicks = 4_500_000_000,
                        playCount = 0,
                        isFavorite = false,
                        likes = null,
                        lastPlayedDate = null,
                        played = false,
                        key = "",
                        itemId = UUID.randomUUID(),
                    ),
                genres = listOf("Science Fiction"),
            )

        val item = dto.toMediaItem("https://jellyfin.example.com")

        assertEquals(id.toString(), item.id)
        assertEquals("Dune", item.name)
        assertEquals(MediaKind.Movie, item.kind)
        assertEquals(2021, item.year)
        assertEquals(0.5f, item.progress)
        assertTrue(item.posterUrl.orEmpty().contains("/Items/$id/Images/Primary"))
        assertTrue(item.backdropUrl.orEmpty().contains("tag=backdrop-tag"))
        assertEquals(listOf("Science Fiction"), item.genres)
    }

    @Test
    fun `falls back to the poster when there is no backdrop`() {
        val id = UUID.randomUUID()
        val dto =
            BaseItemDto(
                id = id,
                name = "No backdrop",
                type = BaseItemKind.MOVIE,
                imageTags = mapOf(ImageType.PRIMARY to "poster-tag"),
            )

        val item = dto.toMediaItem("http://127.0.0.1:8096")

        assertEquals(item.posterUrl, item.backdropUrl)
        assertNull(item.progress)
    }

    @Test
    fun `maps library collection types`() {
        val movies =
            BaseItemDto(
                id = UUID.randomUUID(),
                name = "Films",
                type = BaseItemKind.COLLECTION_FOLDER,
                collectionType = SdkCollectionType.MOVIES,
            ).toMediaLibrary()
        val shows =
            BaseItemDto(
                id = UUID.randomUUID(),
                name = "Séries",
                type = BaseItemKind.COLLECTION_FOLDER,
                collectionType = SdkCollectionType.TVSHOWS,
            ).toMediaLibrary()

        assertEquals(CollectionType.Movies, movies.collectionType)
        assertEquals(CollectionType.TvShows, shows.collectionType)
    }

    @Test
    fun `maps public users with an optional avatar`() {
        val id = UUID.randomUUID()
        val user =
            UserDto(
                id = id,
                name = "demo",
                hasPassword = true,
                hasConfiguredPassword = true,
                hasConfiguredEasyPassword = false,
                primaryImageTag = "avatar-tag",
            ).toAuthUser("http://127.0.0.1:8096")

        assertEquals("demo", user.name)
        assertTrue(user.hasPassword)
        assertTrue(user.imageUrl.orEmpty().contains("tag=avatar-tag"))
    }
}
