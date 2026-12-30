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

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.util.Log;

import androidx.annotation.Nullable;

import com.stario.launcher.R;
import com.stario.launcher.utils.Utils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/**
 * Reads the current weather from the content provider of Breezy Weather.
 * <p>
 * The location identifiers contain coordinates. They are only passed back to
 * Breezy Weather and must never be stored or logged.
 */
public final class BreezyWeather {
    public static final String PACKAGE = "org.breezyweather";
    public static final String PERMISSION = PACKAGE + ".READ_PROVIDER";

    private static final String TAG = "BreezyWeather";
    private static final Uri PROVIDER = Uri.parse("content://" + PACKAGE + ".provider.weather");
    private static final int SUPPORTED_MAJOR_VERSION = 0;
    private static final long HOUR = 3_600_000;
    private static final long MAX_CURRENT_AGE = 2 * HOUR;
    private static final long MAX_FORECAST_GAP = 6 * HOUR;

    private BreezyWeather() {
    }

    public static boolean isAccessible(Context context) {
        return context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Must not be called on the main thread.
     *
     * @return {@code null} if there is no usable data.
     */
    @Nullable
    static Data load(Context context) {
        try {
            ContentResolver resolver = context.getContentResolver();

            if (!isSupported(resolver)) {
                return null;
            }

            String location = getFirstLocation(resolver);

            if (location == null) {
                return null;
            }

            JSONObject weather = getWeather(resolver, location);

            return weather != null ? parse(weather, System.currentTimeMillis()) : null;
        } catch (Exception exception) {
            // The message could contain the location
            Log.e(TAG, "load: " + exception.getClass().getSimpleName());

            return null;
        }
    }

    private static boolean isSupported(ContentResolver resolver) {
        try (Cursor cursor = resolver.query(Uri.withAppendedPath(PROVIDER, "version"),
                null, null, null, null)) {
            return cursor != null && cursor.moveToFirst() &&
                    cursor.getInt(cursor.getColumnIndexOrThrow("major")) == SUPPORTED_MAJOR_VERSION;
        }
    }

    private static String getFirstLocation(ContentResolver resolver) {
        Uri uri = Uri.withAppendedPath(PROVIDER, "locations").buildUpon()
                .appendQueryParameter("limit", "1")
                .build();

        try (Cursor cursor = resolver.query(uri, null, null, null, null)) {
            return cursor != null && cursor.moveToFirst() ?
                    cursor.getString(cursor.getColumnIndexOrThrow("id")) : null;
        }
    }

    private static JSONObject getWeather(ContentResolver resolver, String location) throws Exception {
        Uri uri = Uri.withAppendedPath(PROVIDER, "weather").buildUpon()
                .appendQueryParameter("withDaily", "false")
                .appendQueryParameter("withMinutely", "false")
                .appendQueryParameter("withAlerts", "false")
                .appendQueryParameter("withNormals", "false")
                .build();

        try (Cursor cursor = resolver.query(uri, null, "id=" + location, null, null)) {
            if (cursor == null || !cursor.moveToFirst()) {
                return null;
            }

            byte[] data = cursor.getBlob(cursor.getColumnIndexOrThrow("weather"));

            return data != null ? new JSONObject(Utils.readStream(
                    new GZIPInputStream(new ByteArrayInputStream(data)))) : null;
        }
    }

    private static Data parse(JSONObject weather, long now) {
        JSONObject hour = getHour(weather.optJSONArray("hourly"), now);
        JSONObject current = weather.optJSONObject("current");

        // Prefer the forecast for this hour over an outdated measurement
        boolean isOutdated = now - weather.optLong("refreshTime", 0) > MAX_CURRENT_AGE;
        JSONObject first = isOutdated ? hour : current;
        JSONObject second = isOutdated ? null : hour;

        String temperature = getTemperature(first);
        if (temperature == null) {
            temperature = getTemperature(second);
        }

        String code = getCode(first);
        if (code == null) {
            code = getCode(second);
        }

        if (temperature == null || code == null) {
            return null;
        }

        int icon = getIcon(code, hour == null || hour.optBoolean("isDaylight", true));

        return icon != 0 ? new Data(icon, temperature) : null;
    }

    private static JSONObject getHour(JSONArray hourly, long now) {
        JSONObject result = null;
        long resultDate = now - MAX_FORECAST_GAP;

        for (int index = 0; hourly != null && index < hourly.length(); index++) {
            JSONObject hour = hourly.optJSONObject(index);

            if (hour != null) {
                long date = hour.optLong("date", 0);

                if (date > resultDate && date <= now) {
                    result = hour;
                    resultDate = date;
                }
            }
        }

        return result;
    }

    private static String getCode(JSONObject entry) {
        return entry != null && !entry.isNull("weatherCode") ?
                entry.optString("weatherCode") : null;
    }

    private static String getTemperature(JSONObject entry) {
        JSONObject container = entry != null ? entry.optJSONObject("temperature") : null;
        JSONObject temperature = container != null ? container.optJSONObject("temperature") : null;

        if (temperature == null) {
            return null;
        }

        double value = temperature.optDouble("value");

        if (Double.isNaN(value)) {
            return null;
        }

        // Breezy Weather converts the value to the unit preferred by the user
        switch (temperature.optString("unit")) {
            case "c":
                return Math.round(value) + "°C";
            case "f":
                return Math.round(value) + "°F";
            case "k":
                return Math.round(value) + "K";
            default:
                return null;
        }
    }

    private static int getIcon(String code, boolean isDay) {
        switch (code.toLowerCase(Locale.ROOT)) {
            case "clear":
                return isDay ? R.drawable.weather_clear_day : R.drawable.weather_clear_night;
            case "partly_cloudy":
                return isDay ? R.drawable.weather_partly_cloudy_day : R.drawable.weather_partly_cloudy_night;
            case "cloudy":
                return R.drawable.weather_cloudy;
            case "rain":
                return R.drawable.weather_rain;
            case "snow":
                return R.drawable.weather_snow;
            case "wind":
                return R.drawable.weather_wind;
            case "fog":
            case "haze":
                return R.drawable.weather_fog;
            case "sleet":
                return R.drawable.weather_sleet;
            case "hail":
                return R.drawable.weather_hail;
            case "thunder":
                return R.drawable.weather_thunder;
            case "thunderstorm":
                return R.drawable.weather_thunderstorm;
            default:
                return 0;
        }
    }

    static final class Data {
        final int icon;
        final String temperature;

        private Data(int icon, String temperature) {
            this.icon = icon;
            this.temperature = temperature;
        }
    }
}
