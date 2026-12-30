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
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Shader
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.cosmic.glass.GlassKind
import app.cosmic.glass.GlassPane

/**
 * Glass for a notification. A card is moved by its list without being drawn again, but what it bends depends on where it
 * is, so it looks before every frame whether it has been moved.
 */
class CardGlass(private val view: View) {
    private val pane = GlassPane()
    private val at = Matrix()
    private val now = Matrix()
    private val shape = Path()
    private var shown = false

    private val beforeFrame = ViewTreeObserver.OnPreDrawListener {
        if (shown && view.isShown) {
            now.reset()
            view.transformMatrixToGlobal(now)
            if (now != at) view.invalidate()
        }
        true
    }

    fun attach() = view.viewTreeObserver.addOnPreDrawListener(beforeFrame)

    fun detach() {
        view.viewTreeObserver.removeOnPreDrawListener(beforeFrame)
        shown = false
    }

    /** Draws the card's glass. False when there is no sky behind it, and it has to look as it does anywhere else. */
    fun draw(canvas: Canvas, bounds: Rect, corners: FloatArray, alpha: Int, apart: Boolean): Boolean {
        val radii = if (apart) FloatArray(8) { ROUND * view.resources.displayMetrics.density } else corners
        val sky = CosmicLook.backdrop
        shown = sky.isReady && canvas.isHardwareAccelerated && !bounds.isEmpty
        if (!shown) return false
        sky.watch(view)
        at.reset()
        view.transformMatrixToGlobal(at)
        val here = Matrix(at).apply { preTranslate(bounds.left.toFloat(), bounds.top.toFloat()) }
        val width = bounds.width().toFloat()
        val height = bounds.height().toFloat()
        val round = maxOf(radii[0], radii[4])
        val saved = if (alpha < 255) canvas.saveLayerAlpha(null, alpha) else canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        // The glass has a shadow that would end at the edges of the view.
        shape.rewind()
        shape.addRoundRect(0f, 0f, width, height, radii, Path.Direction.CW)
        canvas.clipPath(shape)
        val drawn = pane.draw(
            canvas, sky, here, width, height, round,
            CosmicLook.cardTint(CosmicLook.isNight(view.context)), GlassKind.CARD, view.resources.displayMetrics.density,
            CosmicLook.theme.glass,
        )
        canvas.restoreToCount(saved)
        return drawn
    }

    /** A card over another app: there is nothing of ours to bend, so it is nearly solid, with the light on its edge. */
    fun drawPopUp(canvas: Canvas, bounds: Rect, alpha: Int) {
        val density = view.resources.displayMetrics.density
        val night = CosmicLook.isNight(view.context)
        val theme = CosmicLook.theme.at(night)
        val left = bounds.left.toFloat()
        val top = bounds.top.toFloat()
        val right = bounds.right.toFloat()
        val bottom = bounds.bottom.toFloat()
        val round = minOf(ROUND * density, bounds.height() / 2f)
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = CosmicLook.cardTint(night).toArgb()
        paint.alpha = (alpha * 0.97f).toInt()
        canvas.drawRoundRect(left, top, right, bottom, round, round, paint)
        val half = density / 2
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = density
        paint.shader = LinearGradient(left, top, left, bottom, theme.accent.copy(alpha = 0.7f).toArgb(), theme.accent.copy(alpha = 0.12f).toArgb(), Shader.TileMode.CLAMP)
        paint.alpha = alpha
        canvas.drawRoundRect(left + half, top + half, right - half, bottom - half, round - half, round - half, paint)
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private companion object {
        /** The corner of a card that stands by itself, in dp. */
        const val ROUND = 24f
    }
}
