package dev.teamoroll.android.domain.playback

data class TrackChoice(val id: String, val language: String?, val label: String)

/**
 * Chooses the best track for a preferred language from the tracks that the
 * media actually exposes. Used for audio and subtitle preference restore.
 */
object TrackMatcher {
    fun findBest(tracks: List<TrackChoice>, preferredLanguage: String?): TrackChoice? {
        if (preferredLanguage.isNullOrBlank()) return null
        val wanted = preferredLanguage.trim().lowercase()
        return tracks.firstOrNull { it.language?.lowercase() == wanted }
            ?: tracks.firstOrNull { it.language?.lowercase()?.startsWith(wanted) == true }
            ?: tracks.firstOrNull { it.label.lowercase().contains(wanted) }
    }
}
