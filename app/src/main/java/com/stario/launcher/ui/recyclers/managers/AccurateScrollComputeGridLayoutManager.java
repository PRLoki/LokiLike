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

package com.stario.launcher.ui.recyclers.managers;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.stario.launcher.ui.recyclers.async.AsyncRecyclerAdapter;

/**
 * A custom GridLayoutManager that provides more accurate vertical scroll offset calculation.
 * <p>
 * <b>NOTE:</b> The layout manager assumes consistent item sizes for proper scroll offset calculations.
 *
 * @see GridLayoutManager
 */
public class AccurateScrollComputeGridLayoutManager extends GridLayoutManager {
    private boolean centerLastRow;
    private boolean canScroll;

    public AccurateScrollComputeGridLayoutManager(Context context, int spanCount) {
        super(context, spanCount, RecyclerView.VERTICAL, false);

        this.centerLastRow = false;
        this.canScroll = true;
    }

    /**
     * Center the items of the last row if they do not fill it. Every item has to span one column.
     */
    public void setCenterLastRow(boolean centerLastRow) {
        this.centerLastRow = centerLastRow;
        requestLayout();
    }

    @Override
    public void layoutDecoratedWithMargins(@NonNull View child,
                                           int left, int top, int right, int bottom) {
        int offset = centerLastRow ? getLastRowOffset(child, right - left) : 0;

        super.layoutDecoratedWithMargins(child, left + offset, top, right + offset, bottom);
    }

    private int getLastRowOffset(View child, int columnWidth) {
        int count = getItemCount();

        if (child.getParent() instanceof RecyclerView) {
            RecyclerView.Adapter<?> adapter = ((RecyclerView) child.getParent()).getAdapter();

            // Async adapters add their items one by one, but the final position is already known
            if (adapter instanceof AsyncRecyclerAdapter) {
                count = ((AsyncRecyclerAdapter<?>) adapter).getTotalItemCount();
            }
        }

        int lastRowCount = count % getSpanCount();

        if (lastRowCount == 0 || getPosition(child) < count - lastRowCount) {
            return 0;
        }

        return (getSpanCount() - lastRowCount) * columnWidth / 2;
    }

    @Override
    public boolean supportsPredictiveItemAnimations() {
        return false;
    }

    @Override
    public void setOrientation(int orientation) {
        if (orientation != RecyclerView.VERTICAL) {
            throw new RuntimeException("This layout manager supports only vertical orientation.");
        }

        super.setOrientation(orientation);
    }

    @Override
    public int computeVerticalScrollOffset(RecyclerView.State state) {
        if (getChildCount() == 0) {
            return 0;
        }

        int position = findFirstVisibleItemPosition();

        if (position != RecyclerView.NO_POSITION) {
            View view = findViewByPosition(position);

            if (view != null) {
                return (int) -(view.getTop()
                        - ((ViewGroup.MarginLayoutParams) view.getLayoutParams()).topMargin
                        - view.getHeight() * Math.ceil(position / (float) getSpanCount())
                        - getPaddingTop());
            }
        }

        return 0;
    }

    @Override
    public int computeVerticalScrollRange(RecyclerView.State state) {
        if (getChildCount() == 0) {
            return 0;
        }

        int position = findFirstVisibleItemPosition();

        if (position != RecyclerView.NO_POSITION) {
            View view = findViewByPosition(position);

            int rows = (int) Math.ceil(getItemCount() / (float) getSpanCount());

            if (view != null) {
                return view.getHeight() * rows;
            }
        }

        return 0;
    }

    @Override
    public int computeVerticalScrollExtent(RecyclerView.State state) {
        return getHeight() - getPaddingTop() - getPaddingBottom();
    }

    @Override
    public boolean canScrollHorizontally() {
        return false;
    }

    @Override
    public boolean canScrollVertically() {
        return canScroll && super.canScrollVertically();
    }

    public void setScrollEnabled(boolean enabled) {
        this.canScroll = enabled;
    }
}
