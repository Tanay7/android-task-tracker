package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Attachments;
import io.github.tanay7.tasks.data.Backup;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Notes;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.data.Sketch;

/** Drawings: drawn with fingers and pens, kept by themselves, gone on with later, shown on the Notes page. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xhdpi")
public class DrawingsTest {

    private static final int FINGER = MotionEvent.TOOL_TYPE_FINGER, PEN = MotionEvent.TOOL_TYPE_STYLUS;

    private Context c;
    private Repo repo;
    private Notes notes;
    private ActivityController<DrawActivity> ctl;
    private View sheet;
    private long clock;

    @Before
    public void setUp() {
        Repo.reset();
        ShadowDialog.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        notes = repo.notes();
        new Prefs(c).raw().edit().clear().commit();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    private static void settle() throws Exception {
        for (int i = 0; i < 3; i++) {
            AttachmentBox.waitForFiles();
            idle();
        }
    }

    private DrawActivity draw(long note) {
        ctl = Robolectric.buildActivity(DrawActivity.class, DrawActivity.open(c, note)).setup();
        idle();
        found();
        return ctl.get();
    }

    private void found() {
        sheet = ctl.get().content.getChildAt(0);
        clock = SystemClock.uptimeMillis();
    }

    /** Away from the screen, for good. */
    private void leave() {
        ctl.get().finish();
        ctl.pause().stop().destroy();
        idle();
    }

    private MainActivity gallery() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class, NotesPage.open(c, "drawings")).setup().get();
        idle();
        settle();
        return a;
    }

    private static View root(Activity a) {
        return a.getWindow().getDecorView();
    }

    private static View dialog() {
        return ShadowDialog.getLatestDialog().getWindow().getDecorView();
    }

    private static List<View> all(View v, List<View> out) {
        if (v.isShown()) out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), out);
        return out;
    }

    private void press(View root, int description) {
        for (View v : all(root, new ArrayList<>())) {
            if (c.getString(description).contentEquals(String.valueOf(v.getContentDescription()))) {
                v.performClick();
                idle();
                return;
            }
        }
        throw new AssertionError("no " + c.getString(description));
    }

    private void press(int description) {
        press(root(ctl.get()), description);
    }

    private void tap(View root, int text) {
        View t = NotesPageTest.find(root, c.getString(text));
        assertNotNull("no " + c.getString(text), t);
        while (!t.hasOnClickListeners()) t = (View) t.getParent();
        t.performClick();
        idle();
    }

    private void menu(int text) {
        press(R.string.more_options);
        tap(dialog(), text);
    }

    // ---- fingers

    /** One event; each finger is {id, kind, x, y, pressure in percent}, in parts of a thousand of the view. */
    private void touch(int action, int index, int flags, int buttons, int[]... fingers) {
        MotionEvent.PointerProperties[] p = new MotionEvent.PointerProperties[fingers.length];
        MotionEvent.PointerCoords[] at = new MotionEvent.PointerCoords[fingers.length];
        for (int i = 0; i < fingers.length; i++) {
            p[i] = new MotionEvent.PointerProperties();
            p[i].id = fingers[i][0];
            p[i].toolType = fingers[i][1];
            at[i] = new MotionEvent.PointerCoords();
            at[i].x = sheet.getWidth() * fingers[i][2] / 1000f;
            at[i].y = sheet.getHeight() * fingers[i][3] / 1000f;
            at[i].pressure = fingers[i][4] / 100f;
        }
        clock += 10;
        MotionEvent e = MotionEvent.obtain(clock, clock, action | index << MotionEvent.ACTION_POINTER_INDEX_SHIFT, fingers.length, p, at,
                0, buttons, 1, 1, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, flags);
        sheet.dispatchTouchEvent(e);
        e.recycle();
    }

    private void stroke(int kind, int buttons, int x1, int y1, int x2, int y2, int p1, int p2) {
        for (int i = 0; i <= 20; i++) {
            touch(i == 0 ? MotionEvent.ACTION_DOWN : i == 20 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE, 0, 0, buttons,
                    new int[]{0, kind, x1 + (x2 - x1) * i / 20, y1 + (y2 - y1) * i / 20, p1 + (p2 - p1) * i / 20});
        }
        idle();
    }

    private void line(int x1, int y1, int x2, int y2) {
        stroke(FINGER, 0, x1, y1, x2, y2, 100, 100);
    }

    private Sketch saved(long id) {
        return notes.sketch(notes.get(id));
    }

    private Bitmap picture(long id) {
        return BitmapFactory.decodeFile(Attachments.file(c, notes.get(id).picture().file).getPath());
    }

    private static boolean dark(int color) {
        return Color.luminance(color) < 0.2f;
    }

    // ---------------------------------------------------------------- tests

    @Test
    public void itKeepsItselfAndGoesOnLater() throws Exception {
        draw(0);
        leave();
        assertTrue("nothing drawn, nothing kept", notes.drawings().isEmpty());

        draw(0);
        line(200, 500, 800, 500);
        ctl.recreate();
        idle();
        found();
        line(500, 300, 500, 700);
        leave();
        assertEquals("turning the phone made no second one", 1, notes.drawings().size());
        Model.Note n = notes.drawings().get(0);
        assertEquals(2, saved(n.id).strokes.size());
        assertEquals("a picture and its lines", 2, n.files.size());
        assertTrue(notes.all().isEmpty());
        Bitmap b = picture(n.id);
        assertEquals(1200, b.getWidth());
        assertEquals(2000, b.getHeight());
        assertTrue(dark(b.getPixel(600, 1000)));
        assertFalse(dark(b.getPixel(100, 100)));

        List<File> old = new ArrayList<>();
        for (Model.Attachment a : n.files) old.add(Attachments.file(c, a.file));
        draw(n.id);
        line(200, 200, 400, 200);
        press(R.string.undo);
        press(R.string.undo);
        press(R.string.redo);
        press(R.string.redo);
        press(R.string.save);
        assertTrue(ctl.get().isFinishing());
        ctl.pause().stop().destroy();
        assertEquals(3, saved(n.id).strokes.size());
        assertEquals(1, notes.drawings().size());
        for (File f : old) assertFalse("the old files are gone", f.exists());
        assertEquals(2, repo.attachmentFiles().size());

        // only looked at: the files stay
        String same = notes.get(n.id).picture().file;
        draw(n.id);
        leave();
        assertEquals(same, notes.get(n.id).picture().file);
    }

    @Test
    public void asText() {
        Sketch s = new Sketch();
        s.paper = Sketch.DOTTED;
        Sketch.Stroke a = new Sketch.Stroke(Sketch.PEN, 0xFF123456, 12);
        for (int i = 0; i < 40; i++) a.add(i * 10 + 0.5f, i, 0.3f + i / 100f);
        s.strokes.add(a);
        Sketch.Stroke b = new Sketch.Stroke(Sketch.OVAL, Color.RED, 5);
        b.add(10, 10, 1);
        b.add(-3.2f, 90, 1);
        s.strokes.add(b);
        Sketch r = Sketch.read(s.json());
        assertEquals(s.json(), r.json());
        assertEquals(40, r.strokes.get(0).points());
        assertEquals(390.5f, r.strokes.get(0).x(39), 0.01f);
        assertEquals(0.69f, r.strokes.get(0).part(39), 0.001f);
        assertEquals(-3.2f, r.strokes.get(1).x(1), 0.01f);
        for (String bad : new String[]{"", "{}", "[1]", "{\"version\":99,\"w\":1200,\"h\":2000,\"strokes\":[]}",
                "{\"version\":1,\"w\":9999999,\"h\":2000,\"strokes\":[]}", "{\"version\":1,\"w\":1200,\"h\":2000,\"strokes\":[[0,0,5,\"1 2\"]]}",
                "{\"version\":1,\"w\":1200,\"h\":2000,\"strokes\":[[0,0,5,\"1 2 x\"]]}"}) {
            assertNull(bad, Sketch.read(bad));
        }
    }

    @Test
    public void toolsPaperAndStartingOver() throws Exception {
        draw(0);
        menu(R.string.paper);
        tap(dialog(), R.string.paper_squared);
        press(R.string.thick);
        line(100, 500, 900, 500);
        // the eraser takes the line away, not the squares
        press(R.string.eraser);
        line(500, 400, 500, 600);
        // the highlighter lets the paper shine through
        press(R.string.highlighter);
        line(100, 250, 900, 250);
        press(R.string.shapes);
        press(R.string.shapes);
        tap(dialog(), R.string.rectangle);
        line(200, 700, 800, 900);
        leave();
        long id = notes.drawings().get(0).id;
        Sketch s = saved(id);
        assertEquals(Sketch.SQUARED, s.paper);
        assertEquals(4, s.strokes.size());
        Bitmap b = picture(id);
        assertTrue("the line", dark(b.getPixel(250, 1000)));
        assertFalse("erased", dark(b.getPixel(600, 1000)));
        assertTrue("the square's line is still there", b.getPixel(600, 1000) != Color.WHITE);
        int light = b.getPixel(330, 500);
        assertTrue("see-through", light != Color.WHITE && !dark(light));
        assertTrue("the side of the box", dark(b.getPixel(240, 1590)));
        assertFalse("not filled", dark(b.getPixel(630, 1590)));

        draw(id);
        menu(R.string.start_over);
        leave();
        assertFalse(dark(picture(id).getPixel(250, 1000)));
        draw(id);
        press(R.string.undo);
        leave();
        assertTrue("undone, even later", dark(picture(id).getPixel(250, 1000)));
        // a new sheet starts as the last one was left
        draw(0);
        line(100, 100, 900, 100);
        leave();
        assertEquals(Sketch.SQUARED, saved(notes.drawings().get(0).id).paper);
        assertEquals(28, saved(notes.drawings().get(0).id).strokes.get(0).width, 0);
    }

    @Test
    public void aPenPressesAndTheHandRests() {
        DrawActivity a = draw(0);
        stroke(PEN, 0, 200, 300, 800, 300, 10, 100);
        assertNotNull("said once", NotesPageTest.find(root(a), c.getString(R.string.pen_draws)));
        // the hand comes down while the pen draws
        int[] hand = {1, FINGER, 700, 800, 100};
        touch(MotionEvent.ACTION_DOWN, 0, 0, 0, new int[]{0, PEN, 200, 500, 50});
        touch(MotionEvent.ACTION_POINTER_DOWN, 1, 0, 0, new int[]{0, PEN, 300, 500, 50}, hand);
        touch(MotionEvent.ACTION_MOVE, 0, 0, 0, new int[]{0, PEN, 600, 500, 50}, hand);
        touch(MotionEvent.ACTION_POINTER_UP, 0, 0, 0, new int[]{0, PEN, 700, 500, 50}, hand);
        // it stays there, and the pen writes on
        touch(MotionEvent.ACTION_POINTER_DOWN, 0, 0, 0, new int[]{0, PEN, 200, 600, 50}, hand);
        touch(MotionEvent.ACTION_MOVE, 0, 0, 0, new int[]{0, PEN, 600, 600, 50}, hand);
        touch(MotionEvent.ACTION_POINTER_UP, 0, 0, 0, new int[]{0, PEN, 700, 600, 50}, hand);
        touch(MotionEvent.ACTION_UP, 0, 0, 0, hand);
        // a finger alone moves the sheet now
        SystemClock.setCurrentTimeMillis(SystemClock.uptimeMillis() + 5000);
        clock += 5000;
        line(200, 700, 800, 700);
        // the pen's button erases
        stroke(PEN, MotionEvent.BUTTON_STYLUS_PRIMARY, 400, 280, 400, 320, 50, 50);
        leave();
        Sketch s = saved(notes.drawings().get(0).id);
        assertEquals(4, s.strokes.size());
        Sketch.Stroke first = s.strokes.get(0);
        assertTrue("wider when pressed harder", first.part(first.points() - 1) > 2 * first.part(0));
        assertEquals(Sketch.ERASER, s.strokes.get(3).tool);

        // fingers again, with the button
        draw(0);
        press(R.string.fingers_draw);
        line(200, 700, 800, 700);
        leave();
        assertEquals(1, saved(notes.drawings().get(0).id).strokes.size());
        assertEquals(1f, saved(notes.drawings().get(0).id).strokes.get(0).part(3), 0);
    }

    @Test
    public void twoFingersMakeItBigger() {
        draw(0);
        // the first finger comes a little earlier: that is no line
        touch(MotionEvent.ACTION_DOWN, 0, 0, 0, new int[]{0, FINGER, 450, 500, 100});
        touch(MotionEvent.ACTION_POINTER_DOWN, 1, 0, 0, new int[]{0, FINGER, 450, 500, 100}, new int[]{1, FINGER, 550, 500, 100});
        for (int i = 1; i <= 10; i++) {
            touch(MotionEvent.ACTION_MOVE, 0, 0, 0, new int[]{0, FINGER, 450 - 10 * i, 500, 100}, new int[]{1, FINGER, 550 + 10 * i, 500, 100});
        }
        touch(MotionEvent.ACTION_POINTER_UP, 1, 0, 0, new int[]{0, FINGER, 350, 500, 100}, new int[]{1, FINGER, 650, 500, 100});
        touch(MotionEvent.ACTION_UP, 0, 0, 0, new int[]{0, FINGER, 350, 500, 100});
        // three times as big: a line over the whole view is a third of the sheet
        line(100, 500, 900, 500);
        menu(R.string.whole_sheet);
        line(100, 700, 900, 700);
        // Android says that the last one was a palm
        touch(MotionEvent.ACTION_DOWN, 0, 0, 0, new int[]{0, FINGER, 100, 100, 100});
        touch(MotionEvent.ACTION_MOVE, 0, 0, 0, new int[]{0, FINGER, 300, 100, 100});
        touch(MotionEvent.ACTION_CANCEL, 0, 0, 0, new int[]{0, FINGER, 300, 100, 100});
        leave();
        List<Sketch.Stroke> s = saved(notes.drawings().get(0).id).strokes;
        assertEquals(2, s.size());
        int last = s.get(0).points() - 1;
        float part = s.get(0).x(last) - s.get(0).x(0), whole = s.get(1).x(last) - s.get(1).x(0);
        assertEquals(3, whole / part, 0.05f);
        // the middle of the view was between the fingers and stays there
        assertEquals(600, s.get(0).x(0) + part * 400 / (last * 40f), 5);
    }

    @Test
    public void onTheNotesPage() throws Exception {
        MainActivity a = gallery();
        assertNotNull(NotesPageTest.find(root(a), c.getString(R.string.no_drawings)));
        tap(root(a), R.string.new_drawing);
        Intent i = shadowOf(a).getNextStartedActivity();
        assertEquals(DrawActivity.class.getName(), i.getComponent().getClassName());
        assertEquals(0, i.getLongExtra(DrawActivity.EXTRA_NOTE, -1));
        a.currentPage().add();
        assertEquals("the round button too", DrawActivity.class.getName(), shadowOf(a).getNextStartedActivity().getComponent().getClassName());

        draw(0);
        line(100, 100, 900, 900);
        menu(R.string.rename);
        ((EditText) find(dialog(), EditText.class)).setText("Garden plan");
        ((AlertDialog) ShadowDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertNotNull(NotesPageTest.find(root(ctl.get()), "Garden plan"));
        leave();
        settle();
        assertNotNull(NotesPageTest.find(root(a), "Garden plan"));
        long id = notes.drawings().get(0).id;

        press(root(a), R.string.more_options);
        tap(dialog(), R.string.copy_drawing);
        settle();
        assertEquals(2, notes.drawings().size());
        assertEquals("Garden plan", notes.drawings().get(0).title);
        assertEquals("files of its own", 4, repo.attachmentFiles().size());
        press(root(a), R.string.more_options);
        tap(dialog(), R.string.delete);
        assertEquals(1, notes.drawings().size());
        assertEquals(id, notes.drawings().get(0).id);
        tap(root(a), R.string.undo);
        assertEquals(2, notes.drawings().size());
        notes.pin(id, true);
        idle();
        assertEquals(id, notes.drawings().get(0).id);

        press(root(a), R.string.more_options);
        tap(dialog(), R.string.share);
        Intent chooser = shadowOf(a).getNextStartedActivity();
        Intent send = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class);
        assertEquals("image/png", send.getType());

        SearchActivity s = Robolectric.buildActivity(SearchActivity.class, new Intent().putExtra(SearchActivity.EXTRA_TEXT, "garden")).setup().get();
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
        assertNotNull(NotesPageTest.find(root(s), "Garden plan"));
        SearchActivity f = Robolectric.buildActivity(SearchActivity.class, new Intent().putExtra(SearchActivity.EXTRA_TEXT, "json")).setup().get();
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
        assertNotNull("its files are no files of the user's", NotesPageTest.find(root(f), c.getString(R.string.nothing_found)));
    }

    private static View find(View v, Class<?> type) {
        for (View x : all(v, new ArrayList<>())) if (type.isInstance(x)) return x;
        return null;
    }

    @Test
    public void backupTrashAndMissingLines() throws Exception {
        draw(0);
        line(100, 500, 900, 500);
        leave();
        long id = notes.drawings().get(0).id;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Backup.write(repo, out);
        notes.delete(id);
        assertTrue(notes.drawings().isEmpty());
        repo.emptyTrash();
        assertTrue(repo.attachmentFiles().isEmpty());
        assertEquals(0, Attachments.dir(c).listFiles().length);
        // the text backup holds no files: it comes back without its lines, and says so
        Backup.restore(repo, new ByteArrayInputStream(out.toByteArray()));
        gallery();
        if (!notes.drawings().isEmpty()) {
            ctl = Robolectric.buildActivity(DrawActivity.class, DrawActivity.open(c, notes.drawings().get(0).id)).setup();
            idle();
            assertTrue(ctl.get().isFinishing());
            assertEquals(c.getString(R.string.drawing_unreadable), org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
        }
    }

    @Test
    public void deletedWhileItIsOpen() {
        draw(0);
        line(100, 500, 900, 500);
        menu(R.string.delete);
        assertTrue(ctl.get().isFinishing());
        ctl.pause().stop().destroy();
        assertTrue("nothing was kept yet", notes.drawings().isEmpty());
        draw(0);
        line(100, 500, 900, 500);
        leave();
        draw(notes.drawings().get(0).id);
        line(100, 600, 900, 600);
        menu(R.string.delete);
        ctl.pause().stop().destroy();
        assertTrue(notes.drawings().isEmpty());
        assertEquals(1, notes.trash().size());
    }

    // ---------------------------------------------------------------- on other screens, and pictures

    private static void curve(Sketch s, int tool, int color, float width, float... at) {
        Sketch.Stroke k = new Sketch.Stroke(tool, color, width);
        for (int i = 0; i + 1 < at.length; i += 2) k.add(at[i], at[i + 1], 1);
        s.strokes.add(k);
    }

    /** A little house with a tree, in the sun. */
    static Sketch house(boolean wide) {
        Sketch s = new Sketch();
        s.paper = Sketch.DOTTED;
        float x = wide ? 400 : 0, y = wide ? -400 : 0;
        if (wide) {
            s.w = Sketch.LONG;
            s.h = Sketch.SHORT;
        }
        int ink = 0xFF111827, blue = 0xFF2563EB, green = 0xFF16A34A, red = 0xFFDC2626, sun = 0xFFF59E0B;
        curve(s, Sketch.MARKER, sun, 84, x + 880, y + 560, x + 900, y + 540, x + 930, y + 570, x + 890, y + 590);
        curve(s, Sketch.OVAL, sun, 12, x + 820, y + 480, x + 980, y + 650);
        curve(s, Sketch.BOX, ink, 12, x + 250, y + 900, x + 700, y + 1300);
        curve(s, Sketch.LINE, red, 12, x + 200, y + 910, x + 475, y + 680);
        curve(s, Sketch.LINE, red, 12, x + 475, y + 680, x + 750, y + 910);
        curve(s, Sketch.BOX, blue, 12, x + 310, y + 970, x + 420, y + 1080);
        curve(s, Sketch.BOX, ink, 12, x + 530, y + 1060, x + 640, y + 1300);
        curve(s, Sketch.PEN, ink, 12, x + 900, y + 1300, x + 905, y + 1200, x + 895, y + 1100, x + 900, y + 1040);
        curve(s, Sketch.PEN, green, 28, x + 900, y + 1040, x + 800, y + 1000, x + 820, y + 900, x + 900, y + 860, x + 990, y + 900, x + 1000, y + 1010,
                x + 900, y + 1040);
        curve(s, Sketch.MARKER, green, 84, x + 120, y + 1330, x + 400, y + 1325, x + 700, y + 1335, x + 1060, y + 1330);
        return s;
    }

    @Test
    public void pictures() throws Exception {
        if (System.getenv("SCREENSHOTS") == null) return;
        long id = notes.draw(0, house(false));
        notes.rename(id, "House by the lake");
        Sketch map = new Sketch();
        map.paper = Sketch.SQUARED;
        curve(map, Sketch.PEN, 0xFF2563EB, 28, 100, 300, 400, 500, 500, 900, 900, 1100, 1100, 1700);
        curve(map, Sketch.OVAL, 0xFFDC2626, 12, 400, 700, 640, 940);
        curve(map, Sketch.PEN, 0xFF111827, 12, 200, 1200, 260, 1300, 330, 1180, 400, 1310, 470, 1190, 540, 1300);
        notes.rename(notes.draw(0, map), "Way to the station");
        Sketch lined = new Sketch();
        lined.paper = Sketch.LINED;
        for (int l = 0; l < 6; l++) {
            float[] p = new float[120];
            for (int i = 0; i < 60; i++) {
                p[i * 2] = 120 + i * 15;
                p[i * 2 + 1] = 350 + l * 160 + (float) (28 * Math.sin(i * 1.3 + l) + 12 * Math.sin(i * 0.7));
            }
            curve(lined, Sketch.PEN, 0xFF111827, 5, p);
        }
        curve(lined, Sketch.MARKER, 0xFFF59E0B, 84, 120, 680, 900, 670);
        notes.draw(0, lined);
        notes.draw(0, house(true));
        ScreensTest.shot(gallery(), "drawings");
        ScreensTest.shot(draw(id), "drawing");
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-xhdpi")
    public void onATabletOnItsSide() throws Exception {
        draw(0);
        line(400, 300, 600, 700);
        leave();
        Sketch s = saved(notes.drawings().get(0).id);
        assertEquals("a wide sheet", Sketch.LONG, s.w);
        assertEquals(Sketch.SHORT, s.h);
        long id = notes.draw(0, house(true));
        DrawActivity a = draw(id);
        ScreensTest.shot(a, "drawing-tablet");
        for (int k = 0; k < 7; k++) notes.draw(0, house(k % 2 == 0));
        ScreensTest.shot(gallery(), "drawings-tablet");
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp-port-hdpi")
    public void onASmallPhone() throws Exception {
        DrawActivity a = draw(notes.draw(0, house(false)));
        assertTrue(sheet.getHeight() > Ui.dp(a, 240));
        ScreensTest.shot(a, "drawing-small");
        ScreensTest.shot(gallery(), "drawings-small");
    }
}
