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
    Slider(
        value = value.coerceIn(valueRange.first, valueRange.last).toFloat(),
        onValueChange = { onValueChange(it.roundToInt().coerceIn(valueRange.first, valueRange.last)) },
        modifier = modifier,
        enabled = enabled,
        valueRange = with(valueRange) { first.toFloat()..last.toFloat() },
        steps = clampedSteps,
        onValueChangeFinished = onValueChangeFinished,
        colors = colors,
        interactionSource = interactionSource,
        thumb = thumb,
        track = track,
    )
}
