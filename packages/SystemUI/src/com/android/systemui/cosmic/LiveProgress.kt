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
import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Bundle

/**
 * How far something is. [share] goes from 0 to 1 and is null if nobody knows. The way there may have [cuts] between its
 * parts, and [points] to pass.
 */
class LiveProgress(val share: Float?, val cuts: List<Float> = emptyList(), val points: List<Float> = emptyList(), val rider: Drawable? = null)

/** What the notification says of its progress, or null if it has none. With a [context], also the picture that moves along. */
fun Notification.progress(context: Context? = null, user: Int = 0): LiveProgress? {
    val most = extras.getInt(Notification.EXTRA_PROGRESS_MAX)
    val isUnknown = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)
    if (most <= 0) return if (isUnknown) LiveProgress(null) else null
    // "length" and "position" are what Notification.ProgressStyle calls them.
    var end = 0
    val ends = extras.getParcelableArrayList(Notification.EXTRA_PROGRESS_SEGMENTS, Bundle::class.java).orEmpty().map { part ->
        end += part.getInt("length").coerceAtLeast(0)
        end / most.toFloat()
    }
    val points = extras.getParcelableArrayList(Notification.EXTRA_PROGRESS_POINTS, Bundle::class.java).orEmpty().map { it.getInt("position") / most.toFloat() }
    val rider = context?.let { extras.getParcelable(Notification.EXTRA_PROGRESS_TRACKER_ICON, Icon::class.java)?.loadDrawableAsUser(it, user) }
    return LiveProgress(
        share = if (isUnknown) null else (extras.getInt(Notification.EXTRA_PROGRESS) / most.toFloat()).coerceIn(0f, 1f),
        cuts = ends.dropLast(1).filter { it > 0f && it < 1f },
        points = points.filter { it in 0f..1f },
        rider = rider,
    )
}
