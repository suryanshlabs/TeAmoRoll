package dev.teamoroll.android.data.catalog

import com.google.gson.JsonElement
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.IOException
import java.io.Reader
import java.io.StringReader

internal data class GitHubReleaseDto(
    val tagName: String,
    val publishedAt: String?,
    val assets: List<GitHubAssetDto>,
)

internal data class GitHubAssetDto(
    val name: String?,
    val browserDownloadUrl: String?,
    val size: Long?,
)

/**
 * One compact anime record from the anime-offline-database release asset.
 * Only fields that TeAmoRoll can show are kept.
 */
data class GitHubAnimeEntry(
    val id: String,
    val title: String,
    val synonyms: List<String> = emptyList(),
    val type: String? = null,
    val episodes: Int? = null,
    val status: String? = null,
    val season: String? = null,
    val year: Int? = null,
    val pictureUrl: String? = null,
    val durationSeconds: Int? = null,
    val score: Double? = null,
    val tags: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
) {
    val searchText: String = buildString {
        append(title.lowercase())
        synonyms.forEach { append(' ').append(it.lowercase()) }
    }
}

/**
 * Parses the GitHub REST API release response and the JSONL release asset.
 *
 * Endpoint: GET https://api.github.com/repos/cedya77/anime-offline-database/releases/latest
 * Asset: anime-offline-database.jsonl (first line is metadata, then one anime
 * per line). The parser never builds a list of the whole dataset.
 */
internal object GitHubDatabaseParser {

    private const val MAX_SYNONYMS = 8
    private const val MAX_TAGS = 12
    private const val MAX_STUDIOS = 4
    private const val MAX_SOURCES = 32

    private val MAL_ID = Regex("myanimelist\\.net/anime/(\\d+)")
    private val ANILIST_ID = Regex("anilist\\.co/anime/(\\d+)")
    private val KITSU_ID = Regex("kitsu\\.(?:app|io)/anime/(\\d+)")

    fun parseRelease(element: JsonElement): GitHubReleaseDto {
        if (!element.isJsonObject) throw JsonParseException("GitHub release response is not a JSON object.")
        val obj = element.asJsonObject
        val tag = obj.get("tag_name")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
        if (tag.isEmpty()) throw JsonParseException("GitHub release response has no tag name.")
        val publishedAt = obj.get("published_at")?.takeIf { it.isJsonPrimitive }?.asString
        val assets = obj.get("assets")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { item ->
            val asset = item.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            GitHubAssetDto(
                name = asset.get("name")?.takeIf { it.isJsonPrimitive }?.asString,
                browserDownloadUrl = asset.get("browser_download_url")?.takeIf { it.isJsonPrimitive }?.asString,
                size = asset.get("size")?.takeIf { it.isJsonPrimitive }?.asLong,
            )
        }.orEmpty()
        return GitHubReleaseDto(tagName = tag, publishedAt = publishedAt, assets = assets)
    }

    fun parseRelease(json: String): GitHubReleaseDto = parseRelease(JsonParser.parseString(json))

    /**
     * Reads one JSON object per line and yields a compact entry for each anime.
     * The metadata line is parsed and skipped. Invalid JSON throws
     * [JsonParseException]; the caller discards the incomplete generation.
     */
    fun jsonLines(reader: Reader): Sequence<GitHubAnimeEntry> = sequence {
        val buffered = reader.buffered()
        while (true) {
            val rawLine = buffered.readLine() ?: break
            val line = rawLine.trim().removePrefix("\uFEFF")
            if (line.isEmpty()) continue
            val entry = parseJsonObject(line) ?: continue
            yield(entry)
        }
    }

    /** Convenience sink for tests and small fixtures. */
    fun parseJsonLines(reader: Reader, onEntry: (GitHubAnimeEntry) -> Unit): Int {
        var count = 0
        jsonLines(reader).forEach { entry ->
            count++
            onEntry(entry)
        }
        return count
    }

    /** Parses one JSON object from a single JSONL line and rejects malformed JSON. */
    fun parseJsonObject(line: String): GitHubAnimeEntry? {
        try {
            JsonReader(StringReader(line)).use { reader ->
                val entry = parseEntry(reader)
                if (reader.peek() != JsonToken.END_DOCUMENT) {
                    throw JsonParseException("Unexpected content after the JSONL entry.")
                }
                return entry
            }
        } catch (e: JsonParseException) {
            throw e
        } catch (e: IOException) {
            throw JsonParseException("Invalid JSONL line.", e)
        } catch (e: IllegalStateException) {
            throw JsonParseException("Invalid JSONL line.", e)
        }
    }

