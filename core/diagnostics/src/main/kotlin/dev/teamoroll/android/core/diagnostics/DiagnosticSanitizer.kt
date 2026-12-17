package dev.teamoroll.android.core.diagnostics

/**
 * Removes secrets and private values before a diagnostic event is stored or copied.
 *
 * Rules:
 * - every URL query parameter value is redacted (signed stream URLs, tokens, keys),
 * - Authorization, Cookie, password, token, API key and secret fields are redacted,
 * - Bearer/Basic credentials are redacted,
 * - private file paths and content URIs are hidden,
 * - long hex strings that look like keys or signatures are redacted.
 */
object DiagnosticSanitizer {
    private const val REDACTED = "<redacted>"
    private const val PRIVATE_PATH = "<private-path>"

    private val queryValue = Regex("""([?&][A-Za-z0-9_.\-\[\]]+=)[^&#\s"']*""")
    private val headerValue = Regex(
        """(?i)\b(authorization|proxy-authorization|cookie|set-cookie|x-api-key|api-key|password|passwd|pwd|token|access_token|refresh_token|id_token|secret|client_secret|session)\s*:\s*([^\r\n,;]+)""",
    )
    private val bearerOrBasic = Regex("""(?i)\b(Bearer|Basic)\s+[A-Za-z0-9._~+/=-]{4,}""")
    private val sensitivePair = Regex(
        """(?i)\b(password|passwd|pwd|token|access_token|refresh_token|id_token|api_key|apikey|secret|client_secret|authorization|cookie|session|sig|signature)\s*=\s*([^&\s,;]+)""",
    )
    private val contentUri = Regex("""(?i)content://[^\s,;)\]]+""")
    private val privatePath = Regex(
        """(?i)(?<![/\w])(?:file://)?/(?:data|storage|sdcard|mnt|home|Users|var/mobile|private)(?:/[^\s,;:)\]]*)?""",
    )
    private val longHex = Regex("""\b[a-fA-F0-9]{32,}\b""")

    fun sanitize(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        var text = raw
        text = contentUri.replace(text, "content://<redacted>")
        text = queryValue.replace(text) { match -> "${match.groupValues[1]}$REDACTED" }
        text = headerValue.replace(text) { match -> "${match.groupValues[1]}: $REDACTED" }
        text = bearerOrBasic.replace(text, "$1 $REDACTED")
        text = sensitivePair.replace(text) { match -> "${match.groupValues[1]}=$REDACTED" }
        text = privatePath.replace(text, PRIVATE_PATH)
        text = longHex.replace(text, REDACTED)
        return text
    }

    fun sanitizeStackTrace(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val lines = sanitize(raw)
            .lineSequence()
            .map { it.trimEnd() }
            .filter { it.isNotBlank() }
            .take(MAX_STACK_LINES)
            .toList()
        if (lines.isEmpty()) return null
        return lines.joinToString("\n").take(MAX_STACK_CHARS)
    }

    private const val MAX_STACK_LINES = 80
    private const val MAX_STACK_CHARS = 12_000
}
