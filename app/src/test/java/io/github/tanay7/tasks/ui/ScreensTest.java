package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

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

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/**
 * Every screen, on a phone, an unfolded foldable, a tablet in landscape and a desktop window,
 * in every background theme. Saves screenshots to build/screenshots when SCREENSHOTS is set.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreensTest {

    private Context c;
    private Repo repo;
    private Prefs prefs;

    @Before
    public void setUp() {
        Repo.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        prefs = new Prefs(c);
        prefs.raw().edit().clear().commit();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    static void shot(Activity a, String name) {
        shot(a.getWindow().getDecorView(), name);
    }

    /** Saves a window's view (an activity's or a dialog's) as a picture. */
    static void shot(View root, String name) {
        if (System.getenv("SCREENSHOTS") == null) return;
        idle();
        int w = root.getWidth(), h = root.getHeight();
        if (w <= 0 || h <= 0) return;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        File dir = new File(System.getenv("SCREENSHOTS"));
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static List<TextView> texts(View v, List<TextView> out) {
        if (v instanceof TextView) out.add((TextView) v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) texts(g.getChildAt(i), out);
        }
        return out;
    }

    private static boolean shows(Activity a, String text) {
        for (TextView t : texts(a.getWindow().getDecorView(), new ArrayList<>())) {
            if (t.getText() != null && t.isShown()
                    && t.getText().toString().toLowerCase(java.util.Locale.ROOT).contains(text.toLowerCase(java.util.Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    /** Somewhere on the screen, also below the fold. */
    private static boolean hasText(Activity a, String text) {
        for (TextView t : texts(a.getWindow().getDecorView(), new ArrayList<>())) {
            if (t.getText() != null && t.getText().toString().equals(text)) return true;
        }
        return false;
    }

    private static String fields(Activity a) {
        StringBuilder b = new StringBuilder();
        for (TextView t : texts(a.getWindow().getDecorView(), new ArrayList<>())) {
            if (t instanceof EditText) b.append('[').append(t.getText()).append(t.isShown() ? "" : " hidden").append("] ");
        }
        return b.toString();
    }

    private void allTabs(String size) {
        repo.addSamples();
        ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = ctl.get();
        idle();
        String[] names = {"today", "tasks", "board", "calendar", "stats", "notes"};
        for (int i = 0; i < names.length; i++) {
            a.show(i);
            idle();
            assertTrue(a.getString(MainActivity.TAB_NAMES[i]), shows(a, a.getString(MainActivity.TAB_NAMES[i])));
            shot(a, size + "-" + (i + 1) + "-" + names[i]);
        }
        // rotation, folding or a window resize: same tab after the rebuild
        a.show(Prefs.TAB_BOARD);
        ctl.recreate();
        idle();
        assertEquals(Prefs.TAB_BOARD, ctl.get().currentPage() == null ? -1 : indexOf(ctl.get()));
        ctl.pause().stop().destroy();
    }

    private static int indexOf(MainActivity a) {
        Page p = a.currentPage();
        return p instanceof BoardPage ? Prefs.TAB_BOARD : p instanceof TodayPage ? Prefs.TAB_TODAY : -1;
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
    public void phone() {
        allTabs("phone");
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-hdpi")
    public void smallPhone() {
        allTabs("small");
    }

    @Test
    @Config(qualifiers = "w673dp-h841dp-port-xhdpi")
    public void foldableUnfolded() {
        allTabs("foldable");
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    public void tabletLandscape() {
        allTabs("tablet");
    }

    @Test
    @Config(qualifiers = "w1920dp-h1080dp-land-mdpi")
    public void desktopWindow() {
        allTabs("desktop");
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    public void phoneLandscape() {
        allTabs("phone-land");
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
    public void emptyStates() {
        ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = ctl.get();
        for (int i = 0; i < 5; i++) {
            a.show(i);
            idle();
        }
        a.show(Prefs.TAB_TODAY);
        idle();
        shot(a, "empty-today");
        a.show(Prefs.TAB_STATS);
        idle();
        shot(a, "empty-stats");
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
    public void everyThemeAndAccent() {
        repo.addSamples();
        for (int theme = 0; theme < Prefs.THEME_COUNT; theme++) {
            prefs.theme(theme);
            prefs.accent(theme % Appearance.ACCENTS.length);
            ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
            idle();
            if (theme < 6 || theme == Prefs.THEME_HIGH_CONTRAST || theme == Prefs.THEME_WALNUT) shot(ctl.get(), "theme-" + theme);
            ctl.pause().stop().destroy();
        }
        prefs.theme(Prefs.THEME_DARK);
        for (String font : Typo.KEYS) {
            prefs.font(font);
            for (int size = 0; size < Appearance.SCALES.length; size++) {
                prefs.textSize(size);
                ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
                idle();
                ctl.pause().stop().destroy();
            }
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
    public void focusTimer() {
        repo.addSamples();
        c.getSharedPreferences("focus", android.content.Context.MODE_PRIVATE).edit().clear().commit();
        Model.Task t = repo.tasks().get(0);
        io.github.tanay7.tasks.system.Focus.start(c, t.id);
        ActivityController<FocusActivity> ctl = Robolectric.buildActivity(FocusActivity.class, FocusActivity.open(c, t.id)).setup();
        FocusActivity a = ctl.get();
        idle();
        shot(a, "phone-focus");
        assertTrue(shows(a, a.getString(R.string.pause)));
        assertTrue(shows(a, a.getString(R.string.break_now)));
        io.github.tanay7.tasks.system.Focus.stop(c);
        ctl.pause().stop().destroy();
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
    public void editorSavesAndAsksBeforeLosingChanges() {
        repo.addSamples();
        Model.Task t = repo.tasks().get(0);
        Intent i = new Intent(c, TaskActivity.class).putExtra(TaskActivity.EXTRA_ID, t.id);
        ActivityController<TaskActivity> ctl = Robolectric.buildActivity(TaskActivity.class, i).setup();
        TaskActivity a = ctl.get();
        idle();
        shot(a, "phone-editor");
        assertTrue(shows(a, a.getString(R.string.subtasks)));
        EditText title = null;
        for (TextView tv : texts(a.getWindow().getDecorView(), new ArrayList<>())) {
            if (tv instanceof EditText && t.title.equals(tv.getText().toString())) title = (EditText) tv;
        }
        assertNotNull(title);
        title.setText("Renamed task");
        // survives a rotation with the unsaved change
        ctl.recreate();
        idle();
        a = ctl.get();
        assertTrue(fields(a), shows(a, "Renamed task"));
        // back asks first
        a.navigateBack();
        idle();
        AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog();
        assertNotNull(d);
        assertTrue(d.isShowing());
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals("Renamed task", repo.task(t.id).title);
        assertTrue(a.isFinishing());
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
    public void newTaskFromQuickAddDetails() {
        Intent i = new Intent(c, TaskActivity.class).putExtra(TaskActivity.EXTRA_TITLE, "Book flights")
                .putExtra(TaskActivity.EXTRA_DUE, LocalDate.now().plusDays(2).toEpochDay())
                .putExtra(TaskActivity.EXTRA_PRIORITY, Model.P_HIGH);
        ActivityController<TaskActivity> ctl = Robolectric.buildActivity(TaskActivity.class, i).setup();
        TaskActivity a = ctl.get();
        idle();
        shot(a, "phone-new-task");
        // the Save button at the bottom
        for (TextView tv : texts(a.getWindow().getDecorView(), new ArrayList<>())) {
            if (!(tv instanceof EditText) && a.getString(R.string.save).contentEquals(tv.getText())) {
                tv.performClick();
                break;
            }
        }
        idle();
        assertEquals(1, repo.tasks().size());
        Model.Task t = repo.tasks().get(0);
        assertEquals("Book flights", t.title);
        assertEquals(Model.P_HIGH, t.priority);
        assertEquals(LocalDate.now().plusDays(2).toEpochDay(), t.due);
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
    public void quickAddParsesAndAdds() {
        ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = ctl.get();
        idle();
        QuickAdd.show(a, repo, null);
        idle();
        AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog();
        EditText field = null;
        for (TextView tv : texts(d.getWindow().getDecorView(), new ArrayList<>())) if (tv instanceof EditText) field = (EditText) tv;
        assertNotNull(field);
        field.setText("Call mum tomorrow 6pm #family !high");
        idle();
        shot(d.getWindow().getDecorView(), "phone-quick-add");
        field.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        idle();
        assertEquals(1, repo.tasks().size());
        Model.Task t = repo.tasks().get(0);
        assertEquals("Call mum", t.title);
        assertEquals(LocalDate.now().plusDays(1).toEpochDay(), t.due);
        assertEquals(18 * 60, t.dueTime);
        assertEquals(Model.P_HIGH, t.priority);
        assertEquals(1, t.tagIds.size());
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
    public void settingsAppearanceAndManage() {
        repo.addSamples();
        repo.delete(java.util.Collections.singletonList(repo.tasks().get(0).id));
        Activity s = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        idle();
        shot(s, "phone-settings");
        assertTrue(shows(s, s.getString(R.string.backup_restore)));
        assertTrue("the About section says who built it", hasText(s, "Built by Tanay C"));
        Activity ap = Robolectric.buildActivity(AppearanceActivity.class).setup().get();
        idle();
        shot(ap, "phone-appearance");
        for (int mode = 0; mode <= ManageActivity.TRASH; mode++) {
            Intent i = new Intent(c, ManageActivity.class).putExtra(ManageActivity.EXTRA_MODE, mode);
            Activity m = Robolectric.buildActivity(ManageActivity.class, i).setup().get();
            idle();
            shot(m, "phone-manage-" + mode);
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
    public void backupAndRestoreScreens() {
        backupAndRestore("phone");
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    public void backupAndRestoreScreens_tablet() {
        backupAndRestore("tablet");
    }

    private void backupAndRestore(String size) {
        repo.addSamples();
        io.github.tanay7.tasks.system.TestFolder folder = io.github.tanay7.tasks.system.TestFolder.create("test.screens." + size);
        folder.put("tasks-backup-2026-12-01_080000.db", new byte[48_000], 0);
        folder.put("tasks-backup-2026-12-02_080000.db.enc", new byte[52_000], 0);
        folder.put("tasks-backup-2026-12-03_080000.db", new byte[53_000], 0);
        prefs.backupFolder(folder.tree().toString());
        prefs.backupDays(7);
        prefs.backupOnLeave(true);
        prefs.lastBackup(System.currentTimeMillis() - 3_600_000L);
        prefs.backupPassword("pw123456");
        Activity b = Robolectric.buildActivity(BackupActivity.class).setup().get();
        idle();
        assertTrue(shows(b, b.getString(R.string.backup_now)));
        assertTrue(shows(b, b.getString(R.string.backup_password_on)));
        assertTrue(shows(b, b.getString(R.string.weekly)));
        shot(b, size + "-backup");
        Activity r = Robolectric.buildActivity(RestoreActivity.class).setup().get();
        for (int i = 0; i < 100 && !shows(r, r.getString(R.string.restore_latest)); i++) {
            idle();
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
        }
        assertTrue(shows(r, "tasks-backup-2026-12-03_080000.db"));
        assertTrue(shows(r, r.getString(R.string.restore_latest)));
        shot(r, size + "-restore");
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
    public void selectionAndBulkDone() {
        repo.addSamples();
        ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = ctl.get();
        a.show(Prefs.TAB_TASKS);
        idle();
        List<Model.Task> open = new ArrayList<>();
        for (Model.Task t : repo.tasks()) if (!Model.isClosed(repo.kind(t.statusId))) open.add(t);
        a.toggleSelected(open.get(0));
        a.toggleSelected(open.get(1));
        idle();
        assertTrue(shows(a, a.getString(R.string.n_selected, 2)));
        shot(a, "phone-selection");
        // the selection survives a rotation
        ctl.recreate();
        idle();
        a = ctl.get();
        assertEquals(2, a.selected.size());
        assertTrue(shows(a, a.getString(R.string.n_selected, 2)));
        a.clearSelection();
        idle();
        assertFalse(a.selecting());
    }
}
