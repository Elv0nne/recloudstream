package com.mihon.material

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class SliderStepMathTest {
    @Test
    fun seekDurationRange_producesExact5SecondTicks() {
        val ticks = sliderTickValues(5..60, steps = 10)
        assertContentEquals(
            intArrayOf(5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55, 60),
            ticks
        )
    }

    @Test
    fun stepSliderValue_seekDuration_stepsCleanlyForwardAndBackward() {
        val range = 5..60
        val steps = 10

        assertEquals(10, stepSliderValue(5, range, steps, +1))
        assertEquals(15, stepSliderValue(10, range, steps, +1))
        assertEquals(60, stepSliderValue(55, range, steps, +1))
        assertEquals(60, stepSliderValue(60, range, steps, +1))

        assertEquals(55, stepSliderValue(60, range, steps, -1))
        assertEquals(10, stepSliderValue(15, range, steps, -1))
        assertEquals(5, stepSliderValue(10, range, steps, -1))
        assertEquals(5, stepSliderValue(5, range, steps, -1))
    }

    @Test
    fun stepSliderValue_legacyNonTickValues_stepToAdjacentTickWithoutSkipping() {
        val range = 5..60
        val steps = 10

        // Users who saved 12s or 7s before steps=10 was enabled should step to nearest next/prev tick
        assertEquals(15, stepSliderValue(12, range, steps, +1))
        assertEquals(10, stepSliderValue(12, range, steps, -1))
        assertEquals(10, stepSliderValue(7, range, steps, +1))
        assertEquals(5, stepSliderValue(7, range, steps, -1))
        assertEquals(60, stepSliderValue(58, range, steps, +1))
        assertEquals(55, stepSliderValue(58, range, steps, -1))

        // Multi-step page jumps from a non-tick value
        assertEquals(20, stepSliderValue(12, range, steps, +2))
        assertEquals(5, stepSliderValue(12, range, steps, -2))
    }

    @Test
    fun stepSliderValue_outOfRangeInputs_clampSafely() {
        val range = 5..60
        val steps = 10

        assertEquals(10, stepSliderValue(0, range, steps, +1))
        assertEquals(5, stepSliderValue(0, range, steps, -1))
        assertEquals(60, stepSliderValue(120, range, steps, +1))
        assertEquals(55, stepSliderValue(120, range, steps, -1))
        assertEquals(5, stepSliderValue(0, range, steps, 0))
        assertEquals(60, stepSliderValue(120, range, steps, 0))
    }

    @Test
    fun stepSliderValue_otherAppSliders_matchExpectedIntervals() {
        // Auto skip countdown: 0..10 with default steps (9) -> 1s increments
        assertEquals(9, defaultSliderSteps(0..10))
        assertEquals(6, stepSliderValue(5, 0..10, defaultSliderSteps(0..10), +1))
        assertEquals(4, stepSliderValue(5, 0..10, defaultSliderSteps(0..10), -1))

        // Subtitles elevation: 0..400, steps = 39 -> 10 unit increments
        assertEquals(20, stepSliderValue(10, 0..400, 39, +1))
        assertEquals(0, stepSliderValue(10, 0..400, 39, -1))

        // Chromecast font scale: 75..150, steps = 14 -> 5 unit increments
        assertEquals(105, stepSliderValue(100, 75..150, 14, +1))
        assertEquals(95, stepSliderValue(100, 75..150, 14, -1))

        // Background radius: 0..50, steps = 9 -> 5 unit increments
        assertEquals(15, stepSliderValue(10, 0..50, 9, +1))
        assertEquals(5, stepSliderValue(10, 0..50, 9, -1))
    }

    @Test
    fun stepSliderValue_nonDivisibleSteps_matchesMaterial3RoundedTicks() {
        // 0..10 with steps=2 -> fractions 0, 1/3, 2/3, 1 -> rounded ticks 0, 3, 7, 10
        assertContentEquals(intArrayOf(0, 3, 7, 10), sliderTickValues(0..10, steps = 2))
        assertEquals(3, stepSliderValue(0, 0..10, 2, +1))
        assertEquals(7, stepSliderValue(3, 0..10, 2, +1))
        assertEquals(10, stepSliderValue(7, 0..10, 2, +1))
        assertEquals(7, stepSliderValue(10, 0..10, 2, -1))
        assertEquals(3, stepSliderValue(7, 0..10, 2, -1))
        assertEquals(0, stepSliderValue(3, 0..10, 2, -1))
    }

    @Test
    fun stepSliderValue_continuousAndCustomStepProgressions() {
        // steps = 0 (continuous) with step = 1
        assertEquals(11, stepSliderValue(10, 5..60, steps = 0, deltaSteps = +1))
        assertEquals(9, stepSliderValue(10, 5..60, steps = 0, deltaSteps = -1))

        // steps = 0 with explicit IntProgression step = 5
        val progression = 5..60 step 5
        assertEquals(15, stepSliderValue(10, progression, steps = 0, deltaSteps = +1))
        assertEquals(5, stepSliderValue(10, progression, steps = 0, deltaSteps = -1))
        assertEquals(10, defaultSliderSteps(progression))
    }

    @Test
    fun snapSliderValue_andDegenerateRanges() {
        assertEquals(10, snapSliderValue(12, 5..60, steps = 10))
        assertEquals(15, snapSliderValue(13, 5..60, steps = 10))
        assertEquals(5, snapSliderValue(0, 5..60, steps = 10))
        assertEquals(60, snapSliderValue(99, 5..60, steps = 10))

        // Degenerate single-point range
        assertEquals(5, snapSliderValue(10, 5..5, steps = 0))
        assertEquals(5, stepSliderValue(5, 5..5, steps = 0, deltaSteps = +1))
        assertEquals(0, defaultSliderSteps(5..5))
    }
}
