/*
 * Copyright (C) 2026 Peter Rieshofer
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

package com.stario.launcher.apps.popup;

import android.annotation.SuppressLint;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.stario.launcher.apps.LauncherApplication;
import com.stario.launcher.apps.ProfileApplicationManager;
import com.stario.launcher.apps.interfaces.LauncherApplicationListener;
import com.stario.launcher.sheet.drawer.RecyclerApplicationAdapter;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.recyclers.async.InflationType;
import com.stario.launcher.ui.utils.UiUtils;

import java.util.ArrayList;
import java.util.List;

final class CategoryApplicationPickerAdapter extends RecyclerApplicationAdapter {
    private final ProfileApplicationManager applicationManager;
    private final List<LauncherApplication> applications = new ArrayList<>();
    private final LauncherApplicationListener listener;

    CategoryApplicationPickerAdapter(ThemedActivity activity,
                                     ProfileApplicationManager applicationManager) {
        super(activity, InflationType.SYNCED);

        this.applicationManager = applicationManager;
        this.listener = new LauncherApplicationListener() {
            @Override
            public void onInserted(LauncherApplication application) {
                refresh();
            }

            @Override
            public void onShowed(LauncherApplication application) {
                refresh();
            }

            @Override
            public void onRemoved(LauncherApplication application) {
                refresh();
            }

            @Override
            public void onHidden(LauncherApplication application) {
                refresh();
            }

            @Override
            public void onUpdated(LauncherApplication application) {
                refresh();
            }
        };

        refresh();

        if (applicationManager != null) {
            applicationManager.addOnReadyListener(manager -> refresh());
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    private void refresh() {
        applications.clear();

        if (applicationManager != null) {
            for (int index = 0; index < applicationManager.getSize(); index++) {
                LauncherApplication application = applicationManager.get(index);

                if (application != LauncherApplication.FALLBACK_APP) {
                    applications.add(application);
                }
            }
        }

        applications.sort((first, second) -> {
            int result = first.getLabel().compareToIgnoreCase(second.getLabel());

            if (result != 0) {
                return result;
            }

            return first.getInfo().packageName.compareTo(second.getInfo().packageName);
        });

        UiUtils.post(this::notifyDataSetChanged);
    }

    @Override
    public void onAttachedToRecyclerView(@NonNull RecyclerView recyclerView) {
        super.onAttachedToRecyclerView(recyclerView);

        if (applicationManager != null) {
            applicationManager.addApplicationListener(listener);
        }
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView recyclerView) {
        if (applicationManager != null) {
            applicationManager.removeApplicationListener(listener);
        }

        super.onDetachedFromRecyclerView(recyclerView);
    }

    @Override
    protected LauncherApplication getApplication(int index) {
        return index >= 0 && index < applications.size()
                ? applications.get(index)
                : LauncherApplication.FALLBACK_APP;
    }

    @Override
    protected boolean allowApplicationStateEditing() {
        return false;
    }

    @Override
    public int getTotalItemCount() {
        return applications.size();
    }
}
