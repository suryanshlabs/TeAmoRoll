package dev.teamoroll.android

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.teamoroll.android.core.navigation.TeAmoDestinations
import dev.teamoroll.android.feature.details.DetailsRoute
import dev.teamoroll.android.feature.downloads.DownloadsRoute
import dev.teamoroll.android.feature.home.HomeRoute
import dev.teamoroll.android.feature.library.LibraryRoute
import dev.teamoroll.android.feature.player.PlayerRoute
import dev.teamoroll.android.feature.search.SearchRoute
import dev.teamoroll.android.feature.settings.DiagnosticsRoute
import dev.teamoroll.android.feature.settings.LibrariesRoute
import dev.teamoroll.android.feature.settings.ManageSourcesRoute
import dev.teamoroll.android.feature.settings.OpenSourceLicensesRoute
import dev.teamoroll.android.feature.settings.SettingsRoute

private data class BottomItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val BOTTOM_ITEMS = listOf(
    BottomItem(TeAmoDestinations.HOME, "Home", Icons.Outlined.Home),
    BottomItem(TeAmoDestinations.SEARCH, "Search", Icons.Outlined.Search),
    BottomItem(TeAmoDestinations.DOWNLOADS, "Downloads", Icons.Outlined.Download),
    BottomItem(TeAmoDestinations.LIBRARY, "Library", Icons.Outlined.VideoLibrary),
    BottomItem(TeAmoDestinations.SETTINGS, "Settings", Icons.Outlined.Settings),
)

@Composable
fun TeAmoApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val selectedTopRoute = when (route) {
        TeAmoDestinations.SEARCH_ROUTE -> TeAmoDestinations.SEARCH
        else -> route
    }
    val isTopLevel = selectedTopRoute in TeAmoDestinations.bottomDestinations

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (isTopLevel) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    BOTTOM_ITEMS.forEach { item ->
                        NavigationBarItem(
                            selected = selectedTopRoute == item.route,
                            onClick = {
                                if (selectedTopRoute != item.route) {
                                    navController.navigateTopLevel(item.route)
                                }
                            },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label, maxLines = 1) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TeAmoDestinations.HOME,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(TeAmoDestinations.HOME) {
                HomeRoute(
                    onAnimeClick = { animeId -> navController.navigate(TeAmoDestinations.details(animeId)) },
                    onContinueClick = { animeId, episode ->
                        navController.navigate(TeAmoDestinations.player(animeId, episode))
                    },
                    onGenreClick = { genre -> navController.navigate(TeAmoDestinations.search(genre)) },
                    onSearchAll = { navController.navigateTopLevel(TeAmoDestinations.SEARCH) },
                )
            }
            composable(
                route = TeAmoDestinations.SEARCH_ROUTE,
                arguments = listOf(
                    navArgument(TeAmoDestinations.ARG_GENRE) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) {
                SearchRoute(
                    onAnimeClick = { animeId -> navController.navigate(TeAmoDestinations.details(animeId)) },
                )
            }
            composable(TeAmoDestinations.DOWNLOADS) {
                DownloadsRoute()
            }
            composable(TeAmoDestinations.LIBRARY) {
                LibraryRoute(
                    onAnimeClick = { animeId -> navController.navigate(TeAmoDestinations.details(animeId)) },
                )
            }
            composable(TeAmoDestinations.SETTINGS) {
                SettingsRoute(
                    onManageSources = { navController.navigate(TeAmoDestinations.MANAGED_SOURCES) },
                    onManageLibraries = { navController.navigate(TeAmoDestinations.MANAGED_LIBRARIES) },
                    onOpenLogs = { navController.navigate(TeAmoDestinations.DIAGNOSTICS) },
                    onOpenLicenses = { navController.navigate(TeAmoDestinations.LICENSES) },
                )
            }
            composable(TeAmoDestinations.MANAGED_SOURCES) {
                ManageSourcesRoute(
                    onBack = { navController.popBackStack() },
                    onTestPlayback = { title, url ->
                        navController.navigate(TeAmoDestinations.localPlayer(url, title))
                    },
                )
            }
            composable(TeAmoDestinations.DIAGNOSTICS) {
                DiagnosticsRoute(onBack = { navController.popBackStack() })
            }
            composable(TeAmoDestinations.MANAGED_LIBRARIES) {
                LibrariesRoute(onBack = { navController.popBackStack() })
            }
            composable(TeAmoDestinations.LICENSES) {
                OpenSourceLicensesRoute(onBack = { navController.popBackStack() })
            }
            composable(
                route = TeAmoDestinations.DETAILS_ROUTE,
                arguments = listOf(
                    navArgument(TeAmoDestinations.ARG_ANIME_ID) { type = NavType.LongType },
                ),
            ) {
                DetailsRoute(
                    onBack = { navController.popBackStack() },
                    onPlay = { animeId, episode ->
                        navController.navigate(TeAmoDestinations.player(animeId, episode))
                    },
                    onAnimeClick = { animeId -> navController.navigate(TeAmoDestinations.details(animeId)) },
                )
            }
            composable(
                route = TeAmoDestinations.PLAYER_ROUTE,
                arguments = listOf(
                    navArgument(TeAmoDestinations.ARG_ANIME_ID) { type = NavType.LongType },
                    navArgument(TeAmoDestinations.ARG_EPISODE) {
                        type = NavType.IntType
                        defaultValue = 1
                    },
                ),
            ) {
                PlayerRoute(onBack = { navController.popBackStack() })
            }
            composable(
                route = TeAmoDestinations.LOCAL_PLAYER_ROUTE,
                arguments = listOf(
                    navArgument(TeAmoDestinations.ARG_URI) { type = NavType.StringType },
                    navArgument(TeAmoDestinations.ARG_TITLE) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = "Local video"
                    },
                ),
            ) {
                PlayerRoute(onBack = { navController.popBackStack() })
            }
        }
    }
}

private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
