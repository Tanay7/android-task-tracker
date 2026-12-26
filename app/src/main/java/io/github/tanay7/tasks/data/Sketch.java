package io.github.tanay7.tasks.data;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.StringTokenizer;

/**
 * A drawing as the lines it was made of, so that it can be gone on with later. The sheet has its own
 * units: the drawing stays the same on every screen.
 */
public final class Sketch {

    public static final int PEN = 0, MARKER = 1, ERASER = 2, LINE = 3, BOX = 4, OVAL = 5;
    /** "Start over": what came before it is gone, until it is undone. */
    public static final int CLEAR = 6;
    public static final int PLAIN = 0, LINED = 1, SQUARED = 2, DOTTED = 3;
    /** The short and the long side of a sheet. */
    public static final int SHORT = 1200, LONG = 2000;
    /** What is written into the file; a file from a later version of the app isn't read. */
    private static final int VERSION = 1;
    private static final int MARKER_ALPHA = 0x5A, PAPER_LINE = 0xFFC7D5EA, STEP = 60;

    public static final class Stroke {
        public int tool, color;
        public float width;
        /** x, y and how much of the width (a pen pressed harder draws wider) for each point. */
        private float[] at = new float[48];
        private int size;

        public Stroke(int tool, int color, float width) {
            this.tool = tool;
            this.color = color;
            this.width = width;
        }

        public void add(float x, float y, float part) {
            if (size + 3 > at.length) at = Arrays.copyOf(at, at.length * 2);
            at[size++] = x;
            at[size++] = y;
            at[size++] = part;
        }

        public int points() {
            return size / 3;
        }

        public float x(int i) {
            return at[i * 3];
        }

        public float y(int i) {
            return at[i * 3 + 1];
        }

        public float part(int i) {
            return at[i * 3 + 2];
        }

        private boolean even() {
            for (int i = 1; i < points(); i++) if (part(i) != part(0)) return false;
            return true;
        }

        public boolean shape() {
            return tool >= LINE && tool <= OVAL;
        }
    }

    public int w = SHORT, h = LONG, paper = PLAIN;
    public final List<Stroke> strokes = new ArrayList<>();

    /** Nothing is on the sheet. */
    public boolean empty() {
        for (int i = first(); i < strokes.size(); i++) if (strokes.get(i).tool != ERASER) return false;
        return true;
    }

    /** The first line after the last "start over". */
    private int first() {
        for (int i = strokes.size() - 1; i >= 0; i--) if (strokes.get(i).tool == CLEAR) return i + 1;
        return 0;
    }

    // ================================================================ as text

