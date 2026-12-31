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
import androidx.compose.runtime.Composable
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
import app.cosmic.glass.keepFor
import app.cosmic.lock.ASIDE_ROOM
import app.cosmic.lock.LockStage
import app.cosmic.lock.StageState
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.ElementKey
import com.android.compose.lifecycle.DisposableEffectWithLifecycle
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
        StageState(
            doze = { viewModel.doze },
            aside = { aside },
            leave = { leaving() },
            shift = { viewModel.shift * viewModel.doze },
        )
    }
    var seen by remember { mutableIntStateOf(0) }
    DisposableEffectWithLifecycle(Unit) {
        seen++
        onDispose { CosmicLook.stage.forget() }
    }
    // Notifications and music are glass in front of it.
    Box(modifier.fillMaxSize().keepFor(CosmicLook.stage, LocalView.current) { seen; aside; viewModel.doze; light; tick; CosmicLook.lock }) {
        // The wallpaper of the home screen is behind. It is uncovered on the way there, and nothing of it shows before.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1 - (state.leave() * 1.6f).coerceAtMost(1f) }.background(Color.Black))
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
