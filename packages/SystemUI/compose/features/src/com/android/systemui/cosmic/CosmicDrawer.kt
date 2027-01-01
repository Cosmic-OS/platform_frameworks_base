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

import android.text.BidiFormatter
import android.text.format.DateFormat
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.cosmic.glass.Backdrop
import app.cosmic.glass.GlassKind
import app.cosmic.glass.LocalBackdrop
import app.cosmic.glass.glass
import app.cosmic.glass.keepFor
import app.cosmic.sky.Scenery
import app.cosmic.sky.globe
import app.cosmic.world.Face
import app.cosmic.world.Hero
import app.cosmic.world.Worlds
import app.cosmic.world.drawAwayGas
import app.cosmic.world.drawAwayWorld
import app.cosmic.world.wornWith
import com.android.compose.lifecycle.DisposableEffectWithLifecycle
import com.android.compose.lifecycle.LaunchedEffectWithLifecycle
import com.android.compose.theme.LocalAndroidColorScheme
import com.android.compose.ui.graphics.drawInOverlay
import com.android.systemui.brightness.domain.model.GammaBrightness
import com.android.systemui.brightness.ui.compose.readShowAutoBrightness
import com.android.systemui.brightness.ui.viewmodel.BrightnessSliderViewModel
import com.android.systemui.brightness.ui.viewmodel.Drag
import com.android.systemui.res.R
import com.android.systemui.shade.ui.viewmodel.ShadeHeaderViewModel
import com.android.systemui.util.policy.PolicyRestriction
import com.android.systemui.volume.panel.component.volume.slider.ui.viewmodel.SliderViewModel
import java.time.LocalTime
import java.util.Date
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Wears the phone's theme: its accent for what is on, and glass where stock has plain surfaces. */
@Composable
fun CosmicColors(
    onSky: Boolean = false,
    /** Whether there is a sky of ours behind it for glass to bend. A panel that floats over an app has none. */
    glass: Boolean = true,
    sky: Backdrop = CosmicLook.backdrop,
    content: @Composable () -> Unit,
) {
    val theme = CosmicLook.current()
    val night = isSystemInDarkTheme()
    val ink = if (onSky) theme.ink else CosmicLook.cardInk(night)
    val scheme = MaterialTheme.colorScheme
    val colors = remember(theme, scheme, ink) {
        scheme.copy(
            primary = theme.accent,
            onPrimary = theme.onAccent,
            secondary = theme.accent,
            onSecondary = theme.onAccent,
            onSurface = ink,
            onSurfaceVariant = ink.copy(alpha = 0.74f),
        )
    }
    val android = LocalAndroidColorScheme.current
    val surfaces = remember(android, ink) { android.copy(surfaceEffect1 = ink.copy(alpha = 0.1f), surfaceEffect2 = ink.copy(alpha = 0.16f)) }
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalAndroidColorScheme provides surfaces, LocalBackdrop provides sky.takeIf { glass }, content = content)
    }
}

/** How many skies are showing. While one panel takes over from the other there are two of the same. */
private var skies = 0

/** The time in the sky and how fast it still goes. All skies share it, so that two side by side are one. */
private var skyTime by mutableFloatStateOf(12f)
private var skyPace = 0f
private var skyHour by mutableFloatStateOf(12f)

/** Whether every picture was there when the sky was last drawn. Then it doesn't matter which others arrive. */
private var skyIsWhole = false

/** The sky that moves the time on. */
private var skyMover: Any? = null

/**
 * The theme's sky behind a panel. It is always as big as the window, whatever has been pulled down so far. It drifts for a
 * few seconds and then rests, so an open drawer costs nothing.
 */
