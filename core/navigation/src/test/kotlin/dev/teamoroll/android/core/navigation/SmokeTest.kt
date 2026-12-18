package dev.teamoroll.android.core.navigation

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class SmokeTest {

    @Test
    fun coldStartSmokeTest() {
        // Verify bottom navigations are in expected order (cold start)
        val destinations = TeAmoDestinations.bottomDestinations
        assertEquals(5, destinations.size)
        assertEquals(TeAmoDestinations.HOME, destinations[0])
        assertEquals(TeAmoDestinations.DISCOVER, destinations[1])
        assertEquals(TeAmoDestinations.LIBRARY, destinations[2])
        assertEquals(TeAmoDestinations.DOWNLOADS, destinations[3])
        assertEquals(TeAmoDestinations.MORE, destinations[4])
    }

    @Test
    fun navigationSmokeTest() {
        // Verify all key navigation destinations are accessible
        assertEquals(TeAmoDestinations.HOME, "home")
        assertEquals(TeAmoDestinations.DISCOVER, "discover")
        assertEquals(TeAmoDestinations.LIBRARY, "library")
        assertEquals(TeAmoDestinations.DOWNLOADS, "downloads")
        assertEquals(TeAmoDestinations.MORE, "more")

        // Verify more menu destinations (10 total per Phase 1 verification)
        assertEquals(10, TeAmoDestinations.moreMenuDestinations.size)

        // Verify category routes exist and are valid (non-empty strings)
        val animeRoute = TeAmoDestinations.discoverCategory("Anime")
        val mangaRoute = TeAmoDestinations.discoverCategory("Manga")
        assertTrue(animeRoute != "")
        assertTrue(mangaRoute != "")
    }

    @Test
    fun settingsSmokeTest() {
        // Verify settings navigation paths (Phase 1 verification)
        assertEquals(TeAmoDestinations.DIAGNOSTICS, "settings/logs")
        assert(TeAmoDestinations.MODULES.startsWith("more/"))
        assert(TeAmoDestinations.SOURCE_REPOSITORIES.startsWith("more/"))
        assert(TeAmoDestinations.BROWSER.startsWith("more/"))
        assert(TeAmoDestinations.DNS_PRIVACY.startsWith("more/"))
        assert(TeAmoDestinations.PERMISSIONS.startsWith("more/"))
        assert(TeAmoDestinations.DATA_STORAGE.startsWith("more/"))
        assert(TeAmoDestinations.ABOUT.startsWith("more/"))
        assert(TeAmoDestinations.LICENSES.startsWith("settings/"))
    }
}
