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

package com.stario.launcher.preferences;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import androidx.annotation.NonNull;

import com.stario.launcher.BuildConfig;
import com.stario.launcher.Stario;
import com.stario.launcher.activities.launcher.widgets.glance.extensions.weather.Weather;
import com.stario.launcher.sheet.widgets.WidgetBackup;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Everything the user has set up, written to a single readable file.
 * <p>
 * All data is kept in preference stores, one per {@link Entry} or sub preference. They are
 * saved as they are, except for the widgets, see {@link WidgetBackup}.
 */
public final class Backup {
    private static final int FORMAT = 1;
    private static final int MAX_SIZE = 16 * 1024 * 1024;

    private static final String KEY_FORMAT = "lokilikeBackup";
    private static final String KEY_APPLICATION = "application";
    private static final String KEY_VERSION = "version";
    private static final String KEY_STORES = "stores";
    private static final String KEY_WIDGETS = "widgets";

    private static final String STORE_DIRECTORY = "shared_prefs";
    private static final String STORE_EXTENSION = ".xml";
    private static final Pattern STORE_NAME = Pattern.compile("[^/\\\\\\x00]+");

    // Describes the state of this installation and not a choice of the user
    private static final Set<String> SKIPPED_KEYS =
            Collections.singleton(Weather.PERMISSION_REQUESTED_KEY);

    private Backup() {
    }

    public static void create(@NonNull Stario stario, @NonNull Uri target)
            throws IOException, JSONException {
        JSONObject stores = new JSONObject();

        for (String name : getStoreNames(stario)) {
            JSONObject store = new JSONObject();

            for (Map.Entry<String, ?> entry : getStore(stario, name).getAll().entrySet()) {
                if (entry.getValue() != null && !SKIPPED_KEYS.contains(entry.getKey())) {
                    store.put(entry.getKey(), wrap(entry.getValue()));
                }
            }

            stores.put(name, store);
        }

        byte[] data = new JSONObject()
                .put(KEY_FORMAT, FORMAT)
                .put(KEY_VERSION, BuildConfig.VERSION_NAME)
                .put(KEY_APPLICATION, BuildConfig.APPLICATION_ID)
                .put(KEY_STORES, stores)
                .put(KEY_WIDGETS, WidgetBackup.create(stario))
                .toString(2)
                .getBytes(StandardCharsets.UTF_8);

        // "t" cuts off the rest of a longer file that is overwritten
        try (OutputStream stream = stario.getContentResolver().openOutputStream(target, "wt")) {
            if (stream == null) {
                throw new IOException("Could not open " + target);
            }

            stream.write(data);
        }
    }

    /**
     * Replaces all settings. The file is read completely before anything is changed. Afterwards
     * the process has to be restarted, because everything that is running still uses the old data.
     */
    public static void restore(@NonNull Stario stario, @NonNull Uri source)
            throws IOException, InvalidBackupException {
        Map<String, Map<String, Object>> stores = new HashMap<>();
        JSONArray widgets;

        try {
            JSONObject backup = new JSONObject(read(stario, source));
            int format = backup.getInt(KEY_FORMAT);

            if (format > FORMAT) {
                throw new InvalidBackupException(true);
            }

            String application = backup.getString(KEY_APPLICATION);
            JSONObject savedStores = backup.getJSONObject(KEY_STORES);

            for (String name : (Iterable<String>) savedStores::keys) {
                if (isBackedUp(name) && STORE_NAME.matcher(name).matches()) {
                    stores.put(name, unwrap(savedStores.getJSONObject(name), application));
                }
            }

            widgets = backup.getJSONArray(KEY_WIDGETS);
            WidgetBackup.validate(widgets);
        } catch (JSONException exception) {
            throw new InvalidBackupException(false);
        }

        // Stores that are not part of the backup are emptied
        for (String name : getStoreNames(stario)) {
            if (!stores.containsKey(name)) {
                stores.put(name, Collections.emptyMap());
            }
        }

        for (Map.Entry<String, Map<String, Object>> store : stores.entrySet()) {
            write(getStore(stario, store.getKey()), store.getValue());
        }

        WidgetBackup.restore(stario, widgets);
    }

