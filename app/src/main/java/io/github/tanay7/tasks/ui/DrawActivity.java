package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Sketch;

/**
 * A sheet of paper to draw or write on with a finger or a pen. With {@link #EXTRA_NOTE} it is one of
 * the drawings on the Notes page and saves itself; otherwise the picture goes to the task or note
 * that asked for it.
 */
public class DrawActivity extends BaseActivity {

    private static final String EXTRA_FILE = "drawing";
    /** The drawing to go on with, 0 for a new one. */
    static final String EXTRA_NOTE = "note";
    private static final int[] COLORS = {0xFF111827, 0xFFDC2626, 0xFF2563EB, 0xFF16A34A, 0xFFF59E0B, 0xFF9333EA};
    private static final int[] SIZES = {5, 12, 28};
    private static final int[] SHAPES = {Sketch.LINE, Sketch.BOX, Sketch.OVAL};
    private static final int[] SHAPE_ICONS = {R.drawable.ic_line, R.drawable.ic_box, R.drawable.ic_oval};
    private static final int[] SHAPE_NAMES = {R.string.straight_line, R.string.rectangle, R.string.ellipse};
    private static final int[] PAPERS = {R.string.paper_plain, R.string.paper_lined, R.string.paper_squared, R.string.paper_dotted};
    private static final float MOST = 8;

    /** What is on the screen, kept while it turns. */
    static final class Work {
        /** The drawing on the Notes page, 0 until it is saved for the first time, -1 for a picture that goes elsewhere. */
        long note = -1;
        Sketch sketch = new Sketch();
        final List<Sketch.Stroke> undone = new ArrayList<>();
        boolean changed;
        int tool = Sketch.PEN, shape = Sketch.LINE, color = COLORS[0], size = 1;
        /** Only the pen draws, fingers move the sheet: 1 yes, 0 no, -1 until a pen is used. */
        int penOnly = -1;
    }

    private Work work;
    private Sheet sheet;
    private LinearLayout tools, colors;
    private boolean gone;

    /** The picture that was drawn, from the result. */
    static File result(Context c, Intent data) {
        String name = data.getStringExtra(EXTRA_FILE);
        if (name == null || !name.matches("drawing-[a-f0-9-]{36}\\.png")) return null;
        File f = new File(c.getCacheDir(), name);
        return f.isFile() ? f : null;
    }

    static Intent open(Context c, long note) {
        return new Intent(c, DrawActivity.class).putExtra(EXTRA_NOTE, note);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Object kept = getLastNonConfigurationInstance();
        if (kept instanceof Work) work = (Work) kept;
        else if (!begin(state != null ? state.getLong(EXTRA_NOTE, -1) : getIntent().getLongExtra(EXTRA_NOTE, -1))) {
            Ui.toast(getApplicationContext(), getString(R.string.drawing_unreadable));
            finish();
            return;
        }
        fullScreen(getString(R.string.drawing));
        action(R.drawable.ic_undo, R.string.undo, this::undo);
        action(R.drawable.ic_redo, R.string.redo, this::redo);
        action(R.drawable.ic_more, R.string.more_options, this::menu);
        action(R.drawable.ic_check, R.string.save, this::done);
        sheet = new Sheet(this);
        content.addView(sheet, new LinearLayout.LayoutParams(Kit.MATCH, 0, 1));
        tools = Kit.row(this);
        colors = Kit.row(this);
        // side by side where there is room for it: a low window needs its height for the sheet
        if (Ui.widthDp(this) >= 720) {
            LinearLayout both = Kit.row(this);
            both.addView(tools);
            both.addView(Kit.hspace(this, 16));
            both.addView(colors);
            bar(both);
        } else {
            bar(tools);
            bar(colors);
        }
        fillTools();
        name();
        interceptBack(true, this::leave);
    }

    private void bar(LinearLayout row) {
        row.setGravity(Gravity.CENTER);
        row.setPadding(Ui.dp(this, 6), Ui.dp(this, 2), Ui.dp(this, 6), Ui.dp(this, 2));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setFillViewport(true);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(row);
        content.addView(hs, Kit.lp(Kit.MATCH, Kit.WRAP));
    }

