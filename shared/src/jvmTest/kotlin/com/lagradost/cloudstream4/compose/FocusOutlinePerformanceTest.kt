package com.lagradost.cloudstream4.compose

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream4.theme.CloudStreamPrimaryColor
import com.lagradost.cloudstream4.theme.CloudStreamTheme
import com.lagradost.cloudstream4.theme.CloudStreamThemeMode
import com.mihon.material.BaseSliderItem
import com.mihon.presentation.settings.Preference
import com.mihon.presentation.settings.StatusWrapper
import com.mihon.presentation.settings.widget.BasePreferenceWidget
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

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

    @Test
    fun focusOutline_reusedNodeAfterDetach_doesNotFlashFullOpacityOnFirstRefocusFrame() {
        val outsideRequester = FocusRequester()
        val requesters = List(20) { FocusRequester() }
        lateinit var listState: androidx.compose.foundation.lazy.LazyListState

        val scene = ImageComposeScene(
            width = 500,
            height = 140,
            density = Density(1f),
        ) {
            listState = rememberLazyListState()
            MaterialTheme {
                CompositionLocalProvider(LocalFocusOutlineDefault provides true) {
                    Column {
                        Box(
                            modifier = Modifier
                                .size(1.dp)
                                .focusRequester(outsideRequester)
                                .focusable(),
                        )
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.height(120.dp),
                        ) {
                            items(count = 20, key = { it }, contentType = { "pref" }) { idx ->
                                BasePreferenceWidget(
                                    modifier = Modifier.focusRequester(requesters[idx]),
                                    title = "Row",
                                    onClick = {},
                                )
                            }
                        }
                    }
                }
            }
        }

        try {
            var timeNs = 0L
            fun pump(ms: Long = 16L) = scene.render(timeNs.also { timeNs += ms * 1_000_000L })

            val unfocusedPixels = pump().encodeToData()!!.bytes

            // Focus row 0 until steady-state 100% outline alpha
            requesters[0].requestFocus()
            repeat(15) { pump(16L) }
            val fullFocusedPixels = pump().encodeToData()!!.bytes
            assertNotEquals(
                unfocusedPixels.toList(),
                fullFocusedPixels.toList(),
                "Focused row must render visible outline",
            )

            // Unpin row 0 mid-full-alpha and immediately scroll far down so LazyColumn recycles
            // row 0's FocusOutlineNode (with focusAlpha near 1f) onto row 15.
            outsideRequester.requestFocus()
            runBlocking { listState.scrollToItem(15) }
            repeat(3) { pump(16L) }
            val reusedUnfocusedPixels = pump().encodeToData()!!.bytes
            assertEquals(
                unfocusedPixels.toList(),
                reusedUnfocusedPixels.toList(),
                "Reused LazyColumn row must not show stuck focus outline while unfocused",
            )

            // Focus row 15 and inspect frame at 0ms elapsed: must NOT flash 100% outline alpha
            requesters[15].requestFocus()
            val firstFocusFramePixels = scene.render(timeNs).encodeToData()!!.bytes
            assertNotEquals(
                fullFocusedPixels.toList(),
                firstFocusFramePixels.toList(),
                "Reused FocusOutlineNode must not flash 100% outline alpha on first refocus frame",
            )

            // After full 140ms animation, outline must reach full focused appearance
            repeat(15) { pump(16L) }
            val settledRefocusPixels = pump().encodeToData()!!.bytes
            assertEquals(
                fullFocusedPixels.toList(),
                settledRefocusPixels.toList(),
                "Reused FocusOutlineNode must animate cleanly to full focus outline",
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun baseSliderItem_focusOutline_rendersWhenChildSliderFocused() {
        val sliderContainerRequester = FocusRequester()
        var sliderValue by mutableIntStateOf(5)

        val scene = ImageComposeScene(
            width = 500,
            height = 200,
            density = Density(1f),
        ) {
            MaterialTheme {
                CompositionLocalProvider(LocalFocusOutlineDefault provides true) {
                    BaseSliderItem(
                        value = sliderValue,
                        valueRange = 0..10,
                        valueString = sliderValue.toString(),
                        onChange = { sliderValue = it },
                        title = "Slider",
                        modifier = Modifier.focusRequester(sliderContainerRequester),
                    )
                }
            }
        }

        try {
            var timeNs = 0L
            fun pump(ms: Long = 16L) = scene.render(timeNs.also { timeNs += ms * 1_000_000L })

            val unfocusedPixels = pump().encodeToData()!!.bytes
            sliderContainerRequester.requestFocus()
            repeat(15) { pump(16L) }
            val focusedPixels = pump().encodeToData()!!.bytes
            assertNotEquals(
                unfocusedPixels.toList(),
                focusedPixels.toList(),
                "BaseSliderItem focusOutline must draw when its child Slider receives focus",
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun statusWrapper_clearingHighlightKey_preservesRememberedChildState() {
        var highlightKey by mutableStateOf<String?>("DNS")
        val seenTokens = mutableListOf<Any>()

        val scene = ImageComposeScene(
            width = 400,
            height = 200,
            density = Density(1f),
        ) {
            MaterialTheme {
                val item = Preference.PreferenceItem.TextPreference(
                    title = "DNS",
                    enabled = true,
                )
                StatusWrapper(item = item, highlightKey = highlightKey) {
                    val token = remember { Any() }
                    SideEffect { seenTokens.add(token) }
                }
            }
        }

        try {
            var timeNs = 0L
            fun pump(ms: Long = 16L) = scene.render(timeNs.also { timeNs += ms * 1_000_000L })

            pump()
            assertEquals(1, seenTokens.size)
            val initialToken = seenTokens.first()

            // PreferenceScreen clears highlightKey after 500ms; child subtree must NOT be destroyed
            highlightKey = null
            pump(16L)

            assertTrue(seenTokens.size >= 2, "Expected recomposition after highlightKey cleared")
            assertSame(
                initialToken,
                seenTokens.last(),
                "Clearing highlightKey must preserve remembered state inside PreferenceItem",
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun statusWrapper_disablingInitiallyEnabledItem_playsExitAnimationSmoothly() {
        var enabled by mutableStateOf(true)
        var contentMounted = false

        val scene = ImageComposeScene(
            width = 400,
            height = 200,
            density = Density(1f),
        ) {
            MaterialTheme {
                val item = Preference.PreferenceItem.TextPreference(
                    title = "Auto Skip Countdown",
                    enabled = enabled,
                )
                StatusWrapper(item = item, highlightKey = null) {
                    DisposableEffect(Unit) {
                        contentMounted = true
                        onDispose { contentMounted = false }
                    }
                    BasePreferenceWidget(title = item.title, onClick = {})
                }
            }
        }

        try {
            var timeNs = 0L
            fun pump(ms: Long = 16L) = scene.render(timeNs.also { timeNs += ms * 1_000_000L })

            pump()
            assertTrue(contentMounted, "Initially enabled item must be mounted")

            // Flip enabled true -> false; at 16ms the 140ms exit animation must still be running
            enabled = false
            pump(16L)
            assertTrue(
                contentMounted,
                "Disabling an initially enabled item must play exit animation instead of snapping out immediately",
            )

            // After 140ms exit animation completes, content must be disposed
            repeat(15) { pump(16L) }
            assertFalse(
                contentMounted,
                "Disabled item must be disposed after exit animation finishes",
            )

            // Re-enabling must mount content again cleanly
            enabled = true
            pump(16L)
            assertTrue(contentMounted, "Re-enabled item must mount again")
        } finally {
            scene.close()
        }
    }
}
