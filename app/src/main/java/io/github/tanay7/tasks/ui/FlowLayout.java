package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Lays children out left to right, wrapping onto new lines (chips, tags). Right-to-left aware. */
final class FlowLayout extends ViewGroup {

    int gap;

    FlowLayout(Context c) {
        super(c);
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int max = MeasureSpec.getSize(wSpec) - getPaddingLeft() - getPaddingRight();
        boolean unbounded = MeasureSpec.getMode(wSpec) == MeasureSpec.UNSPECIFIED;
        int x = 0, y = 0, lineH = 0, widest = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View ch = getChildAt(i);
            if (ch.getVisibility() == GONE) continue;
            measureChild(ch, MeasureSpec.makeMeasureSpec(Math.max(0, max), unbounded ? MeasureSpec.UNSPECIFIED : MeasureSpec.AT_MOST), hSpec);
            int w = ch.getMeasuredWidth(), h = ch.getMeasuredHeight();
            if (!unbounded && x > 0 && x + w > max) {
                x = 0;
                y += lineH + gap;
                lineH = 0;
            }
            x += w + gap;
            widest = Math.max(widest, x - gap);
            lineH = Math.max(lineH, h);
        }
        int width = unbounded ? widest + getPaddingLeft() + getPaddingRight() : MeasureSpec.getSize(wSpec);
        setMeasuredDimension(width, resolveSize(y + lineH + getPaddingTop() + getPaddingBottom(), hSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int max = r - l - getPaddingLeft() - getPaddingRight();
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        int x = 0, y = getPaddingTop(), lineH = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View ch = getChildAt(i);
            if (ch.getVisibility() == GONE) continue;
            int w = ch.getMeasuredWidth(), h = ch.getMeasuredHeight();
            if (x > 0 && x + w > max) {
                x = 0;
                y += lineH + gap;
                lineH = 0;
            }
            int left = rtl ? r - l - getPaddingRight() - x - w : getPaddingLeft() + x;
            ch.layout(left, y, left + w, y + h);
            x += w + gap;
            lineH = Math.max(lineH, h);
        }
    }
}
