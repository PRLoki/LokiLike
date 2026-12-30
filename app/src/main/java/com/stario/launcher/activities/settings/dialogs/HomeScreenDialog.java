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

package com.stario.launcher.activities.settings.dialogs;

import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.net.Uri;
import android.provider.Settings;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import com.stario.launcher.R;
import com.stario.launcher.Stario;
import com.stario.launcher.activities.launcher.widgets.ClockWidget;
import com.stario.launcher.activities.launcher.widgets.SearchWidget;
import com.stario.launcher.activities.launcher.widgets.glance.extensions.media.Media;
import com.stario.launcher.activities.launcher.widgets.glance.extensions.weather.BreezyWeather;
import com.stario.launcher.activities.launcher.widgets.glance.extensions.weather.Weather;
import com.stario.launcher.activities.launcher.widgets.glance.extensions.weather.WeatherApp;
import com.stario.launcher.activities.launcher.widgets.pins.PinnedCategory;
import com.stario.launcher.activities.settings.dialogs.app.AppPickerDialog;
import com.stario.launcher.activities.settings.dialogs.pin.PinnedCategoryDialog;
import com.stario.launcher.apps.CategoryManager;
import com.stario.launcher.preferences.Entry;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.common.StylizedClockView;
import com.stario.launcher.ui.common.lock.LockDetector;
import com.stario.launcher.ui.dialogs.ActionDialog;
import com.stario.launcher.utils.Utils;

import java.util.UUID;

public class HomeScreenDialog extends ActionDialog {
    private NestedScrollView scroller;
    private ViewGroup root;

    // Data
    private SharedPreferences pinsPrefs;
    private SharedPreferences clockPrefs;
    private SharedPreferences weatherPrefs;
    private SharedPreferences settingsPrefs;
    private Resources resources;

    // Dynamic views
    private MaterialSwitch pinnedCategorySwitch;
    private MaterialSwitch lockAnimSwitch;
    private TextView pinnedCategoryName;
    private MaterialSwitch mediaSwitch;
    private MaterialSwitch lockSwitch;
    private View lockAnimContainer;

    public HomeScreenDialog(@NonNull ThemedActivity activity) {
        super(activity);
    }

    @SuppressLint("ClickableViewAccessibility")
    @NonNull
    @Override
    protected View inflateContent(LayoutInflater inflater) {
        root = (ViewGroup) inflater.inflate(R.layout.pop_up_home, null);

        resources = activity.getResources();
        Stario stario = activity.getApplicationContext();

        pinsPrefs = stario.getSharedPreferences(Entry.PINNED_CATEGORY);
        weatherPrefs = stario.getSharedPreferences(Entry.WEATHER);
        clockPrefs = stario.getSharedPreferences(Entry.CLOCK);
        settingsPrefs = stario.getSettings();

        pinnedCategoryName = root.findViewById(R.id.pinned_category_name);
        pinnedCategorySwitch = root.findViewById(R.id.pinned_category);
        lockAnimContainer = root.findViewById(R.id.lock_animation_container);
        lockAnimSwitch = root.findViewById(R.id.lock_animation);
        mediaSwitch = root.findViewById(R.id.media);
        scroller = root.findViewById(R.id.scroller);
        lockSwitch = root.findViewById(R.id.lock);

        initGeneralSection();
        initClockSection();
        initWeatherSection();
        initGestureSection();

        return root;
    }

