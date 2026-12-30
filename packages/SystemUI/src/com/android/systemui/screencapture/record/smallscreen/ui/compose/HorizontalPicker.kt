/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.systemui.screencapture.record.smallscreen.ui.compose

import android.view.WindowManager
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import app.cosmic.hue.ColourDialog
import app.cosmic.hue.Hues
import app.cosmic.hue.planetLight
import app.cosmic.hue.planetOf
import com.android.compose.modifiers.size
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.screencapture.record.smallscreen.ui.viewmodel.PickerOptionViewModel
import com.android.systemui.screencapture.record.smallscreen.ui.viewmodel.PickerViewModel

@Composable
fun <MODEL_TYPE : Any> HorizontalPicker(
    viewModel: PickerViewModel<MODEL_TYPE>,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(28.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier =
                Modifier.horizontalScroll(rememberScrollState())
                    .height(56.dp)
                    .padding(horizontal = 8.dp),
        ) {
            viewModel.options.fastForEachIndexed { index, option ->
                val selected = index == viewModel.selectedIndex
                when (option) {
                    is PickerOptionViewModel.Color<MODEL_TYPE> -> {
                        CircularSelectableButton(
                            selected = selected,
                            onSelected = { viewModel.onOptionSelected(option) },
                            modifier = Modifier.size(48.dp),
                        ) {
                            val context = LocalContext.current
                            Spacer(
                                modifier =
                                    Modifier.fillMaxSize().planetOf(option.color).semantics {
                                        contentDescription =
                                            Hues.name(context, option.color.toArgb())
                                    }
                            )
                        }
                    }

                    is PickerOptionViewModel.Icon<MODEL_TYPE> -> {
                        CircularSelectableButton(
                            selected = selected,
                            onSelected = { viewModel.onOptionSelected(option) },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(icon = option.icon, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
            OwnColorButton(viewModel)
        }
    }
}

/** Opens the color picker of the phone, and shows the color that came from there. */
@Composable
private fun <MODEL_TYPE : Any> OwnColorButton(viewModel: PickerViewModel<MODEL_TYPE>) {
    val context = LocalContext.current
    val view = LocalView.current
    val description = stringResource(app.cosmic.R.string.cosmic_hue_more)
    val ownColor = viewModel.ownColor
    val dialog = remember { arrayOfNulls<ColourDialog>(1) }
    DisposableEffect(viewModel) { onDispose { dialog[0]?.dismiss() } }
    val open = {
        if (dialog[0]?.isShowing != true) {
            val current =
                ownColor
                    ?: (viewModel.options.getOrNull(viewModel.selectedIndex)
                            as? PickerOptionViewModel.Color)
                        ?.color
                    ?: Color.Red
            dialog[0] =
                ColourDialog(context, description, current.toArgb()) {
                        viewModel.onOwnColorSelected(it)
                    }
                    .apply {
                        window?.apply {
                            // The toolbar is in a window above the others, and this belongs on top.
                            (view.rootView.layoutParams as? WindowManager.LayoutParams)?.let {
                                setType(it.type)
                            }
                            addPrivateFlags(
                                WindowManager.LayoutParams.SYSTEM_FLAG_SHOW_FOR_ALL_USERS
                            )
                        }
                        show()
                    }
        }
    }
    CircularSelectableButton(
        selected = ownColor != null,
        onSelected = open,
        onSelectedAgain = open,
        modifier = Modifier.size(48.dp).semantics { contentDescription = description },
    ) {
        Spacer(
            modifier =
                if (ownColor != null) {
                    Modifier.fillMaxSize().planetOf(ownColor)
                } else {
                    Modifier.fillMaxSize()
                        .planetLight()
                        .background(Brush.sweepGradient(Hues.SPECTRUM.map { Color(it) }))
                }
        )
    }
}

@Composable
fun CircularSelectableButton(
    selected: Boolean,
    onSelected: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectedAgain: () -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val rimColor = MaterialTheme.colorScheme.onSurface
    val selectedOutlineStrokeWidth = 2.dp
    val deselectedOutlineStrokeWidth = 0.5.dp
    val selectedState = remember { MutableTransitionState(false) }
    selectedState.targetState = selected
    val selectedTransition = rememberTransition(selectedState)
    val strokeWidth: Dp by
        selectedTransition.animateDp { selected ->
            if (selected) {
                selectedOutlineStrokeWidth
            } else {
                deselectedOutlineStrokeWidth
            }
        }
    val contentSize: Dp by
        selectedTransition.animateDp { selected ->
            if (selected) {
                26.dp
            } else {
                20.dp
            }
        }
    val backgroundCircleRadius: Dp by
        selectedTransition.animateDp { selected ->
            if (selected) {
                16.dp - selectedOutlineStrokeWidth / 2
            } else {
                10.dp
            }
        }

    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .clip(CircleShape)
                .drawWithContent {
                    drawContent()
                    drawCircle(
                        color = rimColor,
                        radius = backgroundCircleRadius.toPx(),
                        style = Stroke(width = strokeWidth.toPx()),
                    )
                }
                .clickable(
                    onClick = {
                        if (selected) {
                            onSelectedAgain()
                        } else {
                            onSelected()
                        }
                    }
                ),
    ) {
        Box(
            modifier =
                Modifier.clip(CircleShape)
                    .size(width = { contentSize.roundToPx() }, height = { contentSize.roundToPx() })
        ) {
            content()
        }
    }
}
