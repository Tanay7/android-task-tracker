package io.github.tanay7.tasks.ui;

import static org.junit.Assert.fail;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.ParameterizedRobolectricTestRunner;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.system.Lock;

/**
 * Taken from Budget Tracker: taps every control on every screen and in every dialog it opens
 * (with sample tasks, and on a fresh install), after turning the phone once, and fails on any
 * crash. Dialogs are saved as they are and with their fields filled in.
 */
@RunWith(ParameterizedRobolectricTestRunner.class)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
public class MonkeyTest {

    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    public static Collection<Object[]> screens() {
        String[] names = {"Main:0", "Main:1", "Main:2", "Main:3", "Main:4", "Main:5", "Thoughts", "Drawings", "Calendar:1", "Calendar:2", "Calendar:3", "Note:new", "Note:existing", "Note:list", "Draw", "Draw:note", "Habits", "Goals", "Goal:existing", "Review", "Search", "Guide:all", "Guide:quick", "Guide:search", "Guide:examples", "Export:0", "Export:1", "Export:3", "Edit:new", "Edit:existing", "Settings",
                "Appearance", "Manage:0", "Manage:1", "Manage:2", "Manage:3", "Manage:4", "Manage:5", "Backup", "Restore", "Lock:set",
                "Focus:task", "Focus:running"};
        List<String> all = new ArrayList<>(Arrays.asList(names));
        for (String n : names) if (!n.endsWith(":existing")) all.add(n + "@empty");
        List<Object[]> out = new ArrayList<>();
        String only = System.getenv("MONKEY_ONLY");
        for (String n : all) if (only == null || Arrays.asList(only.split(",")).contains(n)) out.add(new Object[]{n});
        // "1/4": the second of four parts, so that scripts/test.sh can run them at the same time
        String part = System.getenv("MONKEY_PART");
        if (part != null) {
            int i = Integer.parseInt(part.split("/")[0]), of = Integer.parseInt(part.split("/")[1]), k = 0;
            for (java.util.Iterator<Object[]> it = out.iterator(); it.hasNext(); k++) {
                it.next();
                if (k % of != i) it.remove();
            }
        }
        return out;
    }

    private final String screen;
    private final boolean empty;
    private Context c;
    private Repo repo;
    private long taskId, goalId;
    private final List<String> problems = new ArrayList<>();
    private int taps;

    public MonkeyTest(String name) {
        empty = name.endsWith("@empty");
        screen = empty ? name.substring(0, name.length() - 6) : name;
    }

