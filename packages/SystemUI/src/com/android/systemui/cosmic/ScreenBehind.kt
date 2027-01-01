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

import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManagerGlobal
import android.window.ScreenCaptureInternal
import android.window.ScreenCaptureInternal.CaptureArgs
import android.window.ScreenCaptureInternal.ScreenCaptureListener
import android.window.ScreenCaptureInternal.ScreenshotHardwareBuffer
import androidx.core.view.doOnPreDraw
import app.cosmic.glass.Backdrop
import java.util.WeakHashMap
import java.util.concurrent.Executor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What is on the screen behind a small window that is there for a moment, so that its glass can bend it. It is looked at again
 * and again for as long as the window is there, as an app behind it may move. [root] is any view that fills the window.
 */
class ScreenBehind private constructor(private val root: View, private val background: Executor) : View.OnAttachStateChangeListener {
    /** Empty while nothing can be seen, or while an app doesn't want to be seen. The system's frost has to do then. */
    val picture = Backdrop()

    private val next = Runnable { look() }
    private val beforeFrame = ViewTreeObserver.OnPreDrawListener {
        picture.followMoves()
        true
    }
    private var last: Bitmap? = null
    private var older: Bitmap? = null
    private var window: Any? = null

    /** Done once it has looked for the first time, whether there was something to be seen or not. */
    private var first = CompletableDeferred<Unit>()

    override fun onViewAttachedToWindow(view: View) {
        window = root.viewRootImpl?.also { all[it] = this }
        first = CompletableDeferred()
        root.viewTreeObserver.addOnPreDrawListener(beforeFrame)
        // It has no size yet, and then there is nothing to look at.
        if (root.width > 0) look() else root.doOnPreDraw { look() }
    }

    override fun onViewDetachedFromWindow(view: View) {
        all.remove(window)
        window = null
        root.viewTreeObserver.removeOnPreDrawListener(beforeFrame)
        root.removeCallbacks(next)
        picture.forget()
        // They are as large as a part of the screen, and there are many of them in a second, so they don't wait to be collected.
        older?.recycle()
        older = null
        last = null
    }

    private fun look() {
        val surface = root.viewRootImpl?.surfaceControl?.takeIf { it.isValid }
        val display = root.display
        if (surface == null || display == null || !root.isShown || root.width == 0) return again()
        val density = root.resources.displayMetrics.density
        val screen = root.context.resources.configuration.windowConfiguration.maxBounds
        val at = IntArray(2).also(root::getLocationOnScreen)
        // Glass shows what is beside it too, and mirrors what is above it.
        val room = (ROOM * density).toInt()
        val part = Rect(at[0] - room, at[1] - room, at[0] + root.width + room, at[1] + root.height + room)
        if (!part.intersect(0, 0, screen.width(), screen.height())) return again()
        background.execute {
            // The window itself is left out, or it would see itself for ever.
            val args = CaptureArgs.Builder().setSourceCrop(part).setExcludeLayers(arrayOf(surface)).build()
            val listener = ScreenCaptureListener { shot, _ -> root.post { show(shot, part, density) } }
            runCatching { WindowManagerGlobal.getWindowManagerService()!!.captureDisplay(display.displayId, args, listener) }
                .onFailure { Log.w("ScreenBehind", "The screen can't be seen", it) }
        }
    }

    private fun show(shot: ScreenshotHardwareBuffer?, part: Rect, density: Float) {
        if (window == null) {
            shot?.hardwareBuffer?.close()
            return
        }
        val seen = shot?.takeUnless { it.containsSecureLayers() }?.asBitmap()
        // The bitmap has a hold of its own on what was seen.
        shot?.hardwareBuffer?.close()
        if (seen == null) {
            picture.forget()
            first.complete(Unit)
            root.invalidate()
        } else {
            picture.hold(part.left, part.top, part.width(), part.height(), density) { it.drawBitmap(seen, null, Rect(0, 0, part.width(), part.height()), null) }
            // The one before may still be on its way to the screen, but not the one before that.
            older?.recycle()
            older = last
            last = seen
            first.complete(Unit)
        }
        again()
    }

    private fun again() {
        root.removeCallbacks(next)
        if (window != null) root.postDelayed(next, PAUSE)
    }

    companion object {
        private val all = WeakHashMap<Any, ScreenBehind>()

        /** In dp. */
        private const val ROOM = 40f

        /** Between two looks, in milliseconds. */
        private const val PAUSE = 66L

        /** How long a window may wait for its first look, in milliseconds. */
        private const val PATIENCE = 160L

        /** What is behind the window of [view], if somebody looks. */
        fun of(view: View): Backdrop? = view.viewRootImpl?.let { all[it] }?.picture

        /** Waits until it is known what is behind the window of [view], or until nobody would want to wait any longer. */
        suspend fun ready(view: View) {
            val behind = view.viewRootImpl?.let { all[it] } ?: return
            withTimeoutOrNull(PATIENCE) { behind.first.await() }
        }

        /** Looks behind the window of [root] whenever it is there. */
        fun watch(root: View, background: Executor) {
            val behind = ScreenBehind(root, background)
            root.addOnAttachStateChangeListener(behind)
            if (root.isAttachedToWindow) behind.onViewAttachedToWindow(root)
        }
    }
}
