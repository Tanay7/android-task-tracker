package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;

/** Tasks as bars from their start to their due date, with arrows from what a task waits for. */
final class TimelineView extends ViewGroup {

    interface Host {
        int color(Model.Task t);
        void open(Model.Task t);
        void shift(long task, int days);
        void accessible(View v, Model.Task t);
    }

    static final int ROW_DP = 44;

    static final class Row {
        final Model.Task task;
        final long from, to;

        Row(Model.Task task) {
            this.task = task;
            long due = task.hasDue() ? task.due : task.start;
            to = due;
            from = task.start == Model.NO_DATE ? due : Math.min(task.start, due);
        }
    }

    private final Host host;
    private final Paint grid = new Paint(), weekend = new Paint(), today = new Paint(Paint.ANTI_ALIAS_FLAG),
            arrow = new Paint(Paint.ANTI_ALIAS_FLAG), arrowHead = new Paint(Paint.ANTI_ALIAS_FLAG), ghost = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();
    private List<Row> rows = new ArrayList<>();
    private long first, last;
    private float day;
    private int hoverRow = -1, hoverShift;

    TimelineView(Context c, ScrollView scroll, Host host) {
        super(c);
        this.host = host;
        setWillNotDraw(false);
        grid.setColor(c.getColor(R.color.track));
        weekend.setColor(Ui.alpha(c.getColor(R.color.track), 0x66));
        today.setColor(c.getColor(R.color.danger));
        today.setStrokeWidth(Ui.dp(c, 1.5f));
        arrow.setColor(c.getColor(R.color.text3));
        arrow.setStyle(Paint.Style.STROKE);
        arrow.setStrokeWidth(Ui.dp(c, 1.5f));
        arrowHead.setColor(c.getColor(R.color.text3));
        ghost.setColor(Ui.alpha(c.getColor(R.color.primary), 0x55));
        Dragging.Edge edge = new Dragging.Edge(scroll);
        setOnDragListener((v, e) -> {
            switch (e.getAction()) {
                case DragEvent.ACTION_DRAG_STARTED:
                    return Dragging.ours(e);
                case DragEvent.ACTION_DRAG_LOCATION:
                    if (e.getLocalState() instanceof float[]) {
                        float[] from = (float[]) e.getLocalState();
                        hoverRow = (int) from[1];
                        hoverShift = Math.round((e.getX() - from[0]) / day);
                        invalidate();
                    }
                    edge.at(this, e.getY());
                    return true;
                case DragEvent.ACTION_DROP: {
                    long task = Dragging.task(e);
                    int shift = e.getLocalState() instanceof float[] ? Math.round((e.getX() - ((float[]) e.getLocalState())[0]) / day) : 0;
                    end(edge);
                    if (task == 0 || shift == 0) return false;
                    host.shift(task, rtl() ? -shift : shift);
                    return true;
                }
                case DragEvent.ACTION_DRAG_EXITED:
                case DragEvent.ACTION_DRAG_ENDED:
                    end(edge);
                    return true;
                default:
                    return true;
            }
        });
    }

    private void end(Dragging.Edge edge) {
        hoverRow = -1;
        edge.stop();
        invalidate();
    }

    private boolean rtl() {
        return getLayoutDirection() == LAYOUT_DIRECTION_RTL;
    }

    void set(List<Row> rows, long first, long last, float dayPx) {
        this.rows = rows;
        this.first = first;
        this.last = last;
        this.day = dayPx;
        removeAllViews();
        for (Row row : rows) addView(bar(row));
        requestLayout();
        invalidate();
    }

