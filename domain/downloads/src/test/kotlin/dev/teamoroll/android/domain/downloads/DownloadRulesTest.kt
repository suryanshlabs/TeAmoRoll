package dev.teamoroll.android.domain.downloads

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadRulesTest {

    @Test
    fun enoughSpaceNeedsFileSizePlusSafetyMargin() {
        val file = 100L * 1024 * 1024
        assertTrue(DownloadRules.hasEnoughSpace(file + DownloadRules.SAFETY_MARGIN_BYTES, file))
        assertFalse(DownloadRules.hasEnoughSpace(file + DownloadRules.SAFETY_MARGIN_BYTES - 1, file))
    }

    @Test
    fun unknownSizeStillNeedsSafetyMargin() {
        assertFalse(DownloadRules.hasEnoughSpace(1024L, null))
        assertTrue(DownloadRules.hasEnoughSpace(DownloadRules.SAFETY_MARGIN_BYTES, null))
    }

    @Test
    fun urlKindsAreClassified() {
        assertTrue(DownloadRules.isHttpUrl("https://example.com/video.mp4"))
        assertTrue(DownloadRules.isHttpUrl("http://example.com/video.mp4"))
        assertFalse(DownloadRules.isHttpUrl("content://media/1"))
        assertFalse(DownloadRules.isHttpUrl("file:///sdcard/video.mp4"))
        assertTrue(DownloadRules.isContentUri("content://media/external/video/1"))
        assertFalse(DownloadRules.isContentUri("https://example.com"))
    }

    @Test
    fun downloadStateMachineAllowsOnlySensibleTransitions() {
        assertTrue(DownloadRules.isAllowedTransition("QUEUED", "DOWNLOADING"))
        assertTrue(DownloadRules.isAllowedTransition("DOWNLOADING", "COMPLETED"))
        assertTrue(DownloadRules.isAllowedTransition("DOWNLOADING", "PAUSED"))
        assertTrue(DownloadRules.isAllowedTransition("PAUSED", "QUEUED"))
        assertTrue(DownloadRules.isAllowedTransition("FAILED", "DOWNLOADING"))
        assertTrue(DownloadRules.isAllowedTransition("DOWNLOADING", "CANCELED"))
        assertFalse(DownloadRules.isAllowedTransition("COMPLETED", "DOWNLOADING"))
        assertFalse(DownloadRules.isAllowedTransition("CANCELED", "DOWNLOADING"))
        assertFalse(DownloadRules.isAllowedTransition("QUEUED", "COMPLETED"))
        assertFalse(DownloadRules.isAllowedTransition("PAUSED", "COMPLETED"))
    }
}
