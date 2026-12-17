package dev.teamoroll.android.core.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticSanitizerTest {

    @Test
    fun redactsEveryUrlQueryValue() {
        val result = DiagnosticSanitizer.sanitize(
            "GET https://cdn.example.com/episode.m3u8?token=secret123&expires=999&sig=abc failed",
        )
        assertFalse(result.contains("secret123"))
        assertFalse(result.contains("999"))
        assertFalse(result.contains("abc"))
        assertTrue(result.contains("token=<redacted>"))
        assertTrue(result.contains("expires=<redacted>"))
        assertTrue(result.contains("sig=<redacted>"))
    }

    @Test
    fun redactsAuthorizationCookieAndPasswordFields() {
        val result = DiagnosticSanitizer.sanitize(
            "Authorization: Bearer abc.def.ghi\nCookie: session=mycookie\npassword=hunter2",
        )
        assertFalse(result.contains("abc.def.ghi"))
        assertFalse(result.contains("mycookie"))
        assertFalse(result.contains("hunter2"))
        assertTrue(result.contains("<redacted>"))
    }

    @Test
    fun redactsPrivatePathsAndContentUris() {
        val result = DiagnosticSanitizer.sanitize(
            "saved /storage/emulated/0/Movies/TeAmoRoll/Anime/Season 01/Episode 01.mp4 and content://com.android.providers.media.documents/document/video%3A123",
        )
        assertFalse(result.contains("TeAmoRoll/Anime"))
        assertFalse(result.contains("video%3A123"))
        assertTrue(result.contains("<private-path>"))
        assertTrue(result.contains("content://<redacted>"))
    }

    @Test
    fun keepsOrdinaryHostsAndPublicMessages() {
        val result = DiagnosticSanitizer.sanitize("Could not reach https://storage.googleapis.com/exoplayer-test-media-0/test.mp4")
        assertEquals("Could not reach https://storage.googleapis.com/exoplayer-test-media-0/test.mp4", result)
    }

    @Test
    fun redactsLongHexKeys() {
        val token = "a".repeat(40)
        val result = DiagnosticSanitizer.sanitize("key $token")
        assertFalse(result.contains(token))
        assertTrue(result.contains("<redacted>"))
    }

    @Test
    fun stackTraceIsSanitizedAndBounded() {
        val raw = "java.lang.IllegalStateException: failed for token=secret123 at /data/user/0/app/files/x\n" +
            (1..200).joinToString("\n") { "    at com.example.Class$it.run(Class.kt:$it)" }
        val result = DiagnosticSanitizer.sanitizeStackTrace(raw)
        assertTrue(result != null)
        assertFalse(result!!.contains("secret123"))
        assertFalse(result.contains("/data/user/0"))
        assertTrue(result.lines().size <= 80)
        assertTrue(result.length <= 12_000)
    }

    @Test
    fun blankStackTraceReturnsNull() {
        assertEquals(null, DiagnosticSanitizer.sanitizeStackTrace("  \n "))
        assertEquals(null, DiagnosticSanitizer.sanitizeStackTrace(null))
    }
}