    @Before
    public void setUp() {
        Repo.reset();
        Lock.reset();
        c = RuntimeEnvironment.getApplication();
        new Prefs(c).raw().edit().clear().putBoolean("seen_welcome", !empty).commit();
        c.getSharedPreferences("focus", Context.MODE_PRIVATE).edit().clear().commit();
        repo = Repo.get(c);
        if (empty) return;
        repo.addSamples();
        List<Model.Task> tasks = repo.tasks();
        Model.Task t = tasks.get(0);
        t.dependsOn.add(tasks.get(1).id);
        t.due = java.time.LocalDate.now().toEpochDay() + 2;
        t.remindOffset = 30;
        t.reminders.add(60);
        t.nag = 10;
        for (int kind : new int[]{Model.Field.MONEY, Model.Field.PHONE, Model.Field.LINK}) {
            Model.Field f = new Model.Field();
            f.name = "Field " + kind;
            f.kind = kind;
            t.fields.put(repo.saveField(f), kind == Model.Field.LINK ? "example.com" : "12345");
        }
        repo.save(t, repo.subtasks(t.id));
        taskId = t.id;
        io.github.tanay7.tasks.data.Rules.Rule r = new io.github.tanay7.tasks.data.Rules.Rule();
        r.cond = io.github.tanay7.tasks.data.Rules.IF_TITLE;
        r.condValue = "pay";
        r.act = io.github.tanay7.tasks.data.Rules.THEN_PIN;
        r.actValue = "1";
        r.enabled = true;
        repo.rules().save(r);
        HabitsGoalsScreenTest.habit(repo, "💧", "Water", 0xFF0284C7, 3, 127, 1, 2);
        HabitsGoalsScreenTest.habit(repo, "💪", "Exercise", 0xFFEA580C, 1, 31, 1);
        Model.Goal g = new Model.Goal();
        g.name = "Big one";
        goalId = repo.goals().save(g);
        repo.setGoal(Arrays.asList(taskId, tasks.get(1).id), goalId);
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    /** The plain note among the samples (made again when it was deleted by a tap). */
    private long noteId() {
        for (Model.Note n : repo.notes().all()) if (n.kind == io.github.tanay7.tasks.data.Notes.KIND_TEXT) return n.id;
        return repo.notes().create(io.github.tanay7.tasks.data.Notes.KIND_TEXT, "Again", "https://example.com/a");
    }

    private long drawing() {
        try {
            return repo.notes().draw(0, DrawingsTest.house(false));
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    private Intent intent() {
        String[] p = screen.split(":");
        switch (p[0]) {
            case "Main": return new Intent(c, MainActivity.class);
            case "Thoughts": return new Intent(c, MainActivity.class).putExtra(MainActivity.EXTRA_TAB, Prefs.TAB_NOTES)
                    .putExtra(MainActivity.EXTRA_GO, "thoughts");
            case "Calendar":
                new Prefs(c).calendarView(Integer.parseInt(p[1]));
                return new Intent(c, MainActivity.class).putExtra(MainActivity.EXTRA_TAB, Prefs.TAB_CALENDAR);
            case "Edit": return new Intent(c, TaskActivity.class).putExtra(TaskActivity.EXTRA_ID, p[1].equals("new") ? 0 : taskId);
            case "Note": return new Intent(c, NoteActivity.class).putExtra(NoteActivity.EXTRA_ID, p[1].equals("new") ? 0L
                    : p[1].equals("list") ? repo.notes().add(0, io.github.tanay7.tasks.data.Notes.parse("pen")) : noteId());
            case "Draw": return p.length == 1 ? new Intent(c, DrawActivity.class) : DrawActivity.open(c, drawing());
            case "Drawings":
                if (!empty && repo.notes().drawings().isEmpty()) drawing();
                return NotesPage.open(c, "drawings");
            case "Habits": return new Intent(c, HabitsActivity.class);
            case "Export": return p[1].equals("0") ? ExportActivity.tasks(c, "Shown", repo.tasks())
                    : ExportActivity.open(c, Integer.parseInt(p[1]), empty ? 0 : repo.notes().all().get(0).id, false);
            case "Review": return new Intent(c, ReviewActivity.class);
            case "Search": return new Intent(c, SearchActivity.class).putExtra(SearchActivity.EXTRA_TEXT, "a");
            case "Guide": return GuideActivity.open(c, p[1].equals("all") ? null : p[1]);
            case "Goals": return new Intent(c, GoalsActivity.class);
            case "Goal": return GoalsActivity.open(c, goalId);
            case "Settings": return new Intent(c, SettingsActivity.class);
            case "Appearance": return new Intent(c, AppearanceActivity.class);
            case "Manage": return new Intent(c, ManageActivity.class).putExtra(ManageActivity.EXTRA_MODE, Integer.parseInt(p[1]));
            case "Backup": return new Intent(c, BackupActivity.class);
            case "Restore": return new Intent(c, RestoreActivity.class);
            case "Lock": return LockActivity.setPin(c);
            case "Focus":
                if (p[1].equals("running") && taskId != 0) io.github.tanay7.tasks.system.Focus.start(c, taskId);
                return FocusActivity.open(c, taskId);
            default: throw new IllegalArgumentException(screen);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private ActivityController<? extends Activity> open() throws Exception {
        Intent i = intent();
        Class<? extends Activity> type = (Class<? extends Activity>) Class.forName(i.getComponent().getClassName());
        ActivityController ctl = Robolectric.buildActivity(type, i).setup();
        idle();
        if (screen.startsWith("Main:")) {
            ((MainActivity) ctl.get()).show(Integer.parseInt(screen.substring(5)));
            idle();
        }
        return ctl;
    }

    @Test
    public void tapEverything() throws Exception {
        ActivityController<? extends Activity> ctl;
        try {
            ctl = open();
        } catch (Throwable t) {
            fail(screen + " doesn't open: " + trace(t));
            return;
        }
        try {
            ctl.recreate();
            idle();
            if (screen.startsWith("Main:")) {
                ((MainActivity) ctl.get()).show(Integer.parseInt(screen.substring(5)));
                idle();
            }
        } catch (Throwable t) {
            problems.add("turning the phone: " + trace(t));
            ctl = open();
        }
        for (int i = 0; i < 300; i++) {
            Activity a = ctl.get();
            if (a.isFinishing() || a.isDestroyed()) {
                ctl = open();
                a = ctl.get();
            }
            List<View> views = clickables(a.getWindow().getDecorView());
            if (i >= views.size()) break;
            View v = views.get(i);
            String what = describe(v);
            if (what.contains(a.getString(io.github.tanay7.tasks.R.string.delete_everything))) continue;
            // deleting the task would leave nothing to tap (deleting has its own tests)
            if (screen.startsWith("Edit:") && what.equals(a.getString(io.github.tanay7.tasks.R.string.delete))) continue;
            press(v, "screen", what);
            dialogs(1, what);
            dismissAll();
        }
        int least = screen.equals("Search") ? empty ? 1 : 5 : screen.equals("Manage:3") || screen.equals("Restore") ? 2 : screen.startsWith("Focus:") ? 4 : screen.startsWith("Note:") || screen.startsWith("Export:") || screen.equals("Goals") || screen.equals("Review") || screen.matches("Manage:[45]") ? 3
                : (screen.equals("Main:5") || screen.equals("Thoughts")) && empty ? 9 : 10;
        if (taps < least) problems.add("only " + taps + " taps: the screen's controls weren't found");
        if (!problems.isEmpty()) {
            fail(screen + (empty ? "@empty" : "") + " (" + taps + " taps): " + problems.size() + " problem(s)\n  "
                    + String.join("\n  ", problems));
        }
    }

    private static boolean inPicker(View v) {
        for (android.view.ViewParent p = v.getParent(); p != null; p = p.getParent()) {
            if (p instanceof android.widget.TimePicker || p instanceof android.widget.DatePicker) return true;
        }
        return false;
    }

    private void press(View v, String where, String what) {
        taps++;
        // big enough for a finger (widths can't be told: text isn't measured here), but for Android's own pickers
        float dp = v.getResources().getDisplayMetrics().density;
        if (v.isShown() && v.getHeight() > 0 && v.getHeight() < 32 * dp && !inPicker(v)) {
            problems.add(where + ": \"" + what + "\" is only " + Math.round(v.getHeight() / dp) + " dp high");
        }
        try {
            v.performClick();
            idle();
        } catch (Throwable t) {
            problems.add(where + " tap \"" + what + "\": " + trace(t));
        }
    }

    private final IdentityHashMap<Dialog, Boolean> seen = new IdentityHashMap<>();

    /** Taps the controls of the dialog on top (and of those it opens), then OK as it is and filled in. */
    private void dialogs(int depth, String from) {
        Dialog d = ShadowDialog.getLatestDialog();
        if (d == null || !d.isShowing() || seen.containsKey(d) || depth > 3) return;
        seen.put(d, true);
        String where = "dialog from \"" + from + "\"";
        for (int i = 0; i < 40 && d.isShowing(); i++) {
            List<View> controls = new ArrayList<>();
            for (View v : clickables(d.getWindow().getDecorView())) if (!isButton(d, v)) controls.add(v);
            if (i >= controls.size()) break;
            View v = controls.get(i);
            String what = describe(v);
            press(v, where, what);
            Dialog top = ShadowDialog.getLatestDialog();
            if (top != d && top != null && top.isShowing()) {
                dialogs(depth + 1, what);
                if (top.isShowing()) top.dismiss();
                idle();
            }
        }
        if (d.isShowing() && d instanceof AlertDialog) {
            AlertDialog ad = (AlertDialog) d;
            for (int pass = 0; pass < 2 && ad.isShowing(); pass++) {
                if (pass == 1) fill(ad.getWindow().getDecorView());
                View ok = ad.getButton(AlertDialog.BUTTON_POSITIVE);
                if (ok == null || ok.getVisibility() != View.VISIBLE) break;
                press(ok, where, "OK pass " + pass);
                Dialog top = ShadowDialog.getLatestDialog();
                if (top != ad && top != null && top.isShowing()) {
                    dialogs(depth + 1, "OK of " + from);
                    if (top.isShowing()) top.dismiss();
                    idle();
                }
            }
        }
        if (d.isShowing()) {
            d.dismiss();
            idle();
        }
    }

    private static boolean isButton(Dialog d, View v) {
        if (!(d instanceof AlertDialog)) return false;
        AlertDialog a = (AlertDialog) d;
        return v == a.getButton(AlertDialog.BUTTON_POSITIVE) || v == a.getButton(AlertDialog.BUTTON_NEGATIVE)
                || v == a.getButton(AlertDialog.BUTTON_NEUTRAL);
    }

    private static void dismissAll() {
        for (int i = 0; i < 10; i++) {
            Dialog d = ShadowDialog.getLatestDialog();
            if (d == null || !d.isShowing()) break;
            d.dismiss();
            idle();
        }
    }

    private static void fill(View v) {
        if (v instanceof EditText && ((EditText) v).getText().length() == 0) ((EditText) v).setText("Test 12");
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) fill(((ViewGroup) v).getChildAt(i));
    }

    private static List<View> clickables(View root) {
        List<View> out = new ArrayList<>();
        walk(root, out);
        return out;
    }

    private static void walk(View v, List<View> out) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v.hasOnClickListeners() && v.isEnabled() && !(v instanceof EditText)) out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) walk(g.getChildAt(i), out);
        }
    }

    private static String describe(View v) {
        if (v instanceof TextView && ((TextView) v).getText().length() > 0) return ((TextView) v).getText().toString();
        if (v.getContentDescription() != null) return v.getContentDescription().toString();
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                String s = describe(g.getChildAt(i));
                if (!s.startsWith("<")) return s;
            }
        }
        return "<" + v.getClass().getSimpleName() + ">";
    }

    private static String trace(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        StringBuilder b = new StringBuilder(root.toString());
        int n = 0;
        for (StackTraceElement e : root.getStackTrace()) {
            if (!e.getClassName().startsWith("io.github.tanay7")) continue;
            b.append(" @ ").append(e.getClassName().replace("io.github.tanay7.tasks.", "")).append('.')
                    .append(e.getMethodName()).append(':').append(e.getLineNumber());
            if (++n == 3) break;
        }
        return b.toString();
    }
}
