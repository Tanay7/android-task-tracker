package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.time.LocalDate;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/** Thousands of tasks: only the rows near the screen are built, more follow while scrolling, and nothing is redrawn for nothing. */
@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "w411dp-h891dp-port-mdpi")
public class LongListsTest {

    private static final int N = 3000;
    private Context c;
    private Repo repo;

    @Before
    public void setUp() {
        Repo.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        new Prefs(c).raw().edit().clear().commit();
        long yesterday = LocalDate.now().toEpochDay() - 1, now = System.currentTimeMillis();
        try (SQLiteDatabase db = SQLiteDatabase.openDatabase(repo.databaseFile().getPath(), null, SQLiteDatabase.OPEN_READWRITE)) {
            db.beginTransaction();
            for (int i = 0; i < N; i++) {
                db.execSQL("INSERT INTO tasks(title, status_id, due, created, updated) VALUES(?, ?, ?, ?, ?)",
                        new Object[]{"Row " + i, repo.todoStatus(), yesterday, now - i, now});
            }
            db.setTransactionSuccessful();
            db.endTransaction();
        }
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    private static int rows(View v) {
        int n = v instanceof TextView && ((TextView) v).getText().toString().startsWith("Row ") ? 1 : 0;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) n += rows(((ViewGroup) v).getChildAt(i));
        return n;
    }

    private static View text(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText())) return v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                View found = text(((ViewGroup) v).getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    @Test
    public void theTasksPageGrowsAsItIsScrolled() {
        ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = ctl.get();
        a.show(Prefs.TAB_TASKS);
        idle();
        View page = a.currentPage().view();
        assertEquals(40, rows(page));
        assertNotNull("the group says how many there really are",
                text(page, a.getString(R.string.all_tasks) + "  ·  " + N));
        for (int i = 0; i < 4; i++) {
            a.currentPage().scroll.fullScroll(View.FOCUS_DOWN);
            a.currentPage().scroll.scrollTo(0, 1_000_000);
            idle();
        }
        int grown = rows(page);
        assertTrue("more rows: " + grown, grown >= 160);
        // a change keeps the rows (so the place in the list), and all of them count for Select all
        repo.toggleDone(repo.tasks().get(0).id);
        idle();
        assertEquals(grown, rows(page));
        assertEquals(N - 1, a.currentPage().visibleTasks().size());
    }

    @Test
    public void theBoardAndTodayStartShort() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        idle();
        View today = a.currentPage().view();
        assertEquals(10, rows(today));
        View all = text(today, a.getString(R.string.show_all_n, N));
        assertNotNull(all);
        a.show(Prefs.TAB_BOARD);
        idle();
        assertEquals(20, rows(a.currentPage().view()));
    }

    @Test
    public void showAllShowsAll() {
        try (SQLiteDatabase db = SQLiteDatabase.openDatabase(repo.databaseFile().getPath(), null, SQLiteDatabase.OPEN_READWRITE)) {
            db.execSQL("DELETE FROM tasks WHERE title >= 'Row 2'");
        }
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        idle();
        int n = repo.tasks().size();
        assertEquals(10, rows(a.currentPage().view()));
        text(a.currentPage().view(), a.getString(R.string.show_all_n, n)).performClick();
        assertEquals(n, rows(a.currentPage().view()));
    }

    @Test
    public void comingBackRedrawsOnlyAfterAChange() {
        ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
        idle();
        ViewGroup grid = (ViewGroup) ((ViewGroup) ctl.get().currentPage().view()).getChildAt(0);
        View first = grid.getChildAt(0);
        ctl.pause().stop().restart().start().resume();
        idle();
        assertSame("nothing changed", first, grid.getChildAt(0));
        ctl.pause().stop();
        repo.toggleDone(repo.tasks().get(0).id);
        ctl.restart().start().resume();
        idle();
        assertNotSame("a task was finished meanwhile", first, grid.getChildAt(0));
        // a setting that changes the rows
        first = grid.getChildAt(0);
        ctl.pause();
        new Prefs(c).weekStartsSunday(true);
        ctl.resume();
        idle();
        assertNotSame(first, grid.getChildAt(0));
    }
}
