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
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily

/** The letters of the status bar, the same in every theme so that it can be read at a glance. */
object CosmicLetters {
    private var clock: Typeface? = null

    /** Digits the font doesn't have, as in some languages, come from the phone's own. */
    @JvmStatic
    fun clock(context: Context): Typeface = clock ?: run {
        val font = Font.Builder(context.resources, app.cosmic.R.font.cosmic_jost).setFontVariationSettings("'wght' 500").setWeight(500).build()
        Typeface.CustomFallbackBuilder(FontFamily.Builder(font).build()).setSystemFallback("sans-serif").build().also { clock = it }
    }
}
