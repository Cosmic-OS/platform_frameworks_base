/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.systemui.qs.ui.composable

import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.PlatformSliderDefaults
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.ElementKey
import com.android.compose.animation.scene.UserAction
import com.android.compose.animation.scene.UserActionResult
import com.android.compose.animation.scene.content.state.TransitionState
import com.android.compose.gesture.gesturesDisabled
import com.android.compose.lifecycle.DisposableEffectWithLifecycle
import com.android.compose.lifecycle.LaunchedEffectWithLifecycle
import com.android.compose.modifiers.padding
import com.android.compose.modifiers.thenIf
import com.android.compose.theme.LocalAndroidColorScheme
import com.android.internal.jank.Cuj
import com.android.internal.jank.InteractionJankMonitor
import com.android.systemui.Flags
import com.android.systemui.blur.ui.composable.blur
import com.android.systemui.brightness.ui.compose.BrightnessSliderContainer
import com.android.systemui.brightness.ui.compose.BrightnessSliderDimensions
import com.android.systemui.brightness.ui.compose.ContainerColors
import com.android.systemui.common.ui.compose.PagerDots
import com.android.systemui.compose.modifiers.sysuiResTag
import com.android.systemui.cosmic.BarAction
import com.android.systemui.cosmic.BrightnessColumn
import com.android.systemui.cosmic.CosmicBar
import com.android.systemui.cosmic.CosmicColors
import com.android.systemui.cosmic.CosmicHeader
import com.android.systemui.cosmic.CosmicLook
import com.android.systemui.cosmic.CosmicThemes
import com.android.systemui.cosmic.NowPlayingCard
import com.android.systemui.cosmic.VolumeColumn
import com.android.systemui.cosmic.cosmicGlass
import com.android.systemui.cosmic.livingLine
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.development.ui.compose.BuildNumber
import com.android.systemui.development.ui.viewmodel.BuildNumberViewModel
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.media.remedia.ui.compose.Media
import com.android.systemui.media.remedia.ui.compose.MediaPresentationStyle
import com.android.systemui.notifications.ui.composable.SnoozableHeadsUpPlaceholder
import com.android.systemui.qs.composefragment.ui.GridAnchor
import com.android.systemui.qs.flags.QsDetailedView
import com.android.systemui.qs.panels.shared.flags.QsLayoutMode
import com.android.systemui.qs.panels.shared.model.QsShadeComponent
import com.android.systemui.qs.panels.shared.model.QsShadeComponentOrdering
import com.android.systemui.qs.panels.ui.compose.EditMode
import com.android.systemui.qs.panels.ui.compose.PaginatableGridLayout
import com.android.systemui.qs.panels.ui.compose.TileDetails
import com.android.systemui.qs.panels.ui.compose.TileGrid
import com.android.systemui.qs.panels.ui.compose.toolbar.Toolbar
import com.android.systemui.qs.panels.ui.viewmodel.QsShadeComponentsViewModel
import com.android.systemui.qs.panels.ui.viewmodel.TileGridViewModel
import com.android.systemui.qs.panels.ui.viewmodel.toolbar.ToolbarViewModel
import com.android.systemui.qs.tiles.dialog.AudioDetailsViewModel
import com.android.systemui.qs.ui.composable.QuickSettingsShade.systemGestureExclusionInShade
import com.android.systemui.qs.ui.viewmodel.QuickSettingsContainerViewModel
import com.android.systemui.qs.ui.viewmodel.QuickSettingsShadeOverlayActionsViewModel
import com.android.systemui.qs.ui.viewmodel.QuickSettingsShadeOverlayContentViewModel
import com.android.systemui.res.R
import com.android.systemui.scene.shared.model.Overlays
import com.android.systemui.scene.ui.composable.Overlay
import com.android.systemui.scene.ui.composable.OverlayPanel
import com.android.systemui.scene.ui.composable.ShadeDimens
import com.android.systemui.scene.ui.composable.transitions.NotificationsFadeEnd
import com.android.systemui.shade.shared.flag.DualShadeFlag
import com.android.systemui.shade.ui.composable.ChipHighlightModel
import com.android.systemui.shade.ui.composable.OverlayShadeHeader
import com.android.systemui.shade.ui.composable.QuickSettingsOverlayHeader
import com.android.systemui.shade.ui.composable.QuickSettingsOverlayPrivacyChip
import com.android.systemui.statusbar.notification.stack.shared.model.ShadeScrimBounds
import com.android.systemui.statusbar.notification.stack.shared.model.ShadeScrimShape
import com.android.systemui.statusbar.notification.stack.ui.view.NotificationScrollView
import com.android.systemui.statusbar.notification.stack.ui.viewmodel.NotificationsPlaceholderViewModel
import com.android.systemui.volume.panel.component.volume.slider.ui.viewmodel.AudioStreamSliderViewModel
import com.android.systemui.volume.panel.component.volume.ui.composable.VolumeSlider
import com.android.systemui.volume.panel.component.volume.ui.composable.VolumeSliderDimensions
import dagger.Lazy
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@SysUISingleton
class QuickSettingsShadeOverlay
@Inject
constructor(
    private val actionsViewModelFactory: QuickSettingsShadeOverlayActionsViewModel.Factory,
    private val contentViewModelFactory: QuickSettingsShadeOverlayContentViewModel.Factory,
    private val quickSettingsContainerViewModelFactory: QuickSettingsContainerViewModel.Factory,
    private val notificationStackScrollView: Lazy<NotificationScrollView>,
    private val notificationsPlaceholderViewModelFactory: NotificationsPlaceholderViewModel.Factory,
) : Overlay {

    override val key = Overlays.QuickSettingsShade

    private val actionsViewModel: QuickSettingsShadeOverlayActionsViewModel by lazy {
        actionsViewModelFactory.create()
    }

    override val userActions: Flow<Map<UserAction, UserActionResult>> = actionsViewModel.actions

    override val alwaysCompose: Boolean = DualShadeFlag.isEnabled

    override suspend fun activate(): Nothing {
        actionsViewModel.activate()
    }

    @Composable
    override fun ContentScope.Content(modifier: Modifier) {
        val coroutineScope = rememberCoroutineScope()
        val contentViewModel =
            rememberViewModel("QuickSettingsShadeOverlayContent", key = coroutineScope) {
                contentViewModelFactory.create(coroutineScope)
            }
        val useBrightnessMirrorInOverlay = useBrightnessMirrorInOverlay()
        val quickSettingsContainerViewModel =
            rememberViewModel("QuickSettingsShadeOverlayContainer") {
                quickSettingsContainerViewModelFactory.create(
                    supportsBrightnessMirroring = useBrightnessMirrorInOverlay
                )
            }
        val hunPlaceholderViewModel =
            rememberViewModel("QuickSettingsShadeOverlayPlaceholder") {
                notificationsPlaceholderViewModelFactory.create(Overlays.QuickSettingsShade)
            }

        val showBrightnessMirror =
            quickSettingsContainerViewModel.brightnessSliderViewModel.showMirror
        val contentAlphaFromBrightnessMirror by
            animateFloatAsState(if (showBrightnessMirror) 0f else 1f)

        val targetBlurRadiusPx: Float by
            remember(layoutState) {
                derivedStateOf {
                    contentViewModel.calculateTargetBlurRadius(layoutState.transitionState)
                }
            }
        val animatedBlurRadiusPx: Float by
            animateFloatAsState(targetValue = targetBlurRadiusPx, label = "NSOverlay-blurRadius")

        // The list of notifications is cut out where this panel is. When one panel takes over from
        // the other in place, that has to wait for the list to have faded.
        val panelShape = remember { mutableStateOf<ShadeScrimShape?>(null) }
        val coversList by
            remember(layoutState) {
                derivedStateOf {
                    val state = layoutState.transitionState
                    when {
                        state !is TransitionState.Transition ||
                            !state.isTransitioningBetween(
                                Overlays.NotificationsShade,
                                Overlays.QuickSettingsShade,
                            ) -> true
                        state.toContent == Overlays.QuickSettingsShade ->
                            state.progress >= NotificationsFadeEnd
                        else -> state.progress <= 1f - NotificationsFadeEnd
                    }
                }
            }
        LaunchedEffect(coversList) {
            contentViewModel.onPanelShapeInWindowChanged(panelShape.value, coversList)
        }

        // Set the bounds to null when the QuickSettings overlay disappears.
        DisposableEffectWithLifecycle(Unit) {
            onDispose {
                panelShape.value = null
                contentViewModel.onPanelShapeInWindowChanged(null)
                contentViewModel.onShadeOverlayBoundsChanged(null)
            }
        }

        DisposableEffectWithLifecycle(contentViewModel.isDualShade) {
            // If Dual Shade got disabled while this overlay was shown, the overlay should be
            // replaced. This can happen when the device is folded.
            contentViewModel.replaceOverlayIfStale()

            onDispose {}
        }

        val shadeDimensions =
            if (Flags.unifiedShadeDimensions()) ShadeDimens.QuickSettings else null

        Box(
            modifier =
                modifier
                    .graphicsLayer { alpha = contentAlphaFromBrightnessMirror }
                    .blur("QS-Overlay") { animatedBlurRadiusPx }
                    .thenIf(showBrightnessMirror) { Modifier.gesturesDisabled() }
        ) {
            OverlayPanel(
                panelElement = QuickSettingsShade.Elements.Panel,
                alignmentOnWideScreens = Alignment.End,
                statusBarHeightPx = contentViewModel.statusBarHeightPx,
                dimensions = shadeDimensions,
                enableTransparency = contentViewModel.isTransparencyEnabled,
                addShadow = contentViewModel.addShadow,
                onScrimClicked = contentViewModel::onScrimClicked,
                onBackgroundPlaced = { bounds, topRadius, bottomRadius ->
                    contentViewModel.onShadeOverlayBoundsChanged(bounds)
                    panelShape.value =
                        ShadeScrimShape(
                            bounds = ShadeScrimBounds(bounds),
                            topRadius = topRadius.roundToInt(),
                            bottomRadius = bottomRadius.roundToInt(),
                        )
                    contentViewModel.onPanelShapeInWindowChanged(panelShape.value, coversList)
                },
                header = {
                    if (contentViewModel.showHeader) {
                        val headerViewModel = quickSettingsContainerViewModel.shadeHeaderViewModel
                        OverlayShadeHeader(
                            viewModel = headerViewModel,
                            notificationsHighlight = if (ShadeDimens.IsFullWidth) ChipHighlightModel.Transparent else headerViewModel.inactiveChipHighlight,
                            quickSettingsHighlight = if (ShadeDimens.IsFullWidth) ChipHighlightModel.Transparent else ChipHighlightModel.Strong,
                            showClock = true,
                            showDate = !ShadeDimens.IsFullWidth,
                            modifier = Modifier.element(QuickSettingsShade.Elements.StatusBar),
                        )
                    }
                },
            ) {
                val headerViewModel = quickSettingsContainerViewModel.shadeHeaderViewModel
                val isFullWidth = ShadeDimens.IsFullWidth
                // Editing needs the room, and has its own way back.
                val isPlain =
                    isFullWidth && !quickSettingsContainerViewModel.editModeViewModel.isEditing
                val editButtonViewModel =
                    rememberViewModel("QuickSettingsShadeOverlayCosmic") {
                        contentViewModel.toolbarViewModelFactory
                            .create()
                            .editModeButtonViewModelFactory
                            .create()
                    }
                Column {
                    if (isPlain) {
                        Box {
                            CosmicHeader(
                                time = headerViewModel.clockViewModel.clockTexts.clockText,
                                day = livingLine(headerViewModel),
                                onClick = headerViewModel::onClockClicked,
                            )
                            PhoneActions(
                                contentViewModel,
                                Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 12.dp),
                            )
                        }
                    }
                    QuickSettingsContainer(
                        contentViewModel = contentViewModel,
                        containerViewModel = quickSettingsContainerViewModel,
                        modifier = if (isFullWidth) Modifier.weight(1f) else Modifier,
                    )
                    if (isPlain) {
                        CosmicBar(
                            controls = true,
                            onAlerts = headerViewModel::onNotificationsChipClicked,
                            onControls = {},
                            action =
                                BarAction(
                                    R.drawable.ic_edit,
                                    R.string.accessibility_quick_settings_edit,
                                    editButtonViewModel::onButtonClick.takeIf {
                                        editButtonViewModel.isEditButtonVisible
                                    },
                                ),
                            onSettings = headerViewModel::onSettingsClicked,
                        )
                    }
                }
            }
            SnoozableHeadsUpPlaceholder(
                tag = "QSShadeOverlay",
                stackScrollView = notificationStackScrollView.get(),
                viewModel = hunPlaceholderViewModel,
            )
        }
    }
}