    public String json() {
        try {
            JSONArray all = new JSONArray();
            for (Stroke s : strokes) {
                StringBuilder b = new StringBuilder(s.size * 5);
                for (int i = 0; i < s.points(); i++) {
                    if (i > 0) b.append(' ');
                    b.append(Math.round(s.x(i) * 10)).append(' ').append(Math.round(s.y(i) * 10)).append(' ').append(Math.round(s.part(i) * 100));
                }
                all.put(new JSONArray().put(s.tool).put(s.color).put(Math.round(s.width * 10)).put(b.toString()));
            }
            return new JSONObject().put("version", VERSION).put("w", w).put("h", h).put("paper", paper).put("strokes", all).toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** From {@link #json}; null when it is something else, or broken. */
    public static Sketch read(String json) {
        try {
            JSONObject o = new JSONObject(json);
            if (o.getInt("version") > VERSION) return null;
            Sketch k = new Sketch();
            k.w = o.getInt("w");
            k.h = o.getInt("h");
            if (k.w < 100 || k.h < 100 || k.w > 2 * LONG || k.h > 2 * LONG) return null;
            k.paper = Math.max(PLAIN, Math.min(DOTTED, o.optInt("paper")));
            JSONArray all = o.getJSONArray("strokes");
            for (int i = 0; i < all.length(); i++) {
                JSONArray a = all.getJSONArray(i);
                Stroke s = new Stroke(a.getInt(0), a.getInt(1), a.getInt(2) / 10f);
                StringTokenizer t = new StringTokenizer(a.getString(3), " ");
                while (t.hasMoreTokens()) {
                    s.add(Integer.parseInt(t.nextToken()) / 10f, Integer.parseInt(t.nextToken()) / 10f, Integer.parseInt(t.nextToken()) / 100f);
                }
                if (s.tool >= PEN && s.tool <= CLEAR && (s.tool == CLEAR || s.points() > 0)) k.strokes.add(s);
            }
            return k;
        } catch (JSONException | NumberFormatException | java.util.NoSuchElementException e) {
            return null;
        }
    }

    // ================================================================ as a picture

    /** The whole sheet; recycle it after use. */
    public Bitmap picture() {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        paper(c);
        // the eraser takes away lines, not the paper under them
        c.saveLayer(0, 0, w, h, null);
        lines(c);
        c.restore();
        return b;
    }

    /** The empty sheet. */
    public void paper(Canvas c) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        c.drawRect(0, 0, w, h, p);
        p.setColor(PAPER_LINE);
        p.setStrokeWidth(paper == DOTTED ? 6 : 2);
        p.setStrokeCap(Paint.Cap.ROUND);
        if (paper == LINED) {
            for (int y = 2 * STEP; y < h; y += STEP + STEP / 3) c.drawLine(0, y, w, y, p);
        } else if (paper == SQUARED) {
            for (int y = STEP; y < h; y += STEP) c.drawLine(0, y, w, y, p);
            for (int x = STEP; x < w; x += STEP) c.drawLine(x, 0, x, h, p);
        } else if (paper == DOTTED) {
            float[] dots = new float[((w - 1) / STEP) * ((h - 1) / STEP) * 2];
            int n = 0;
            for (int y = STEP; y < h; y += STEP) for (int x = STEP; x < w; x += STEP) {
                dots[n++] = x;
                dots[n++] = y;
            }
            c.drawPoints(dots, 0, n, p);
        }
    }

    /** Everything drawn, on a canvas (or layer) that is empty: the eraser clears it. */
    public void lines(Canvas c) {
        for (int i = first(); i < strokes.size(); i++) line(c, strokes.get(i));
    }

    public static void line(Canvas c, Stroke s) {
        int n = s.points();
        if (n == 0) return;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(s.color);
        p.setStrokeWidth(s.width);
        if (s.tool == MARKER) p.setAlpha(MARKER_ALPHA);
        if (s.tool == ERASER) p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        if (s.shape()) {
            float x = s.x(0), y = s.y(0), x2 = s.x(n - 1), y2 = s.y(n - 1);
            RectF r = new RectF(Math.min(x, x2), Math.min(y, y2), Math.max(x, x2), Math.max(y, y2));
            // a tap is a dot
            if (s.tool == LINE || r.isEmpty()) c.drawLine(x, y, x2 + 0.1f, y2, p);
            else if (s.tool == BOX) c.drawRect(r, p);
            else c.drawOval(r, p);
            return;
        }
        // smooth: each point bends the line towards the middle of the next piece
        Path path = new Path();
        if (s.even()) {
            p.setStrokeWidth(s.width * s.part(0));
            path.moveTo(s.x(0), s.y(0));
            for (int i = 1; i < n; i++) path.quadTo(s.x(i - 1), s.y(i - 1), (s.x(i - 1) + s.x(i)) / 2, (s.y(i - 1) + s.y(i)) / 2);
            path.lineTo(s.x(n - 1) + 0.1f, s.y(n - 1));
            c.drawPath(path, p);
            return;
        }
        float fromX = s.x(0), fromY = s.y(0);
        for (int i = 1; i <= n; i++) {
            // the last piece ends in the last point
            float toX = i == n ? s.x(n - 1) + 0.1f : (s.x(i - 1) + s.x(i)) / 2, toY = i == n ? s.y(n - 1) : (s.y(i - 1) + s.y(i)) / 2;
            path.rewind();
            path.moveTo(fromX, fromY);
            path.quadTo(s.x(i - 1), s.y(i - 1), toX, toY);
            p.setStrokeWidth(s.width * s.part(i - 1));
            c.drawPath(path, p);
            fromX = toX;
            fromY = toY;
        }
    }
}