    /** The bar with the title in it, or after it when it is short. */
    private View bar(Row row) {
        Context c = getContext();
        Model.Task t = row.task;
        int color = host.color(t), w = width(row);
        TextView v = Kit.single(Kit.text(c, t.title, 13, R.color.text));
        v.setGravity(Gravity.CENTER_VERTICAL);
        boolean fits = v.getPaint().measureText(t.title) + Ui.dp(c, 18) <= w;
        int pad = Ui.dp(c, 8);
        v.setPaddingRelative(fits ? pad : w + Ui.dp(c, 6), 0, pad, 0);
        if (fits) v.setTextColor(Ui.onColor(color));
        v.setBackground(new Bar(color, w, t.subTotal > 0 ? t.subDone / (float) t.subTotal : -1, Ui.dp(c, 8), rtl()));
        if (fits && t.subTotal > 0) v.setTextColor(c.getColor(R.color.text));
        String when = row.from == row.to ? Ui.day(c, row.to) : Ui.day(c, row.from) + " – " + Ui.day(c, row.to);
        v.setMinWidth(w);
        v.setContentDescription(t.title + ", " + when);
        v.setOnClickListener(x -> host.open(t));
        host.accessible(v, t);
        float[] at = {0};
        v.setOnTouchListener((x, e) -> {
            at[0] = e.getX();
            return false;
        });
        v.setOnLongClickListener(x -> {
            Ui.tick(x);
            int index = indexOfChild(x);
            x.startDragAndDrop(new android.content.ClipData(new android.content.ClipDescription("task",
                            new String[]{android.content.ClipDescription.MIMETYPE_TEXT_PLAIN}), new android.content.ClipData.Item(String.valueOf(t.id))),
                    new View.DragShadowBuilder(x), new float[]{x.getLeft() + at[0], index}, 0);
            return true;
        });
        return v;
    }

    private int width(Row row) {
        return Math.max(Ui.dp(getContext(), 14), Math.round((row.to - row.from + 1) * day) - Ui.dp(getContext(), 2));
    }

    int x(long epochDay) {
        return Math.round((epochDay - first) * day);
    }

    private int rowH() {
        return Ui.dp(getContext(), ROW_DP);
    }

