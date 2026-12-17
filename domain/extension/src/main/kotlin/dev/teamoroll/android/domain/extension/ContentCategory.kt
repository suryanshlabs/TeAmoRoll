package dev.teamoroll.android.domain.extension

/**
 * Content categories shown in the app. A source can belong to more than one
 * category, but the extension package that provides it is installed once.
 */
enum class ContentCategory {
    MANGA,
    MANHWA,
    MANHUA,
    WEBTOON,
    COMICS,
    LIGHT_NOVEL;

    companion object {
        fun fromName(name: String): ContentCategory? =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}
