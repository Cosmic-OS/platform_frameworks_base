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
import com.android.internal.statusbar.statusBarService
import com.android.systemui.kosmos.Kosmos
import com.android.systemui.media.remedia.domain.interactor.mediaInteractor
import com.android.systemui.plugins.activityStarter
import com.android.systemui.statusbar.chips.screenrecord.ui.viewmodel.screenRecordChipViewModel
import com.android.systemui.statusbar.notification.collection.notifcollection.commonNotifCollection
import com.android.systemui.statusbar.notification.stack.domain.interactor.headsUpNotificationInteractor

val Kosmos.liveDrops: LiveDrops by Kosmos.Fixture {
    LiveDrops(testableContext, commonNotifCollection, activityStarter, { screenRecordChipViewModel }, mediaInteractor, statusBarService, { headsUpNotificationInteractor })
}
