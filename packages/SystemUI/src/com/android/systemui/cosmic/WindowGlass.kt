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
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.AttributeSet
import android.view.CrossWindowBlurListeners
import android.view.View
import android.widget.ImageView
import androidx.annotation.Keep
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import app.cosmic.glass.GlassKind
import app.cosmic.glass.GlassLight
import app.cosmic.glass.GlassPane
import com.android.internal.graphics.drawable.BackgroundBlurDrawable
import kotlin.math.min
import kotlin.math.roundToInt
import org.xmlpull.v1.XmlPullParser

/**
 * Glass in a window over another app. What is behind belongs to that app, so the system's compositor frosts it for us, unless
 * [ScreenBehind] looks at it: then the glass bends it as any other does.
 */
class WindowGlass(private val view: View) {
    private var blur: BackgroundBlurDrawable? = null
    private var root: Any? = null
    private var told: List<Float>? = null
    private val light = GlassLight()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pane = GlassPane()
    private val place = Matrix()
    private val shape = Path()

    /** Where the canvas begins within the view, for what is drawn as a part of it. */
    var origin = Offset.Zero

    /** Draws a pane of real glass, or says that nothing is known of what is behind it. */
    private fun bend(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, corner: Float, tint: Color, alpha: Float): Boolean {
        val behind = ScreenBehind.of(view) ?: return false
        behind.watch(view)
        // What Compose draws is drawn again when this changes.
        behind.version
        place.reset()
        view.transformMatrixToGlobal(place)
        place.preTranslate(origin.x + left, origin.y + top)
        val saved = canvas.save()
        canvas.translate(left, top)
        // The glass has a shadow that would end at the edges of the view.
        shape.rewind()
        shape.addRoundRect(0f, 0f, right - left, bottom - top, corner, corner, Path.Direction.CW)
        canvas.clipPath(shape)
        val drawn = pane.draw(canvas, behind, place, right - left, bottom - top, corner, tint.copy(alpha = 1f), GlassKind.CARD, view.resources.displayMetrics.density, CosmicLook.theme.glass, alpha = alpha)
        canvas.restoreToCount(saved)
        return drawn
    }

