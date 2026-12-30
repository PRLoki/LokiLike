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

package com.stario.launcher.sheet.widgets;

import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.SharedPreferences;
import android.os.UserHandle;
import android.os.UserManager;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.stario.launcher.Stario;
import com.stario.launcher.preferences.Entry;
import com.stario.launcher.sheet.widgets.dialog.WidgetsDialog;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Saves which widget is shown at which place.
 * <p>
 * Android identifies a widget by a number that is only valid for this installation. Without it,
 * the widget has to be requested again, which can only happen while the user is looking at the
 * page. Until then the widgets wait in a list.
 */
public final class WidgetBackup {
    private static final String TAG = "WidgetBackup";
    private static final String WAITING_STORE = "WAITING";
    private static final String WAITING_KEY = "com.stario.WAITING_WIDGETS";

    private static final String KEY_ID = "id";
    private static final String KEY_PROVIDER = "provider";
    private static final String KEY_USER = "user";
    private static final String KEY_POSITION = "position";
    private static final String KEY_WIDTH = "width";
    private static final String KEY_HEIGHT = "height";

    private WidgetBackup() {
    }

    public static JSONArray create(@NonNull Stario stario) throws JSONException {
        AppWidgetManager manager = AppWidgetManager.getInstance(stario);
        UserManager userManager = stario.getSystemService(UserManager.class);
        JSONArray widgets = new JSONArray();

        for (Object serial : stario.getSharedPreferences(Entry.WIDGETS).getAll().values()) {
            Widget widget = serial instanceof String ? Widget.deserialize((String) serial) : null;
            AppWidgetProviderInfo info = widget != null ? manager.getAppWidgetInfo(widget.id) : null;

            if (info != null) {
                widgets.put(new JSONObject()
                        .put(KEY_ID, widget.id)
                        .put(KEY_PROVIDER, info.provider.flattenToString())
                        .put(KEY_USER, userManager.getSerialNumberForUser(info.getProfile()))
                        .put(KEY_POSITION, widget.position)
                        .put(KEY_WIDTH, widget.width)
                        .put(KEY_HEIGHT, widget.height));
            }
        }

        // The user has not opened the page since the last restoration
        JSONArray waiting = getWaiting(stario);
        for (int index = 0; index < waiting.length(); index++) {
            widgets.put(waiting.getJSONObject(index));
        }

        return widgets;
    }

    public static void validate(@NonNull JSONArray widgets) throws JSONException {
        for (int index = 0; index < widgets.length(); index++) {
            new SavedWidget(widgets.getJSONObject(index));
        }
    }

    /**
     * Widgets that still exist are kept together with their own settings,
     * all others are put on the waiting list.
     */
    public static void restore(@NonNull Stario stario, @NonNull JSONArray widgets) {
        AppWidgetManager manager = AppWidgetManager.getInstance(stario);
        List<Integer> existing = new ArrayList<>();
        JSONArray waiting = new JSONArray();

        for (int identifier : new AppWidgetHost(stario, WidgetsDialog.HOST_ID).getAppWidgetIds()) {
            existing.add(identifier);
        }

        SharedPreferences.Editor editor = stario.getSharedPreferences(Entry.WIDGETS)
                .edit().clear();

        for (int index = 0; index < widgets.length(); index++) {
            try {
                JSONObject data = widgets.getJSONObject(index);
                SavedWidget saved = new SavedWidget(data);
                AppWidgetProviderInfo info = existing.contains(saved.id) ?
                        manager.getAppWidgetInfo(saved.id) : null;

                if (info != null && info.provider.equals(saved.provider) &&
                        info.getProfile().equals(saved.getProfile(stario))) {
                    editor.putString(String.valueOf(saved.id), saved.toWidget(saved.id).serialize());
                } else {
                    waiting.put(data);
                }
            } catch (JSONException exception) {
                Log.e(TAG, "restore: Skipped a widget.", exception);
            }
        }

        editor.commit();
        setWaiting(stario, waiting);
    }

    /**
     * @return The next widget from the waiting list, which is also removed from it. Widgets
     * whose application is not installed are skipped.
     */
    @Nullable
    public static SavedWidget pollWaiting(@NonNull Stario stario) {
        JSONArray waiting = getWaiting(stario);
        SavedWidget result = null;

        while (result == null && waiting.length() > 0) {
            try {
                SavedWidget widget = new SavedWidget((JSONObject) waiting.remove(0));

                if (widget.findInfo(stario) != null) {
                    result = widget;
                }
            } catch (JSONException | ClassCastException exception) {
                Log.e(TAG, "pollWaiting: Skipped a widget.", exception);
            }

            setWaiting(stario, waiting);
        }

        return result;
    }

    private static JSONArray getWaiting(Stario stario) {
        String waiting = stario.getSharedPreferences(Entry.WIDGETS, WAITING_STORE)
                .getString(WAITING_KEY, null);

        try {
            return waiting != null ? new JSONArray(waiting) : new JSONArray();
        } catch (JSONException exception) {
            return new JSONArray();
        }
    }

    private static void setWaiting(Stario stario, JSONArray waiting) {
        SharedPreferences.Editor editor = stario
                .getSharedPreferences(Entry.WIDGETS, WAITING_STORE).edit();

        if (waiting.length() > 0) {
            editor.putString(WAITING_KEY, waiting.toString());
        } else {
            editor.remove(WAITING_KEY);
        }

        editor.commit();
    }

    public static final class SavedWidget {
        private final ComponentName provider;
        private final int position;
        private final int height;
        private final int width;
        private final long user;
        private final int id;

        private SavedWidget(JSONObject data) throws JSONException {
            this.provider = ComponentName.unflattenFromString(data.getString(KEY_PROVIDER));
            this.position = data.getInt(KEY_POSITION);
            this.height = data.getInt(KEY_HEIGHT);
            this.width = data.getInt(KEY_WIDTH);
            this.user = data.getLong(KEY_USER);
            this.id = data.getInt(KEY_ID);

            if (provider == null || width <= 0 || height <= 0 || position < 0) {
                throw new JSONException("Malformed widget");
            }
        }

        public Widget toWidget(int identifier) {
            return new Widget(identifier, position, width, height);
        }

        @Nullable
        public AppWidgetProviderInfo findInfo(@NonNull Stario stario) {
            UserHandle profile = getProfile(stario);

            if (profile != null) {
                for (AppWidgetProviderInfo info : AppWidgetManager.getInstance(stario)
                        .getInstalledProvidersForProfile(profile)) {
                    if (info.provider.equals(provider)) {
                        return info;
                    }
                }
            }

            return null;
        }

        @Nullable
        private UserHandle getProfile(Stario stario) {
            return stario.getSystemService(UserManager.class).getUserForSerialNumber(user);
        }
    }
}
