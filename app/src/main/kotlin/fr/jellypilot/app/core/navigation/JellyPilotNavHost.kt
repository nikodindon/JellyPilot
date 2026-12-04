package fr.jellypilot.app.core.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import fr.jellypilot.app.core.util.findActivity
import fr.jellypilot.app.feature.auth.LoginScreen
import fr.jellypilot.app.feature.detail.DetailScreen
import fr.jellypilot.app.feature.home.HomeScreen
import fr.jellypilot.app.feature.library.LibraryScreen
import fr.jellypilot.app.feature.onboarding.OnboardingScreen
import fr.jellypilot.app.feature.onboarding.SplashScreen
import fr.jellypilot.app.feature.onboarding.StartDestination
import fr.jellypilot.app.feature.pilot.PilotScreen
import fr.jellypilot.app.feature.player.PlayerScreen
import fr.jellypilot.app.feature.search.SearchScreen
import fr.jellypilot.app.feature.server.AddServerScreen
import fr.jellypilot.app.feature.settings.ProfileScreen

@Composable
fun JellyPilotNavHost(
    modifier: Modifier = Modifier,
    sessionKey: String? = null,
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val activity = context.findActivity()
    val musicTitle by fr.jellypilot.app.feature.music.MusicService.currentTitle
        .collectAsStateWithLifecycle()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar =
        TopLevelDestinations.any { destination ->
            currentDestination?.hierarchy?.any { it.hasRoute(destination.route::class) } == true
        }

    if (showBottomBar) {
        fr.jellypilot.app.feature.music
            .MusicResumeEffect(sessionKey)
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                androidx.compose.foundation.layout.Column {
                    if (musicTitle != null) {
                        fr.jellypilot.app.feature.music.MusicMiniPlayer(title = musicTitle.orEmpty(), onOpen = {
                            navController.navigate(MusicRoute(""))
                        })
                    }
                    JellyPilotBottomBar(
                        currentDestination = currentDestination,
                        onSelect = { destination -> navController.navigateToTab(destination.route) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = SplashRoute,
            modifier = Modifier.padding(padding),
            enterTransition = {
                fadeIn(tween(220)) + slideInHorizontally(tween(260), initialOffsetX = { it / 12 })
            },
            exitTransition = { fadeOut(tween(150)) },
            popEnterTransition = { fadeIn(tween(200)) },
            popExitTransition = {
                fadeOut(tween(170)) + slideOutHorizontally(tween(240), targetOffsetX = { it / 12 })
            },
        ) {
            composable<SplashRoute> {
                SplashScreen(
                    onResolved = { target ->
                        when (target) {
                            StartDestination.Onboarding -> navController.navigate(OnboardingRoute)
                            StartDestination.AddServer -> navController.navigate(AddServerRoute)
                            StartDestination.Login -> navController.navigate(LoginRoute)
                            StartDestination.Home ->
                                navController.navigate(HomeRoute) {
                                    popUpTo<SplashRoute> { inclusive = true }
                                }
                        }
                    },
                )
            }

            composable<OnboardingRoute> {
                BackHandler { activity?.finish() }
                OnboardingScreen(
                    onFinished = {
                        navController.navigate(AddServerRoute) {
                            popUpTo<OnboardingRoute> { inclusive = true }
                        }
                    },
                )
            }

            composable<AddServerRoute> {
                BackHandler { activity?.finish() }
                AddServerScreen(
                    onContinue = { navController.navigate(LoginRoute) },
                    onBack = { activity?.finish() },
                )
            }

            composable<LoginRoute> {
                LoginScreen(
                    onSignedIn = {
                        navController.navigate(HomeRoute) {
                            popUpTo<SplashRoute> { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onBack = {
                        navController.navigate(AddServerRoute) {
                            popUpTo<LoginRoute> { inclusive = true }
                        }
                    },
                )
            }

            composable<HomeRoute> {
                HomeScreen(
                    onOpenScoped = { id, switched -> navController.openScopedDetail(id, switched) },
                    onOpenDetail = { itemId -> navController.navigate(DetailRoute(itemId)) },
                    onPlay = { itemId -> navController.navigate(PlayerRoute(itemId)) },
                )
            }

            composable<LibraryRoute> {
                LibraryScreen(
                    onOpenPlaylists = { navController.navigate(PlaylistsRoute()) },
                    onOpenLibrary = { selection, switched ->
                        if (switched) {
                            navController.navigate(HomeRoute) { popUpTo<HomeRoute> { inclusive = true } }
                            navController.clearSavedTabs()
                            navController.navigate(LibraryRoute)
                        }
                        navController.navigate(LibraryBrowseRoute(selection.library.id, selection.account.label))
                    },
                    onOpenArtists = { navController.navigate(ArtistsRoute(it)) },
                    onPlayRandom = { item -> navController.navigateRandomItem(item) },
                    onOpenDetail = { itemId -> navController.navigate(DetailRoute(itemId)) },
                )
            }

            composable<SearchRoute> {
                SearchScreen(
                    onOpenItem = { id, switched ->
                        navController.openScopedDetail(id, switched)
                    },
                )
            }

            composable<LibraryBrowseRoute> { entry ->
                val route = entry.toRoute<LibraryBrowseRoute>()
                fr.jellypilot.app.feature.library.LibraryBrowseScreen(
                    onOpenPlaylists = { navController.navigate(PlaylistsRoute()) },
                    accountLabel = route.accountLabel,
                    onBack = { navController.popBackStack() },
                    onOpenDetail = { navController.navigate(DetailRoute(it)) },
                    onPlayRandom = { navController.navigateRandomItem(it) },
                    onOpenArtists = { navController.navigate(ArtistsRoute(it)) },
                )
            }

            composable<PilotRoute> {
                PilotScreen()
            }

            composable<ProfileRoute> {
                ProfileScreen(
                    onOpenDownloads = { navController.navigate(DownloadsRoute) },
                    onConnectionChanged = {
                        navController.navigate(HomeRoute) {
                            popUpTo<HomeRoute> { inclusive = true }
                        }
                        navController.clearSavedTabs()
                    },
                    onSignedOut = {
                        navController.navigate(AddServerRoute) {
                            popUpTo<HomeRoute> { inclusive = true }
                        }
                        navController.clearSavedTabs()
                    },
                )
            }

            composable<DetailRoute> {
                DetailScreen(
                    onAddToPlaylist = { navController.navigate(PlaylistsRoute(it)) },
                    onBack = { navController.popBackStack() },
                    onOpenDetail = { itemId -> navController.navigate(DetailRoute(itemId)) },
                    onPlay = { itemId -> navController.navigate(PlayerRoute(itemId)) },
                    onPlayMusic = { itemId -> navController.navigate(MusicRoute(itemId)) },
                    onPlayRandom = { item -> navController.navigateRandomItem(item) },
                )
            }

            composable<DownloadsRoute> {
                fr.jellypilot.app.feature.downloads.DownloadsScreen(
                    onBack = { navController.popBackStack() },
                    onPlay = { entry ->
                        if (entry.item.kind == fr.jellypilot.app.domain.model.MediaKind.Audio) {
                            navController.navigate(MusicRoute(entry.item.id, offlineDownloadId = entry.id))
                        } else {
                            navController.navigate(PlayerRoute(entry.item.id, offlineDownloadId = entry.id))
                        }
                    },
                )
            }

            composable<PlaylistsRoute> {
                fr.jellypilot.app.feature.music.PlaylistScreen(
                    onBack = { navController.popBackStack() },
                    onPlay = { itemId, playlistId, index, shuffle ->
                        navController.navigate(
                            MusicRoute(itemId, shuffle = shuffle, playlistId = playlistId, playlistStartIndex = index),
                        )
                    },
                )
            }

            composable<MusicRoute> {
                fr.jellypilot.app.feature.music
                    .MusicScreen(onBack = { navController.popBackStack() })
            }

            composable<ArtistsRoute> { entry ->
                val route = entry.toRoute<ArtistsRoute>()
                fr.jellypilot.app.feature.music.MusicBrowseScreen(
                    onBack = { navController.popBackStack() },
                    onOpen = { artist ->
                        navController.navigate(ArtistAlbumsRoute(route.libraryId, artist.id, artist.name))
                    },
                )
            }
            composable<ArtistAlbumsRoute> {
                fr.jellypilot.app.feature.music.MusicBrowseScreen(
                    onBack = { navController.popBackStack() },
                    onOpen = { album -> navController.navigate(DetailRoute(album.id)) },
                )
            }

            composable<PlayerRoute> { entry ->
                val route = entry.toRoute<PlayerRoute>()
                PlayerScreen(
                    onBack = { navController.popBackStack() },
                    onPlayNext = { id, queueId ->
                        navController.popBackStack()
                        navController.navigate(route.copy(itemId = id, queueId = queueId))
                    },
                )
            }
        }
    }
}

private fun NavHostController.navigateRandomItem(selection: fr.jellypilot.app.domain.model.RandomPlaybackSelection) {
    val item = selection.item
    if (item.kind == fr.jellypilot.app.domain.model.MediaKind.Audio) {
        navigate(
            MusicRoute(
                item.id,
                shuffle = true,
                randomParentId = selection.parentId,
                favoritesOnly = selection.options.favoritesOnly,
                unplayedOnly = selection.options.unplayedOnly,
            ),
        )
    } else {
        navigate(
            PlayerRoute(
                item.id,
                randomParentId = selection.parentId,
                favoritesOnly = selection.options.favoritesOnly,
                unplayedOnly = selection.options.unplayedOnly,
            ),
        )
    }
}

private fun NavHostController.navigateToTab(route: Any) {
    navigate(route) {
        popUpTo<HomeRoute> { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavHostController.clearSavedTabs() {
    clearBackStack<HomeRoute>()
    clearBackStack<LibraryRoute>()
    clearBackStack<SearchRoute>()
    clearBackStack<PilotRoute>()
    clearBackStack<ProfileRoute>()
}

private fun NavHostController.openScopedDetail(
    id: String,
    switched: Boolean,
) {
    if (switched) {
        navigate(HomeRoute) { popUpTo<HomeRoute> { inclusive = true } }
        clearSavedTabs()
    }
    navigate(DetailRoute(id))
}
