package com.lagradost.cloudstream3.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CSPlayerEventTest {

    @Test
    fun fromValueMapsEveryDeclaredPlayerEvent() {
        CSPlayerEvent.entries.forEach { expected ->
            assertEquals(expected, CSPlayerEvent.fromValue(expected.value))
        }
    }

    @Test
    fun fromValueReturnsNullForOutOfBoundsValues() {
        assertNull(CSPlayerEvent.fromValue(-1))
        assertNull(CSPlayerEvent.fromValue(CSPlayerEvent.entries.size))
        assertNull(CSPlayerEvent.fromValue(999))
        assertNull(CSPlayerEvent.fromValue(Int.MIN_VALUE))
        assertNull(CSPlayerEvent.fromValue(Int.MAX_VALUE))
    }
}
