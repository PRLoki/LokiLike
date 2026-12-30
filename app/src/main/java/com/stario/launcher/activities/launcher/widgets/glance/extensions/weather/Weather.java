/*
 * Copyright (C) 2026 Răzvan Albu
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

package com.stario.launcher.activities.launcher.widgets.glance.extensions.weather;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.res.ResourcesCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.stario.launcher.R;
import com.stario.launcher.activities.launcher.widgets.glance.GlanceViewExtension;
import com.stario.launcher.apps.LauncherApplication;
import com.stario.launcher.apps.ProfileApplicationManager;
import com.stario.launcher.apps.ProfileManager;
import com.stario.launcher.apps.interfaces.LauncherApplicationListener;
import com.stario.launcher.preferences.Entry;
import com.stario.launcher.preferences.Vibrations;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.icons.AdaptiveIconView;
import com.stario.launcher.ui.utils.LayoutSizeObserver;
import com.stario.launcher.ui.utils.UiUtils;
import com.stario.launcher.utils.Utils;

/**
 * Opens the installed weather app or any other app chosen by the user. Shows the
 * current weather if the app shares it and the icon of the app otherwise. The
 * launcher itself never requests any weather data or location.
 */
public final class Weather implements GlanceViewExtension {
    public static final String ACTION_REQUEST_UPDATE = "com.stario.REQUEST_UPDATE";
    public static final String FORECAST_KEY = "com.stario.WEATHER_FORECAST";
    public static final String EXTERNAL_APP_KEY = "com.stario.WEATHER_EXTERNAL_APP";

    private static final String TAG = "com.stario.launcher.Weather";
    private static final String PERMISSION_REQUESTED_KEY = "com.stario.WEATHER_PERMISSION_REQUESTED";
    private static final int UPDATE_INTERVAL = 600_000;
    private static final int RETRY_INTERVAL = 30_000;

    // Left behind by the former built-in weather, some of them hold the location
    private static final String[] OBSOLETE_KEYS = {
            "com.stario.PRECISE_LOCATION",
            "com.stario.IMPERIAL",
            "com.stario.APP_STARTER_ENABLED",
            "com.stario.LOCATION",
            "com.stario.LATITUDE",
            "com.stario.LONGITUDE"
    };

    private View.OnClickListener clickListener;
    private SharedPreferences preferences;
    private AdaptiveIconView appIcon;
    private ThemedActivity activity;
    private View weatherContent;
    private volatile String shownPackage;
    private TextView temperature;
    private ImageView icon;
    private View root;

    // Guarded by this
    private BreezyWeather.Data data;
    private long nextLoad;

    @Override
    public View inflate(ThemedActivity activity, LinearLayout container) {
        this.activity = activity;

        preferences = activity.getApplicationContext().getSharedPreferences(Entry.WEATHER);
        removeObsoletePreferences();

        root = activity.getLayoutInflater()
                .inflate(R.layout.weather_preview, container, false);
        icon = root.findViewById(R.id.icon);
        temperature = root.findViewById(R.id.temperature);
        temperature.setTextColor(activity.getAttributeData(
                com.google.android.material.R.attr.colorOnPrimaryContainer, true));
        weatherContent = root.findViewById(R.id.weather_content);
        appIcon = root.findViewById(R.id.app_icon);

        setupBackground(root.findViewById(R.id.rotating_background));

        clickListener = view -> {
            Vibrations.getInstance().vibrate();
            onClick();
        };

        registerListeners();

        return root;
    }

    private void setupBackground(View background) {
        background.setBackground(ResourcesCompat.getDrawable(activity.getResources(),
                R.drawable.weather_background, activity.getTheme(true)));

        LayoutSizeObserver.attach(background, LayoutSizeObserver.WIDTH | LayoutSizeObserver.HEIGHT,
                new LayoutSizeObserver.OnChange() {
                    @Override
                    public void onChange(View view, int watchFlags) {
                        background.setPivotX(background.getWidth() / 2f);
                        background.setPivotY(background.getHeight() / 2f);
                    }
                });
        background.setPivotX(background.getWidth() / 2f);
        background.setPivotY(background.getHeight() / 2f);

        ObjectAnimator rotate = ObjectAnimator.ofFloat(background, View.ROTATION, 0f, -360f);
        rotate.setDuration(100000);
        rotate.setRepeatCount(ValueAnimator.INFINITE);
        rotate.setInterpolator(new LinearInterpolator());
        rotate.start();
    }

