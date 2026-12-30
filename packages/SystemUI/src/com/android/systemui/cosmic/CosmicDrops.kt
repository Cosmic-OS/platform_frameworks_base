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
import androidx.compose.ui.graphics.toArgb
import com.android.systemui.statusbar.chips.ui.model.ColorsModel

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

private const val DROP = 0xE6090A11.toInt()
private const val INK = 0xFFF6F4F2.toInt()
