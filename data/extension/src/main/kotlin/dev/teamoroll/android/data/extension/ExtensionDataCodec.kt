package dev.teamoroll.android.data.extension

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.domain.extension.ContentCategory
import dev.teamoroll.android.domain.extension.ExtensionPackage
import dev.teamoroll.android.domain.extension.ExtensionRepository
import dev.teamoroll.android.domain.extension.ExtensionStatus
import dev.teamoroll.android.domain.extension.ExtensionStoreEntry
import dev.teamoroll.android.domain.extension.SourceEntry
import java.io.IOException
import java.util.zip.GZIPInputStream

/** Raised when a stored JSON value cannot be parsed at all. */
class ExtensionDataCorruptionException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** Explicit JSON codec for extension persistence. */
data class ParsedStore(
    val repo: ExtensionRepository?,
    val entries: List<ExtensionStoreEntry>,
)

class ExtensionDataCodec(private val gson: Gson = Gson()) {

    fun encodeRepositories(repositories: List<ExtensionRepository>): String = gson.toJson(repositories)

    fun encodeStoreEntries(entries: List<ExtensionStoreEntry>): String = gson.toJson(entries)

    /**
     * Parse a `repo.json` document. The object may carry `extensionList`
     * entries with `pkg`, `apk`, `version`, `category`, `badgeLabel`, `indexV2`
     * and `sha256`. Throws [ExtensionDataCorruptionException] on invalid JSON.
     */
    fun decodeStoreEntries(json: String): ParsedStore {
        val obj = parseObjectOrThrow(json)
        val repoId = obj.string("id")?.trim().orEmpty().ifBlank { "teamoroll-core" }
        val repoUrl = obj.string("url")?.trim().orEmpty()
        val repo = if (repoUrl.isNotEmpty()) {
            ExtensionRepository(
                id = repoId,
                url = repoUrl,
                signingKeyHashes = obj.stringSet("signingKeyHashes"),
                name = obj.string("name")?.trim().orEmpty(),
                lastUpdated = obj.long("lastUpdated") ?: 0L,
            )
        } else {
            null
        }
        val list = obj.get("extensionList")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: throw ExtensionDataCorruptionException("repo.json has no extensionList array.")
        val entries = list.mapNotNull { element ->
            val item = element.asObjectOrNull() ?: return@mapNotNull null
            val pkg = item.string("pkg")?.trim().orEmpty()
            val apk = item.string("apk")?.trim().orEmpty()
            if (pkg.isEmpty() || apk.isEmpty()) return@mapNotNull null
            ExtensionStoreEntry(
                pkg = pkg,
                name = item.string("name")?.trim().orEmpty().ifBlank { pkg },
                apkUrl = apk,
                version = item.string("version")?.trim().orEmpty(),
                versionCode = item.long("versionCode") ?: 0L,
                category = item.string("category")?.trim().orEmpty().ifBlank { "all" },
                badgeLabel = item.string("badgeLabel")?.trim().orEmpty(),
                indexV2 = item.string("indexV2")?.trim().orEmpty(),
                sha256 = item.string("sha256")?.trim().orEmpty(),
                sizeBytes = item.long("size") ?: item.long("sizeBytes") ?: 0L,
                repositoryId = repoId,
            )
        }
        return ParsedStore(repo = repo, entries = entries)
    }

    fun decodeStoreEntriesStored(json: String?): List<ExtensionStoreEntry> {
        if (json.isNullOrBlank()) return emptyList()
        val array = parseArray(json)
        return array.mapNotNull { element ->
            val item = element.asObjectOrNull() ?: return@mapNotNull null
            val pkg = item.string("pkg")?.trim().orEmpty()
            val apk = item.string("apkUrl")?.trim().orEmpty()
            if (pkg.isEmpty() || apk.isEmpty()) return@mapNotNull null
            ExtensionStoreEntry(
                pkg = pkg,
                name = item.string("name")?.trim().orEmpty().ifBlank { pkg },
                apkUrl = apk,
                version = item.string("version")?.trim().orEmpty(),
                versionCode = item.long("versionCode") ?: 0L,
                category = item.string("category")?.trim().orEmpty().ifBlank { "all" },
                badgeLabel = item.string("badgeLabel")?.trim().orEmpty(),
                indexV2 = item.string("indexV2")?.trim().orEmpty(),
                sha256 = item.string("sha256")?.trim().orEmpty(),
                sizeBytes = item.long("sizeBytes") ?: item.long("size") ?: 0L,
                repositoryId = item.string("repositoryId")?.trim().orEmpty(),
            )
        }
    }

