package fr.jellypilot.app.core.navigation

import kotlinx.serialization.Serializable

@Serializable
data object SplashRoute

@Serializable
data object OnboardingRoute

@Serializable
data object AddServerRoute

@Serializable
data object LoginRoute

@Serializable
data object HomeRoute

@Serializable
data object LibraryRoute

@Serializable
data class LibraryBrowseRoute(
    val libraryId: String,
    val accountLabel: String,
)

@Serializable
data object SearchRoute

@Serializable
data object PilotRoute

@Serializable
data object ProfileRoute

@Serializable
data object DownloadsRoute

@Serializable
data class PlaylistsRoute(
    val addItemId: String? = null,
)

@Serializable
data class ArtistsRoute(
    val libraryId: String,
)

@Serializable
data class ArtistAlbumsRoute(
    val libraryId: String,
    val artistId: String,
    val artistName: String,
)

@Serializable
data class DetailRoute(
    val itemId: String,
)

@Serializable
data class PlayerRoute(
    val itemId: String,
    val randomParentId: String? = null,
    val favoritesOnly: Boolean = false,
    val unplayedOnly: Boolean = false,
    val queueId: String? = null,
    val offlineDownloadId: String? = null,
)

@Serializable
data class MusicRoute(
    val itemId: String,
    val shuffle: Boolean = false,
    val randomParentId: String? = null,
    val favoritesOnly: Boolean = false,
    val unplayedOnly: Boolean = false,
    val offlineDownloadId: String? = null,
    val playlistId: String? = null,
    val playlistStartIndex: Int = 0,
)
