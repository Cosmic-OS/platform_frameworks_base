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

import android.text.format.DateUtils
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.android.systemui.res.R

private val EMPTY = Color.White.copy(alpha = 0.18f)

/** The way to where something is going, with its parts, the points on it and what moves along it. */
@Composable
fun LiveWay(progress: LiveProgress, color: Color, modifier: Modifier = Modifier) {
    val share = progress.share
    if (share == null) return Searching(color, modifier)
    val now by animateFloatAsState(share, spring(1f, 200f), label = "way")
    Canvas(modifier.fillMaxWidth().height(if (progress.rider != null) 24.dp else 6.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo(share, 0f..1f) }) {
        val gap = 3.dp.toPx()
        val edges = listOf(0f) + progress.cuts + 1f
        fun parts(of: Color) = edges.zipWithNext { from, to ->
            line(from * size.width + if (from > 0f) gap / 2 else 0f, to * size.width - if (to < 1f) gap / 2 else 0f, of)
        }
        parts(EMPTY)
        clipRect(right = now * size.width) { parts(color) }
        progress.points.forEach { at ->
            val r = 4.dp.toPx()
            drawCircle(if (at <= now) color else Color.White, r, Offset((at * size.width).coerceIn(r, size.width - r), center.y))
        }
        progress.rider?.let { rider ->
            val side = size.height.toInt()
            val left = (now * size.width - side / 2f).coerceIn(0f, (size.width - side).coerceAtLeast(0f)).toInt()
            drawIntoCanvas {
                rider.setBounds(left, 0, left + side, side)
                rider.draw(it.nativeCanvas)
            }
        }
    }
}

/** Something is going on, but nobody knows how far it is. */
@Composable
private fun Searching(color: Color, modifier: Modifier) {
    val at = rememberInfiniteTransition(label = "searching").animateFloat(-0.35f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "at")
    Canvas(modifier.fillMaxWidth().height(6.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }) {
        line(0f, size.width, EMPTY)
        line((at.value * size.width).coerceAtLeast(0f), ((at.value + 0.35f) * size.width).coerceAtMost(size.width), color)
    }
}

private fun DrawScope.line(from: Float, to: Float, color: Color) {
    val high = 5.dp.toPx()
    if (to > from) drawRoundRect(color, Offset(from, center.y - high / 2), Size(to - from, high), CornerRadius(high / 2))
}

/** Where a song is, to be moved with a finger. */
@Composable
fun LiveSeek(track: LiveTrack, color: Color, letters: TextStyle, onTouch: () -> Unit, modifier: Modifier = Modifier) {
    var held by remember { mutableStateOf<Float?>(null) }
    val newest by rememberUpdatedState(track)
    val touched by rememberUpdatedState(onTouch)
    val share = held ?: (track.position / track.duration.toFloat())
    val position = time((share * track.duration).toLong())
    val length = time(track.duration)
    val told = stringResource(R.string.cosmic_island_position, position, length)
    val finger =
        if (track.seek == null) Modifier
        else Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                touched()
                held = (down.position.x / size.width).coerceIn(0f, 1f)
                var isLifted = false
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    // Somebody else took the finger, and the song stays where it was.
                    if (change.isConsumed) break
                    held = (change.position.x / size.width).coerceIn(0f, 1f)
                    change.consume()
                    if (!change.pressed) {
                        isLifted = true
                        break
                    }
                }
                touched()
                if (isLifted) held?.let { newest.seek?.invoke((it * newest.duration).toLong()) }
                held = null
            }
        }
    Column(modifier.fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxWidth().height(28.dp).then(finger).semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(share, 0f..1f)
                stateDescription = told
                if (track.seek != null) setProgress { to ->
                    newest.seek?.invoke((to.coerceIn(0f, 1f) * newest.duration).toLong())
                    true
                }
            },
        ) {
            line(0f, size.width, EMPTY)
            val at = share * size.width
            line(0f, at, color)
            val r = (if (held != null) 8 else 6).dp.toPx()
            if (track.seek != null) drawCircle(Color.White, r, Offset(at.coerceIn(r, size.width - r), center.y))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(position, style = letters)
            Text(length, style = letters)
        }
    }
}

private fun time(millis: Long): String = DateUtils.formatElapsedTime(millis / 1000)
