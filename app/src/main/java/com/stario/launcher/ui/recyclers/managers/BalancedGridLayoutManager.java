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

package com.stario.launcher.ui.recyclers.managers;

import android.content.Context;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.stario.launcher.ui.recyclers.async.AsyncRecyclerAdapter;

/**
 * Distributes the items evenly over as few rows as possible and centers them,
 * for example 5 items as 3 + 2 instead of 4 + 1. The width of a column always
 * corresponds to the maximum number of columns, so icons keep their size.
 */
public class BalancedGridLayoutManager extends AccurateScrollComputeGridLayoutManager {
    private final RecyclerView.AdapterDataObserver observer;

    private RecyclerView.Adapter<?> adapter;
    private int maxSpanCount;

    public BalancedGridLayoutManager(Context context, int maxSpanCount) {
        super(context, maxSpanCount);

        this.maxSpanCount = maxSpanCount;
        this.observer = new RecyclerView.AdapterDataObserver() {
            @Override
            public void onChanged() {
                balance();
            }

            @Override
            public void onItemRangeInserted(int positionStart, int itemCount) {
                balance();
            }

            @Override
            public void onItemRangeRemoved(int positionStart, int itemCount) {
                balance();
            }
        };

        setCenterLastRow(true);
    }

    public void setMaxSpanCount(int maxSpanCount) {
        this.maxSpanCount = Math.max(1, maxSpanCount);

        balance();
        requestLayout();
    }

    @Override
    public void onAdapterChanged(@Nullable RecyclerView.Adapter oldAdapter,
                                 @Nullable RecyclerView.Adapter newAdapter) {
        super.onAdapterChanged(oldAdapter, newAdapter);

        if (adapter != null) {
            adapter.unregisterAdapterDataObserver(observer);
        }

        adapter = newAdapter;

        if (adapter != null) {
            adapter.registerAdapterDataObserver(observer);
            balance();
        }
    }

    private void balance() {
        int count = 0;

        if (adapter instanceof AsyncRecyclerAdapter) {
            count = ((AsyncRecyclerAdapter<?>) adapter).getTotalItemCount();
        } else if (adapter != null) {
            count = adapter.getItemCount();
        }

        if (count <= 0) {
            setSpanCount(maxSpanCount);
            return;
        }

        int rows = (count + maxSpanCount - 1) / maxSpanCount;
        setSpanCount((count + rows - 1) / rows);
    }

    @Override
    public int getPaddingLeft() {
        return super.getPaddingLeft() + getUnusedWidth() / 2;
    }

    @Override
    public int getPaddingRight() {
        return super.getPaddingRight() + getUnusedWidth() / 2;
    }

    private int getUnusedWidth() {
        int available = getWidth() - super.getPaddingLeft() - super.getPaddingRight();

        return Math.max(0, available * (maxSpanCount - getSpanCount()) / maxSpanCount);
    }
}
