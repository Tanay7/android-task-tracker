package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlertDialog;
import android.content.Context;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.Collections;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.data.TaskQuery;
import io.github.tanay7.tasks.data.Views;

/** Plan my day, the tips and the saved views, as they are tapped. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xhdpi")
public class PlannerTest {

    private Context c;
    private Repo repo;
    private Prefs prefs;
    private final long today = LocalDate.now().toEpochDay();

    @Before
    public void setUp() {
        Repo.reset();
        ShadowDialog.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        prefs = new Prefs(c);
        prefs.raw().edit().clear().commit();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private long add(String title, long due, int priority) {
        Model.Task t = new Model.Task();
        t.title = title;
        t.statusId = repo.todoStatus();
        t.due = due;
        t.priority = priority;
        repo.save(t, Collections.emptyList());
        return t.id;
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    private static TextView find(View v, String text) {
        if (v instanceof TextView && !(v instanceof EditText) && v.isShown() && ((TextView) v).getText().toString().equals(text)) return (TextView) v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                TextView found = find(((ViewGroup) v).getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void tap(View root, int text) {
        View t = find(root, c.getString(text));
        assertNotNull("no \"" + c.getString(text) + "\"", t);
        while (!t.hasOnClickListeners()) t = (View) t.getParent();
        t.performClick();
        idle();
    }

    private static AlertDialog dialog() {
        return (AlertDialog) ShadowDialog.getLatestDialog();
    }

    private MainActivity main() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        idle();
        return a;
    }

    private static View root(MainActivity a) {
        return a.getWindow().getDecorView();
    }

    @Test
    public void planMyDay() {
        long late = add("Late", today - 3, 0), urgent = add("Urgent", Model.NO_DATE, Model.P_URGENT),
                some = add("Some day", Model.NO_DATE, 0), later = add("Has its day", today + 3, 0);
        MainActivity a = main();
        ScreensTest.shot(a, "phone-today-plan");
        tap(root(a), R.string.plan_my_day);
        AlertDialog d = dialog();
        View v = d.getWindow().getDecorView();
        assertNotNull("late ones first", find(v, "Late"));
        ScreensTest.shot(v, "phone-plan");
        tap(v, R.string.tomorrow);
        assertEquals(today + 1, repo.task(late).due);
        assertNotNull("then by priority", find(v, "Urgent"));
        tap(v, R.string.today);
        assertEquals(today, repo.task(urgent).due);
        // one step back takes the answer back
        d.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
        assertTrue(d.isShowing());
        assertEquals(Model.NO_DATE, repo.task(urgent).due);
        assertNotNull(find(v, "Urgent"));
        tap(v, R.string.today);
        tap(v, R.string.skip);
        idle();
        assertFalse("that was the last", d.isShowing());
        assertEquals(Model.NO_DATE, repo.task(some).due);
        assertEquals(today + 3, repo.task(later).due);
        assertNull("done for today", find(root(a), c.getString(R.string.plan_my_day)));
        tap(root(a), R.string.undo);
        assertEquals(today - 3, repo.task(late).due);
        assertEquals(Model.NO_DATE, repo.task(urgent).due);
        assertNotNull("late again: offered again", find(root(a), c.getString(R.string.plan_my_day)));
    }

    @Test
    public void oneTipADay() {
        add("Task", today, 0);
        MainActivity a = main();
        assertNotNull(find(root(a), c.getString(Tips.TEXTS[0])));
        tap(root(a), R.string.got_it);
        assertNull(find(root(a), c.getString(R.string.tip)));
        prefs.tip(prefs.tip(), today - 1);
        a.refreshNow();
        assertNotNull("the next one the next day", find(root(a), c.getString(Tips.TEXTS[1])));
        tap(root(a), R.string.no_more_tips);
        prefs.tip(prefs.tip(), today - 1);
        a.refreshNow();
        assertNull(find(root(a), c.getString(R.string.tip)));
    }

    @Test
    public void savedViews() {
        Model.Project p = new Model.Project();
        p.name = "Work";
        p.color = 0xFF0000FF;
        repo.saveProject(p);
        repo.setProject(java.util.Arrays.asList(add("Send the invoice", today - 1, Model.P_HIGH),
                add("Book the meeting room", today - 2, 0)), p.id);
        TaskQuery q = new TaskQuery();
        q.due = TaskQuery.DUE_OVERDUE;
        q.project = p.id;
        prefs.tasksQuery(q.encode());
        MainActivity a = main();
        a.show(Prefs.TAB_TASKS);
        idle();
        tap(root(a), R.string.save_view);
        View box = dialog().getWindow().getDecorView();
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertNotNull(box);
        String name = "Work · " + c.getString(R.string.due_overdue);
        assertEquals("a name from its filters", name, Views.list(prefs).get(0).name);
        assertTrue(find(root(a), name).isSelected());
        assertNull("saved already", find(root(a), c.getString(R.string.save_view)));
        ScreensTest.shot(a, "phone-views");
        tap(root(a), R.string.all);
        assertFalse(find(root(a), name).isSelected());
        assertEquals(new TaskQuery().encode(), prefs.tasksQuery());
        find(root(a), name).performClick();
        idle();
        assertEquals(q.encode(), prefs.tasksQuery());

        // the project is deleted: the view still works, without it
        repo.deleteProject(p.id);
        idle();
        find(root(a), c.getString(R.string.all)).performClick();
        find(root(a), name).performClick();
        idle();
        assertEquals(2, a.currentPage().visibleTasks().size());
        find(root(a), name).performLongClick();
        idle();
        shadowOf(dialog()).clickOnItem(3);
        idle();
        assertTrue(Views.list(prefs).isEmpty());
    }
}