    /** False when the drawing isn't there any more. */
    private boolean begin(long note) {
        work = new Work();
        work.note = note;
        String[] was = prefs.drawing().split(",");
        if (was.length == 4) {
            try {
                work.color = Integer.parseInt(was[0]);
                work.size = Math.max(0, Math.min(SIZES.length - 1, Integer.parseInt(was[1])));
                work.sketch.paper = Math.max(0, Math.min(PAPERS.length - 1, Integer.parseInt(was[2])));
                work.penOnly = Integer.parseInt(was[3]);
            } catch (NumberFormatException ignored) {
                // as in a new app
            }
        }
        if (note > 0) {
            Model.Note n = repo.notes().get(note);
            Sketch s = n == null ? null : repo.notes().sketch(n);
            if (s == null) return false;
            work.sketch = s;
        } else {
            android.util.DisplayMetrics m = getResources().getDisplayMetrics();
            if (m.widthPixels > m.heightPixels) {
                work.sketch.w = Sketch.LONG;
                work.sketch.h = Sketch.SHORT;
            }
        }
        return true;
    }

    /** The next drawing starts with the same pen and paper. */
    private void remember() {
        prefs.drawing(work.color + "," + work.size + "," + work.sketch.paper + "," + work.penOnly);
    }

    private void name() {
        Model.Note n = work.note > 0 ? repo.notes().get(work.note) : null;
        titleView.setText(n == null || n.title.isEmpty() ? getString(R.string.drawing) : n.title);
    }

    @Override
    public Object onRetainNonConfigurationInstance() {
        return work;
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong(EXTRA_NOTE, work.note);
    }

    @Override
    protected void onPause() {
        if (sheet != null) {
            keep();
            remember();
        }
        super.onPause();
    }

    // ---------------------------------------------------------------- the tools

    private void fillTools() {
        tools.removeAllViews();
        colors.removeAllViews();
        tool(R.drawable.ic_edit, R.string.pen, work.tool == Sketch.PEN, () -> work.tool = Sketch.PEN);
        tool(R.drawable.ic_marker, R.string.highlighter, work.tool == Sketch.MARKER, () -> work.tool = Sketch.MARKER);
        tool(R.drawable.ic_eraser, R.string.eraser, work.tool == Sketch.ERASER, () -> work.tool = Sketch.ERASER);
        boolean shape = work.tool >= Sketch.LINE;
        tool(SHAPE_ICONS[work.shape - Sketch.LINE], R.string.shapes, shape, () -> {
            // the second tap is to choose another one
            if (shape) shapes();
            work.tool = work.shape;
        });
        tools.addView(Kit.hspace(this, 8));
        int[] names = {R.string.thin, R.string.normal, R.string.thick};
        for (int i = 0; i < SIZES.length; i++) {
            final int size = i;
            boolean on = work.size == i;
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(getColor(on ? R.color.primary : R.color.text3));
            View v = new View(this);
            v.setBackground(new InsetDrawable(d, Ui.dp(this, 19 - i * 5)));
            v.setContentDescription(getString(names[i]));
            v.setSelected(on);
            v.setOnClickListener(x -> {
                work.size = size;
                fillTools();
            });
            tools.addView(v, Kit.lp(Ui.dp(this, 44), Ui.dp(this, 44)));
        }
        if (work.penOnly >= 0) {
            tools.addView(Kit.hspace(this, 8));
            tool(R.drawable.ic_touch, R.string.fingers_draw, work.penOnly == 0, () -> work.penOnly = 1 - work.penOnly);
        }
        boolean listed = false;
        for (int color : COLORS) {
            color(color);
            listed |= color == work.color;
        }
        if (!listed) color(work.color);
        ImageButton more = Kit.iconButton(this, R.drawable.ic_add, R.string.more_colors, v ->
                Pickers.color(this, getString(R.string.color), work.color, c -> {
                    if (c == 0) return;
                    work.color = c | 0xFF000000;
                    if (work.tool == Sketch.ERASER) work.tool = Sketch.PEN;
                    fillTools();
                }));
        colors.addView(more, Kit.lp(Ui.dp(this, 44), Ui.dp(this, 44)));
    }

