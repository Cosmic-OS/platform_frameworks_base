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

package com.android.server.am;

import android.annotation.NonNull;
import android.annotation.Nullable;
import android.annotation.UserIdInt;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RuntimeShader;
import android.graphics.drawable.Drawable;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * What is behind the picture of a user while the phone changes to them: dark space with gas in the colour of their theme,
 * and the light around a black hole in whose middle the picture stands. It doesn't move, as the phone has enough to do.
 */
class UserSwitchingSky extends Drawable {
    private static final String SEED = "android.theme.customization.system_palette";
    private static final int DARK = 0xFF05060B;

    private static final String SKY = """
            uniform float2 uC;
            uniform float uR;
            uniform float uX;
            uniform float3 uA;
            float rand(float2 p) {
              p = fract(p * float2(123.34, 345.45));
              p += dot(p, p + 34.345);
              return fract(p.x * p.y);
            }
            float noise(float2 p) {
              float2 i = floor(p);
              float2 f = fract(p);
              f = f * f * (3.0 - 2.0 * f);
              return mix(mix(rand(i), rand(i + float2(1.0, 0.0)), f.x),
                  mix(rand(i + float2(0.0, 1.0)), rand(i + float2(1.0, 1.0)), f.x), f.y);
            }
            float gas(float2 p) {
              float sum = 0.0;
              float share = 0.5;
              for (int i = 0; i < 5; i++) {
                sum += noise(p) * share;
                p = float2(p.x * 1.6 - p.y * 1.2, p.x * 1.2 + p.y * 1.6) + 7.1;
                share *= 0.5;
              }
              return sum;
            }
            half4 main(float2 q) {
              float2 p = q / uX;
              float2 v = (q - uC) / uR;
              float far = length(v);
              float2 at = p / 210.0;
              float bend = gas(at + 3.0);
              float cloud = smoothstep(0.42, 0.86, gas(at + bend * 1.3));
              float3 c = float3(0.018, 0.022, 0.042) + uA * cloud * 0.34;
              c += mix(uA, float3(1.0), 0.35) * pow(cloud, 3.0) * 0.12;
              float2 cell = floor(p / 17.0);
              float2 spot = (float2(rand(cell), rand(cell + 19.0)) * 0.8 + 0.1) * 17.0;
              float star = rand(cell + 51.0);
              float dot1 = length(p - cell * 17.0 - spot);
              c += step(0.86, star) * (1.0 - smoothstep(0.25, 0.4 + star * 0.8, dot1)) * (0.25 + 0.75 * rand(cell + 7.0));
              float2 t = float2(v.x * 0.9863 - v.y * 0.1650, v.x * 0.1650 + v.y * 0.9863);
              float disc = exp(-abs(t.y) * 15.0) * smoothstep(1.0, 1.25, far) * exp(-max(abs(t.x) - 1.0, 0.0) * 2.1);
              float halo = smoothstep(0.98, 1.06, far) * exp(-max(far - 1.0, 0.0) * 4.2);
              float3 hot = mix(uA, float3(1.0), 0.45);
              c = mix(c, float3(0.0), 0.75 * exp(-max(far - 1.0, 0.0) * 5.0));
              c += uA * halo * 0.62 + hot * disc * 0.95;
              c += (rand(q) - 0.5) / 160.0;
              return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
            }
            """;

    private final ViewGroup mRoot;
    private final View mPicture;
    private final int mAccent;
    private final Paint mPaint = new Paint();
    private final Rect mPlace = new Rect();
    @Nullable
    private RuntimeShader mSky;

    UserSwitchingSky(View root, View picture, int accent) {
        mRoot = (ViewGroup) root;
        mPicture = picture;
        mAccent = accent;
    }

    /** The accent of the theme that a user wears, or else the phone's own. */
    static int accentOf(Context context, @UserIdInt int userId) {
        final String saved = Settings.Secure.getStringForUser(context.getContentResolver(),
                Settings.Secure.THEME_CUSTOMIZATION_OVERLAY_PACKAGES, userId);
        if (!TextUtils.isEmpty(saved)) {
            try {
                final String seed = new JSONObject(saved).optString(SEED);
                if (!seed.isEmpty()) {
                    return Color.parseColor(seed.startsWith("#") ? seed : "#" + seed) | 0xFF000000;
                }
            } catch (JSONException | IllegalArgumentException e) {
                // Not a colour. The phone's own will do.
            }
        }
        return context.getColor(android.R.color.system_accent1_300);
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        canvas.drawColor(DARK);
        if (!canvas.isHardwareAccelerated() || mPicture.getWidth() == 0) {
            return;
        }
        if (mSky == null) {
            mSky = new RuntimeShader(SKY);
        }
        mPlace.set(0, 0, mPicture.getWidth(), mPicture.getHeight());
        mRoot.offsetDescendantRectToMyCoords(mPicture, mPlace);
        final float density = mRoot.getResources().getDisplayMetrics().density;
        mSky.setFloatUniform("uC", mPlace.exactCenterX(), mPlace.exactCenterY());
        mSky.setFloatUniform("uR", Math.min(mPlace.width(), mPlace.height()) / 2f);
        mSky.setFloatUniform("uX", density);
        mSky.setFloatUniform("uA", Color.red(mAccent) / 255f, Color.green(mAccent) / 255f,
                Color.blue(mAccent) / 255f);
        mPaint.setShader(mSky);
        canvas.drawRect(getBounds(), mPaint);
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }
}