/** The possible states of the `ShadeBody`. */
private sealed interface ShadeBodyState {
    data object Editing : ShadeBodyState

    data object TileDetails : ShadeBodyState

    data object Default : ShadeBodyState
}

@Composable
@ReadOnlyComposable
private fun useBrightnessMirrorInOverlay(): Boolean {
    // The `config_useBrightnessMirrorInOverlay` config is true by default. If false, the Quick
    // Settings shade overlay will remain visible during brightness adjustments.
    return LocalResources.current.getBoolean(R.bool.config_useBrightnessMirrorInOverlay)
}

@Composable
private fun ContentScope.QuickSettingsContainer(
    contentViewModel: QuickSettingsShadeOverlayContentViewModel,
    containerViewModel: QuickSettingsContainerViewModel,
    modifier: Modifier = Modifier,
) {
    val isEditing = containerViewModel.editModeViewModel.isEditing
    val tileDetails =
        if (QsDetailedView.isEnabled) {
            containerViewModel.detailsViewModel.activeTileDetails
        } else {
            null
        }

    val accessibilityTitle =
        when {
            isEditing -> stringResource(R.string.accessibility_desc_quick_settings_edit)
            (QsDetailedView.isEnabled && tileDetails != null) -> tileDetails.title
            else -> stringResource(R.string.accessibility_desc_quick_settings)
        }

    val focusRequester = remember { FocusRequester() }

    LaunchedEffectWithLifecycle(focusRequester) {
        // Request focus on the content container without user interaction so that the user
        // can press the tab key once to enter the quick settings area. Without this line, the
        // user has to tab through unrelated views of the higher view hierarchy level.
        focusRequester.requestFocus()
    }

    var currentHeight by remember { mutableIntStateOf(0) }

    // Which page of tiles is open. It is still open after a look into one of its tiles, and the first is once the panel was closed.
    val tilePage = remember { mutableIntStateOf(0) }
    LaunchedEffectWithLifecycle(Unit) { tilePage.intValue = 0 }

    val currentTargetState =
        when {
            isEditing -> ShadeBodyState.Editing
            tileDetails != null -> ShadeBodyState.TileDetails
            else -> ShadeBodyState.Default
        }

    LaunchedEffectWithLifecycle(Unit) { contentViewModel.detectIsShadeTouchable() }

    val fadeInDelay =
        LocalResources.current.getInteger(
            R.integer.quick_settings_shade_overlay_content_transition_fade_in_delay
        )
    val fadeInDuration =
        LocalResources.current.getInteger(
            R.integer.quick_settings_shade_overlay_content_transition_fade_in_duration
        )
    val fadeOutDuration =
        LocalResources.current.getInteger(
            R.integer.quick_settings_shade_overlay_content_transition_fade_out_duration
        )

    val animatedTransitionState = remember { SeekableTransitionState(currentTargetState) }
    val contentTransition =
        rememberTransition(animatedTransitionState, "QuickSettingsContentTransition")
    LaunchedEffectWithLifecycle(currentTargetState) {
        animatedTransitionState.animateTo(currentTargetState)
    }

    val coroutineScope = rememberCoroutineScope()
    DisposableEffectWithLifecycle(Unit) {
        // Since the content is always composed, reset any pending animations when this content
        // becomes invisible. Otherwise, the animation may get paused and resumed when this overlay
        // becomes visible again.
        onDispose {
            coroutineScope.launch { animatedTransitionState.snapTo(ShadeBodyState.Default) }
        }
    }

    val transitionJankMonitor = remember(animatedTransitionState) { TransitionJankMonitor() }
    val view = LocalView.current
    LaunchedEffectWithLifecycle(
        view,
        contentTransition.currentState,
        contentTransition.targetState,
        contentTransition.isRunning,
    ) {
        transitionJankMonitor.track(
            view = view,
            currentState = contentTransition.currentState,
            targetState = contentTransition.targetState,
            isRunning = contentTransition.isRunning,
        )
    }

    contentTransition.AnimatedContent(
        modifier =
            modifier
                .focusRequester(focusRequester)
                .focusable()
                .onLayoutRectChanged { currentHeight = it.height }
                .semantics { paneTitle = accessibilityTitle }
                .sysuiResTag("quick_settings_container"),
        transitionSpec = {
            // A tile that is opened grows out of the panel, and shrinks back into it.
            val grows = targetState == ShadeBodyState.TileDetails
            val shrinks = initialState == ShadeBodyState.TileDetails
            (fadeIn(tween(fadeInDuration, delayMillis = fadeInDelay)) +
                scaleIn(tween(fadeInDelay + fadeInDuration), if (grows) 0.92f else 1f)) togetherWith
                (fadeOut(tween(fadeOutDuration)) +
                    scaleOut(tween(fadeOutDuration), if (shrinks) 0.94f else 1f))
        },
    ) { state ->
        when (state) {
            ShadeBodyState.Editing -> {
                val showScrollbar =
                    booleanResource(R.bool.config_enableScrollbarInDualShadeQSEditMode)
                val horizontalPadding = QuickSettingsShade.Dimensions.HorizontalPadding
                // If the scrollbar is enabled, the horizontal padding will be
                // set in the scrollable content instead of in the container so
                // that to position the scrollbar at the edge.
                EditMode(
                    viewModel = containerViewModel.editModeViewModel,
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(vertical = QuickSettingsShade.Dimensions.VerticalPadding)
                            .thenIf(!showScrollbar) {
                                Modifier.padding(horizontal = horizontalPadding)
                            },
                )
            }

            ShadeBodyState.TileDetails -> {
                BackHandler(enabled = tileDetails != null) {
                    containerViewModel.detailsViewModel.closeDetailedView()
                }
                TileDetails(
                    modifier =
                        if (ShadeDimens.IsFullWidth) {
                            Modifier.wrapContentHeight(Alignment.Top)
                                .padding(
                                    horizontal = QuickSettingsShade.Dimensions.HorizontalPadding,
                                    vertical = QuickSettingsShade.Dimensions.ShortPadding,
                                )
                                .cosmicGlass(30.dp)
                                .clip(RoundedCornerShape(30.dp))
                        } else Modifier,
                    containerViewModel.detailsViewModel,
                    initialHeight = { currentHeight },
                )
            }

            ShadeBodyState.Default -> {
                QuickSettingsLayout(
                    qsContainerViewModel = containerViewModel,
                    contentViewModel = contentViewModel,
                    toolbarViewModelFactory = contentViewModel.toolbarViewModelFactory,
                    buildNumberViewModelFactory = contentViewModel.buildNumberViewModelFactory,
                    isTransparencyEnabled = contentViewModel.isTransparencyEnabled,
                    volumeSliderViewModel = contentViewModel.volumeSliderViewModel,
                    audioDetailsViewModelFactory = contentViewModel.audioDetailsViewModelFactory,
                    tilePage = tilePage,
                    modifier = Modifier.sysuiResTag("quick_settings_panel"),
                )
            }
        }
    }
}

