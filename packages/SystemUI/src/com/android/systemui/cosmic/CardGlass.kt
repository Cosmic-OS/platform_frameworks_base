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

import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.ViewTreeObserver
import android.widget.ImageView
import androidx.compose.ui.graphics.toArgb
import app.cosmic.glass.Backdrop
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
    private var behind: Backdrop? = null

    private val beforeFrame = ViewTreeObserver.OnPreDrawListener {
        if (behind !== CosmicLook.behind) {
            // The drawer came over the lock screen, or left it.
            behind = CosmicLook.behind
            view.invalidate()
        } else if (shown && view.isShown) {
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
        val sky = CosmicLook.behind
        shown = sky != null && canvas.isHardwareAccelerated && !bounds.isEmpty
        if (sky == null || !shown) return false
        sky.watch(view)
        at.reset()
        view.transformMatrixToGlobal(at)
        val here = Matrix(at).apply { preTranslate(bounds.left.toFloat(), bounds.top.toFloat()) }
        val width = bounds.width().toFloat()
        val height = bounds.height().toFloat()
        val round = maxOf(radii[0], radii[4])
        val night = CosmicLook.isNight(view.context)
        val saved = if (alpha < 255) canvas.saveLayerAlpha(null, alpha) else canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        // The glass has a shadow that would end at the edges of the view.
        shape.rewind()
        shape.addRoundRect(0f, 0f, width, height, radii, Path.Direction.CW)
        canvas.clipPath(shape)
        val drawn = pane.draw(
            canvas, sky, here, width, height, round,
            CosmicLook.cardTint(night), if (sky === CosmicLook.stage) CosmicLook.stageKind(night) else GlassKind.CARD, view.resources.displayMetrics.density,
            CosmicLook.theme.glass,
        )
        canvas.restoreToCount(saved)
        return drawn
    }

    /** A card over another app. There is nothing of ours to bend, so the system frosts what is there. */
    fun drawPopUp(canvas: Canvas, bounds: Rect, alpha: Int) {
        val night = CosmicLook.isNight(view.context)
        val round = minOf(ROUND * view.resources.displayMetrics.density, bounds.height() / 2f)
        val left = bounds.left.toFloat()
        val top = bounds.top.toFloat()
        val right = bounds.right.toFloat()
        val bottom = bounds.bottom.toFloat()
        val tint = CosmicLook.cardTint(night).copy(alpha = if (night) 0.62f else 0.7f)
        over.draw(canvas, left, top, right, bottom, round, tint, alpha = alpha / 255f)
        over.light(canvas, left, top, right, bottom, round, alpha / 255f)
    }

    private val over = WindowGlass(view)

    private companion object {
        /** The corner of a card that stands by itself, in dp. */
        const val ROUND = 24f
    }
}

/** Glass for a button that stands below the notifications and is moved with them. [gap] is left free above and below it, and [side] beside what is in it, in dp. */
class ButtonGlass(private val view: View, private val gap: Float = GAP, private val side: Float = SIDE) : Drawable() {
    private val glass = CardGlass(view)
    private val density = view.resources.displayMetrics.density
    private val box = Rect()
    private var strength = 255

    init {
        if (view.isAttachedToWindow) glass.attach()
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = glass.attach()

            override fun onViewDetachedFromWindow(v: View) = glass.detach()
        })
    }

    override fun draw(canvas: Canvas) {
        box.set(bounds)
        box.inset(0, (gap * density).toInt())
        if (!glass.draw(canvas, box, NONE, strength, apart = true)) glass.drawPopUp(canvas, box, strength)
    }

    override fun getPadding(padding: Rect): Boolean {
        val beside = (side * density).toInt()
        padding.set(beside, 0, beside, 0)
        return side > 0
    }

    override fun setAlpha(alpha: Int) {
        strength = alpha
        invalidateSelf()
    }

    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    companion object {
        private const val GAP = 4f
        private const val SIDE = 20f
        private val NONE = FloatArray(8)

        /** Puts [button] on glass, once: it follows the theme by itself. */
        @JvmStatic
        fun on(button: View, press: Int) {
            if ((button.background as? RippleDrawable)?.findDrawableByLayerId(GLASS) != null) return
            val density = button.resources.displayMetrics.density
            val mask = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 100 * density
            }
            val gap = (GAP * density).toInt()
            button.background = RippleDrawable(ColorStateList.valueOf(press), ButtonGlass(button), InsetDrawable(mask, 0, gap, 0, gap)).apply { setId(0, GLASS) }
        }

        private const val GLASS = android.R.id.background

        /** Shows a shortcut of our lock screen on glass, and in the accent while it [isOn]. False if the lock screen isn't ours. */
        @JvmStatic
        fun shortcut(button: ImageView, isOn: Boolean): Boolean {
            if (!CosmicLook.lock.isOn) return false
            val theme = CosmicLook.theme
            if (isOn) {
                button.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(theme.accent.toArgb())
                }
            } else if (button.background !is ButtonGlass) {
                button.background = ButtonGlass(button, 0f, 0f)
            }
            button.drawable?.setTint(if (isOn) theme.onAccent.toArgb() else CosmicLook.cardText(button.context))
            return true
        }
    }
}
