package dev.teamoroll.android.core.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TeAmoDestinationsTest {

    @Test
    fun fiveBottomDestinationsInOrder() {
        assertEquals(listOf("home", "search", "downloads", "library", "settings"), TeAmoDestinations.bottomDestinations)
        assertEquals(5, TeAmoDestinations.bottomDestinations.size)
    }

    @Test
    fun detailAndPlayerRoutesEncodeArguments() {
        assertEquals("anime/42", TeAmoDestinations.details(42L))
        assertEquals("player/42/7", TeAmoDestinations.player(42L, 7))
        assertEquals("player/42/1", TeAmoDestinations.player(42L))
    }

    @Test
    fun searchRouteEncodesGenre() {
        assertEquals("search", TeAmoDestinations.search())
        assertEquals("search", TeAmoDestinations.search(null))
        assertEquals("search?genre=Sci-Fi", TeAmoDestinations.search("Sci-Fi"))
        assertEquals("search?genre=Slice%20of%20Life", TeAmoDestinations.search("Slice of Life"))
    }

    @Test
    fun settingsSubRoutesAreStable() {
        assertEquals("settings/sources", TeAmoDestinations.MANAGED_SOURCES)
        assertEquals("settings/logs", TeAmoDestinations.DIAGNOSTICS)
        assertEquals("settings/libraries", TeAmoDestinations.MANAGED_LIBRARIES)
        assertEquals("settings/licenses", TeAmoDestinations.LICENSES)
    }

    @Test
    fun localPlayerRouteEncodesUriAndTitle() {
        val route = TeAmoDestinations.localPlayer("content://media/external/video/1", "My Clip & More")
        assertTrue(route.startsWith("player/local?uri="))
        assertTrue(route.contains("content%3A%2F%2Fmedia%2Fexternal%2Fvideo%2F1"))
        assertTrue(route.contains("title=My%20Clip%20%26%20More"))
        assertFalse(route.contains(" "))
    }
}
