package dev.teamoroll.android.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNamesTest {

    @Test
    fun rootFolderUsesNewBrandName() {
        assertEquals("TeAmoRoll", FileNames.ROOT_FOLDER)
    }

    @Test
    fun animeAndSeasonFoldersAreBuiltForSeries() {
        val segments = FileNames.exportFolderSegments(
            animeTitle = "Demon Slayer: Kimetsu no Yaiba",
            seasonNumber = 2,
            isMovie = false,
        )
        assertEquals(listOf("Demon Slayer Kimetsu no Yaiba", "Season 02"), segments)
    }

    @Test
    fun movieUsesAnimeFolderWithoutSeasonFolder() {
        val segments = FileNames.exportFolderSegments("A Silent Voice", 1, isMovie = true)
        assertEquals(listOf("A Silent Voice"), segments)
    }

    @Test
    fun pathTraversalIsRemoved() {
        val sanitized = FileNames.sanitizeSegment("../../etc/passwd")
        assertFalse(sanitized.contains("/"))
        assertFalse(sanitized.contains(".."))
        assertEquals("passwd", sanitized.trim().split(" ").last())
        assertEquals("Untitled", FileNames.sanitizeSegment("  ..  "))
        assertEquals("Untitled", FileNames.sanitizeSegment("   "))
    }

    @Test
    fun invalidCharactersAreReplaced() {
        assertEquals("A B C D", FileNames.sanitizeSegment("A/B\\C:D"))
        assertEquals("What a title", FileNames.sanitizeSegment("What? a*title"))
    }

    @Test
    fun longNamesAreTruncated() {
        val name = "A".repeat(200)
        assertEquals(80, FileNames.sanitizeSegment(name).length)
    }

    @Test
    fun episodeFileNamesArePadded() {
        assertEquals("Episode 01.mp4", FileNames.exportFileName(isMovie = false, episodeNumber = 1, extension = "mp4"))
        assertEquals("Episode 12.mkv", FileNames.exportFileName(isMovie = false, episodeNumber = 12, extension = "mkv"))
        assertEquals("Episode 05.webm", FileNames.exportFileName(isMovie = false, episodeNumber = 5, extension = "webm"))
        assertEquals("Movie.mp4", FileNames.exportFileName(isMovie = true, episodeNumber = 7, extension = "mp4"))
    }

    @Test
    fun extensionComesFromMimeUrlOrDisplayName() {
        assertEquals("mkv", FileNames.exportExtension("video/x-matroska", "https://cdn.example.com/video.mp4"))
        assertEquals("webm", FileNames.exportExtension(null, "https://cdn.example.com/video.webm?token=1"))
        assertEquals("mov", FileNames.exportExtension(null, null, "clip.mov"))
        assertEquals("mp4", FileNames.exportExtension(null, "https://cdn.example.com/stream", null))
        assertEquals("m3u8", FileNames.exportExtension("application/x-mpegURL", "https://cdn.example.com/master"))
        assertEquals("mpd", FileNames.exportExtension("application/dash+xml", "https://cdn.example.com/manifest"))
    }

    @Test
    fun segmentedMimeTypesAreDetected() {
        assertTrue(FileNames.isSegmentedMime("application/x-mpegURL"))
        assertTrue(FileNames.isSegmentedMime("application/vnd.apple.mpegurl"))
        assertTrue(FileNames.isSegmentedMime("application/dash+xml"))
        assertFalse(FileNames.isSegmentedMime("video/mp4"))
        assertFalse(FileNames.isSegmentedMime(null))
    }
}
