package dev.teamoroll.android.core.model

/**
 * Pure file and folder naming rules used by the Storage Access Framework layer
 * and by download path planning. Every segment is sanitised to prevent path
 * traversal and invalid document names.
 */
object FileNames {
    const val ROOT_FOLDER = "TeAmoRoll"
    const val IMPORTED_FOLDER = "Imported"

    private val INVALID_CHARS = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F\\u007F]")
private val DOT_RUNS = Regex("\\.{2,}")
    private val WHITESPACE = Regex("\\s+")

    private val MIME_EXTENSIONS = mapOf(
        "video/mp4" to "mp4",
        "video/x-matroska" to "mkv",
        "video/webm" to "webm",
        "video/quicktime" to "mov",
        "video/x-msvideo" to "avi",
        "video/3gpp" to "3gp",
        "video/mp2t" to "ts",
        "application/x-mpegurl" to "m3u8",
        "application/vnd.apple.mpegurl" to "m3u8",
        "application/dash+xml" to "mpd",
    )

    private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "m4v", "avi", "ts", "3gp", "flv")

    fun sanitizeSegment(raw: String, fallback: String = "Untitled", maxLength: Int = 80): String {
        val cleaned = raw.replace(INVALID_CHARS, " ")
            .replace(DOT_RUNS, " ")
            .replace(WHITESPACE, " ")
            .trim()
            .trimEnd('.')
            .trim()
        val safe = cleaned.ifEmpty { fallback }.take(maxLength).trim().trimEnd('.').ifEmpty { fallback }
        return if (safe == "." || safe == "..") fallback else safe
    }

    fun isSegmentedMime(mimeType: String?): Boolean {
        val mime = mimeType?.lowercase()?.substringBefore(';')?.trim() ?: return false
        return mime == "application/x-mpegurl" ||
            mime == "application/vnd.apple.mpegurl" ||
            mime == "application/dash+xml"
    }

    fun exportExtension(mimeType: String?, sourceUrl: String?, displayName: String? = null): String {
        val fromMime = mimeType?.lowercase()?.substringBefore(';')?.trim()?.let { MIME_EXTENSIONS[it] }
        if (fromMime != null) return fromMime
        val fromName = displayName?.substringAfterLast('.', "")?.lowercase()
        if (fromName != null && fromName.length in 2..5 && fromName.all { it.isLetterOrDigit() }) return fromName
        val path = sourceUrl?.substringBefore('?')?.substringBefore('#')?.substringAfterLast('/')
        val fromUrl = path?.substringAfterLast('.', "")?.lowercase()
        if (fromUrl != null && fromUrl.length in 2..5 && fromUrl.all { it.isLetterOrDigit() }) return fromUrl
        return "mp4"
    }

    fun exportFileName(isMovie: Boolean, episodeNumber: Int, extension: String): String =
        if (isMovie) {
            "Movie.$extension"
        } else {
            "Episode ${episodeNumber.coerceAtLeast(1).toString().padStart(2, '0')}.$extension"
        }

    fun exportFolderSegments(animeTitle: String, seasonNumber: Int, isMovie: Boolean): List<String> {
        val animeFolder = sanitizeSegment(animeTitle, "Unknown Anime")
        val seasonFolder = "Season ${seasonNumber.coerceAtLeast(1).toString().padStart(2, '0')}"
        return if (isMovie) listOf(animeFolder) else listOf(animeFolder, seasonFolder)
    }

    fun isStandaloneVideoExtension(ext: String): Boolean = ext.lowercase() in VIDEO_EXTENSIONS
}
