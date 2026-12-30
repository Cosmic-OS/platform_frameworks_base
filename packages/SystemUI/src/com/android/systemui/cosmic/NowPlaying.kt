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
import android.provider.Settings
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.cosmic.core.Globe
import app.cosmic.sky.globe
import com.android.compose.animation.Expandable
import com.android.compose.lifecycle.LaunchedEffectWithLifecycle
import com.android.compose.ui.graphics.painter.rememberDrawablePainter
import com.android.systemui.common.shared.model.Icon as IconModel
import com.android.systemui.common.shared.model.asImageBitmap
import com.android.systemui.common.ui.compose.load
import com.android.systemui.compose.modifiers.sysuiResTag
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.media.remedia.shared.model.MediaSessionState
import com.android.systemui.media.remedia.ui.viewmodel.MediaCarouselVisibility
import com.android.systemui.media.remedia.ui.viewmodel.MediaSecondaryActionViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaViewModel
import com.android.systemui.res.R
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What is playing, as a small planet in the colours of its cover. It turns for as long as the music does. */
@Composable
fun AlbumPlanet(cover: IconModel?, turning: Boolean, modifier: Modifier = Modifier) {
    val accent = CosmicLook.current().accent
    val art = remember(cover) { (cover as? IconModel.Loaded)?.asImageBitmap() }
    val planet by
        produceState(planetOf(accent), art, accent) {
            value = if (art == null) planetOf(accent) else withContext(Dispatchers.Default) { planetOf(art) ?: planetOf(accent) }
        }
    var spin by remember { mutableFloatStateOf(0f) }
    val resolver = LocalContext.current.contentResolver
    LaunchedEffectWithLifecycle(turning) {
        if (!turning || Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) return@LaunchedEffectWithLifecycle
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                // It turns so slowly that thirty pictures a second are plenty.
                if (now - last < 32_000_000) return@withFrameNanos
                spin += ((now - last) / 1e9f).coerceAtMost(0.1f) * 0.2f
                last = now
            }
        }
    }
    // A layer of its own, so that the card behind it stays as it was drawn.
    Canvas(modifier.graphicsLayer()) { globe(planet, center, size.minDimension / 2 * 0.94f, spin = spin) }
}

private fun planet(main: Color, second: Color, bright: Color) =
    Globe(Globe.Kind.BANDS, main, second, bright, glow = lerp(main, bright, 0.5f), tilt = 0.5f, open = 0.3f)

private fun planetOf(accent: Color) = planet(accent, lerp(accent, Color(0xFF17122A), 0.62f), lerp(accent, Color.White, 0.55f))

/** The three colours that say most about a cover, or null if it can't be read. */
private fun planetOf(cover: ImageBitmap): Globe? = runCatching {
    val whole = cover.asAndroidBitmap().let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
    val small = Bitmap.createScaledBitmap(whole, SIDE, SIDE, true)
    val pixels = IntArray(SIDE * SIDE).also { small.getPixels(it, 0, SIDE, 0, 0, SIDE, SIDE) }.map { Color(it).copy(alpha = 1f) }.sortedBy { it.luminance() }
    var middles = listOf(pixels[pixels.size / 8], pixels[pixels.size / 2], pixels[pixels.size * 7 / 8])
    var groups = emptyList<List<Color>>()
    repeat(6) {
        val near = pixels.groupBy { pixel -> middles.indices.minBy { apart(pixel, middles[it]) } }
        groups = middles.indices.map { near[it].orEmpty() }
        middles = middles.mapIndexed { i, old -> groups[i].takeIf { it.isNotEmpty() }?.let(::mean) ?: old }
    }
    // A cover is often mostly black or white. What has a colour counts for more, as that is what people remember.
    val order = middles.indices.sortedByDescending { groups[it].size * (0.15f + chroma(middles[it])) }
    val main = middles[order[0]].let { if (it.luminance() < 0.09f) lerp(it, Color.White, 0.22f) else it }
    val second = middles[order[1]].let { if (apart(it, main) < 0.03f) lerp(main, Color.Black, 0.55f) else it }
    val bright = lerp(middles.maxBy { it.luminance() }, Color.White, 0.3f)
    planet(main, second, bright)
}.getOrNull()

private const val SIDE = 20

