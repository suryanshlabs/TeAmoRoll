package dev.teamoroll.android.core.model

enum class ThemeMode(val label: String) { DARK("Dark"), LIGHT("Light"), SYSTEM("Follow system") }

enum class SeekInterval(val seconds: Int) {
    FIVE(5),
    TEN(10),
    FIFTEEN(15),
    THIRTY(30),
    SIXTY(60),
    ;

    val label: String
        get() = "$seconds seconds"

    val millis: Long
        get() = seconds * 1000L

    companion object {
        /** Finds the option for a millisecond step, or null for an unknown value. */
        fun fromMillis(ms: Long): SeekInterval? = entries.firstOrNull { it.millis == ms }

        /** One shared label for skip buttons and the double-tap overlay. */
        fun labelForMillis(ms: Long): String =
            fromMillis(ms)?.label ?: "${(ms / 1000L).coerceAtLeast(0L)} seconds"
    }
}

data class UserSettings(
    val dataSaverEnabled: Boolean = false,
    val dataSaverMaxHeight: Int = 720,
    val wifiOnlyDownloads: Boolean = true,
    val autoplayNext: Boolean = true,
    val preferredAudioLanguage: String? = null,
    val preferredSubtitleLanguage: String? = null,
    val exportDirectoryUri: String? = null,
    val exportDirectoryLabel: String? = null,
    val themeMode: ThemeMode = ThemeMode.DARK,
    /** Parallel byte-range connections for ONE file. Separate from simultaneous episodes. */
    val connectionsPerDownload: Int = DEFAULT_CONNECTIONS_PER_DOWNLOAD,
    /** Number of separate episode download jobs allowed at the same time. */
    val simultaneousDownloads: Int = DEFAULT_SIMULTANEOUS_DOWNLOADS,
    /** Metadata libraries the user has enabled. All Libraries searches every enabled library. */
    val enabledMetadataProviders: Set<String> = DEFAULT_METADATA_PROVIDERS,
    /** Seek step for skip buttons and double-tap seeking. Default: 10 seconds. */
    val seekInterval: SeekInterval = SeekInterval.TEN,
    /** Whether double-tap seeking (left area backward, right area forward) is enabled. */
    val doubleTapSeekEnabled: Boolean = true,
    /** Experimental playback sources the user has explicitly enabled. Empty by default. */
    val enabledExperimentalPlaybackProviders: Set<String> = emptySet(),
    /** IDs of bookmarked websites. */
    val websiteBookmarks: Set<String> = emptySet(),
    /** User-added website URLs. */
    val userWebsites: List<String> = emptyList(),
) {
    /** Seek step in milliseconds. */
    val seekIntervalMs: Long
        get() = seekInterval.millis

    val safeConnectionsPerDownload: Int
        get() = if (connectionsPerDownload in CONNECTION_OPTIONS) connectionsPerDownload else DEFAULT_CONNECTIONS_PER_DOWNLOAD

    val safeSimultaneousDownloads: Int
        get() = if (simultaneousDownloads in SIMULTANEOUS_OPTIONS) {
            simultaneousDownloads
        } else {
            DEFAULT_SIMULTANEOUS_DOWNLOADS
        }

    companion object {
        val CONNECTION_OPTIONS = listOf(2, 4, 8, 16, 32)
        val SIMULTANEOUS_OPTIONS = listOf(1, 2, 3)
        const val DEFAULT_CONNECTIONS_PER_DOWNLOAD = 2
        const val DEFAULT_SIMULTANEOUS_DOWNLOADS = 1
        const val METADATA_TENRAI = "tenrai"
        const val METADATA_KITSU = "kitsu"
        val DEFAULT_METADATA_PROVIDERS: Set<String> = setOf(METADATA_TENRAI, METADATA_KITSU)
    }
}
