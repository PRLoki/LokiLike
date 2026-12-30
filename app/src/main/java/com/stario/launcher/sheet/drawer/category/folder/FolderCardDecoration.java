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

package com.stario.launcher.sheet.drawer.category.folder;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.stario.launcher.R;
import com.stario.launcher.ui.Measurements;
import com.stario.launcher.ui.utils.animation.Animation;

/**
 * Draws one card behind all the applications, which looks like the tile of the
 * category in the overview and scrolls together with the applications.
 */
class FolderCardDecoration extends RecyclerView.ItemDecoration {
    // The labels reserve a second line, which already adds space at the bottom
    static final int PADDING_BOTTOM_DP = 4;
    private static final int PADDING_TOP_DP = 14;
    private static final int PADDING_SIDE_DP = 8;

    private final Drawable card;

    private boolean faded;

    FolderCardDecoration(@NonNull RecyclerView recyclerView) {
        this.card = AppCompatResources.getDrawable(recyclerView.getContext(),
                R.drawable.background_large_corners);
        this.faded = false;

        if (card != null) {
            card.mutate();
        }
    }

    @Override
    public void onDraw(@NonNull Canvas canvas, @NonNull RecyclerView parent,
                       @NonNull RecyclerView.State state) {
        RecyclerView.LayoutManager manager = parent.getLayoutManager();

        if (card == null || !(manager instanceof GridLayoutManager) || manager.getItemCount() == 0) {
            return;
        }

        View child = manager.getChildAt(0);
        if (child == null) {
            return;
        }

        int spanCount = ((GridLayoutManager) manager).getSpanCount();
        int rows = (manager.getItemCount() + spanCount - 1) / spanCount;
        int row = manager.getPosition(child) / spanCount;
        int side = Measurements.dpToPx(PADDING_SIDE_DP);

        // All rows have the same height
        int top = child.getTop() - row * child.getHeight();

        card.setBounds(parent.getPaddingLeft() - side,
                top - Measurements.dpToPx(PADDING_TOP_DP),
                parent.getWidth() - parent.getPaddingRight() + side,
                top + rows * child.getHeight() + Measurements.dpToPx(PADDING_BOTTOM_DP));

        if (!faded) {
            faded = true;
            fadeIn(parent);
        }

        card.draw(canvas);
    }

    private void fadeIn(RecyclerView parent) {
        card.setAlpha(0);

        ValueAnimator animator = ValueAnimator.ofInt(0, 255);
        animator.setDuration(Animation.LONG.getDuration());
        animator.addUpdateListener(animation -> {
            card.setAlpha((int) animation.getAnimatedValue());
            parent.invalidate();
        });
        animator.start();
    }
}
