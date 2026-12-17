package dev.teamoroll.android.core.diagnostics

import java.util.Base64

/**
 * Line format for the bounded internal log file.
 * Fields are pipe-separated; free-text fields are URL-safe Base64.
 */
object DiagnosticLogCodec {
    private const val VERSION = "v1"
    private val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder: Base64.Decoder = Base64.getUrlDecoder()

    fun encode(entry: DiagnosticEntry): String {
        val safe = entry.copy(
            component = DiagnosticSanitizer.sanitize(entry.component).take(120),
            code = DiagnosticSanitizer.sanitize(entry.code).take(120),
            message = DiagnosticSanitizer.sanitize(entry.message).take(MAX_MESSAGE_CHARS),
            exceptionType = entry.exceptionType?.let { DiagnosticSanitizer.sanitize(it).take(200) },
            stackTrace = DiagnosticSanitizer.sanitizeStackTrace(entry.stackTrace),
        )
        return listOf(
            VERSION,
            safe.timestamp.toString(),
            safe.severity.name,
            safe.category.name,
            encodeField(safe.component),
            encodeField(safe.code),
            encodeField(safe.message),
            encodeField(safe.exceptionType),
            encodeField(safe.stackTrace),
        ).joinToString(FIELD_SEPARATOR)
    }

    fun decode(line: String): DiagnosticEntry? = runCatching {
        val parts = line.split(FIELD_SEPARATOR)
        if (parts.size != 9 || parts[0] != VERSION) return null
        val timestamp = parts[1].toLongOrNull() ?: return null
        val severity = DiagnosticSeverity.valueOf(parts[2])
        val category = DiagnosticCategory.valueOf(parts[3])
        val component = decodeField(parts[4]).orEmpty()
        val code = decodeField(parts[5]).orEmpty()
        val message = decodeField(parts[6]).orEmpty()
        val exceptionType = decodeField(parts[7])?.takeIf { it.isNotBlank() }
        val stackTrace = decodeField(parts[8])?.takeIf { it.isNotBlank() }
        DiagnosticEntry(
            timestamp = timestamp,
            severity = severity,
            category = category,
            component = component,
            code = code,
            message = message,
            exceptionType = exceptionType,
            stackTrace = stackTrace,
        )
    }.getOrNull()

    private fun encodeField(value: String?): String =
        if (value.isNullOrBlank()) EMPTY_FIELD else encoder.encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun decodeField(value: String): String? =
        if (value == EMPTY_FIELD) null else String(decoder.decode(value), Charsets.UTF_8)

    private const val FIELD_SEPARATOR = "|"
    private const val EMPTY_FIELD = "-"
    private const val MAX_MESSAGE_CHARS = 2_000
}
