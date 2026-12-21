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

package com.stario.launcher.sheet.drawer.search;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.appcompat.content.res.AppCompatResources;

import com.stario.launcher.R;
import com.stario.launcher.Stario;
import com.stario.launcher.preferences.Entry;

public enum SearchEngine {
    DUCK_DUCK_GO("DuckDuckGo", "duckduckgo.com", "/?q=", R.drawable.ic_duck),
    BRAVE("Brave", "search.brave.com", "/search?q=", R.drawable.ic_brave),
    ECOSIA("Ecosia", "ecosia.org", "/search?q=", R.drawable.ic_ecosia),
    QWANT("Qwant", "www.qwant.com", "/?q=", R.drawable.ic_qwant),
    STARTPAGE("Startpage", "www.startpage.com", "/sp/search?query=", R.drawable.ic_startpage);

    public static final String SEARCH_ENGINE = "com.stario.SEARCH_ENGINE";
    private final String label;
    private final String url;
    private final String query;
    private final int drawable;

    SearchEngine(String label, String url, String query, int drawable) {
        this.label = label;
        this.url = url;
        this.query = query;
        this.drawable = drawable;
    }

    public String getUrl() {
        return url;
    }

    public String getQuery(String query) {
        return "https://" + url + this.query + Uri.encode(query);
    }

    public Drawable getDrawable(Context context) {
        return AppCompatResources.getDrawable(context, drawable);
    }

    @NonNull
    @Override
    public String toString() {
        return label;
    }

    // Defaults to DUCK_DUCK_GO
    public static SearchEngine getEngine(Stario stario) {
        SearchEngine engine = DUCK_DUCK_GO;

        SharedPreferences preferences = stario.getSharedPreferences(Entry.SEARCH);
        String engineString = preferences.getString(SEARCH_ENGINE, null);

        if (BRAVE.url.equals(engineString)) {
            engine = BRAVE;
        } else if (ECOSIA.url.equals(engineString)) {
            engine = ECOSIA;
        } else if (QWANT.url.equals(engineString)) {
            engine = QWANT;
        } else if (STARTPAGE.url.equals(engineString)) {
            engine = STARTPAGE;
        }

        return engine;
    }

    public static void setEngine(Stario stario, SearchEngine engine) {
        stario.getSharedPreferences(Entry.SEARCH)
                .edit()
                .putString(SEARCH_ENGINE, engine.url)
                .apply();
    }
}
