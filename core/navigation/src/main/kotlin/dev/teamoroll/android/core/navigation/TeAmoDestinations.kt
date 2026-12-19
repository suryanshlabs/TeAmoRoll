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
    const val EXTENSIONS = "settings/extensions"

    // Feature routes
    const val SEARCH_ROUTE = "discover/search?query={query}"
    const val DISCOVER_CATEGORY_ROUTE = "discover/category/{category}"

    // Discover category ids. One source of truth for the Discover tiles and the NavHost graph.
    const val CATEGORY_WATCH = "watch"
    const val CATEGORY_READ = "read"
    const val CATEGORY_MANGA = "manga"
    const val CATEGORY_MANHWA = "manhwa"
    const val CATEGORY_MANHUA = "manhua"
    const val CATEGORY_WEBTOON = "webtoon"
    const val CATEGORY_COMICS = "comics"
    const val CATEGORY_LIGHT_NOVEL = "light-novel"
    const val CATEGORY_WEB = "web"
    const val CATEGORY_LIVE_TV = "live-tv"

    const val CATEGORY_MANHWA_18 = "manhwa-18"
    const val CATEGORY_ANIME_WEB = "anime-web"
    const val CATEGORY_ANIME_SCRAPER = "anime-scraper"
    const val CATEGORY_ANIME_API = "anime-api"

    val CATEGORY_IDS: List<String> = listOf(
        CATEGORY_WATCH,
        CATEGORY_READ,
        CATEGORY_MANGA,
        CATEGORY_MANHWA,
        CATEGORY_MANHWA_18,
        CATEGORY_MANHUA,
        CATEGORY_WEBTOON,
        CATEGORY_COMICS,
        CATEGORY_LIGHT_NOVEL,
        CATEGORY_WEB,
        CATEGORY_ANIME_WEB,
        CATEGORY_ANIME_SCRAPER,
        CATEGORY_ANIME_API,
        CATEGORY_LIVE_TV,
    )
    const val DETAILS_ROUTE = "anime/{animeId}"
    const val PLAYER_ROUTE = "player/{animeId}/{episode}"
    const val LOCAL_PLAYER_ROUTE = "player/local?uri={uri}&title={title}"
    const val CATEGORY_SOURCES_ROUTE = "sources/{category}"
    const val SOURCE_BROWSE_ROUTE = "source/{sourceId}?category={category}"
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
    const val ARG_SOURCE_ID = "sourceId"

    val bottomDestinations: List<String> = listOf(HOME) +
        listOf(
            CATEGORY_ANIME_WEB,
            CATEGORY_ANIME_SCRAPER,
            CATEGORY_ANIME_API,
            CATEGORY_MANGA,
            CATEGORY_MANHWA,
            CATEGORY_MANHWA_18,
            CATEGORY_LIGHT_NOVEL,
        ).map { categoryRoute(it) } +
        listOf(MORE)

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

    fun categorySources(category: String): String = "sources/${encode(category)}"

    fun sourceBrowse(sourceId: String, category: String): String =
        "source/${encode(sourceId)}?category=${encode(category)}"

    /** Concrete NavHost route for a Discover category id. */
    fun categoryRoute(categoryId: String): String =
        DISCOVER_CATEGORY_ROUTE.replace("{" + ARG_CATEGORY + "}", encode(categoryId))

    fun details(animeId: Long): String = "anime/$animeId"

    fun player(animeId: Long, episodeNumber: Int = 1): String = "player/$animeId/$episodeNumber"

    fun localPlayer(uri: String, title: String): String =
        "player/local?uri=${encode(uri)}&title=${encode(title)}"

    fun webBrowser(url: String? = null): String =
        if (url.isNullOrBlank()) WEB_BROWSER_ROUTE else "web/browser?url=${encode(url)}"

    fun webSearch(): String = "web/search"

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
