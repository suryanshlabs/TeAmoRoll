package dev.teamoroll.android.core.common

import java.io.IOException

/** Converts provider HTML descriptions to readable plain text. */
object HtmlText {
    private val BR = Regex("(?i)<br\\s*/?>")
    private val PARAGRAPH = Regex("(?i)</p\\s*>")
    private val TAG = Regex("<[^>]+>")
    private val NUMERIC_ENTITY = Regex("&#(x?)([0-9a-fA-F]+);")

    fun toPlainText(html: String?): String {
        if (html.isNullOrBlank()) return ""
        var text = html.replace(BR, "\n").replace(PARAGRAPH, "\n\n")
        text = text.replace("<li>", "\n• ").replace(TAG, "")
        text = decodeEntities(text)
        return text.replace(Regex("[ \\t]+\\n"), "\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun decodeEntities(input: String): String {
        var text = input
            .replace("&nbsp;", " ")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
        text = NUMERIC_ENTITY.replace(text) { match ->
            val hex = match.groupValues[1] == "x"
            val code = match.groupValues[2].toLongOrNull(if (hex) 16 else 10)
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code.toInt())) else match.value
        }
        return text
    }
}

/** Friendly error text for the UI. Never exposes stack traces. */
fun Throwable.toUserMessage(): String {
    val name = this::class.java.simpleName
    return when {
        this is IOException -> "No internet connection. Check your network and try again."
        name.contains("HttpException") -> {
            val code = message.orEmpty()
            when {
                code.contains("429") -> "The metadata service is busy (rate limited). Try again in a moment."
                code.contains("404") -> "This title was not found on the metadata service."
                code.contains("5") && code.startsWith("HTTP 5") -> "The metadata service is temporarily unavailable."
                else -> "The metadata service returned an error ($code)."
            }
        }
        message.isNullOrBlank() -> "Something went wrong. Try again."
        else -> message ?: "Something went wrong. Try again."
    }
}
