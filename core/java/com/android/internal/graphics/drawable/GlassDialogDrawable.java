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

package com.android.internal.graphics.drawable;

import android.annotation.NonNull;
import android.annotation.Nullable;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RuntimeShader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.CrossWindowBlurListeners;
import android.view.View;
import android.view.ViewRootImpl;

/**
 * The background of a dialog: a pane of glass in the shape's own colour that frosts what is behind the window. Where the
 * phone can't frost it, it is the plain shape. A colour or corners that the shape doesn't name are those of the theme's
 * dialogs.
 */
public class GlassDialogDrawable extends GradientDrawable {
    /** In dp. */
    private static final float BLUR = 28f;
    /** There is text all over a dialog, so not much shows through. Pale glass needs more colour than dark glass. */
    private static final float DARK_FILL = 0.62f;
    private static final float PALE_FILL = 0.72f;
    /** What is small, as the menu of selected text, has little on it and is clearer, and catches more light on its edge. */
    private static final float SMALL_BLUR = 9f;
    private static final float SMALL_FILL = 0.56f;
    private static final float SMALL_LIGHT = 1.35f;
    /** In dp: up to this low a pane is small, and from this on it is a dialog. */
    private static final float SMALL = 64f;
    private static final float LARGE = 150f;
    /** What a shape takes from the theme if it doesn't say. In the order of their numbers. */
    private static final int[] ATTRS = {android.R.attr.colorBackground, android.R.attr.dialogCornerRadius};
    /** Where the light comes from: above, and a little from the left. */
    private static final float LIGHT_X = -0.26f;
    private static final float LIGHT_Y = -0.966f;

    /** The light on the edge of the pane. */
    private static final String LIGHT = """
            uniform float4 uR;
            uniform float uC;
            uniform float uX;
            uniform float2 uL;
            uniform float uA;
            half4 main(float2 q) {
              float2 h = uR.zw * 0.5;
              float2 c = q - uR.xy - h;
              float2 side = float2(c.x < 0.0 ? -1.0 : 1.0, c.y < 0.0 ? -1.0 : 1.0);
              float2 k = abs(c) - h + uC;
              float d;
              float2 g;
              if (k.x > 0.0 && k.y > 0.0) {
                d = length(k) - uC;
                g = side * k / max(length(k), 0.001);
              } else {
                d = max(k.x, k.y) - uC;
                g = side * (k.x > k.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
              }
              float within = 1.0 - smoothstep(-0.75, 0.75, d);
              float deep = max(-d, 0.0) / uX;
              float li = dot(g, uL);
              float lobe = li > 0.0 ? li : -0.7 * li;
              float hair = 1.0 - smoothstep(0.35, 1.25, deep);
              float sheen = 1.0 - smoothstep(0.0, 8.0, deep);
              float a = hair * (0.12 + 0.58 * lobe * lobe) + sheen * sheen * (0.03 + 0.17 * lobe);
              a += 0.05 * (1.0 - smoothstep(0.0, 0.9, (q.y - uR.y) / uR.w));
              return half4(half(clamp(a, 0.0, 1.0) * within * uA));
            }
            """;

    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLightPaint = new Paint();
    private RuntimeShader mLight;
    private BackgroundBlurDrawable mFrost;
    private ViewRootImpl mFrostOwner;
    /** Whether the theme had its say. Drawables are made without one, and get it afterwards. */
    private boolean mThemed;
    /** What Android keeps to make more of these. It may hold on to it before the theme is known, so it is kept up to date. */
    private Same mSame = new Same();