@Composable
fun CosmicSky(modifier: Modifier = Modifier, isMoving: () -> Boolean = { false }) {
    val theme = CosmicLook.current()
    val window = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val size = with(density) { Modifier.requiredSize(window.width.toDp(), window.height.toDp()) }
    var seen by remember { mutableIntStateOf(0) }
    DisposableEffectWithLifecycle(Unit) {
        // The drawer is opened in the middle of a swipe. It begins with the sky it was closed with, which is there already,
        // unless that is from another time of the day.
        if (skies++ == 0 && abs(hourNow() - skyHour) > 0.25f) skyHour = hourNow()
        CosmicLook.backdrop.stir()
        seen++
        onDispose { if (--skies <= 0) CosmicLook.backdrop.rest() }
    }
    val still = android.provider.Settings.Global.getFloat(LocalContext.current.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    LaunchedEffectWithLifecycle(theme) {
        if (skies <= 1) skyPace = if (still) 0f else theme.motion.pace
        val me = Any()
        try {
            var last = withFrameNanos { it }
            var calm = 0f
            while (skyPace > 0.05f) {
                withFrameNanos { now ->
                    val seconds = ((now - last) / 1e9f).coerceIn(0f, 0.05f)
                    if (seconds < 0.03f) return@withFrameNanos
                    last = now
                    // Every frame belongs to the finger that pulls or turns the drawer. The sky goes on when that is done.
                    if (isMoving()) CosmicLook.backdrop.stir()
                    calm = if (CosmicLook.backdrop.isStirred) 0f else calm + seconds
                    if (calm < 0.7f) return@withFrameNanos
                    if (skyMover == null) skyMover = me
                    if (skyMover !== me) return@withFrameNanos
                    skyTime += seconds * skyPace
                    skyPace *= 1 - seconds * 0.9f
                }
            }
        } finally {
            if (skyMover === me) skyMover = null
        }
    }
    Box(modifier.wrapContentSize(Alignment.TopStart, unbounded = true)) {
        Box(size.keepFor(CosmicLook.backdrop, LocalView.current, like = { listOf(theme, skyTime, skyHour, CosmicLook.choices, if (skyIsWhole) 0 else Scenery.arrived) }) { skyTime; seen; theme; CosmicLook.choices }) {
            val missed = remember { intArrayOf(0) }
            Canvas(Modifier.fillMaxSize()) {
                missed[0] = Scenery.missed
                drawAwayGas(theme, skyTime, skyHour)
            }
            Canvas(Modifier.fillMaxSize()) {
                drawAwayWorld(theme, skyTime, skyHour, planet = CosmicLook.choices.planet)
                skyIsWhole = Scenery.missed == missed[0]
                drawRect(if (theme.world.light) Color(0x2CDFEAF1) else Color(0x3304050A))
            }
        }
        CosmicLook.falls.forEach { fall -> key(fall) { FallingCard(fall, size) } }
    }
}

/** A cleared card falls into the planet, which lights up as it takes it. It is not part of what the glass bends. */
@Composable
private fun FallingCard(fall: Fall, modifier: Modifier) {
    val theme = CosmicLook.current()
    val sheet = CosmicLook.cardTint(isSystemInDarkTheme())
    val way = remember { Animatable(0f) }
    LaunchedEffect(fall) {
        try {
            way.animateTo(1f, tween(720, easing = LinearEasing))
        } finally {
            CosmicLook.falls.remove(fall)
        }
    }
    Canvas(modifier) {
        val hero = Offset(size.width * Hero.DRAWER.x, size.height * Hero.DRAWER.y)
        val start = Offset(if (fall.toRight) size.width else 0f, fall.y)
        val bend = Offset(size.width * if (fall.toRight) 1.02f else 0.1f, lerp(start.y, hero.y, 0.45f))
        val t = (way.value / 0.8f).coerceAtMost(1f).let { it * it }
        val at = Offset(
            (1 - t) * (1 - t) * start.x + 2 * (1 - t) * t * bend.x + t * t * hero.x,
            (1 - t) * (1 - t) * start.y + 2 * (1 - t) * t * bend.y + t * t * hero.y,
        )
        if (t < 1f) {
            val card = Size(size.width * 0.62f * (1 - t) + 4.dp.toPx(), fall.height * (1 - t) + 2.dp.toPx())
            rotate(if (fall.toRight) -70 * t else 70 * t, at) {
                val corner = CornerRadius(min(22.dp.toPx(), card.height / 2))
                val from = Offset(at.x - card.width / 2, at.y - card.height / 2)
                drawRoundRect(sheet, from, card, corner, alpha = 0.75f)
                drawRoundRect(lerp(Color.White, theme.accent, t), from, card, corner, alpha = 0.5f, style = Stroke(1.dp.toPx()))
            }
        }
        val glow = ((way.value - 0.72f) / 0.28f).coerceIn(0f, 1f)
        if (glow > 0f) {
            val reach = size.width * Hero.DRAWER.radius * (0.7f + 0.8f * glow)
            drawCircle(Brush.radialGradient(listOf(theme.accent.copy(alpha = 0.55f * (1 - glow)), Color.Transparent), hero, reach), reach, hero)
        }
    }
}

private fun hourNow() = LocalTime.now().run { hour + minute / 60f }

/** The day, and what is worth knowing right now: the weather, an alarm within a day, and how far the phone is charged. */
@Composable
fun livingLine(viewModel: ShadeHeaderViewModel): String {
    val context = LocalContext.current
    val alarm = viewModel.nextAlarmTime?.takeIf { it - System.currentTimeMillis() in 0..DAY }
    return listOfNotNull(
        viewModel.clockViewModel.dateTexts.longerDateText,
        CosmicLook.weather?.takeIf { it.isFresh() }?.text,
        alarm?.let { stringResource(R.string.cosmic_alarm, DateFormat.getTimeFormat(context).format(Date(it))) },
        viewModel.chargingLevel?.let { stringResource(R.string.cosmic_charging, it) },
    // Each keeps the order of its own words, in languages that are read the other way too.
    ).joinToString("  \u00b7  ") { BidiFormatter.getInstance().unicodeWrap(it) }
}

private const val DAY = 24 * 60 * 60 * 1000L

/** The time in the theme's letters, and the day under it. Together as high as the planet beside them. */
@Composable
fun CosmicHeader(time: String, day: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val theme = CosmicLook.current()
    val face = theme.face
    // In dp: the clock belongs to the picture and is large enough for anyone. Very tall letters are a little smaller.
    val share = when (face.font) {
        app.cosmic.R.font.cosmic_michroma -> 0.5f
        app.cosmic.R.font.cosmic_anton, app.cosmic.R.font.cosmic_big_shoulders -> 0.42f
        app.cosmic.R.font.cosmic_bodoni_moda -> 0.5f
        else -> 0.54f
    }
    val size = with(LocalDensity.current) { (face.size * share).dp.toSp() }
    // Its digits reach below the line they stand on.
    val line = if (face.font == app.cosmic.R.font.cosmic_cormorant_garamond) 51.dp else 60.dp
    Column(
        modifier.fillMaxWidth().height(112.dp).padding(start = 24.dp, end = 24.dp, top = 2.dp)
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick),
    ) {
        Text(
            time, maxLines = 1, softWrap = false, color = theme.ink,
            style = TextStyle(fontFamily = face.family, fontWeight = FontWeight(face.weight), fontSize = size, lineHeight = size * 1.04f,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
            ),
            modifier = Modifier.layout { measurable, constraints ->
                val placed = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                layout(placed.width, 72.dp.roundToPx()) { placed.place(0, line.roundToPx() - placed[FirstBaseline]) }
            },
        )
        Text(
            day, maxLines = 1, overflow = TextOverflow.Ellipsis, color = theme.ink,
            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = CosmicType.body, fontSize = 16.sp),
        )
    }
}

