package com.lagradost.cloudstream3.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PackageInstallerHelperTest {

    @Test
    fun computeDownloadProgressReturnsNullForUnknownOrZeroTotalSize() {
        assertNull(ApkInstaller.computeDownloadProgress(bytesRead = 1024L, totalSize = 0L))
        assertNull(ApkInstaller.computeDownloadProgress(bytesRead = 1024L, totalSize = -1L))
    }

    @Test
    fun computeDownloadProgressClampsWithinUnitInterval() {
        assertEquals(0f, ApkInstaller.computeDownloadProgress(-10L, 100L)!!, 0.0001f)
        assertEquals(0.5f, ApkInstaller.computeDownloadProgress(50L, 100L)!!, 0.0001f)
        assertEquals(1f, ApkInstaller.computeDownloadProgress(150L, 100L)!!, 0.0001f)
    }
}
