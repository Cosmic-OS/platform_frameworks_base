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

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.UserInfo
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.os.Handler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cosmic.world.PhoneChoices.News
import app.cosmic.world.PhoneChoices.Wish
import app.cosmic.world.PhoneTheme
import com.android.systemui.CoreStartable
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.res.R
import com.android.systemui.settings.UserTracker
import com.android.systemui.statusbar.chips.ui.model.Chronometer
import com.android.systemui.statusbar.chips.ui.model.EventTime
import com.android.systemui.statusbar.chips.ui.model.OngoingActivityChipModel.Content
import com.android.systemui.statusbar.notification.collection.NotificationEntry
import com.android.systemui.statusbar.notification.collection.notifcollection.CommonNotifCollection
import com.android.systemui.statusbar.notification.collection.notifcollection.NotifCollectionListener
import com.android.systemui.statusbar.policy.BatteryController
import com.android.systemui.statusbar.policy.BluetoothController
import com.android.systemui.util.RingerModeTracker
import com.android.systemui.util.time.SystemClock
import java.io.PrintWriter
import java.text.NumberFormat
import java.time.Instant
import java.util.concurrent.Executor
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * An app that is busy with something for you, such as an order or a download, and says so in an ordinary notification.
 * With a new [stamp] it says something new, though the island may look the same.
 */
data class Busy(val key: String, val app: String, val uid: Int, val icon: Drawable?, val name: String, val time: Content?, val share: Float?, val stamp: Long)

/** The time an app writes into its notification itself, and whether it has been seen to run with the clock. */
private class Count(val text: String, val seconds: Int, val at: Long, val runs: Boolean)

/** Something that has just happened, which the island tells for a moment. With a [note] it is about that notification. */
class Moment(val key: Any, val icon: Icon, val isColourful: Boolean, val text: String, val share: Float? = null, val note: String? = null)

/**
 * What the island round the camera tells besides what Android knows as live: apps that never asked for a place there, and
 * short news.
 */