/** Column containing Brightness and QS tiles. */
@Composable
private fun ContentScope.QuickSettingsLayout(
    qsContainerViewModel: QuickSettingsContainerViewModel,
    contentViewModel: QuickSettingsShadeOverlayContentViewModel,
    toolbarViewModelFactory: ToolbarViewModel.Factory,
    buildNumberViewModelFactory: BuildNumberViewModel.Factory,
    isTransparencyEnabled: Boolean,
    volumeSliderViewModel: AudioStreamSliderViewModel?,
    audioDetailsViewModelFactory: AudioDetailsViewModel.Factory,
    tilePage: MutableIntState,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = QuickSettingsShade.Dimensions.HorizontalPadding),
    ) {
        val isFullWidth = ShadeDimens.IsFullWidth
        if (isFullWidth) {
            QuickSettingsOverlayPrivacyChip(qsContainerViewModel.shadeHeaderViewModel)
            VerticalSeparator(QuickSettingsShade.Dimensions.ShortPadding)
        } else {
            VerticalSeparator(QuickSettingsShade.Dimensions.VerticalPadding)
            QuickSettingsOverlayPrivacyChip(
                qsContainerViewModel.shadeHeaderViewModel,
                modifier = Modifier.padding(bottom = QuickSettingsShade.Dimensions.ShortPadding),
            )
        }

        val toolbarViewModel =
            rememberViewModel("QuickSettingsLayout") { toolbarViewModelFactory.create() }

        if (isFullWidth) {
            PhoneRow(qsContainerViewModel, volumeSliderViewModel)
        } else Toolbar(
            modifier =
                Modifier.sysuiResTag("quick_settings_toolbar")
                    .element(QuickSettingsShade.Elements.Toolbar)
                    .fillMaxWidth()
                    .requiredHeight(QuickSettingsShade.Dimensions.ToolbarHeight),
            viewModel = toolbarViewModel,
            isFullyVisible = { layoutState.isIdle(contentKey) },
        )

        VerticalSeparator(QuickSettingsShade.Dimensions.ToolbarBottomPadding)

        // Create the QsShadeComponentsViewModel only if layout mode is enabled
        val shadeComponentsViewModel =
            if (QsLayoutMode.isEnabled) {
                rememberViewModel("QuickSettingsLayout") {
                    qsContainerViewModel.shadeComponentsViewModelFactory.create(isDualShade = true)
                }
            } else {
                null
            }

        QuickSettingsLayoutContent(
            buildNumberViewModelFactory = buildNumberViewModelFactory,
            showMedia = qsContainerViewModel.showMedia && !isFullWidth,
            isBrightnessAtBottom =
                qsContainerViewModel.isBrightnessSliderVisible &&
                    qsContainerViewModel.isBrightnessSliderAtBottom,
            shadeComponentsViewModel = shadeComponentsViewModel,
            media = {
                Media(
                    viewModelFactory = qsContainerViewModel.mediaViewModelFactory,
                    presentationStyle = MediaPresentationStyle.Compact,
                    behavior = QuickSettingsContainerViewModel.mediaUiBehavior,
                    onDismissed = qsContainerViewModel::onMediaSwipeToDismiss,
                    modifier = Modifier,
                    location = Media.Location.QS,
                )
            },
            brightness = {
                if (qsContainerViewModel.isBrightnessSliderVisible && !isFullWidth) {
                    Box(
                        Modifier.systemGestureExclusionInShade(
                            enabled = { layoutState.transitionState is TransitionState.Idle }
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            BrightnessSliderContainer(
                                viewModel = qsContainerViewModel.brightnessSliderViewModel,
                                containerColors =
                                    ContainerColors(
                                        idleColor = Color.Transparent,
                                        mirrorColor =
                                            OverlayPanel.Colors.panelBackground(
                                                isTransparencyEnabled
                                            ),
                                    ),
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                dimensions =
                                    QuickSettingsShade.Dimensions.brightnessSliderDimensions,
                            )
                            if (contentViewModel.isNightLightButtonVisible) {
                                Spacer(Modifier.width(8.dp))
                                NightLightButton(viewModel = contentViewModel)
                            }
                        }
                    }
                }
            },
            sliders = {
                if (volumeSliderViewModel != null && contentViewModel.showVolumeSlider && !isFullWidth) {
                    val volumeSliderState by
                        volumeSliderViewModel.slider.collectAsStateWithLifecycle()

                    VerticalSeparator(QuickSettingsShade.Dimensions.VolumeSliderExtraPadding)
                    Box(
                        Modifier.systemGestureExclusionInShade(
                            enabled = { layoutState.transitionState is TransitionState.Idle }
                        )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VolumeSlider(
                                modifier = Modifier.weight(1f),
                                showLabel = false,
                                state = volumeSliderState,
                                onValueChange = { newValue: Float ->
                                    volumeSliderViewModel.onValueChanged(
                                        volumeSliderState,
                                        newValue,
                                    )
                                },
                                onValueChangeFinished = {
                                    volumeSliderViewModel.onValueChangeFinished()
                                },
                                onIconTapped = {
                                    volumeSliderViewModel.toggleMuted(volumeSliderState)
                                },
                                sliderColors = PlatformSliderDefaults.defaultPlatformSliderColors(),
                                hapticsViewModelFactory =
                                    volumeSliderViewModel.getSliderHapticsViewModelFactory(),
                                dimensions = QuickSettingsShade.Dimensions.VolumeSliderDimensions,
                            )
                            Spacer(Modifier.width(8.dp))
                            IconButton(
                                modifier =
                                    Modifier.size(
                                        QuickSettingsShade.Dimensions.VolumeSliderDimensions
                                            .trackHeight
                                    ),
                                colors =
                                    IconButtonDefaults.iconButtonColors(
                                        containerColor =
                                            LocalAndroidColorScheme.current.surfaceEffect1,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                    ),
                                onClick = {
                                    qsContainerViewModel.detailsViewModel
                                        .onVolumeSettingsButtonClicked(
                                            audioDetailsViewModelFactory.create()
                                        )
                                },
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_tuner),
                                    contentDescription = stringResource(R.string.volume_settings),
                                    modifier =
                                        Modifier.size(
                                            QuickSettingsShade.Dimensions.VolumeSliderDimensions
                                                .iconSize
                                        ),
                                )
                            }
                        }
                    }
                }
            },
            tiles = {
                GridAnchor()
                if (ShadeDimens.IsFullWidth) {
                    TilePages(qsContainerViewModel.tileGridViewModel, tilePage)
                } else TileGrid(
                    viewModel = qsContainerViewModel.tileGridViewModel,
                    modifier = Modifier.fillMaxWidth(),
                    enableRevealEffect = TileRevealFlag.isEnabledInDualShade,
                )
                if (ShadeDimens.IsFullWidth) {
                    VerticalSeparator(QuickSettingsShade.Dimensions.ShortPadding)
                    CosmicThemes(qsContainerViewModel.shadeHeaderViewModel::onThemeChosen)
                }
            },
        )
    }
}

