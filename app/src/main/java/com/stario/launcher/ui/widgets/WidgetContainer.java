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

package com.stario.launcher.ui.widgets;

import android.annotation.SuppressLint;
import android.appwidget.AppWidgetHostView;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.GridLayout;
import android.widget.RelativeLayout;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;

import com.stario.launcher.sheet.widgets.Widget;
import com.stario.launcher.ui.Measurements;

@SuppressLint("ViewConstructor")
public class WidgetContainer extends RelativeLayout implements Comparable<WidgetContainer> {
    private static final int MIN_SPAN = 2;
    private static final int MAX_ROWS = 24;
    private static final int CORNER_RADIUS_DP = 24;
    private static final int FRAME_INSET_DP = 4;
    private static final int FRAME_STROKE_DP = 2;
    private static final int HANDLE_RADIUS_DP = 8;
    private static final int HANDLE_TOUCH_DP = 32;
    private static final int BADGE_RADIUS_DP = 18;
    private static final int TARGET_ALPHA = 60;

    private final RectF frame; // bounds the finger asks for
    private final RectF target; // same bounds, snapped to the grid
    private final Paint paint;

    private ResizeListener resizeListener;
    private boolean canStartFromLongPress;
    private boolean isDragging;
    private boolean isTap;
    private boolean isRightHandle;
    private boolean isBottomHandle;
    private float downX;
    private float downY;
    private float gripX;
    private float gripY;
    private int color;
    private int contentColor;

    private final AppWidgetHostView host;
    private final Widget widget;
    private WidgetMap.Cell origin; // top-left

    WidgetContainer(Context context, AppWidgetHostView host, Widget widget, WidgetMap.Cell cell) {
        super(context);

        this.origin = cell;
        this.host = host;
        this.widget = widget;
        this.frame = new RectF();
        this.target = new RectF();
        this.paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        int padding = Measurements.dpToPx(10);
        setPadding(padding, padding, padding, padding);
        setRotation(180);

        addView(host);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();

        if (!(getParent() instanceof WidgetGrid)) {
            throw new RuntimeException("WidgetContainer views can only be children of WidgetGrid");
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);

        GridLayout.LayoutParams params = updateLayoutParams();

        int hostWidth = params.width - getPaddingLeft() - getPaddingRight();
        int hostHeight = params.height - getPaddingTop() - getPaddingBottom();

        if (getMeasuredWidth() > 0 && getMeasuredHeight() > 0) {
            host.updateAppWidgetSize(null,
                    (int) (hostWidth / Measurements.getDensity()),
                    (int) (hostHeight / Measurements.getDensity()),
                    (int) (hostWidth / Measurements.getDensity()),
                    (int) (hostHeight / Measurements.getDensity()));
        }
    }

    public void setEditable(boolean editable) {
        host.setLongClickable(editable);
    }

    private GridLayout.LayoutParams updateLayoutParams() {
        GridLayout.LayoutParams params = (GridLayout.LayoutParams) getLayoutParams();

        int cellSize = ((WidgetGrid) getParent()).getCellSize();

        params.rowSpec = WidgetGrid.spec(origin.row, getSpanHeight());
        params.columnSpec = WidgetGrid.spec(origin.column, getSpanWidth());
        params.width = cellSize * getSpanWidth();
        params.height = cellSize * getSpanHeight();

        setLayoutParams(params);

        return params;
    }

    public int getSpanWidth() {
        return Math.min(widget.width, ((WidgetGrid) getParent()).getColumns());
    }

    public int getSpanHeight() {
        return widget.height;
    }

    public int getPosition() {
        return widget.position;
    }

    public Widget getWidget() {
        return widget;
    }

    public int getOriginRow() {
        return origin.row;
    }

    public int getOriginColumn() {
        return origin.column;
    }

    void updateOrigin(WidgetMap.Cell origin) {
        if (origin != null) {
            this.origin = origin;

            updateLayoutParams();
        }
    }

    @Override
    public int compareTo(@NonNull WidgetContainer container) {
        return widget.compareTo(container.widget);
    }

    /**
     * Shows a frame with a handle in every corner to change the size of the widget.
     *
     * @param color        color of the frame
     * @param contentColor color of anything drawn on top of {@code color}
     */
    public void startResize(@ColorInt int color, @ColorInt int contentColor,
                            @NonNull ResizeListener listener) {
        this.color = color;
        this.contentColor = contentColor;
        this.resizeListener = listener;
        this.canStartFromLongPress = true;
        this.isDragging = false;
        this.isTap = false;

        // Keep the page still if the finger moves on after the long press
        getParent().requestDisallowInterceptTouchEvent(true);

        // Draw the frame above other widgets
        setTranslationZ(1);
        invalidate();
    }

    public void stopResize() {
        resizeListener = null;
        isDragging = false;

        setTranslationZ(0);
        invalidate();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return resizeListener != null;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (resizeListener == null) {
            return super.onTouchEvent(event);
        }

        float x = event.getX();
        float y = event.getY();
        int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                canStartFromLongPress = false;
                isTap = true;
                downX = x;
                downY = y;

                if (isOnHandle(x, y)) {
                    startDrag(x, y);
                }

                break;
            case MotionEvent.ACTION_MOVE:
                if (isDragging) {
                    drag(x, y);
                } else if (isTap) {
                    isTap = Math.hypot(x - downX, y - downY) < slop;
                } else if (canStartFromLongPress) {
                    // The finger was not lifted since the long press
                    canStartFromLongPress = false;
                    startDrag(x, y);
                }

                break;
            case MotionEvent.ACTION_UP:
                canStartFromLongPress = false;

                if (isDragging) {
                    finishDrag();
                } else if (isTap) {
                    isTap = false;
                    resizeListener.onMenuRequested();
                }

                break;
            case MotionEvent.ACTION_CANCEL:
                canStartFromLongPress = false;
                isDragging = false;
                isTap = false;
                invalidate();

                break;
        }

