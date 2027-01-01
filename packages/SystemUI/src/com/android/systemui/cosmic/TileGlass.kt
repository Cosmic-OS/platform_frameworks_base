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

import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import app.cosmic.glass.GlassKind
import app.cosmic.glass.LocalBackdrop
import app.cosmic.glass.glass

/** Glass for a tile of quick settings: clear while it is off, and lit in the accent while it is on. */
@Composable
fun Modifier.tileGlass(corner: Dp, touch: InteractionSource? = null, stock: () -> androidx.compose.ui.graphics.Color): Modifier {
    val theme = CosmicLook.current()
    val night = isSystemInDarkTheme()
    val tint = CosmicLook.cardTint(night)
    val kind = if (LocalBackdrop.current === CosmicLook.stage) CosmicLook.stageKind(night) else GlassKind.CARD
    // What is off has a see-through colour in our palette, and what is on a solid one.
    val on by remember(stock) { derivedStateOf { stock().alpha > 0.6f } }
    return if (on) glass(corner, theme.accent, GlassKind.CHOSEN, theme.glass, plain = theme.accent, touch = touch)
    else glass(corner, tint, kind, theme.glass, plain = tint.copy(alpha = 0.6f), touch = touch)
}