object CosmicType {
    val body = Face(app.cosmic.R.font.cosmic_jost, 400, 16f, variable = true).family
    val label = Face(app.cosmic.R.font.cosmic_jost, 500, 16f, variable = true).family
}

/** A pane of the theme's glass behind what this draws. */
@Composable
fun Modifier.cosmicGlass(corner: Dp, on: Boolean = false, kind: GlassKind = GlassKind.CARD): Modifier {
    val theme = CosmicLook.current()
    val night = isSystemInDarkTheme()
    val tint = if (on) theme.accent else CosmicLook.cardTint(night)
    return glass(corner, tint, if (on) GlassKind.CHOSEN else kind, theme.glass, plain = if (on) tint else tint.copy(alpha = 0.6f))
}

/**
 * A swipe from the edge behind which the other panel waits turns to it. Without this it would be the gesture to go back, and
 * close the drawer. The other edge still goes back.
 */
@Composable
fun Modifier.turnsFromEdge(atEnd: Boolean, on: Boolean): Modifier {
    if (!on) return this
    val right = atEnd == (LocalLayoutDirection.current == LayoutDirection.Ltr)
    val wide = with(LocalDensity.current) { 48.dp.toPx() }
    return systemGestureExclusion {
        val left = if (right) it.size.width - wide else 0f
        Rect(left, 0f, left + wide, it.size.height.toFloat())
    }
}

