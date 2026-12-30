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
import android.content.Context
import android.view.View
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.cosmic.glass.Backdrop
import app.cosmic.world.PhoneTheme
import app.cosmic.world.PhoneWeather

/** A card that was swiped away: where it was, how high it is, and to which side it went. */
internal class Fall(val y: Float, val height: Float, val toRight: Boolean)

/** The theme the phone wears, for everything in SystemUI. Views that nothing can be injected into read it here. */
object CosmicLook {
    var theme by mutableStateOf(PhoneTheme.of(null))
        internal set

    /** The weather, if the launcher knows it. */
    var weather by mutableStateOf<PhoneWeather?>(null)
        internal set

    /** The sky behind the open drawer, which glass in front of it bends. */
    val backdrop = Backdrop()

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

    fun cardInk(night: Boolean) = if (night) Color(0xFFF6F4F2) else Color(0xFF15171E)

    /** The theme as it is now, by day or by night. */
    @Composable @ReadOnlyComposable fun current(): PhoneTheme = theme.at(isSystemInDarkTheme())

    /** The colour of text that stands on the sky. */
    @JvmStatic fun skyInk(context: Context): Int = theme.at(isNight(context)).ink.toArgb()

    @JvmStatic fun isNight(context: Context): Boolean = context.resources.configuration.isNightModeActive
}
