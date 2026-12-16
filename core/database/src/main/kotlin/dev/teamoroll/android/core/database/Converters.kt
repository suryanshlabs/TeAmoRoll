package dev.teamoroll.android.core.database

import androidx.room.TypeConverter
import dev.teamoroll.android.core.model.ExternalLink

/** Compact delimited converters. External link URLs and sites cannot contain tabs or newlines. */
class Converters {
    @TypeConverter
    fun stringListToString(value: List<String>?): String =
        value.orEmpty().joinToString("\u001F")

    @TypeConverter
    fun stringToStringList(value: String?): List<String> =
        value?.takeIf { it.isNotEmpty() }?.split("\u001F") ?: emptyList()

    @TypeConverter
    fun linksToString(value: List<ExternalLink>?): String =
        value.orEmpty().joinToString("\n") { "${it.site}\t${it.type}\t${it.url}" }

    @TypeConverter
    fun stringToLinks(value: String?): List<ExternalLink> =
        value?.takeIf { it.isNotBlank() }?.lines()?.mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 3) null else ExternalLink(site = parts[0], type = parts[1], url = parts[2])
        }.orEmpty()
}
