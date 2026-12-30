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

import android.graphics.Canvas
import android.graphics.Paint
import android.view.CrossWindowBlurListeners
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import app.cosmic.glass.GlassLight
import com.android.internal.graphics.drawable.BackgroundBlurDrawable
import kotlin.math.roundToInt

/** Glass in a window over another app. What is behind belongs to that app, so the system's compositor frosts it for us. */
class WindowGlass(private val view: View) {
    private var blur: BackgroundBlurDrawable? = null
    private var root: Any? = null
    private val light = GlassLight()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Draws a pane. [clear] is how much shows through, from 0 for none to 1 for real glass. */
    fun draw(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, corner: Float, tint: Color, clear: Float = 1f, alpha: Float = 1f) {
        val frost = frost()
        val frosts = frost != null && canvas.isHardwareAccelerated && CrossWindowBlurListeners.getInstance().isCrossWindowBlurEnabled
        if (frosts && clear > 0f) {
            frost!!.setCornerRadius(corner)
            frost.setBlurRadius((BLUR * view.resources.displayMetrics.density * clear).roundToInt())
            frost.setBounds(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())
            frost.alpha = (255 * alpha).roundToInt()
            frost.draw(canvas)
        }
        val solid = if (frosts) 1f - (1f - tint.alpha) * clear else 0.97f
        paint.color = tint.copy(alpha = (solid * alpha).coerceIn(0f, 1f)).toArgb()
        canvas.drawRoundRect(left, top, right, bottom, corner, corner, paint)
    }

    fun light(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, corner: Float, alpha: Float = 1f) =
        light.draw(canvas, left, top, right, bottom, corner, view.resources.displayMetrics.density, alpha)

    /** As [draw], as big as [scope]. */
    fun draw(scope: DrawScope, corner: Float, tint: Color, clear: Float = 1f) = with(scope) {
        drawIntoCanvas { draw(it.nativeCanvas, 0f, 0f, size.width, size.height, corner, tint, clear) }
    }

    fun rim(scope: DrawScope, corner: Float) = with(scope) {
        drawIntoCanvas { light(it.nativeCanvas, 0f, 0f, size.width, size.height, corner) }
    }

    /** The frost belongs to one window, and a notification may be moved to another. */
    private fun frost(): BackgroundBlurDrawable? {
        val now = view.viewRootImpl ?: return null
        if (now !== root) {
            root = now
            blur = now.createBackgroundBlurDrawable()
        }
        return blur
    }

    private companion object {
        /** In dp. */
        const val BLUR = 28f
    }
}

@Composable
fun rememberWindowGlass(): WindowGlass {
    val view = LocalView.current
    return remember(view) { WindowGlass(view) }
}
