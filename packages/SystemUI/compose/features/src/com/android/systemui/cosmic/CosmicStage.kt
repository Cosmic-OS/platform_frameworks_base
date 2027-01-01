/*
 * Copyright (C) 2026 Cosmic-OS
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.cosmic

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.cosmic.glass.GlassKind
import app.cosmic.glass.LocalBackdrop
import app.cosmic.glass.glass
import app.cosmic.glass.keepFor
import app.cosmic.lock.ASIDE_ROOM
import app.cosmic.lock.LockStage
import app.cosmic.lock.StageState
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.ElementKey
import com.android.compose.lifecycle.DisposableEffectWithLifecycle
import com.android.compose.theme.LocalAndroidColorScheme
import com.android.systemui.scene.shared.model.Overlays
import com.android.systemui.scene.shared.model.Scenes
import kotlin.math.roundToInt

/** Our lock screen, behind everything the system puts on it. */
object CosmicStage {
    val Stage = ElementKey("CosmicStage")

    /** Whether it shows, in place of the wallpaper and the system's clock. */
    val isOn: Boolean get() = CosmicLook.lock.isOn

    /** How far the phone is asleep, for what stands below the clock. */
    internal var doze by mutableFloatStateOf(0f)

    /** How much of the always-on display is to be seen, for what the system puts on it. */
    internal var light by mutableFloatStateOf(1f)
}

@Composable
fun ContentScope.CosmicStage(viewModel: CosmicStageViewModel, modifier: Modifier = Modifier) {
    if (!CosmicStage.isOn) return
    val aside by animateFloatAsState(if (viewModel.isAside) 1f else 0f, spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessLow), label = "aside")
    val isAsleep = viewModel.doze >= 1f
    LaunchedEffect(viewModel.doze) {
        CosmicStage.doze = viewModel.doze
        viewModel.onDozing(viewModel.doze > 0.5f)
    }
    val tick = viewModel.tick
    val light by animateFloatAsState(remember(tick, isAsleep, CosmicLook.lock) { if (isAsleep) viewModel.lightNow() else 1f }, tween(900), label = "light")
    // It fades without this being composed again.
    LaunchedEffect(Unit) { snapshotFlow { light }.collect { CosmicStage.light = it } }
    val state = remember(viewModel) {
        // Once the PIN was right the keys are gone, and the clock must not come back for the way home.
        var away = 0f
        StageState(
            doze = { viewModel.doze },
            aside = { aside },
            leave = { leaving() },
            away = { if (leaving() == 0f) away = asking(); away },
            shift = { viewModel.shift * viewModel.doze },
        )
    }
    var seen by remember { mutableIntStateOf(0) }
    DisposableEffectWithLifecycle(Unit) {
        seen++
        onDispose { CosmicLook.stage.forget() }
    }
    // Notifications and music are glass in front of it.
    Box(modifier.fillMaxSize().keepFor(CosmicLook.stage, LocalView.current) { seen; aside; asking(); viewModel.doze; light; tick; CosmicLook.lock }) {
        // The wallpaper of the home screen is behind. It is uncovered on the way there, and nothing of it shows before.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = state.held }.background(Color.Black))
        LockStage(
            CosmicLook.lock, CosmicLook.theme.at(isSystemInDarkTheme()), Modifier.graphicsLayer { alpha = light }, state,
            news = { viewModel.news }, isAlive = !isAsleep, user = CosmicLook.lockUser, tick = tick,
        )
    }
}

/** How far the way to the home screen is. */
private fun ContentScope.leaving(): Float {
    val now = layoutState.currentTransition ?: return if (layoutState.currentScene == Scenes.Gone) 1f else 0f
    return when {
        now.isTransitioning(from = Scenes.Lockscreen, to = Scenes.Gone) -> now.progress.coerceIn(0f, 1f)
        now.isTransitioning(from = Scenes.Gone, to = Scenes.Lockscreen) -> 1 - now.progress.coerceIn(0f, 1f)
        else -> 0f
    }
}