@SysUISingleton
class LiveIsland
@Inject
constructor(
    @Application private val context: Context,
    private val notifications: CommonNotifCollection,
    private val userTracker: UserTracker,
    private val battery: BatteryController,
    private val ringer: RingerModeTracker,
    private val bluetooth: BluetoothController,
    private val clock: SystemClock,
    @Application private val scope: CoroutineScope,
    @Main private val mainHandler: Handler,
    @Main private val mainExecutor: Executor,
) : CoreStartable {
    private val found = LinkedHashMap<String, Busy>()
    private val busyNow = MutableStateFlow(emptyList<Busy>())
    private val momentNow = MutableStateFlow<Moment?>(null)

    /** The newest first. */
    val busy: StateFlow<List<Busy>> = busyNow
    val moment: StateFlow<Moment?> = momentNow

    /** What has something new, and gets a light round it. */
    var lit by mutableStateOf<Any?>(null)
        private set

    private val known = LinkedHashSet<Any>()
    private val said = HashMap<String, String>()
    private val counts = HashMap<String, Count>()

    // The tracker doesn't hold on to it.
    private val userObserver = object : UserTracker.Callback {
        override fun onUserChanged(newUser: Int, userContext: Context) = lookAgain()

        override fun onProfilesChanged(profiles: List<UserInfo>) = lookAgain()
    }

    override fun start() {
        notifications.addCollectionListener(
            object : NotifCollectionListener {
                override fun onEntryAdded(entry: NotificationEntry) {
                    look(entry)
                    glimpse(entry)
                }

                override fun onEntryUpdated(entry: NotificationEntry) {
                    look(entry)
                    if (entry.sbn.notification.flags and Notification.FLAG_ONLY_ALERT_ONCE == 0) glimpse(entry)
                }

                override fun onEntryRemoved(entry: NotificationEntry, reason: Int) {
                    said.remove(entry.key)
                    counts.remove(entry.key)
                    known.remove(entry.key)
                    if (found.remove(entry.key) != null) tell()
                }
            },
        )
        userTracker.addCallback(userObserver, mainExecutor)
        scope.launch { CosmicLook.chosen.collect { lookAgain() } }
        followBattery()
        followSound()
        followBluetooth()
    }

    /** Puts a light round whichever of [keys] the island hasn't shown yet. */
    fun onShown(keys: Collection<Any>) {
        val new = keys.filter { known.add(it) }
        while (known.size > 60) known.remove(known.first())
        new.firstOrNull()?.let(::light)
    }

    private fun light(key: Any) {
        if (!CosmicLook.choices.island.light || CosmicLook.theme.motion == PhoneTheme.Motion.STILL) return
        lit = key
        mainHandler.removeCallbacks(dark)
        mainHandler.postDelayed(dark, 3000)
    }

    private val dark = Runnable { lit = null }

    private fun lookAgain() {
        val before = found.toMap()
        found.clear()
        notifications.allNotifs.sortedBy { it.sbn.postTime }.forEach { entry -> busy(entry, before[entry.key])?.let { found[entry.key] = it } }
        tell()
    }

    private fun look(entry: NotificationEntry) {
        val before = found[entry.key]
        val now = busy(entry, before)
        if (now == null) {
            if (found.remove(entry.key) != null) tell()
            return
        }
        found[entry.key] = now
        // A time or a distance that runs down is nothing new. Another title is, such as an order that is on its way.
        val title = entry.sbn.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.filterNot(Char::isDigit)?.toString().orEmpty()
        if (said.put(entry.key, title).let { it != null && it != title }) light(entry.key)
        tell()
    }

    private fun tell() {
        busyNow.value = found.values.reversed().take(MOST)
    }

    private fun isMine(user: Int) = user < 0 || userTracker.userProfiles.any { it.id == user }

    private fun busy(entry: NotificationEntry, before: Busy?): Busy? {
        val island = CosmicLook.choices.island
        val sbn = entry.sbn
        val told = sbn.notification
        val wish = island.wish(sbn.packageName)
        if (!CosmicLook.choices.drops || !island.tells(News.APPS) || wish == Wish.NEVER || !isMine(sbn.userId)) return null
        // What is promoted, a call or music has a place already.
        if (told.flags and Notification.FLAG_ONGOING_EVENT == 0 || told.isPromotedOngoing || told.isGroupSummary) return null
        if (told.isMediaNotification || told.isStyle(Notification.CallStyle::class.java)) return null
        if (entry.importance < NotificationManager.IMPORTANCE_LOW) return null

        val share = told.progress()?.share
        val runs = told.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) && told.`when` != 0L
        val count = count(entry)?.takeIf { it.runs }
        if (wish != Wish.ALWAYS && share == null && !runs && count == null && told.category != Notification.CATEGORY_NAVIGATION && !comes(told)) return null
        val app = if (before == null) runCatching { context.packageManager.getApplicationInfoAsUser(sbn.packageName, 0, sbn.user) }.getOrNull() else null
        return Busy(
            key = entry.key,
            app = sbn.packageName,
            uid = sbn.uid,
            icon = before?.icon ?: app?.loadUnbadgedIcon(context.packageManager),
            name = before?.name ?: app?.loadLabel(context.packageManager)?.toString() ?: sbn.packageName,
            time = if (runs) timer(told) else (count?.text ?: arrival(told))?.let(Content::Text),
            share = share,
            stamp = sbn.postTime,
        )
    }

    private fun timer(told: Notification) = Content.Timer(
        value = Chronometer.Running(EventTime.ClockTime(Instant.ofEpochMilli(told.`when`)), isCountdown = told.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)),
        timeSource = clock,
    )

    /** Recorders and the like may write "00:26" anew every second. A time of day looks the same, but doesn't go that fast. */
    private fun count(entry: NotificationEntry): Count? {
        val told = entry.sbn.notification
        val text = if (told.flags and Notification.FLAG_FOREGROUND_SERVICE == 0) null else {
            listOf(Notification.EXTRA_TEXT, Notification.EXTRA_TITLE, Notification.EXTRA_SUB_TEXT).firstNotNullOfOrNull { key -> told.extras.getCharSequence(key)?.let { COUNT.find(it)?.value } }
        }
        if (text == null) {
            counts.remove(entry.key)
            return null
        }
        val before = counts[entry.key]
        val seconds = text.split(':').fold(0) { sum, part -> sum * 60 + part.toInt() }
        val at = entry.sbn.postTime
        val runs = before != null && (before.runs || seconds != before.seconds && abs(abs(seconds - before.seconds) - (at - before.at) / 1000f) <= 1.5f)
        return Count(text, seconds, at, runs).also { counts[entry.key] = it }
    }

    /** How long it takes, how far it is or when it is here, if the notification says so somewhere. */
    private fun arrival(told: Notification): String? {
        told.extras.getCharSequence(Notification.EXTRA_SHORT_CRITICAL_TEXT)?.toString()?.ifBlank { null }?.let { return it }
        return listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_SUB_TEXT, Notification.EXTRA_BIG_TEXT)
            .firstNotNullOfOrNull { key -> told.extras.getCharSequence(key)?.let { ARRIVAL.find(it)?.value } }
    }

    /** Whether an app nobody thought of tells when something comes. A distance isn't enough, as those who count steps have one too. */
    private fun comes(told: Notification) =
        listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_BIG_TEXT).any { key -> told.extras.getCharSequence(key)?.let(COMES::containsMatchIn) == true }

    /** New notifications show for a moment, except those that come down as a card anyway. */
    private fun glimpse(entry: NotificationEntry) {
        val sbn = entry.sbn
        val told = sbn.notification
        if (!sbn.isClearable || told.isGroupSummary || told.isMediaNotification || !isMine(sbn.userId)) return
        if (entry.importance != NotificationManager.IMPORTANCE_DEFAULT || entry.shouldSuppressStatusBar()) return
        // When SystemUI starts it hears of everything that is there already.
        if (clock.currentTimeMillis() - sbn.postTime > 5000) return
        if (CosmicLook.choices.island.wish(sbn.packageName) == Wish.NEVER) return
        val apps = context.packageManager
        val app = runCatching { apps.getApplicationInfoAsUser(sbn.packageName, 0, sbn.user) }.getOrNull() ?: return
        val title = told.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.ifBlank { null } ?: app.loadLabel(apps).toString()
        tell(News.NOTES, Moment("note:${entry.key}", Icon.Loaded(app.loadUnbadgedIcon(apps), null), isColourful = true, text = title, note = entry.key))
    }

    private fun followBattery() = battery.addCallback(
        object : BatteryController.BatteryStateChangeCallback {
            private var was: Boolean? = null

            override fun onBatteryLevelChanged(level: Int, pluggedIn: Boolean, charging: Boolean) {
                if (was == false && pluggedIn) {
                    val icon = Icon.Resource(R.drawable.ic_accessory_popup_bolt, null)
                    tell(News.CHARGING, Moment("charging", icon, isColourful = false, text = percent(level), share = level / 100f))
                }
                was = pluggedIn
            }
        },
    )

    private fun followSound() {
        var was: Int? = null
        ringer.ringerModeInternal.observeForever { mode ->
            if (was != null && was != mode) {
                val (icon, text) = when (mode) {
                    AudioManager.RINGER_MODE_SILENT -> R.drawable.ic_volume_ringer_mute to R.string.volume_ringer_status_silent
                    AudioManager.RINGER_MODE_VIBRATE -> R.drawable.ic_volume_ringer_vibrate to R.string.volume_ringer_status_vibrate
                    else -> R.drawable.ic_volume_ringer to R.string.volume_ringer_status_normal
                }
                tell(News.SOUND, Moment("sound:$mode", Icon.Resource(icon, null), isColourful = false, text = context.getString(text)))
            }
            was = mode
        }
    }

    private fun followBluetooth() {
        fun connected() = bluetooth.connectedDevices.associateBy { it.address }
        var were = connected().keys.toSet()
        val look = {
            val now = connected()
            now.values.firstOrNull { it.address !in were }?.let { device ->
                val level = device.batteryLevel
                val icon = Icon.Resource(R.drawable.ic_bluetooth_connected, null)
                tell(News.BLUETOOTH, Moment("bluetooth:${device.address}", icon, isColourful = false, text = device.name.orEmpty(), share = if (level in 0..100) level / 100f else null))
            }
            were = now.keys.toSet()
        }
        bluetooth.addCallback(
            object : BluetoothController.Callback {
                override fun onBluetoothStateChange(enabled: Boolean) = look()

                override fun onBluetoothDevicesChanged() = look()
            },
        )
    }

    private fun percent(level: Int) = NumberFormat.getPercentInstance().format(level / 100.0)

    private fun tell(news: News, next: Moment) {
        if (!tells(news)) return
        // It may be the same as last time, and is new all the same.
        known.remove(next.key)
        momentNow.value = next
        mainHandler.removeCallbacks(over)
        mainHandler.postDelayed(over, 3500)
    }

    private val over = Runnable { momentNow.value = null }

    override fun dump(pw: PrintWriter, args: Array<out String>) {
        found.values.forEach { pw.println("${it.app}: share=${it.share} time=${it.time?.logName}") }
        pw.println("moment: ${momentNow.value?.key}")
    }

    companion object {
        /** Whether the island is on, and tells such news. Nobody else has to say it then. */
        fun tells(news: News) = CosmicLook.choices.drops && CosmicLook.choices.island.tells(news)

        /** As many as there is any use in swiping through. */
        private const val MOST = 3

        /** "00:26" or "1:00:26". */
        private val COUNT = Regex("""(?<![\d:])(\d{1,2}:)?\d{1,2}:[0-5]\d(?![\d:]|\s?[ap]\.?m\b)""", RegexOption.IGNORE_CASE)

        /** "7:40 pm" or "12 min". */
        private val COMES = Regex("""\b(\d{1,2}:\d{2}\s?[ap]\.?m\b|\d{1,3}\s?min(s|utes?)?\b)""", RegexOption.IGNORE_CASE)

        /** "19:40", "7:40 pm", "12 min", "350 m" or "1.2 km". */
        private val ARRIVAL = Regex("""\b(\d{1,2}:\d{2}(\s?[ap]\.?m\b)?|\d{1,3}\s?min(s|utes?)?\b|\d{1,4}([.,]\d+)?\s?(m|km|ft|mi)\b)""", RegexOption.IGNORE_CASE)
    }
}
