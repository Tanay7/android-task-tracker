package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import io.github.tanay7.tasks.R;

/** A donut of shares (statuses) with a total in the middle. */
final class DonutChart extends View {

    private int[] values = new int[0], colors = new int[0];
    private String center = "", caption = "";
    private final Paint seg = new Paint(Paint.ANTI_ALIAS_FLAG), track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    DonutChart(Context c) {
        super(c);
        float sw = Ui.dp(c, 16);
        seg.setStyle(Paint.Style.STROKE);
        seg.setStrokeWidth(sw);
        track.set(seg);
        track.setColor(c.getColor(R.color.track));
        big.setColor(c.getColor(R.color.text));
        big.setTypeface(Typo.medium());
        big.setTextAlign(Paint.Align.CENTER);
        small.setColor(c.getColor(R.color.text3));
        small.setTypeface(Typo.regular());
        small.setTextAlign(Paint.Align.CENTER);
    }

    void set(int[] values, int[] colors, String center, String caption) {
        this.values = values;
        this.colors = colors;
        this.center = center;
        this.caption = caption;
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        int size = Math.min(MeasureSpec.getSize(w), Ui.dp(getContext(), 170));
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight());
        float pad = seg.getStrokeWidth() / 2f + 1;
        r.set(pad, pad, s - pad, s - pad);
        int total = 0;
        for (int v : values) total += v;
        c.drawArc(r, 0, 360, false, track);
        if (total > 0) {
            float start = -90, gap = values.length > 1 ? 1.5f : 0;
            for (int i = 0; i < values.length; i++) {
                if (values[i] <= 0) continue;
                float sweep = 360f * values[i] / total;
                seg.setColor(colors[i]);
                c.drawArc(r, start + gap / 2, Math.max(0.5f, sweep - gap), false, seg);
                start += sweep;
            }
        }
        big.setTextSize(s * 0.2f);
        small.setTextSize(s * 0.09f);
        float cy = s / 2f + big.getTextSize() * 0.2f;
        c.drawText(center, s / 2f, cy, big);
        c.drawText(caption, s / 2f, cy + small.getTextSize() * 1.5f, small);
    }
}