/** The button left in the bar. It does what its panel needs most. Without [onClick] there is nothing to do right now. */
class BarAction(val icon: Int, val label: Int, val onClick: (() -> Unit)?)

/** Which panel the bar showed last. */
private var barAt = 0f

/** The bar under your thumb: an action of the panel, the two panels, and settings. */
@Composable
fun CosmicBar(
    controls: Boolean,
    onAlerts: () -> Unit,
    onControls: () -> Unit,
    action: BarAction,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = CosmicLook.cardInk(isSystemInDarkTheme())
    val to = if (controls) 1f else 0f
    // Each panel has its own bar. While one takes over from the other, the mark goes on from where it was.
    val slide = remember { Animatable(if (skies > 0) barAt else to) }
    LaunchedEffect(to) {
        barAt = to
        slide.animateTo(to, spring(0.85f, 420f))
    }
    val at = slide.value
    Row(
        modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp).fillMaxWidth().height(58.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        RoundButton(action.icon, stringResource(action.label), ink, action.onClick)
        Box(Modifier.weight(1f).fillMaxHeight().cosmicGlass(29.dp)) {
            Row(Modifier.fillMaxSize()) {
                Tab(stringResource(R.string.cosmic_alerts), !controls, ink, onAlerts)
                Tab(stringResource(R.string.cosmic_controls), controls, ink, onControls)
            }
            Box(
                Modifier.fillMaxSize().padding(6.dp).layout { measurable, constraints ->
                    val half = constraints.maxWidth / 2
                    val placed = measurable.measure(constraints.copy(minWidth = half, maxWidth = half))
                    layout(constraints.maxWidth, placed.height) { placed.placeRelative((half * at).roundToInt(), 0) }
                }.background(if (isSystemInDarkTheme()) Color(0x38FFFFFF) else Color(0x24000000), RoundedCornerShape(23.dp)),
            )
        }
        RoundButton(R.drawable.ic_settings, stringResource(R.string.accessibility_quick_settings_settings), ink, onSettings)
    }
}

@Composable
private fun RoundButton(icon: Int, label: String, ink: Color, onClick: (() -> Unit)?) = Box(
    Modifier.size(58.dp).cosmicGlass(29.dp, kind = GlassKind.CHIP).alpha(if (onClick == null) 0.45f else 1f)
        .clickable(remember { MutableInteractionSource() }, indication = null, enabled = onClick != null, role = Role.Button) { onClick?.invoke() },
    contentAlignment = Alignment.Center,
) { Icon(painterResource(icon), label, Modifier.size(24.dp), tint = ink) }

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tab(label: String, chosen: Boolean, ink: Color, onClick: () -> Unit) = Box(
    Modifier.weight(1f).fillMaxHeight()
        .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab, onClick = onClick)
        .semantics { selected = chosen },
    contentAlignment = Alignment.Center,
) { Text(label, maxLines = 1, color = ink, style = TextStyle(fontFamily = CosmicType.label, fontWeight = FontWeight.Medium, fontSize = 16.sp)) }

