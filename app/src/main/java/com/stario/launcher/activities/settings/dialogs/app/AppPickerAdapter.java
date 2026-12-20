/*
 * Copyright (C) 2026 Răzvan Albu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 */

package com.stario.launcher.activities.settings.dialogs.app;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.recyclerview.widget.RecyclerView;

import com.stario.launcher.R;
import com.stario.launcher.themes.ThemedActivity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AppPickerAdapter extends RecyclerView.Adapter<AppPickerAdapter.ViewHolder> {
    private final ThemedActivity activity;
    private final List<AppEntry> entries;
    private final OnAppSelectedListener listener;

    public AppPickerAdapter(ThemedActivity activity, OnAppSelectedListener listener) {
        this.activity = activity;
        this.listener = listener;
        this.entries = new ArrayList<>();

        PackageManager packageManager = activity.getPackageManager();

        entries.add(new AppEntry(
                activity.getString(R.string.weather_app_builtin),
                "",
                AppCompatResources.getDrawable(activity, R.drawable.ic_weather)));

        Intent launcherIntent = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER);

        List<ResolveInfo> apps = new ArrayList<>(
                packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL));

        apps.sort((first, second) -> first.loadLabel(packageManager).toString()
                .compareToIgnoreCase(second.loadLabel(packageManager).toString()));

        Set<String> seen = new HashSet<>();

        for (ResolveInfo info : apps) {
            String packageName = info.activityInfo.packageName;

            if (seen.add(packageName)) {
                entries.add(new AppEntry(
                        info.loadLabel(packageManager).toString(),
                        packageName,
                        info.loadIcon(packageManager)));
            }
        }
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        private final ImageView icon;
        private final TextView label;
        private final TextView url;

        public ViewHolder(View itemView) {
            super(itemView);

            icon = itemView.findViewById(R.id.icon);
            label = itemView.findViewById(R.id.label);
            url = itemView.findViewById(R.id.url);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder viewHolder, int position) {
        AppEntry entry = entries.get(position);

        viewHolder.icon.setImageDrawable(entry.icon);
        viewHolder.label.setText(entry.label);
        viewHolder.url.setText(entry.packageName);

        viewHolder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onAppSelected(entry.packageName);
            }
        });
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup container, int viewType) {
        return new ViewHolder(LayoutInflater.from(activity)
                .inflate(R.layout.engine_item, container, false));
    }

    public interface OnAppSelectedListener {
        void onAppSelected(String packageName);
    }

    private static class AppEntry {
        private final String label;
        private final String packageName;
        private final Drawable icon;

        private AppEntry(String label, String packageName, Drawable icon) {
            this.label = label;
            this.packageName = packageName;
            this.icon = icon;
        }
    }
}