/** The tiles, on as many pages as they need. What is above and below them stays where it is. */
@Composable
private fun ContentScope.TilePages(viewModel: TileGridViewModel, open: MutableIntState) {
    val grid = viewModel.gridLayout as? PaginatableGridLayout
    if (grid == null) {
        TileGrid(viewModel = viewModel, modifier = Modifier.fillMaxWidth())
        return
    }
    val gridViewModel = rememberViewModel("QuickSettingsShadeOverlay.TilePages") { grid.viewModelFactory.create() }
    val tiles = viewModel.tileViewModels
    val rows = integerResource(R.integer.quick_settings_paginated_grid_num_rows)
    val pages = remember(tiles, rows, *gridViewModel.pageKeys) { gridViewModel.splitIntoPages(tiles, rows) }
    val state = rememberPagerState(open.intValue) { pages.size }
    LaunchedEffect(state) { snapshotFlow { state.settledPage }.collect { open.intValue = it } }
    LaunchedEffect(open.intValue) {
        if (open.intValue != state.settledPage && !state.isScrollInProgress) state.scrollToPage(open.intValue)
    }

    // Tiles come in from the edge of the screen, not from that of the panel.
    val side = QuickSettingsShade.Dimensions.HorizontalPadding
    HorizontalPager(
        state = state,
        modifier = Modifier.sysuiResTag("qs_pager").padding(horizontal = { -side.roundToPx() }),
        contentPadding = PaddingValues(horizontal = side),
        pageSpacing = side,
        userScrollEnabled = isAlwaysComposedContentVisible(),
        // All of them are there, so that the panel is as tall on each.
        beyondViewportPageCount = pages.size,
        verticalAlignment = Alignment.Top,
    ) { page ->
        with(grid) {
            TileGrid(
                tiles = pages.getOrElse(page) { emptyList() },
                modifier = Modifier.fillMaxWidth(),
                listening = { true },
                enableRevealEffect = false,
            )
        }
    }
    if (pages.size > 1) {
        val ink = CosmicLook.current().ink
        Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
            PagerDots(pagerState = state, activeColor = ink, nonActiveColor = ink.copy(alpha = 0.4f), clickToCyclePages = true)
        }
    }
}