    fun encodePackages(packages: List<ExtensionPackage>): String = gson.toJson(packages)

    fun encodeSourceEntries(entries: List<SourceEntry>): String = gson.toJson(entries)

    /** Decode repositories from stored JSON. First byte determines format: "[" = legacy array, "{" = V2 object. */
    fun decodeRepositories(json: String?): List<ExtensionRepository> {
        if (json.isNullOrBlank()) return emptyList()
        return when (json.firstNonWhitespaceChar()) {
            '[' -> decodeLegacyRepositories(json)
            '{' -> decodeV2Repositories(json)
            else -> {
                Diagnostics.error(
                    category = DiagnosticCategory.STORAGE,
                    component = "ExtensionDataCodec",
                    code = "DECODE_FORMAT_UNKNOWN",
                    message = "Extension repository data has an unknown format.",
                )
                emptyList()
            }
        }
    }

    /**
     * Decode a fetched repository response. Gunzip first (magic bytes 0x1F 0x8B),
     * then sniff the first byte: "[" = legacy JSON array, "{" = JSON object,
     * otherwise protobuf (`index.pb`).
     */
    fun decodeRepositoriesFromBytes(raw: ByteArray): List<ExtensionRepository> {
        if (raw.isEmpty()) return emptyList()
        val decompressed = if (isGzip(raw)) gunzipBytes(raw) else raw
        if (decompressed == null || decompressed.isEmpty()) return emptyList()
        return when (decompressed.firstNonWhitespaceByte()) {
            '['.code.toByte() -> decodeLegacyRepositories(String(decompressed, Charsets.UTF_8))
            '{'.code.toByte() -> decodeV2Repositories(String(decompressed, Charsets.UTF_8))
            else -> {
                Diagnostics.error(
                    category = DiagnosticCategory.STORAGE,
                    component = "ExtensionDataCodec",
                    code = "DECODE_PROTOBUF_UNSUPPORTED",
                    message = "Extension index is protobuf (index.pb), which this build cannot decode.",
                )
                emptyList()
            }
        }
    }

