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

import android.content.Context
import android.graphics.drawable.Drawable
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import app.cosmic.core.Globe
import app.cosmic.glass.Backdrop
import app.cosmic.glass.GlassKind
import app.cosmic.glass.LocalBackdrop
import app.cosmic.glass.glass
import app.cosmic.glass.keepFor
import app.cosmic.sky.coarse
import app.cosmic.sky.globe
import app.cosmic.world.Face
import app.cosmic.world.Hero
import app.cosmic.world.drawAwayGas
import app.cosmic.world.drawAwayWorld
import com.android.compose.lifecycle.LaunchedEffectWithLifecycle
import com.android.compose.ui.graphics.painter.rememberDrawablePainter
import com.android.systemui.compose.ComposeInitializer
import com.android.systemui.res.R
import com.android.systemui.cosmic.PowerSky.Companion.scale
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

/** One thing the power menu can do. */
class PowerChoice(
    val label: String,
    val icon: Drawable,
    /** Whether the icon is a picture, such as somebody's face, and keeps its colours. */
    val isPicture: Boolean,
    val isEmergency: Boolean,
    /** Whether the phone goes off with it, so that it has to be confirmed. */
    val needsSure: Boolean,
    val press: Runnable,
    val hold: Runnable?,
)

/**
 * The power menu: a black hole in the theme's sky with everything there is to choose around it. What switches the phone off
 * is chosen first and then given to the hole, so that nothing goes off by accident. Everything else happens at once.
 */
class PowerSky(context: Context, choices: List<PowerChoice>) : AbstractComposeView(context) {
    /** The ring to choose from, and those it was opened from. */
    private var rings by mutableStateOf(listOf(choices))
    private var picked by mutableStateOf<PowerChoice?>(null)

    /** Whether the hole has begun to take the phone in. */
    private var isGoing by mutableStateOf(false)

    /** How far the menu is open, from 0 to 1. */
    private var opened by mutableFloatStateOf(1f)

    /** Its own, as the drawer may still be open behind. */
    private val backdrop = Backdrop()

    /** Whether text on it is dark. */
    val isLight: Boolean
        get() = CosmicLook.theme.at(CosmicLook.isNight(context)).world.light

    fun setOpen(share: Float) {
        opened = share
    }

    /** Starts over with other choices. */
    fun setChoices(choices: List<PowerChoice>) {
        rings = listOf(choices)
        picked = null
        isGoing = false
    }

    /** Puts more choices in place of those that are there. */
    fun openRing(choices: List<PowerChoice>) {
        rings = rings + listOf(choices)
        picked = null
    }

    /** Goes back to the ring before. False if this is the first one. */
    fun goBack(): Boolean {
        if (rings.size < 2 || isGoing) return false
        rings = rings.dropLast(1)
        picked = null
        return true
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        backdrop.forget()
    }

