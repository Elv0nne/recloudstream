package com.lagradost.cloudstream4.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.Density
import com.lagradost.cloudstream4.theme.CloudStreamPrimaryColor
import com.lagradost.cloudstream4.theme.CloudStreamTheme
import com.lagradost.cloudstream4.theme.CloudStreamThemeMode
import com.mihon.presentation.settings.widget.BasePreferenceWidget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class FocusOutlinePerformanceTest {

    @Test
    fun focusOutline_movingFocusAcrossPreferenceRows_doesNotRecomposeRows() {
        val firstRequester = FocusRequester()
        val secondRequester = FocusRequester()
        var firstRecompositions = 0
        var secondRecompositions = 0

        val scene = ImageComposeScene(
            width = 500,
            height = 300,
            density = Density(1f),
        ) {
            MaterialTheme {
                CompositionLocalProvider(LocalFocusOutlineDefault provides true) {
                    Column {
                        BasePreferenceWidget(
                            modifier = Modifier.focusRequester(firstRequester),
                            title = "Mục 1",
                            onClick = {},
                            widget = {
                                SideEffect { firstRecompositions++ }
                            },
                        )
                        BasePreferenceWidget(
                            modifier = Modifier.focusRequester(secondRequester),
                            title = "Mục 2",
                            onClick = {},
                            widget = {
                                SideEffect { secondRecompositions++ }
                            },
                        )
                    }
                }
            }
        }

        try {
            var timeNs = 0L
            fun pump(ms: Long = 16L) {
                timeNs += ms * 1_000_000L
                scene.render(timeNs)
            }
            pump()
            assertEquals(1, firstRecompositions)
            assertEquals(1, secondRecompositions)

            firstRequester.requestFocus()
            repeat(12) { pump(16L) }

            secondRequester.requestFocus()
            repeat(12) { pump(16L) }

            assertEquals(1, firstRecompositions, "First row must not recompose when focus moves")
            assertEquals(1, secondRecompositions, "Second row must not recompose when focus moves")
        } finally {
            scene.close()
        }
    }

    @Test
    fun focusOutline_detachingFocusedRow_cleansUpAndDoesNotStickOutline() {
        val firstRequester = FocusRequester()
        var showFirst by mutableStateOf(true)
        var firstRecompositions = 0

        val scene = ImageComposeScene(
            width = 500,
            height = 300,
            density = Density(1f),
        ) {
            MaterialTheme {
                CompositionLocalProvider(LocalFocusOutlineDefault provides true) {
                    Column {
                        if (showFirst) {
                            BasePreferenceWidget(
                                modifier = Modifier.focusRequester(firstRequester),
                                title = "Detachable",
                                onClick = {},
                                widget = { SideEffect { firstRecompositions++ } },
                            )
                        }
                        BasePreferenceWidget(
                            title = "Sibling",
                            onClick = {},
                        )
                    }
                }
            }
        }

        try {
            var timeNs = 0L
            fun pump(ms: Long = 16L) = scene.render(timeNs.also { timeNs += ms * 1_000_000L })

            val baselinePixels = pump().encodeToData()!!.bytes
            firstRequester.requestFocus()
            repeat(6) { pump(16L) }

            // Detach while focused mid-animation, then re-attach unfocused
            showFirst = false
            repeat(4) { pump(16L) }
            showFirst = true
            repeat(4) { pump(16L) }

            val afterReattachPixels = pump().encodeToData()!!.bytes
            assertEquals(
                baselinePixels.toList(),
                afterReattachPixels.toList(),
                "Re-attached unfocused row must match baseline without stuck focus outline",
            )

            val countBeforeRefocus = firstRecompositions
            firstRequester.requestFocus()
            repeat(12) { pump(16L) }
            assertEquals(
                countBeforeRefocus,
                firstRecompositions,
                "Refocusing after re-attach must remain draw-phase only (no recomposition)",
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun cloudStreamTheme_recompositionKeepsColorSchemeAndTypographyStable() {
        var tick by mutableIntStateOf(0)
        val seenColorSchemes = mutableListOf<ColorScheme>()
        val seenTypographies = mutableListOf<Typography>()

        val scene = ImageComposeScene(
            width = 400,
            height = 200,
            density = Density(1f),
        ) {
            val currentTick = tick
            CloudStreamTheme(
                mode = CloudStreamThemeMode.Amoled,
                primaryColor = CloudStreamPrimaryColor.NORMAL,
            ) {
                val colors = MaterialTheme.colorScheme
                val typography = MaterialTheme.typography
                SideEffect {
                    if (currentTick >= 0) {
                        seenColorSchemes.add(colors)
                        seenTypographies.add(typography)
                    }
                }
            }
        }

        try {
            var timeNs = 0L
            fun pump(ms: Long = 16L) {
                timeNs += ms * 1_000_000L
                scene.render(timeNs)
            }
            pump()
            tick = 1
            pump()
            tick = 2
            pump()

            assertEquals(3, seenColorSchemes.size)
            assertSame(seenColorSchemes[0], seenColorSchemes[1])
            assertSame(seenColorSchemes[1], seenColorSchemes[2])
            assertSame(seenTypographies[0], seenTypographies[1])
            assertSame(seenTypographies[1], seenTypographies[2])
        } finally {
            scene.close()
        }
    }

    @Test
    fun focusOutline_rapidFocusTogglesFadeOutCleanlyWithoutStuckOutline() {
        val firstRequester = FocusRequester()
        val secondRequester = FocusRequester()

        val scene = ImageComposeScene(
            width = 500,
            height = 300,
            density = Density(1f),
        ) {
            MaterialTheme {
                CompositionLocalProvider(LocalFocusOutlineDefault provides true) {
                    Column {
                        BasePreferenceWidget(
                            modifier = Modifier.focusRequester(firstRequester),
                            title = "First",
                            onClick = {},
                        )
                        BasePreferenceWidget(
                            modifier = Modifier.focusRequester(secondRequester),
                            title = "Second",
                            onClick = {},
                        )
                    }
                }
            }
        }

        try {
            var timeNs = 0L
            fun pump(ms: Long = 16L) = scene.render(timeNs.also { timeNs += ms * 1_000_000L })

            pump()
            // Reach steady-state focus on second row as reference
            secondRequester.requestFocus()
            repeat(15) { pump(16L) }
            val steadySecondPixels = pump().encodeToData()!!.bytes

            // Rapidly ping-pong focus mid-animation before settling on second row
            firstRequester.requestFocus()
            pump(16L)
            secondRequester.requestFocus()
            pump(16L)
            firstRequester.requestFocus()
            pump(16L)
            secondRequester.requestFocus()
            repeat(15) { pump(16L) }

            val afterRapidTogglePixels = pump().encodeToData()!!.bytes
            assertEquals(
                steadySecondPixels.toList(),
                afterRapidTogglePixels.toList(),
                "Rapid focus ping-pong must settle cleanly with zero stuck outline on first row",
            )
        } finally {
            scene.close()
        }
    }
}
