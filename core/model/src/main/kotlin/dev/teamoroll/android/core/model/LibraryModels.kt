package dev.teamoroll.android.core.model

enum class LibraryStatus(val label: String) {
    WATCHING("Watching"),
    COMPLETED("Completed"),
    PLAN_TO_WATCH("Plan to Watch"),
    ON_HOLD("On Hold"),
    DROPPED("Dropped"),
}

data class LibraryEntry(
    val anime: Anime,
    val status: LibraryStatus,
    val favorite: Boolean,
    val updatedAt: Long,
)

data class WatchProgress(
    val animeId: Long,
    val episodeNumber: Int,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
) {
    val fraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val isFinished: Boolean get() = durationMs > 0L && fraction >= 0.95f
}

data class ContinueWatching(
    val anime: Anime,
    val episodeNumber: Int,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
) {
    val fraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

data class HistoryEntry(
    val id: Long,
    val animeId: Long,
    val animeTitle: String,
    val posterUrl: String?,
    val episodeNumber: Int,
    val episodeTitle: String?,
    val playbackMode: String,
    val watchedAt: Long,
)