    private void removeObsoletePreferences() {
        SharedPreferences.Editor editor = preferences.edit();

        for (String key : OBSOLETE_KEYS) {
            editor.remove(key);
        }

        editor.apply();
    }

    private void registerListeners() {
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                forceUpdate();
            }
        };

        //noinspection deprecation
        LocalBroadcastManager manager = LocalBroadcastManager.getInstance(activity);
        manager.registerReceiver(receiver, new IntentFilter(ACTION_REQUEST_UPDATE));

        LauncherApplicationListener applicationListener = new LauncherApplicationListener() {
            @Override
            public void onUpdated(LauncherApplication application) {
                updateIfShown(application);
            }

            @Override
            public void onRemoved(LauncherApplication application) {
                updateIfShown(application);
            }

            private void updateIfShown(LauncherApplication application) {
                if (application != null &&
                        application.getInfo().packageName.equals(shownPackage)) {
                    update();
                }
            }
        };

        ProfileApplicationManager profile = getProfile();
        if (profile != null) {
            profile.addApplicationListener(applicationListener);
        }

        activity.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onDestroy(@NonNull LifecycleOwner owner) {
                manager.unregisterReceiver(receiver);

                if (profile != null) {
                    profile.removeApplicationListener(applicationListener);
                }
            }
        });
    }

    private void onClick() {
        String packageName = WeatherApp.resolve(activity, preferences);

        if (packageName == null) {
            update();

            return;
        }

        // Ask a single time, afterwards access can be changed from the settings
        if (BreezyWeather.PACKAGE.equals(packageName) && !BreezyWeather.isAccessible(activity) &&
                !preferences.getBoolean(PERMISSION_REQUESTED_KEY, false)) {
            preferences.edit()
                    .putBoolean(PERMISSION_REQUESTED_KEY, true)
                    .apply();

            activity.requestPermissions(new String[]{BreezyWeather.PERMISSION},
                    results -> forceUpdate());

            return;
        }

        Intent intent = activity.getPackageManager().getLaunchIntentForPackage(packageName);

        if (intent != null) {
            try {
                activity.startActivity(intent);
            } catch (Exception exception) {
                Log.e(TAG, "onClick: ", exception);
            }
        }
    }

    private void forceUpdate() {
        Utils.submitTask(() -> {
            synchronized (this) {
                nextLoad = 0;

                refresh();
            }
        });
    }

    @Override
    public void update() {
        if (root != null) {
            Utils.submitTask(this::refresh);
        }
    }

    private synchronized void refresh() {
        String packageName = preferences.getBoolean(FORECAST_KEY, true) ?
                WeatherApp.resolve(activity, preferences) : null;

        if (BreezyWeather.PACKAGE.equals(packageName) && BreezyWeather.isAccessible(activity)) {
            long now = SystemClock.elapsedRealtime();

            if (now >= nextLoad) {
                data = BreezyWeather.load(activity);
                nextLoad = now + (data != null ? UPDATE_INTERVAL : RETRY_INTERVAL);
            }
        } else {
            data = null;
            nextLoad = 0;
        }

        BreezyWeather.Data current = data;
        UiUtils.post(() -> show(packageName, current));
    }

    private void show(String packageName, BreezyWeather.Data data) {
        shownPackage = packageName;
        root.setVisibility(packageName != null ? View.VISIBLE : View.GONE);

        if (packageName == null) {
            return;
        }

        weatherContent.setVisibility(data != null ? View.VISIBLE : View.GONE);
        appIcon.setVisibility(data != null ? View.GONE : View.VISIBLE);

        if (data != null) {
            icon.setImageResource(data.icon);
            temperature.setText(data.temperature);
        } else {
            showAppIcon(packageName);
        }
    }

    private void showAppIcon(String packageName) {
        ProfileApplicationManager profile = getProfile();
        LauncherApplication application = profile != null ? profile.get(packageName) : null;

        if (application != null && application.getIcon() != null) {
            appIcon.setApplication(application);

            return;
        }

        // Not loaded yet, the listener replaces it once the themed icon is available
        try {
            appIcon.setIcon(activity.getPackageManager().getApplicationIcon(packageName));
        } catch (PackageManager.NameNotFoundException exception) {
            root.setVisibility(View.GONE);
        }
    }

    private static ProfileApplicationManager getProfile() {
        return ProfileManager.getInstance().getProfile(ProfileManager.getOwner());
    }

    @Override
    public View.OnClickListener getClickListener() {
        return clickListener;
    }
}