    /** Draws a pane. [clear] is how much shows through, from 0 for none to 1 for real glass. */
    fun draw(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, corner: Float, tint: Color, clear: Float = 1f, alpha: Float = 1f) {
        if (clear >= 1f && bend(canvas, left, top, right, bottom, corner, tint, alpha)) return
        val frost = frost()
        val frosts = frost != null && canvas.isHardwareAccelerated && CrossWindowBlurListeners.getInstance().isCrossWindowBlurEnabled
        if (frosts && clear > 0f) {
            frost!!.setCornerRadius(corner)
            frost.setBlurRadius((BLUR * view.resources.displayMetrics.density * clear).roundToInt())
            frost.setBounds(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())
            frost.alpha = (255 * alpha).roundToInt()
            frost.draw(canvas)
            tell(listOf(left, top, right, bottom, corner, clear, alpha))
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

    /**
     * The compositor hears of a change to the frost with the frame after the one it was made in. A window that stands still has
     * no such frame, and its glass would stay clear.
     */
    private fun tell(now: List<Float>) {
        if (now == told) return
        told = now
        view.postInvalidateOnAnimation()
    }

    /** The frost belongs to one window, and a notification may be moved to another. */
    private fun frost(): BackgroundBlurDrawable? {
        val now = view.viewRootImpl ?: return null
        if (now !== root) {
            root = now
            told = null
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

/** Glass for a sheet that rises from the bottom edge of the screen: round at the top, and going on below the edge. */
@Composable
fun Modifier.sheetGlass(corner: Dp): Modifier {
    val glass = rememberWindowGlass()
    val tint = dialogTint(isSystemInDarkTheme())
    return this then
        Modifier.drawWithContent {
            val round = corner.toPx()
            drawIntoCanvas {
                val canvas = it.nativeCanvas
                canvas.save()
                canvas.clipRect(0f, 0f, size.width, size.height)
                glass.draw(canvas, 0f, 0f, size.width, size.height + round, round, tint)
                glass.light(canvas, 0f, 0f, size.width, size.height + round, round)
                canvas.restore()
            }
            drawContent()
        }
}

/** There is text all over a dialog, so its glass is less clear than that of a slider. */
private fun dialogTint(night: Boolean): Color = CosmicLook.cardTint(night).copy(alpha = if (night) 0.62f else 0.72f)

/**
 * The background of every dialog, named in the dialog themes. It is a shape like the one it stands in for, as dialogs grow
 * out of tiles by changing the corners and the colour of their shape.
 */
@Keep
class DialogGlass : GradientDrawable() {
    private var night = true
    private var glass: WindowGlass? = null
    private var host: View? = null

    override fun inflate(r: Resources, parser: XmlPullParser, attrs: AttributeSet, theme: Resources.Theme?) {
        super.inflate(r, parser, attrs, theme)
        night = (theme?.resources ?: r).configuration.isNightModeActive
    }

    /** A copy made from the shape's own state would be a plain shape, so this is read anew each time. That also means that its corners can't come from the theme. */
    override fun getConstantState(): ConstantState? = null

    /** A shadow would be seen through the glass. */
    override fun getOutline(outline: Outline) {
        super.getOutline(outline)
        outline.alpha = 0f
    }

    override fun draw(canvas: Canvas) {
        val glass = glass() ?: return super.draw(canvas)
        val radii = cornerRadii
        val most = min(bounds.width(), bounds.height()) / 2f
        val top = min(radii?.get(0) ?: cornerRadius, most)
        // A sheet has corners only at the top. It goes on below the edge of the screen.
        val beyond = if (top >= 1f && (radii?.get(4) ?: top) < 1f) top else 0f
        val left = bounds.left.toFloat()
        val right = bounds.right.toFloat()
        val bottom = bounds.bottom + beyond
        canvas.save()
        canvas.clipRect(bounds)
        glass.draw(canvas, left, bounds.top.toFloat(), right, bottom, top, dialogTint(night), alpha = alpha / 255f)
        glass.light(canvas, left, bounds.top.toFloat(), right, bottom, top, alpha / 255f)
        canvas.restore()
    }

    /** While a dialog grows out of a tile, its background is taken from its view and drawn by something else. */
    private fun glass(): WindowGlass? {
        var from: Any? = callback
        while (from is Drawable) from = from.callback
        if (from is View && from !== host) {
            host = from
            glass = WindowGlass(from)
        }
        return glass
    }
}

/** Glass behind a button or a group of them in a small window. It takes its corners from its shape, as whoever animates it changes those. */
class PaneGlass(private val host: View) : GradientDrawable() {
    private val glass = WindowGlass(host)

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return
        val left = bounds.left.toFloat()
        val top = bounds.top.toFloat()
        val right = bounds.right.toFloat()
        val bottom = bounds.bottom.toFloat()
        // The volume panel sets each corner by itself, and there is no single radius then.
        val corner = min(cornerRadii?.max() ?: cornerRadius, min(bounds.width(), bounds.height()) / 2f)
        val night = CosmicLook.isNight(host.context)
        glass.draw(canvas, left, top, right, bottom, corner, CosmicLook.cardTint(night).copy(alpha = if (night) 0.5f else 0.62f), alpha = alpha / 255f)
        glass.light(canvas, left, top, right, bottom, corner, alpha / 255f)
    }

    override fun getConstantState(): ConstantState? = null

    companion object {
        /** Puts a round button on glass that takes the colour of the theme for a moment when it is pressed. */
        fun under(button: ImageView) {
            val round = 200 * button.resources.displayMetrics.density
            val mask = GradientDrawable().apply {
                setColor(AndroidColor.WHITE)
                cornerRadius = round
            }
            val accent = CosmicLook.theme.accent.copy(alpha = 0.5f).toArgb()
            button.background = RippleDrawable(ColorStateList.valueOf(accent), PaneGlass(button).apply { cornerRadius = round }, mask)
            button.imageTintList = ColorStateList.valueOf(CosmicLook.cardText(button.context))
        }
    }
}
