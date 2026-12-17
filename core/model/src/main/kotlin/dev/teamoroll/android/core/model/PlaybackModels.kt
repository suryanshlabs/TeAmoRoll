package dev.teamoroll.android.core.model

enum class PlaybackSourceKind(val label: String) {
    AUTHORIZED_IN_APP("Authorized in-app stream"),
    EXPORTED_FILE("Saved file"),
    MANAGED_OFFLINE("Managed offline package"),
    LOCAL_FILE("Local video file"),
}

data class PlaybackSource(
    val id: String,
    val animeId: Long,
    val episodeNumber: Int,
    val providerId: String,
    val providerName: String,
    val kind: PlaybackSourceKind,
    val title: String,
    val url: String?,
    val mimeType: String? = null,
    val qualityLabel: String? = null,
    val downloadable: Boolean = false,
    val downloadUrl: String? = null,
    val drmProtected: Boolean = false,
    val storageLocation: String? = null,
) {
    val playableUri: String? get() = url
}

sealed interface PlaybackSelection {
    data class InApp(val source: PlaybackSource) : PlaybackSelection
    data class Local(val source: PlaybackSource) : PlaybackSelection
    data class External(val providerName: String, val url: String) : PlaybackSelection
    data object Unavailable : PlaybackSelection
}

data class PlaybackPlan(
    val inAppSources: List<PlaybackSource> = emptyList(),
    val localSources: List<PlaybackSource> = emptyList(),
    val externalLinks: List<ExternalLink> = emptyList(),
    val primary: PlaybackSelection = PlaybackSelection.Unavailable,
    val message: String? = null,
    /** Provider failures from this plan, keyed by provider id. Never shown as a playable source. */
    val providerErrors: Map<String, String> = emptyMap(),
) {
    val hasPlayableSource: Boolean
        get() = primary is PlaybackSelection.InApp || primary is PlaybackSelection.Local

    val downloadableSources: List<PlaybackSource>
        get() = (inAppSources + localSources).filter {
            it.downloadable && it.downloadUrl != null && !it.drmProtected
        }
}

enum class PlaybackMode(val label: String) {
    IN_APP("In-app"),
    LOCAL("Local file"),
    OFFLINE("Offline download"),
    EXTERNAL("External provider"),
}