    @Composable
    override fun Content() {
        val theme = CosmicLook.current()
        val view = LocalView.current
        val scope = rememberCoroutineScope()
        val hour = remember { LocalTime.now().run { hour + minute / 60f } }
        var time by remember { mutableFloatStateOf(12f) }
        var spin by remember { mutableFloatStateOf(0f) }
        LaunchedEffectWithLifecycle(theme.motion) {
            if (theme.motion.pace == 0f || Settings.Global.getFloat(view.context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) return@LaunchedEffectWithLifecycle
            // The gas comes to rest after a while. The disc goes on, at thirty pictures a second.
            var pace = 1f
            var last = withFrameNanos { it }
            while (true) {
                withFrameNanos { now ->
                    if (now - last < 32_000_000) return@withFrameNanos
                    val seconds = ((now - last) / 1e9f).coerceAtMost(0.1f)
                    last = now
                    spin += seconds * 0.2f * theme.motion.pace
                    if (pace > 0.05f) {
                        time += seconds * pace * theme.motion.pace
                        pace *= 1 - seconds * 0.3f
                    }
                }
            }
        }

        val taken = remember { Animatable(0f) }
        LaunchedEffect(isGoing) { if (!isGoing) taken.snapTo(0f) }
        val girth by animateFloatAsState(if (picked == null) 46f else 54f, spring(0.6f, 300f), label = "hole")
        val hole = remember(theme.accent) {
            Globe(Globe.Kind.HOLE, lerp(Color.White, theme.accent, 0.25f), theme.accent, Color.White, tilt = -0.16f, open = 0.2f)
        }

        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = (opened * 1.5f).coerceIn(0f, 1f) }) {
                Box(Modifier.fillMaxSize().keepFor(backdrop, view) { time; theme }) {
                    Canvas(Modifier.fillMaxSize().coarse(if (theme.world.dunes) 0.75f else 0.34f)) { drawAwayGas(theme, time, hour) }
                    Canvas(Modifier.fillMaxSize()) {
                        drawAwayWorld(theme, time, hour, hero = ABOVE)
                        drawRect(if (theme.world.light) Color(0x40DFEAF1) else Color(0x8004050A))
                    }
                }
            }
            Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                val gone = taken.value
                val radius = lerp(20f, girth, opened).dp.toPx() * scale(this.size.width, this.size.height)
                val far = hypot(this.size.width, this.size.height) / 2 * 1.1f
                globe(hole, center, radius + far * gone * gone * gone, alpha = (opened * 1.5f).coerceIn(0f, 1f), spin = spin + gone * 6)
            }

            val sure = picked
            val hint = if (sure == null) stringResource(R.string.cosmic_power_choose) else stringResource(R.string.cosmic_power_sure, sure.label)
            Box(
                Modifier.align(Alignment.Center).size(140.dp).clip(CircleShape)
                    .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                        if (sure == null || isGoing) return@clickable
                        isGoing = true
                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        // Closing the menu in the meantime stops it.
                        scope.launch {
                            taken.animateTo(1f, tween(560, easing = LinearEasing))
                            sure.press.run()
                        }
                    }
                    // There is nothing to confirm before something is chosen.
                    .then(if (sure == null) Modifier.clearAndSetSemantics {} else Modifier.semantics { contentDescription = hint }),
            )

            CompositionLocalProvider(LocalBackdrop provides backdrop) {
                key(rings) {
                    // The first ring comes with the menu, and those after it out of the hole.
                    val out = remember { Animatable(if (rings.size > 1) 0f else 1f) }
                    LaunchedEffect(Unit) { out.animateTo(1f, spring(0.8f, 260f)) }
                    val turns = remember { angles(rings.last().size) }
                    rings.last().forEachIndexed { i, choice ->
                        Choice(
                            choice,
                            Modifier
                                .layout { measurable, constraints ->
                                    val placed = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                                    layout(constraints.maxWidth, constraints.maxHeight) {
                                        val share = min(opened, out.value)
                                        val angle = turns[i] + (1 - share) * 1.1f
                                        val (wide, high) = reach(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
                                        val x = constraints.maxWidth / 2 + cos(angle) * lerp(40.dp.toPx(), wide, share)
                                        val y = constraints.maxHeight / 2 + sin(angle) * lerp(40.dp.toPx(), high, share)
                                        placed.place((x - placed.width / 2).roundToInt(), (y - 44.dp.toPx()).roundToInt())
                                    }
                                }
                                .graphicsLayer { alpha = min(opened, out.value).coerceIn(0f, 1f) * (1 - taken.value * 3).coerceAtLeast(0f) },
                        )
                    }
                }
            }

            Text(
                hint,
                color = theme.ink, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = BODY, fontSize = 18.sp),
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val placed = measurable.measure(constraints.copy(minWidth = constraints.maxWidth, minHeight = 0))
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            val below = reach(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()).second + 88.dp.toPx()
                            val lowest = constraints.maxHeight - placed.height - 16.dp.roundToPx()
                            placed.place(0, min(constraints.maxHeight / 2 + below.roundToInt(), lowest))
                        }
                    }
                    .graphicsLayer { alpha = opened * (1 - taken.value * 3).coerceAtLeast(0f) }
                    .padding(horizontal = 32.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun Choice(choice: PowerChoice, modifier: Modifier) {
        val theme = CosmicLook.current()
        val view = LocalView.current
        // The buttons stand on the sky, so they are pale or dark as it is, whatever the phone is.
        val night = !theme.world.light
        val chosen = picked === choice
        val touch = remember { MutableInteractionSource() }
        val isPressed by touch.collectIsPressedAsState()
        val isFocused by touch.collectIsFocusedAsState()
        val small by animateFloatAsState(if (isPressed) 0.92f else 1f, spring(0.6f, 500f), label = "press")
        val lit = when {
            choice.isEmergency -> EMERGENCY
            chosen -> theme.accent
            else -> null
        }
        val tint = CosmicLook.cardTint(night)
        Column(
            modifier.width(104.dp)
                .combinedClickable(
                    touch, indication = null, role = Role.Button,
                    onLongClick = choice.hold?.let { hold -> { if (!isGoing) hold.run() } },
                ) {
                    if (isGoing) return@combinedClickable
                    if (choice.needsSure) {
                        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        picked = if (chosen) null else choice
                    } else {
                        picked = null
                        choice.press.run()
                    }
                }
                .semantics { if (choice.needsSure) selected = chosen },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .graphicsLayer {
                        scaleX = small
                        scaleY = small
                    }
                    .size(66.dp)
                    .then(
                        if (lit != null) Modifier.glass(33.dp, lit, GlassKind.CHOSEN, theme.glass, plain = lit)
                        else Modifier.glass(33.dp, tint, GlassKind.CARD, theme.glass, plain = tint.copy(alpha = 0.6f)),
                    )
                    .then(if (isFocused) Modifier.border(2.dp, theme.ink, CircleShape) else Modifier),
                Alignment.Center,
            ) {
                val ink = when {
                    choice.isEmergency -> Color.White
                    chosen -> theme.onAccent
                    else -> CosmicLook.cardInk(night)
                }
                Image(
                    rememberDrawablePainter(choice.icon), null,
                    if (choice.isPicture) Modifier.size(54.dp).clip(CircleShape) else Modifier.size(28.dp),
                    colorFilter = if (choice.isPicture) null else ColorFilter.tint(ink),
                )
            }
            Text(
                choice.label, Modifier.padding(top = 7.dp), color = theme.ink,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = LABEL, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 18.sp),
            )
        }
    }

    companion object {
        /** As many as there is room for around the hole. */
        const val MOST = 8

        private val EMERGENCY = Color(0xFFD5382F)
        internal val BODY = Face(app.cosmic.R.font.cosmic_jost, 400, 18f, variable = true).family
        private val LABEL = Face(app.cosmic.R.font.cosmic_jost, 500, 15f, variable = true).family

        /** The theme's planet stays out of the picture. */
        internal val ABOVE = Hero(0.5f, -0.4f, 0.3f)

        internal fun Density.scale(width: Float, height: Float) = (min(width, height) / 390.dp.toPx()).coerceIn(0.8f, 1.3f)

        /** How far from the hole the choices are, to the side and up. */
        private fun Density.reach(width: Float, height: Float): Pair<Float, Float> {
            val scale = scale(width, height)
            val wide = if (width > height) 250.dp.toPx() else 148.dp.toPx() * scale
            return min(wide, width / 2 - 58.dp.toPx()) to min(180.dp.toPx() * scale, height / 2 - 100.dp.toPx())
        }

        /**
         * Where [count] choices stand, clockwise, the first of them at the top. They keep to an arc above the hole and one below
         * it, as its disc reaches out to both sides.
         */
        private fun angles(count: Int): List<Float> {
            val above = (count + 1) / 2
            fun arc(middle: Int, many: Int): List<Float> {
                val step = when (many) {
                    2 -> 90f
                    3 -> 60f
                    else -> 48f
                }
                return List(many) { middle + (it - (many - 1) / 2f) * step }
            }
            val all = arc(-90, above) + arc(90, count - above)
            val first = (above - 1).coerceAtLeast(0) / 2
            return List(count) { all[(it + first) % count] * (PI / 180).toFloat() }
        }
    }
}

