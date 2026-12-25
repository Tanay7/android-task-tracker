package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.DragEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Slots;

/** The hours of a day with blocks in them. Tap an hour, or drop a dragged task on it. */
final class HoursView extends ViewGroup {

    interface Minute { void on(int minute); }
    interface Dropped { void on(long task, int minute); }

    static final int HOUR_DP = 64, SNAP = 15, DAY = 24 * 60;
    /** Shorter ones are drawn this long, to be read and hit. */
    private static final int LEAST = 30;

    private final Paint line = new Paint(), text = new Paint(Paint.ANTI_ALIAS_FLAG), now = new Paint(Paint.ANTI_ALIAS_FLAG),
            ghost = new Paint(Paint.ANTI_ALIAS_FLAG), ghostText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final List<int[]> times = new ArrayList<>();
    private List<int[]> slots = new ArrayList<>();
    private final int gutter, hour;
    private int nowMinute = -1, hover = -1;
    private float downY;

    HoursView(Context c, ScrollView scroll, Minute tapped, Dropped dropped) {
        super(c);
        setWillNotDraw(false);
        gutter = Ui.dp(c, 58);
        hour = Ui.dp(c, HOUR_DP);
        line.setColor(c.getColor(R.color.track));
        line.setStrokeWidth(Math.max(1, Ui.dp(c, 1)));
        text.setColor(c.getColor(R.color.text3));
        text.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 11, getResources().getDisplayMetrics()));
        text.setTypeface(Typo.regular());
        now.setColor(c.getColor(R.color.danger));
        now.setStrokeWidth(Ui.dp(c, 2));
        ghost.setColor(Ui.alpha(c.getColor(R.color.primary), 0x55));
        ghostText.set(text);
        ghostText.setColor(c.getColor(R.color.primary));
        ghostText.setTypeface(Typo.medium());
        setOnClickListener(v -> tapped.on(minute(downY) / 30 * 30));
        Dragging.Edge edge = new Dragging.Edge(scroll);
        setOnDragListener((v, e) -> {
            switch (e.getAction()) {
                case DragEvent.ACTION_DRAG_STARTED:
                    return Dragging.ours(e);
                case DragEvent.ACTION_DRAG_LOCATION:
                    hover(snap(e.getY() - Dragging.offset(e)));
                    edge.at(this, e.getY());
                    return true;
                case DragEvent.ACTION_DROP:
                    hover(-1);
                    edge.stop();
                    long task = Dragging.task(e);
                    if (task == 0) return false;
                    dropped.on(task, snap(e.getY() - Dragging.offset(e)));
                    return true;
                case DragEvent.ACTION_DRAG_EXITED:
                case DragEvent.ACTION_DRAG_ENDED:
                    hover(-1);
                    edge.stop();
                    return true;
                default:
                    return true;
            }
        });
    }

    private void hover(int minute) {
        if (hover == minute) return;
        hover = minute;
        invalidate();
    }

    /** The blocks, in order of their start; {@code nowMinute} is -1 on another day than today. */
    void set(List<View> blocks, List<int[]> at, int nowMinute) {
        removeAllViews();
        times.clear();
        for (int[] t : at) {
            int from = Math.min(t[0], DAY - LEAST);
            times.add(new int[]{from, Math.min(DAY, Math.max(from + LEAST, t[1]))});
        }
        slots = Slots.layout(times);
        this.nowMinute = nowMinute;
        for (View b : blocks) addView(b);
        requestLayout();
        invalidate();
    }

    int y(int minute) {
        return top() + minute * hour / 60;
    }

    private int top() {
        return Ui.dp(getContext(), 10);
    }

    private int minute(float y) {
        return Math.max(0, Math.min(DAY - 1, (int) ((y - top()) * 60 / hour)));
    }

    private int snap(float y) {
        return Math.max(0, Math.min(DAY - SNAP, Math.round((y - top()) * 60 / hour / SNAP) * SNAP));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) downY = e.getY();
        return super.onTouchEvent(e);
    }

    @Override
    protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        setMeasuredDimension(width, y(DAY) + top());
        int free = width - gutter;
        for (int i = 0; i < getChildCount(); i++) {
            int[] s = slots.get(i), t = times.get(i);
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(Math.max(1, free / s[1] - gap()), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(y(t[1]) - y(t[0]) - Ui.dp(getContext(), 2), MeasureSpec.EXACTLY));
        }
    }

    private int gap() {
        return Ui.dp(getContext(), 4);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int right, int b) {
        int free = getWidth() - gutter;
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            int x = gutter + free / slots.get(i)[1] * slots.get(i)[0], y = y(times.get(i)[0]) + Ui.dp(getContext(), 1);
            if (rtl) x = getWidth() - x - v.getMeasuredWidth();
            v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float left = rtl ? 0 : gutter - Ui.dp(getContext(), 4), right = rtl ? getWidth() - gutter + Ui.dp(getContext(), 4) : getWidth();
        for (int h = 0; h <= 24; h++) {
            float y = y(h * 60);
            c.drawLine(left, y, right, y, line);
            if (h < 24) label(c, Ui.time(getContext(), h * 60), y, text, rtl);
        }
        if (hover >= 0) {
            r.set(left, y(hover), right, y(Math.min(DAY, hover + LEAST)));
            c.drawRoundRect(r, Ui.dp(getContext(), 8), Ui.dp(getContext(), 8), ghost);
            c.drawText(Ui.time(getContext(), hover), left + Ui.dp(getContext(), 10), y(hover) + ghostText.getTextSize() * 1.6f, ghostText);
        }
    }

    private void label(Canvas c, String s, float y, Paint p, boolean rtl) {
        float w = p.measureText(s), x = gutter - Ui.dp(getContext(), 10) - w;
        c.drawText(s, rtl ? getWidth() - x - w : x, y + p.getTextSize() * 0.36f, p);
    }

    @Override
    protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        if (nowMinute < 0) return;
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float y = y(nowMinute), x = rtl ? getWidth() - gutter : gutter;
        c.drawCircle(x, y, Ui.dp(getContext(), 4), now);
        c.drawLine(x, y, rtl ? 0 : getWidth(), y, now);
    }
}
