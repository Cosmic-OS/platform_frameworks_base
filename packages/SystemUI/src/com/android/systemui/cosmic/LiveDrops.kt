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

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.RemoteException
import android.service.notification.NotificationStats
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.setValue
import app.cosmic.world.PhoneChoices
import com.android.internal.statusbar.IStatusBarService
import com.android.internal.statusbar.NotificationVisibility
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.media.remedia.domain.interactor.MediaInteractor
import com.android.systemui.media.remedia.domain.model.MediaActionModel
import com.android.systemui.media.remedia.domain.model.MediaSessionModel
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.systemui.statusbar.chips.screenrecord.ui.viewmodel.ScreenRecordChipViewModel
import com.android.systemui.statusbar.chips.ui.model.OngoingActivityChipModel
import com.android.systemui.statusbar.chips.ui.model.OngoingActivityChipModel.ClickBehavior
import com.android.systemui.statusbar.notification.collection.notifcollection.CommonNotifCollection
import com.android.systemui.statusbar.notification.domain.interactor.HeadsUpNotificationInteractor
import dagger.Lazy
import javax.inject.Inject
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first

/** Something to press in an open drop. Without a [label] it is a round button with its [icon], bigger if it [isMain]. */
class LiveAction(
    val label: String?,
    val icon: Icon? = null,
    val isEnd: Boolean = false,
    val isMain: Boolean = false,
    val closes: Boolean = isEnd,
    val run: () -> Unit,
)

/** Where what plays is, in milliseconds. Without [seek] it can't be moved. */
class LiveTrack(val position: Long, val duration: Long, val seek: ((Long) -> Unit)?)

/** What an open drop says. */
class LiveCard(
    val title: String,
    val text: String?,
    val picture: Drawable?,
    val symbol: Icon?,
    val time: OngoingActivityChipModel.Content?,
    val progress: LiveProgress?,
    val actions: List<LiveAction>,
    val isRecording: Boolean = false,
    val track: LiveTrack? = null,
    val open: () -> Unit,
)

