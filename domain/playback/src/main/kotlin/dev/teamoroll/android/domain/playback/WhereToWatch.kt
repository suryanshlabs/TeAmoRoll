package dev.teamoroll.android.domain.playback

import dev.teamoroll.android.core.model.PlaybackPlan
import dev.teamoroll.android.core.model.PlaybackSourceKind

enum class WatchSourceKind(val label: String) {
    AUTHORIZED_IN_APP("Authorised in-app"),
    LOCAL_OR_DOWNLOAD("On this device"),
    OFFICIAL_EXTERNAL("Official provider link"),
}

/** One verified watch option shown in the Details "Where to Watch" section. */
data class WatchOption(
    val kind: WatchSourceKind,
    val name: String,
    val detail: String,
    val url: String? = null,
)

data class WhereToWatch(
    val options: List<WatchOption>,
    val unavailableMessage: String?,
)

/**
 * Builds the Where to Watch list from a PlaybackPlan. It never invents a
 * provider or a playback link: it only maps verified in-app sources, linked
 * local/downloaded files and validated HTTPS official links.
 */
object WhereToWatchBuilder {

    fun build(plan: PlaybackPlan): WhereToWatch {
        val options = buildList {
            plan.inAppSources
                .filter { it.kind == PlaybackSourceKind.AUTHORIZED_IN_APP && !it.drmProtected }
                .distinctBy { it.id }
                .forEach { source ->
                    val quality = source.qualityLabel?.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                    add(
                        WatchOption(
                            kind = WatchSourceKind.AUTHORIZED_IN_APP,
                            name = source.providerName.ifBlank { "Authorised provider" },
                            detail = "Plays inside TeAmoRoll$quality",
                        ),
                    )
                }
            if (plan.localSources.isNotEmpty()) {
                add(
                    WatchOption(
                        kind = WatchSourceKind.LOCAL_OR_DOWNLOAD,
                        name = "On this device",
                        detail = "${plan.localSources.size} local or downloaded file(s) ready to play",
                    ),
                )
            }
            plan.externalLinks.distinctBy { it.url }.forEach { link ->
                add(
                    WatchOption(
                        kind = WatchSourceKind.OFFICIAL_EXTERNAL,
                        name = link.site.ifBlank { "Official provider" },
                        detail = "Opens on the official provider outside TeAmoRoll",
                        url = link.url,
                    ),
                )
            }
        }
        val message = if (options.isEmpty()) {
            "No verified watch option is listed for this title. Link a local video file, or check back when metadata lists an official provider."
        } else {
            null
        }
        return WhereToWatch(options = options, unavailableMessage = message)
    }
}
