package com.mihon.presentation.settings

import com.mihon.presentation.settings.widget.ColorPreferenceWidget
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.mihon.material.BaseSliderItem
import com.mihon.presentation.settings.widget.EditTextPreferenceWidget
import com.mihon.presentation.settings.widget.InfoWidget
import com.mihon.presentation.settings.widget.ListPreferenceWidget
import com.mihon.presentation.settings.widget.MultiSelectListPreferenceWidget
import com.mihon.presentation.settings.widget.PrefsHorizontalPadding
import com.mihon.presentation.settings.widget.PrefsVerticalPadding
import com.mihon.presentation.settings.widget.SwitchPreferenceWidget
import com.mihon.presentation.settings.widget.TextPreferenceWidget
import com.mihon.presentation.settings.widget.TitleFontSize
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val LocalPreferenceHighlighted = compositionLocalOf(structuralEqualityPolicy()) { false }
val LocalPreferenceMinHeight = compositionLocalOf(structuralEqualityPolicy()) { 56.dp }

private val PreferenceEnterTransition = expandVertically(tween(140)) + fadeIn(tween(140))
private val PreferenceExitTransition = shrinkVertically(tween(140)) + fadeOut(tween(140))

private class VisibilityAnimationHost(
    var useAnimatedVisibility: Boolean,
    var initialVisible: Boolean,
)

@Composable
fun StatusWrapper(
    item: Preference.PreferenceItem<*, *>,
    highlightKey: String?,
    content: @Composable () -> Unit,
) {
    val enabled = item.enabled
    val highlighted = item.title == highlightKey
    // Avoid allocating an AnimatedVisibility transition for items that remain enabled,
    // while preserving the exit animation smoothly if an enabled item later becomes disabled.
    val visibilityHost = remember {
        VisibilityAnimationHost(
            useAnimatedVisibility = !enabled,
            initialVisible = enabled,
        )
    }
    if (!enabled && !visibilityHost.useAnimatedVisibility) {
        visibilityHost.useAnimatedVisibility = true
        visibilityHost.initialVisible = true
    }
    if (!visibilityHost.useAnimatedVisibility) {
        CompositionLocalProvider(
            LocalPreferenceHighlighted provides highlighted,
            content = content,
        )
    } else {
        val visibleState = remember { MutableTransitionState(visibilityHost.initialVisible) }
        if (visibleState.targetState != enabled) {
            visibleState.targetState = enabled
        }
        AnimatedVisibility(
            visibleState = visibleState,
            enter = PreferenceEnterTransition,
            exit = PreferenceExitTransition,
        ) {
            CompositionLocalProvider(
                LocalPreferenceHighlighted provides highlighted,
                content = content,
            )
        }
    }
}

@Composable
internal fun PreferenceItem(
    item: Preference.PreferenceItem<*, *>,
    highlightKey: String?,
) {
    val scope = rememberCoroutineScope()
    StatusWrapper(
        item = item,
        highlightKey = highlightKey,
    ) {
        when (item) {
            is Preference.PreferenceItem.SwitchPreference -> {
                val value by item.preference.collectAsState()
                SwitchPreferenceWidget(
                    title = item.title,
                    subtitle = item.subtitle,
                    icon = item.icon,
                    checked = value,
                    onCheckedChanged = { newValue ->
                        scope.launch {
                            if (item.onValueChanged(newValue)) {
                                item.preference.set(newValue)
                            }
                        }
                    },
                )
            }

            is Preference.PreferenceItem.ColorPreference -> {
                val color = item.preference.collectAsState()
                val derivedColor = Color(color.value)
                ColorPreferenceWidget(
                    title = item.title,
                    subtitle = item.subtitle,
                    icon = item.icon,
                    color = derivedColor,
                    onValueChange = { newValue ->
                        scope.launch {
                            if(item.onValueChanged(newValue.toArgb())) {
                                item.preference.set(newValue.toArgb())
                            }
                        }
                    },
                )
            }

            is Preference.PreferenceItem.ListPreference<*> -> {
                val value by item.preference.collectAsState()
                ListPreferenceWidget(
                    value = value,
                    title = item.title,
                    subtitle = item.internalSubtitleProvider(value, item.entries),
                    icon = item.icon,
                    entries = item.entries,
                    iconProvider = item::InternalIconProvider,
                    onValueChange = { newValue ->
                        scope.launch {
                            if (item.internalOnValueChanged(newValue)) {
                                item.internalSet(newValue)
                            }
                        }
                    },
                )
            }

            is Preference.PreferenceItem.MultiSelectListPreference<*> -> {
                val values by item.preference.collectAsState()
                MultiSelectListPreferenceWidget(
                    values = values,
                    title = item.title,
                    subtitle = item.internalSubtitleProvider(values, item.entries),
                    icon = item.icon,
                    entries = item.entries,
                    onValuesChange = { newValues ->
                        scope.launch {
                            if (item.internalOnValueChanged(newValues)) {
                                item.internalSet(newValues)
                            }
                        }
                    },
                )
            }

            is Preference.PreferenceItem.TextPreference -> {
                TextPreferenceWidget(
                    title = item.title,
                    subtitle = item.subtitle,
                    icon = item.icon,
                    widget = item.widget,
                    onPreferenceClick = item.onClick,
                )
            }

            is Preference.PreferenceItem.EditTextPreference -> {
                val values by item.preference.collectAsState()
                EditTextPreferenceWidget(
                    title = item.title,
                    subtitle = item.subtitle,
                    icon = item.icon,
                    value = values,
                    onConfirm = {
                        val accepted = item.onValueChanged(it)
                        if (accepted) item.preference.set(it)
                        accepted
                    },
                )
            }
            is Preference.PreferenceItem.InfoPreference -> {
                InfoWidget(text = item.title)
            }

            is Preference.PreferenceItem.CustomPreference -> {
                item.content()
            }

            is Preference.PreferenceItem.SliderPreference -> {
                val state by item.preference.collectAsState()
                val currentPreference by rememberUpdatedState(item.preference)
                val currentOnValueChanged by rememberUpdatedState(item.onValueChanged)
                val commitChannel = remember { Channel<Int>(Channel.CONFLATED) }
                LaunchedEffect(Unit) {
                    suspend fun applyCommit(newValue: Int) {
                        if (currentOnValueChanged(newValue)) {
                            currentPreference.set(newValue)
                        }
                    }
                    try {
                        for (newValue in commitChannel) {
                            withContext(NonCancellable) {
                                applyCommit(newValue)
                            }
                        }
                    } finally {
                        val pending = commitChannel.tryReceive().getOrNull()
                        if (pending != null) {
                            withContext(NonCancellable) {
                                applyCommit(pending)
                            }
                        }
                    }
                }
                BaseSliderItem(
                    value = state,
                    valueRange = item.valueRange,
                    steps = item.steps,
                    title = item.title,
                    subtitle = item.subtitle,
                    valueString = item.valueString.takeUnless { it.isNullOrEmpty() }
                        ?: state.toString(),
                    onChange = { newValue ->
                        commitChannel.trySend(newValue)
                    },
                    titleStyle = MaterialTheme.typography.titleLarge.copy(fontSize = TitleFontSize),
                    modifier = Modifier.padding(
                        horizontal = PrefsHorizontalPadding,
                        vertical = PrefsVerticalPadding,
                    ),
                    icon = item.icon
                )
            }
        }
    }
}
