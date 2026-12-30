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

package com.stario.launcher.sheet.widgets;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;
import com.stario.launcher.utils.Utils;

public class Widget implements Comparable<Widget> {
    // Only present in data stored by previous versions
    @SerializedName("size")
    private WidgetSize legacySize;

    @SerializedName("width")
    public int width; // in grid cells

    @SerializedName("height")
    public int height; // in grid cells

    @SerializedName("id")
    public final int id;

    @SerializedName("position")
    public int position; // up-down

    public Widget(int id, int position, int width, int height) {
        this.id = id;
        this.position = position;
        this.width = width;
        this.height = height;
    }

    public static Widget deserialize(String data) {
        try {
            Widget holder = Utils.getGsonInstance().fromJson(data, Widget.class);

            if (holder.legacySize != null) {
                holder.width = holder.legacySize.width;
                holder.height = holder.legacySize.height;
                holder.legacySize = null;
            }

            if (holder.width <= 0 || holder.height <= 0 ||
                    holder.id == -1 || holder.position == -1) {
                return null;
            }

            return holder;
        } catch (Exception exception) {
            return null;
        }
    }

    public String serialize() {
        return Utils.getGsonInstance().toJson(this);
    }

    @Override
    public boolean equals(@Nullable Object object) {
        return object instanceof Widget && ((Widget) object).id == id;
    }

    @Override
    public int compareTo(@NonNull Widget widget) {
        return position - widget.position;
    }
}
