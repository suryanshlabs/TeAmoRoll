package dev.teamoroll.extension.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * TeAmo Core extension entry point. The TeAmoRoll runtime reads the class name
 * from the APK meta-data key `teamoroll.extension.CLASS` and calls
 * [createSources]. All source names, URLs and parsers live inside this
 * extension APK, never in the app shell.
 */
class CoreSourceFactory {
    fun createSources(): List<Any> = listOf(
        MangaDexSource(
            id = 1001L,
            name = "MangaDex Manga",
            category = "MANGA",
            originalLanguage = "ja",
            contentRatings = listOf("safe", "suggestive"),
        ),
        MangaDexSource(
            id = 1002L,
            name = "MangaDex Manhwa",
            category = "MANHWA",
            originalLanguage = "ko",
            contentRatings = listOf("safe", "suggestive"),
        ),
        MangaDexSource(
            id = 1003L,
            name = "MangaDex Manhua",
            category = "MANHUA",
            originalLanguage = "zh",
            contentRatings = listOf("safe", "suggestive"),
        ),
        MangaDexSource(
            id = 1004L,
            name = "MangaDex Manhwa 18+",
            category = "MANHWA_18",
            originalLanguage = "ko",
            contentRatings = listOf("erotica"),
        ),
        StandardEbooksSource(
            id = 2001L,
            name = "Standard Ebooks",
        ),
        TioAnimeSource(
            id = 3001L,
            name = "TioAnime Scraper",
            category = "ANIME_SCRAPER",
            webOnly = false,
        ),
        TioAnimeSource(
            id = 3002L,
            name = "TioAnime Web",
            category = "ANIME_WEB",
            webOnly = true,
        ),
        AnimeApiSource(
            id = 4001L,
            name = "Public HLS Dataset",
        ),
    )
}

internal fun item(id: String, title: String, cover: String = "", url: String = ""): JSONObject =
    JSONObject().put("id", id).put("title", title).put("cover", cover).put("url", url)

internal fun itemsJson(list: List<JSONObject>): String = JSONArray(list).toString()

internal fun chapter(id: String, title: String, number: String, url: String = ""): JSONObject =
    JSONObject().put("id", id).put("title", title).put("number", number).put("url", url)

private fun String.titleCaseFromSlug(): String = split('-', '_')
    .filter { it.isNotBlank() }
    .joinToString(" ") { word -> word.replaceFirstChar { c -> c.uppercaseChar() } }

