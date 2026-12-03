package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import io.github.tanay7.tasks.R;

/**
 * Vertical bars with labels under some of them; an optional second series is drawn beside the
 * first (created vs completed). Labels that would overlap are thinned out.
 */
final class BarChart extends View {

    private int[] a = new int[0], b;
    private String[] labels = new String[0];
    private final Paint pa = new Paint(Paint.ANTI_ALIAS_FLAG), pb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG), grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint value = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private int highlight = -1;

    BarChart(Context c, int colorA, int colorB) {
        super(c);
        pa.setColor(colorA);
        pb.setColor(colorB);
        text.setColor(c.getColor(R.color.text3));
        text.setTextSize(Ui.dp(c, 10.5f));
        text.setTypeface(Typo.regular());
        text.setTextAlign(Paint.Align.CENTER);
        value.set(text);
        value.setColor(c.getColor(R.color.text2));
        grid.setColor(c.getColor(R.color.outline));
        grid.setStrokeWidth(Math.max(1, Ui.dp(c, 0.7f)));
        setLayoutParams(Kit.lp(Kit.MATCH, Ui.dp(c, 150)));
    }

    /** @param highlight index drawn in full colour while the others are lighter (-1 = none) */
    void set(int[] a, int[] b, String[] labels, int highlight) {
        this.a = a;
        this.b = b;
        this.labels = labels;
        this.highlight = highlight;
        StringBuilder d = new StringBuilder();
        for (int i = 0; i < a.length; i++) {
            if (a[i] == 0 && (b == null || b[i] == 0)) continue;
            if (d.length() > 0) d.append(", ");
            d.append(labels[i]).append(": ").append(a[i]);
            if (b != null) d.append(" / ").append(b[i]);
        }
        setContentDescription(d.toString());
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int n = a.length;
        if (n == 0) return;
        float w = getWidth(), h = getHeight();
        float labelH = text.getTextSize() * 1.8f, top = text.getTextSize() * 1.4f;
        float chartH = h - labelH - top;
        int max = 1;
        for (int i = 0; i < n; i++) {
            max = Math.max(max, a[i]);
            if (b != null) max = Math.max(max, b[i]);
        }
        c.drawLine(0, top + chartH, w, top + chartH, grid);
        float slot = w / n;
        float barW = Math.max(2, Math.min(slot * (b == null ? 0.62f : 0.36f), Ui.dp(getContext(), 22)));
        float rad = Math.min(barW / 2, Ui.dp(getContext(), 4));
        float labelW = text.measureText("00 Mmm") * 0.9f;
        int every = Math.max(1, (int) Math.ceil(labelW / slot));
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        for (int k = 0; k < n; k++) {
            int i = rtl ? n - 1 - k : k;
            float cx = slot * k + slot / 2;
            int alpha = highlight < 0 || highlight == i ? 255 : 150;
            drawBar(c, b == null ? cx - barW / 2 : cx - barW - 1, barW, a[i], max, top, chartH, rad, pa, alpha);
            if (b != null) drawBar(c, cx + 1, barW, b[i], max, top, chartH, rad, pb, alpha);
            if ((n - 1 - i) % every == 0 && i < labels.length) {
                c.drawText(labels[i], cx, h - text.getTextSize() * 0.5f, text);
            }
            if (n <= 14 && a[i] > 0 && b == null) {
                c.drawText(String.valueOf(a[i]), cx, top + chartH - chartH * a[i] / max - value.getTextSize() * 0.4f, value);
            }
        }
    }

    private void drawBar(Canvas c, float x, float bw, int v, int max, float top, float chartH, float rad, Paint p, int alpha) {
        if (v <= 0) return;
        float bh = Math.max(Ui.dp(getContext(), 2), chartH * v / max);
        r.set(x, top + chartH - bh, x + bw, top + chartH);
        p.setAlpha(alpha);
        c.drawRoundRect(r, rad, rad, p);
    }
}
