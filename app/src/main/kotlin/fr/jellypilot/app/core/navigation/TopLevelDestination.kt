package fr.jellypilot.app.core.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector
import fr.jellypilot.app.R

data class TopLevelDestination(
    val route: Any,
    @param:StringRes val labelRes: Int,
    val icon: ImageVector,
)

val TopLevelDestinations =
    listOf(
        TopLevelDestination(HomeRoute, R.string.nav_home, Icons.Rounded.Home),
        TopLevelDestination(LibraryRoute, R.string.nav_library, Icons.Rounded.VideoLibrary),
        TopLevelDestination(SearchRoute, R.string.nav_search, Icons.Rounded.Search),
        TopLevelDestination(PilotRoute, R.string.nav_pilot, Icons.Rounded.SettingsRemote),
        TopLevelDestination(ProfileRoute, R.string.nav_profile, Icons.Rounded.Person),
    )
