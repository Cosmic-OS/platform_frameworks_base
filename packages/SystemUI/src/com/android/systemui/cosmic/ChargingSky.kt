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

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.text.format.DateFormat
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.core.Globe
import app.cosmic.sky.Light
import app.cosmic.sky.coarse
import app.cosmic.sky.globe
import app.cosmic.world.Face
import app.cosmic.world.drawAwayGas
import com.android.systemui.compose.ComposeInitializer
import com.android.systemui.res.R
import java.text.NumberFormat
import java.time.LocalTime
import java.util.Date
import java.util.function.Consumer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What the lock screen shows for a moment when the phone begins to charge: an eclipse whose light goes round with the
 * battery and grows with it, over the theme's sky.
 */
class ChargingSky private constructor(context: Context, private val level: Int, private val onGone: () -> Unit) : AbstractComposeView(context) {
    private var isLeaving by mutableStateOf(false)

    fun leave() {
        isLeaving = true
    }

    @Composable
    override fun Content() {
        val theme = CosmicLook.current()
        val hour = remember { LocalTime.now().run { hour + minute / 60f } }
        val seen = remember { Animatable(0f) }
        val fill = remember { Animatable(0f) }
        var time by remember { mutableFloatStateOf(12f) }
        LaunchedEffect(theme.motion) {
            val first = withFrameNanos { it }
            while (theme.motion.pace > 0f) withFrameNanos { time = 12f + (it - first) / 1e9f * theme.motion.pace }
        }
        LaunchedEffect(Unit) {
            launch { seen.animateTo(1f, tween(320)) }
            fill.animateTo(level / 100f, tween(1300, delayMillis = 120, easing = FastOutSlowInEasing))
            delay(1500)
            leave()
        }
        LaunchedEffect(isLeaving) {
            if (!isLeaving) return@LaunchedEffect
            seen.animateTo(0f, tween(380))
            onGone()
        }
        // The system has to work out how long it takes, which it doesn't know at once.
        val until by produceState<String?>(null) {
            val left = withContext(Dispatchers.IO) { runCatching { context.getSystemService(BatteryManager::class.java)?.computeChargeTimeRemaining() }.getOrNull() ?: -1L }
            if (left > 0) value = DateFormat.getTimeFormat(context).format(Date(System.currentTimeMillis() + left))
        }
        val eclipse = remember(theme.accent) {
            val glow = if (level <= LOW) RED else lerp(Color(0xFFE9A184), theme.accent, 0.55f)
            Globe(Globe.Kind.ECLIPSE, Color(0xFF0C0B10), Color.Black, Color(0xFFFFF0DC), glow = glow)
        }

        Box(Modifier.fillMaxSize().graphicsLayer { alpha = seen.value }) {
            Canvas(Modifier.fillMaxSize().coarse(0.34f)) { drawAwayGas(theme, time, hour) }
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Color(0xB804050A))
                val full = fill.value
                // The bead starts at the top and stops where the battery is, like the hand of a clock.
                val turn = full * 2 * PI.toFloat()
                globe(
                    eclipse, center, radius(size.width, size.height, full), spin = time * 0.5f,
                    light = Light(sin(turn), -cos(turn), 0.2f), flare = 0.4f + 0.7f * full,
                )
            }
            val shown by remember { derivedStateOf { (fill.value * 100).roundToInt() } }
            Text(
                NumberFormat.getPercentInstance().format(shown / 100.0), Modifier.align(Alignment.Center),
                color = Color.White, maxLines = 1, softWrap = false, style = TextStyle(fontFamily = NUMBER, fontSize = 62.sp),
            )
            Text(
                when {
                    level >= 100 -> stringResource(R.string.cosmic_charge_full)
                    until != null -> stringResource(R.string.cosmic_charge_until, until!!)
                    else -> stringResource(R.string.cosmic_charge_now)
                },
                color = Color.White, textAlign = TextAlign.Center, style = TextStyle(fontFamily = BODY, fontSize = 18.sp),
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val placed = measurable.measure(constraints.copy(minWidth = constraints.maxWidth, minHeight = 0))
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            val below = radius(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), 1f) * 1.65f
                            placed.place(0, min(constraints.maxHeight / 2 + below.roundToInt(), constraints.maxHeight - placed.height - 24.dp.roundToPx()))
                        }
                    }
                    .padding(horizontal = 32.dp),
            )
        }
    }

    companion object {
        private const val TAG = "ChargingSky"
        private const val LOW = 15
        private val RED = Color(0xFFFF5A3C)
        private val NUMBER = Face(app.cosmic.R.font.cosmic_jost, 400, 62f, variable = true).family
        private val BODY = Face(app.cosmic.R.font.cosmic_jost, 400, 18f, variable = true).family

        /** Plugging in wakes the phone, which takes a moment. */
        private const val WAKING = 350L

        private val main = Handler(Looper.getMainLooper())
        private var root: View? = null

        private fun Density.radius(width: Float, height: Float, full: Float) = (92 + 14 * full).dp.toPx() * (min(width, height) / 390.dp.toPx()).coerceIn(0.8f, 1.3f)

        /**
         * Shows it if the phone is locked. False if it isn't: somebody is using it then, and nothing may get in their way.
         */
        @JvmStatic
        fun show(context: Context, windows: WindowManager, level: Int): Boolean {
            val keyguard = context.getSystemService(KeyguardManager::class.java) ?: return false
            if (!CosmicLook.choices.chargingSky || level < 0 || !keyguard.isKeyguardLocked) return false
            main.postDelayed({
                val isAwake = context.getSystemService(PowerManager::class.java)?.isInteractive == true
                if (root == null && isAwake && keyguard.isKeyguardLocked) open(context, windows, level)
            }, WAKING)
            return true
        }

        @SuppressLint("ClickableViewAccessibility")
        private fun open(context: Context, windows: WindowManager, level: Int) {
            lateinit var close: () -> Unit
            val sky = ChargingSky(context, level) { close() }
            val watch = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = if (intent.action == Intent.ACTION_SCREEN_OFF) close() else sky.leave()
            }
            val frame = object : FrameLayout(context) {
                override fun onAttachedToWindow() {
                    super.onAttachedToWindow()
                    ComposeInitializer.onAttachedToWindow(this)
                }

                override fun onDetachedFromWindow() {
                    super.onDetachedFromWindow()
                    ComposeInitializer.onDetachedFromWindow(this)
                }

                override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                    if (event.actionMasked == MotionEvent.ACTION_DOWN) sky.leave()
                    return true
                }
            }
            close = {
                if (root === frame) {
                    root = null
                    context.unregisterReceiver(watch)
                    windows.removeViewImmediate(frame)
                }
            }
            frame.addView(sky)
            val params = WindowManager.LayoutParams().apply {
                width = WindowManager.LayoutParams.MATCH_PARENT
                height = WindowManager.LayoutParams.MATCH_PARENT
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                format = PixelFormat.TRANSLUCENT
                type = WindowManager.LayoutParams.TYPE_KEYGUARD_DIALOG
                fitInsetsTypes = 0
                title = "Charging Eclipse"
                flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                packageName = context.opPackageName
                setTrustedOverlay()
            }
            try {
                windows.addView(frame, params)
                root = frame
                val filter = IntentFilter(Intent.ACTION_USER_PRESENT).apply { addAction(Intent.ACTION_SCREEN_OFF) }
                context.registerReceiver(watch, filter, Context.RECEIVER_EXPORTED)
            } catch (e: WindowManager.BadTokenException) {
                Log.w(TAG, "Could not show it", e)
            }
        }
    }
}
