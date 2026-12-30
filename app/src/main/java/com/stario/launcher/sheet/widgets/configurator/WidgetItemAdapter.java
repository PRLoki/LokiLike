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

package com.stario.launcher.sheet.widgets.configurator;

import android.annotation.SuppressLint;
import android.appwidget.AppWidgetProviderInfo;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.recyclerview.widget.RecyclerView;

import com.stario.launcher.R;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.Measurements;
import com.stario.launcher.ui.icons.AdaptiveIconView;
import com.stario.launcher.ui.widgets.RoundedWidgetHost;
import com.stario.launcher.utils.Casing;
import com.stario.launcher.utils.Utils;

public class WidgetItemAdapter extends RecyclerView.Adapter<WidgetItemAdapter.ViewHolder> {
    private static final String TAG = "WidgetItemAdapter";
    private final WidgetListAdapter.WidgetGroupEntry entry;
    private final WidgetConfigurator.Request requestListener;
    private final ThemedActivity activity;

    public WidgetItemAdapter(ThemedActivity activity, WidgetListAdapter.WidgetGroupEntry entry,
                             WidgetConfigurator.Request requestListener) {
        this.requestListener = requestListener;
        this.activity = activity;
        this.entry = entry;
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        private final ConstraintLayout preview;
        private final TextView label;

        public ViewHolder(View itemView) {
            super(itemView);

            preview = itemView.findViewById(R.id.preview);
            label = itemView.findViewById(R.id.label);
        }
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(ViewGroup container, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(container.getContext());

        return new ViewHolder(inflater.inflate(R.layout.widget_picker_preview, container, false));
    }

    @SuppressLint("ResourceType")
    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        AppWidgetProviderInfo info = entry.widgets.get(position);

        if (info != null) {
            holder.label.setText(Casing.toTitleCase(
                    info.loadLabel(activity.getPackageManager())));

            holder.itemView.setOnClickListener(view -> {
                if (requestListener != null) {
                    requestListener.requestAddition(info);
                }
            });

            ConstraintLayout.LayoutParams params = new ConstraintLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            params.startToStart = ConstraintLayout.LayoutParams.PARENT_ID;
            params.endToEnd = ConstraintLayout.LayoutParams.PARENT_ID;
            params.topToTop = ConstraintLayout.LayoutParams.PARENT_ID;
            params.bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID;
            params.constrainedHeight = true;
            params.matchConstraintMaxHeight = Measurements.dpToPx(200);

            Drawable previewImage = info.loadPreviewImage(activity, Measurements.getDotsPerInch());

            if (Utils.isMinimumSDK(Build.VERSION_CODES.S)) {
                int previewLayout = info.previewLayout;

                if (previewLayout != 0) {
                    AppWidgetProviderInfo previewInfo = info.clone();
                    previewInfo.initialLayout = info.previewLayout;

                    if (previewInfo.targetCellHeight > 0 &&
                            previewInfo.targetCellWidth > 0) {
                        params.height = 0;
                        params.dimensionRatio = "W," + (previewInfo.targetCellHeight * 2 + 1) + ":" +
                                (previewInfo.targetCellWidth * 2); // fake bigger cell height
                    } else if (previewImage != null) {
                        params.height = 0;
                        params.dimensionRatio = "W," + ((float) previewImage.getIntrinsicHeight() /
                                previewImage.getIntrinsicWidth()) + "f";
                    } else {
                        params.height = params.matchConstraintMaxHeight;
                    }

                    RoundedWidgetHost host = new RoundedWidgetHost(activity, params);

                    host.setAppWidget(-1, previewInfo);
                    host.updateAppWidget(null);

                    host.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                        View child = host.getChildAt(0);

                        if (child != null) {
                            float scale = Math.min((float) host.getMeasuredWidth() / child.getMeasuredWidth(),
                                    (float) host.getMeasuredHeight() / child.getMeasuredHeight());

                            if (!Float.isNaN(scale)) {
                                child.setScaleY(scale);
                                child.setScaleX(scale);
                            }
                        }

                        forwardGroupClicks(host, holder.itemView);
                    });

                    holder.preview.addView(host);

                    return;
                }
            }

            if (previewImage == null) {
                previewImage = entry.icon;
                params.height = AdaptiveIconView.getMaxIconSize();
            } else {
                params.height = 0;
                params.dimensionRatio = "W," + ((float) previewImage.getIntrinsicHeight() /
                        previewImage.getIntrinsicWidth()) + "f";
                params.matchConstraintMaxHeight = Math.min(params.matchConstraintMaxHeight,
                        Math.max(AdaptiveIconView.getMaxIconSize(), previewImage.getIntrinsicHeight()));
            }

            ImageView imageView = new ImageView(activity);

            imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            imageView.setImageDrawable(previewImage);
            imageView.setLayoutParams(params);

            holder.preview.addView(imageView);
        }
    }

    static void forwardGroupClicks(ViewGroup viewGroup, View forwardTarget) {
        for (int index = 0; index < viewGroup.getChildCount(); index++) {
            View view = viewGroup.getChildAt(index);

            view.setHapticFeedbackEnabled(false);
            view.setOnTouchListener(null);
            view.setOnClickListener(v -> forwardTarget.performClick());

            if (view instanceof ViewGroup) {
                forwardGroupClicks((ViewGroup) view, forwardTarget);
            }
        }
    }

    @Override
    public int getItemCount() {
        return entry.widgets.size();
    }
}