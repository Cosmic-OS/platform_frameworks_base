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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.systemui.statusbar.chips.ui.model.ColorsModel
import kotlin.math.abs
import kotlin.math.roundToInt

/** What runs in the status bar is a drop of dark glass in every theme. Recording and sharing stay red, as a warning. */
@Composable
fun dropColors(stock: ColorsModel): ColorsModel {
    if (stock != ColorsModel.SystemThemed && stock != ColorsModel.AccentThemed) return stock
    return remember { ColorsModel.Custom(DROP, INK) }
}

/** The icon of a drop is in the accent of the theme. */
@Composable
fun dropIconColors(stock: ColorsModel): ColorsModel {
    if (stock != ColorsModel.SystemThemed && stock != ColorsModel.AccentThemed) return stock
    // Dark accents are for light worlds. On a drop they would be lost.
    val accent = CosmicLook.theme.run { if (world.light) world.top else accent }
    return remember(accent) { ColorsModel.Custom(DROP, accent.toArgb()) }
}

/** Where the camera is, across, in pixels of the window. Null if there is none in the middle of the top edge. */
@Composable
fun rememberCamera(): IntRange? {
    val view = LocalView.current
    val window = LocalWindowInfo.current.containerSize
    return remember(view, window, view.rootWindowInsets) {
        val hole = view.rootWindowInsets?.displayCutout?.boundingRectTop?.takeIf { !it.isEmpty } ?: return@remember null
        val middle = view.rootView.width / 2
        (hole.left..hole.right).takeIf { abs(hole.centerX() - middle) < view.rootView.width / 12 && hole.width() < view.rootView.width / 4 }
    }
}

/** Puts a row of drops where its last one ends just behind the camera, if it fits there. */
fun Modifier.roundCamera(camera: IntRange?): Modifier = if (camera == null) this else layout { measurable, constraints ->
    val beyond = camera.last - camera.first + 14.dp.roundToPx()
    val placed = measurable.measure(constraints.copy(minWidth = 0, maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + beyond else constraints.maxWidth))
    // What stands behind the drops in the bar gives way to them.
    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else placed.width
    layout(width, placed.height) {
        val here = coordinates?.positionInWindow()?.x?.roundToInt() ?: 0
        placed.place((camera.last + 7.dp.roundToPx() - placed.width - here).coerceAtLeast(0), 0)
    }
}

/** The room the camera needs at the end of the last drop. */
@Composable
fun cameraRoom(camera: IntRange?): Dp = if (camera == null) 0.dp else with(LocalDensity.current) { (camera.last - camera.first).toDp() + 6.dp }

private const val DROP = 0xE6090A11.toInt()
private const val INK = 0xFFF6F4F2.toInt()
