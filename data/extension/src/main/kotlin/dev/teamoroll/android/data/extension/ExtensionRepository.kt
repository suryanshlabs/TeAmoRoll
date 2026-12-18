package dev.teamoroll.android.data.extension

/** Mihon-style extension repository with user-editable URL. Stored in DataStore. */
data class ExtensionRepository(
    val id: String,
    val url: String,
    val signingKeyHashes: Set<String> = mutableSetOf()
)

// Extension data store uses this type internally; domain type is separate
