package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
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

import java.util.Arrays;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Habits;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/** The habits and goals screens, and habits on the Today page. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
public class HabitsGoalsScreenTest {

    private Context c;
    private Repo repo;
    private long today;

    @Before
    public void setUp() {
        Repo.reset();
        ShadowDialog.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        new Prefs(c).raw().edit().clear().putBoolean("seen_welcome", true).commit();
        today = Ui.today().toEpochDay();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    static View described(View v, String text) {
        if (v.getContentDescription() != null && v.getContentDescription().toString().startsWith(text) && v.isShown()) return v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                View f = described(((ViewGroup) v).getChildAt(i), text);
                if (f != null) return f;
            }
        }
        return null;
    }

    private static void tap(View root, String text) {
        View t = NotesPageTest.find(root, text);
        assertNotNull("no \"" + text + "\"", t);
        while (!t.hasOnClickListeners()) t = (View) t.getParent();
        t.performClick();
        idle();
    }

    private static AlertDialog dialog() {
        return (AlertDialog) ShadowDialog.getLatestDialog();
    }

    private static EditText field(View v) {
        if (v instanceof EditText) return (EditText) v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                EditText f = field(((ViewGroup) v).getChildAt(i));
                if (f != null) return f;
            }
        }
        return null;
    }

    static long habit(Repo repo, String emoji, String name, int color, int target, int days, int... back) {
        Model.Habit h = new Model.Habit();
        h.name = name;
        h.emoji = emoji;
        h.color = color;
        h.target = target;
        h.days = days;
        repo.habits().save(h);
        long today = Ui.today().toEpochDay();
        for (int b : back) repo.habits().set(h.id, today - b, target);
        return h.id;
    }

    @Test
    public void habits() {
        HabitsActivity a = Robolectric.buildActivity(HabitsActivity.class).setup().get();
        idle();
        View root = a.getWindow().getDecorView();
        tap(root, "📖 Read");
        View form = dialog().getWindow().getDecorView();
        ScreensTest.shot(form, "phone-habit-form");
        assertEquals("Read", field(form).getText().toString());
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        long read = repo.habits().all().get(0).id;
        described(root, "Read, ").performClick();
        idle();
        assertTrue(Habits.done(repo.habits().get(read), today));
        habit(repo, "💧", "Drink water", 0xFF0284C7, 8, 127, 1, 2, 3, 4, 5, 6, 8, 9, 10, 11, 12, 15, 16, 17, 20, 21, 22, 23, 24, 30, 31, 32, 40, 41, 42, 43);
        repo.habits().set(2, today, 5);
        habit(repo, "💪", "Exercise", 0xFFEA580C, 1, 127, 2, 4, 6);
        idle();
        assertNotNull(NotesPageTest.find(root, "2 left today"));
        ScreensTest.shot(a, "phone-habits");
        tap(root, "Drink water");
        ScreensTest.shot(dialog().getWindow().getDecorView(), "phone-habit");
        dialog().getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
        idle();
        assertNull(repo.habits().get(2));
        tap(root, c.getString(R.string.undo));
        assertEquals(6, Habits.streak(repo.habits().get(2), today));

        MainActivity m = Robolectric.buildActivity(MainActivity.class).setup().get();
        repo.addSamples();
        m.show(Prefs.TAB_TODAY);
        idle();
        View home = m.getWindow().getDecorView();
        assertNotNull(NotesPageTest.find(home, "Habits: 1 of 3"));
        described(home, "Exercise, ").performClick();
        idle();
        assertNotNull(NotesPageTest.find(home, "Habits: 2 of 3"));
        ScreensTest.shot(m, "phone-today-habits");
    }

    @Test
    public void goals() {
        repo.addSamples();
        GoalsActivity a = Robolectric.buildActivity(GoalsActivity.class).setup().get();
        idle();
        tap(a.getWindow().getDecorView(), c.getString(R.string.new_goal));
        field(dialog().getWindow().getDecorView()).setText("Run a marathon");
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        Model.Goal g = repo.goals().all().get(0);
        g.emoji = "🏃";
        g.target = today + 60;
        g.notes = "The one in the city, in under five hours";
        repo.goals().save(g);
        java.util.List<Model.Task> tasks = repo.tasks();
        repo.setGoal(Arrays.asList(tasks.get(0).id, tasks.get(1).id, tasks.get(2).id), g.id);
        repo.toggleDone(tasks.get(0).id);
        Model.Goal two = new Model.Goal();
        two.name = "Save for a new phone";
        two.emoji = "💰";
        two.color = 0xFF12A150;
        two.doneAt = System.currentTimeMillis();
        repo.goals().save(two);
        idle();
        ScreensTest.shot(a, "phone-goals");

        assertEquals(g.id, shadowOf(a).getNextStartedActivity().getLongExtra("goal", 0));
        GoalsActivity one = Robolectric.buildActivity(GoalsActivity.class, GoalsActivity.open(c, g.id)).setup().get();
        idle();
        ScreensTest.shot(one, "phone-goal");
        View root = one.getWindow().getDecorView();
        tap(root, c.getString(R.string.link_tasks));
        int before = repo.goals().get(g.id).total;
        AlertDialog d = dialog();
        for (int i = 0; i < d.getListView().getCount(); i++) if (!d.getListView().isItemChecked(i)) {
            d.getListView().performItemClick(null, i, i);
            break;
        }
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals(before + 1, repo.goals().get(g.id).total);
        tap(root, c.getString(R.string.add_task));
        field(dialog().getWindow().getDecorView()).setText("Buy shoes tomorrow");
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals(before + 2, repo.goals().get(g.id).total);
        tap(root, c.getString(R.string.mark_reached));
        assertTrue(repo.goals().get(g.id).doneAt > 0);
        tap(root, c.getString(R.string.undo));
        assertEquals(0, repo.goals().get(g.id).doneAt);
    }
}
