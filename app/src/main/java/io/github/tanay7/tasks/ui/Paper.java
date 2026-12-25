package io.github.tanay7.tasks.ui;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.util.Locale;

/** Lays out headings, text and tasks on pages: of a PDF file, for the printer, or as a picture on the screen. */
final class Paper {

    /** Where the pages go; sizes are in points (1/72 inch). */
    interface Pages {
        /** A new page to draw on; null when it isn't wanted (it is counted all the same). */
        Canvas start(int number);

        void end(int number);
    }

    static final int INK = 0xFF111827, SOFT = 0xFF4B5563, PALE = 0xFF9CA3AF, LINE = 0xFFE5E7EB, BLUE = 0xFF2563EB, GREEN = 0xFF16A34A, RED = 0xFFDC2626;
    private static final int FOOT = 26;

    private final Pages out;
    private final int width, height, margin;
    private final String footer;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Canvas canvas;
    private int page;
    private float y;

    Paper(Pages out, int width, int height, String footer) {
        this.out = out;
        this.width = width;
        this.height = height;
        this.footer = footer;
        margin = Math.max(18, Math.min(width, height) / 13);
        next();
    }

    /** A4, or Letter where that is what printers have. */
    static int[] size() {
        String c = Locale.getDefault().getCountry();
        return "US CA MX PH CL CO VE".contains(c) && c.length() == 2 ? new int[]{612, 792} : new int[]{595, 842};
    }

    private int bottom() {
        return height - margin - FOOT;
    }

    private void next() {
        if (page > 0) end();
        page++;
        canvas = out.start(page);
        y = margin;
    }

    private void end() {
        if (canvas != null) {
            TextPaint p = text(9, PALE, false);
            canvas.drawText(footer, margin, height - margin, p);
            String n = String.valueOf(page);
            canvas.drawText(n, width - margin - p.measureText(n), height - margin, p);
        }
        out.end(page);
        canvas = null;
    }

    /** Ends the last page; returns how many there are. */
    int finish() {
        end();
        return page;
    }

    /** Goes to a new page when there isn't this much room left. */
    private void need(float h) {
        if (y + h > bottom() && y > margin) next();
    }

    void space(float h) {
        y = Math.min(bottom(), y + h);
    }

