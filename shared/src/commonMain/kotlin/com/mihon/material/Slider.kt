package com.mihon.material

import androidx.annotation.IntRange
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Computes Material3 Slider `steps` (number of intermediate stops between endpoints)
 * for an [IntProgression], safely clamped to >= 0.
 */
fun defaultSliderSteps(valueRange: IntProgression): Int {
    val step = abs(valueRange.step).coerceAtLeast(1)
    val span = valueRange.last - valueRange.first
    if (span <= 0) return 0
    return ((span / step) - 1).coerceAtLeast(0)
}

/**
 * Computes the exact discrete integer tick stops matching Material3's `stepsToTickFractions(steps)`
 * when [steps] > 0, or returns an empty array when continuous ([steps] <= 0).
 */
fun sliderTickValues(valueRange: IntProgression, steps: Int): IntArray {
    val first = valueRange.first
    val last = valueRange.last
    val span = last - first
    if (span <= 0) return intArrayOf(first)
    if (steps <= 0) return IntArray(0)
    val intervals = steps + 1
    return IntArray(steps + 2) { index ->
        (first + (span.toFloat() * index / intervals)).roundToInt().coerceIn(first, last)
    }
}

/**
 * Snaps [value] into [valueRange], aligning to the nearest Material3 tick when [steps] > 0.
 */
fun snapSliderValue(value: Int, valueRange: IntProgression, steps: Int): Int {
    val first = valueRange.first
    val last = valueRange.last
    if (last <= first) return first
    val clamped = value.coerceIn(first, last)
    if (steps <= 0) return clamped
    val ticks = sliderTickValues(valueRange, steps)
    var best = ticks[0]
    var bestDist = abs(clamped - best)
    for (i in 1 until ticks.size) {
        val candidate = ticks[i]
        val dist = abs(clamped - candidate)
        if (dist < bestDist) {
            best = candidate
            bestDist = dist
        }
    }
    return best
}

/**
 * Steps [current] by [deltaSteps] discrete ticks (matching Material3's tick positions when
 * [steps] > 0) or by `deltaSteps * abs(valueRange.step)` when continuous ([steps] == 0).
 * Non-tick starting values cleanly step to the next tick strictly in the requested direction
 * without skipping an extra stop or jumping backwards.
 */
fun stepSliderValue(
    current: Int,
    valueRange: IntProgression,
    steps: Int,
    deltaSteps: Int,
): Int {
    val first = valueRange.first
    val last = valueRange.last
    if (last <= first) return first
    val base = current.coerceIn(first, last)
    if (deltaSteps == 0) return base

    if (steps > 0) {
        val ticks = sliderTickValues(valueRange, steps)
        if (ticks.isEmpty()) return base
        return if (deltaSteps > 0) {
            val nextIdx = ticks.indexOfFirst { it > base }
            if (nextIdx == -1) {
                ticks.last()
            } else {
                ticks[(nextIdx + deltaSteps - 1).coerceAtMost(ticks.lastIndex)]
            }
        } else {
            val prevIdx = ticks.indexOfLast { it < base }
            if (prevIdx == -1) {
                ticks.first()
            } else {
                ticks[(prevIdx + deltaSteps + 1).coerceAtLeast(0)]
            }
        }
    }

    val rangeStep = abs(valueRange.step).coerceAtLeast(1)
    val deltaLong = deltaSteps.toLong() * rangeStep.toLong()
    return (base.toLong() + deltaLong).coerceIn(first.toLong(), last.toLong()).toInt()
}

@Composable
fun Slider(
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: IntProgression = 0..1,
    @IntRange(from = 0) steps: Int = defaultSliderSteps(valueRange),
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors = SliderDefaults.colors(),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    thumb: @Composable (SliderState) -> Unit = {
        SliderDefaults.Thumb(
            interactionSource = interactionSource,
            colors = colors,
            enabled = enabled,
            thumbSize = DpSize(4.0.dp, 34.0.dp)
        )
    },
    track: @Composable (SliderState) -> Unit = { sliderState ->
        SliderDefaults.Track(
            modifier = Modifier.height(10.dp),
            colors = colors,
            enabled = enabled,
            sliderState = sliderState
        )
    },
) {
    val clampedSteps = steps.coerceAtLeast(0)
    val floatRange = remember(valueRange.first, valueRange.last) {
        valueRange.first.toFloat()..valueRange.last.toFloat()
    }
    Slider(
        value = value.coerceIn(valueRange.first, valueRange.last).toFloat(),
        onValueChange = { onValueChange(it.roundToInt().coerceIn(valueRange.first, valueRange.last)) },
        modifier = modifier,
        enabled = enabled,
        valueRange = floatRange,
        steps = clampedSteps,
        onValueChangeFinished = onValueChangeFinished,
        colors = colors,
        interactionSource = interactionSource,
        thumb = thumb,
        track = track,
    )
}