    @Override
    protected void onMeasure(int w, int h) {
        int width = Math.max(MeasureSpec.getSize(w), Math.round((last - first + 1) * day));
        if (MeasureSpec.getMode(w) == MeasureSpec.EXACTLY) width = MeasureSpec.getSize(w);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(Math.max(width(rows.get(i)), Ui.dp(getContext(), 360)), MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(rowH() - Ui.dp(getContext(), 10), MeasureSpec.EXACTLY));
        }
        // at least as high as the screen, for the lines
        setMeasuredDimension(width, Math.max(MeasureSpec.getMode(h) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(h) : 0,
                rows.size() * rowH() + Ui.dp(getContext(), 100)));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int right, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            int x = x(rows.get(i).from) + Ui.dp(getContext(), 1), y = i * rowH() + Ui.dp(getContext(), 5);
            if (rtl()) x = getWidth() - x - v.getMeasuredWidth();
            v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        if (day <= 0) return;
        c.save();
        if (rtl()) c.scale(-1, 1, getWidth() / 2f, 0);
        float dp = Ui.dp(getContext(), 1);
        DayOfWeek start = Ui.weekStart(getContext());
        for (long d = first; d <= last; d++) {
            LocalDate date = LocalDate.ofEpochDay(d);
            float x = x(d);
            if (date.getDayOfWeek().getValue() >= 6 && day > 6 * dp) c.drawRect(x, 0, x + day, getHeight(), weekend);
            if (day > 24 * dp || date.getDayOfWeek() == start && day > 6 * dp || date.getDayOfMonth() == 1) c.drawRect(x, 0, x + dp, getHeight(), grid);
        }
        float now = x(Ui.today().toEpochDay()) + day / 2;
        c.drawLine(now, 0, now, getHeight(), today);
        arrows(c, dp);
        if (hoverRow >= 0 && hoverRow < rows.size()) {
            float x = x(rows.get(hoverRow).from) + (rtl() ? -hoverShift : hoverShift) * day, y = hoverRow * rowH();
            r.set(x, y + 5 * dp, x + width(rows.get(hoverRow)), y + rowH() - 5 * dp);
            c.drawRoundRect(r, 8 * dp, 8 * dp, ghost);
        }
        c.restore();
    }

    private void arrows(Canvas c, float dp) {
        Map<Long, Integer> index = new HashMap<>();
        for (int i = 0; i < rows.size(); i++) index.put(rows.get(i).task.id, i);
        for (int i = 0; i < rows.size(); i++) {
            for (Long other : rows.get(i).task.dependsOn) {
                Integer j = index.get(other);
                if (j == null) continue;
                Row a = rows.get(j), b = rows.get(i);
                float x1 = x(a.from) + width(a), y1 = (j + 0.5f) * rowH(), x2 = x(b.from), y2 = (i + 0.5f) * rowH(), turn = x1 + 6 * dp;
                path.rewind();
                path.moveTo(x1, y1);
                if (turn < x2 - 8 * dp) {
                    path.lineTo(turn, y1);
                    path.lineTo(turn, y2);
                } else {
                    // it starts before the other ends: around the front of it
                    float between = i > j ? (j + 1) * rowH() : j * rowH();
                    path.lineTo(turn, y1);
                    path.lineTo(turn, between);
                    path.lineTo(x2 - 10 * dp, between);
                    path.lineTo(x2 - 10 * dp, y2);
                }
                path.lineTo(x2 - 4 * dp, y2);
                c.drawPath(path, arrow);
                path.rewind();
                path.moveTo(x2, y2);
                path.lineTo(x2 - 6 * dp, y2 - 4 * dp);
                path.lineTo(x2 - 6 * dp, y2 + 4 * dp);
                path.close();
                c.drawPath(path, arrowHead);
            }
        }
    }

    /** A rounded bar at the start of a wider view; the finished part of the subtasks is darker. */
    private static final class Bar extends android.graphics.drawable.Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int color, width;
        private final float done, radius;
        private final boolean rtl;
        private final RectF r = new RectF();

        Bar(int color, int width, float done, float radius, boolean rtl) {
            this.color = color;
            this.width = width;
            this.done = done;
            this.radius = radius;
            this.rtl = rtl;
        }

        @Override
        public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            r.set(rtl ? b.right - width : b.left, b.top, rtl ? b.right : b.left + width, b.bottom);
            p.setColor(done < 0 ? color : Ui.alpha(color, 0x55));
            c.drawRoundRect(r, radius, radius, p);
            if (done > 0) {
                p.setColor(Ui.alpha(color, 0x99));
                c.save();
                c.clipRect(rtl ? r.right - width * done : r.left, r.top, rtl ? r.right : r.left + width * done, r.bottom);
                c.drawRoundRect(r, radius, radius, p);
                c.restore();
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(android.graphics.ColorFilter f) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** The months, and the days or weeks, above the bars. */
    static final class Head extends View {
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG), bold = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int todayColor, color;
        private long first, last;
        private float day;

        Head(Context c) {
            super(c);
            color = c.getColor(R.color.text3);
            todayColor = c.getColor(R.color.primary);
            float sp = getResources().getDisplayMetrics().scaledDensity;
            text.setTextSize(11 * sp);
            text.setTypeface(Typo.regular());
            bold.setTextSize(13 * sp);
            bold.setTypeface(Typo.medium());
            bold.setColor(c.getColor(R.color.text2));
        }

        void set(long first, long last, float day) {
            this.first = first;
            this.last = last;
            this.day = day;
            requestLayout();
            invalidate();
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(Math.round((last - first + 1) * day), Math.round(bold.getTextSize() * 1.5f + text.getTextSize() * 1.7f));
        }

        @Override
        protected void onDraw(Canvas c) {
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            float dp = Ui.dp(getContext(), 1), top = bold.getTextSize() * 1.1f, low = top + text.getTextSize() * 1.6f;
            DateTimeFormatter month = DateTimeFormatter.ofPattern(day > 10 * dp ? "LLLL yyyy" : "LLL yy", Locale.getDefault());
            DayOfWeek start = Ui.weekStart(getContext());
            long today = Ui.today().toEpochDay();
            for (long d = first; d <= last; d++) {
                LocalDate date = LocalDate.ofEpochDay(d);
                float x = (d - first) * day;
                if (date.getDayOfMonth() == 1 || d == first && date.getDayOfMonth() < 20) draw(c, date.format(month), x + 4 * dp, top, bold, rtl);
                text.setColor(d == today ? todayColor : color);
                String n = String.valueOf(date.getDayOfMonth());
                if (day > 24 * dp) {
                    n = Ui.weekdayNarrow(date.getDayOfWeek()) + " " + n;
                    draw(c, n, x + (day - text.measureText(n)) / 2, low, text, rtl);
                } else if (date.getDayOfWeek() == start && day > 6 * dp) {
                    draw(c, n, x + 3 * dp, low, text, rtl);
                }
            }
        }

        private void draw(Canvas c, String s, float x, float y, Paint p, boolean rtl) {
            c.drawText(s, rtl ? getWidth() - x - p.measureText(s) : x, y, p);
        }
    }
}
