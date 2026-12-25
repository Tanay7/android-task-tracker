package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.github.tanay7.tasks.R;

/** A sheet of paper to draw or write on with a finger or a pen. The picture goes to the task or note that asked. */
public class DrawActivity extends BaseActivity {

    private static final String EXTRA_FILE = "drawing";
    /** The sheet, in its own units: the drawing stays the same when the screen turns or folds. */
    private static final int SHEET_W = 1200, SHEET_H = 2000;
    private static final int[] COLORS = {0xFF111827, 0xFFDC2626, 0xFF2563EB, 0xFF16A34A, 0xFFF59E0B, 0xFF9333EA, Color.WHITE};
    private static final int[] SIZES = {5, 12, 28};

    static final class Stroke {
        int color;
        float width;
        final List<Float> points = new ArrayList<>();
    }

    /** What is drawn, in order; what was undone can be redone. */
    static final class Drawing {
        final List<Stroke> strokes = new ArrayList<>(), undone = new ArrayList<>();
        int color = COLORS[0], size = 1;
    }

    private Drawing drawing;
    private Sheet sheet;
    private LinearLayout tools;

    /** The picture that was drawn, from the result. */
    static File result(Context c, Intent data) {
        String name = data.getStringExtra(EXTRA_FILE);
        if (name == null || !name.matches("drawing-[a-f0-9-]{36}\\.png")) return null;
        File f = new File(c.getCacheDir(), name);
        return f.isFile() ? f : null;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Object kept = getLastNonConfigurationInstance();
        drawing = kept instanceof Drawing ? (Drawing) kept : new Drawing();
        fullScreen(getString(R.string.drawing));
        action(R.drawable.ic_undo, R.string.undo, () -> back(drawing.strokes, drawing.undone));
        action(R.drawable.ic_redo, R.string.redo, () -> back(drawing.undone, drawing.strokes));
        action(R.drawable.ic_check, R.string.save, this::save);
        sheet = new Sheet(this);
        content.addView(sheet, new LinearLayout.LayoutParams(Kit.MATCH, 0, 1));
        tools = Kit.row(this);
        tools.setGravity(Gravity.CENTER);
        tools.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setFillViewport(true);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(tools);
        content.addView(hs, Kit.lp(Kit.MATCH, Kit.WRAP));
        fillTools();
        interceptBack(true, this::leave);
    }

    @Override
    public Object onRetainNonConfigurationInstance() {
        return drawing;
    }

    private void fillTools() {
        tools.removeAllViews();
        for (int color : COLORS) {
            boolean eraser = color == Color.WHITE;
            boolean on = drawing.color == color;
            View v;
            if (eraser) {
                ImageButton b = Kit.iconButton(this, R.drawable.ic_eraser, R.string.eraser, null);
                b.setImageTintList(android.content.res.ColorStateList.valueOf(getColor(on ? R.color.primary : R.color.text2)));
                v = b;
            } else {
                GradientDrawable d = new GradientDrawable();
                d.setShape(GradientDrawable.OVAL);
                d.setColor(color);
                d.setStroke(Ui.dp(this, on ? 4 : 1), getColor(on ? R.color.primary : R.color.text3));
                v = new View(this);
                v.setBackground(new android.graphics.drawable.InsetDrawable(d, Ui.dp(this, on ? 5 : 8)));
                v.setContentDescription(getString(R.string.color_n, Integer.toHexString(color & 0xFFFFFF)));
            }
            v.setSelected(on);
            v.setOnClickListener(x -> {
                drawing.color = color;
                fillTools();
            });
            tools.addView(v, Kit.lp(Ui.dp(this, 44), Ui.dp(this, 44)));
        }
        tools.addView(Kit.hspace(this, 8));
        int[] names = {R.string.thin, R.string.normal, R.string.thick};
        for (int i = 0; i < SIZES.length; i++) {
            final int size = i;
            boolean on = drawing.size == i;
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(getColor(on ? R.color.primary : R.color.text3));
            View v = new View(this);
            v.setBackground(new android.graphics.drawable.InsetDrawable(d, Ui.dp(this, 19 - i * 5)));
            v.setContentDescription(getString(names[i]));
            v.setSelected(on);
            v.setOnClickListener(x -> {
                drawing.size = size;
                fillTools();
            });
            tools.addView(v, Kit.lp(Ui.dp(this, 44), Ui.dp(this, 44)));
        }
    }