/** MangaDex REST API source for manga, manhwa, manhua and 18+ manhwa. */
internal class MangaDexSource(
    private val id: Long,
    private val name: String,
    private val category: String,
    private val originalLanguage: String,
    private val contentRatings: List<String>,
) {
    fun getId(): Long = id
    fun getName(): String = name
    fun getLang(): String = "en"
    fun getCategory(): String = category
    fun getVersionId(): Int = 1
    fun getBaseUrl(): String = "https://api.mangadex.org"

    private fun mangaQuery(extra: String, limit: Int = 18): String {
        val ratings = contentRatings.joinToString("") { "&contentRating[]=$it" }
        return "https://api.mangadex.org/manga?limit=$limit&includes[]=cover_art$ratings" +
            "&originalLanguage[]=$originalLanguage&hasAvailableChapters=true&$extra"
    }

    fun popular(page: Int): String {
        val offset = ((page - 1).coerceAtLeast(0)) * 18
        return parseList(ExtensionHttp.get(mangaQuery("order[followedCount]=desc&offset=$offset")))
    }

    fun latest(page: Int): String {
        val offset = ((page - 1).coerceAtLeast(0)) * 18
        return parseList(ExtensionHttp.get(mangaQuery("order[latestUploadedChapter]=desc&offset=$offset")))
    }

    fun search(query: String, page: Int): String {
        if (query.isBlank()) return popular(page)
        val offset = ((page - 1).coerceAtLeast(0)) * 18
        return parseList(ExtensionHttp.get(mangaQuery("title=${ExtensionHttp.encode(query)}&offset=$offset")))
    }

    private fun parseList(body: String): String {
        val data = JSONObject(body).optJSONArray("data") ?: JSONArray()
        val result = ArrayList<JSONObject>()
        for (i in 0 until data.length()) {
            val obj = data.optJSONObject(i) ?: continue
            val mangaId = obj.optString("id")
            val attributes = obj.optJSONObject("attributes") ?: JSONObject()
            val title = attributes.optJSONObject("title")?.let { t ->
                t.optString("en").ifBlank { t.keys().asSequence().firstOrNull()?.let { t.optString(it) } }
            }.orEmpty().ifBlank { mangaId }
            val cover = coverUrl(mangaId, obj)
            result.add(item(mangaId, title, cover, "https://mangadex.org/title/$mangaId"))
        }
        return itemsJson(result)
    }

    private fun coverUrl(mangaId: String, obj: JSONObject): String {
        val relationships = obj.optJSONArray("relationships") ?: return ""
        for (i in 0 until relationships.length()) {
            val rel = relationships.optJSONObject(i) ?: continue
            if (rel.optString("type") == "cover_art") {
                val fileName = rel.optJSONObject("attributes")?.optString("fileName").orEmpty()
                if (fileName.isNotBlank()) return "https://uploads.mangadex.org/covers/$mangaId/$fileName.256.jpg"
            }
        }
        return ""
    }

    fun details(id: String): String {
        val body = ExtensionHttp.get("https://api.mangadex.org/manga/${ExtensionHttp.encode(id)}?includes[]=cover_art")
        val obj = JSONObject(body).optJSONObject("data") ?: return JSONObject().toString()
        val attributes = obj.optJSONObject("attributes") ?: JSONObject()
        val title = attributes.optJSONObject("title")?.let { t ->
            t.optString("en").ifBlank { t.keys().asSequence().firstOrNull()?.let { t.optString(it) } }
        }.orEmpty().ifBlank { id }
        val description = attributes.optJSONObject("description")?.let { d ->
            d.optString("en").ifBlank { d.keys().asSequence().firstOrNull()?.let { d.optString(it) } }
        }.orEmpty()
        return JSONObject()
            .put("id", id)
            .put("title", title)
            .put("cover", coverUrl(id, obj))
            .put("description", description)
            .put("url", "https://mangadex.org/title/$id")
            .toString()
    }

    fun chapters(id: String): String {
        val ratings = contentRatings.joinToString("") { "&contentRating[]=$it" }
        val body = ExtensionHttp.get(
            "https://api.mangadex.org/manga/${ExtensionHttp.encode(id)}/feed?limit=100" +
                "&translatedLanguage[]=en&order[chapter]=asc&includes[]=scanlation_group$ratings",
        )
        val data = JSONObject(body).optJSONArray("data") ?: JSONArray()
        val result = ArrayList<JSONObject>()
        for (i in 0 until data.length()) {
            val obj = data.optJSONObject(i) ?: continue
            val chapterId = obj.optString("id")
            val attributes = obj.optJSONObject("attributes") ?: JSONObject()
            val number = attributes.optString("chapter").ifBlank { "${i + 1}" }
            val chapterTitle = attributes.optString("title").ifBlank { "Chapter $number" }
            result.add(chapter(chapterId, "Ch. $number - $chapterTitle", number))
        }
        return itemsJson(result)
    }

    fun pages(chapterId: String): String {
        val body = ExtensionHttp.get("https://api.mangadex.org/at-home/server/${ExtensionHttp.encode(chapterId)}")
        val obj = JSONObject(body)
        val baseUrl = obj.optString("baseUrl")
        val chapterNode = obj.optJSONObject("chapter") ?: return "{\"pages\":[]}"
        val hash = chapterNode.optString("hash")
        val data = chapterNode.optJSONArray("data") ?: return "{\"pages\":[]}"
        val pages = JSONArray()
        for (i in 0 until data.length()) {
            pages.put("$baseUrl/data/$hash/${data.optString(i)}")
        }
        return JSONObject().put("pages", pages).toString()
    }

    fun streamUrl(chapterId: String): String = ""
}

