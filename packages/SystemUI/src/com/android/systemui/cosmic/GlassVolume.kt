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

import android.graphics.Path
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.common.ui.compose.Icon

/** A column of glass that fills with the theme's accent, [share] of it from 0 to 1. The slider around it does the rest. */
@Composable
fun GlassVolumeTrack(share: Float, icon: Icon, isEnabled: Boolean) {
    val night = isSystemInDarkTheme()
    val theme = CosmicLook.current()
    val glass = rememberWindowGlass()
    val shape = remember { Path() }
    val tint = CosmicLook.cardTint(night).copy(alpha = if (night) 0.5f else 0.62f)
    Box(
        Modifier.fillMaxSize().onPlaced { glass.origin = it.positionInRoot() }.drawWithContent {
            val corner = ROUND.toPx()
            glass.draw(this, corner, tint)
            shape.rewind()
            shape.addRoundRect(0f, 0f, size.width, size.height, corner, corner, Path.Direction.CW)
            val top = size.height * (1 - share)
            drawIntoCanvas {
                val canvas = it.nativeCanvas
                canvas.save()
                canvas.clipPath(shape)
                drawRect(theme.accent, Offset(0f, top), Size(size.width, size.height - top), alpha = if (isEnabled) 1f else 0.4f)
                canvas.restore()
            }
            drawContent()
            glass.rim(this, corner)
        },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Icon(icon, Modifier.padding(bottom = 18.dp).size(24.dp), tint = if (share > 0.17f) theme.onAccent else CosmicLook.cardInk(night))
    }
}

private val ROUND = 26.dp