/** What concerns the phone itself, on the sky beside the clock: who uses it, who manages it, and power. */
@Composable
private fun ContentScope.PhoneActions(
    contentViewModel: QuickSettingsShadeOverlayContentViewModel,
    modifier: Modifier = Modifier,
) {
    val toolbarViewModel =
        rememberViewModel("QuickSettingsShadeOverlayPhone") {
            contentViewModel.toolbarViewModelFactory.create()
        }
    CosmicColors(onSky = true) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            if (contentViewModel.isNightLightButtonVisible) {
                NightLightButton(viewModel = contentViewModel)
            }
            Toolbar(
                modifier =
                    Modifier.sysuiResTag("quick_settings_toolbar")
                        .width(172.dp)
                        .requiredHeight(QuickSettingsShade.Dimensions.ToolbarHeight),
                viewModel = toolbarViewModel,
                isFullyVisible = { layoutState.isIdle(contentKey) },
                hasBarBelow = true,
            )
        }
    }
}

/** The two sliders, and beside them what is playing. */
@Composable
private fun PhoneRow(
    qsContainerViewModel: QuickSettingsContainerViewModel,
    volumeSliderViewModel: AudioStreamSliderViewModel?,
) {
    val gap = dimensionResource(R.dimen.qs_tile_margin_horizontal)
    Row(
        Modifier.fillMaxWidth().height(138.dp),
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        if (qsContainerViewModel.isBrightnessSliderVisible) {
            BrightnessColumn(
                qsContainerViewModel.brightnessSliderViewModel,
                Modifier.sysuiResTag("brightness_slider").weight(1f).fillMaxHeight(),
            )
        }
        if (volumeSliderViewModel != null) {
            VolumeColumn(volumeSliderViewModel, Modifier.weight(1f).fillMaxHeight())
        }
        NowPlayingCard(
            qsContainerViewModel.mediaViewModelFactory,
            Modifier.weight(2f).fillMaxHeight().cosmicGlass(26.dp),
        )
    }
}

