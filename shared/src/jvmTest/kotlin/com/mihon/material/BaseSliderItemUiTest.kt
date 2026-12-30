package com.mihon.material

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mihon.common.preference.PreferenceData
import com.mihon.presentation.settings.Preference
import com.mihon.presentation.settings.PreferenceItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class BaseSliderItemUiTest {

    private class FakeAsyncPreference(
        private val keyName: String,
        initial: Int,
        private val autoEmit: Boolean = true,
    ) : PreferenceData<Int> {
        private var stored: Int = initial
        private val flow = MutableStateFlow(initial)
        val setHistory = mutableListOf<Int>()

        override fun key(): String = keyName
        override fun get(): Int = stored
        override fun set(value: Int) {
            stored = value
            setHistory += value
            if (autoEmit) {
                flow.value = value
            }
        }

        fun emitStored() {
            flow.value = stored
        }

        fun emitExternal(value: Int) {
            stored = value
            flow.value = value
        }

        override fun isSet(): Boolean = true
        override fun delete() {}
        override fun defaultValue(): Int = 10
        override fun changes(): Flow<Int> = flow.asStateFlow()
        override fun stateIn(scope: CoroutineScope): StateFlow<Int> = flow.asStateFlow()
    }

    private fun ImageComposeScene.allSemanticsNodes(): List<SemanticsNode> {
        val out = mutableListOf<SemanticsNode>()
        fun walk(node: SemanticsNode) {
            out += node
            node.children.forEach(::walk)
        }
        semanticsOwners.forEach { walk(it.unmergedRootSemanticsNode) }
        return out
    }

    private fun ImageComposeScene.findSliderNode(): SemanticsNode {
        return allSemanticsNodes().first {
            it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo) != null
        }
    }

    private fun ImageComposeScene.findTexts(): List<String> {
        return allSemanticsNodes().mapNotNull { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
        }
    }

    private fun makeKeyEvent(key: Key, pressed: Boolean): KeyEvent {
        return KeyEvent(
            key = key,
            type = if (pressed) KeyEventType.KeyDown else KeyEventType.KeyUp,
        )
    }

    @Test
    fun touchDragAndTap_tracksSmoothlyWithoutJumping() {
        var prefValue by mutableIntStateOf(10)
        val commits = mutableListOf<Int>()
        val scene = ImageComposeScene(
            width = 500,
            height = 200,
            density = Density(1f),
        ) {
            MaterialTheme {
                Box(Modifier.width(440.dp)) {
                    BaseSliderItem(
                        value = prefValue,
                        valueRange = 5..60,
                        steps = 10,
                        title = "Thời lượng tua (Giây)",
                        onChange = { newVal ->
                            commits += newVal
                            prefValue = newVal
                        },
                    )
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

            val sliderNode = scene.findSliderNode()
            val bounds = sliderNode.boundsInRoot
            val cy = (bounds.top + bounds.bottom) / 2f

            // Tap near the middle of the slider (~30..35)
            val midX = bounds.left + bounds.width * (5f / 11f) // 5 + 5*5 = 30
            scene.sendPointerEvent(PointerEventType.Press, Offset(midX, cy), timeMillis = timeNs / 1_000_000L)
            pump()
            scene.sendPointerEvent(PointerEventType.Release, Offset(midX, cy), timeMillis = timeNs / 1_000_000L)
            pump()
            pump()

            val textsAfterTap = scene.findTexts()
            assertTrue(
                "30" in textsAfterTap,
                "Expected pill '30' after tap at 5/11, got texts=$textsAfterTap, commits=$commits, prefValue=$prefValue"
            )
            assertEquals(30, prefValue)
            assertEquals(listOf(30), commits)

            // Drag from 30 -> 50 step by step
            val startX = bounds.left + bounds.width * (5f / 11f)
            val endX = bounds.left + bounds.width * (9f / 11f) // 5 + 9*5 = 50
            scene.sendPointerEvent(PointerEventType.Press, Offset(startX, cy), timeMillis = timeNs / 1_000_000L)
            pump()
            val observedDuringDrag = mutableListOf<String>()
            for (step in 1..10) {
                val x = startX + (endX - startX) * (step / 10f)
                scene.sendPointerEvent(PointerEventType.Move, Offset(x, cy), timeMillis = timeNs / 1_000_000L)
                pump()
                observedDuringDrag += scene.findTexts().last()
            }
            scene.sendPointerEvent(PointerEventType.Release, Offset(endX, cy), timeMillis = timeNs / 1_000_000L)
            pump()
            pump()

            assertEquals(50, prefValue, "After drag release expected 50, observed=$observedDuringDrag, commits=$commits")
            assertEquals(listOf(30, 50), commits, "Should commit only on drag release, observed=$observedDuringDrag")
        } finally {
            scene.close()
        }
    }

    @Test
    fun accessibilitySetProgress_mustCommitAndNotStickIsDragging() {
        var prefValue by mutableIntStateOf(10)
        val commits = mutableListOf<Int>()
        val scene = ImageComposeScene(width = 500, height = 200, density = Density(1f)) {
            MaterialTheme {
                BaseSliderItem(
                    value = prefValue,
                    valueRange = 5..60,
                    steps = 10,
                    title = "Thời lượng tua (Giây)",
                    onChange = { newVal ->
                        commits += newVal
                        prefValue = newVal
                    },
                )
            }
        }
        try {
            var timeNs = 0L
            fun pump(ms: Long = 16L) {
                timeNs += ms * 1_000_000L
                scene.render(timeNs)
            }
            pump()

            val sliderNode = scene.findSliderNode()
            val setProgress = sliderNode.config.getOrNull(SemanticsActions.SetProgress)
            assertNotNull(setProgress, "Slider should expose SetProgress semantics action")
            setProgress.action?.invoke(35f)
            pump()
            pump()

            assertEquals(35, prefValue, "SetProgress(35f) must commit 35! commits=$commits, texts=${scene.findTexts()}")
        } finally {
            scene.close()
        }
    }

    @Test
    fun dpadImmediateExit_mustNotDropCommittedPreference() {
        val dispatcher = StandardTestDispatcher()
        val pref = FakeAsyncPreference("double_tap_seek_time_key2", initial = 10)
        var visible by mutableStateOf(true)
        val focusRequester = FocusRequester()
        val scene = ImageComposeScene(
            width = 500,
            height = 200,
            density = Density(1f),
            coroutineContext = dispatcher,
        ) {
            MaterialTheme {
                if (visible) {
                    Box(Modifier.focusRequester(focusRequester)) {
                        PreferenceItem(
                            item = Preference.PreferenceItem.SliderPreference(
                                preference = pref,
                                title = "Thời lượng tua (Giây)",
                                valueRange = 5..60,
                                steps = 10,
                            ),
                            highlightKey = null,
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
                dispatcher.scheduler.runCurrent()
            }
            pump()
            scene.sendKeyEvent(makeKeyEvent(Key.Tab, true))
            scene.sendKeyEvent(makeKeyEvent(Key.Tab, false))
            pump()

            // Press D-pad Right (10 -> 15) and IMMEDIATELY leave screen before coroutine dispatches!
            scene.sendKeyEvent(makeKeyEvent(Key.DirectionRight, true))
            scene.sendKeyEvent(makeKeyEvent(Key.DirectionRight, false))
            visible = false
            // Render removes PreferenceItem (cancelling its LaunchedEffect) before the queued Channel consumer runs
            timeNs += 16_000_000L
            scene.render(timeNs)
            dispatcher.scheduler.runCurrent()
            pump()

            assertEquals(
                15,
                pref.get(),
                "Preference write must NOT be dropped when leaving composition right after D-pad step! setHistory=${pref.setHistory}"
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun legacyNonTickValue_pillAndTapOnNearestTickStayConsistent() {
        var prefValue by mutableIntStateOf(12) // legacy value saved before steps=10
        val commits = mutableListOf<Int>()
        val scene = ImageComposeScene(width = 500, height = 200, density = Density(1f)) {
            MaterialTheme {
                Box(Modifier.width(440.dp)) {
                    BaseSliderItem(
                        value = prefValue,
                        valueRange = 5..60,
                        steps = 10,
                        title = "Thời lượng tua (Giây)",
                        onChange = { newVal ->
                            commits += newVal
                            prefValue = newVal
                        },
                    )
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

            val sliderNode = scene.findSliderNode()
            val bounds = sliderNode.boundsInRoot
            val cy = (bounds.top + bounds.bottom) / 2f

            // Tap directly on the tick for 10 (1/11 of track) where Material3 rendered the thumb
            val tick10X = bounds.left + bounds.width * (1f / 11f)
            scene.sendPointerEvent(PointerEventType.Press, Offset(tick10X, cy), timeMillis = timeNs / 1_000_000L)
            pump()
            scene.sendPointerEvent(PointerEventType.Release, Offset(tick10X, cy), timeMillis = timeNs / 1_000_000L)
            pump()
            pump()

            val texts = scene.findTexts()
            assertEquals(
                10,
                prefValue,
                "Tapping tick 10 from legacy value 12 must commit 10 instead of staying stuck at 12! texts=$texts, commits=$commits"
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun rapidDpadRightAndBackWithDelayedPreference_doesNotJumpOrGetStuck() {
        val pref = FakeAsyncPreference("double_tap_seek_time_key2", initial = 10, autoEmit = false)
        val scene = ImageComposeScene(width = 500, height = 200, density = Density(1f)) {
            MaterialTheme {
                PreferenceItem(
                    item = Preference.PreferenceItem.SliderPreference(
                        preference = pref,
                        title = "Thời lượng tua (Giây)",
                        valueRange = 5..60,
                        steps = 10,
                    ),
                    highlightKey = null,
                )
            }
        }
        try {
            var timeNs = 0L
            fun pump(ms: Long = 16L) {
                timeNs += ms * 1_000_000L
                scene.render(timeNs)
            }
            pump()
            scene.sendKeyEvent(makeKeyEvent(Key.Tab, true))
            scene.sendKeyEvent(makeKeyEvent(Key.Tab, false))
            pump()

            // Rapidly press Right 3 times: 10 -> 15 -> 20 -> 25
            repeat(3) {
                scene.sendKeyEvent(makeKeyEvent(Key.DirectionRight, true))
                scene.sendKeyEvent(makeKeyEvent(Key.DirectionRight, false))
                pump(16L)
            }
            assertTrue("25" in scene.findTexts(), "Expected 25, got ${scene.findTexts()}")

            // Stale emission 15 arrives from earlier write -> MUST NOT jump back to 15!
            pref.emitExternal(15)
            pump(16L)
            assertTrue("25" in scene.findTexts(), "Stale emission 15 caused backward jump! texts=${scene.findTexts()}")

            // Now user steps back Left 3 times (25 -> 20 -> 15 -> 10) BEFORE 25 arrives
            repeat(3) {
                scene.sendKeyEvent(makeKeyEvent(Key.DirectionLeft, true))
                scene.sendKeyEvent(makeKeyEvent(Key.DirectionLeft, false))
                pump(16L)
            }
            assertTrue("10" in scene.findTexts(), "Expected 10 after stepping back, got ${scene.findTexts()}")

            // Flush stored preference
            pref.emitStored()
            pump(16L)
            assertEquals(10, pref.get(), "Final preference should be 10, setHistory=${pref.setHistory}")
            assertTrue("10" in scene.findTexts(), "Pill should stay 10, got ${scene.findTexts()}")
        } finally {
            scene.close()
        }
    }

    @Test
    fun recreatedPreferenceWrapper_mustNotDropSliderCommit() {
        val dispatcher = StandardTestDispatcher()
        var backing by mutableIntStateOf(10)
        var recompositionTick by mutableIntStateOf(0)
        val commits = mutableListOf<Int>()

        // Mimics StatePreferenceStore.field(...) where a capturing lambda creates a fresh PreferenceData on recomposition
        fun makeCapturingPref(tick: Int): PreferenceData<Int> = object : PreferenceData<Int> {
            private val tag = tick
            override fun key() = ""
            override fun get() = backing + (tag * 0)
            override fun set(value: Int) {
                commits += value
                backing = value
            }
            override fun isSet() = true
            override fun delete() {}
            override fun defaultValue() = 10
            override fun changes(): Flow<Int> = MutableStateFlow(backing)
            override fun stateIn(scope: CoroutineScope): StateFlow<Int> = MutableStateFlow(backing)
        }

        val scene = ImageComposeScene(
            width = 500,
            height = 200,
            density = Density(1f),
            coroutineContext = dispatcher,
        ) {
            MaterialTheme {
                PreferenceItem(
                    item = Preference.PreferenceItem.SliderPreference(
                        preference = makeCapturingPref(recompositionTick),
                        title = "Font size",
                        valueRange = 5..60,
                        steps = 10,
                    ),
                    highlightKey = null,
                )
            }
        }
        try {
            var timeNs = 0L
            fun pump(ms: Long = 16L) {
                timeNs += ms * 1_000_000L
                scene.render(timeNs)
                dispatcher.scheduler.runCurrent()
            }
            pump()
            scene.sendKeyEvent(makeKeyEvent(Key.Tab, true))
            scene.sendKeyEvent(makeKeyEvent(Key.Tab, false))
            pump()

            // Press Right (10 -> 15) AND trigger a recomposition that creates a new PreferenceData instance
            scene.sendKeyEvent(makeKeyEvent(Key.DirectionRight, true))
            scene.sendKeyEvent(makeKeyEvent(Key.DirectionRight, false))
            recompositionTick++
            timeNs += 16_000_000L
            scene.render(timeNs)
            dispatcher.scheduler.runCurrent()
            pump()

            assertEquals(15, backing, "Recreated PreferenceData wrapper dropped commit! commits=$commits")
        } finally {
            scene.close()
        }
    }

    @Test
    fun suspendingOnValueChanged_survivesRecompositionAndExit() {
        val gate = CompletableDeferred<Unit>()
        var backing by mutableIntStateOf(10)
        var recompositionTick by mutableIntStateOf(0)
        var visible by mutableStateOf(true)
        val commits = mutableListOf<Int>()

        fun makePref(tick: Int): PreferenceData<Int> = object : PreferenceData<Int> {
            private val tag = tick
            override fun key() = ""
            override fun get() = backing + (tag * 0)
            override fun set(value: Int) {
                commits += value
                backing = value
            }
            override fun isSet() = true
            override fun delete() {}
            override fun defaultValue() = 10
            override fun changes(): Flow<Int> = MutableStateFlow(backing)
            override fun stateIn(scope: CoroutineScope): StateFlow<Int> = MutableStateFlow(backing)
        }

        val scene = ImageComposeScene(width = 500, height = 200, density = Density(1f)) {
            MaterialTheme {
                if (visible) {
                    PreferenceItem(
                        item = Preference.PreferenceItem.SliderPreference(
                            preference = makePref(recompositionTick),
                            title = "Font size",
                            valueRange = 5..60,
                            steps = 10,
                            onValueChanged = {
                                gate.await()
                                true
                            },
                        ),
                        highlightKey = null,
                    )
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
            scene.sendKeyEvent(makeKeyEvent(Key.Tab, true))
            scene.sendKeyEvent(makeKeyEvent(Key.Tab, false))
            pump()

            // Press Right (10 -> 15); onValueChanged suspends on gate
            scene.sendKeyEvent(makeKeyEvent(Key.DirectionRight, true))
            scene.sendKeyEvent(makeKeyEvent(Key.DirectionRight, false))
            pump()

            // Recompose with a new PreferenceData wrapper AND then leave composition while suspended
            recompositionTick++
            pump()
            visible = false
            pump()

            // Unblock the suspended write; NonCancellable must let it finish committing 15
            gate.complete(Unit)
            pump()

            assertEquals(15, backing, "Suspended commit was dropped on recomposition/exit! commits=$commits")
        } finally {
            scene.close()
        }
    }

    @Test
    fun dpadRtlAndKeyUpFinishedCallback_behaveWithoutDuplicateSteps() {
        var prefValue by mutableIntStateOf(15)
        val commits = mutableListOf<Int>()
        var finishedCalls = 0
        val scene = ImageComposeScene(
            width = 500,
            height = 200,
            density = Density(1f),
            layoutDirection = LayoutDirection.Rtl,
        ) {
            MaterialTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    BaseSliderItem(
                        value = prefValue,
                        valueRange = 5..60,
                        steps = 10,
                        title = "Seek",
                        onChange = {
                            commits += it
                            prefValue = it
                        },
                        onValueChangeFinished = {
                            finishedCalls++
                        },
                    )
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
            scene.sendKeyEvent(makeKeyEvent(Key.Tab, true))
            scene.sendKeyEvent(makeKeyEvent(Key.Tab, false))
            pump()

            // In RTL, DirectionLeft increments: 15 -> 20
            scene.sendKeyEvent(makeKeyEvent(Key.DirectionLeft, true))
            scene.sendKeyEvent(makeKeyEvent(Key.DirectionLeft, false))
            pump()
            assertEquals(20, prefValue)
            assertEquals(listOf(20), commits)
            assertEquals(1, finishedCalls)

            // In RTL, DirectionRight decrements: 20 -> 15
            scene.sendKeyEvent(makeKeyEvent(Key.DirectionRight, true))
            scene.sendKeyEvent(makeKeyEvent(Key.DirectionRight, false))
            pump()
            assertEquals(15, prefValue)
            assertEquals(listOf(20, 15), commits)
            assertEquals(2, finishedCalls)
        } finally {
            scene.close()
        }
    }

    @Test
    fun secondDragWhileFirstCommitArrivesMidDrag_doesNotJump() {
        var prefValue by mutableIntStateOf(10)
        val commits = mutableListOf<Int>()
        val scene = ImageComposeScene(width = 500, height = 200, density = Density(1f)) {
            MaterialTheme {
                Box(Modifier.width(440.dp)) {
                    BaseSliderItem(
                        value = prefValue,
                        valueRange = 5..60,
                        steps = 10,
                        title = "Thời lượng tua (Giây)",
                        onChange = { commits += it }, // intentionally delayed!
                    )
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

            val sliderNode = scene.findSliderNode()
            val bounds = sliderNode.boundsInRoot
            val cy = (bounds.top + bounds.bottom) / 2f

            // First tap at 40 (7/11)
            val x40 = bounds.left + bounds.width * (7f / 11f)
            scene.sendPointerEvent(PointerEventType.Press, Offset(x40, cy), timeMillis = timeNs / 1_000_000L)
            pump()
            scene.sendPointerEvent(PointerEventType.Release, Offset(x40, cy), timeMillis = timeNs / 1_000_000L)
            pump()
            assertEquals(listOf(40), commits)
            assertTrue("40" in scene.findTexts(), "Expected 40 after tap, got ${scene.findTexts()}")

            // Immediately start dragging from 40 to 20 (3/11) BEFORE prefValue emits 40
            val x20 = bounds.left + bounds.width * (3f / 11f)
            scene.sendPointerEvent(PointerEventType.Press, Offset(x40, cy), timeMillis = timeNs / 1_000_000L)
            pump()
            scene.sendPointerEvent(PointerEventType.Move, Offset(x20, cy), timeMillis = timeNs / 1_000_000L)
            pump()
            assertTrue("20" in scene.findTexts(), "Expected 20 mid-drag, got ${scene.findTexts()}")

            // Delayed prefValue = 40 arrives MID-DRAG! Must NOT overwrite active drag (20)
            prefValue = 40
            pump()
            assertTrue("20" in scene.findTexts(), "Mid-drag emission 40 snapped slider back! texts=${scene.findTexts()}")

            // Release at 20
            scene.sendPointerEvent(PointerEventType.Release, Offset(x20, cy), timeMillis = timeNs / 1_000_000L)
            pump()
            assertEquals(listOf(40, 20), commits)
            assertTrue("20" in scene.findTexts(), "After release expected 20, got ${scene.findTexts()}")

            // Delayed prefValue = 20 arrives
            prefValue = 20
            pump()
            assertTrue("20" in scene.findTexts(), "Final pill must remain 20, got ${scene.findTexts()}")
        } finally {
            scene.close()
        }
    }
}
