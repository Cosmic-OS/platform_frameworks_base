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
import android.database.ContentObserver
import android.os.Handler
import android.os.UserHandle
import app.cosmic.world.PhoneTheme
import com.android.systemui.CoreStartable
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.settings.UserTracker
import com.android.systemui.util.settings.SecureSettings
import java.io.PrintWriter
import java.util.concurrent.Executor
import javax.inject.Inject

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

    override fun start() {
        settings.registerContentObserverForUserSync(PhoneTheme.WORN, observer, UserHandle.USER_ALL)
        userTracker.addCallback(
            object : UserTracker.Callback {
                override fun onUserChanged(newUser: Int, userContext: Context) = read()
            },
            mainExecutor,
        )
        read()
    }

    private fun read() {
        CosmicLook.theme = PhoneTheme.of(settings.getStringForUser(PhoneTheme.WORN, userTracker.userId))
    }

    override fun dump(pw: PrintWriter, args: Array<out String>) {
        pw.println("theme: ${CosmicLook.theme}")
        pw.println("sky ready: ${CosmicLook.backdrop.isReady}")
    }
}
