package com.lagradost.cloudstream3.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class LoudnessBoostHelperTest {

    @Test
    fun `releases enhancer whenever volume is at or below 100 percent`() {
        assertEquals(
            LoudnessBoostAction.Release,
            resolveLoudnessBoost(volume = 1.0f, activeSessionId = 42, currentSessionId = 42),
        )
        assertEquals(
            LoudnessBoostAction.Release,
            resolveLoudnessBoost(volume = 0.5f, activeSessionId = 42, currentSessionId = 42),
        )
    }

    @Test
    fun `reports unavailable when audio session is null, unset (0), or error (-1)`() {
        assertEquals(
            LoudnessBoostAction.Unavailable,
            resolveLoudnessBoost(volume = 1.5f, activeSessionId = 0, currentSessionId = null),
        )
        assertEquals(
            LoudnessBoostAction.Unavailable,
            resolveLoudnessBoost(volume = 1.5f, activeSessionId = 0, currentSessionId = AUDIO_SESSION_ID_UNSET),
        )
        assertEquals(
            LoudnessBoostAction.Unavailable,
            resolveLoudnessBoost(volume = 1.5f, activeSessionId = 0, currentSessionId = AUDIO_SESSION_ID_ERROR),
        )
    }

    @Test
    fun `updates existing enhancer gain when audio session id is unchanged`() {
        assertEquals(
            LoudnessBoostAction.UpdateGain(gainMb = 500),
            resolveLoudnessBoost(volume = 1.5f, activeSessionId = 42, currentSessionId = 42),
        )
    }

    @Test
    fun `recreates enhancer when ExoPlayer switches to a new audio session id`() {
        assertEquals(
            LoudnessBoostAction.Recreate(sessionId = 99, gainMb = 750),
            resolveLoudnessBoost(volume = 1.75f, activeSessionId = 42, currentSessionId = 99),
        )
        assertEquals(
            LoudnessBoostAction.Recreate(sessionId = 17, gainMb = 1000),
            resolveLoudnessBoost(volume = 2.0f, activeSessionId = AUDIO_SESSION_ID_UNSET, currentSessionId = 17),
        )
    }

    @Test
    fun `clamps extreme boost gain to MAX_LOUDNESS_BOOST_MB`() {
        assertEquals(
            LoudnessBoostAction.UpdateGain(gainMb = MAX_LOUDNESS_BOOST_MB),
            resolveLoudnessBoost(volume = 5.0f, activeSessionId = 42, currentSessionId = 42),
        )
    }
}
