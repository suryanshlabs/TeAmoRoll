package dev.teamoroll.android

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import dev.teamoroll.android.feature.discover.CategorySourcesRoute
import dev.teamoroll.android.feature.discover.DiscoverRoute
import dev.teamoroll.android.feature.discover.SourceBrowseRoute
import dev.teamoroll.android.feature.downloads.DownloadsRoute
import dev.teamoroll.android.feature.library.LibraryRoute
import dev.teamoroll.android.feature.more.MoreRoute
import dev.teamoroll.android.feature.player.PlayerRoute
import dev.teamoroll.android.feature.home.HomeRoute
import dev.teamoroll.android.feature.settings.DiagnosticsRoute
import dev.teamoroll.android.feature.settings.ExtensionsRoute
import dev.teamoroll.android.feature.settings.LibrariesRoute
import dev.teamoroll.android.feature.settings.ManageSourcesRoute
import dev.teamoroll.android.feature.settings.OpenSourceLicensesRoute
import dev.teamoroll.android.feature.settings.SettingsRoute
import dev.teamoroll.android.feature.more.ModulesRoute
import dev.teamoroll.android.feature.more.SourceRepositoriesRoute
import dev.teamoroll.android.feature.more.DnsPrivacyRoute
import dev.teamoroll.android.feature.more.PermissionsRoute
import dev.teamoroll.android.feature.more.DataStorageRoute
import dev.teamoroll.android.feature.more.AboutRoute
import dev.teamoroll.android.feature.web.WebBrowserRoute
import dev.teamoroll.android.feature.web.WebDirectoryRoute
import androidx.compose.ui.unit.dp

private data class BottomItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val BOTTOM_ITEMS = listOf(
    BottomItem(TeAmoDestinations.HOME, "Home", Icons.Outlined.Home),
    BottomItem(TeAmoDestinations.categoryRoute(TeAmoDestinations.CATEGORY_ANIME_WEB), "Web", Icons.Outlined.Web),
    BottomItem(TeAmoDestinations.categoryRoute(TeAmoDestinations.CATEGORY_ANIME_SCRAPER), "Scraper", Icons.Outlined.Search),
    BottomItem(TeAmoDestinations.categoryRoute(TeAmoDestinations.CATEGORY_ANIME_API), "API", Icons.Outlined.Lan),
    BottomItem(TeAmoDestinations.categoryRoute(TeAmoDestinations.CATEGORY_MANGA), "Manga", Icons.Outlined.MenuBook),
    BottomItem(TeAmoDestinations.categoryRoute(TeAmoDestinations.CATEGORY_MANHWA), "Manhwa", Icons.Outlined.MenuBook),
    BottomItem(TeAmoDestinations.categoryRoute(TeAmoDestinations.CATEGORY_MANHWA_18), "Manhwa 18+", Icons.Outlined.Warning),
    BottomItem(TeAmoDestinations.categoryRoute(TeAmoDestinations.CATEGORY_LIGHT_NOVEL), "Light Novel", Icons.Outlined.LibraryBooks),
    BottomItem(TeAmoDestinations.MORE, "More", Icons.Outlined.Menu),
)

