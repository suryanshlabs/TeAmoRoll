package dev.teamoroll.android.domain.catalog

/** Raised by a metadata provider when the remote service fails. */
class MetadataException(
    message: String,
    val retryAfterSeconds: Long? = null,
    cause: Throwable? = null,
) : Exception(message, cause)

object CatalogProviderIds {
    const val TENRAI = "tenrai"
    const val KITSU = "kitsu"
    const val JIKAN = "jikan"
}
