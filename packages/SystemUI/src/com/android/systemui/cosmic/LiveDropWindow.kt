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
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.os.Bundle
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentDialog
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import app.cosmic.world.Face
import com.android.compose.theme.PlatformTheme
import com.android.compose.ui.graphics.painter.rememberDrawablePainter
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.res.R
import com.android.systemui.statusbar.chips.ui.model.OngoingActivityChipModel.Content
import com.android.systemui.statusbar.chips.ui.viewmodel.formatTimeRemainingData
import com.android.systemui.statusbar.chips.ui.viewmodel.rememberChronometerState
import com.android.systemui.statusbar.chips.ui.viewmodel.rememberTimeRemainingState
import com.android.systemui.statusbar.chips.ui.viewmodel.toFormatter
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The card a drop opens into. It grows out of the drop at [from] and goes back into it, over whatever app is open. */
class LiveDropWindow(context: Context, private val drops: LiveDrops, val id: Any, private val from: RectF) :
    ComponentDialog(context, R.style.Theme_SystemUI_Dialog_Volume) {

    private var isClosing by mutableStateOf(false)

    /** Where the card is now. Touches beside it go to the app below. */
    private val card = RectF()

    private val insets = ViewTreeObserver.OnComputeInternalInsetsListener { info ->
        info.setTouchableInsets(ViewTreeObserver.InternalInsetsInfo.TOUCHABLE_INSETS_REGION)
        info.touchableRegion.set(Region(card.left.toInt(), card.top.toInt(), card.right.toInt(), card.bottom.toInt()))
    }

    init {
        with(window!!) {
            addFlags(
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            )
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            addPrivateFlags(WindowManager.LayoutParams.PRIVATE_FLAG_TRUSTED_OVERLAY)
            setType(WindowManager.LayoutParams.TYPE_STATUS_BAR_SUB_PANEL)
            setFormat(PixelFormat.TRANSLUCENT)
            setWindowAnimations(-1)
            attributes = attributes.apply {
                title = "LiveDrop"
                gravity = Gravity.TOP or Gravity.FILL_HORIZONTAL
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        setCancelable(false)
        setCanceledOnTouchOutside(false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(ComposeView(context).apply { setContent { PlatformTheme(isDarkTheme = true) { Drop() } } })
        window!!.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, (HEIGHT * context.resources.displayMetrics.density).toInt())
        window!!.decorView.viewTreeObserver.addOnComputeInternalInsetsListener(insets)
    }

    fun close() {
        isClosing = true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_OUTSIDE) close()
        return false
    }

    @Composable
    private fun Drop() {
        val view = LocalView.current
        val open = remember { Animatable(0f) }
        // The card stays as it was while it closes, though what it was about may be over.
        val last = remember { arrayOfNulls<LiveCard>(1) }
        val told = drops.card(id)?.also { last[0] = it } ?: last[0]
        if (told == null) {
            LaunchedEffect(Unit) { dismiss() }
            return
        }
        LaunchedEffect(isClosing) {
            if (isClosing) {
                open.animateTo(0f, spring(1f, 520f))
                // The drop is back before the card goes, so that there is never a gap.
                drops.isOpen = false
                delay(HANDOVER)
                dismiss()
            } else {
                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                launch {
                    delay(HANDOVER)
                    drops.isOpen = true
                }
                open.animateTo(1f, spring(0.78f, 320f))
            }
        }
        LaunchedEffect(Unit) {
            drops.untilAlert()
            close()
        }
        var touched by remember { mutableIntStateOf(0) }
        LaunchedEffect(touched) {
            val stays = CosmicLook.choices.island.stays * 1000
            if (stays == 0) return@LaunchedEffect
            val wish = view.context.getSystemService(AccessibilityManager::class.java)
            delay(wish.getRecommendedTimeoutMillis(stays, AccessibilityManager.FLAG_CONTENT_CONTROLS or AccessibilityManager.FLAG_CONTENT_TEXT).toLong())
            close()
        }
        val way = LocalConfiguration.current.orientation
        val first = remember { way }
        LaunchedEffect(way) { if (way != first) dismiss() }

        val glass = rememberWindowGlass()
        var pulled by remember { mutableFloatStateOf(0f) }
        val pull = rememberDraggableState { pulled += it }
        Box(
            Modifier.fillMaxSize().layout { measurable, constraints ->
                val placed = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val wide = wide(constraints.maxWidth)
                    val left = lerp(from.left, (constraints.maxWidth - wide) / 2f, open.value)
                    // A drop at the very edge of the screen comes down a little as it opens.
                    val top = lerp(from.top, maxOf(from.top, 6.dp.toPx()), open.value)
                    card.set(left, top, left + placed.width, top + placed.height)
                    placed.place(left.roundToInt(), top.roundToInt())
                }
            },
        ) {
            Box(
                Modifier
                    .graphicsLayer {
                        clip = true
                        shape = object : androidx.compose.ui.graphics.Shape {
                            override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density) =
                                Outline.Rounded(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, androidx.compose.ui.geometry.CornerRadius(min(size.height / 2, 32.dp.toPx()))))
                        }
                    }
                    .drawWithContent {
                        val corner = min(size.height / 2, 32.dp.toPx())
                        glass.draw(this, corner, SHEET, clear = open.value.coerceIn(0f, 1f))
                        drawContent()
                        glass.rim(this, corner)
                    }
                    .draggable(pull, Orientation.Vertical, onDragStarted = { touched++ }, onDragStopped = {
                        if (pulled < -20 * view.resources.displayMetrics.density) close()
                        pulled = 0f
                    })
                    .clickable(role = Role.Button) {
                        close()
                        told.open()
                    }
                    .layout { measurable, constraints ->
                        val wide = wide(constraints.maxWidth)
                        val placed = measurable.measure(Constraints.fixedWidth(wide.roundToInt()))
                        val width = lerp(from.width(), wide, open.value).roundToInt().coerceAtLeast(0)
                        val height = lerp(from.height(), placed.height.toFloat(), open.value).roundToInt().coerceAtLeast(0)
                        layout(width, height) { placed.place((width - placed.width) / 2, 0) }
                    },
            ) {
                Inside(told, Modifier.graphicsLayer { alpha = (open.value * 2 - 1).coerceIn(0f, 1f) }, onTouch = { touched++ }) {
                    touched++
                    it.run()
                    if (it.closes) close()
                }
            }
        }
    }

    /** What the card says begins below the camera, however far down that reaches. */
    private fun androidx.compose.ui.unit.Density.above(camera: Rect?): Dp {
        if (camera == null || camera.isEmpty) return 20.dp
        return maxOf(20.dp, (camera.bottom - maxOf(from.top, 6.dp.toPx())).toDp() + 6.dp)
    }

    private fun androidx.compose.ui.unit.Density.wide(room: Int): Float = min(room - 32.dp.toPx(), 420.dp.toPx())

    @Composable
    private fun Inside(told: LiveCard, modifier: Modifier, onTouch: () -> Unit, onAction: (LiveAction) -> Unit) {
        val theme = CosmicLook.theme
        val accent = if (theme.world.light) theme.world.top else theme.accent
        val bright = if (told.isRecording) END_BRIGHT else accent
        val above = LocalDensity.current.above(LocalView.current.rootWindowInsets?.displayCutout?.boundingRectTop)
        Column(modifier.fillMaxWidth().padding(start = 20.dp, top = above, end = 20.dp, bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(if (told.picture == null) bright else Color.Transparent), Alignment.Center) {
                    if (told.picture != null) {
                        Image(rememberDrawablePainter(told.picture), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        told.symbol?.let { Icon(it, Modifier.size(28.dp), tint = if (told.isRecording) Color.White else theme.onAccent) }
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(told.title, style = TITLE, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    told.text?.let { Text(it, style = SMALL, maxLines = if (told.time == null) 1 else 2, overflow = TextOverflow.Ellipsis) }
                }
                told.time?.let { timeOf(it) }?.let { Text(it, Modifier.padding(start = 12.dp), style = TIME, color = bright, maxLines = 1) }
            }
            told.progress?.let { LiveWay(it, bright, Modifier.padding(top = 16.dp)) }
            told.track?.let { LiveSeek(it, bright, SMALL, onTouch, Modifier.padding(top = 10.dp)) }
            if (told.actions.isNotEmpty()) {
                Row(
                    Modifier.padding(top = 16.dp).fillMaxWidth(),
                    horizontalArrangement = if (told.actions[0].label == null) Arrangement.SpaceEvenly else Arrangement.spacedBy(8.dp),
                ) {
                    told.actions.forEach { action ->
                        val size = if (action.label == null) Modifier.size(48.dp) else Modifier.weight(1f).height(48.dp)
                        val fill = if (action.isEnd) END else Color.White.copy(alpha = if (action.label == null) 0f else 0.14f)
                        Box(size.clip(CircleShape).background(fill).clickable(role = Role.Button) { onAction(action) }, Alignment.Center) {
                            action.icon?.let { Icon(it, Modifier.size(if (action.isMain) 44.dp else 24.dp), tint = Color.White) }
                            action.label?.let { Text(it, Modifier.padding(horizontal = 10.dp), style = TITLE, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun timeOf(content: Content): String? = when (content) {
        is Content.Timer -> rememberChronometerState(content.value, content.format.toFormatter(), content.timeSource).currentTimeText
        is Content.ShortTimeDelta -> rememberTimeRemainingState(futureTimeMillis = content.time, timeSource = content.timeSource).timeRemainingData?.let { formatTimeRemainingData(it) }
        is Content.Text -> content.text
        is Content.TextVariants -> content.textVariants.firstOrNull()
        is Content.Countdown -> content.secondsUntilStarted.toString()
        is Content.IconOnly -> null
    }

    private companion object {
        /** The room a card can take, in dp. */
        const val HEIGHT = 320

        /** How long the drop and its card are both there, in milliseconds. */
        const val HANDOVER = 48L

        val SHEET = Color(0xCC090A11)
        val END = Color(0xFFD93A34)
        val END_BRIGHT = Color(0xFFFF5A52)
        private val letters = Face(app.cosmic.R.font.cosmic_jost, 500, 16f, variable = true).family
        private val thin = Face(app.cosmic.R.font.cosmic_jost, 400, 30f, variable = true).family
        val TITLE = TextStyle(color = Color.White, fontFamily = letters, fontWeight = FontWeight(500), fontSize = 17.sp)
        val SMALL = TextStyle(color = Color(0xFFC9C7CF), fontFamily = thin, fontWeight = FontWeight(400), fontSize = 15.sp)
        val TIME = TextStyle(fontFamily = thin, fontWeight = FontWeight(400), fontSize = 30.sp)
    }
}
