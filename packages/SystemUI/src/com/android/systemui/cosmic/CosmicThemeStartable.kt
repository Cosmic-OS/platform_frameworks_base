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

import android.app.UiModeManager
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.UserHandle
import android.provider.Settings
import androidx.compose.ui.graphics.toArgb
import app.cosmic.glass.GlassPane
import app.cosmic.lock.LockLook
import app.cosmic.world.PhoneChoices
import app.cosmic.world.PhoneTheme
import app.cosmic.world.PhoneWeather
import app.cosmic.world.fetchAwaySky
import com.android.systemui.CoreStartable
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.settings.UserTracker
import com.android.systemui.util.settings.SecureSettings
import java.io.PrintWriter
import java.util.concurrent.Executor
import javax.inject.Inject
import org.json.JSONObject

/** Keeps [CosmicLook] in step with the theme of whoever is using the phone. */
@SysUISingleton
class CosmicThemeStartable
@Inject
constructor(
    private val settings: SecureSettings,
    private val userTracker: UserTracker,
    @Main private val mainHandler: Handler,
    @Main private val mainExecutor: Executor,
) : CoreStartable {
    private val observer = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) = read()
    }

    private val weatherObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) = readWeather()
    }

    private val choicesObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) = readChoices()
    }

    private val lockObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) = readLock()
    }

    // The tracker doesn't hold on to it.
    private val userObserver = object : UserTracker.Callback {
        override fun onUserChanged(newUser: Int, userContext: Context) {
            read()
            readWeather()
            readChoices()
            readLock()
        }
    }

    override fun start() {
        settings.registerContentObserverForUserSync(PhoneChoices.SETTING, choicesObserver, UserHandle.USER_ALL)
        settings.registerContentObserverForUserSync(LockLook.SETTING, lockObserver, UserHandle.USER_ALL)
        settings.registerContentObserverForUserSync(PhoneTheme.WORN, observer, UserHandle.USER_ALL)
        settings.registerContentObserverForUserSync(PhoneWeather.SETTING, weatherObserver, UserHandle.USER_ALL)
        userTracker.addCallback(userObserver, mainExecutor)
        read()
        readWeather()
        readChoices()
        readLock()
    }

    private fun readLock() {
        CosmicLook.lockUser = userTracker.userId
        CosmicLook.lock = LockLook.of(settings.getStringForUser(LockLook.SETTING, userTracker.userId))
        CosmicLook.tellBright()
    }

    private fun readChoices() {
        CosmicLook.choose(PhoneChoices.of(settings.getStringForUser(PhoneChoices.SETTING, userTracker.userId)))
        followNight(userTracker.userId)
    }

    private fun readWeather() {
        CosmicLook.weather = PhoneWeather.of(settings.getStringForUser(PhoneWeather.SETTING, userTracker.userId))
    }

    private fun read() {
        val worn = settings.getStringForUser(PhoneTheme.WORN, userTracker.userId)
        CosmicLook.theme = PhoneTheme.of(worn)
        GlassPane.solid = CosmicLook.theme.solid
        CosmicLook.tellBright()
        fetchAwaySky(CosmicLook.theme)
        // Every app that is open is made anew for new colours. That can wait until the journey to a theme is over.
        mainHandler.removeCallbacks(colour)
        mainHandler.postDelayed(colour, 1500)
    }

    private val colour = Runnable {
        followNight(userTracker.userId)
        colourSystem(userTracker.userId)
    }

    /**
     * Makes the phone dark for a world in the dark of space, and light for a bright one, so that glass is as clear in every app
     * as it is at home. It does so once for each world: whoever turns it round after that is left alone, and so is a phone that
     * goes by the hour.
     */
    private fun followNight(user: Int) {
        if (!CosmicLook.choices.nightOfTheme) return settings.run { if (getStringForUser(NIGHT_SET, user) != null) putStringForUser(NIGHT_SET, null, user) }
        val world = CosmicLook.theme.world
        if (world.id == settings.getStringForUser(NIGHT_SET, user)) return
        val modes = userTracker.userContext.getSystemService(UiModeManager::class.java) ?: return
        val now = modes.nightMode
        if (now != UiModeManager.MODE_NIGHT_YES && now != UiModeManager.MODE_NIGHT_NO) return
        if ((now == UiModeManager.MODE_NIGHT_YES) == world.light) modes.setNightModeActivated(!world.light)
        settings.putStringForUser(NIGHT_SET, world.id, user)
    }

    /**
     * Asks Android for a palette made of the theme's accent, the way its own wallpaper settings do. Only a new accent is
     * passed on, so a colour somebody picks in those settings stays until the theme is changed.
     */
    private fun colourSystem(user: Int) {
        val accent = "%06X".format(CosmicLook.theme.accent.toArgb() and 0xFFFFFF)
        if (accent == settings.getStringForUser(PASSED_ON, user)) return
        val saved = settings.getStringForUser(Settings.Secure.THEME_CUSTOMIZATION_OVERLAY_PACKAGES, user)
        val palette = runCatching { JSONObject(saved.orEmpty().ifEmpty { "{}" }) }.getOrDefault(JSONObject())
        palette.put("$PALETTE.system_palette", accent)
        palette.put("$PALETTE.accent_color", accent)
        palette.put("$PALETTE.color_source", "preset")
        palette.remove("$PALETTE.dynamic_color")
        palette.remove("$PALETTE.color_index")
        if (!palette.has("$PALETTE.theme_style")) palette.put("$PALETTE.theme_style", "TONAL_SPOT")
        settings.putStringForUser(Settings.Secure.THEME_CUSTOMIZATION_OVERLAY_PACKAGES, palette.toString(), user)
        settings.putStringForUser(PASSED_ON, accent, user)
    }

    override fun dump(pw: PrintWriter, args: Array<out String>) {
        pw.println("theme: ${CosmicLook.theme}")
        pw.println("choices: ${CosmicLook.choices}")
        pw.println("lock screen: ${CosmicLook.lock}")
        pw.println("sky ready: ${CosmicLook.backdrop.isReady}")
    }

    private companion object {
        const val PALETTE = "android.theme.customization"

        /** The last accent that became the colour of the system. */
        const val PASSED_ON = "cosmic_palette"

        /** The last world that made the phone dark or light. */
        const val NIGHT_SET = "cosmic_night"
    }
}