    private fun gunzipBytes(raw: ByteArray): ByteArray? {
        return try {
            GZIPInputStream(raw.inputStream()).use { input -> input.readBytes() }
        } catch (e: IOException) {
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionDataCodec",
                code = "DECODE_GZIP_FAILED",
                message = "Failed to decompress extension data",
                throwable = e,
            )
            null
        }
    }

    private fun decodeLegacyRepositories(json: String): List<ExtensionRepository> {
        val array = parseArray(json)
        return array.mapNotNull { element ->
            val obj = element.asObjectOrNull() ?: return@mapNotNull null
            val id = obj.string("id")?.trim().orEmpty()
            val url = obj.string("url")?.trim().orEmpty()
            if (id.isEmpty() || url.isEmpty()) return@mapNotNull null
            ExtensionRepository(
                id = id,
                url = url,
                signingKeyHashes = obj.stringSet("signingKeyHashes"),
                name = obj.string("name")?.trim().orEmpty(),
                lastUpdated = obj.long("lastUpdated") ?: 0L,
            )
        }
    }

    /** V2 index format decoder - supports index.min.json. */
    private fun decodeV2Repositories(json: String): List<ExtensionRepository> {
        val obj = parseObjectOrThrow(json)
        val id = obj.string("id")?.trim().orEmpty()
        val url = obj.string("url")?.trim().orEmpty()
        if (id.isEmpty() || url.isEmpty()) {
            throw ExtensionDataCorruptionException("Repository object has no id or url.")
        }
        return listOf(
            ExtensionRepository(
                id = id,
                url = url,
                signingKeyHashes = obj.stringSet("signingKeyHashes"),
                name = obj.string("name")?.trim().orEmpty(),
                lastUpdated = obj.long("lastUpdated") ?: 0L,
            ),
        )
    }

    fun decodePackages(json: String?): List<ExtensionPackage> {
        if (json.isNullOrBlank()) return emptyList()
        val array = parseArray(json)
        return array.mapNotNull { element ->
            val obj = element.asObjectOrNull() ?: return@mapNotNull null
            val packageName = obj.string("packageName")?.trim().orEmpty()
            val versionName = obj.string("versionName")?.trim().orEmpty()
            val versionCode = obj.long("versionCode") ?: return@mapNotNull null
            if (packageName.isEmpty() || versionName.isEmpty() || versionCode < 0) return@mapNotNull null

            val sourceClassNames = obj.stringList("sourceClassNames").filter { it.isNotBlank() }
            if (sourceClassNames.isEmpty()) return@mapNotNull null

            val libVersion = obj.get("libVersion")
                ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
                ?.asDouble

            val status = runCatching { ExtensionStatus.valueOf(obj.string("status").orEmpty()) }
                .getOrDefault(ExtensionStatus.AVAILABLE)

            val repositoryId = obj.string("repositoryId")?.trim()?.takeIf { it.isNotEmpty() }
            val signingKeyHashes = obj.stringSet("signingKeyHashes")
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
                sha256 = sha256,
            )
        }
    }

    fun decodeSourceEntries(json: String?): List<SourceEntry> {
        if (json.isNullOrBlank()) return emptyList()
        val array = parseArray(json)
        return array.mapNotNull { element ->
            val obj = element.asObjectOrNull() ?: return@mapNotNull null
            val id = obj.string("id")?.trim().orEmpty()
            val name = obj.string("name")?.trim().orEmpty()
            val packageId = obj.string("extensionPackageId")?.trim().orEmpty()
            if (id.isEmpty() || name.isEmpty() || packageId.isEmpty()) return@mapNotNull null

            val categories = obj.stringList("categories")
                .mapNotNull { ContentCategory.fromName(it) }
                .toSet()

            SourceEntry(
                id = id,
                name = name,
                categories = categories,
                extensionPackageId = packageId,
            )
        }
    }

    /** Check if gzip-compressed: magic bytes 0x1F 0x8B. */
    fun isGzip(raw: ByteArray): Boolean =
        raw.size >= 2 && raw[0] == 0x1F.toByte() && raw[1] == 0x8B.toByte()

    private fun parseArray(json: String): JsonArray {
        val element = try {
            JsonParser.parseString(json)
        } catch (e: Exception) {
            throw ExtensionDataCorruptionException("Stored extension JSON is not valid.", e)
        }
        if (!element.isJsonArray) {
            throw ExtensionDataCorruptionException("Stored extension JSON is not an array.")
        }
        return element.asJsonArray
    }

    private fun parseObjectOrThrow(json: String): JsonObject {
        val element = try {
            JsonParser.parseString(json)
        } catch (e: Exception) {
            throw ExtensionDataCorruptionException("Stored extension JSON is not valid.", e)
        }
        return element.asObjectOrNull()
            ?: throw ExtensionDataCorruptionException("Stored extension JSON is not an object.")
    }

    private fun JsonElement.asObjectOrNull(): JsonObject? =
        if (isJsonObject) asJsonObject else null

    private fun JsonObject.string(key: String): String? {
        val element = get(key) ?: return null
        if (element.isJsonNull || !element.isJsonPrimitive) return null
        val primitive: JsonPrimitive = element.asJsonPrimitive
        return if (primitive.isString) primitive.asString else null
    }

    private fun JsonObject.long(key: String): Long? {
        val element = get(key) ?: return null
        if (!element.isJsonPrimitive || !element.asJsonPrimitive.isNumber) return null
        return runCatching { element.asLong }.getOrNull()
    }

    private fun JsonObject.stringList(key: String): List<String> {
        val array = get(key)?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return array.mapNotNull { item ->
            if (item.isJsonPrimitive && item.asJsonPrimitive.isString) item.asString else null
        }
    }

    private fun JsonObject.stringSet(key: String): Set<String> = stringList(key).toSet()

    private fun String.firstNonWhitespaceChar(): Char? =
        firstOrNull { !it.isWhitespace() && it != '\uFEFF' }

    private fun ByteArray.firstNonWhitespaceByte(): Byte? =
        firstOrNull { byte ->
            val value = byte.toInt() and 0xFF
            val c = value.toChar()
            !c.isWhitespace() && value != 0xEF && value != 0xBB && value != 0xBF
        }
}
