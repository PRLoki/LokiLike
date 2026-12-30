/*
 * Copyright (C) 2026 PRLoki
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>
 */

package com.stario.launcher.ui.common;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.AttrRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.stario.launcher.themes.ThemedActivity;

/**
 * Soft spots of light in the theme colors that slowly drift over
 * a plain background. The whole picture fades out towards the bottom.
 */
public class GradientView extends View {
    private static final double FULL_TURN = 2 * Math.PI;

    private final Runnable nextFrame = new Runnable() {
        @Override
        public void run() {
            invalidate();
            postOnAnimation(this);
        }
    };

    private final Paint fadePaint = new Paint();
    private final Spot[] spots;
    private final int backgroundColor;

    private boolean running;

    public GradientView(@NonNull Context context) {
        this(context, null);
    }

    public GradientView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GradientView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        if (!(context instanceof ThemedActivity)) {
            throw new IllegalArgumentException("GradientView must be in a ThemedActivity.");
        }

        ThemedActivity activity = (ThemedActivity) context;
        int primary = getColor(activity, com.google.android.material.R.attr.colorPrimaryContainer);
        int secondary = getColor(activity, com.google.android.material.R.attr.colorSecondaryContainer);
        int surface = getColor(activity, com.google.android.material.R.attr.colorSurfaceContainerHigh);

        backgroundColor = getColor(activity, com.google.android.material.R.attr.colorSurfaceContainer);
        // The durations have no common divisor worth mentioning,
        // so the picture practically never repeats itself
        spots = new Spot[]{
                new Spot(secondary, 0.25f, 0.70f, 0.75f, 23_000, 31_000),
                new Spot(primary, 0.80f, 0.25f, 0.70f, 29_000, 19_000),
                new Spot(surface, 0.55f, 0.55f, 0.45f, 17_000, 37_000),
                new Spot(primary, 0.15f, 0.10f, 0.50f, 41_000, 27_000)
        };

        fadePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }

    private static int getColor(ThemedActivity activity, @AttrRes int attribute) {
        return activity.getAttributeData(attribute);
    }

    @Override
    public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);

        setRunning(isVisible);
    }

    @Override
    protected void onDetachedFromWindow() {
        setRunning(false);

        super.onDetachedFromWindow();
    }

    private void setRunning(boolean run) {
        if (running == run) {
            return;
        }

        running = run;

        if (run) {
            postOnAnimation(nextFrame);
        } else {
            removeCallbacks(nextFrame);
        }
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);

        fadePaint.setShader(new LinearGradient(0, 0, 0, Math.max(1, height),
                Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        int width = getWidth();
        int height = getHeight();

        if (width == 0 || height == 0) {
            return;
        }

        long time = SystemClock.uptimeMillis();
        int layer = canvas.saveLayer(0, 0, width, height, null);

        canvas.drawColor(backgroundColor);
        for (Spot spot : spots) {
            spot.draw(canvas, width, height, time);
        }
        canvas.drawRect(0, 0, width, height, fadePaint);

        canvas.restoreToCount(layer);
    }

    /**
     * A round spot that is strongest in its center. All positions and
     * sizes are fractions of the size of the view.
     */
    private static class Spot {
        private static final float DRIFT = 0.25f;

        private final Paint paint = new Paint(Paint.DITHER_FLAG);
        private final Matrix matrix = new Matrix();
        private final RadialGradient shader;
        private final float centerX;
        private final float centerY;
        private final float radius;
        private final long durationX;
        private final long durationY;

        private Spot(int color, float centerX, float centerY,
                     float radius, long durationX, long durationY) {
            this.centerX = centerX;
            this.centerY = centerY;
            this.radius = radius;
            this.durationX = durationX;
            this.durationY = durationY;

            // Drawn with a radius of 1 and stretched to the right size by the matrix
            this.shader = new RadialGradient(0, 0, 1,
                    new int[]{color, ColorUtils.setAlphaComponent(color, 128),
                            ColorUtils.setAlphaComponent(color, 0)},
                    new float[]{0, 0.5f, 1}, Shader.TileMode.CLAMP);
            paint.setShader(shader);
        }

        private void draw(Canvas canvas, int width, int height, long time) {
            float x = centerX + DRIFT * (float) Math.sin(getAngle(time, durationX));
            float y = centerY + DRIFT * (float) Math.cos(getAngle(time, durationY));

            matrix.setScale(radius * width, radius * height);
            matrix.postTranslate(x * width, y * height);
            shader.setLocalMatrix(matrix);

            canvas.drawRect(0, 0, width, height, paint);
        }

        private static double getAngle(long time, long duration) {
            return FULL_TURN * (time % duration) / duration;
        }
    }
}