/** Eight small planets. Touching one changes the whole phone. */
@Composable
fun CosmicThemes(onChoose: (String) -> Unit, modifier: Modifier = Modifier) {
    val theme = CosmicLook.current()
    val ink = CosmicLook.cardInk(isSystemInDarkTheme())
    Row(
        modifier.fillMaxWidth().height(66.dp).cosmicGlass(22.dp).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Worlds.all.forEach { world ->
            val chosen = world.id == theme.world.id
            val label = stringResource(R.string.cosmic_theme, world.name)
            Box(
                Modifier.weight(1f).fillMaxHeight().semantics {
                    contentDescription = label
                    selected = chosen
                }.clickable(remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { onChoose(world.id) },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(40.dp)) {
                    val globe = world.globe.wornWith(if (chosen) theme.accent else world.accent)
                    val share = when (globe.kind) {
                        app.cosmic.core.Globe.Kind.ECLIPSE -> 0.62f
                        app.cosmic.core.Globe.Kind.HOLE -> 0.4f
                        else -> if (globe.ring != null) 0.6f else 0.94f
                    }
                    globe(globe, center, 15.dp.toPx() * share, spin = 2f)
                    if (chosen) drawCircle(ink, 2.5.dp.toPx(), Offset(center.x, center.y + 23.dp.toPx()))
                }
            }
        }
    }
}

/** A tall slider that fills with the accent from below. Dragging moves it from where it is, so it never jumps. */
@Composable
fun TallSlider(
    value: Float,
    label: String,
    icon: Painter,
    onChange: (Float) -> Unit,
    onDone: (Float) -> Unit,
    onIcon: (() -> Unit)?,
    modifier: Modifier = Modifier,
    iconLabel: String? = null,
    /** Called in place of a change that isn't allowed. */
    onRefused: (() -> Unit)? = null,
) {
    val theme = CosmicLook.current()
    val ink = CosmicLook.cardInk(isSystemInDarkTheme())
    val view = LocalView.current
    var height by remember { mutableIntStateOf(1) }
    var held by remember { mutableStateOf<Float?>(null) }
    val now by rememberUpdatedState(value)
    val rest by animateFloatAsState(value, spring(1f, 500f), label = label)
    val level = held ?: rest
    val drag = rememberDraggableState { delta ->
        val from = held ?: return@rememberDraggableState
        val to = (from - delta / height).coerceIn(0f, 1f)
        if (to != from) {
            if (to == 0f || to == 1f) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            held = to
            onChange(to)
        }
    }
    val shape = RoundedCornerShape(30.dp)
    Box(
        modifier
            .onSizeChanged { height = it.height.coerceAtLeast(1) }
            .cosmicGlass(30.dp)
            .clip(shape)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(level, 0f..1f)
                setProgress { to ->
                    if (onRefused != null) onRefused() else onDone(to.coerceIn(0f, 1f))
                    true
                }
            }
            .draggable(
                drag,
                Orientation.Vertical,
                onDragStarted = { if (onRefused != null) onRefused() else held = now },
                onDragStopped = {
                    held?.let(onDone)
                    // What the phone reports comes a moment later.
                    delay(250)
                    held = null
                },
            )
            .drawBehind {
                val top = size.height * (1 - level)
                drawRect(theme.accent, Offset(0f, top), Size(size.width, size.height - top))
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            Modifier.fillMaxWidth().height(60.dp).clickable(
                remember { MutableInteractionSource() }, indication = null, enabled = onIcon != null, onClickLabel = iconLabel, role = Role.Button,
            ) { onIcon?.invoke() },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(24.dp), tint = if (level > 0.17f) theme.onAccent else ink) }
    }
}

