package dev.teamoroll.android.core.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TeAmoDestinationsTest {

    @Test
    fun bottomDestinationsInOrder() {
        assertEquals(
            listOf(
                "home",
                "discover/category/anime-web",
                "discover/category/anime-scraper",
                "discover/category/anime-api",
                "discover/category/manga",
                "discover/category/manhwa",
                "discover/category/manhwa-18",
                "discover/category/light-novel",
                "more",
            ),
            TeAmoDestinations.bottomDestinations,
        )
        assertEquals(9, TeAmoDestinations.bottomDestinations.size)
    }

    @Test
    fun moreMenuDestinationsAreStable() {
        assertEquals("more/modules", TeAmoDestinations.MODULES)
        assertEquals("more/source-repositories", TeAmoDestinations.SOURCE_REPOSITORIES)
        assertEquals("more/browser", TeAmoDestinations.BROWSER)
        assertEquals("more/dns-privacy", TeAmoDestinations.DNS_PRIVACY)
        assertEquals("more/permissions", TeAmoDestinations.PERMISSIONS)
        assertEquals("more/data-storage", TeAmoDestinations.DATA_STORAGE)
        assertEquals("settings/logs", TeAmoDestinations.DIAGNOSTICS)
        assertEquals("more/about", TeAmoDestinations.ABOUT)
        assertEquals("settings/licenses", TeAmoDestinations.LICENSES)
        assertEquals(10, TeAmoDestinations.moreMenuDestinations.size)
    }

    @Test
    fun detailAndPlayerRoutesEncodeArguments() {
        assertEquals("anime/42", TeAmoDestinations.details(42L))
        assertEquals("player/42/7", TeAmoDestinations.player(42L, 7))
        assertEquals("player/42/1", TeAmoDestinations.player(42L))
    }

    @Test
    fun discoverSearchRouteEncodesQuery() {
        assertEquals("discover", TeAmoDestinations.discover())
        assertEquals("discover", TeAmoDestinations.discoverSearch())
        assertEquals("discover", TeAmoDestinations.discoverSearch(null))
        assertEquals("discover/search?query=Sci-Fi", TeAmoDestinations.discoverSearch("Sci-Fi"))
        assertEquals("discover/search?query=Slice%20of%20Life", TeAmoDestinations.discoverSearch("Slice of Life"))
    }

    @Test
    fun discoverCategoryRouteEncodesCategory() {
        assertEquals("discover/category/Anime", TeAmoDestinations.discoverCategory("Anime"))
        assertEquals("discover/category/Manga", TeAmoDestinations.discoverCategory("Manga"))
    }

    @Test
    fun everyDiscoverTileCategoryHasAConcreteRoute() {
        val expected = listOf(
            "watch", "read", "manga", "manhwa", "manhwa-18", "manhua",
            "webtoon", "comics", "light-novel", "web", "anime-web",
            "anime-scraper", "anime-api", "live-tv",
        )
        assertEquals(expected, TeAmoDestinations.CATEGORY_IDS)
        assertEquals(expected.size, TeAmoDestinations.CATEGORY_IDS.toSet().size)
        for (categoryId in TeAmoDestinations.CATEGORY_IDS) {
            val route = TeAmoDestinations.categoryRoute(categoryId)
            assertEquals("discover/category/$categoryId", route)
            assertFalse(route.contains("{"))
            assertFalse(route.contains("}"))
        }
    }

    @Test
    fun webBrowserRouteEncodesUrl() {
        assertEquals("web/browser", TeAmoDestinations.webBrowser())
        val route = TeAmoDestinations.webBrowser("https://example.com")
        assertTrue(route.startsWith("web/browser?url="))
        assertTrue(route.contains("https%3A%2F%2Fexample.com"))
        assertFalse(route.contains(" "))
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
