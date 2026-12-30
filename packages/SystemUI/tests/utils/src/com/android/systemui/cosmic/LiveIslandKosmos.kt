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

import android.content.testableContext
import android.os.fakeExecutorHandler
import com.android.systemui.concurrency.fakeExecutor
import com.android.systemui.kosmos.Kosmos
import com.android.systemui.kosmos.applicationCoroutineScope
import com.android.systemui.settings.userTracker
import com.android.systemui.statusbar.notification.collection.notifcollection.commonNotifCollection
import com.android.systemui.statusbar.policy.batteryController
import com.android.systemui.statusbar.policy.fakeBluetoothController
import com.android.systemui.util.RingerModeTracker
import com.android.systemui.util.time.systemClock
import org.mockito.kotlin.mock

/** Not started: it tells only what a test puts into it. */
val Kosmos.liveIsland: LiveIsland by Kosmos.Fixture {
    LiveIsland(
        context = testableContext,
        notifications = commonNotifCollection,
        userTracker = userTracker,
        battery = batteryController,
        ringer = mock<RingerModeTracker>(),
        bluetooth = fakeBluetoothController,
        clock = systemClock,
        scope = applicationCoroutineScope,
        mainHandler = fakeExecutorHandler,
        mainExecutor = fakeExecutor,
    )
}
