/*
 * Copyright (C) 2025 Răzvan Albu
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

package com.stario.launcher.ui.icons;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.os.UserHandle;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.stario.launcher.R;
import com.stario.launcher.activities.settings.dialogs.icons.IconsDialog;
import com.stario.launcher.apps.LauncherApplication;
import com.stario.launcher.apps.ProfileManager;
import com.stario.launcher.preferences.Entry;
import com.stario.launcher.ui.Measurements;
import com.stario.launcher.utils.Utils;
import com.stario.launcher.utils.objects.ObjectDelegate;

import java.io.Serializable;

public class AdaptiveIconView extends View {
    public static final String CORNER_RADIUS_ENTRY = "com.stario.CORNER_RADIUS";
    public static final float DEFAULT_CORNER_RADIUS = 1f;
    private static final double MIN_SQUIRCLE_EXPONENT = 2;
    private static final double MAX_SQUIRCLE_EXPONENT = 5.2;
    public static final float MAX_SCALE = 1.12f;

    private static final int MAX_SHADOW_SIZE = 5;
    private static final float BADGE_SIZE = 0.4f;

    private ObjectDelegate<PathCornerTreatmentAlgorithm> pathAlgorithm;
    private ProfileStateBinding profileStateBinding;
    /// @noinspection deprecation
    private LocalBroadcastManager localBroadcastManager;
    private ColorMatrixColorFilter grayscaleFilter;
    private BroadcastReceiver squircleReceiver;
    private BroadcastReceiver radiusReceiver;
    private ObjectDelegate<Drawable> icon;
    private SharedPreferences preferences;
    private ObjectDelegate<Float> radius;
    private boolean applyBadge;
    private Drawable badge;
    private boolean sizeRestricted;
    private boolean looseClipping;
    private Paint shadowPaint;
    private Boolean grayscale;
    private boolean paused;
    private Path path;

    public AdaptiveIconView(Context context) {
        super(context);

        init(context, null);
    }

    public AdaptiveIconView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);

        init(context, attrs);
    }

    public AdaptiveIconView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        init(context, attrs);
    }

    private void init(Context context, @Nullable AttributeSet attrs) {
        this.preferences = context.getApplicationContext()
                .getSharedPreferences(Entry.ICONS.toString(), Context.MODE_PRIVATE);
        //noinspection deprecation
        this.localBroadcastManager = LocalBroadcastManager.getInstance(context);
        this.radiusReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                radius.setValue(intent.getFloatExtra(IconsDialog.EXTRA_CORNER_RADIUS, 1f));
            }
        };
        this.squircleReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                Serializable serializable = intent.getSerializableExtra(IconsDialog.EXTRA_PATH_ALGORITHM);

                if (serializable instanceof PathCornerTreatmentAlgorithm) {
                    pathAlgorithm.setValue((PathCornerTreatmentAlgorithm) serializable);
                } else {
                    pathAlgorithm.setValue(PathCornerTreatmentAlgorithm.REGULAR);
                }
            }
        };

        if (attrs != null) {
            TypedArray attributes = context.getApplicationContext()
                    .obtainStyledAttributes(attrs, R.styleable.AdaptiveIconView);

            sizeRestricted = attributes.getBoolean(R.styleable.AdaptiveIconView_sizeRestricted, true);
            looseClipping = attributes.getBoolean(R.styleable.AdaptiveIconView_looseClipping, true);

            attributes.recycle();
        } else {
            sizeRestricted = true;
            looseClipping = true;
        }

        this.path = new Path();
        this.icon = new ObjectDelegate<>((o) -> invalidate());
        this.pathAlgorithm = new ObjectDelegate<>(
                PathCornerTreatmentAlgorithm.fromIdentifier(
                        preferences.getInt(PathCornerTreatmentAlgorithm.PATH_ALGORITHM_ENTRY,
                                PathCornerTreatmentAlgorithm.DEFAULT_PATH_ALGORITHM_ENTRY)
                ), (o) -> requestLayout()
        );
        this.radius = new ObjectDelegate<>(
                preferences.getFloat(CORNER_RADIUS_ENTRY,
                        DEFAULT_CORNER_RADIUS), (o) -> requestLayout());
        this.badge = ResourcesCompat.getDrawable(context.getResources(),
                R.drawable.ic_alternate_badge, context.getTheme());

        ColorMatrix matrix = new ColorMatrix();
        matrix.setSaturation(0);
        this.grayscaleFilter = new ColorMatrixColorFilter(matrix);
        this.profileStateBinding = null;
        this.paused = false;

        this.shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadowPaint.setColor(Color.TRANSPARENT);

        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();

        localBroadcastManager.registerReceiver(radiusReceiver,
                new IntentFilter(IconsDialog.INTENT_CHANGE_CORNER_RADIUS));
        localBroadcastManager.registerReceiver(squircleReceiver,
                new IntentFilter(IconsDialog.INTENT_CHANGE_PATH_ALGORITHM));

        if (profileStateBinding != null) {
            paused = profileStateBinding.isPaused(getContext());
            applyBadge = profileStateBinding.shouldApplyManagedBadge();

            localBroadcastManager.registerReceiver(profileStateBinding.receiver,
                    profileStateBinding.filter);
        }

        PathCornerTreatmentAlgorithm currentPathCornerTreatmentAlgorithm = PathCornerTreatmentAlgorithm
                .fromIdentifier(preferences.getInt(PathCornerTreatmentAlgorithm.PATH_ALGORITHM_ENTRY,
                        PathCornerTreatmentAlgorithm.DEFAULT_PATH_ALGORITHM_ENTRY));
        if (!pathAlgorithm.getValue().equals(currentPathCornerTreatmentAlgorithm)) {
            this.pathAlgorithm.setValue(currentPathCornerTreatmentAlgorithm);
        }

        Float currentRadius = preferences.getFloat(CORNER_RADIUS_ENTRY, DEFAULT_CORNER_RADIUS);
        if (!radius.getValue().equals(currentRadius)) {
            this.radius.setValue(currentRadius);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();

        localBroadcastManager.unregisterReceiver(radiusReceiver);
        localBroadcastManager.unregisterReceiver(squircleReceiver);

        if (profileStateBinding != null) {
            localBroadcastManager.unregisterReceiver(profileStateBinding.receiver);
        }
    }

    public static int getMaxIconSize() {
        return Measurements.dpToPx(60);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int maxIconSize = getMaxIconSize();
        int measuredWidth = MeasureSpec.getSize(widthMeasureSpec);
        int measuredHeight = MeasureSpec.getSize(heightMeasureSpec);

        if (measuredHeight > 0 && measuredWidth > 0) {
            if (measuredWidth != measuredHeight ||
                    (sizeRestricted && measuredHeight > maxIconSize)) {
                int size = Math.min(measuredWidth, measuredHeight);

                if (sizeRestricted) {
                    size = Math.min(maxIconSize, size);
                }

                widthMeasureSpec = heightMeasureSpec =
                        MeasureSpec.makeMeasureSpec(size, MeasureSpec.getMode(widthMeasureSpec));
                measuredWidth = size;
            }

            //noinspection SuspiciousNameCombination
            setClipBounds(new Rect(0, 0, measuredWidth, measuredWidth));
        }

        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    private void updateClipPath(int width, int height) {
        if (pathAlgorithm.getValue() == PathCornerTreatmentAlgorithm.SQUIRCLE) {
            createClipPathSquircle(width, height);
        } else {
            createClipPathRegular(width, height);
        }
    }

    /**
     * Approximates the superellipse |x|^n + |y|^n = 1 with one curve per quarter.
     * An exponent of 2 is a circle, larger ones come closer and closer to a square.
     */
    private void createClipPathSquircle(int width, int height) {
        double exponent = MIN_SQUIRCLE_EXPONENT + (1 - radius.getValue()) *
                (MAX_SQUIRCLE_EXPONENT - MIN_SQUIRCLE_EXPONENT);

        // On the diagonal both coordinates of the superellipse are equal. The handles
        // are as long as needed for the curve to pass through exactly this point.
        double diagonal = Math.pow(2, -1 / exponent);
        float handle = (float) ((8 * diagonal - 4) / 3);

        float centerX = width / 2f;
        float centerY = height / 2f;
        float handleX = centerX * handle;
        float handleY = centerY * handle;

        path.reset();
        path.moveTo(centerX, 0);
        path.cubicTo(centerX + handleX, 0, width, centerY - handleY, width, centerY);
        path.cubicTo(width, centerY + handleY, centerX + handleX, height, centerX, height);
        path.cubicTo(centerX - handleX, height, 0, centerY + handleY, 0, centerY);
        path.cubicTo(0, centerY - handleY, centerX - handleX, 0, centerX, 0);
        path.close();
    }

    private void createClipPathRegular(int width, int height) {
        float cornerRadius = radius.getValue() * width / 2f;

        path.reset();
        path.addRoundRect(0, 0, width, height,
                cornerRadius, cornerRadius, Path.Direction.CW);
        path.close();
    }

    public Drawable getIcon() {
        return icon.getValue();
    }

    public void setApplication(LauncherApplication application) {
        if (application != null) {
            setIcon(application.getIcon());

            profileStateBinding = new ProfileStateBinding(
                    new BroadcastReceiver() {
                        @Override
                        public void onReceive(Context context, Intent intent) {
                            paused = !intent.getBooleanExtra(ProfileManager.PROFILE_AVAILABLE_EXTRA, true);

                            post(() -> invalidate());
                        }
                    },
                    new IntentFilter(ProfileManager
                            .getProfileAvailabilityIntentAction(application.getProfile())),
                    application.getProfile()
            );

            paused = profileStateBinding.isPaused(getContext());
            applyBadge = profileStateBinding.shouldApplyManagedBadge();

            localBroadcastManager.registerReceiver(profileStateBinding.receiver,
                    profileStateBinding.filter);
        } else {
            setIcon(null);
        }
    }

    public void setIcon(Drawable icon) {
        if (profileStateBinding != null) {
            localBroadcastManager.unregisterReceiver(profileStateBinding.receiver);
            profileStateBinding = null;
        }

        if (icon != null && icon.getConstantState() != null) {
            Drawable constantStateIcon = icon.getConstantState().newDrawable();

            constantStateIcon.setBounds(MAX_SHADOW_SIZE, MAX_SHADOW_SIZE,
                    getMeasuredWidth() - MAX_SHADOW_SIZE, getMeasuredHeight() - MAX_SHADOW_SIZE);

            this.icon.setValue(constantStateIcon);
        } else {
            this.icon.setValue(null);
        }

        paused = false;
        applyBadge = false;

        post(this::requestLayout);
    }

    @Override
    public void setClipBounds(Rect clipBounds) {
        if (icon.getValue() != null) {
            int size = clipBounds.width();
            int inset = (size - MAX_SHADOW_SIZE * 2);

            Drawable icon = this.icon.getValue();
            if (icon != null) {
                icon.setBounds(MAX_SHADOW_SIZE, MAX_SHADOW_SIZE,
                        inset + MAX_SHADOW_SIZE, inset + MAX_SHADOW_SIZE);
            }

            updateClipPath(inset, inset);
            shadowPaint.setShadowLayer(
                    ((float) size / getMaxIconSize()) * MAX_SHADOW_SIZE * 0.75f,
                    0, 0, Color.argb(100, 0, 0, 0)
            );
        }

        super.setClipBounds(clipBounds);
        invalidate();
    }

    public void setLooseClipping(boolean value) {
        this.looseClipping = value;
    }

    public void setSizeRestricted(boolean value) {
        this.sizeRestricted = value;
    }

    /**
     * If set, will override default application paused grayscale state.
     */
    public void setGrayscale(boolean value) {
        this.grayscale = value;

        post(this::invalidate);
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        int saveCount = canvas.save();
        canvas.translate(MAX_SHADOW_SIZE, MAX_SHADOW_SIZE);

        if (!looseClipping ||
                (icon.getValue() instanceof AdaptiveIconDrawable)) {
            canvas.drawPath(path, shadowPaint);

            int clipSave = canvas.save();

            canvas.clipPath(path);

            super.draw(canvas);
            canvas.restoreToCount(clipSave);
        } else {
            super.draw(canvas);
        }

        if (applyBadge && icon.getValue() != null) {
            Rect iconBounds = icon.getValue().getBounds();

            int intrinsicW = badge.getIntrinsicWidth();
            int intrinsicH = badge.getIntrinsicHeight();
            badge.setBounds(0, 0, intrinsicW, intrinsicH);

            float targetSize = iconBounds.width() * BADGE_SIZE;
            float scale = targetSize / intrinsicW;

            int save = canvas.save();

            canvas.translate(iconBounds.right - targetSize,
                    iconBounds.bottom - targetSize);
            canvas.scale(scale, scale);

            badge.draw(canvas);
            canvas.restoreToCount(save);
        }

        canvas.restoreToCount(saveCount);
    }

    @Override
    public void onDraw(@NonNull Canvas canvas) {
        if (icon.getValue() != null) {
            Drawable icon = this.icon.getValue();

            if (icon instanceof AdaptiveIconDrawable) {
                AdaptiveIconDrawable adaptiveIconDrawable = (AdaptiveIconDrawable) icon;

                Drawable background = adaptiveIconDrawable.getBackground();
                Drawable foreground = adaptiveIconDrawable.getForeground();

                if (background != null) {
                    if (paused || (grayscale != null && grayscale)) {
                        background.setColorFilter(grayscaleFilter);
                    }

                    background.draw(canvas);
                    background.setColorFilter(null);
                }

                if (foreground != null) {
                    if (paused || (grayscale != null && grayscale)) {
                        foreground.setColorFilter(grayscaleFilter);
                    }

                    foreground.draw(canvas);
                    foreground.setColorFilter(null);
                }
            } else {
                if (paused || (grayscale != null && grayscale)) {
                    icon.setColorFilter(grayscaleFilter);
                }

                icon.draw(canvas);
                icon.setColorFilter(null);
            }
        }
    }

    public static class ProfileStateBinding {
        public final BroadcastReceiver receiver;
        public final IntentFilter filter;
        private final UserHandle handle;

        private ProfileStateBinding(BroadcastReceiver receiver,
                                    IntentFilter filter, UserHandle handle) {
            this.receiver = receiver;
            this.handle = handle;
            this.filter = filter;
        }

        private boolean isPaused(Context context) {
            return !Utils.isProfileAvailable(context, handle);
        }

        private boolean shouldApplyManagedBadge() {
            return !Utils.isMainProfile(handle);
        }
    }
}
