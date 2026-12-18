package dev.teamoroll.android.data.extension

/**
 * Reading-side Mihon-compatible API surface.
 *
 * Extension APKs expose sources through a [SourceFactory]. The runtime never
 * hosts or embeds a source itself: every source arrives from a loaded APK.
 */
interface Source {
    val id: Long
    val name: String
    val lang: String
}

/** Entry point an extension package declares for its sources. */
interface SourceFactory {
    val source: Source? get() = null

    fun createSources(): List<Source> = listOfNotNull(source)
}

/** A source that offers catalogue browsing. */
interface CatalogueSource : Source {
    val baseUrl: String get() = ""

    fun fetchPopular(page: Int): List<String> = emptyList()

    fun fetchLatest(page: Int): List<String> = emptyList()

    fun search(query: String, page: Int): List<String> = emptyList()
}

/** A source that exposes paged reading. */
interface PagedSource : Source {
    fun fetchPage(page: Int): List<String> = emptyList()
}

/** Base HTTP-backed source. Subclasses override the request hooks. */
open class HttpSource : CatalogueSource {
    override val id: Long = 0L
    override val name: String = ""
    override val lang: String = "en"
    override val baseUrl: String = ""

    override fun fetchPopular(page: Int): List<String> = emptyList()

    override fun fetchLatest(page: Int): List<String> = emptyList()

    override fun search(query: String, page: Int): List<String> = emptyList()
}

/** HTTP source whose responses are parsed with a source-specific parser. */
abstract class ParsedHttpSource : HttpSource() {
    open fun popularRequest(page: Int): String = ""

    open fun latestRequest(page: Int): String = ""

    open fun searchRequest(query: String, page: Int): String = ""
}
