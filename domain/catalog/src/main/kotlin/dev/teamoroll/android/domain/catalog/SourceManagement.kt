package dev.teamoroll.android.domain.catalog

/**
 * Pure source-selection rules shared by the repository and Manage Sources.
 *
 * Rules:
 * - Only available providers whose id is in the user's enabled set can be queried.
 * - A null/blank source id means "All Libraries" (every enabled provider).
 * - A source id that is known but disabled, or retired/unavailable, yields no
 *   eligible provider and a clear message.
 * - Disabled providers always receive zero requests.
 */
object CatalogSourceSelection {

    fun eligible(
        infos: List<ProviderInfo>,
        enabledIds: Set<String>,
        sourceId: String?,
    ): List<ProviderInfo> = infos.filter { info ->
        info.available &&
            info.id in enabledIds &&
            (sourceId.isNullOrBlank() || info.id == sourceId)
    }

    /** True when the provider exists in the registry but is retired/unavailable. */
    fun isUnavailable(infos: List<ProviderInfo>, sourceId: String?): Boolean {
        if (sourceId.isNullOrBlank()) return false
        return infos.firstOrNull { it.id == sourceId }?.available == false
    }

    /** Clear user-facing message for a source that cannot be queried right now. */
    fun rejectionMessage(infos: List<ProviderInfo>, enabledIds: Set<String>, sourceId: String?): String? {
        if (enabledIds.isEmpty()) {
            return "No metadata library is enabled. Open Settings > Manage sources."
        }
        if (sourceId.isNullOrBlank()) return null
        val info = infos.firstOrNull { it.id == sourceId }
            ?: return "That source is not installed. Choose an enabled source in Manage sources."
        if (!info.available) {
            return "${info.displayName} is not available. It stays disabled and makes no requests."
        }
        if (info.id !in enabledIds) {
            return "${info.displayName} is turned off. Enable it in Settings > Manage sources."
        }
        return null
    }
}

/**
 * Tracks the most recent failure per metadata source so Manage Sources can
 * show a useful error and clear it after the source succeeds again.
 */
object ProviderHealth {

    fun record(
        previous: Map<String, String>,
        succeededIds: Collection<String>,
        failed: Map<String, String>,
    ): Map<String, String> {
        val next = LinkedHashMap<String, String>()
        previous.forEach { (id, message) ->
            if (id !in succeededIds && id !in failed) next[id] = message
        }
        failed.forEach { (id, message) ->
            next[id] = message.trim().ifBlank { "Request failed" }
        }
        return next
    }

    fun messageFor(health: Map<String, String>, providerId: String): String? = health[providerId]

    fun failedProviders(health: Map<String, String>, availableIds: Collection<String>): List<Pair<String, String>> =
        health.entries
            .filter { it.key in availableIds }
            .map { it.key to it.value }
}