/** Standard Ebooks source for long-form public domain novels (Light Novel section). */
internal class StandardEbooksSource(private val id: Long, private val name: String) {
    private val base = "https://standardebooks.org"
    private val linkRegex = Regex("""href="(/ebooks/[a-z0-9-]+/[a-z0-9-]+)"""")

    fun getId(): Long = id
    fun getName(): String = name
    fun getLang(): String = "en"
    fun getCategory(): String = "LIGHT_NOVEL"
    fun getVersionId(): Int = 1
    fun getBaseUrl(): String = base

    private fun list(path: String = "/ebooks"): String {
        val html = ExtensionHttp.get(base + path)
        val seen = LinkedHashSet<String>()
        val result = ArrayList<JSONObject>()
        linkRegex.findAll(html).forEach { match ->
            val pathId = match.groupValues[1].removePrefix("/ebooks/").trim('/')
            if (pathId.isNotBlank() && seen.add(pathId)) {
                result.add(item(pathId, pathId.substringAfterLast('/').replaceFirstChar { it.uppercase() }, "", "$base/ebooks/$pathId"))
            }
        }
        return itemsJson(result.take(30))
    }

    fun popular(page: Int): String = list()
    fun latest(page: Int): String = list()

    fun search(query: String, page: Int): String {
        if (query.isBlank()) return list()
        val all = JSONArray(list())
        val needle = query.lowercase()
        val filtered = ArrayList<JSONObject>()
        for (i in 0 until all.length()) {
            val obj = all.optJSONObject(i) ?: continue
            if (obj.optString("title").lowercase().contains(needle) || obj.optString("id").lowercase().contains(needle)) {
                filtered.add(obj)
            }
        }
        return itemsJson(filtered)
    }

    fun details(id: String): String {
        val url = "$base/ebooks/$id"
        val html = runCatching { ExtensionHttp.get(url) }.getOrDefault("")
        val title = Regex("""<h1[^>]*>(.*?)</h1>""", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.get(1)?.replace(Regex("<[^>]+>"), "")?.trim()?.let(ExtensionHttp::decodeHtml)
            ?.ifBlank { null } ?: id.substringAfterLast('/').replaceFirstChar { it.uppercase() }
        val description = Regex("""<meta[^>]+name="description"[^>]+content="([^"]*)"""").find(html)
            ?.groupValues?.get(1)?.let(ExtensionHttp::decodeHtml).orEmpty()
        return JSONObject().put("id", id).put("title", title).put("description", description).put("cover", "").put("url", url).toString()
    }

    fun chapters(id: String): String {
        val url = "$base/ebooks/$id/text/single-page"
        return itemsJson(listOf(chapter("$id:read", "Read online", "1", url)))
    }

    fun pages(chapterId: String): String {
        val id = chapterId.substringBeforeLast(':')
        val url = "$base/ebooks/$id/text/single-page"
        return JSONObject().put("pages", JSONArray(listOf(url))).toString()
    }

    fun streamUrl(chapterId: String): String = ""
}

/** HTML scraper for a reachable anime site. The web mode only returns site URLs. */
internal class TioAnimeSource(
    private val id: Long,
    private val name: String,
    private val category: String,
    private val webOnly: Boolean,
) {
    private val base = "https://tioanime.com"
    private val animeLinkRegex = Regex("""href="(/anime/[a-z0-9-]+)"""")

    fun getId(): Long = id
    fun getName(): String = name
    fun getLang(): String = "es"
    fun getCategory(): String = category
    fun getVersionId(): Int = 1
    fun getBaseUrl(): String = base

    private fun list(path: String): String {
        val html = ExtensionHttp.get(base + path)
        val seen = LinkedHashSet<String>()
        val result = ArrayList<JSONObject>()
        animeLinkRegex.findAll(html).forEach { match ->
            val full = match.groupValues[1]
            val slug = full.removePrefix("/anime/")
            if (slug.isNotBlank() && seen.add(slug)) {
                result.add(item(slug, slug.replace('-', ' ').replaceFirstChar { it.uppercase() }, "", "$base$full"))
            }
        }
        return itemsJson(result.take(30))
    }

    fun popular(page: Int): String = list("/directorio")
    fun latest(page: Int): String = list("/directorio")

    fun search(query: String, page: Int): String {
        if (query.isBlank()) return list("/directorio")
        return list("/directorio?q=${ExtensionHttp.encode(query)}")
    }

    fun details(id: String): String {
        val slug = id.substringAfterLast('/')
        val url = "$base/anime/$slug"
        val html = runCatching { ExtensionHttp.get(url) }.getOrDefault("")
        val title = Regex("""<h1[^>]*class="title"[^>]*>(.*?)</h1>""", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.get(1)?.replace(Regex("<[^>]+>"), "")?.trim()?.let(ExtensionHttp::decodeHtml)
            ?.ifBlank { null } ?: slug.replace('-', ' ').replaceFirstChar { it.uppercase() }
        val description = Regex("""<meta[^>]+property="og:description"[^>]+content="([^"]*)"""").find(html)
            ?.groupValues?.get(1)?.let(ExtensionHttp::decodeHtml).orEmpty()
        val cover = Regex("""<meta[^>]+property="og:image"[^>]+content="([^"]*)"""").find(html)
            ?.groupValues?.get(1)?.let(ExtensionHttp::decodeHtml).orEmpty()
        return JSONObject().put("id", slug).put("title", title).put("description", description).put("cover", cover).put("url", url).toString()
    }

    fun chapters(id: String): String {
        val slug = id.substringAfterLast('/')
        val url = "$base/anime/$slug"
        val html = runCatching { ExtensionHttp.get(url) }.getOrDefault("")
        val episodeNumbers = Regex("""var\s+episodes\s*=\s*\[([^\]]*)\]""").find(html)
            ?.groupValues?.get(1)
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.distinct()
            ?.sorted()
            ?: emptyList()
        val result = episodeNumbers.map { number ->
            chapter("$slug:$number", "Episode $number", number.toString(), "$base/ver/$slug-$number")
        }
        return itemsJson(result)
    }

    fun pages(chapterId: String): String {
        val slug = chapterId.substringBeforeLast(':')
        val number = chapterId.substringAfterLast(':')
        return JSONObject().put("pages", JSONArray(listOf("$base/ver/$slug-$number"))).toString()
    }

    /**
     * Web mode hands the episode page URL straight to the WebView stack.
     * Scraper mode tries to resolve a direct HLS/MP4 URL from the episode
     * embed pages; an empty string means no direct stream was found.
     */
    fun streamUrl(chapterId: String): String {
        val slug = chapterId.substringBeforeLast(':')
        val number = chapterId.substringAfterLast(':')
        val episodeUrl = "$base/ver/$slug-$number"
        if (webOnly) return episodeUrl
        val html = runCatching { ExtensionHttp.get(episodeUrl) }.getOrDefault("")
        val videosArray = Regex("""var\s+videos\s*=\s*(\[\[.*?\]\])\s*;""", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.get(1) ?: return ""
        val embedUrls = Regex(""""(https:\\/\\/[^"]+)"""").findAll(videosArray)
            .map { it.groupValues[1].replace("\\/", "/") }
            .distinct()
            .toList()
        for (embed in embedUrls) {
            val embedHtml = runCatching { ExtensionHttp.get(embed) }.getOrDefault("")
            val direct = Regex("""https?://[^"'\s<>\\]+\.(m3u8|mp4)[^"'\s<>\\]*""").find(embedHtml)?.value
            if (direct != null) return direct
        }
        return ""
    }
}

/** API stack source: reads a stream list from a GitHub-hosted JSON dataset. */
internal class AnimeApiSource(private val id: Long, private val name: String) {
    private val datasetUrl =
        "https://raw.githubusercontent.com/suryanshlabs/TeAmoRoll/main/extensions/datasets/anime-api.json"

    // Fallback so the API stack still has one reachable HLS entry if the raw
    // GitHub URL is unavailable (mirror lag, offline cache).
    private val fallback = JSONObject().put(
        "items",
        JSONArray().put(
            JSONObject()
                .put("id", "public-hls-test")
                .put("title", "Public HLS Test Stream")
                .put("description", "Reachable public HLS test stream. Not anime content.")
                .put("streamUrl", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"),
        ),
    )

    fun getId(): Long = id
    fun getName(): String = name
    fun getLang(): String = "en"
    fun getCategory(): String = "ANIME_API"
    fun getVersionId(): Int = 1
    fun getBaseUrl(): String = datasetUrl

    private fun dataset(): JSONArray {
        val body = runCatching { ExtensionHttp.get(datasetUrl) }.getOrNull()
        val root = body?.let { runCatching { JSONObject(it) }.getOrNull() } ?: fallback
        return root.optJSONArray("items") ?: JSONArray()
    }

    private fun all(): List<JSONObject> {
        val data = dataset()
        val result = ArrayList<JSONObject>()
        for (i in 0 until data.length()) {
            val obj = data.optJSONObject(i) ?: continue
            result.add(
                item(
                    obj.optString("id"),
                    obj.optString("title"),
                    obj.optString("cover"),
                    obj.optString("streamUrl"),
                ),
            )
        }
        return result
    }

    fun popular(page: Int): String = itemsJson(all())
    fun latest(page: Int): String = itemsJson(all())

    fun search(query: String, page: Int): String {
        if (query.isBlank()) return itemsJson(all())
        val needle = query.lowercase()
        return itemsJson(all().filter { it.optString("title").lowercase().contains(needle) })
    }

    private fun find(id: String): JSONObject? {
        val data = dataset()
        for (i in 0 until data.length()) {
            val obj = data.optJSONObject(i) ?: continue
            if (obj.optString("id") == id) return obj
        }
        return null
    }

    fun details(id: String): String {
        val obj = find(id) ?: return JSONObject().toString()
        return JSONObject()
            .put("id", id)
            .put("title", obj.optString("title"))
            .put("cover", obj.optString("cover"))
            .put("description", obj.optString("description"))
            .put("url", obj.optString("streamUrl"))
            .toString()
    }

    fun chapters(id: String): String = itemsJson(listOf(chapter("$id:1", "Episode 1", "1", "")))

    fun pages(chapterId: String): String = "{\"pages\":[]}"

    fun streamUrl(chapterId: String): String {
        val id = chapterId.substringBeforeLast(':')
        return find(id)?.optString("streamUrl").orEmpty()
    }
}
