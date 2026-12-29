package com.lagradost.cloudstream4.compose.colorpicker

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import kotlin.math.*

/**
 * A ring color picker that allows the user to select a hue by rotating a handle around the ring. The ring is
 * a continuous gradient of colors from red to red.
 *
 * To be able to also control the saturation, use the [CircularColorPicker] composable.
 *
 * @param color The current color
 * @param onColorChange Callback that is called when the color changes
 * @param modifier The modifier to be applied to the color picker
 * @param interactionSource The interaction source for the color picker
 * @param ringStrokeWidth The width of the ring
 * @param thumb The composable that is used to draw the thumb
 * @param onColorChangeFinished Callback that is called when the user finishes changing the color
 *
 * @see CircularColorPicker
 * @see SquareColorPicker
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RingColorPicker(
    color: () -> HsvColor,
    onColorChange: (HsvColor) -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    ringStrokeWidth: Dp = 16.dp,
    thumb: @Composable () -> Unit = {
        ColorPickerDefaults.Thumb(Color.hsv(color().hue, 1f, 1f), interactionSource)
    },
    onColorChangeFinished: () -> Unit = {}
) {
    RingColorPicker(
        hue = { color().hue },
        onHueChange = { hue -> onColorChange(color().copy(hue = hue)) },
        modifier = modifier,
        interactionSource = interactionSource,
        ringStrokeWidth = ringStrokeWidth,
        thumb = thumb,
        onColorChangeFinished = onColorChangeFinished
    )
}

/**
 * A ring color picker that allows the user to select a hue by rotating a handle around the ring. The ring is
 * a continuous gradient of colors from red to red.
 *
 * To be able to also control the saturation, use the [CircularColorPicker] composable.
 *
 * @param hue The hue of the color
 * @param saturation The saturation of the color
 * @param value The value of the color
 * @param onHueChange Callback that is called when the hue changes
 * @param modifier The modifier to be applied to the color picker
 * @param interactionSource The interaction source for the color picker
 * @param ringStrokeWidth The width of the ring
 * @param thumb The composable that is used to draw the thumb
 * @param onColorChangeFinished Callback that is called when the user finishes changing the color
 *
 * @see CircularColorPicker
 * @see SquareColorPicker
 */
@Composable
fun RingColorPicker(
    hue: () -> Float,
    modifier: Modifier = Modifier,
    saturation: () -> Float = { 1f },
    value: () -> Float = { 1f },
    onHueChange: (Float) -> Unit,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    ringStrokeWidth: Dp = 16.dp,
    thumb: @Composable () -> Unit = {
        ColorPickerDefaults.Thumb(Color.hsv(hue(), saturation(), value()), interactionSource)
    },
    onColorChangeFinished: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var componentSize by remember { mutableStateOf(IntSize.Zero) }
    val strokeWidth = with(LocalDensity.current) { ringStrokeWidth.toPx() }
    val radius = computeRingRadius(componentSize, strokeWidth)
    val center = Offset(componentSize.width / 2f, componentSize.height / 2f)

    val currentOnHueChange by rememberUpdatedState(onHueChange)
    val currentOnColorChangeFinished by rememberUpdatedState(onColorChangeFinished)

    Box(
        modifier = modifier
            .size(ColorPickerDefaults.ComponentSize)
            .onSizeChanged {
                componentSize = it
            }
            .pointerInput(strokeWidth, interactionSource) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (size.width <= 0 || size.height <= 0) return@awaitEachGesture
                    val downPosition = down.position
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val ringRadius = computeRingRadius(size, strokeWidth)

                    if (!isTouchInRing(downPosition, center, ringRadius, strokeWidth)) return@awaitEachGesture

                    // Handle initial tap
                    currentOnHueChange(hueForPosition(downPosition, center))

                    val interaction = DragInteraction.Start()
                    scope.launch {
                        interactionSource.emit(interaction)
                    }

                    var change = awaitTouchSlopOrCancellation(down.id) { change, _ ->
                        change.consume()
                        currentOnHueChange(hueForPosition(change.position, center))
                    }

                    while (change != null && change.pressed) {
                        change.consume()
                        currentOnHueChange(hueForPosition(change.position, center))
                        change = awaitDragOrCancellation(change.id)
                    }

                    scope.launch {
                        interactionSource.emit(DragInteraction.Stop(interaction))
                    }

                    currentOnColorChangeFinished()
                }
            }
            .drawWithCache {
                val brush = Brush.sweepGradient(
                    List(7) {
                        Color.hsv(
                            hue = (it * 60).toFloat(),
                            saturation = saturation(),
                            value = value()
                        )
                    }
                )

                onDrawBehind {
                    val safeStroke = if (strokeWidth.isFinite()) strokeWidth.coerceAtLeast(0f) else 0f
                    if (size.minDimension > 0f && safeStroke > 0f) {
                        drawCircle(
                            brush = brush,
                            radius = (size.minDimension / 2f - safeStroke / 2f).coerceAtLeast(0f),
                            style = Stroke(safeStroke)
                        )
                    }
                }
            }
            .progressSemantics(
                value = hue(),
                valueRange = 0f..360f,
                steps = 360
            )
    ) {
        Box(
            modifier = Modifier.offset {
                val rawHue = hue()
                val safeHue = if (rawHue.isFinite()) rawHue else 0f
                val rad = safeHue * DEG_TO_RAD
                val x = center.x + radius * cos(rad)
                val y = center.y + radius * sin(rad)

                IntOffset(x.roundToInt(), y.roundToInt())
            }
        ) {
            thumb()
        }
    }
}

internal fun computeRingRadius(size: IntSize, strokeWidth: Float): Float {
    if (size.width <= 0 || size.height <= 0 || !strokeWidth.isFinite()) return 0f
    val safeStroke = strokeWidth.coerceAtLeast(0f)
    return ((minOf(size.width, size.height) - safeStroke) / 2f).coerceAtLeast(0f)
}

internal fun isTouchInRing(
    position: Offset,
    center: Offset,
    radius: Float,
    strokeWidth: Float,
): Boolean {
    if (!position.x.isFinite() || !position.y.isFinite() ||
        !center.x.isFinite() || !center.y.isFinite() ||
        !radius.isFinite() || !strokeWidth.isFinite()
    ) {
        return false
    }
    val safeRadius = radius.coerceAtLeast(0f)
    val halfStroke = (strokeWidth / 2f).coerceAtLeast(0f)
    val innerRadius = (safeRadius - halfStroke).coerceAtLeast(0f)
    val outerRadius = safeRadius + halfStroke
    val distanceSquared = (position - center).getDistanceSquared()
    return distanceSquared in (innerRadius * innerRadius)..(outerRadius * outerRadius)
}

private fun hueForPosition(position: Offset, center: Offset): Float {
    val (dx, dy) = position - center
    val theta = atan2(dy, dx)
    var angle = theta * RAD_TO_DEG

    if (angle < 0) angle += 360f

    return angle
}