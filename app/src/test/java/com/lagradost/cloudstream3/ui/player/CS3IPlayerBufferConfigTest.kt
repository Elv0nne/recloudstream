package com.lagradost.cloudstream3.ui.player

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@UnstableApi
class CS3IPlayerBufferConfigTest {

    @Test
    fun lowRamTvFlagCapsTo32MiBAndShortBackBuffer() {
        val cfg = CS3IPlayer.computeBufferConfig(
            isTvOrEmulator = true,
            isLowRamDevice = true,
            totalRamMb = 0L,
            cacheSize = 0L,
            videoBufferMs = 0L,
        )
        assertEquals(32 * 1024 * 1024, cfg.targetBufferBytes)
        assertEquals(15_000, cfg.minBufferMs)
        assertEquals(45_000, cfg.maxBufferMs)
        assertEquals(8_000, cfg.backBufferMs)
        assertFalse(cfg.prioritizeTime)
    }

    @Test
    fun ramBoundaryAt2400MbUsesLowRamTierAnd2401MbUsesTightRamTier() {
        val at2400 = CS3IPlayer.computeBufferConfig(
            isTvOrEmulator = true,
            isLowRamDevice = false,
            totalRamMb = 2400L,
            cacheSize = 0L,
            videoBufferMs = 0L,
        )
        assertEquals(32 * 1024 * 1024, at2400.targetBufferBytes)
        assertEquals(45_000, at2400.maxBufferMs)
        assertEquals(8_000, at2400.backBufferMs)

        val at2401 = CS3IPlayer.computeBufferConfig(
            isTvOrEmulator = true,
            isLowRamDevice = false,
            totalRamMb = 2401L,
            cacheSize = 0L,
            videoBufferMs = 0L,
        )
        assertEquals(64 * 1024 * 1024, at2401.targetBufferBytes)
        assertEquals(60_000, at2401.maxBufferMs)
        assertEquals(25_000, at2401.minBufferMs)
        assertEquals(15_000, at2401.backBufferMs)
    }

    @Test
    fun ramBoundaryAt3600MbUsesTightRamTierAnd3601MbUsesHighRamTvTier() {
        val at3600 = CS3IPlayer.computeBufferConfig(
            isTvOrEmulator = true,
            isLowRamDevice = false,
            totalRamMb = 3600L,
            cacheSize = 0L,
            videoBufferMs = 0L,
        )
        assertEquals(64 * 1024 * 1024, at3600.targetBufferBytes)
        assertEquals(60_000, at3600.maxBufferMs)

        val at3601 = CS3IPlayer.computeBufferConfig(
            isTvOrEmulator = true,
            isLowRamDevice = false,
            totalRamMb = 3601L,
            cacheSize = 0L,
            videoBufferMs = 0L,
        )
        assertEquals(128 * 1024 * 1024, at3601.targetBufferBytes)
        assertEquals(75_000, at3601.maxBufferMs)
        assertEquals(30_000, at3601.minBufferMs)
        assertEquals(30_000, at3601.backBufferMs)
        assertFalse(at3601.prioritizeTime)
    }

    @Test
    fun phoneDefaultPrioritizesTimeAndUsesExoPlayerDefaults() {
        val phone = CS3IPlayer.computeBufferConfig(
            isTvOrEmulator = false,
            isLowRamDevice = true,
            totalRamMb = 2048L,
            cacheSize = 0L,
            videoBufferMs = 0L,
        )
        assertEquals(DefaultLoadControl.DEFAULT_TARGET_BUFFER_BYTES, phone.targetBufferBytes)
        assertEquals(DefaultLoadControl.DEFAULT_MAX_BUFFER_MS, phone.maxBufferMs)
        assertEquals(25_000, phone.minBufferMs)
        assertEquals(30_000, phone.backBufferMs)
        assertTrue(phone.prioritizeTime)
    }

    @Test
    fun customSmallVideoBufferClampsMinBufferAndLargeCacheClampsToIntMax() {
        val cfg = CS3IPlayer.computeBufferConfig(
            isTvOrEmulator = true,
            isLowRamDevice = true,
            totalRamMb = 1024L,
            cacheSize = Int.MAX_VALUE.toLong() + 1024L,
            videoBufferMs = 5_000L,
        )
        assertEquals(5_000, cfg.maxBufferMs)
        assertEquals(5_000, cfg.minBufferMs)
        assertTrue(cfg.minBufferMs <= cfg.maxBufferMs)
        assertEquals(Int.MAX_VALUE, cfg.targetBufferBytes)
        assertFalse(cfg.prioritizeTime)
    }
}