/** What is going on right now, in the drop round the camera. Touched, the drop opens into a card with what can be done about it. */
@SysUISingleton
class LiveDrops
@Inject
constructor(
    @Application private val context: Context,
    private val notifications: CommonNotifCollection,
    private val activityStarter: ActivityStarter,
    private val recorder: Lazy<ScreenRecordChipViewModel>,
    private val media: MediaInteractor,
    private val statusBar: IStatusBarService,
    private val headsUp: Lazy<HeadsUpNotificationInteractor>,
) {
    /** Where the drop that was touched is, in pixels of the screen. */
    var from = RectF()

    // An app may change what its card says without its drop looking any different.
    private var active by mutableStateOf(emptyList<OngoingActivityChipModel.Active>(), neverEqualPolicy())
    private var busy by mutableStateOf(emptyList<Busy>(), neverEqualPolicy())
    private var window: LiveDropWindow? = null

    /** Whether the open card is about something the island told for a moment, and stays though the island is over it. */
    private var isGlimpse = false

    /** Whether a card stands where the drop was. */
    var isOpen by mutableStateOf(false)

    fun follow(chips: List<OngoingActivityChipModel.Active>) {
        active = chips
    }

    /** The same for what apps are busy with. */
    fun followBusy(apps: List<Busy>) {
        busy = apps
    }

    /** What touching or holding the drop of [id] does: one opens its card and the other its [app], if there is one. */
    fun touch(id: Any, isHeld: Boolean, app: (() -> Unit)?) {
        if (app == null || (CosmicLook.choices.island.tap == PhoneChoices.Tap.CARD) != isHeld) open(id) else app()
    }

    /** What opens the app that the notification called [key] is from. */
    fun appOf(key: String): (() -> Unit)? =
        notifications.getEntry(key)?.sbn?.notification?.contentIntent?.let { { activityStarter.postStartActivityDismissingKeyguard(it) } }

    /** What a touch on [chip] does. Drops that ask something first, such as whether to stop sharing, keep doing so. */
    fun behaviour(chip: OngoingActivityChipModel.Active): ClickBehavior =
        if (chip.clickBehavior !is ClickBehavior.None && (chip.notificationKey != null || chip.key == ScreenRecordChipViewModel.KEY)) {
            ClickBehavior.ExpandAction { touch(chip.id, isHeld = false, chip.notificationKey?.let(::appOf)) }
        } else {
            chip.clickBehavior
        }

    fun open(id: Any, isGlimpse: Boolean = false) {
        window?.let { return it.close() }
        this.isGlimpse = isGlimpse
        val opened = LiveDropWindow(context, this, id, RectF(from))
        opened.setOnDismissListener {
            isOpen = false
            if (window === opened) window = null
        }
        window = opened
        opened.show()
    }

    /** Closes the open drop if what it was about is over, or the status bar is covered. */
    fun onShown(ids: Set<Any>) {
        window?.let { if (!isGlimpse && it.id !in ids) it.close() }
    }

    /** Waits until a notification comes down, such as a call. It needs the place of the card, and its buttons matter more. */
    suspend fun untilAlert() {
        headsUp.get().hasPinnedRows.dropWhile { it }.first { it }
    }

    fun card(id: Any): LiveCard? =
        active.firstOrNull { it.id == id }?.let { if (it.key == ScreenRecordChipViewModel.KEY) recording(it) else notification(it.notificationKey, it.content) }
            ?: media.sessions.firstOrNull { it.key == id }?.let(::playing)
            ?: notification(id as? String, busy.firstOrNull { it.key == id }?.time)

    private val OngoingActivityChipModel.Active.id: Any get() = notificationKey ?: key

    private fun recording(chip: OngoingActivityChipModel.Active): LiveCard {
        val options = { (chip.clickBehavior as? ClickBehavior.ExpandAction)?.onClick?.invoke(null); Unit }
        return LiveCard(
            title = context.getString(R.string.screenrecord_ongoing_screen_only),
            text = context.getString(R.string.cosmic_recording_saved_to),
            picture = null,
            symbol = Icon.Resource(ScreenRecordChipViewModel.ICON, null),
            time = chip.content,
            progress = null,
            actions = listOf(
                LiveAction(context.getString(R.string.cosmic_recording_options), run = options),
                LiveAction(context.getString(R.string.cosmic_recording_stop), isEnd = true) { recorder.get().stopFromDrop() },
            ),
            isRecording = true,
            open = options,
        )
    }

    private fun notification(key: String?, time: OngoingActivityChipModel.Content?): LiveCard? {
        val sbn = notifications.getEntry(key ?: return null)?.sbn ?: return null
        val told = sbn.notification
        val extras = told.extras
        val apps = context.packageManager
        val app = runCatching { apps.getApplicationInfoAsUser(sbn.packageName, 0, sbn.user) }.getOrNull()
        val picture = runCatching { told.getLargeIcon()?.loadDrawableAsUser(context, sbn.userId) }.getOrNull() ?: app?.loadIcon(apps)
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.ifBlank { null } ?: app?.loadLabel(apps)?.toString().orEmpty()
        // What a clock or a workout measures, such as "Timer".
        val measured = extras.getParcelableArrayList("android.metrics", Bundle::class.java)?.firstOrNull()?.getCharSequence("label")
        val hangUp = extras.getParcelable(Notification.EXTRA_HANG_UP_INTENT, PendingIntent::class.java)
        val actions = told.actions.orEmpty()
            // An answer needs a keyboard, and the card in the drawer has one.
            .filter { it.actionIntent != null && it.remoteInputs.isNullOrEmpty() && it.actionIntent != hangUp }
            .take(if (hangUp != null) 1 else if (sbn.isClearable) 2 else 3)
            .map { action -> LiveAction(action.title?.toString().orEmpty()) { send(action.actionIntent) } }
        val end = when {
            hangUp != null -> LiveAction(context.getString(R.string.cosmic_hang_up), isEnd = true) { send(hangUp) }
            sbn.isClearable -> LiveAction(context.getString(R.string.cosmic_island_clear), closes = true) { clear(sbn) }
            else -> null
        }
        return LiveCard(
            title = title,
            text = (extras.getCharSequence(Notification.EXTRA_TEXT) ?: measured ?: app?.loadLabel(apps))?.toString()?.ifBlank { null }.takeIf { it != title },
            picture = picture,
            symbol = null,
            time = time,
            progress = told.progress(context, sbn.userId),
            actions = actions + listOfNotNull(end),
            open = { told.contentIntent?.let(activityStarter::postStartActivityDismissingKeyguard) },
        )
    }

    private fun playing(session: MediaSessionModel): LiveCard {
        val buttons = listOf(session.leftAction, session.playPauseAction, session.rightAction)
        val art = (session.background as? Icon.Loaded)?.drawable
        return LiveCard(
            title = session.title,
            text = session.subtitle ?: session.appName,
            picture = art,
            symbol = if (art == null) session.appIconModel.appIcon else null,
            time = null,
            progress = null,
            actions = buttons.mapIndexedNotNull { index, button ->
                (button as? MediaActionModel.Action)?.run { onClick?.let { LiveAction(null, icon, isMain = index == 1, run = it) } }
            },
            track = if (session.durationMs <= 0) null else LiveTrack(
                position = session.positionMs.coerceIn(0, session.durationMs),
                duration = session.durationMs,
                seek = if (session.canBeScrubbed) { to -> media.seek(session.key, to) } else null,
            ),
            open = { session.onClick(null) },
        )
    }

    private fun clear(sbn: StatusBarNotification) {
        val place = NotificationVisibility.obtain(sbn.key, 0, 1, true)
        try {
            statusBar.onNotificationClear(
                sbn.packageName, sbn.user.identifier, sbn.key, NotificationStats.DISMISSAL_OTHER, NotificationStats.DISMISS_SENTIMENT_NEUTRAL, place, false,
            )
        } catch (gone: RemoteException) {
            Log.w("LiveDrops", "The notification stays", gone)
        }
    }

    private fun send(intent: PendingIntent) {
        if (intent.isActivity) return activityStarter.postStartActivityDismissingKeyguard(intent)
        try {
            val options = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS)
            intent.send(options.toBundle())
        } catch (gone: PendingIntent.CanceledException) {
            Log.w("LiveDrops", "The app took this action back", gone)
        }
    }
}