    private fun parseEntry(reader: JsonReader): GitHubAnimeEntry? {
        var title = ""
        var type: String? = null
        var episodes: Int? = null
        var status: String? = null
        var season: String? = null
        var year: Int? = null
        var picture: String? = null
        var thumbnail: String? = null
        var durationSeconds: Int? = null
        var score: Double? = null
        val synonyms = mutableListOf<String>()
        val tags = mutableListOf<String>()
        val studios = mutableListOf<String>()
        val sources = mutableListOf<String>()

        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
            reader.skipValue()
            return null
        }
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "title" -> title = readStringOrNull(reader).orEmpty()
                "type" -> type = readStringOrNull(reader)
                "episodes" -> episodes = readIntOrNull(reader)
                "status" -> status = readStringOrNull(reader)
                "animeSeason" -> {
                    if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "season" -> season = readStringOrNull(reader)
                                "year" -> year = readIntOrNull(reader)
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                    } else {
                        reader.skipValue()
                    }
                }
                "picture" -> picture = readStringOrNull(reader)
                "thumbnail" -> thumbnail = readStringOrNull(reader)
                "duration" -> {
                    if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                        var value: Double? = null
                        var unit: String? = null
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "value" -> value = readDoubleOrNull(reader)
                                "unit" -> unit = readStringOrNull(reader)
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        durationSeconds = toSeconds(value, unit)
                    } else {
                        reader.skipValue()
                    }
                }
                "score" -> {
                    if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                        reader.beginObject()
                        while (reader.hasNext()) {
                            if (reader.nextName() == "arithmeticMean") {
                                score = readDoubleOrNull(reader)
                            } else {
                                reader.skipValue()
                            }
                        }
                        reader.endObject()
                    } else {
                        reader.skipValue()
                    }
                }
                "synonyms" -> readStringList(reader, synonyms, MAX_SYNONYMS)
                "tags" -> readStringList(reader, tags, MAX_TAGS)
                "studios" -> readStringList(reader, studios, MAX_STUDIOS)
                "sources" -> readStringList(reader, sources, MAX_SOURCES)
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        val cleanTitle = title.trim().take(300)
        if (cleanTitle.isEmpty()) return null
        val id = deriveId(sources) ?: return null
        return GitHubAnimeEntry(
            id = id,
            title = cleanTitle,
            synonyms = synonyms.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_SYNONYMS),
            type = type?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
            episodes = episodes?.takeIf { it > 0 },
            status = status?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
            season = season?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
            year = year?.takeIf { it > 0 },
            pictureUrl = picture?.trim()?.takeIf { it.startsWith("https://") }
                ?: thumbnail?.trim()?.takeIf { it.startsWith("https://") },
            durationSeconds = durationSeconds?.takeIf { it > 0 },
            score = score?.takeIf { it.isFinite() && it > 0.0 },
            tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_TAGS),
            studios = studios.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_STUDIOS),
        )
    }

    private fun deriveId(sources: List<String>): String? {
        for (source in sources) {
            MAL_ID.find(source)?.let { return "mal:${it.groupValues[1]}" }
        }
        for (source in sources) {
            ANILIST_ID.find(source)?.let { return "anilist:${it.groupValues[1]}" }
        }
        for (source in sources) {
            KITSU_ID.find(source)?.let { return "kitsu:${it.groupValues[1]}" }
        }
        return null
    }

    private fun toSeconds(value: Double?, unit: String?): Int? {
        if (value == null || !value.isFinite() || value <= 0.0) return null
        val multiplier = when (unit?.trim()?.uppercase()) {
            "SECOND", "SECONDS" -> 1.0
            "MINUTE", "MINUTES" -> 60.0
            "HOUR", "HOURS" -> 3600.0
            else -> return null
        }
        return (value * multiplier).toLong().coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    private fun readStringOrNull(reader: JsonReader): String? {
        return when (reader.peek()) {
            JsonToken.NULL -> {
                reader.nextNull()
                null
            }
            JsonToken.STRING, JsonToken.NUMBER, JsonToken.BOOLEAN -> reader.nextString()
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun readIntOrNull(reader: JsonReader): Int? {
        return when (reader.peek()) {
            JsonToken.NULL -> {
                reader.nextNull()
                null
            }
            JsonToken.NUMBER -> reader.nextInt()
            JsonToken.STRING -> reader.nextString().trim().toIntOrNull()
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun readDoubleOrNull(reader: JsonReader): Double? {
        return when (reader.peek()) {
            JsonToken.NULL -> {
                reader.nextNull()
                null
            }
            JsonToken.NUMBER -> reader.nextDouble()
            JsonToken.STRING -> reader.nextString().trim().toDoubleOrNull()
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun readStringList(reader: JsonReader, target: MutableList<String>, limit: Int) {
        if (reader.peek() != JsonToken.BEGIN_ARRAY) {
            reader.skipValue()
            return
        }
        reader.beginArray()
        while (reader.hasNext()) {
            if (target.size < limit) {
                readStringOrNull(reader)?.trim()?.takeIf { it.isNotEmpty() }?.let(target::add)
            } else {
                reader.skipValue()
            }
        }
        reader.endArray()
    }
}
