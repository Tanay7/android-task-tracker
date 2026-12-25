package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Notes;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.system.AttachmentProvider;

/** Pages for PDF and print, drawn here on pictures, and the screen to save and share them. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
public class ExportTest {

    private Context c;
    private Repo repo;

    @Before
    public void setUp() {
        Repo.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        new Prefs(c).raw().edit().clear().putBoolean("seen_welcome", true).commit();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    /** Pages as pictures; checks that nothing is drawn outside the margins. */
    private static final class Pictures implements Paper.Pages {
        final List<Bitmap> pages = new ArrayList<>();
        final int w, h;

        Pictures(int w, int h) {
            this.w = w;
            this.h = h;
        }

        @Override
        public Canvas start(int number) {
            assertEquals(pages.size() + 1, number);
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            b.eraseColor(0xFFFFFFFF);
            pages.add(b);
            return new Canvas(b);
        }

        @Override
        public void end(int number) {
            assertEquals(pages.size(), number);
            Bitmap b = pages.get(number - 1);
            int ink = 0;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (b.getPixel(x, y) == 0xFFFFFFFF) continue;
                    ink++;
                    if (x < 14 || y < 14 || x >= w - 14 || y >= h - 14) fail("drawn at the edge: " + x + "," + y + " on page " + number);
                }
            }
            assertTrue("page " + number + " is empty", ink > 50);
        }
    }

    private Pictures draw(Report r, String shot) throws Exception {
        int[] size = Paper.size();
        Pictures p = new Pictures(size[0], size[1]);
        int n = r.draw(p, size[0], size[1]);
        assertEquals(p.pages.size(), n);
        assertEquals(p.pages.size(), r.draw(Pdf.COUNT, size[0], size[1]));
        if (System.getenv("SCREENSHOTS") != null && shot != null) {
            for (int i = 0; i < Math.min(2, p.pages.size()); i++) {
                try (FileOutputStream out = new FileOutputStream(new File(System.getenv("SCREENSHOTS"), "pdf-" + shot + "-" + (i + 1) + ".png"))) {
                    p.pages.get(i).compress(Bitmap.CompressFormat.PNG, 100, out);
                }
            }
        }
        return p;
    }

    private static String words(int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(i % 12 == 11 ? "word.\n" : "word ");
        return b.toString();
    }

    @Test
    public void tasksOverSeveralPages() throws Exception {
        repo.addSamples();
        Model.Field cost = new Model.Field();
        cost.name = "Cost";
        cost.kind = Model.Field.MONEY;
        repo.saveField(cost);
        for (int i = 0; i < 40; i++) {
            Model.Task t = new Model.Task();
            t.title = "Task number " + i + (i % 7 == 0 ? " with a title that is much longer than one line of the page has room for, so that it goes on in the next one" : "");
            t.priority = i % 5;
            t.projectId = i % 3;
            t.due = Ui.today().toEpochDay() + i;
            if (i % 4 == 0) t.fields.put(cost.id, String.valueOf(i * 12.5));
            repo.save(t, null);
            if (i % 6 == 0) repo.toggleDone(t.id);
        }
        Pictures p = draw(Report.tasks(c, repo, "Tasks", repo.tasks(), false, true), "tasks");
        assertTrue("" + p.pages.size(), p.pages.size() >= 3 && p.pages.size() <= 6);
        draw(Report.tasks(c, repo, "Shown", repo.tasks().subList(0, 5), true, false), null);
        draw(Report.tasks(c, repo, "Nothing", new ArrayList<>(), true, true), null);
        // narrow and low paper
        Report r = Report.tasks(c, repo, "Small", repo.tasks(), false, true);
        Pictures small = new Pictures(298, 420);
        assertTrue(r.draw(small, 298, 420) > p.pages.size());
    }

    @Test
    public void reviewNotesHabitsAndGoals() throws Exception {
        repo.addSamples();
        HabitsGoalsScreenTest.habit(repo, "💧", "Drink water", 0xFF0284C7, 8, 127, 0, 1, 2, 3, 4, 5, 8);
        Model.Goal g = new Model.Goal();
        g.name = "Move house";
        g.notes = "Before the summer";
        g.color = 0xFFEA580C;
        repo.goals().save(g);
        repo.setGoal(new ArrayList<>(Repo.ids(repo.tasks())), g.id);
        repo.toggleDone(repo.tasks().get(0).id);
        draw(Report.review(c, repo, ReviewActivity.reviewed(c)), "review");
        draw(Report.habits(c, repo), null);
        draw(Report.goals(c, repo), null);
        long list = repo.notes().create(Notes.KIND_LIST, "Shopping", "");
        repo.notes().prices(list, true);
        repo.notes().add(list, Notes.parse("Milk\nPens\nBread"));
        repo.notes().price(repo.notes().get(list).items.get(1), 3, 1.5);
        repo.notes().tick(repo.notes().get(list).items.get(0), true);
        assertEquals(1, draw(Report.notes(c, "", java.util.Collections.singletonList(repo.notes().get(list))), "note").pages.size());
        // one long text goes on over the pages
        repo.notes().create(Notes.KIND_TEXT, "Long", words(3000));
        assertTrue(draw(Report.notes(c, "Notes and lists", repo.notes().all()), null).pages.size() > 4);
    }

    private static View root(Activity a) {
        return a.getWindow().getDecorView();
    }

    private static void settle() throws Exception {
        for (int i = 0; i < 30; i++) {
            Thread.sleep(20);
            shadowOf(Looper.getMainLooper()).idle();
        }
    }

    private static void tap(View root, String text) throws Exception {
        TextView t = NotesPageTest.find(root, text);
        assertNotNull("no \"" + text + "\"", t);
        View v = t;
        while (!v.hasOnClickListeners()) v = (View) v.getParent();
        v.performClick();
        settle();
    }

    @Test
    public void theScreenSavesAndShares() throws Exception {
        repo.addSamples();
        ExportActivity a = Robolectric.buildActivity(ExportActivity.class, ExportActivity.tasks(c, "Work / urgent", repo.tasks().subList(0, 3))).setup().get();
        settle();
        assertNotNull(NotesPageTest.find(root(a), "Shown (3)"));
        assertNotNull(NotesPageTest.find(root(a), "1 page"));
        assertEquals("Work-urgent-" + Ui.today() + ".pdf", a.fileName());
        ScreensTest.shot(a, "phone-export");
        tap(root(a), c.getString(R.string.weekly_review));
        assertNull(NotesPageTest.find(root(a), c.getString(R.string.spreadsheet)));
        tap(root(a), c.getString(R.string.all_tasks));
        tap(root(a), c.getString(R.string.spreadsheet));
        assertNull(NotesPageTest.find(root(a), c.getString(R.string.print)));
        for (int what : new int[]{R.string.notes_and_lists, R.string.habits, R.string.goals, R.string.all_tasks}) tap(root(a), c.getString(what));
        tap(root(a), c.getString(R.string.save));
        Intent save = shadowOf(a).getNextStartedActivity();
        assertEquals("text/csv", save.getType());
        assertEquals("Tasks-" + Ui.today() + ".csv", save.getStringExtra(Intent.EXTRA_TITLE));

        tap(root(a), c.getString(R.string.share));
        Intent send = shadowOf(a).getNextStartedActivity().getParcelableExtra(Intent.EXTRA_INTENT, Intent.class);
        Uri uri = send.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class);
        assertEquals("text/csv", send.getType());
        assertTrue((send.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);
        AttachmentProvider provider = Robolectric.setupContentProvider(AttachmentProvider.class, AttachmentProvider.AUTHORITY);
        try (InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(provider.openFile(uri, "r"))) {
            byte[] all = new byte[100_000];
            int n = 0;
            for (int r; (r = in.read(all, n, all.length - n)) > 0; ) n += r;
            assertTrue(new String(all, 0, n, StandardCharsets.UTF_8).contains("Buy groceries"));
        }
        try {
            provider.openFile(uri, "w");
            fail("written");
        } catch (SecurityException expected) {
            // read only
        }
        for (String bad : new String[]{"../tasks.db", "..", ".hidden"}) {
            try {
                provider.openFile(new Uri.Builder().scheme("content").authority(AttachmentProvider.AUTHORITY).appendPath("export").appendPath(bad).build(), "r");
                fail(bad);
            } catch (FileNotFoundException expected) {
                // not from here
            }
        }
        File file = new File(new File(c.getCacheDir(), "export"), uri.getLastPathSegment());
        assertTrue(file.isFile());
        AttachmentProvider.cleanupExports(c, 0);
        assertFalse(file.exists());
    }
}
