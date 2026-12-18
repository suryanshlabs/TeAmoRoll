package dev.teamoroll.android.core.navigation

import java.net.URLEncoder

/** Navigation routes shared by the app shell and all feature modules. */
object TeAmoDestinations {
    const val HOME = "home"
    const val SEARCH = "search"
    const val DOWNLOADS = "downloads"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val MANAGED_LIBRARIES = "settings/libraries"
    const val MANAGED_SOURCES = "settings/sources"
    const val DIAGNOSTICS = "settings/logs"
    const val LICENSES = "settings/licenses"

    const val SEARCH_ROUTE = "search?genre={genre}"
    const val DETAILS_ROUTE = "anime/{animeId}"
    const val PLAYER_ROUTE = "player/{animeId}/{episode}"
    const val LOCAL_PLAYER_ROUTE = "player/local?uri={uri}&title={title}"

    const val ARG_ANIME_ID = "animeId"
    const val ARG_EPISODE = "episode"
    const val ARG_GENRE = "genre"
    const val ARG_URI = "uri"
    const val ARG_TITLE = "title"

    val bottomDestinations: List<String> = listOf(HOME, SEARCH, DOWNLOADS, LIBRARY, SETTINGS)

    fun search(genre: String? = null): String =
        if (genre.isNullOrBlank()) SEARCH else "search?genre=${encode(genre)}"

    fun details(animeId: Long): String = "anime/$animeId"

    fun player(animeId: Long, episodeNumber: Int = 1): String = "player/$animeId/$episodeNumber"

    fun localPlayer(uri: String, title: String): String =
        "player/local?uri=${encode(uri)}&title=${encode(title)}"

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