@Composable
private fun ContentScope.QuickSettingsLayoutContent(
    buildNumberViewModelFactory: BuildNumberViewModel.Factory,
    showMedia: Boolean,
    isBrightnessAtBottom: Boolean,
    shadeComponentsViewModel: QsShadeComponentsViewModel?,
    media: @Composable ColumnScope.() -> Unit,
    brightness: @Composable ColumnScope.() -> Unit,
    sliders: @Composable ColumnScope.() -> Unit,
    tiles: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    val buildNumberViewModel =
        rememberViewModel("QuickSettingsShadeOverlay.BuildNumber") {
            buildNumberViewModelFactory.create()
        }

    if (shadeComponentsViewModel != null) {
        QuickSettingsLayoutWithAdaptiveScrolling(
            buildNumberViewModel = buildNumberViewModel,
            ordering = shadeComponentsViewModel.qsShadeComponents,
            showMedia = showMedia,
            media = media,
            sliders = {
                brightness()
                sliders()
            },
            tiles = tiles,
            modifier = modifier,
        )
    } else {
        LegacyQuickSettingsLayoutContent(
            buildNumberViewModel = buildNumberViewModel,
            showMedia = showMedia,
            isBrightnessAtBottom = isBrightnessAtBottom,
            media = media,
            brightness = brightness,
            sliders = sliders,
            tiles = tiles,
            modifier = modifier,
        )
    }
}

