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

package com.stario.launcher.sheet.drawer.search;

import android.Manifest;
import android.app.SearchManager;
import android.content.ActivityNotFoundException;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.util.Log;

import androidx.annotation.Nullable;

import com.stario.launcher.R;
import com.stario.launcher.activities.settings.Settings;
import com.stario.launcher.apps.LauncherApplication;
import com.stario.launcher.apps.ProfileApplicationManager;
import com.stario.launcher.apps.ProfileManager;
import com.stario.launcher.themes.ThemedActivity;

public final class LocalSearch {
    private static final String TAG = "LocalSearch";

    private static final int[][] SETTINGS = {
            {R.string.home, R.id.home},
            {R.string.pages, R.id.pages},
            {R.string.theme, R.id.theme},
            {R.string.hide_applications, R.id.hidden_apps},
            {R.string.icons, R.id.icons},
            {R.string.search_engine, R.id.search_engine},
            {R.string.search_hidden_apps, R.id.search_hidden_apps_container},
            {R.string.low_spec, R.id.low_spec_container},
            {R.string.vibrations, R.id.vibrations_container},
            {R.string.restart, R.id.restart},
            {R.string.system_launcher, R.id.def_launcher},
            {R.string.create_backup, R.id.create_backup},
            {R.string.restore_backup, R.id.restore_backup},
            {R.string.about, R.id.about},
            {R.string.licenses, R.id.licenses},
            {R.string.media_player, R.id.home},
            {R.string.search_shortcut, R.id.home},
            {R.string.pinned_category, R.id.home},
            {R.string.categories, R.id.home},
            {R.string.clock, R.id.home},
            {R.string.background, R.id.home},
            {R.string.imperial_units, R.id.home},
            {R.string.seconds_as_number, R.id.home},
            {R.string.weather_section, R.id.home},
            {R.string.weather_tap_action, R.id.home},
            {R.string.lock, R.id.home},
            {R.string.lock_gesture, R.id.home},
            {R.string.legacy_lock_animation, R.id.home}
    };

    private LocalSearch() {
    }

    public static boolean matches(@Nullable String label, @Nullable String query) {
        return label != null && query != null &&
                label.trim().equalsIgnoreCase(query.trim());
    }

    @Nullable
    public static LauncherApplication findApplication(ThemedActivity activity, String query,
                                                       boolean includeHidden) {
        for (ProfileApplicationManager manager : ProfileManager.getInstance().getProfiles()) {
            int size = includeHidden ? manager.getActualSize() : manager.getSize();

            for (int index = 0; index < size; index++) {
                LauncherApplication application = includeHidden ?
                        manager.get(index, true) : manager.get(index);

                if (application != null && matches(application.getLabel(), query)) {
                    return application;
                }
            }
        }

        return null;
    }

    public static int findSetting(Context context, String query) {
        for (int[] setting : SETTINGS) {
            if (matches(context.getString(setting[0]), query)) {
                return setting[1];
            }
        }

        return 0;
    }

    @Nullable
    public static Uri findContact(Context context, String query) {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) !=
                PackageManager.PERMISSION_GRANTED) {
            return null;
        }

        Uri uri = ContactsContract.Contacts.CONTENT_FILTER_URI.buildUpon()
                .appendPath(query)
                .build();

        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{ContactsContract.Contacts._ID,
                        ContactsContract.Contacts.DISPLAY_NAME},
                null, null, null)) {
            if (cursor == null) {
                return null;
            }

            int idColumn = cursor.getColumnIndex(ContactsContract.Contacts._ID);
            int nameColumn = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME);

            if (idColumn < 0 || nameColumn < 0) {
                return null;
            }

            while (cursor.moveToNext()) {
                if (matches(cursor.getString(nameColumn), query)) {
                    return ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI,
                            cursor.getLong(idColumn));
                }
            }
        } catch (RuntimeException exception) {
            Log.e(TAG, "findContact: ", exception);
        }

        return null;
    }

    public static void openSetting(ThemedActivity activity, int target) {
        if (target == 0) {
            return;
        }

        Settings.openFromSearch(activity, target);
    }

    public static boolean openContact(ThemedActivity activity, Uri contact) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, contact);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);

            return true;
        } catch (ActivityNotFoundException exception) {
            Log.e(TAG, "openContact: ", exception);

            return false;
        }
    }

    public static boolean openWebSearch(ThemedActivity activity, String query) {
        SearchEngine engine = SearchEngine.getEngine(activity.getApplicationContext());
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(engine.getQuery(query)));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        try {
            activity.startActivity(intent);

            return true;
        } catch (ActivityNotFoundException exception) {
            Log.e(TAG, "openWebSearch: ", exception);

            Intent fallback = new Intent(Intent.ACTION_WEB_SEARCH);
            fallback.putExtra(SearchManager.QUERY, query);

            if (fallback.resolveActivity(activity.getPackageManager()) != null) {
                activity.startActivity(fallback);

                return true;
            }

            return false;
        }
    }
}
