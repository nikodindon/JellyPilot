package fr.jellypilot.app.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class MediaLibrary(
    val id: String,
    val name: String,
    val collectionType: CollectionType,
)

enum class CollectionType { Movies, TvShows, Music, Other }

@Immutable
data class AuthUser(
    val id: String,
    val name: String,
    val hasPassword: Boolean,
    val imageUrl: String?,
)

@Immutable
data class ServerInfo(
    val name: String,
    val version: String,
    val id: String?,
)

@Immutable
data class QuickConnectSession(
    val code: String,
    val secret: String,
)
