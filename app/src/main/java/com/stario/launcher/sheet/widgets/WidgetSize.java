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

/**
 * The fixed sizes of previous versions in grid cells. Only used to migrate stored widgets.
 */
enum WidgetSize {
    SMALL(4, 4),
    MEDIUM(8, 4),
    LARGE(8, 8),
    XLARGE(8, 12);

    final int width;
    final int height;

    WidgetSize(int width, int height) {
        this.width = width;
        this.height = height;
    }
}
