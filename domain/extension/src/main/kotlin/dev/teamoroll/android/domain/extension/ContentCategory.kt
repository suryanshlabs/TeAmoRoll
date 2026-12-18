package dev.teamoroll.android.domain.extension

/**
 * Content categories shown in the app. A source can belong to more than one
 * category, but the extension package that provides it is installed once.
 */
enum class ContentCategory(val label: String) {
    MANGA("Manga"),
    MANHWA("Manhwa"),
    MANHWA_18("Manhwa 18+"),
    MANHUA("Manhua"),
    WEBTOON("Webtoon"),
    COMICS("Comics"),
    LIGHT_NOVEL("Light Novel"),
    ANIME_WEB("Anime (Web)"),
    ANIME_SCRAPER("Anime (Scraper)"),
    ANIME_API("Anime (API)");

    companion object {
        fun fromName(name: String): ContentCategory? =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}
