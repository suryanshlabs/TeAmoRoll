package dev.teamoroll.android.core.network

import android.content.Context
import android.content.SharedPreferences

/**
 * Local DNS and privacy settings. WebView ad blocking reads these values on
 * every request, so the toggles in More > DNS & privacy change real behaviour.
 */
object PrivacyPrefs {
    private const val PREFS = "teamoroll_privacy"
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        }
    }

    private fun p(): SharedPreferences = prefs ?: error("PrivacyPrefs is not initialised.")

    var dohProvider: String
        get() = p().getString("doh_provider", "cloudflare") ?: "cloudflare"
        set(value) = p().edit().putString("doh_provider", value).apply()

    var dohCustomUrl: String
        get() = p().getString("doh_custom_url", "") ?: ""
        set(value) = p().edit().putString("doh_custom_url", value).apply()

    val dohEndpoint: String
        get() = when (dohProvider) {
            "adguard" -> "https://dns.adguard-dns.com/resolve"
            "custom" -> dohCustomUrl.ifBlank { "https://cloudflare-dns.com/dns-query" }
            else -> "https://cloudflare-dns.com/dns-query"
        }

    var adBlockEnabled: Boolean
        get() = p().getBoolean("adblock_enabled", true)
        set(value) = p().edit().putBoolean("adblock_enabled", value).apply()

    var cosmeticEnabled: Boolean
        get() = p().getBoolean("cosmetic_enabled", true)
        set(value) = p().edit().putBoolean("cosmetic_enabled", value).apply()

    var filterUrls: Set<String>
        get() = p().getStringSet("filter_urls", emptySet())?.toSet() ?: emptySet()
        set(value) = p().edit().putStringSet("filter_urls", value).apply()

    var blockedHosts: Set<String>
        get() = p().getStringSet("blocked_hosts", emptySet())?.toSet() ?: emptySet()
        set(value) = p().edit().putStringSet("blocked_hosts", value).apply()

    var cosmeticSelectors: Set<String>
        get() = p().getStringSet("cosmetic_selectors", emptySet())?.toSet() ?: emptySet()
        set(value) = p().edit().putStringSet("cosmetic_selectors", value).apply()

    fun addCosmeticSelector(selector: String) {
        val clean = selector.trim()
        if (clean.isEmpty()) return
        cosmeticSelectors = cosmeticSelectors + clean
    }

    fun isHostBlocked(host: String?): Boolean {
        if (!adBlockEnabled || host.isNullOrBlank()) return false
        val lower = host.lowercase()
        return blockedHosts.any { it == lower || lower.endsWith(".$it") }
    }
}
