package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/**
 * Cards in columns: one on phones, two or three on tablets, foldables and landscape (each card
 * goes to the shortest column). Children tagged {@link #WIDE} span every column.
 */
final class Grid extends ViewGroup {

    static final Object WIDE = new Object();

    private final int gap;
    private final int minColumnDp, most;
    private int[] tops = new int[0];

    Grid(Context c, int minColumnDp) {
        this(c, minColumnDp, 3);
    }

    Grid(Context c, int minColumnDp, int most) {
        super(c);
        this.most = most;
        gap = Ui.dp(c, 12);
        this.minColumnDp = minColumnDp;
    }

    static void wide(View v) {
        v.setTag(io.github.tanay7.tasks.R.id.grid_wide, WIDE);
    }

    private static boolean isWide(View v) {
        return v.getTag(io.github.tanay7.tasks.R.id.grid_wide) == WIDE;
    }

    int columns(int width) {
        int colPx = Ui.dp(getContext(), minColumnDp);
        return Math.max(1, Math.min(most, (width + gap) / (colPx + gap)));
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int width = MeasureSpec.getSize(wSpec);
        int inner = width - getPaddingLeft() - getPaddingRight();
        int n = columns(inner);
        int colW = (inner - gap * (n - 1)) / n;
        int[] heights = new int[n];
        tops = new int[getChildCount()];
        int[] colOf = new int[getChildCount()];
        for (int i = 0; i < getChildCount(); i++) {
            View ch = getChildAt(i);
            if (ch.getVisibility() == GONE) continue;
            if (isWide(ch) || n == 1) {
                int top = max(heights);
                ch.measure(MeasureSpec.makeMeasureSpec(inner, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                tops[i] = top;
                colOf[i] = -1;
                int bottom = top + ch.getMeasuredHeight() + gap;
                for (int k = 0; k < n; k++) heights[k] = bottom;
            } else {
                int col = shortest(heights);
                ch.measure(MeasureSpec.makeMeasureSpec(colW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                tops[i] = heights[col];
                colOf[i] = col;
                heights[col] += ch.getMeasuredHeight() + gap;
            }
        }
        cols = colOf;
        colWidth = colW;
        int h = max(heights) - (getChildCount() > 0 ? gap : 0) + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(width, resolveSize(Math.max(h, getPaddingTop() + getPaddingBottom()), hSpec));
    }

    private int[] cols = new int[0];
    private int colWidth;

    private static int shortest(int[] h) {
        int best = 0;
        for (int i = 1; i < h.length; i++) if (h[i] < h[best]) best = i;
        return best;
    }

    private static int max(int[] h) {
        int m = 0;
        for (int v : h) m = Math.max(m, v);
        return m;
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        int inner = r - l - getPaddingLeft() - getPaddingRight();
        for (int i = 0; i < getChildCount() && i < tops.length; i++) {
            View ch = getChildAt(i);
            if (ch.getVisibility() == GONE) continue;
            int x = cols[i] < 0 ? 0 : cols[i] * (colWidth + gap);
            int w = ch.getMeasuredWidth();
            int left = rtl ? getPaddingLeft() + inner - x - w : getPaddingLeft() + x;
            int top = getPaddingTop() + tops[i];
            ch.layout(left, top, left + w, top + ch.getMeasuredHeight());
        }
    }
}
