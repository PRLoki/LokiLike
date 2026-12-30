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

package com.stario.launcher.ui.common.text;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.RectF;
import android.text.Layout;
import android.text.Spanned;
import android.text.style.ClickableSpan;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

/**
 * Text whose links can be tapped. Every touch that does not start
 * on a link is left to the views behind the text.
 */
public class ClickableSpanTextView extends AppCompatTextView {
    private final GestureDetector detector;
    private final RectF lineBounds;

    private OnSpanClickListener listener;
    private ClickableSpan touchedLink;

    public ClickableSpanTextView(@NonNull Context context) {
        this(context, null);
    }

    public ClickableSpanTextView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, android.R.attr.textViewStyle);
    }

    public ClickableSpanTextView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        lineBounds = new RectF();
        // The detector already tells a tap from a long press and from scrolling
        detector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapUp(@NonNull MotionEvent event) {
                if (listener == null || touchedLink == null) {
                    return false;
                }

                listener.onSpanClick(ClickableSpanTextView.this, touchedLink);

                return true;
            }
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            touchedLink = getLinkAt(event.getX(), event.getY());
        }

        if (touchedLink == null) {
            return super.onTouchEvent(event);
        }

        detector.onTouchEvent(event);

        return true;
    }

    @Nullable
    private ClickableSpan getLinkAt(float x, float y) {
        Layout layout = getLayout();
        CharSequence text = getText();

        if (layout == null || !(text instanceof Spanned)) {
            return null;
        }

        float textX = x - getTotalPaddingLeft() + getScrollX();
        float textY = y - getTotalPaddingTop() + getScrollY();
        int line = layout.getLineForVertical((int) textY);

        lineBounds.set(layout.getLineLeft(line), layout.getLineTop(line),
                layout.getLineRight(line), layout.getLineBottom(line));
        if (!lineBounds.contains(textX, textY)) {
            return null;
        }

        int offset = layout.getOffsetForHorizontal(line, textX);
        ClickableSpan[] links = ((Spanned) text).getSpans(offset, offset, ClickableSpan.class);

        return links.length == 0 ? null : links[0];
    }

    public void setOnSpanClickListener(@Nullable OnSpanClickListener listener) {
        this.listener = listener;
    }

    public interface OnSpanClickListener {
        void onSpanClick(@NonNull ClickableSpanTextView view, @NonNull ClickableSpan span);
    }
}
