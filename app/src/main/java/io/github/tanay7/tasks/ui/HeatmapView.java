package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;

import io.github.tanay7.tasks.R;

/** Completions per day, one column per week (most recent on the right), like a contribution graph. */
final class HeatmapView extends View {

    private Map<Long, Integer> counts;
    private LocalDate today = LocalDate.now();
    private DayOfWeek weekStart = DayOfWeek.MONDAY;
    private final Paint cell = new Paint(Paint.ANTI_ALIAS_FLAG), label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final int empty;
    private int base;

    HeatmapView(Context c) {
        super(c);
        base = c.getColor(R.color.success);
        empty = c.getColor(R.color.track);
        label.setColor(c.getColor(R.color.text3));
        label.setTextSize(Ui.dp(c, 10));
        label.setTypeface(Typo.regular());
    }

    void color(int color) {
        base = color;
    }

    void set(Map<Long, Integer> counts, LocalDate today, DayOfWeek weekStart) {
        this.counts = counts;
        this.today = today;
        this.weekStart = weekStart;
        int total = 0;
        for (int v : counts.values()) total += v;
        setContentDescription(getContext().getString(R.string.stats_heatmap_desc, total));
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        float labelW = Ui.dp(getContext(), 18);
        int weeks = weeks(width);
        float size = (width - labelW) / weeks;
        setMeasuredDimension(width, (int) (size * 7 + label.getTextSize() * 1.6f));
    }

    private int weeks(int width) {
        // cells of about 16dp, between 8 and 53 weeks
        return Math.max(8, Math.min(53, (int) ((width - Ui.dp(getContext(), 18)) / Ui.dp(getContext(), 16))));
    }

    @Override
    protected void onDraw(Canvas c) {
        if (counts == null) return;
        float labelW = Ui.dp(getContext(), 18);
        int weeks = weeks(getWidth());
        float size = (getWidth() - labelW) / weeks, gap = Math.max(2, size * 0.16f), rad = size * 0.22f;
        int max = 1;
        for (int v : counts.values()) max = Math.max(max, v);
        LocalDate lastWeek = today.with(TemporalAdjusters.previousOrSame(weekStart));
        LocalDate first = lastWeek.minusWeeks(weeks - 1);
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        for (int row = 0; row < 7; row += 2) {
            String d = Ui.weekdayNarrow(weekStart.plus(row));
            float x = rtl ? getWidth() - labelW + 2 : 0;
            c.drawText(d, x, row * size + size * 0.72f, label);
        }
        int lastMonth = -1;
        for (int w = 0; w < weeks; w++) {
            LocalDate col = first.plusWeeks(w);
            float x = rtl ? getWidth() - labelW - (w + 1) * size : labelW + w * size;
            if (col.getMonthValue() != lastMonth && col.getDayOfMonth() <= 7 && w < weeks - 1) {
                c.drawText(col.format(java.time.format.DateTimeFormatter.ofPattern("MMM")), x, 7 * size + label.getTextSize() * 1.3f, label);
                lastMonth = col.getMonthValue();
            }
            for (int d = 0; d < 7; d++) {
                LocalDate day = col.plusDays(d);
                if (day.isAfter(today)) continue;
                Integer v = counts.get(day.toEpochDay());
                int n = v == null ? 0 : v;
                if (n == 0) cell.setColor(empty);
                else cell.setColor(Ui.alpha(base, 70 + (int) (185f * n / max)));
                r.set(x + gap / 2, d * size + gap / 2, x + size - gap / 2, (d + 1) * size - gap / 2);
                c.drawRoundRect(r, rad, rad, cell);
            }
        }
    }
}
