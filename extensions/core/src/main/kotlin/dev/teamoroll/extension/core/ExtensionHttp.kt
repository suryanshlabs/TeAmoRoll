package dev.teamoroll.extension.core

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Small HTTP helper bundled inside the extension. */
internal object ExtensionHttp {
    private const val TIMEOUT_MS = 20_000

    fun get(url: String, headers: Map<String, String> = emptyMap()): String {
        var current = URL(url)
        var redirects = 0
        while (redirects <= 5) {
            val connection = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 13) TeAmoRoll/2.0 Extension",
                )
                setRequestProperty("Accept", "*/*")
                headers.forEach { (key, value) -> setRequestProperty(key, value) }
            }
            val code = connection.responseCode
            if (code in 300..399) {
                val location = connection.getHeaderField("Location") ?: break
                connection.disconnect()
                current = URL(URL(current.toString()), location)
                redirects++
                continue
            }
            val body = try {
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            } finally {
                connection.disconnect()
            }
            if (code !in 200..299) throw IOException("HTTP $code for $current")
            return body
        }
        throw IOException("Too many redirects for $url")
    }

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    fun decodeHtml(value: String): String = value
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
        .replace(Regex("&#(\\d+);")) { match ->
            match.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: match.value
        }
}
