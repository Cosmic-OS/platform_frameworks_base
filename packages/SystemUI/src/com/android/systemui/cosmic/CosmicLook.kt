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

import android.animation.ValueAnimator
import android.content.ContentResolver
import android.content.Context
import android.provider.Settings
import android.view.View
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import app.cosmic.glass.Backdrop
import app.cosmic.glass.GlassKind
import app.cosmic.lock.LockLook
import app.cosmic.lock.LockScenes
import app.cosmic.world.PhoneChoices
import app.cosmic.world.PhoneTheme
import app.cosmic.world.PhoneWeather
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

/** A card that was swiped away: where it was, how high it is, and to which side it went. */
internal class Fall(val y: Float, val height: Float, val toRight: Boolean)

/** The theme the phone wears, for everything in SystemUI. Views that nothing can be injected into read it here. */
object CosmicLook {
    var theme by mutableStateOf(PhoneTheme.of(null))
        internal set

    /** Which of our touches are wanted. */
    var choices by mutableStateOf(PhoneChoices())
        private set

    /** The same, for what isn't drawn by Compose. */
    val chosen = MutableStateFlow(choices)

    internal fun choose(next: PhoneChoices) {
        choices = next
        chosen.value = next
    }

    /** How the lock screen and the always-on display look. */
    var lock by mutableStateOf(LockLook())
        internal set

    /** Whether what the system writes on the lock screen has to be dark, or [otherwise] if that isn't ours. */
    @JvmStatic fun isLockBright(otherwise: Boolean): Boolean = if (lock.isOn) LockScenes.isBright(lock, theme.world.id) else otherwise

    /** The colour of what the system writes there, if it is on a bright scene, or [otherwise]. */
    @JvmStatic fun lockText(otherwise: Int): Int = if (isLockBright(false)) theme.world.ink.toArgb() else otherwise

    /** How much the system darkens the lock screen. A bright scene would only turn grey, and has dark text on it anyway. */
    @JvmStatic fun lockVeil(otherwise: Float): Float = if (isLockBright(false)) 0f else otherwise

    /** Is told when that may have changed. */
    @JvmStatic var onBright: Runnable? = null
    private var wasBright: Boolean? = null

    internal fun tellBright() {
        val now = isLockBright(false)
        if (now == wasBright) return
        wasBright = now
        onBright?.run()
    }

    /** Whose it is. */
    var lockUser by mutableIntStateOf(0)
        internal set

    /** The weather, if the launcher knows it. */
    var weather by mutableStateOf<PhoneWeather?>(null)
        internal set

    /** The sky behind the open drawer, which glass in front of it bends. */
    val backdrop = Backdrop()

    /** The scene of the lock screen, for glass that stands on it. */
    val stage = Backdrop()

    /** What of ours is behind a notification now: an open drawer hides the lock screen. Null over anything else. */
    @JvmStatic val behind: Backdrop? get() = backdrop.takeIf { it.isReady } ?: stage.takeIf { it.isReady }

    /** Whether notifications stand on the lock screen itself. */
    @JvmStatic val isOnStage: Boolean get() = !backdrop.isReady && stage.isReady

    /** Cards on their way into the planet. */
    internal val falls = mutableStateListOf<Fall>()

    /** Lets the planet take a card that was swiped away, if the drawer is open and there is a planet to see. */
    @JvmStatic
    fun takeCard(view: View) {
        if (!backdrop.isReady || !ValueAnimator.areAnimatorsEnabled() || falls.size > 6) return
        val place = IntArray(2).also(view::getLocationInWindow)
        falls += Fall(place[1] + view.height / 2f, view.height.toFloat(), toRight = place[0] >= 0)
    }

    /** Cards are pale by day and dark by night in every theme, as the text on them follows the phone. */
    fun cardTint(night: Boolean): Color {
        val sheet = theme.at(night).world.sheet
        return if (!night) Color(0xFFF7F7FB) else Color((0.05f + sheet.red * 0.72f) / 2, (0.06f + sheet.green * 0.72f) / 2, (0.095f + sheet.blue * 0.72f) / 2)
    }

    /** How a card on the lock screen is made. A dark one is smoked on a bright scene. */
    fun stageKind(night: Boolean): GlassKind = if (night && isLockBright(false)) GlassKind.SMOKED else GlassKind.CARD

    /** The colour of text on a card. */
    @JvmStatic fun cardText(context: Context): Int = cardInk(isNight(context)).toArgb()

    fun cardInk(night: Boolean) = if (night) Color(0xFFF6F4F2) else Color(0xFF15171E)

    /** The theme as it is now, by day or by night. */
    @Composable @ReadOnlyComposable fun current(): PhoneTheme = theme.at(isSystemInDarkTheme())

    /** The colour of text that stands on the sky. */
    @JvmStatic fun skyInk(context: Context): Int = theme.at(isNight(context)).ink.toArgb()

    @JvmStatic fun isNight(context: Context): Boolean = context.resources.configuration.isNightModeActive
}

/**
 * Android makes a palette out of an accent, and in it the accent comes back paler. Here the colours that stand for it are
 * the theme's own, so that a switch in the settings is the same colour as a tile that is on.
 */
class CosmicPalette private constructor(private val theme: PhoneTheme) {
    /** The colour called [name] by day or by night, or null to leave it as Android made it. */
    fun get(name: String, night: Boolean): Int? {
        val worn = theme.at(night)
        // Text is written in the accent too, and has to be readable on what is dark by night and pale by day.
        val fits = if (night) worn.accent.luminance() > 0.2f else worn.accent.luminance() < 0.24f
        return when (name) {
            "primary" -> worn.accent.toArgb().takeIf { fits }
            "on_primary" -> worn.onAccent.toArgb().takeIf { fits }
            // Rows and buttons on glass: a little light instead of a brown shade.
            "surface_effect_1" -> if (night) 0x1CFFFFFF else null
            else -> null
        }
    }

    companion object {
        /** Null if [seed] isn't the accent of the theme that [user] wears: somebody has picked another colour then. */
        @JvmStatic
        fun of(resolver: ContentResolver, user: Int, seed: Int): CosmicPalette? {
            val worn = Settings.Secure.getStringForUser(resolver, PhoneTheme.WORN, user) ?: return null
            val theme = PhoneTheme.of(worn)
            return if ((theme.accent.toArgb() xor seed) and 0xFFFFFF == 0) CosmicPalette(theme) else null
        }

        /** Whether the palette that is asked for is the one of the theme that [user] wears, see [CosmicThemeStartable]. */
        @JvmStatic
        fun isAsked(resolver: ContentResolver, user: Int): Boolean {
            val asked = Settings.Secure.getStringForUser(resolver, Settings.Secure.THEME_CUSTOMIZATION_OVERLAY_PACKAGES, user) ?: return false
            val seed = runCatching { JSONObject(asked).optString("android.theme.customization.system_palette").removePrefix("#").toLong(16).toInt() }.getOrNull()
            return seed != null && of(resolver, user, seed) != null
        }
    }
}