    @Override
    public void draw(@NonNull Canvas canvas) {
        final Rect box = getBounds();
        final ColorStateList color = getColor();
        final View view = findView();
        final ViewRootImpl root = view != null ? view.getViewRootImpl() : null;
        if (root == null || color == null || box.isEmpty() || !canvas.isHardwareAccelerated()
                || !CrossWindowBlurListeners.getInstance().isCrossWindowBlurEnabled()) {
            super.draw(canvas);
            return;
        }
        // The frost belongs to one window.
        if (root != mFrostOwner) {
            mFrostOwner = root;
            mFrost = root.createBackgroundBlurDrawable();
        }
        final float density = view.getResources().getDisplayMetrics().density;
        final float low = Math.min(box.width(), box.height()) / density;
        final float small = 1f - Math.clamp((low - SMALL) / (LARGE - SMALL), 0f, 1f);
        final float[] radii = getCornerRadii();
        final float corner = Math.min(radii != null ? radii[0] : getCornerRadius(),
                Math.min(box.width(), box.height()) / 2f);
        mFrost.setCornerRadius(corner);
        mFrost.setBlurRadius(Math.round((BLUR + (SMALL_BLUR - BLUR) * small) * density));
        mFrost.setBounds(box);
        mFrost.setAlpha(getAlpha());
        mFrost.draw(canvas);

        final int solid = color.getDefaultColor();
        final float much = Color.luminance(solid) > 0.5f ? PALE_FILL : DARK_FILL;
        final float fill = much + (SMALL_FILL - much) * small;
        mFill.setColor(solid);
        mFill.setAlpha(Math.round(fill * getAlpha()));
        canvas.drawRoundRect(box.left, box.top, box.right, box.bottom, corner, corner, mFill);

        if (mLight == null) {
            mLight = new RuntimeShader(LIGHT);
        }
        mLight.setFloatUniform("uR", box.left, box.top, box.width(), box.height());
        mLight.setFloatUniform("uC", corner);
        mLight.setFloatUniform("uX", density);
        mLight.setFloatUniform("uL", LIGHT_X, LIGHT_Y);
        mLight.setFloatUniform("uA", getAlpha() / 255f * (1f + (SMALL_LIGHT - 1f) * small));
        mLightPaint.setShader(mLight);
        canvas.drawRect(box, mLightPaint);
    }

    /** A shadow would be seen through the glass. */
    @Override
    public void getOutline(@NonNull Outline outline) {
        super.getOutline(outline);
        outline.setAlpha(0f);
    }

    @Override
    public boolean canApplyTheme() {
        return !mThemed || super.canApplyTheme();
    }

    @Override
    public void applyTheme(@NonNull Resources.Theme theme) {
        // A copy has its corners in pixels already, and the shape would scale them for the screen once more.
        final float[] radii = getCornerRadii();
        final float radius = getCornerRadius();
        super.applyTheme(theme);
        if (radii != null) {
            setCornerRadii(radii);
        } else if (radius != 0) {
            setCornerRadius(radius);
        }
        mThemed = true;
        final TypedArray a = theme.obtainStyledAttributes(ATTRS);
        if (getColor() == null) {
            setColor(a.getColorStateList(0));
        }
        if (getCornerRadii() == null && getCornerRadius() == 0) {
            setCornerRadius(a.getDimension(1, 0));
        }
        setChangingConfigurations(getChangingConfigurations() | a.getChangingConfigurations());
        a.recycle();
        mSame.keep(this);
    }

    @NonNull
    @Override
    public Drawable mutate() {
        super.mutate();
        mSame = new Same();
        return this;
    }

    /** The shape's own state would make plain shapes. */
    @Override
    public ConstantState getConstantState() {
        mSame.keep(this);
        return mSame;
    }

    @Nullable
    private View findView() {
        Drawable.Callback from = getCallback();
        while (from instanceof Drawable) {
            from = ((Drawable) from).getCallback();
        }
        return from instanceof View ? (View) from : null;
    }

    private static final class Same extends ConstantState {
        private ColorStateList mColor;
        private float[] mRadii;
        private float mRadius;
        private int mChanging;
        private boolean mIsThemed;

        void keep(GlassDialogDrawable from) {
            mColor = from.getColor();
            mRadii = from.getCornerRadii();
            mRadius = from.getCornerRadius();
            mChanging = from.getChangingConfigurations();
            mIsThemed = from.mThemed;
        }

        @NonNull
        @Override
        public Drawable newDrawable() {
            final GlassDialogDrawable made = new GlassDialogDrawable();
            if (mColor != null) {
                made.setColor(mColor);
            }
            if (mRadii != null) {
                made.setCornerRadii(mRadii);
            } else {
                made.setCornerRadius(mRadius);
            }
            made.setChangingConfigurations(mChanging);
            made.mThemed = mIsThemed;
            return made;
        }

        @NonNull
        @Override
        public Drawable newDrawable(@Nullable Resources res) {
            return newDrawable();
        }

        @Override
        public boolean canApplyTheme() {
            return !mIsThemed;
        }

        @Override
        public int getChangingConfigurations() {
            return mChanging;
        }
    }
}