/** How bright the screen is. Its icon turns adapting to the light on and off. */
@Composable
fun BrightnessColumn(viewModel: BrightnessSliderViewModel, modifier: Modifier = Modifier) {
    val now = viewModel.currentBrightness.value
    val least = viewModel.minBrightness.value
    val most = viewModel.maxBrightness.value
    if (now < 0) return Box(modifier)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val restriction by viewModel.policyRestriction.collectAsStateWithLifecycle(PolicyRestriction.NoRestriction)
    val byApp by viewModel.brightnessOverriddenByWindow.collectAsStateWithLifecycle()
    val blocked = viewModel.connectedDisplayUnsupported
    fun gamma(share: Float) = GammaBrightness((least + share * (most - least)).roundToInt())
    val refused = restriction as? PolicyRestriction.Restricted
    DisposableEffectWithLifecycle(Unit) { onDispose { viewModel.setIsDragging(false) } }
    val share = (now - least) / (most - least).coerceAtLeast(1).toFloat()
    val adapts = remember(context) {
        context.resources.getBoolean(com.android.internal.R.bool.config_automatic_brightness_available) && readShowAutoBrightness(context.contentResolver)
    }
    Box(modifier) {
        TallSlider(
            value = share,
            label = stringResource(R.string.accessibility_brightness),
            icon = painterResource(R.drawable.ic_brightness_full),
            onChange = {
                viewModel.setIsDragging(true)
                scope.launch { viewModel.onDrag(Drag.Dragging(gamma(it))) }
            },
            onDone = {
                viewModel.setIsDragging(false)
                viewModel.emitBrightnessTouchForFalsing()
                scope.launch { viewModel.onDrag(Drag.Stopped(gamma(it))) }
            },
            onIcon = null,
            modifier = Modifier.fillMaxSize().then(if (viewModel.showMirror) Modifier.drawInOverlay() else Modifier),
            onRefused = when {
                refused != null -> ({ viewModel.showPolicyRestrictionDialog(refused) })
                blocked -> ({ viewModel.showToast(context, com.android.internal.R.string.brightness_unsupported_for_connected_display) })
                byApp -> ({ viewModel.showToast(context, com.android.internal.R.string.brightness_unable_adjust_msg) })
                else -> null
            },
        )
        if (adapts && !viewModel.showMirror) {
            AutoButton(viewModel.autoMode, share > 0.8f, viewModel::onIconClick.takeIf { refused == null }, Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
        }
    }
}

/** How loud media is. Its icon mutes it. */
@Composable
fun VolumeColumn(viewModel: SliderViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.slider.collectAsStateWithLifecycle()
    val range = state.valueRange
    val wide = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f
    TallSlider(
        value = ((state.value - range.start) / wide).coerceIn(0f, 1f),
        label = state.a11yContentDescription.ifEmpty { stringResource(R.string.cosmic_volume) },
        icon = painterResource(if (state.value <= range.start) R.drawable.cosmic_ic_volume_off else R.drawable.cosmic_ic_volume),
        onChange = { viewModel.onValueChanged(state, range.start + it * wide) },
        onDone = {
            viewModel.onValueChanged(state, range.start + it * wide)
            viewModel.onValueChangeFinished()
        },
        onIcon = { if (state.isMutable) viewModel.toggleMuted(state) },
        modifier = modifier,
        iconLabel = state.a11yClickDescription,
        onRefused = if (state.isEnabled) null else ({}),
    )
}

/** Nothing to read: the astronaut from the start-up floats by. */
@Composable
fun FloatingAstronaut(modifier: Modifier = Modifier) {
    val sway = remember { Animatable(0f) }
    LaunchedEffectWithLifecycle(Unit) {
        // A while is enough. Then the drawer rests, as its sky does.
        repeat(8) {
            sway.animateTo(1f, tween(2600, easing = FastOutSlowInEasing))
            sway.animateTo(0f, tween(2600, easing = FastOutSlowInEasing))
        }
    }
    Image(
        painterResource(R.drawable.cosmic_astronaut), null,
        modifier.size(260.dp).graphicsLayer {
            translationY = (sway.value - 0.5f) * 14.dp.toPx()
            rotationZ = (sway.value - 0.5f) * 5f
        },
    )
}

/** Lets the phone choose how bright it is. It lies on the slider, so it has the colours for what is behind it. */
@Composable
private fun AutoButton(on: Boolean, filled: Boolean, onClick: (() -> Unit)?, modifier: Modifier) {
    val theme = CosmicLook.current()
    val night = isSystemInDarkTheme()
    val ink = if (filled) theme.onAccent else CosmicLook.cardInk(night)
    val label = stringResource(R.string.cosmic_adapt_brightness)
    Box(
        modifier.size(42.dp).clip(CircleShape).background(if (on) ink else ink.copy(alpha = 0.16f))
            .semantics { selected = on }
            .clickable(enabled = onClick != null, role = Role.Switch) { onClick?.invoke() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_qs_brightness_auto_on), label, Modifier.size(24.dp), tint = if (!on) ink else if (filled) theme.accent else CosmicLook.cardInk(!night))
    }
}