/**
 * What is seen while the phone goes off or starts again. The menu ends with the hole taking everything in, and here the
 * theme's sky comes back out of that darkness, with the hole at rest in it. [more] is what else there is to say.
 */
class ShutdownSky(context: Context, private val message: String, private val reason: String?, more: View?) : FrameLayout(context) {
    init {
        addView(Sky(context, message, reason.takeIf { more == null }, isAlone = more == null))
        more?.let(::addView)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ComposeInitializer.onAttachedToWindow(this)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        ComposeInitializer.onDetachedFromWindow(this)
    }

    private class Sky(context: Context, private val message: String, private val reason: String?, private val isAlone: Boolean) : AbstractComposeView(context) {
        @Composable
        override fun Content() {
            val theme = CosmicLook.current()
            val hour = remember { LocalTime.now().run { hour + minute / 60f } }
            val moves = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f }
            var spin by remember { mutableFloatStateOf(0f) }
            val seen = remember { Animatable(if (moves) 0f else 1f) }
            LaunchedEffect(Unit) {
                if (!moves) return@LaunchedEffect
                launch { seen.animateTo(1f, tween(900)) }
                // The phone is busy closing apps, so thirty pictures a second have to do.
                var last = withFrameNanos { it }
                while (true) {
                    withFrameNanos { now ->
                        if (now - last < 32_000_000) return@withFrameNanos
                        spin += ((now - last) / 1e9f).coerceAtMost(0.1f) * 0.9f
                        last = now
                    }
                }
            }
            val hole = remember(theme.accent) {
                Globe(Globe.Kind.HOLE, lerp(Color.White, theme.accent, 0.25f), theme.accent, Color.White, tilt = -0.16f, open = 0.2f)
            }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = seen.value }) {
                Canvas(Modifier.fillMaxSize().coarse(if (theme.world.dunes) 0.75f else 0.34f)) { drawAwayGas(theme, 12f, hour) }
                Canvas(Modifier.fillMaxSize()) {
                    drawAwayWorld(theme, 12f, hour, hero = PowerSky.ABOVE)
                    drawRect(if (theme.world.light) Color(0x40DFEAF1) else Color(0x8004050A))
                }
                if (!isAlone) return@Box
                Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                    globe(hole, center, lerp(30f, 54f, seen.value).dp.toPx() * scale(size.width, size.height), spin = spin)
                }
                Column(
                    Modifier
                        .layout { measurable, constraints ->
                            val placed = measurable.measure(constraints.copy(minWidth = constraints.maxWidth, minHeight = 0))
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                val below = 132.dp.toPx() * scale(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
                                placed.place(0, min(constraints.maxHeight / 2 + below.roundToInt(), constraints.maxHeight - placed.height - 24.dp.roundToPx()))
                            }
                        }
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    reason?.let {
                        Text(
                            it, Modifier.padding(bottom = 6.dp), color = theme.ink.copy(alpha = 0.78f), textAlign = TextAlign.Center,
                            style = TextStyle(fontFamily = PowerSky.BODY, fontSize = 16.sp),
                        )
                    }
                    Text(
                        message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = theme.ink, textAlign = TextAlign.Center,
                        style = TextStyle(fontFamily = PowerSky.BODY, fontSize = 24.sp),
                    )
                }
            }
        }
    }
}
