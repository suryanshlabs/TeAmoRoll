package dev.teamoroll.android.core.model

enum class ThemeMode(val label: String) { DARK("Dark"), LIGHT("Light"), SYSTEM("Follow system") }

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
) {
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
