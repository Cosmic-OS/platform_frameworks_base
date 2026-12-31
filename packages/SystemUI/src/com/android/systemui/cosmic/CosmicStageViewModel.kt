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

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import app.cosmic.lock.AodNews
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.keyguard.domain.interactor.KeyguardClockInteractor
import com.android.systemui.keyguard.domain.interactor.KeyguardInteractor
import com.android.systemui.keyguard.shared.model.ClockSizeSetting
import com.android.systemui.keyguard.ui.viewmodel.BurnInMovementState
import com.android.systemui.lifecycle.HydratedActivatable
import com.android.systemui.media.controls.domain.pipeline.interactor.MediaCarouselInteractor
import com.android.systemui.media.remedia.domain.interactor.MediaInteractor
import com.android.systemui.media.remedia.shared.model.MediaSessionState
import com.android.systemui.shade.domain.interactor.ShadeModeInteractor
import com.android.systemui.statusbar.notification.domain.interactor.ActiveNotificationsInteractor
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import java.util.Calendar
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** What the stage of the lock screen has to know about the phone. */
class CosmicStageViewModel
@AssistedInject
constructor(
    @Application private val context: Context,
    keyguardInteractor: KeyguardInteractor,
    clockInteractor: KeyguardClockInteractor,
    burnInFactory: BurnInMovementState.Factory,
    private val media: MediaInteractor,
    notifications: ActiveNotificationsInteractor,
    carousel: MediaCarouselInteractor,
    shadeMode: ShadeModeInteractor,
) : HydratedActivatable() {
    private val burnIn = burnInFactory.create()

    /** From 0, awake, to 1, always-on display. */
    val doze: Float by keyguardInteractor.dozeAmount.hydratedStateOf(0f)

    private val hasNotifications: Boolean by notifications.areAnyNotificationsPresent.hydratedStateOf(false)
    private val hasMusic: Boolean by carousel.hasActiveMedia.hydratedStateOf(false)
    private val isWide: Boolean by shadeMode.isFullWidthShadeFlow.map { !it }.hydratedStateOf(false)

    /**
     * Whether notifications or music need the room below the clock, or somebody always wants it small. The size of the
     * system's own clock says the same, but it is only known once that clock is there, and we do without it.
     */
    val isAside: Boolean get() = isSmall || hasMusic || hasNotifications && !isWide
    private val isSmall: Boolean by clockInteractor.selectedClockSize.map { it == ClockSizeSetting.SMALL }.hydratedStateOf(false)

    /** Another number for every minute that passes while the phone sleeps, when nobody else tells the time. */
    val tick: Long by keyguardInteractor.dozeTimeTick.hydratedStateOf(0L)

    private val battery: AodNews by batteryNews().hydratedStateOf(AodNews())

    val shift: Offset get() = burnIn.translation

    val news: AodNews
        get() {
            val playing = media.sessions.firstOrNull { it.state == MediaSessionState.Playing }
            return battery.copy(song = playing?.title, artist = playing?.subtitle)
        }

    /** Since when the phone sleeps, so that it can go darker after a while. */
    var asleepSince = 0L
        private set

    fun onDozing(isDozing: Boolean) {
        asleepSince = if (!isDozing) 0L else if (asleepSince == 0L) System.currentTimeMillis() else asleepSince
    }

    /** How much of the always-on display is still to be seen: all, a part, or nothing. */
    fun lightNow(): Float {
        val aod = CosmicLook.lock.aod
        val now = Calendar.getInstance()
        if (aod.isDark(now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE))) return 0f
        val minutes = if (asleepSince == 0L) 0 else ((System.currentTimeMillis() - asleepSince) / 60_000L).toInt()
        return when {
            aod.sleepAfter in 1..minutes -> 0f
            aod.dimAfter in 1..minutes -> 0.45f
            else -> 1f
        }
    }

    override suspend fun onActivated() {
        coroutineScope { launch { burnIn.activate() } }
    }

    private fun batteryNews(): Flow<AodNews> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(of(intent))
            }
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { trySend(of(it)) }
        awaitClose { context.unregisterReceiver(receiver) }
    }

    private fun of(battery: Intent): AodNews {
        val full = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        return AodNews(battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / full, battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
    }

    @AssistedFactory
    interface Factory {
        fun create(): CosmicStageViewModel
    }
}
