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

package com.android.settingslib.spa.framework.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.settingslib.spa.widget.ui.LocalIsInCategory

/** How an app wants its pages to look if they stand on something of its own. Without one they look as they always do. */
interface SpaLook {
    /** The text that stands on the page itself and not on a card, and the text that is less important. */
    val ink: Color
    val muted: Color

    /** The letters of titles, or null for the usual ones. */
    val titleFont: FontFamily?

    /** What everything on a page can see through its composition. */
    @Composable fun Surround(content: @Composable () -> Unit)

    /** Whoever draws what is behind the page may want to know that the one called [title] is there. */
    @Composable fun Titled(title: String)

    /** The card behind a group of settings, or behind one row of it if the group goes on [above] or [below] that row. */
    @Composable fun card(above: Boolean, below: Boolean): Modifier

    /** What is behind a round button. */
    @Composable fun button(): Modifier

    /** What is behind a dialog or a menu with round corners of [corner], in the window that it has to itself. */
    fun pane(corner: Dp): Modifier
}

/** The look of the page this is on. */
val LocalSpaLook = staticCompositionLocalOf<SpaLook?> { null }

/** Puts a dialog or a menu on what the look of the page has for that. Its own colour is then [paneColor]. */
@Composable
fun Modifier.onPane(corner: Dp): Modifier = LocalSpaLook.current?.let { then(it.pane(corner)) } ?: this

/** The colour of a dialog or a menu that would be [usual] without a look. */
@Composable
@ReadOnlyComposable
fun paneColor(usual: Color): Color = if (LocalSpaLook.current != null) Color.Transparent else usual

/** The corners of dialogs and of menus. */
val DialogCorner = 28.dp
val MenuCorner = 20.dp

/** The shape and the shadow of a menu. A shadow would be seen through what the look has. */
val menuShape: Shape
    @Composable
    get() = if (LocalSpaLook.current != null) RoundedCornerShape(MenuCorner) else MenuDefaults.shape
val menuShadow: Dp
    @Composable @ReadOnlyComposable
    get() = if (LocalSpaLook.current != null) 0.dp else MenuDefaults.ShadowElevation

/** The colour behind a page. */
val pageBackground: Color
    @Composable @ReadOnlyComposable
    get() = if (LocalSpaLook.current != null) Color.Transparent else MaterialTheme.colorScheme.settingsBackground

/** Gives [content], which stands on the page itself, the colours for that. */
@Composable
internal fun OnPage(content: @Composable () -> Unit) {
    val look = LocalSpaLook.current ?: return content()
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(onSurface = look.ink, onSurfaceVariant = look.muted, onBackground = look.ink),
        typography = MaterialTheme.typography,
    ) {
        CompositionLocalProvider(LocalContentColor provides look.ink, content = content)
    }
}

/** Tells [content] that it stands on a card, for a row in a list that isn't made with Compose and has cards of its own. */
@Composable
fun OnCard(content: @Composable () -> Unit) {
    if (LocalSpaLook.current == null) return content()
    CompositionLocalProvider(LocalIsInCategory provides true, content = content)
}
