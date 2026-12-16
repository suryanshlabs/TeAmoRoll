package dev.teamoroll.android.core.model

/**
 * Shared title normalisation. Used by the catalog identity resolver and by
 * database writes so both sides produce the same normalised key.
 */
object TitleNormalizer {
    private val NON_ALNUM = Regex("[^a-z0-9]+")
    private val SEASON_SUFFIX = Regex("\\b(season|part|cour|series)\\s*\\d+\\b")

    fun normalizeTitle(raw: String): String =
        raw.lowercase()
            .replace("'", "")
            .replace("’", "")
            .replace("&", " and ")
            .replace(NON_ALNUM, " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    fun stripSeasonSuffix(raw: String): String =
        normalizeTitle(raw).replace(SEASON_SUFFIX, "").trim()
}