    private void initGeneralSection() {
        // Media Player Switch
        setupSwitch(mediaSwitch, root.findViewById(R.id.media_container),
                settingsPrefs.getBoolean(Media.PREFERENCE_ENTRY, false),
                (button, checked) -> {
                    settingsPrefs.edit()
                            .putBoolean(Media.PREFERENCE_ENTRY, checked)
                            .apply();

                    if (checked && !Utils.isNotificationServiceEnabled(activity)) {
                        showNotificationPermissionDialog();
                    }
                });

        // Search
        setupSwitch(root.findViewById(R.id.search), root.findViewById(R.id.search_container),
                settingsPrefs.getBoolean(SearchWidget.SEARCH_WIDGET_KEY, true),
                (button, checked) ->
                        settingsPrefs.edit()
                                .putBoolean(SearchWidget.SEARCH_WIDGET_KEY, checked)
                                .apply());

        // Pinned Category
        View pinnedCategoryContainer = root.findViewById(R.id.pinned_category_container);

        updatePinnedCategoryName();
        pinnedCategorySwitch.setChecked(
                pinsPrefs.getBoolean(PinnedCategory.PINNED_CATEGORY_VISIBLE, false));
        pinnedCategorySwitch.jumpDrawablesToCurrentState();

        pinnedCategorySwitch.setOnCheckedChangeListener((button, isChecked) -> {
            if (isChecked && !isPinnedCategoryValid()) {
                pinnedCategorySwitch.setChecked(false);
                pinnedCategoryContainer.performClick();
            } else {
                pinsPrefs.edit()
                        .putBoolean(PinnedCategory.PINNED_CATEGORY_VISIBLE, isChecked)
                        .apply();
            }
        });

        pinnedCategoryContainer.setOnClickListener(new View.OnClickListener() {
            private PinnedCategoryDialog dialog;
            private boolean showing = false;

            @Override
            public void onClick(View view) {
                if (dialog == null) {
                    dialog = new PinnedCategoryDialog(activity, pinsPrefs,
                            (isChecked) -> {
                                pinnedCategorySwitch.setChecked(isChecked);

                                return isPinnedCategoryValid() && isChecked;
                            });

                    dialog.setOnDismissListener(dialog -> {
                        updatePinnedCategoryName();
                        showing = false;
                    });
                }

                if (!showing) {
                    dialog.show();
                    showing = true;
                }
            }
        });

        MaterialButtonToggleGroup categoryColumns = root.findViewById(R.id.category_columns);
        int columns = settingsPrefs.getInt(CategoryManager.CATEGORY_COLUMNS_KEY,
                CategoryManager.DEFAULT_CATEGORY_COLUMNS);

        categoryColumns.check(columns == 3
                ? R.id.category_columns_three
                : R.id.category_columns_four);
        categoryColumns.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (isChecked) {
                settingsPrefs.edit()
                        .putInt(CategoryManager.CATEGORY_COLUMNS_KEY,
                                checkedId == R.id.category_columns_three ? 3 : 4)
                        .apply();
            }
        });
    }

    private void initClockSection() {
        setupSwitch(root.findViewById(R.id.clock), root.findViewById(R.id.clock_container),
                settingsPrefs.getBoolean(ClockWidget.CLOCK_WIDGET_KEY, true),
                (button, checked) ->
                        settingsPrefs.edit()
                                .putBoolean(ClockWidget.CLOCK_WIDGET_KEY, checked)
                                .apply());

        Slider slider = root.findViewById(R.id.background_slider);

        slider.setValueFrom(0);
        slider.setValueTo(255);
        slider.setStepSize(1);

        slider.setValue(clockPrefs.getInt(StylizedClockView.BACKGROUND_ALPHA_KEY, 0));

        slider.addOnChangeListener((s, value, fromUser) -> clockPrefs.edit()
                .putInt(StylizedClockView.BACKGROUND_ALPHA_KEY, (int) value)
                .apply());

        setupSwitch(root.findViewById(R.id.imperial_clock), root.findViewById(R.id.imperial_clock_container),
                clockPrefs.getBoolean(StylizedClockView.IMPERIAL_KEY, Utils.isSystemUsingImperial(activity)),
                (button, checked) ->
                        clockPrefs.edit()
                                .putBoolean(StylizedClockView.IMPERIAL_KEY, checked)
                                .apply());

        setupSwitch(root.findViewById(R.id.seconds_number), root.findViewById(R.id.seconds_number_container),
                clockPrefs.getBoolean(StylizedClockView.SECONDS_AS_NUMBER_KEY, false),
                (button, checked) ->
                        clockPrefs.edit()
                                .putBoolean(StylizedClockView.SECONDS_AS_NUMBER_KEY, checked)
                                .apply());
    }

    private void initWeatherSection() {
        root.findViewById(R.id.weather_info).setOnClickListener(new View.OnClickListener() {
            private boolean showing = false;

            @Override
            public void onClick(View view) {
                if (!showing) {
                    WeatherInfoDialog dialog = new WeatherInfoDialog(activity);

                    dialog.setOnDismissListener(d -> showing = false);
                    dialog.show();
                    showing = true;
                }
            }
        });

        // Weather
        setupSwitch(root.findViewById(R.id.weather), root.findViewById(R.id.weather_container),
                weatherPrefs.getBoolean(Weather.FORECAST_KEY, true),
                (button, checked) -> {
                    weatherPrefs.edit()
                            .putBoolean(Weather.FORECAST_KEY, checked)
                            .apply();

                    requestWeatherUpdate();
                });

        // App
        TextView appName = root.findViewById(R.id.weather_app_name);
        updateWeatherAppName(appName);

        root.findViewById(R.id.weather_app_container).setOnClickListener(v -> {
            AppPickerDialog dialog = new AppPickerDialog(activity);

            dialog.setOnAppSelectedListener(packageName -> {
                if (packageName.isEmpty()) {
                    weatherPrefs.edit().remove(Weather.EXTERNAL_APP_KEY).apply();
                } else {
                    weatherPrefs.edit()
                            .putString(Weather.EXTERNAL_APP_KEY, packageName)
                            .apply();
                }

                updateWeatherAppName(appName);
                updateWeatherAccess();
                requestWeatherUpdate();
            });

            dialog.show();
        });

        // Access to the data of Breezy Weather
        updateWeatherAccess();

        root.findViewById(R.id.weather_access_container).setOnClickListener(v -> {
            if (BreezyWeather.isAccessible(activity)) {
                openAppInfo();

                return;
            }

            activity.requestPermissions(new String[]{BreezyWeather.PERMISSION}, results -> {
                updateWeatherAccess();
                requestWeatherUpdate();

                if (!BreezyWeather.isAccessible(activity)) {
                    openAppInfo();
                }
            });
        });
    }

    private void requestWeatherUpdate() {
        //noinspection deprecation
        LocalBroadcastManager.getInstance(activity)
                .sendBroadcastSync(new Intent(Weather.ACTION_REQUEST_UPDATE));
    }

    private void updateWeatherAccess() {
        boolean isBreezy = BreezyWeather.PACKAGE.equals(WeatherApp.resolve(activity, weatherPrefs));

        root.findViewById(R.id.weather_access_container)
                .setVisibility(isBreezy ? View.VISIBLE : View.GONE);
        ((TextView) root.findViewById(R.id.weather_access_state))
                .setText(BreezyWeather.isAccessible(activity) ?
                        R.string.weather_access_granted : R.string.weather_access_denied);
    }

    private void openAppInfo() {
        try {
            activity.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", activity.getPackageName(), null)));
        } catch (ActivityNotFoundException exception) {
            Log.e("HomeScreenDialog", "openAppInfo: ", exception);
        }
    }

    private void updateWeatherAppName(TextView view) {
        String packageName = WeatherApp.resolve(activity, weatherPrefs);

        if (packageName == null) {
            view.setText(R.string.weather_app_none);
            return;
        }

        try {
            String label = activity.getPackageManager()
                    .getApplicationLabel(activity.getPackageManager()
                            .getApplicationInfo(packageName, 0)).toString();
            boolean isSelected = packageName.equals(
                    weatherPrefs.getString(Weather.EXTERNAL_APP_KEY, null));

            view.setText(isSelected ? label :
                    resources.getString(R.string.weather_app_detected, label));
        } catch (PackageManager.NameNotFoundException exception) {
            view.setText(R.string.weather_app_none);
        }
    }

    private void initGestureSection() {
        // Double Tap Lock Switch
        setupSwitch(lockSwitch, root.findViewById(R.id.lock_container),
                settingsPrefs.getBoolean(LockDetector.PREFERENCE_ENTRY, false),
                (button, checked) -> {
                    settingsPrefs.edit()
                            .putBoolean(LockDetector.PREFERENCE_ENTRY, checked)
                            .apply();

                    if (checked && !Utils.isAccessibilityServiceEnabled(activity)) {
                        showAccessibilityPermissionDialog();
                    }

                    updateLockAnimationState(checked);
                });

        // Legacy Lock Animation
        setupSwitch(lockAnimSwitch, root.findViewById(R.id.lock_animation_container),
                settingsPrefs.getBoolean(LockDetector.LEGACY_ANIMATION, false),
                (button, checked) ->
                        settingsPrefs.edit()
                                .putBoolean(LockDetector.LEGACY_ANIMATION, checked)
                                .apply());
        updateLockAnimationState(settingsPrefs.getBoolean(LockDetector.PREFERENCE_ENTRY, false));
    }

    @Override
    public void show() {
        super.show();

        checkNotificationPermission();
        checkAccessibilityPermission();
        updateWeatherAccess();

        scroller.scrollTo(0, 0);
    }

    private void checkNotificationPermission() {
        if (!Utils.isNotificationServiceEnabled(activity)) {
            mediaSwitch.setChecked(false);
        }
    }

    private void checkAccessibilityPermission() {
        if (!Utils.isAccessibilityServiceEnabled(activity)) {
            lockSwitch.setChecked(false);
        }
    }

    private boolean isPinnedCategoryValid() {
        String identifier = pinsPrefs.getString(PinnedCategory.PINNED_CATEGORY, null);

        if (identifier == null) {
            return false;
        }

        try {
            return CategoryManager.getInstance().get(UUID.fromString(identifier)) != null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private void updateLockAnimationState(boolean enabled) {
        lockAnimContainer.setAlpha(enabled ? 1f : 0.6f);

        if (enabled) {
            lockAnimContainer.setOnClickListener((view) -> lockAnimSwitch.performClick());
        } else {
            lockAnimContainer.setOnClickListener(null);
        }
    }

    private void updatePinnedCategoryName() {
        if (pinsPrefs.contains(PinnedCategory.PINNED_CATEGORY)) {
            try {
                pinnedCategoryName.setText(CategoryManager.getInstance().getCategoryName(
                        UUID.fromString(pinsPrefs.getString(PinnedCategory.PINNED_CATEGORY, ""))));
                pinnedCategoryName.setVisibility(View.VISIBLE);
            } catch (IllegalArgumentException | NullPointerException exception) {
                pinnedCategoryName.setVisibility(View.GONE);
            }
        } else {
            pinnedCategoryName.setVisibility(View.GONE);
        }
    }

    // Permission Dialogs
    private void showNotificationPermissionDialog() {
        NotificationConfigurator dialog = new NotificationConfigurator(activity);

        dialog.setOnDismissListener(d -> checkNotificationPermission());
        dialog.show();
    }

    private void showAccessibilityPermissionDialog() {
        AccessibilityConfigurator dialog = new AccessibilityConfigurator(activity);

        dialog.setOnDismissListener(d -> checkAccessibilityPermission());
        dialog.show();
    }

    private void setupSwitch(MaterialSwitch switchView, @Nullable View container,
                             boolean defaultValue, CompoundButton.OnCheckedChangeListener listener) {

        switchView.setChecked(defaultValue);
        switchView.jumpDrawablesToCurrentState();
        switchView.setOnCheckedChangeListener(listener);

        if (container != null) {
            container.setOnClickListener(view -> switchView.performClick());
        }
    }

    @Override
    protected boolean blurBehind() {
        return true;
    }

    @Override
    protected int getDesiredInitialState() {
        return BottomSheetBehavior.STATE_HALF_EXPANDED;
    }
}
