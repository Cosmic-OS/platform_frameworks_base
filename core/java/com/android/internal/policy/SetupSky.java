/*
 * Copyright (C) 2027 Cosmic-OS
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

package com.android.internal.policy;

import android.annotation.NonNull;
import android.app.Activity;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.android.internal.R;
import com.android.internal.graphics.drawable.GlassDialogDrawable;

import java.util.Set;

/**
 * While the phone is set up, our wizard keeps its sky as the wallpaper. This lets it through the pages that other apps add to
 * the setup, and makes their cards glass, so that they look like the wizard's own. Nothing is changed once the setup is over.
 */
public final class SetupSky implements ViewTreeObserver.OnPreDrawListener {
    private static final String WIZARD = "com.cosmic.setupwizard";
    private static final Set<String> GUESTS = Set.of(
            "com.google.android.setupwizard",
            "com.google.android.gms",
            "com.google.android.apps.restore",
            "com.android.vending");

    /** In dp. What is flatter is a line. */
    private static final int LOWEST = 24;

    /** The button to go back, as the library for setup pages names it. */
    private static final String BACK = "sud_floating_back_button";

    /** What paints a band behind the clock of the status bar, all by itself. */
    private static final String BAND = "suc_layout_status";

    /** How much of a web page covers the sky. */
    private static final float WEB = 0.86f;

    private final View mDecor;
    private final int mLowest;
    private final ColorStateList mAccent;
    private final int mPane;

    private SetupSky(@NonNull View decor) {
        mDecor = decor;
        final Resources resources = decor.getResources();
        mLowest = Math.round(LOWEST * resources.getDisplayMetrics().density);
        final boolean isDark = resources.getConfiguration().isNightModeActive();
        mAccent = ColorStateList.valueOf(decor.getContext().getColor(
                isDark ? android.R.color.system_primary_dark
                        : android.R.color.system_primary_light));
        mPane = decor.getContext().getColor(
                isDark ? android.R.color.system_surface_container_dark
                        : android.R.color.system_surface_container_light);
    }

    /** To be called when the activity has made its page. */
    public static void letThrough(@NonNull Activity activity) {
        if (!GUESTS.contains(activity.getPackageName())) {
            return;
        }
        final Window window = activity.getWindow();
        final TypedArray style = window.getWindowStyle();
        if (window.isFloating()
                || style.getBoolean(R.styleable.Window_windowIsTranslucent, false)
                || style.getBoolean(R.styleable.Window_windowNoDisplay, false)
                || !isSkyUp(activity)) {
            return;
        }
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
        final View decor = window.getDecorView();
        decor.getViewTreeObserver().addOnPreDrawListener(new SetupSky(decor));
    }

    private static boolean isSkyUp(Activity activity) {
        if (Settings.Secure.getInt(activity.getContentResolver(),
                Settings.Secure.USER_SETUP_COMPLETE, 0) != 0) {
            return false;
        }
        final WallpaperInfo wallpaper = WallpaperManager.getInstance(activity).getWallpaperInfo();
        return wallpaper != null && WIZARD.equals(wallpaper.getPackageName());
    }

    @Override
    public boolean onPreDraw() {
        dress(mDecor);
        return true;
    }

    private void dress(View view) {
        if (view.getVisibility() != View.VISIBLE) {
            return;
        }
        if (view instanceof WebView) {
            // What a web page looks like is its own affair, but the sky is still behind it.
            if (view.getAlpha() == 1f) {
                view.setAlpha(WEB);
                // It is black until the page has come.
                view.setBackgroundColor(Color.TRANSPARENT);
            }
            return;
        }
        if (view instanceof ProgressBar) {
            final ProgressBar bar = (ProgressBar) view;
            if (bar.getIndeterminateTintList() != mAccent) {
                bar.setIndeterminateTintList(mAccent);
            }
            if (bar.getProgressTintList() != mAccent) {
                bar.setProgressTintList(mAccent);
            }
            return;
        }
        if (isBack(view)) {
            makeDrop(view);
            return;
        }
        final Drawable background = view.getBackground();
        if (background != null && isShade(view)) {
            view.setBackground(null);
        } else if (background != null && view.getHeight() >= mLowest) {
            final int width = mDecor.getWidth();
            if (background instanceof ColorDrawable) {
                if (view.getWidth() >= width * 0.7f && background.getAlpha() != 0) {
                    view.setBackground(null);
                }
            } else if (view.getWidth() >= width * 0.7f && !(view instanceof TextView)) {
                if (background instanceof LayerDrawable) {
                    final LayerDrawable layers = (LayerDrawable) background;
                    final Drawable lowest =
                            layers.getNumberOfLayers() > 0 ? layers.getDrawable(0) : null;
                    if (isCard(lowest)) {
                        layers.setDrawable(0, glass((GradientDrawable) lowest));
                    } else if (lowest instanceof ColorDrawable && lowest.getAlpha() != 0) {
                        // The strip behind the name of a group.
                        layers.setDrawable(0, new ColorDrawable(Color.TRANSPARENT));
                    }
                } else if (isCard(background)) {
                    view.setBackground(glass((GradientDrawable) background));
                }
            }
        }
        if (view instanceof ViewGroup) {
            final ViewGroup group = (ViewGroup) view;
            if (!group.willNotDraw() && isCalled(group, BAND)) {
                group.setWillNotDraw(true);
            }
            for (int i = 0; i < group.getChildCount(); i++) {
                dress(group.getChildAt(i));
            }
        }
    }

    /** What keeps the clock of the status bar apart from a page that scrolls below it. */
    private boolean isShade(View view) {
        return view.getClass() == View.class && view.getTop() == 0
                && view.getWidth() >= mDecor.getWidth() && view.getHeight() < mLowest * 3;
    }

    private static boolean isBack(View view) {
        return view instanceof Button && view.getWidth() != 0
                && view.getWidth() == view.getHeight() && isCalled(view, BACK);
    }

    private static boolean isCalled(View view, String name) {
        if (view.getId() == View.NO_ID) {
            return false;
        }
        try {
            return name.equals(view.getResources().getResourceEntryName(view.getId()));
        } catch (Resources.NotFoundException e) {
            return false;
        }
    }

    /** A drop of glass, as the wizard has it. */
    private void makeDrop(View button) {
        if (button.getBackground() instanceof RippleDrawable
                && ((RippleDrawable) button.getBackground()).getDrawable(0)
                        instanceof GlassDialogDrawable) {
            return;
        }
        final GlassDialogDrawable glass = new GlassDialogDrawable();
        glass.setColor(mPane);
        glass.setCornerRadius(button.getWidth() / 2f);
        button.setBackground(new RippleDrawable(mAccent.withAlpha(0x33), glass, null));
        button.setBackgroundTintList(null);
    }

    private static boolean isCard(Drawable drawable) {
        if (!(drawable instanceof GradientDrawable) || drawable instanceof GlassDialogDrawable) {
            return false;
        }
        final ColorStateList color = ((GradientDrawable) drawable).getColor();
        return color != null && Color.alpha(color.getDefaultColor()) != 0;
    }

    private static Drawable glass(GradientDrawable card) {
        final GlassDialogDrawable glass = new GlassDialogDrawable();
        glass.setColor(card.getColor());
        final float[] radii = card.getCornerRadii();
        if (radii != null) {
            glass.setCornerRadii(radii);
        } else {
            glass.setCornerRadius(card.getCornerRadius());
        }
        return glass;
    }
}
