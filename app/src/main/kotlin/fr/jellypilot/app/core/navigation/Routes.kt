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
data object SearchRoute

@Serializable
data object PilotRoute

@Serializable
data object ProfileRoute

@Serializable
data class DetailRoute(
    val itemId: String,
)

@Serializable
data class PlayerRoute(
    val itemId: String,
)

@Serializable
data class MusicRoute(
    val itemId: String,
    val shuffle: Boolean = false,
)