    private static TextPaint text(float size, int color, boolean bold) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTextSize(size);
        p.setColor(color);
        p.setTypeface(bold ? Typeface.create(Typeface.DEFAULT, Typeface.BOLD) : Typeface.DEFAULT);
        return p;
    }

    private static StaticLayout layout(CharSequence s, TextPaint p, float w) {
        return StaticLayout.Builder.obtain(s, 0, s.length(), p, Math.max(20, (int) w)).setLineSpacing(0, 1.15f)
                .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE).setIncludePad(false).build();
    }

    /** Draws it from the left edge given, over as many pages as it takes. */
    private void flow(StaticLayout l, float x) {
        int line = 0;
        while (line < l.getLineCount()) {
            float room = bottom() - y;
            int last = line;
            while (last < l.getLineCount() && l.getLineBottom(last) - l.getLineTop(line) <= room) last++;
            if (last == line) {
                if (y > margin) {
                    next();
                    continue;
                }
                // a line higher than the page: as much of it as there is room for
                last++;
            }
            int top = l.getLineTop(line), end = l.getLineBottom(last - 1);
            if (canvas != null) {
                canvas.save();
                canvas.translate(x, y - top);
                canvas.clipRect(0, top, l.getWidth(), end);
                l.draw(canvas);
                canvas.restore();
            }
            y += end - top;
            line = last;
            if (line < l.getLineCount()) next();
        }
    }

    void title(String s, String sub) {
        flow(layout(s, text(22, INK, true), width - 2 * margin), margin);
        space(3);
        if (!sub.isEmpty()) flow(layout(sub, text(10.5f, SOFT, false), width - 2 * margin), margin);
        space(12);
    }

    void heading(String s) {
        space(10);
        StaticLayout l = layout(s, text(13, BLUE, true), width - 2 * margin);
        // never alone at the end of a page
        need(l.getHeight() + 40);
        flow(l, margin);
        space(3);
        line(LINE);
        space(6);
    }

    private void line(int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.8f);
        paint.setColor(color);
        if (canvas != null) canvas.drawLine(margin, y, width - margin, y, paint);
    }

    void text(String s) {
        text(s, 10.5f, INK);
    }

    void small(String s) {
        text(s, 9.5f, SOFT);
    }

    private void text(String s, float size, int color) {
        if (!s.isEmpty()) flow(layout(s, text(size, color, false), width - 2 * margin), margin);
        space(4);
    }

    void bar(float part, int color) {
        need(12);
        if (canvas != null) {
            paint.setStyle(Paint.Style.FILL);
            RectF r = new RectF(margin, y, width - margin, y + 6);
            paint.setColor(LINE);
            canvas.drawRoundRect(r, 3, 3, paint);
            r.right = r.left + (r.width()) * Math.max(0, Math.min(1, part));
            paint.setColor(color);
            if (part > 0) canvas.drawRoundRect(r, 3, 3, paint);
        }
        space(14);
    }

    /** Figures next to each other: value, name, value, name… */
    void figures(String... valuesAndNames) {
        int n = valuesAndNames.length / 2;
        float w = (width - 2f * margin) / Math.max(1, n);
        need(40);
        for (int i = 0; i < n && canvas != null; i++) {
            float x = margin + i * w;
            canvas.drawText(cut(valuesAndNames[2 * i], text(17, INK, true), w - 6), x, y + 17, text(17, INK, true));
            canvas.drawText(cut(valuesAndNames[2 * i + 1], text(9.5f, SOFT, false), w - 6), x, y + 31, text(9.5f, SOFT, false));
        }
        space(42);
    }

    private static String cut(String s, TextPaint p, float w) {
        return android.text.TextUtils.ellipsize(s, p, w, android.text.TextUtils.TruncateAt.END).toString();
    }

    /** A box to tick with its text, what else there is to say under it, and something at the right edge. */
    void item(boolean done, int color, String title, String about, String right, int indent) {
        float x = margin + indent * 18, size = indent > 0 ? 8.5f : 10;
        TextPaint r = text(10.5f, INK, false);
        float rightWidth = right.isEmpty() ? 0 : r.measureText(right) + 10;
        StaticLayout t = layout(title, text(indent > 0 ? 10 : 11.5f, done ? SOFT : INK, false), width - margin - x - 18 - rightWidth);
        StaticLayout a = about.isEmpty() ? null : layout(about, text(9, SOFT, false), width - margin - x - 18);
        // the box, the first lines and what is under them stay together
        need(Math.min(90, t.getHeight() + (a == null ? 0 : a.getHeight() + 2)));
        if (canvas != null) {
            box(x, y + t.getLineBottom(0) / 2f - size / 2, size, done, color);
            if (!right.isEmpty()) canvas.drawText(right, width - margin - rightWidth + 10, y + t.getLineBaseline(0), r);
        }
        flow(t, x + 18);
        if (a != null) {
            space(1);
            flow(a, x + 18);
        }
        space(indent > 0 ? 3 : 7);
    }

    private void box(float x, float top, float size, boolean done, int color) {
        RectF r = new RectF(x, top, x + size, top + size);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.1f);
        paint.setColor(done ? GREEN : color);
        canvas.drawRoundRect(r, 2, 2, paint);
        if (!done) return;
        Path tick = new Path();
        tick.moveTo(x + size * 0.22f, top + size * 0.52f);
        tick.lineTo(x + size * 0.42f, top + size * 0.73f);
        tick.lineTo(x + size * 0.8f, top + size * 0.27f);
        paint.setStrokeWidth(1.4f);
        canvas.drawPath(tick, paint);
    }

    /** A name with a value at the right edge and a bar under it. */
    void measure(String name, String value, float part, int color) {
        TextPaint v = text(10, SOFT, false);
        float w = v.measureText(value) + 12;
        StaticLayout t = layout(name, text(11.5f, INK, false), width - 2 * margin - w);
        need(t.getHeight() + 18);
        if (canvas != null) canvas.drawText(value, width - margin - w + 12, y + t.getLineBaseline(0), v);
        flow(t, margin);
        space(4);
        bar(part, color);
    }
}
