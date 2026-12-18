package dev.teamoroll.android.data.extension

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.domain.extension.ExtensionPackage
import dev.teamoroll.android.domain.extension.ExtensionRepository
import dev.teamoroll.android.domain.extension.ExtensionStatus
import dev.teamoroll.android.domain.extension.SourceEntry
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.Inflater

/** Raised when a stored JSON value cannot be parsed at all. */
class ExtensionDataCorruptionException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** Explicit JSON codec for extension persistence. */
class ExtensionDataCodec(private val gson: Gson = Gson()) {

    fun encodeRepositories(repositories: List<ExtensionRepository>): String = gson.toJson(repositories)

    fun encodePackages(packages: List<ExtensionPackage>): String = gson.toJson(packages)

    fun encodeSourceEntries(entries: List<SourceEntry>): String = gson.toJson(entries)

    /** Decode repositories from JSON. First byte determines format after gunzip: "[" = legacy array, "{" = V2 object. */
    fun decodeRepositories(json: String?): List<ExtensionRepository> {
        if (json.isNullOrBlank()) return emptyList()

        val bytes = json.toByteArray(Charsets.UTF_8)
        val isGzip = json.startsWith("\x1F\x8B")

        return when {
            json.isNullOrBlank() -> emptyList()
            isGzip -> decodeFromGzip(json)
            json.startsWith("[") -> decodeLegacyRepositories(json)
            json.startsWith("{") -> decodeV2Repositories(json)
            else -> emptyList()
        }
    }

    private fun decodeFromGzip(json: String): List<ExtensionRepository> {
        val input = GZIPInputStream(json.toByteArray(Charsets.UTF_8))
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(1024)
        try {
            var count = input.read(buffer).takeIf { it >= 0 }
            while (count != -1) {
                output.write(buffer, 0, count)
                count = input.read(buffer).takeIf { it >= 0 }
            }
        } catch (e: IOException) {
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionDataCodec",
                code = "DECODE_GZIP_FAILED",
                message = "Failed to decompress extension data",
                throwable = e,
            )
            return emptyList()
        } finally {
            input.close()
        }
        val decompressed = output.toString(Charsets.UTF_8)
        return decodeLegacyRepositories(decompressed)
    }

    private fun decodeLegacyRepositories(json: String): List<ExtensionRepository> {
        return json.toJsonArray().mapNotNull { element ->
            val obj = element.asJsonObject
            val id = obj.string("id")?.trim().orEmpty()
            val url = obj.string("url")?.trim().orEmpty()
            if (id.isEmpty() || url.isEmpty()) return@mapNotNull null
            ExtensionRepository(
                id = id,
                url = url,
                signingKeyHashes = obj.getAsJsonSet("signingKeyHashes")?.asSet().map { it.toString() } ?: emptySet()
            )
        }
    }

    /** V2 index format decoder - supports index.min.json. */
    private fun decodeV2Repositories(json: String): List<ExtensionRepository> {
        try {
            val parser = JsonParser.parseString(json)
            val obj = parser.asJsonObject

            val id = obj.string("id")?.trim().orEmpty()
            val url = obj.string("url")?.trim().orEmpty()
            val version = obj.get("version")?.getAsInt ?: 0

            if (id.isNotEmpty() && url.isNotEmpty()) {
                return listOf(ExtensionRepository(
                    id = id,
                    url = url,
                    signingKeyHashes = obj.getAsJsonSet("signingKeyHashes")?.asSet().map { it.toString() } ?: emptySet()
                ))
            }
        } catch (e: Exception) {
            // Fallback to legacy decode on parse error
        }
        return decodeLegacyRepositories(json)
    }

    fun decodePackages(json: String?): List<ExtensionPackage> {
        if (json.isNullOrBlank()) return emptyList()
        return json.toJsonArray().mapNotNull { element ->
            val obj = element.asJsonObject
            val packageName = obj.string("packageName")?.trim().orEmpty()
            val versionName = obj.string("versionName")?.trim().orEmpty()
            val versionCode = obj.long("versionCode") ?: return@mapNotNull null
            if (packageName.isEmpty() || versionName.isEmpty() || versionCode < 0) return@mapNotNull null

            val sourceClassNames = obj.getAsJsonArray("sourceClassNames").map { it.asString }.filter { it.isNotBlank() }
            if (sourceClassNames.isEmpty()) return@mapNotNull null

            val libVersion = obj.get("libVersion")?.asDouble ?: 0.0

            val status = runCatching { ExtensionStatus.valueOf(obj.string("status").orEmpty()) }
                .getOrDefault(ExtensionStatus.AVAILABLE)

            val repositoryId = obj.string("repositoryId")?.trim()?.takeIf { it.isNotEmpty() }

            val signingKeyHashes = obj.getAsJsonSet("signingKeyHashes")?.asSet().map { it.toString() } ?: emptySet()

            val sha256 = obj.string("sha256")?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

            ExtensionPackage(
                packageName = packageName,
                versionName = versionName,
                versionCode = versionCode,
                libVersion = libVersion,
                sourceClassNames = sourceClassNames,
                status = status,
                repositoryId = repositoryId,
                signingKeyHashes = signingKeyHashes,
                sha256 = sha256
            )
        }
    }

    fun decodeSourceEntries(json: String?): List<SourceEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return json.toJsonArray().mapNotNull { element ->
            val obj = element.asJsonObject
            val id = if (obj.has("id")) obj.string("id")?.trim() else null
            val name = if (obj.has("name")) obj.string("name")?.trim() else null
            val packageId = if (obj.has("extensionPackageId")) obj.string("extensionPackageId")?.trim() else null
            if (id.isNullOrEmpty() || name.isNullOrEmpty() || packageId.isNullOrEmpty()) return@mapNotNull null

            val category = if (obj.has("category")) obj.string("category")?.trim() else null
            val badgeLabel = if (obj.has("badgeLabel")) obj.string("badgeLabel")?.trim() else null
            val signingKey = if (obj.has("signingKey")) obj.string("signingKey")?.trim() else null

            // Detect legacy vs V2 format: has 'legacy' key, or 'version' key is null
            val versionObj = obj.get("version")
            val isLegacy = obj.has("legacy") || (versionObj != null && versionObj.isJsonNull)

            SourceEntry(
                id = id,
                name = name,
                extensionPackageId = packageId,
                category = category,
                badgeLabel = badgeLabel,
                signingKey = signingKey,
                isLegacy = isLegacy
            )
        }
    }

    /** Check if gzip-compressed: magic bytes 0x1F 0x8B. */
    private fun jsonIsGzip(json: String): Boolean {
        return json.length >= 2 && json.get(0) == 0x1F.toChar() && json.get(1) == 0x8B.toChar()
    }
}