    private void back(List<Stroke> from, List<Stroke> to) {
        if (from.isEmpty()) return;
        to.add(from.remove(from.size() - 1));
        sheet.invalidate();
    }

    private void leave() {
        if (drawing.strokes.isEmpty()) finish();
        else Ui.confirm(this, getString(R.string.discard_drawing_q), null, getString(R.string.discard), this::finish);
    }

    private void save() {
        if (drawing.strokes.isEmpty()) {
            finish();
            return;
        }
        Bitmap b = Bitmap.createBitmap(SHEET_W, SHEET_H, Bitmap.Config.ARGB_8888);
        paint(new Canvas(b), drawing.strokes);
        String name = "drawing-" + UUID.randomUUID() + ".png";
        try (OutputStream out = new FileOutputStream(new File(getCacheDir(), name))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (IOException e) {
            Ui.toast(this, getString(R.string.attachment_failed, getString(R.string.drawing)));
            return;
        } finally {
            b.recycle();
        }
        setResult(RESULT_OK, new Intent().putExtra(EXTRA_FILE, name));
        finish();
    }

    static void paint(Canvas canvas, List<Stroke> strokes) {
        canvas.drawColor(Color.WHITE);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        Path path = new Path();
        for (Stroke s : strokes) {
            p.setColor(s.color);
            p.setStrokeWidth(s.width);
            List<Float> q = s.points;
            path.rewind();
            path.moveTo(q.get(0), q.get(1));
            // smooth: each point bends the line towards the middle of the next piece
            for (int i = 2; i + 1 < q.size(); i += 2) {
                path.quadTo(q.get(i - 2), q.get(i - 1), (q.get(i - 2) + q.get(i)) / 2, (q.get(i - 1) + q.get(i + 1)) / 2);
            }
            // a tap is a dot
            path.lineTo(q.get(q.size() - 2) + 0.1f, q.get(q.size() - 1));
            canvas.drawPath(path, p);
        }
    }

    /** The paper, as big as fits. */
    private final class Sheet extends View {
        private final RectF area = new RectF();
        private Stroke now;

        Sheet(Context c) {
            super(c);
            setContentDescription(c.getString(R.string.drawing));
        }

        private float scale() {
            return Math.min(getWidth() / (float) SHEET_W, getHeight() / (float) SHEET_H);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            float s = scale(), left = (w - SHEET_W * s) / 2, top = (h - SHEET_H * s) / 2;
            area.set(left, top, left + SHEET_W * s, top + SHEET_H * s);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float s = scale();
            if (s <= 0) return;
            canvas.save();
            canvas.clipRect(area);
            canvas.translate(area.left, area.top);
            canvas.scale(s, s);
            paint(canvas, drawing.strokes);
            canvas.restore();
        }

        private void point(float x, float y) {
            float s = scale();
            now.points.add((x - area.left) / s);
            now.points.add((y - area.top) / s);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (!area.contains(e.getX(), e.getY())) return false;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    now = new Stroke();
                    now.color = drawing.color;
                    now.width = SIZES[drawing.size] * (drawing.color == Color.WHITE ? 4 : 1);
                    drawing.strokes.add(now);
                    drawing.undone.clear();
                    point(e.getX(), e.getY());
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (now == null) return false;
                    for (int i = 0; i < e.getHistorySize(); i++) point(e.getHistoricalX(i), e.getHistoricalY(i));
                    point(e.getX(), e.getY());
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    now = null;
                    return true;
                default:
                    return now != null;
            }
        }
    }
}
