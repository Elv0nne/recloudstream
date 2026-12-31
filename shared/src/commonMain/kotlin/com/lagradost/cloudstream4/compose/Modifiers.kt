package com.lagradost.cloudstream4.compose

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/*
@Composable
fun Modifier.ripple(
    interactionSource: MutableInteractionSource,
    bounded: Boolean = true,
): Modifier = indication(
    interactionSource = interactionSource,
    indication = ripple(bounded = bounded, color = MaterialTheme.colorScheme.onBackground),
)*/

private val DefaultRoundedShape: Shape = RoundedCornerShape(10.dp)

// no dimens.xml allowed in compose :/
fun RoundedShape(): Shape = DefaultRoundedShape

@Composable
fun Modifier.rounded(): Modifier =
    clip(RoundedShape())


@Composable
fun Modifier.circle(): Modifier =
    clip(CircleShape)

@Composable
fun Modifier.circleBorder(size: Dp): Modifier =
    this.size(size)
        .border(
            2.dp,
            MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f),
            CircleShape
        )
        .circle()


/**
 * If we should have outlines on items when focused by default, this should be false for desktop
 * as we do not use a dpad for that
 * */
val LocalFocusOutlineDefault: ProvidableCompositionLocal<Boolean> =
    staticCompositionLocalOf { true }

/**
 * Draw-phase-only TV focus outline modifier.
 * Avoids recomposition and relayout when D-pad focus moves across items.
 */
@Composable
fun Modifier.focusOutline(
    enabled: Boolean = LocalFocusOutlineDefault.current,
    shape: Shape = RoundedShape()
): Modifier {
    if (!enabled) return this
    val color = MaterialTheme.colorScheme.onBackground
    return this.then(FocusOutlineElement(color = color, shape = shape))
}

private data class FocusOutlineElement(
    val color: Color,
    val shape: Shape,
) : ModifierNodeElement<FocusOutlineNode>() {
    override fun create(): FocusOutlineNode = FocusOutlineNode(color = color, shape = shape)

    override fun update(node: FocusOutlineNode) {
        if (node.color != color || node.shape != shape) {
            node.color = color
            node.shape = shape
            node.invalidateOutlineCache()
            node.invalidateDraw()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "focusOutline"
        properties["color"] = color
        properties["shape"] = shape
    }
}

private class FocusOutlineNode(
    var color: Color,
    var shape: Shape,
) : Modifier.Node(), FocusEventModifierNode, DrawModifierNode {
    private var isFocused = false
    private var needsAlphaReset = false
    private val focusAlpha = Animatable(0f)
    private var animJob: Job? = null

    private var lastSize: Size = Size.Unspecified
    private var lastLayoutDirection: LayoutDirection? = null
    private var lastShape: Shape? = null
    private var lastDensity: Float = Float.NaN
    private var lastOutline: Outline? = null
    private var lastStroke: Stroke? = null

    fun invalidateOutlineCache() {
        lastOutline = null
        lastShape = null
    }

    override fun onFocusEvent(focusState: FocusState) {
        val nowFocused = focusState.hasFocus
        if (nowFocused == isFocused) return
        isFocused = nowFocused
        animJob?.cancel()
        if (!isAttached) return
        invalidateDraw()
        val shouldReset = needsAlphaReset
        needsAlphaReset = false
        animJob = coroutineScope.launch {
            val thisJob = coroutineContext[Job]
            try {
                if (shouldReset && nowFocused) {
                    focusAlpha.snapTo(0f)
                }
                focusAlpha.animateTo(
                    targetValue = if (nowFocused) 1f else 0f,
                    animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                )
            } finally {
                if (animJob === thisJob) {
                    animJob = null
                }
            }
        }
    }

    override fun onDetach() {
        animJob?.cancel()
        animJob = null
        isFocused = false
        needsAlphaReset = true
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!isFocused && animJob?.isActive != true) return
        val alpha = focusAlpha.value
        if (alpha <= 0.001f) return

        val outline = if (
            lastOutline != null &&
            lastSize == size &&
            lastLayoutDirection == layoutDirection &&
            lastShape == shape &&
            lastDensity == density
        ) {
            lastOutline!!
        } else {
            shape.createOutline(size, layoutDirection, this).also {
                lastOutline = it
                lastSize = size
                lastLayoutDirection = layoutDirection
                lastShape = shape
                lastDensity = density
            }
        }

        val stroke = lastStroke?.takeIf { lastDensity == density && it.width == 1.5.dp.toPx() }
            ?: Stroke(width = 1.5.dp.toPx()).also { lastStroke = it }

        drawOutline(outline = outline, color = color.copy(alpha = 0.08f * alpha))
        drawOutline(outline = outline, color = color.copy(alpha = 0.85f * alpha), style = stroke)
    }
}

@Composable
fun Modifier.whiteOutline(hasFocus: Boolean, shape: Shape = RoundedShape()): Modifier {
    return if (hasFocus) {
        this.border(
            width = 1.dp,
            color = MaterialTheme.colorScheme.onBackground,
            shape = shape
        )
    } else {
        this
    }
}