@Composable
private fun ContentScope.QuickSettingsLayoutWithAdaptiveScrolling(
    buildNumberViewModel: BuildNumberViewModel,
    ordering: QsShadeComponentOrdering,
    showMedia: Boolean,
    media: @Composable ColumnScope.() -> Unit,
    sliders: @Composable ColumnScope.() -> Unit,
    tiles: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    val elements = ordering.elements

    // We limit the tiles grid height if it's not the last element to avoid pushing the following
    // components out of view.
    val limitTilesGridHeight = elements.last() != QsShadeComponent.TILES_GRID

    val scrollState = rememberScrollState()

    LaunchedEffectWithLifecycle(Unit) { scrollState.scrollTo(0) }

    // Make the column scrollable if the tiles grid's height is unlimited.
    val scrollModifier =
        if (limitTilesGridHeight) {
            modifier
        } else {
            modifier.verticalScroll(scrollState, enabled = isWorthScrolling(scrollState))
        }

    val footerBarContent: @Composable ColumnScope.() -> Unit = {
        VerticalSeparator(QuickSettingsShade.Dimensions.ShortPadding)
        BuildNumber(
            viewModel = buildNumberViewModel,
            textColor = CosmicLook.current().ink,
            modifier =
                Modifier.align(Alignment.Start)
                    .padding(start = QuickSettingsShade.Dimensions.HorizontalPadding),
        )
    }

    OrderedQuickSettingsLayoutContent(
        ordering = ordering,
        showMedia = showMedia,
        media = media,
        sliders = sliders,
        tiles = {
            if (limitTilesGridHeight) {
                FadingHorizontalDivider(visible = scrollState.canScrollBackward)

                // Important: Only one vertical scroll should be applied at once.
                // We apply it to the grid when its height is limited, otherwise we
                // apply it to the quick settings container.
                Column(Modifier.weight(1f, fill = false).verticalScroll(scrollState)) { tiles() }

                FadingHorizontalDivider(visible = scrollState.canScrollForward)
            } else {
                tiles()
            }
        },
        footerBar = if (buildNumberViewModel.buildNumber != null) footerBarContent else null,
        bottomContentPadding =
            if (ShadeDimens.IsFullWidth) 0.dp else QuickSettingsShade.Dimensions.VerticalPadding,
        modifier = scrollModifier,
    )
}

@Composable
private fun ContentScope.LegacyQuickSettingsLayoutContent(
    buildNumberViewModel: BuildNumberViewModel,
    showMedia: Boolean,
    isBrightnessAtBottom: Boolean,
    media: @Composable ColumnScope.() -> Unit,
    brightness: @Composable ColumnScope.() -> Unit,
    sliders: @Composable ColumnScope.() -> Unit,
    tiles: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()

    LaunchedEffectWithLifecycle(Unit) { scrollState.scrollTo(0) }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(scrollState, enabled = isWorthScrolling(scrollState))
    ) {
        if (showMedia) {
            media()
            VerticalSeparator(QuickSettingsShade.Dimensions.VerticalPadding)
        }

        if (!isBrightnessAtBottom) {
            brightness()
        }

        sliders()

        VerticalSeparator(QuickSettingsShade.Dimensions.VerticalPadding)

        tiles()

        if (isBrightnessAtBottom) {
            VerticalSeparator(QuickSettingsShade.Dimensions.VerticalPadding)
            brightness()
        }

        if (buildNumberViewModel.buildNumber != null) {
            VerticalSeparator(QuickSettingsShade.Dimensions.ShortPadding)
            BuildNumber(
                viewModel = buildNumberViewModel,
                textColor = CosmicLook.current().ink,
                modifier =
                    Modifier.align(Alignment.Start)
                        .padding(start = QuickSettingsShade.Dimensions.HorizontalPadding),
            )
        }

        VerticalSeparator(QuickSettingsShade.Dimensions.VerticalPadding)
    }
}

/** A panel that is a sliver too tall stays still, so that the first swipe up closes it. */
@Composable
private fun isWorthScrolling(scrollState: ScrollState): Boolean {
    val sliver = with(LocalDensity.current) { 20.dp.roundToPx() }
    val isWorthIt by remember(scrollState, sliver) { derivedStateOf { scrollState.maxValue > sliver } }
    return isWorthIt || !ShadeDimens.IsFullWidth
}

@Composable
private fun FadingHorizontalDivider(visible: Boolean, modifier: Modifier = Modifier) {
    // Keep the divider composed to avoid the grid jumping up and down by 1.dp
    val alpha by animateFloatAsState(if (visible) 1f else 0f)
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(1.dp)
                .graphicsLayer { this.alpha = alpha }
                .background(
                    brush =
                        Brush.horizontalGradient(
                            colors =
                                listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    Color.Transparent,
                                )
                        )
                )
    )
}

@Composable
private fun NightLightButton(
    viewModel: QuickSettingsShadeOverlayContentViewModel,
    modifier: Modifier = Modifier,
) {
    val isNightLightActivated = viewModel.isNightLightActivated
    IconToggleButton(
        checked = isNightLightActivated,
        onCheckedChange = { viewModel.toggleNightLight() },
        modifier =
            modifier.size(QuickSettingsShade.Dimensions.brightnessSliderDimensions.trackHeight),
        colors =
            IconButtonDefaults.iconToggleButtonColors(
                containerColor = LocalAndroidColorScheme.current.surfaceEffect1,
                contentColor = MaterialTheme.colorScheme.onSurface,
                checkedContainerColor = MaterialTheme.colorScheme.primary,
                checkedContentColor = MaterialTheme.colorScheme.onPrimary,
            ),
    ) {
        Icon(
            painter = painterResource(id = R.drawable.vd_night_light),
            contentDescription = stringResource(id = R.string.quick_settings_night_display_label),
            modifier =
                Modifier.size(QuickSettingsShade.Dimensions.brightnessSliderDimensions.iconSize),
        )
    }
}

object QuickSettingsShade {
    object Elements {
        val StatusBar = ElementKey("QuickSettingsShadeOverlayStatusBar")
        val Panel = ElementKey("QuickSettingsShadeOverlayPanel")
        val Header = ElementKey("QuickSettingsShadeOverlayHeader")
        val Toolbar = ElementKey("QuickSettingsShadeOverlayToolbar")
    }

    object Dimensions {
        val brightnessSliderDimensions: BrightnessSliderDimensions
            @Composable
            @ReadOnlyComposable
            get() =
                BrightnessSliderDimensions(
                    DpSize(sliderIconSize, sliderIconSize),
                    brightnessThumbHeight,
                    brightnessThumbWidth,
                    brightnessTrackHeight,
                    brightnessVerticalPadding,
                    brightnessRoundedCorner,
                    brightnessFrameWidth,
                    brightnessFrameHeight,
                )

