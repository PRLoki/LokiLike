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

import android.graphics.Rect;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.stario.launcher.R;
import com.stario.launcher.apps.Category;
import com.stario.launcher.apps.CategoryManager;
import com.stario.launcher.apps.LauncherApplication;
import com.stario.launcher.apps.ProfileApplicationManager;
import com.stario.launcher.apps.ProfileManager;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.Measurements;
import com.stario.launcher.ui.dialogs.ActionDialog;
import com.stario.launcher.ui.recyclers.autogrid.AutoGridLayoutManager;
import com.stario.launcher.ui.utils.LayoutSizeObserver;

import java.util.UUID;

public class AddToCategoryDialog extends ActionDialog {
    private final UUID categoryIdentifier;
    private final CategoryManager categoryManager;
    private final ProfileApplicationManager applicationManager;

    public AddToCategoryDialog(@NonNull ThemedActivity activity, UUID categoryIdentifier) {
        super(activity);

        this.categoryIdentifier = categoryIdentifier;
        this.categoryManager = CategoryManager.getInstance();
        this.applicationManager = findApplicationManager(categoryIdentifier);
    }

    private ProfileApplicationManager findApplicationManager(UUID identifier) {
        Category category = categoryManager.get(identifier);

        if (category != null) {
            for (LauncherApplication application : category.getAll()) {
                ProfileApplicationManager manager = ProfileManager.getInstance()
                        .getProfile(application.getProfile());

                if (manager != null) {
                    return manager;
                }
            }
        }

        return ProfileManager.getInstance().getProfile(ProfileManager.getOwner());
    }

    @NonNull
    @Override
    protected View inflateContent(LayoutInflater inflater) {
        View root = inflater.inflate(R.layout.pop_up_add_to_category, null);
        RecyclerView recycler = root.findViewById(R.id.recycler);

        AutoGridLayoutManager manager = new AutoGridLayoutManager(activity, 1);
        recycler.setLayoutManager(manager);
        LayoutSizeObserver.attach(recycler, LayoutSizeObserver.WIDTH,
                new LayoutSizeObserver.OnChange() {
                    @Override
                    public void onChange(View view, int watchFlags, Rect rect) {
                        manager.setSpanCount(
                                Math.max(1, Math.min(6, rect.width() / Measurements.dpToPx(90))));
                    }
                });

        CategoryApplicationPickerAdapter adapter =
                new CategoryApplicationPickerAdapter(activity, applicationManager);

        adapter.setOnApplicationSelectedListener(application -> {
            categoryManager.updateCategory(application, categoryIdentifier);
            ProfileManager.getInstance().notifyUpdate(application.getInfo().packageName);
            dismiss();
        });

        recycler.setAdapter(adapter);

        return root;
    }

    @Override
    protected int getDesiredInitialState() {
        return BottomSheetBehavior.STATE_EXPANDED;
    }

    @Override
    protected boolean blurBehind() {
        return true;
    }
}