        return true;
    }

    private boolean isOnHandle(float x, float y) {
        int size = Math.min(Measurements.dpToPx(HANDLE_TOUCH_DP),
                Math.min(getWidth(), getHeight()) / 3);

        return (x < size || x > getWidth() - size) &&
                (y < size || y > getHeight() - size);
    }

    private void startDrag(float x, float y) {
        isDragging = true;
        isTap = false;
        isRightHandle = x > getWidth() / 2f;
        isBottomHandle = y > getHeight() / 2f;
        gripX = (isRightHandle ? getWidth() : 0) - x;
        gripY = (isBottomHandle ? getHeight() : 0) - y;

        frame.set(0, 0, getWidth(), getHeight());
        target.set(frame);

        getParent().requestDisallowInterceptTouchEvent(true);
        invalidate();
    }

    private void drag(float x, float y) {
        WidgetGrid grid = (WidgetGrid) getParent();
        float cell = grid.getCellSize();

        if (cell <= 0) {
            return;
        }

        float min = MIN_SPAN * cell;

        // The grid is rotated, its left side is on the right side of the screen
        if (isRightHandle) {
            frame.right = clamp(x + gripX, min, getWidth() + getLeft());
        } else {
            frame.left = clamp(x + gripX, getRight() - grid.getWidth(), getWidth() - min);
        }

        if (isBottomHandle) {
            frame.bottom = clamp(y + gripY, min, MAX_ROWS * cell);
        } else {
            frame.top = clamp(y + gripY, getHeight() - MAX_ROWS * cell, getHeight() - min);
        }

        float width = cell * clamp(Math.round(frame.width() / cell), MIN_SPAN, grid.getColumns());
        float height = cell * clamp(Math.round(frame.height() / cell), MIN_SPAN, MAX_ROWS);

        if (Math.round(width) != Math.round(target.width()) ||
                Math.round(height) != Math.round(target.height())) {
            resizeListener.onStep();
        }

        target.left = isRightHandle ? 0 : getWidth() - width;
        target.right = target.left + width;
        target.top = isBottomHandle ? 0 : getHeight() - height;
        target.bottom = target.top + height;

        invalidate();
    }

    private void finishDrag() {
        WidgetGrid grid = (WidgetGrid) getParent();
        int cell = grid.getCellSize();

        isDragging = false;
        invalidate();

        if (cell <= 0) {
            return;
        }

        int width = Math.round(target.width() / cell);
        int height = Math.round(target.height() / cell);

        if (width != getSpanWidth() || height != getSpanHeight()) {
            // Keep a size that only fits in landscape if just the height changed
            if (width != getSpanWidth()) {
                widget.width = width;
            }

            widget.height = height;

            grid.reorder();
            resizeListener.onResized();
        }
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        super.dispatchDraw(canvas);

        if (resizeListener == null) {
            return;
        }

        float radius = Measurements.dpToPx(CORNER_RADIUS_DP);
        float inset = Measurements.dpToPx(FRAME_INSET_DP);

        if (isDragging) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            paint.setAlpha(TARGET_ALPHA);
            canvas.drawRoundRect(target.left + inset, target.top + inset,
                    target.right - inset, target.bottom - inset, radius, radius, paint);
        } else {
            frame.set(0, 0, getWidth(), getHeight());
        }

        float left = frame.left + inset;
        float top = frame.top + inset;
        float right = frame.right - inset;
        float bottom = frame.bottom - inset;

        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Measurements.dpToPx(FRAME_STROKE_DP));
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint);

        // Put the handles on the rounded corners
        float offset = radius * (1 - (float) Math.sqrt(0.5));
        float handle = Measurements.dpToPx(HANDLE_RADIUS_DP);

        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(left + offset, top + offset, handle, paint);
        canvas.drawCircle(right - offset, top + offset, handle, paint);
        canvas.drawCircle(left + offset, bottom - offset, handle, paint);
        canvas.drawCircle(right - offset, bottom - offset, handle, paint);

        if (!isDragging) {
            drawMenuBadge(canvas);
        }
    }

    private void drawMenuBadge(Canvas canvas) {
        float centerX = getWidth() / 2f;
        float centerY = getHeight() / 2f;
        float badge = Measurements.dpToPx(BADGE_RADIUS_DP);

        canvas.drawCircle(centerX, centerY, badge, paint);

        paint.setColor(contentColor);

        for (int index = -1; index <= 1; index++) {
            canvas.drawCircle(centerX + index * badge * 0.45f, centerY, badge * 0.12f, paint);
        }
    }

    public interface ResizeListener {
        /**
         * The widget was tapped while showing the frame
         */
        void onMenuRequested();

        /**
         * The size changed by at least one cell while dragging
         */
        void onStep();

        /**
         * The new size was applied and should be stored
         */
        void onResized();
    }
}