    private void tool(int icon, int name, boolean on, Runnable choose) {
        ImageButton b = Kit.iconButton(this, icon, name, v -> {
            choose.run();
            fillTools();
        });
        b.setImageTintList(android.content.res.ColorStateList.valueOf(getColor(on ? R.color.on_primary_container : R.color.text2)));
        if (on) {
            GradientDrawable d = new GradientDrawable();
            d.setColor(getColor(R.color.primary_container));
            d.setCornerRadius(Ui.dp(this, 12));
            b.setBackground(new InsetDrawable(d, Ui.dp(this, 2)));
        }
        b.setSelected(on);
        tools.addView(b, Kit.lp(Ui.dp(this, 44), Ui.dp(this, 44)));
    }

    private void color(int color) {
        boolean on = work.color == color && work.tool != Sketch.ERASER;
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        d.setStroke(Ui.dp(this, on ? 4 : 1), getColor(on ? R.color.primary : R.color.text3));
        View v = new View(this);
        v.setBackground(new InsetDrawable(d, Ui.dp(this, on ? 5 : 8)));
        v.setContentDescription(getString(R.string.color_n, Integer.toHexString(color & 0xFFFFFF)));
        v.setSelected(on);
        v.setOnClickListener(x -> {
            work.color = color;
            // a colour is for drawing
            if (work.tool == Sketch.ERASER) work.tool = Sketch.PEN;
            fillTools();
        });
        colors.addView(v, Kit.lp(Ui.dp(this, 44), Ui.dp(this, 44)));
    }

    private void shapes() {
        List<Pickers.Option> options = new ArrayList<>();
        for (int i = 0; i < SHAPES.length; i++) options.add(new Pickers.Option(getString(SHAPE_NAMES[i]), null, 0, SHAPE_ICONS[i]));
        Pickers.choose(this, getString(R.string.shapes), options, work.shape - Sketch.LINE, i -> {
            work.tool = work.shape = SHAPES[i];
            fillTools();
        });
    }

    private void menu() {
        List<Pickers.Option> options = new ArrayList<>();
        List<Runnable> runs = new ArrayList<>();
        options.add(new Pickers.Option(getString(R.string.paper), getString(PAPERS[work.sketch.paper]), 0, R.drawable.ic_table));
        runs.add(this::paper);
        options.add(new Pickers.Option(getString(R.string.whole_sheet), getString(R.string.whole_sheet_sub), 0, R.drawable.ic_expand));
        runs.add(() -> sheet.whole());
        if (!work.sketch.empty()) {
            options.add(new Pickers.Option(getString(R.string.start_over), getString(R.string.start_over_sub), 0, R.drawable.ic_close));
            runs.add(() -> add(new Sketch.Stroke(Sketch.CLEAR, 0, 0)));
        }
        if (work.note >= 0 && (work.note > 0 || !work.sketch.empty())) {
            options.add(new Pickers.Option(getString(R.string.rename), null, 0, R.drawable.ic_edit));
            runs.add(() -> {
                keep();
                Drawings.rename(this, repo, work.note, this::name);
            });
            options.add(new Pickers.Option(getString(R.string.share), null, 0, R.drawable.ic_share));
            runs.add(() -> {
                keep();
                Drawings.share(this, repo.notes().get(work.note));
            });
            options.add(new Pickers.Option(getString(R.string.delete), null, 0, R.drawable.ic_delete));
            runs.add(this::delete);
        }
        Pickers.choose(this, titleView.getText(), options, -1, i -> runs.get(i).run());
    }

