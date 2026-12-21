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

package com.stario.launcher.sheet.drawer.category.folder;

import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.os.Parcelable;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;
import androidx.transition.Transition;

import com.stario.launcher.R;
import com.stario.launcher.apps.Category;
import com.stario.launcher.apps.CategoryManager;
import com.stario.launcher.apps.popup.AddToCategoryDialog;
import com.stario.launcher.apps.popup.RenameCategoryDialog;
import com.stario.launcher.preferences.Vibrations;
import com.stario.launcher.sheet.drawer.RecyclerApplicationAdapter;
import com.stario.launcher.sheet.drawer.search.ListDrawerPage;
import com.stario.launcher.ui.recyclers.autogrid.AutoGridLayoutManager;
import com.stario.launcher.ui.utils.UiUtils;

import java.lang.reflect.Method;
import java.util.UUID;

public class Folder extends ListDrawerPage {
    private final CategoryManager.CategoryListener categoryListener;

    private ItemTouchHelper itemTouchHelper;
    private OnCreateListener listener;
    private FolderAdapter adapter;
    private UUID identifier;
    private AutoGridLayoutManager manager;
    private SharedPreferences preferences;
    private final SharedPreferences.OnSharedPreferenceChangeListener columnsListener =
            (preferences, key) -> {
                if (CategoryManager.CATEGORY_COLUMNS_KEY.equals(key)) {
                    UiUtils.post(() -> {
                        if (manager != null) {
                            manager.setSpanCount(getColumnCount());

                            if (adapter != null) {
                                adapter.refreshColumns();
                            }
                        }
                    });
                }
            };

    public Folder() {
        super();

        this.identifier = null;
        this.categoryListener = new CategoryManager.CategoryListener() {
            @Override
            public void onChanged(Category category) {
                if (identifier != null) {
                    title.setText(getCategoryDisplayName(identifier));
                }
            }
        };
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View rootView = super.onCreateView(inflater, container, savedInstanceState);

        preferences = activity.getApplicationContext().getSettings();
        manager = new AutoGridLayoutManager(activity, getColumnCount());
        manager.setCenterItems(false);

        drawer.setLayoutManager(manager);
        drawer.setItemAnimator(null);

        drawer.addOnScrollListener(new RecyclerView.OnScrollListener() {
            private Method method = null;
            private boolean valid = true;

            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                Object tester = getEnterTransition();

                if (tester instanceof Transition) {
                    try {
                        if (!valid) {
                            return;
                        }

                        if (method == null) {
                            method = Transition.class
                                    .getDeclaredMethod("forceToEnd", ViewGroup.class);
                            method.setAccessible(true);
                        }

                        method.invoke(tester, rootView);
                    } catch (SecurityException | NoSuchMethodException |
                             IllegalAccessError exception) {
                        valid = false;
                    } catch (Exception exception) {
                        Log.e("Folder", "onScrollStateChanged: ", exception);
                    }
                }
            }
        });

        ItemTouchHelper.Callback callback = new ItemTouchHelper.Callback() {
            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder, @NonNull RecyclerView.ViewHolder target) {
                Parcelable state = manager.onSaveInstanceState();
                boolean result = adapter.move(viewHolder, target);
                manager.onRestoreInstanceState(state);

                if (result) {
                    Vibrations.getInstance().vibrate();
                }

                return false;
            }

            @Override
            public void onSelectedChanged(@Nullable RecyclerView.ViewHolder viewHolder, int actionState) {
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG
                        && viewHolder != null) {
                    viewHolder.itemView.forceLayout();
                    ((RecyclerApplicationAdapter.ApplicationViewHolder) viewHolder).hideLabel();

                    drawer.setItemAnimator(new DefaultItemAnimator());

                    Vibrations.getInstance().vibrate();

                    activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);
                }
            }

            @Override
            public void clearView(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                ((RecyclerApplicationAdapter.ApplicationViewHolder) viewHolder).showLabel();
                RecyclerView.ItemAnimator itemAnimator = drawer.getItemAnimator();

                if (itemAnimator != null) {
                    itemAnimator.isRunning(() -> drawer.setItemAnimator(null));
                }

                activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            }

            @Override
            public int interpolateOutOfBoundsScroll(@NonNull RecyclerView recyclerView, int viewSize, int viewSizeOutOfBounds, int totalSize, long msSinceStartScroll) {
                return Math.min(super.interpolateOutOfBoundsScroll(recyclerView, viewSize, viewSizeOutOfBounds, totalSize, msSinceStartScroll), 100);
            }

            @Override
            public int getMovementFlags(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                return makeFlag(ItemTouchHelper.ACTION_STATE_DRAG, ItemTouchHelper.DOWN | ItemTouchHelper.UP | ItemTouchHelper.START | ItemTouchHelper.END);
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
            }

            @Override
            public boolean isLongPressDragEnabled() {
                return false;
            }

            @Override
            public boolean isItemViewSwipeEnabled() {
                return false;
            }
        };

        itemTouchHelper = new ItemTouchHelper(callback);
        itemTouchHelper.attachToRecyclerView(drawer);

        rootView.findViewById(R.id.add_category).setOnClickListener(v -> {
            if (identifier != null) {
                new AddToCategoryDialog(activity, identifier).show();
            }
        });

        if (listener != null) {
            listener.onCreate();
        }

        return rootView;
    }

    @Override
    public boolean hideInflatedLayout() {
        return false;
    }

    private String getCategoryDisplayName(UUID identifier) {
        String name = CategoryManager.getInstance().getCategoryName(identifier);

        return name == null || name.trim().isEmpty()
                ? activity.getString(R.string.category_name_hint)
                : name;
    }

    private int getColumnCount() {
        int columns = preferences.getInt(CategoryManager.CATEGORY_COLUMNS_KEY,
                CategoryManager.DEFAULT_CATEGORY_COLUMNS);

        return Math.max(3, Math.min(4, columns));
    }

    public void updateCategory(UUID identifier) {
        postponeEnterTransition();

        setOnCreateListener(() -> {
            this.identifier = identifier;

            adapter = new FolderAdapter(activity, identifier, itemTouchHelper);
            drawer.setAdapter(adapter);

            drawer.post(() -> {
                drawer.scrollToPosition(0);
                updateTitleTransforms(drawer);

                title.setText(getCategoryDisplayName(identifier));
                title.setOnClickListener(v ->
                        new RenameCategoryDialog(activity, identifier).show());

                startPostponedEnterTransition();
            });
        });
    }

    @Override
    public void onStart() {
        CategoryManager.getInstance().addOnCategoryUpdateListener(categoryListener);
        preferences.registerOnSharedPreferenceChangeListener(columnsListener);

        super.onStart();
    }

    @Override
    public void onStop() {
        CategoryManager.getInstance().removeOnCategoryUpdateListener(categoryListener);
        preferences.unregisterOnSharedPreferenceChangeListener(columnsListener);

        super.onStop();
    }

    private void setOnCreateListener(@NonNull OnCreateListener listener) {
        this.listener = listener;
    }

    private interface OnCreateListener {
        void onCreate();
    }

    @Override
    protected int getLayoutResID() {
        return R.layout.drawer_folder;
    }
}