/** How far the page for a PIN, pattern or password has come. */
private fun ContentScope.asking(): Float {
    val now = layoutState.currentTransition
    return when {
        now != null && now.isTransitioning(to = Overlays.Bouncer) -> now.progress.coerceIn(0f, 1f)
        now != null && now.isTransitioning(from = Overlays.Bouncer) -> 1 - now.progress.coerceIn(0f, 1f)
        Overlays.Bouncer in layoutState.currentOverlays -> 1f
        else -> 0f
    }
}

/** The colours of the page for a PIN, pattern or password. It is dark by day too, as the scenes behind it are. */
@Composable
fun CosmicAsking(content: @Composable () -> Unit) {
    if (!CosmicStage.isOn) return content()
    val theme = CosmicLook.theme.at(true)
    val ink = CosmicLook.cardInk(true)
    val scheme = MaterialTheme.colorScheme
    val android = LocalAndroidColorScheme.current
    val colors = remember(theme, scheme) {
        scheme.copy(
            primary = theme.accent,
            onPrimary = theme.onAccent,
            primaryContainer = theme.accent,
            onPrimaryContainer = theme.onAccent,
            secondary = theme.accent,
            onSecondary = theme.onAccent,
            secondaryContainer = ink.copy(alpha = 0.16f),
            onSecondaryContainer = ink,
            surfaceContainer = ink.copy(alpha = 0.14f),
            surfaceContainerHighest = ink.copy(alpha = 0.18f),
            onSurface = ink,
            onSurfaceVariant = ink.copy(alpha = 0.74f),
        )
    }
    val surfaces = remember(android) { android.copy(surfaceEffect1 = ink.copy(alpha = 0.14f), surfaceEffect2 = ink.copy(alpha = 0.18f)) }
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalAndroidColorScheme provides surfaces, LocalBackdrop provides CosmicLook.stage.takeIf { it.isReady }, content = content)
    }
}

/** What is behind that page: the scene of the lock screen, darker. Over anything else it is the theme's dark. */
fun askingShade(): Color =
    if (CosmicLook.stage.isReady) Color.Black.copy(alpha = 0.58f) else CosmicLook.cardTint(true).copy(alpha = 0.96f)

/** A key of that page. */
fun Modifier.askingKey(corner: Dp): Modifier =
    glass(corner, CosmicLook.cardTint(true).copy(alpha = 0.42f), GlassKind.CARD, CosmicLook.theme.glass, plain = CosmicLook.cardInk(true).copy(alpha = 0.14f))

/** A shortcut of our lock screen: glass, and in the accent while it is on. */
@Composable
fun Modifier.shortcutGlass(isOn: Boolean): Modifier {
    val theme = CosmicLook.theme
    val night = isSystemInDarkTheme()
    val tint = CosmicLook.cardTint(night)
    return if (isOn) glass(SHORTCUT, theme.accent, GlassKind.CHOSEN, theme.glass, plain = theme.accent)
    else glass(SHORTCUT, tint, CosmicLook.stageKind(night), theme.glass, plain = tint.copy(alpha = 0.6f))
}

/** The colour of what is on it. */
@Composable fun shortcutInk(isOn: Boolean): Color = if (isOn) CosmicLook.theme.onAccent else CosmicLook.cardInk(isSystemInDarkTheme())

/** More than half of it, which makes it round. */
private val SHORTCUT = 100.dp

/** The room our clock takes above notifications: little while the phone is awake, and more on the always-on display. */
@Composable
fun CosmicClockRoom(modifier: Modifier = Modifier) {
    val window = LocalWindowInfo.current.containerSize
    Spacer(
        modifier.fillMaxWidth().layout { measurable, constraints ->
            val awake = window.width.coerceAtMost((window.height * 0.52f).toInt()) * ASIDE_ROOM
            val asleep = window.height * 0.76f
            // What is above it, which is the status bar, is part of that room.
            val high = (awake + (asleep - awake) * CosmicStage.doze - STATUS_BAR * density).roundToInt().coerceIn(0, constraints.maxHeight)
            val placed = measurable.measure(constraints.copy(minHeight = 0, maxHeight = high))
            layout(placed.width, high) { placed.place(0, 0) }
        },
    )
}

private const val STATUS_BAR = 40f