@Composable
fun TeAmoApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val selectedTopRoute = when (route) {
        TeAmoDestinations.DISCOVER -> TeAmoDestinations.DISCOVER
        TeAmoDestinations.MORE -> TeAmoDestinations.MORE
        else -> route
    }
    val isTopLevel = selectedTopRoute in TeAmoDestinations.bottomDestinations

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (isTopLevel) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    LazyRow {
                        items(BOTTOM_ITEMS) { item ->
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
                    onGenreClick = { genre -> navController.navigate(TeAmoDestinations.discoverCategory(genre)) },
                    onSearchAll = { query -> navController.navigate(TeAmoDestinations.discoverSearch(query)) },
                )
            }
            composable(TeAmoDestinations.DISCOVER) {
                DiscoverRoute(
                    onSearchQuery = { navController.navigate(TeAmoDestinations.discoverSearch(it)) },
                    onCategoryClick = { category -> navController.navigate(TeAmoDestinations.discoverCategory(category)) },
                    onAnimeClick = { animeId -> navController.navigate(TeAmoDestinations.details(animeId)) },
                    onSearchAll = { query -> navController.navigate(TeAmoDestinations.discoverSearch(query)) },
                )
            }

            // Category routes under discover. Built from the same list the Discover tiles use.
            TeAmoDestinations.CATEGORY_IDS.forEach { categoryId ->
                composable(route = TeAmoDestinations.categoryRoute(categoryId)) {
                    CategorySourcesRoute(
                        onBack = { navController.popBackStack() },
                        onOpenSource = { sourceId, category ->
                            navController.navigate(TeAmoDestinations.sourceBrowse(sourceId, category))
                        },
                        onOpenExtensions = { navController.navigate(TeAmoDestinations.EXTENSIONS) },
                    )
                }
            }
            composable(
                route = TeAmoDestinations.SOURCE_BROWSE_ROUTE,
                arguments = listOf(
                    navArgument(TeAmoDestinations.ARG_SOURCE_ID) { type = NavType.StringType },
                    navArgument(TeAmoDestinations.ARG_CATEGORY) {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) {
                SourceBrowseRoute(
                    onBack = { navController.popBackStack() },
                    onPlay = { url, title -> navController.navigate(TeAmoDestinations.localPlayer(url, title)) },
                    onOpenWeb = { url -> navController.navigate(TeAmoDestinations.webBrowser(url)) },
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
            composable(TeAmoDestinations.MORE) {
                MoreRoute(
                    onNavigate = { dest ->
                        when (dest) {
                            "library" -> navController.navigateTopLevel(TeAmoDestinations.LIBRARY)
                            "downloads" -> navController.navigateTopLevel(TeAmoDestinations.DOWNLOADS)
                            "more/modules" -> navController.navigate(TeAmoDestinations.MODULES)
                            "more/source-repositories" -> navController.navigate(TeAmoDestinations.SOURCE_REPOSITORIES)
                            "more/dns-privacy" -> navController.navigate(TeAmoDestinations.DNS_PRIVACY)
                            "more/browser" -> navController.navigate(TeAmoDestinations.BROWSER)
                            "more/permissions" -> navController.navigate(TeAmoDestinations.PERMISSIONS)
                            "more/data-storage" -> navController.navigate(TeAmoDestinations.DATA_STORAGE)
                            "settings/logs" -> navController.navigate(TeAmoDestinations.DIAGNOSTICS)
                            "settings" -> navController.navigateTopLevel(TeAmoDestinations.SETTINGS)
                            "more/about" -> navController.navigate(TeAmoDestinations.ABOUT)
                            "settings/licenses" -> navController.navigate(TeAmoDestinations.LICENSES)
                            else -> {}
                        }
                    },
                )
            }
            composable(TeAmoDestinations.SETTINGS) {
                SettingsRoute(
                    onManageSources = { navController.navigate(TeAmoDestinations.MANAGED_SOURCES) },
                    onManageLibraries = { navController.navigate(TeAmoDestinations.MANAGED_LIBRARIES) },
                    onOpenExtensions = { navController.navigate(TeAmoDestinations.EXTENSIONS) },
                    onOpenLogs = { navController.navigate(TeAmoDestinations.DIAGNOSTICS) },
                    onOpenLicenses = { navController.navigate(TeAmoDestinations.LICENSES) },
                )
            }
            composable(TeAmoDestinations.EXTENSIONS) {
                ExtensionsRoute(onBack = { navController.popBackStack() })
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
            composable(TeAmoDestinations.MODULES) {
                ModulesRoute(onBack = { navController.popBackStack() })
            }
            composable(TeAmoDestinations.SOURCE_REPOSITORIES) {
                SourceRepositoriesRoute(onBack = { navController.popBackStack() })
            }
            composable(TeAmoDestinations.BROWSER) {
                WebBrowserRoute(
                    onBack = { navController.popBackStack() },
                    initialUrl = null,
                    onOpenPlayer = { url, title -> navController.navigate(TeAmoDestinations.localPlayer(url, title)) },
                )
            }
            composable(TeAmoDestinations.DNS_PRIVACY) {
                DnsPrivacyRoute(onBack = { navController.popBackStack() })
            }
            composable(TeAmoDestinations.PERMISSIONS) {
                PermissionsRoute(onBack = { navController.popBackStack() })
            }
            composable(TeAmoDestinations.DATA_STORAGE) {
                DataStorageRoute(onBack = { navController.popBackStack() })
            }
            composable(TeAmoDestinations.ABOUT) {
                AboutRoute(
                    onBack = { navController.popBackStack() },
                    onOpenLicenses = { navController.navigate(TeAmoDestinations.LICENSES) },
                )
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
            composable(
                route = TeAmoDestinations.WEB_BROWSER_ROUTE + "?url={url}",
                arguments = listOf(
                    navArgument(TeAmoDestinations.ARG_URL) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                WebBrowserRoute(
                    onBack = { navController.popBackStack() },
                    initialUrl = entry.arguments?.getString(TeAmoDestinations.ARG_URL),
                    onOpenPlayer = { url, title -> navController.navigate(TeAmoDestinations.localPlayer(url, title)) },
                )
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

