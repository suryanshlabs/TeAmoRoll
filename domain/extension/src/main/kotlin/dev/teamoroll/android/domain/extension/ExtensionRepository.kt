package dev.teamoroll.android.domain.extension

/**
 * A Mihon extension repository (index). Used to check that an
 * extension package is signed with a trusted key.
 */
data class ExtensionRepository(
    val id: String,
    val url: String,
    val signingKeyHashes: Set<String>,
    val name: String = "",
    val lastUpdated: Long = 0L,
)