    private void paper() {
        List<Pickers.Option> options = new ArrayList<>();
        for (int name : PAPERS) options.add(new Pickers.Option(getString(name), null, 0, 0));
        Pickers.choose(this, getString(R.string.paper), options, work.sketch.paper, i -> {
            work.changed |= work.sketch.paper != i;
            work.sketch.paper = i;
            sheet.invalidate();
        });
    }

    // ---------------------------------------------------------------- lines, undone and redone

    private void add(Sketch.Stroke s) {
        work.sketch.strokes.add(s);
        work.undone.clear();
        work.changed = true;
        sheet.redraw();
    }

    private void undo() {
        move(work.sketch.strokes, work.undone);
    }

    private void redo() {
        move(work.undone, work.sketch.strokes);
    }

    private void move(List<Sketch.Stroke> from, List<Sketch.Stroke> to) {
        if (from.isEmpty()) return;
        to.add(from.remove(from.size() - 1));
        work.changed = true;
        sheet.redraw();
    }

    // ---------------------------------------------------------------- keeping it

    /** A drawing on the Notes page saves itself. A new one is made with the first line on it. */
    private void keep() {
        if (work.note < 0 || !work.changed || gone || work.note == 0 && work.sketch.empty()) return;
        try {
            work.note = repo.notes().draw(work.note, work.sketch);
            work.changed = false;
        } catch (IOException | RuntimeException e) {
            Ui.toast(getApplicationContext(), getString(R.string.attachment_failed, getString(R.string.drawing)));
        }
    }

    private void leave() {
        if (work.note >= 0 || work.sketch.empty()) finish();
        else Ui.confirm(this, getString(R.string.discard_drawing_q), null, getString(R.string.discard), this::finish);
    }

    private void delete() {
        gone = true;
        if (work.note > 0) {
            repo.notes().delete(work.note);
            Ui.toast(getApplicationContext(), getString(R.string.moved_to_trash, titleView.getText()));
        }
        finish();
    }

