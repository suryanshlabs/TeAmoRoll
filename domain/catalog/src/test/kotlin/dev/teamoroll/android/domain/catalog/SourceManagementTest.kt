package dev.teamoroll.android.domain.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceManagementTest {

    private val tenrai = ProviderInfo(
        id = "tenrai",
        displayName = "Tenrai",
        attribution = "Public REST catalogue",
        enabled = true,
    )
    private val kitsu = ProviderInfo(
        id = "kitsu",
        displayName = "Kitsu",
        attribution = "Public JSON:API catalogue",
        enabled = true,
    )
    private val jikan = ProviderInfo(
        id = "jikan",
        displayName = "Jikan (not available)",
        attribution = "Retired",
        enabled = false,
        available = false,
        defaultEnabled = false,
        note = "Discontinued",
    )
    private val all = listOf(tenrai, kitsu, jikan)

    @Test
    fun disabledSourcesAreNeverEligible() {
        val eligible = CatalogSourceSelection.eligible(all, setOf("kitsu"), sourceId = null)
        assertEquals(listOf("kitsu"), eligible.map { it.id })
    }

    @Test
    fun unavailableRetiredSourceCanNeverBecomeEligible() {
        val eligible = CatalogSourceSelection.eligible(all, setOf("tenrai", "kitsu", "jikan"), sourceId = "jikan")
        assertTrue(eligible.isEmpty())
        assertTrue(CatalogSourceSelection.isUnavailable(all, "jikan"))
    }

    @Test
    fun specificSourceIsChosenOnlyWhenEnabled() {
        val eligible = CatalogSourceSelection.eligible(all, setOf("tenrai", "kitsu"), sourceId = "tenrai")
        assertEquals(listOf("tenrai"), eligible.map { it.id })
        assertNull(CatalogSourceSelection.rejectionMessage(all, setOf("tenrai", "kitsu"), "tenrai"))
    }

    @Test
    fun disabledSpecificSourceGetsAClearMessage() {
        val message = CatalogSourceSelection.rejectionMessage(all, setOf("tenrai"), "kitsu")
        assertNotNull(message)
        assertTrue(message!!.contains("Kitsu"))
        assertTrue(message!!.contains("turned off"))
    }

    @Test
    fun noEnabledLibraryGetsAClearMessage() {
        val message = CatalogSourceSelection.rejectionMessage(all, emptySet(), null)
        assertNotNull(message)
        assertTrue(message!!.contains("No metadata library is enabled"))
    }

    @Test
    fun unknownSourceIsRejected() {
        val message = CatalogSourceSelection.rejectionMessage(all, setOf("tenrai"), "ghost")
        assertNotNull(message)
        assertTrue(message!!.contains("not installed"))
    }

    @Test
    fun failureIsRecordedAndClearedAfterSuccess() {
        val failed = ProviderHealth.record(emptyMap(), listOf("tenrai"), mapOf("kitsu" to "HTTP 503"))
        assertEquals("HTTP 503", ProviderHealth.messageFor(failed, "kitsu"))
        assertNull(ProviderHealth.messageFor(failed, "tenrai"))

        val recovered = ProviderHealth.record(failed, listOf("kitsu"), emptyMap())
        assertTrue(recovered.isEmpty())
    }

    @Test
    fun previousFailuresSurviveWhenProviderWasNotQueried() {
        val first = mapOf("kitsu" to "Timed out")
        val next = ProviderHealth.record(first, listOf("tenrai"), emptyMap())
        assertEquals("Timed out", next["kitsu"])
        assertFalse(next.containsKey("tenrai"))
    }

    @Test
    fun blankFailureMessageGetsAFallback() {
        val next = ProviderHealth.record(emptyMap(), emptyList(), mapOf("tenrai" to "  "))
        assertEquals("Request failed", next["tenrai"])
    }
}
