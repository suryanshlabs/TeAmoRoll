package dev.teamoroll.android.core.navigation

import java.net.URLEncoder

/** Navigation routes shared by the app shell and all feature modules. */
object TeAmoDestinations {
    const val HOME = "home"
    const val DISCOVER = "discover"
    const val LIBRARY = "library"
    const val DOWNLOADS = "downloads"
    const val MORE = "more"

    // More menu destinations
    const val SEARCH = "search"
    const val SETTINGS = "settings"
    const val MODULES = "more/modules"
    const val SOURCE_REPOSITORIES = "more/source-repositories"
    const val BROWSER = "more/browser"
    const val DNS_PRIVACY = "more/dns-privacy"
    const val PERMISSIONS = "more/permissions"
    const val DATA_STORAGE = "more/data-storage"
    const val DIAGNOSTICS = "settings/logs"
    const val ABOUT = "more/about"
    const val LICENSES = "settings/licenses"
    const val MANAGED_LIBRARIES = "settings/libraries"
    const val MANAGED_SOURCES = "settings/sources"

    // Feature routes
    const val SEARCH_ROUTE = "discover/search?query={query}"
    const val DISCOVER_CATEGORY_ROUTE = "discover/category/{category}"
    const val DETAILS_ROUTE = "anime/{animeId}"
    const val PLAYER_ROUTE = "player/{animeId}/{episode}"
    const val LOCAL_PLAYER_ROUTE = "player/local?uri={uri}&title={title}"
    const val WEB_BROWSER_ROUTE = "web/browser"
    const val WEB_SEARCH_ROUTE = "web/search"
    const val DNS_PRIVACY_ROUTE = "more/dns-privacy"

    const val ARG_ANIME_ID = "animeId"
    const val ARG_EPISODE = "episode"
    const val ARG_QUERY = "query"
    const val ARG_CATEGORY = "category"
    const val ARG_URI = "uri"
    const val ARG_TITLE = "title"
    const val ARG_URL = "url"

    val bottomDestinations: List<String> = listOf(HOME, DISCOVER, LIBRARY, DOWNLOADS, MORE)

    val moreMenuDestinations: List<Pair<String, String>> = listOf(
        MODULES to "Modules",
        SOURCE_REPOSITORIES to "Source repositories",
        BROWSER to "Browser",
        DNS_PRIVACY to "DNS & privacy",
        PERMISSIONS to "Permissions",
        DATA_STORAGE to "Data & storage",
        DIAGNOSTICS to "Error & logs",
        SETTINGS to "Settings",
        ABOUT to "About",
        LICENSES to "Open-source licences",
    )

    fun discover(): String = DISCOVER

    fun discoverSearch(query: String? = null): String =
        if (query.isNullOrBlank()) DISCOVER else "discover/search?query=${encode(query)}"

    fun discoverCategory(category: String): String = "discover/category/${encode(category)}"

    fun details(animeId: Long): String = "anime/$animeId"

    fun player(animeId: Long, episodeNumber: Int = 1): String = "player/$animeId/$episodeNumber"

    fun localPlayer(uri: String, title: String): String =
        "player/local?uri=${encode(uri)}&title=${encode(title)}"

    fun webBrowser(url: String? = null): String =
        if (url.isNullOrBlank()) WEB_BROWSER_ROUTE else "web/browser?url=${encode(url)}"

    fun webSearch(): String = "web/search"

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
