package dev.teamoroll.android.domain.playback

/**
 * Legal public test streams used only to test the Media3 playback pipeline.
 *
 * These are NOT anime providers and are never attached to catalogue entries.
 * They are deliberately isolated in this file so the whole experimental
 * catalog can be removed without changing the player or production sources.
 */
data class ExperimentalPlaybackTestSource(
    val id: String,
    val name: String,
    val description: String,
    val title: String,
    val url: String,
    val mimeType: String,
    val formatLabel: String,
)

object ExperimentalPlaybackCatalog {
    val sources: List<ExperimentalPlaybackTestSource> = listOf(
        ExperimentalPlaybackTestSource(
            id = "public_hls_mux",
            name = "Public HLS test stream",
            description = "Permitted public test stream (Mux test-streams, Big Buck Bunny). For player pipeline testing only. Not anime content.",
            title = "Public HLS test stream (not anime)",
            url = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            mimeType = "application/x-mpegURL",
            formatLabel = "HLS",
        ),
        ExperimentalPlaybackTestSource(
            id = "public_dash_shaka",
            name = "Public DASH test stream",
            description = "Permitted public test asset (Shaka Player demo assets, Angel One). For player pipeline testing only. Not anime content.",
            title = "Public DASH test stream (not anime)",
            url = "https://storage.googleapis.com/shaka-demo-assets/angel-one/dash.mpd",
            mimeType = "application/dash+xml",
            formatLabel = "DASH",
        ),
    )

    fun byId(id: String): ExperimentalPlaybackTestSource? = sources.firstOrNull { it.id == id }

    fun enabled(enabledIds: Set<String>): List<ExperimentalPlaybackTestSource> =
        sources.filter { it.id in enabledIds }
}