    private static Set<String> getStoreNames(Stario stario) {
        Set<String> names = new HashSet<>();
        String[] files = new File(stario.getDataDir(), STORE_DIRECTORY).list();

        if (files != null) {
            for (String file : files) {
                if (file.endsWith(STORE_EXTENSION)) {
                    String name = file.substring(0, file.length() - STORE_EXTENSION.length());

                    if (isBackedUp(name)) {
                        names.add(name);
                    }
                }
            }
        }

        return names;
    }

    private static boolean isBackedUp(String name) {
        return Entry.isValid(name) && !name.startsWith(Entry.WIDGETS.toString());
    }

    private static SharedPreferences getStore(Stario stario, String name) {
        return stario.getSharedPreferences(name, Context.MODE_PRIVATE);
    }

    private static void write(SharedPreferences store, Map<String, Object> values) throws IOException {
        SharedPreferences.Editor editor = store.edit().clear();

        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            if (value instanceof Boolean) {
                editor.putBoolean(key, (Boolean) value);
            } else if (value instanceof Integer) {
                editor.putInt(key, (Integer) value);
            } else if (value instanceof Long) {
                editor.putLong(key, (Long) value);
            } else if (value instanceof Float) {
                editor.putFloat(key, (Float) value);
            } else if (value instanceof String) {
                editor.putString(key, (String) value);
            } else if (value instanceof Set) {
                //noinspection unchecked
                editor.putStringSet(key, (Set<String>) value);
            }
        }

        if (!editor.commit()) {
            throw new IOException("Could not write the settings.");
        }
    }

    /**
     * JSON knows only one kind of number, so the type is stored next to the value.
     */
    private static JSONObject wrap(Object value) throws JSONException {
        JSONObject wrapper = new JSONObject();

        if (value instanceof Boolean) {
            return wrapper.put("boolean", value);
        } else if (value instanceof Integer) {
            return wrapper.put("int", value);
        } else if (value instanceof Long) {
            return wrapper.put("long", value);
        } else if (value instanceof Float) {
            return wrapper.put("float", value.toString());
        } else if (value instanceof Set) {
            return wrapper.put("set", new JSONArray((Set<?>) value));
        }

        return wrapper.put("string", value.toString());
    }

    private static Map<String, Object> unwrap(JSONObject store, String application) throws JSONException {
        Map<String, Object> values = new HashMap<>();

        for (String key : (Iterable<String>) store::keys) {
            JSONObject wrapper = store.getJSONObject(key);
            Object value;

            if (wrapper.has("boolean")) {
                value = wrapper.getBoolean("boolean");
            } else if (wrapper.has("int")) {
                value = wrapper.getInt("int");
            } else if (wrapper.has("long")) {
                value = wrapper.getLong("long");
            } else if (wrapper.has("float")) {
                try {
                    value = Float.parseFloat(wrapper.getString("float"));
                } catch (NumberFormatException exception) {
                    throw new JSONException("Not a number: " + key);
                }
            } else if (wrapper.has("set")) {
                JSONArray array = wrapper.getJSONArray("set");
                Set<String> set = new HashSet<>();

                for (int index = 0; index < array.length(); index++) {
                    set.add(renameApplication(array.getString(index), application));
                }

                value = set;
            } else {
                value = renameApplication(wrapper.getString("string"), application);
            }

            values.put(renameApplication(key, application), value);
        }

        return values;
    }

    /**
     * The launcher itself is one of the applications in the settings and
     * may have had a different identifier when the backup was made.
     */
    private static String renameApplication(String text, String application) {
        return text.equals(application) ? BuildConfig.APPLICATION_ID : text;
    }

    private static String read(Stario stario, Uri source) throws IOException, InvalidBackupException {
        try (InputStream stream = stario.getContentResolver().openInputStream(source)) {
            if (stream == null) {
                throw new IOException("Could not open " + source);
            }

            ByteArrayOutputStream data = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;

            while ((count = stream.read(buffer)) != -1) {
                data.write(buffer, 0, count);

                if (data.size() > MAX_SIZE) {
                    throw new InvalidBackupException(false);
                }
            }

            return new String(data.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    public static class InvalidBackupException extends Exception {
        /**
         * True if the file was made by a later version of the launcher.
         */
        public final boolean isTooNew;

        private InvalidBackupException(boolean isTooNew) {
            super(isTooNew ? "Unknown backup format" : "Not a backup");

            this.isTooNew = isTooNew;
        }
    }
}
