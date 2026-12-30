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

package com.stario.launcher.activities.launcher.widgets.glance.extensions.weather;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import androidx.annotation.Nullable;

/**
 * Finds the weather app the home screen icon belongs to.
 */
public final class WeatherApp {
    private static final String CATEGORY_APP_WEATHER = "android.intent.category.APP_WEATHER";

    private WeatherApp() {
    }

    /**
     * @return the app chosen by the user or, if there is none, an installed app that
     * declares itself as a weather app. {@code null} if there is no such app.
     */
    @Nullable
    public static String resolve(Context context, SharedPreferences preferences) {
        PackageManager packageManager = context.getPackageManager();
        String selected = preferences.getString(Weather.EXTERNAL_APP_KEY, null);

        if (isLaunchable(packageManager, selected)) {
            return selected;
        }

        String fallback = null;

        for (ResolveInfo info : packageManager.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(CATEGORY_APP_WEATHER), 0)) {
            String packageName = info.activityInfo.packageName;

            if (!isLaunchable(packageManager, packageName)) {
                continue;
            }

            // The only app known to share its data
            if (BreezyWeather.PACKAGE.equals(packageName)) {
                return packageName;
            }

            if (fallback == null) {
                fallback = packageName;
            }
        }

        return fallback;
    }

    private static boolean isLaunchable(PackageManager packageManager, String packageName) {
        return packageName != null && !packageName.isEmpty() &&
                packageManager.getLaunchIntentForPackage(packageName) != null;
    }
}
