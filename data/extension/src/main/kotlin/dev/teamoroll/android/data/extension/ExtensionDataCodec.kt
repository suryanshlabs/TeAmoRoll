package dev.teamoroll.android.data.extension

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dev.teamoroll.android.domain.extension.ContentCategory
import dev.teamoroll.android.domain.extension.ExtensionPackage
import dev.teamoroll.android.domain.extension.ExtensionRepository
import dev.teamoroll.android.domain.extension.ExtensionStatus
import dev.teamoroll.android.domain.extension.SourceEntry
import java.io.IOException

/** Raised when a stored JSON value cannot be parsed at all. */
class ExtensionDataCorruptionException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Explicit JSON codec for extension persistence.
 *
 * It maps fields by hand instead of relying on a generic Gson type token, so
 * missing fields, null values, unknown enum values and malformed entries are
 * handled predictably. One bad entry is skipped; a malformed top-level value
 * raises [ExtensionDataCorruptionException] so the caller can log it.
 */
class ExtensionDataCodec(private val gson: Gson = Gson()) {

    fun encodeRepositories(repositories: List<ExtensionRepository>): String = gson.toJson(repositories)

    fun encodePackages(packages: List<ExtensionPackage>): String = gson.toJson(packages)

    fun encodeSourceEntries(entries: List<SourceEntry>): String = gson.toJson(entries)

    fun decodeRepositories(json: String?): List<ExtensionRepository> {
        if (json.isNullOrBlank()) return emptyList()
        return readArray(json, "repositories").mapNotNull { element ->
            val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val id = obj.string("id")?.trim().orEmpty()
            val url = obj.string("url")?.trim().orEmpty()
            if (id.isEmpty() || url.isEmpty()) return@mapNotNull null
            ExtensionRepository(
                id = id,
                url = url,
                signingKeyHashes = obj.stringSet("signingKeyHashes"),
            )
        }
    }

    fun decodePackages(json: String?): List<ExtensionPackage> {
        if (json.isNullOrBlank()) return emptyList()
        return readArray(json, "installed packages").mapNotNull { element ->
            val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val packageName = obj.string("packageName")?.trim().orEmpty()
            val versionName = obj.string("versionName")?.trim().orEmpty()
            val versionCode = obj.long("versionCode") ?: return@mapNotNull null
            if (packageName.isEmpty() || versionName.isEmpty() || versionCode < 0) return@mapNotNull null
            val sourceClassNames = obj.stringList("sourceClassNames").filter { it.isNotBlank() }
            if (sourceClassNames.isEmpty()) return@mapNotNull null
            ExtensionPackage(
                packageName = packageName,
                versionName = versionName,
                versionCode = versionCode,
                libVersion = obj.double("libVersion"),
                sourceClassNames = sourceClassNames,
                status = runCatching { ExtensionStatus.valueOf(obj.string("status").orEmpty()) }
                    .getOrDefault(ExtensionStatus.AVAILABLE),
                repositoryId = obj.string("repositoryId")?.trim()?.takeIf { it.isNotEmpty() },
                signingKeyHashes = obj.stringSet("signingKeyHashes"),
                sha256 = obj.string("sha256")?.trim()?.lowercase()?.takeIf { it.isNotEmpty() },
            )
        }
    }

    fun decodeSourceEntries(json: String?): List<SourceEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return readArray(json, "source entries").mapNotNull { element ->
            val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val id = obj.string("id")?.trim().orEmpty()
            val name = obj.string("name")?.trim().orEmpty()
            val packageId = obj.string("extensionPackageId")?.trim().orEmpty()
            if (id.isEmpty() || name.isEmpty() || packageId.isEmpty()) return@mapNotNull null
            val categories = obj.stringList("categories")
                .mapNotNull { raw -> ContentCategory.fromName(raw) }
                .toSet()
            SourceEntry(
                id = id,
                name = name,
                categories = categories,
                extensionPackageId = packageId,
            )
        }
    }

    private fun readArray(json: String, label: String): JsonArray {
        val element = try {
            JsonParser.parseString(json)
        } catch (e: Exception) {
            throw ExtensionDataCorruptionException("Stored $label are not valid JSON.", e)
        }
        if (!element.isJsonArray) {
            throw ExtensionDataCorruptionException("Stored $label are not a JSON array.")
        }
        return element.asJsonArray
    }

    private fun JsonObject.string(name: String): String? {
        val value = get(name) ?: return null
        if (value.isJsonNull) return null
        return runCatching { value.asString }.getOrNull()
    }

    private fun JsonObject.long(name: String): Long? {
        val value = get(name) ?: return null
        if (value.isJsonNull) return null
        return runCatching { value.asLong }.getOrNull()
    }

    private fun JsonObject.double(name: String): Double? {
        val value = get(name) ?: return null
        if (value.isJsonNull) return null
        return runCatching { value.asDouble }.getOrNull()?.takeIf { it.isFinite() }
    }

    private fun JsonObject.stringList(name: String): List<String> {
        val value = get(name) ?: return emptyList()
        if (value.isJsonNull || !value.isJsonArray) return emptyList()
        return value.asJsonArray.mapNotNull { entry ->
            if (entry.isJsonNull) null else runCatching { entry.asString }.getOrNull()
        }
    }

    private fun JsonObject.stringSet(name: String): Set<String> =
        stringList(name).map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
}