private fun apart(a: Color, b: Color): Float {
    val red = a.red - b.red
    val green = a.green - b.green
    val blue = a.blue - b.blue
    return red * red + green * green + blue * blue
}

private fun chroma(c: Color) = maxOf(c.red, c.green, c.blue) - min(c.red, min(c.green, c.blue))

private fun mean(colors: List<Color>) =
    Color(colors.sumOf { it.red.toDouble() }.toFloat() / colors.size, colors.sumOf { it.green.toDouble() }.toFloat() / colors.size, colors.sumOf { it.blue.toDouble() }.toFloat() / colors.size)

/**
 * What is playing, beside the sliders. With nothing to play it keeps its place, as whoever reaches for the sliders should
 * find them where they always are.
 */
@Composable
fun NowPlayingCard(factory: MediaViewModel.Factory, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val viewModel =
        rememberViewModel("NowPlayingCard") {
            factory.create(context = context, carouselVisibility = MediaCarouselVisibility.WhenNotEmpty)
        }
    LaunchedEffect(viewModel) { viewModel.setVisibility { true } }
    val card = viewModel.cards.getOrNull(viewModel.currentIndex)?.takeIf { viewModel.isCarouselVisible }
    val ink = MaterialTheme.colorScheme.onSurface
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    if (card == null) {
        Row(modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            AlbumPlanet(null, turning = false, Modifier.size(52.dp).alpha(0.55f))
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.cosmic_nothing_playing), color = quiet, style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    val play = card.playPauseAction
    Expandable(
        color = Color.Transparent,
        shape = RoundedCornerShape(26.dp),
        onClick = card.onClick,
        modifier = modifier.sysuiResTag("cosmic_now_playing").semantics { contentDescription = card.contentDescription },
        useModifierBasedImplementation = true,
    ) {
        Column(Modifier.padding(start = 14.dp, top = 14.dp, end = 14.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlbumPlanet(card.background, turning = play?.state is MediaSessionState.Playing, Modifier.size(52.dp))
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text(card.title, Modifier.basicMarquee(iterations = 1), color = ink, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    card.subtitle?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = quiet, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Skip(card.navigation.left, ink)
                Key(play?.onClick) {
                    when (play?.state) {
                        is MediaSessionState.Buffering -> CircularProgressIndicator(Modifier.size(22.dp), color = ink, strokeWidth = 2.dp)
                        else -> {
                            val painter =
                                when (val icon = play?.icon) {
                                    is IconModel.Resource ->
                                        rememberAnimatedVectorPainter(
                                            AnimatedImageVector.animatedVectorResource(icon.resId),
                                            atEnd = play.state is MediaSessionState.Playing,
                                        )
                                    is IconModel.Loaded -> rememberDrawablePainter(icon.drawable)
                                    null -> null
                                }
                            painter?.let { Glyph(it, play?.icon?.contentDescription?.load(), ink, 28) }
                        }
                    }
                }
                Skip(card.navigation.right, ink)
            }
        }
    }
}

/** To the track before or after. An app that has neither leaves its place empty. */
@Composable
private fun RowScope.Skip(action: MediaSecondaryActionViewModel, ink: Color) {
    if (action !is MediaSecondaryActionViewModel.Action) return Spacer(Modifier.weight(1f))
    Key(action.onClick) {
        val painter =
            when (val icon = action.icon) {
                is IconModel.Resource -> painterResource(icon.resId)
                is IconModel.Loaded -> rememberDrawablePainter(icon.drawable)
            }
        Glyph(painter, action.icon.contentDescription?.load(), ink, 24)
    }
}

@Composable
private fun RowScope.Key(onClick: (() -> Unit)?, content: @Composable () -> Unit) =
    Box(
        Modifier.weight(1f).height(48.dp).alpha(if (onClick == null) 0.38f else 1f)
            .clickable(remember { MutableInteractionSource() }, ripple(bounded = false, radius = 26.dp), enabled = onClick != null, role = Role.Button) { onClick?.invoke() },
        contentAlignment = Alignment.Center,
    ) { content() }

@Composable
private fun Glyph(painter: Painter, label: String?, ink: Color, size: Int) = Icon(painter, label, Modifier.size(size.dp), tint = ink)
