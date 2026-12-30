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
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.setValue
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
import dagger.Lazy
import javax.inject.Inject

/** Something to press in an open drop. Without a [label] it is a round button with its [icon], bigger if it [isMain]. */
class LiveAction(val label: String?, val icon: Icon? = null, val isEnd: Boolean = false, val isMain: Boolean = false, val run: () -> Unit)

/** What an open drop says. */
class LiveCard(
    val title: String,
    val text: String?,
    val picture: Drawable?,
    val symbol: Icon?,
    val time: OngoingActivityChipModel.Content?,
    val progress: Float?,
    val actions: List<LiveAction>,
    val isRecording: Boolean = false,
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
) {
    /** Where the drop that was touched is, in pixels of the screen. */
    var from = RectF()

    // An app may change what its card says without its drop looking any different.
    private var active by mutableStateOf(emptyList<OngoingActivityChipModel.Active>(), neverEqualPolicy())
    private var window: LiveDropWindow? = null

    /** Whether a card stands where the drop was. */
    var isOpen by mutableStateOf(false)

    fun follow(chips: List<OngoingActivityChipModel.Active>) {
        active = chips
    }

    /** What a touch on [chip] does. Drops that ask something first, such as whether to stop sharing, keep doing so. */
    fun behaviour(chip: OngoingActivityChipModel.Active): ClickBehavior =
        if (chip.clickBehavior !is ClickBehavior.None && (chip.notificationKey != null || chip.key == ScreenRecordChipViewModel.KEY)) {
            ClickBehavior.ExpandAction { open(chip.id) }
        } else {
            chip.clickBehavior
        }

    fun open(id: Any) {
        window?.let { return it.close() }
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
        window?.let { if (it.id !in ids) it.close() }
    }

    fun card(id: Any): LiveCard? =
        active.firstOrNull { it.id == id }?.let { if (it.key == ScreenRecordChipViewModel.KEY) recording(it) else notification(it) }
            ?: media.sessions.firstOrNull { it.key == id }?.let(::playing)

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

    private fun notification(chip: OngoingActivityChipModel.Active): LiveCard? {
        val sbn = notifications.getEntry(chip.notificationKey ?: return null)?.sbn ?: return null
        val told = sbn.notification
        val extras = told.extras
        val apps = context.packageManager
        val app = runCatching { apps.getApplicationInfoAsUser(sbn.packageName, 0, sbn.user) }.getOrNull()
        val picture = runCatching { told.getLargeIcon()?.loadDrawableAsUser(context, sbn.userId) }.getOrNull() ?: app?.loadIcon(apps)
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.ifBlank { null } ?: app?.loadLabel(apps)?.toString().orEmpty()
        // What a clock or a workout measures, such as "Timer".
        val measured = extras.getParcelableArrayList("android.metrics", Bundle::class.java)?.firstOrNull()?.getCharSequence("label")
        val most = extras.getInt(Notification.EXTRA_PROGRESS_MAX)
        val hangUp = extras.getParcelable(Notification.EXTRA_HANG_UP_INTENT, PendingIntent::class.java)
        val actions = told.actions.orEmpty()
            // An answer needs a keyboard, and the card in the drawer has one.
            .filter { it.actionIntent != null && it.remoteInputs.isNullOrEmpty() && it.actionIntent != hangUp }
            .take(if (hangUp != null) 1 else 3)
            .map { action -> LiveAction(action.title?.toString().orEmpty()) { send(action.actionIntent) } }
        return LiveCard(
            title = title,
            text = (extras.getCharSequence(Notification.EXTRA_TEXT) ?: measured ?: app?.loadLabel(apps))?.toString()?.ifBlank { null }.takeIf { it != title },
            picture = picture,
            symbol = null,
            time = chip.content,
            progress = if (most > 0) (extras.getInt(Notification.EXTRA_PROGRESS) / most.toFloat()).coerceIn(0f, 1f) else null,
            actions = if (hangUp == null) actions else actions + LiveAction(context.getString(R.string.cosmic_hang_up), isEnd = true) { send(hangUp) },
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
            progress = if (session.durationMs > 0) (session.positionMs / session.durationMs.toFloat()).coerceIn(0f, 1f) else null,
            actions = buttons.mapIndexedNotNull { index, button ->
                (button as? MediaActionModel.Action)?.run { onClick?.let { LiveAction(null, icon, isMain = index == 1, run = it) } }
            },
            open = { session.onClick(null) },
        )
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