    private void done() {
        // onPause keeps it
        if (work.note >= 0 || work.sketch.empty()) {
            finish();
            return;
        }
        Bitmap b = work.sketch.picture();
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

    // ---------------------------------------------------------------- the sheet

    /** The paper, as big as fits; two fingers make it bigger and move it. */
    private final class Sheet extends View {
        private static final int NOTHING = 0, DRAW = 1, MOVE = 2;

        /** Bigger than fits, and where the sheet's corner is on the screen. */
        private float zoom = 1, left, top;
        /** Finished lines as they are on the screen, so that only the one being drawn is new in each picture. */
        private Bitmap layer;
        private float layerScale, layerLeft, layerTop;
        private boolean stale = true;

        private int doing = NOTHING;
        private Sketch.Stroke now;
        private int pointer = -1;
        private boolean withPen;
        private float force;
        private long since;
        /** The middle of the fingers and how far they are apart, at the last move. */
        private float midX, midY, apart;
        /** One finger or a resting hand moves the sheet only once it has really moved. */
        private boolean moving, button;
        private long penSeen = -1000;

        Sheet(Context c) {
            super(c);
            setContentDescription(c.getString(R.string.drawing_sheet));
        }

        private float fit() {
            return Math.min(getWidth() / (float) work.sketch.w, getHeight() / (float) work.sketch.h);
        }

        private float scale() {
            return fit() * zoom;
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            layer = null;
            // a line from the edge of the sheet isn't "back" (Android allows this for a part of the edge)
            setSystemGestureExclusionRects(Collections.singletonList(new android.graphics.Rect(0, 0, w, h)));
            whole();
        }

        void whole() {
            zoom = 1;
            inside();
            redraw();
        }

        /** Keeps the sheet on the screen, and in the middle where it is smaller. */
        private void inside() {
            float w = work.sketch.w * scale(), h = work.sketch.h * scale();
            left = w <= getWidth() ? (getWidth() - w) / 2 : Math.max(getWidth() - w, Math.min(0, left));
            top = h <= getHeight() ? (getHeight() - h) / 2 : Math.max(getHeight() - h, Math.min(0, top));
        }

        /** The lines changed, or the sheet was moved. */
        void redraw() {
            stale = true;
            invalidate();
        }

        private void at(Canvas canvas) {
            canvas.translate(left, top);
            canvas.scale(scale(), scale());
            canvas.clipRect(0, 0, work.sketch.w, work.sketch.h);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (scale() <= 0) return;
            canvas.save();
            at(canvas);
            work.sketch.paper(canvas);
            canvas.restore();
            // while it moves, the lines as they were; sharp again when the fingers are off
            if (layer == null || stale && doing != MOVE) {
                if (layer == null) layer = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
                else layer.eraseColor(0);
                Canvas c = new Canvas(layer);
                at(c);
                work.sketch.lines(c);
                layerScale = scale();
                layerLeft = left;
                layerTop = top;
                stale = false;
            }
            int all = canvas.saveLayer(0, 0, getWidth(), getHeight(), null);
            canvas.clipRect(new RectF(left, top, left + work.sketch.w * scale(), top + work.sketch.h * scale()));
            float grown = scale() / layerScale;
            Matrix m = new Matrix();
            m.setScale(grown, grown);
            m.postTranslate(left - layerLeft * grown, top - layerTop * grown);
            canvas.drawBitmap(layer, m, new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
            if (now != null) {
                at(canvas);
                Sketch.line(canvas, now);
            }
            canvas.restoreToCount(all);
        }

        // ---- fingers and pens

        private boolean pen(MotionEvent e, int index) {
            int type = e.getToolType(index);
            return type == MotionEvent.TOOL_TYPE_STYLUS || type == MotionEvent.TOOL_TYPE_ERASER;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int action = e.getActionMasked(), index = e.getActionIndex();
            // Samsung's pens with their button held have numbers of their own for down, up, move and cancel
            button = action >= 211 && action <= 214;
            if (button) {
                index = 0;
                action = action == 211 ? MotionEvent.ACTION_DOWN : action == 212 ? MotionEvent.ACTION_UP
                        : action == 213 ? MotionEvent.ACTION_MOVE : MotionEvent.ACTION_CANCEL;
            }
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    // every point the screen measures, as soon as it does
                    requestUnbufferedDispatch(e);
                    // the hand comes down again between two words
                    if (!pen(e, 0) && e.getEventTime() - penSeen < 500) return true;
                    if (pen(e, 0) || work.penOnly != 1 || e.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) start(e, 0);
                    else grab(e, -1);
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                    if (pen(e, index)) {
                        // the hand was there before the pen
                        drop();
                        start(e, index);
                    } else if (doing == DRAW && !withPen) {
                        // a second finger soon after the first: both were to move the sheet
                        if (e.getEventTime() - since < 250 || now.points() < 6) drop();
                        else finish(false);
                        grab(e, -1);
                    } else if (doing == MOVE || doing == NOTHING && e.getEventTime() - penSeen > 500) {
                        grab(e, -1);
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (doing == DRAW) draw(e);
                    else if (doing == MOVE) move(e);
                    return true;
                case MotionEvent.ACTION_POINTER_UP:
                    if (doing == DRAW && e.getPointerId(index) == pointer) {
                        // Android found out that it was the palm
                        if ((e.getFlags() & MotionEvent.FLAG_CANCELED) != 0) drop();
                        else finish(true);
                    } else if (doing == MOVE) {
                        grab(e, index);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (doing == DRAW && (e.getFlags() & MotionEvent.FLAG_CANCELED) != 0) drop();
                    else if (doing == DRAW) finish(true);
                    doing = NOTHING;
                    invalidate();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    drop();
                    doing = NOTHING;
                    invalidate();
                    return true;
                default:
                    return super.onTouchEvent(e);
            }
        }

        private void start(MotionEvent e, int index) {
            float s = scale(), x = (e.getX(index) - left) / s, y = (e.getY(index) - top) / s;
            withPen = pen(e, index);
            if (withPen && work.penOnly < 0) {
                work.penOnly = 1;
                fillTools();
                snack(getString(R.string.pen_draws), getString(R.string.fingers_too), () -> {
                    work.penOnly = 0;
                    fillTools();
                });
            }
            if (x < 0 || y < 0 || x > work.sketch.w || y > work.sketch.h) return;
            doing = DRAW;
            pointer = e.getPointerId(index);
            since = e.getEventTime();
            // the other end of the pen, or its button
            boolean erase = button || e.getToolType(index) == MotionEvent.TOOL_TYPE_ERASER
                    || withPen && (e.getButtonState() & (MotionEvent.BUTTON_STYLUS_PRIMARY | MotionEvent.BUTTON_SECONDARY)) != 0;
            int tool = erase ? Sketch.ERASER : work.tool;
            now = new Sketch.Stroke(tool, work.color, SIZES[work.size] * (tool == Sketch.ERASER ? 4 : tool == Sketch.MARKER ? 3 : 1));
            force = -1;
            point(e.getX(index), e.getY(index), e.getPressure(index));
            invalidate();
        }

        private void point(float x, float y, float pressure) {
            float part = 1;
            if (withPen && now.tool == Sketch.PEN) {
                // thin when it only touches, one and a half times as wide when pressed hard; without jumps
                float to = 0.3f + 1.2f * Math.max(0, Math.min(1, pressure));
                force = force < 0 ? to : force + (to - force) * 0.4f;
                part = Math.round(force * 20) / 20f;
            }
            float s = scale();
            now.add((x - left) / s, (y - top) / s, part);
        }

        private void draw(MotionEvent e) {
            int i = e.findPointerIndex(pointer);
            if (i < 0 || now == null) return;
            for (int k = 0; k < e.getHistorySize(); k++) point(e.getHistoricalX(i, k), e.getHistoricalY(i, k), e.getHistoricalPressure(i, k));
            point(e.getX(i), e.getY(i), e.getPressure(i));
            invalidate();
        }

        /** The line is finished. */
        private void finish(boolean over) {
            if (now != null) {
                Sketch.Stroke s = now;
                now = null;
                if (withPen) penSeen = android.os.SystemClock.uptimeMillis();
                boolean fresh = !stale && layer != null;
                add(s);
                if (fresh) {
                    // only this one is new
                    Canvas c = new Canvas(layer);
                    at(c);
                    Sketch.line(c, s);
                    stale = false;
                }
            }
            if (over) doing = NOTHING;
        }

        private void drop() {
            now = null;
            invalidate();
        }

        /** Starts to move the sheet, or goes on with other fingers; {@code without} is just lifted. */
        private void grab(MotionEvent e, int without) {
            doing = MOVE;
            moving = e.getPointerCount() - (without < 0 ? 0 : 1) > 1;
            measure(e, without);
        }

        private void measure(MotionEvent e, int without) {
            float x = 0, y = 0, far = 0;
            int n = 0;
            for (int i = 0; i < e.getPointerCount(); i++) {
                if (i == without) continue;
                x += e.getX(i);
                y += e.getY(i);
                n++;
            }
            if (n == 0) return;
            x /= n;
            y /= n;
            for (int i = 0; i < e.getPointerCount(); i++) if (i != without) far += (float) Math.hypot(e.getX(i) - x, e.getY(i) - y);
            midX = x;
            midY = y;
            apart = n < 2 ? 0 : far / n;
        }

        private void move(MotionEvent e) {
            float x = midX, y = midY, was = apart;
            measure(e, -1);
            if (!moving) {
                if (Math.hypot(midX - x, midY - y) < android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
                    midX = x;
                    midY = y;
                    return;
                }
                moving = true;
                return;
            }
            float grow = was > 0 && apart > 0 ? apart / was : 1;
            float to = Math.max(1, Math.min(MOST, zoom * grow));
            grow = to / zoom;
            zoom = to;
            left = midX - (x - left) * grow;
            top = midY - (y - top) * grow;
            inside();
            redraw();
        }
    }
}
