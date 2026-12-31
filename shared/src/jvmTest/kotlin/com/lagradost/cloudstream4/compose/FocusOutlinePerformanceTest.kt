package com.lagradost.cloudstream4.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.Density
import com.mihon.presentation.settings.widget.BasePreferenceWidget
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