        val HorizontalPadding: Dp
            @Composable
            @ReadOnlyComposable
            get() =
                if (Flags.unifiedShadeDimensions()) {
                    ShadeDimens.QuickSettings.contentPaddingHorizontal
                } else {
                    dimensionResource(id = R.dimen.overlay_qs_layout_horizontal_padding)
                }

        val VerticalPadding: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_vertical_padding)

        val VolumeSliderDimensions: VolumeSliderDimensions
            @Composable
            @ReadOnlyComposable
            get() =
                VolumeSliderDimensions(
                    sliderIconSize,
                    volumeThumbHeight,
                    volumeThumbWidth,
                    volumeTrackHeight,
                    volumeVerticalPadding,
                )

        val ToolbarBottomPadding: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.toolbar_bottom_padding)

        val VolumeSliderExtraPadding: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_volume_extra_padding)

        val ToolbarHeight: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_toolbar_height)

        // This is used around the header and toolbar
        val ShortPadding = 8.dp

        private val brightnessThumbHeight: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_brightness_thumb_height)

        private val brightnessThumbWidth: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_brightness_thumb_width)

        private val brightnessTrackHeight: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_brightness_track_height)

        private val brightnessVerticalPadding: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_brightness_vertical_padding)

        private val brightnessRoundedCorner: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_brightness_rounded_corner)

        private val brightnessFrameWidth: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_brightness_frame_width)

        private val brightnessFrameHeight: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_brightness_frame_height)

        private val sliderIconSize: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_brightness_icon_size)

        private val volumeVerticalPadding: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_volume_vertical_padding)

        private val volumeThumbHeight: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_volume_thumb_height)

        private val volumeThumbWidth: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_volume_thumb_width)

        private val volumeTrackHeight: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_volume_track_height)
    }

    /**
     * Applies system gesture exclusion to a component adding [Dimensions.Padding] to left and
     * right.
     */
    @Composable
    @ReadOnlyComposable
    fun Modifier.systemGestureExclusionInShade(enabled: () -> Boolean): Modifier {
        val density = LocalDensity.current
        val padding = Dimensions.HorizontalPadding
        return thenIf(enabled()) {
            Modifier.systemGestureExclusion { layoutCoordinates ->
                val sidePadding = with(density) { padding.toPx() }
                Rect(
                    offset = Offset(x = -sidePadding, y = 0f),
                    size =
                        Size(
                            width = layoutCoordinates.size.width.toFloat() + 2 * sidePadding,
                            height = layoutCoordinates.size.height.toFloat(),
                        ),
                )
            }
        }
    }
}

/** Monitors the transition animation for jank using [InteractionJankMonitor]. */
private class TransitionJankMonitor : RememberObserver {
    private val jankMonitor = InteractionJankMonitor.getInstance()

    /** The CUJ type of the currently running transition being tracked, or null if none. */
    @Cuj.CujType private var activeCuj: Int? = null

    override fun onRemembered() {}

    override fun onAbandoned() {
        maybeCancelCurrentMonitor()
    }

    override fun onForgotten() {
        maybeCancelCurrentMonitor()
    }

    /**
     * Tracks the transition animation states to manage the lifecycle of the jank monitor.
     *
     * It dynamically starts, ends, or cancels jank monitoring based on the animation's running
     * status and changes in target state (which may map to different CUJs).
     *
     * @param view The Android [View] required to initialize the jank monitor.
     * @param currentState The starting state of the current animation step.
     * @param targetState The target state of the animation transition.
     * @param isRunning True if the transition is currently animating.
     */
    fun track(
        view: View,
        currentState: ShadeBodyState,
        targetState: ShadeBodyState,
        isRunning: Boolean,
    ) {
        val cuj = calculateCujIfAny(currentState, targetState)

        if (isRunning) {
            // If the target state changes with a running transition, cancel the active jank
            // monitor session to start tracking the new target state transition instead.
            if (cuj != activeCuj) {
                maybeCancelCurrentMonitor()
            }

            if (cuj != null && activeCuj == null) {
                activeCuj = cuj
                jankMonitor.begin(view, cuj)
            }
        } else if (activeCuj != null) {
            jankMonitor.end(activeCuj!!)
            activeCuj = null
        }
    }

    /**
     * Cancels the active jank monitor session if one is currently being observed, and resets the
     * tracked active CUJ state.
     */
    private fun maybeCancelCurrentMonitor() {
        activeCuj?.let { cuj ->
            jankMonitor.cancel(cuj)
            activeCuj = null
        }
    }

    @Cuj.CujType
    private fun calculateCujIfAny(from: ShadeBodyState, to: ShadeBodyState): Int? {
        return when {
            from == ShadeBodyState.Default && to == ShadeBodyState.Editing -> {
                Cuj.CUJ_QS_SHADE_OVERLAY_FROM_DEFAULT_TO_EDIT
            }
            from == ShadeBodyState.Editing && to == ShadeBodyState.Default -> {
                Cuj.CUJ_QS_SHADE_OVERLAY_FROM_EDIT_TO_DEFAULT
            }
            from == ShadeBodyState.Default && to == ShadeBodyState.TileDetails -> {
                Cuj.CUJ_QS_SHADE_OVERLAY_FROM_DEFAULT_TO_TILE_DETAILS
            }
            from == ShadeBodyState.TileDetails && to == ShadeBodyState.Default -> {
                Cuj.CUJ_QS_SHADE_OVERLAY_FROM_TILE_DETAILS_TO_DEFAULT
            }
            else -> null
        }
    }
}
