package com.lagradost.cloudstream3.utils.downloader

import com.lagradost.cloudstream3.USER_AGENT
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadUtilsTest {

    @Test
    fun `computeBitmapCacheMaxKb respects 4MB floor and 16MB ceiling`() {
        // Tiny heap (32 MB) -> floored at 4 MB (4096 KB)
        assertEquals(4 * 1024, DownloadUtils.computeBitmapCacheMaxKb(32L * 1024L * 1024L))
        // Mid heap (128 MB) -> 1/16 = 8 MB (8192 KB)
        assertEquals(8 * 1024, DownloadUtils.computeBitmapCacheMaxKb(128L * 1024L * 1024L))
        // Large heap (512 MB, e.g. largeHeap=true on Android TV) -> capped at 16 MB (16384 KB)
        assertEquals(16 * 1024, DownloadUtils.computeBitmapCacheMaxKb(512L * 1024L * 1024L))
    }

    @Test
    fun `buildImageNetworkHeaders sets default User-Agent when headers are null`() {
        val headers = DownloadUtils.buildImageNetworkHeaders(null)
        assertEquals(USER_AGENT, headers["User-Agent"])
    }

    @Test
    fun `buildImageNetworkHeaders forwards custom headers and allows User-Agent override`() {
        val headers = DownloadUtils.buildImageNetworkHeaders(
            mapOf(
                "Referer" to "https://example.com/",
                "Authorization" to "Bearer token123",
                "User-Agent" to "CustomAgent/1.0",
            )
        )
        assertEquals("https://example.com/", headers["Referer"])
        assertEquals("Bearer token123", headers["Authorization"])
        assertEquals("CustomAgent/1.0", headers["User-Agent"])
    }
}
