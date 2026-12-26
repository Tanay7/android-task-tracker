package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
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
import org.robolectric.shadows.ShadowDialog;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.QuickParse;
import io.github.tanay7.tasks.data.Repo;

/** "How to use": its text is complete, its examples do what it says about them, and its buttons lead somewhere. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
public class GuideTest {

    private Context c;
    private Repo repo;

    @Before
    public void setUp() {
        Repo.reset();
        ShadowDialog.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        new Prefs(c).raw().edit().clear().putBoolean("seen_welcome", true).commit();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS);
    }

    private static List<TextView> texts(View v, List<TextView> out) {
        if (v instanceof TextView) out.add((TextView) v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) texts(((ViewGroup) v).getChildAt(i), out);
        return out;
    }

    private static View see(Activity a, String text) {
        for (TextView t : texts(a.getWindow().getDecorView(), new ArrayList<>())) {
            if (!(t instanceof EditText) && t.isShown() && t.getText().toString().replaceAll("[\u2060\u200B]", "").equals(text)) return t;
        }
        return null;
    }

    private static void tap(Activity a, String text) {
        View t = see(a, text);
        assertNotNull("no \"" + text + "\"", t);
        while (!t.hasOnClickListeners()) t = (View) t.getParent();
        t.performClick();
        idle();
    }

    private static EditText field(View v) {
        for (TextView t : texts(v, new ArrayList<>())) if (t instanceof EditText) return (EditText) t;
        return null;
    }

    private GuideActivity open(String topic) {
        GuideActivity a = Robolectric.buildActivity(GuideActivity.class, GuideActivity.open(c, topic)).setup().get();
        idle();
        return a;
    }

    // ---------------------------------------------------------------- the text

    @Test
    public void everyTopicIsComplete() {
        List<Guide.Topic> topics = Guide.topics(c);
        assertTrue(topics.size() + " topics", topics.size() >= 50);
        Set<String> ids = new HashSet<>();
        for (Guide.Topic t : topics) assertTrue("twice: " + t.id, ids.add(t.id));
        for (Guide.Topic t : topics) {
            assertNotEquals(t.id + " has no picture " + t.icon, 0, Guide.icon(c, t.icon));
            assertFalse(t.id, t.title.isEmpty() || t.summary.isEmpty() || t.words.isEmpty() || t.area.isEmpty());
            assertFalse(t.id + " leads nowhere", t.open.isEmpty() || t.next.isEmpty());
            for (String n : t.next) assertTrue(t.id + " leads to " + n, ids.contains(n) && !n.equals(t.id));
            for (String[] o : t.open) {
                assertFalse(t.id + " has a button without a name", o[1].isEmpty());
                assertTrue(t.id + " opens " + o[0], GuideActivity.target(c, o[0], t.id) != null
                        || Arrays.asList("quickadd", "tile", "thought_tile", "widget").contains(o[0]));
            }
            int examples = 0;
            for (Guide.Block b : t.blocks) {
                if (b.kind == Guide.EXAMPLE || b.kind == Guide.ADD || b.kind == Guide.FIND) examples++;
                String all = b.text + b.more;
                assertFalse(t.id + " has a name that isn't one: " + all, all.contains("{") || all.contains("}") || all.matches("(?s).*%[0-9a-z].*"));
                assertEquals(t.id + ": " + all, 0, all.chars().filter(x -> x == '*').count() % 2);
                assertEquals(t.id + ": " + all, 0, all.chars().filter(x -> x == '`').count() % 2);
                assertFalse(t.id + " has an empty line", b.text.isEmpty());
                if (b.kind == Guide.ADD || b.kind == Guide.FIND || b.kind == Guide.WORD) assertFalse(t.id + ": " + b.text, b.more.isEmpty());
            }
            // the last three explain, they have nothing to try
            if (!Arrays.asList("settings", "privacy", "trouble").contains(t.id)) assertTrue(t.id + " has no example", examples > 0);
        }
        for (String help : new String[]{"habits", "goals", "review", "everything", "export", "backup", "restore", "focus", "look",
                "organise", "trash", "rules", "fields", "statuses", "quick", "search"}) assertTrue(help, ids.contains(help));
        assertEquals(Tips.TEXTS.length, Tips.TOPICS.length);
        for (String tip : Tips.TOPICS) assertTrue(tip, ids.contains(tip));
    }

    /** What quick add makes of a text, in short. */
    private static String made(String text, LocalDate today) {
        QuickParse.Result r = QuickParse.parse(text, today);
        return r.title + (r.due == null ? "" : " | " + r.due) + (r.time < 0 ? "" : String.format(" | %02d:%02d", r.time / 60, r.time % 60))
                + (r.priority < 0 ? "" : " | !" + r.priority) + (r.tags.isEmpty() ? "" : " | #" + String.join(" #", r.tags))
                + (r.project == null ? "" : " | +" + r.project) + (r.repeat.isEmpty() ? "" : " | " + r.repeat);
    }

    @Test
    public void quickAddUnderstandsEveryExample() {
        // a Wednesday
        LocalDate today = LocalDate.of(2026, 12, 2);
        StringBuilder all = new StringBuilder();
        for (Guide.Topic t : Guide.topics(c)) {
            for (Guide.Block b : t.blocks) {
                if (b.kind != Guide.ADD) continue;
                assertTrue(b.text, QuickParse.parse(b.text, today).hasExtras());
                all.append(made(b.text, today)).append("   <- ").append(b.text).append(" = ").append(Guide.plain(b.more)).append('\n');
            }
        }
        System.out.println(all);
        assertEquals("Call mum | 2026-12-03 | 18:00 | !3 | #family", made("Call mum tomorrow 6pm #family !high", today));
        assertEquals("Report | 2026-12-04 | 17:00 | +Work", made("Report fri 5pm +Work", today));
        assertEquals("Team lunch | 2026-12-07 | 12:00 | #food | +Work", made("Team lunch next week noon +Work #food", today));
        assertEquals("Pick up the parcel | 2026-12-02 | 20:00", made("Pick up the parcel tonight", today));
    }

    /** Each word of the long list is understood, and none of them stays in the title. */
    @Test
    public void quickAddKnowsEveryWordOfTheList() {
        LocalDate today = LocalDate.of(2026, 12, 2);
        int n = 0;
        for (Guide.Block b : Guide.topic(c, "words").blocks) {
            if (b.kind != Guide.WORD) continue;
            for (String word : b.text.split(", | or ")) {
                word = word.replace("…", "").trim();
                assertEquals(word, "Something", QuickParse.parse("Something " + word, today).title);
                assertTrue(word, QuickParse.parse("Something " + word, today).hasExtras());
                n++;
            }
        }
        assertTrue(n + " words", n > 60);
        String[][] says = {{"tom", "2026-12-03"}, {"wed", "2026-12-09"}, {"next friday", "2026-12-04"}, {"weekend", "2026-12-05"},
                {"this week", "2026-12-04"}, {"next week", "2026-12-07"}, {"this month", "2026-12-31"}, {"next month", "2027-01-01"},
                {"next year", "2027-01-01"}, {"in two months", "2027-02-02"}, {"24th of dec", "2026-12-24"}, {"24 dec 2027", "2027-12-24"},
                {"by friday", "2026-12-04"}, {"5pm", "2026-12-02 | 17:00"}, {"at 5", "2026-12-02 | 05:00"}, {"morning", "2026-12-02 | 09:00"},
                {"evening", "2026-12-02 | 18:00"}, {"tonight", "2026-12-02 | 20:00"}, {"midnight", "2026-12-02 | 00:00"}};
        for (String[] s : says) assertEquals(s[0], "X | " + s[1], made("X " + s[0], today));
    }

    /** Runs an example of the search on tasks made to fit it, and on some that don't. */
    @Test
    public void searchFindsWhatTheExamplesSay() {
        long today = LocalDate.now().toEpochDay();
        task("Tidy", Model.NO_DATE, Model.P_NONE);
        task("Late", today - 2, Model.P_LOW);
        Model.Task high = task("High", today + 3, Model.P_HIGH), home = task("Late at home", today - 2, Model.P_LOW),
                stuck = task("Stuck", today + 30, Model.P_LOW), done = task("Done", today - 9, Model.P_HIGH);
        home.tagIds.add(repo.tagId("home", 0xFF16A34A));
        repo.save(home, null);
        stuck.dependsOn = new ArrayList<>(Arrays.asList(high.id));
        repo.save(stuck, null);
        repo.toggleDone(done.id);
        String[][] says = {{"!high due:week", "High"}, {"due:overdue -#home", "Late"}, {"is:blocked", "Stuck"},
                {"is:done !high", "Done"}, {"due:none !none", "Tidy"}, {"has:attachments", ""}};
        Set<String> tested = new HashSet<>();
        MainActivity m = Robolectric.buildActivity(MainActivity.class).setup().get();
        for (String[] s : says) {
            m.onNewIntent(GuideActivity.target(c, "find:" + s[0], "search"));
            idle();
            StringBuilder found = new StringBuilder();
            for (Model.Task t : m.currentPage().visibleTasks()) found.append(found.length() == 0 ? "" : ",").append(t.title);
            assertEquals(s[0], s[1], found.toString());
            tested.add(s[0]);
        }
        for (Guide.Topic t : Guide.topics(c)) {
            for (Guide.Block b : t.blocks) if (b.kind == Guide.FIND) assertTrue("not tested: " + b.text, tested.contains(b.text));
        }
    }

    private Model.Task task(String title, long due, int priority) {
        Model.Task t = new Model.Task();
        t.title = title;
        t.due = due;
        t.priority = priority;
        t.statusId = repo.todoStatus();
        repo.save(t, null);
        return repo.task(t.id);
    }

    // ---------------------------------------------------------------- the screens

    @Test
    public void findsATopicAndOpensIt() {
        GuideActivity a = open(null);
        assertNotNull(see(a, c.getString(R.string.how_to_use)));
        assertNotNull(see(a, "Every word quick add knows"));
        ScreensTest.shot(a, "guide");
        field(a.getWindow().getDecorView()).setText("battery");
        idle();
        assertNotNull(see(a, "When something doesn’t work"));
        assertNull(see(a, "Every word quick add knows"));
        ScreensTest.shot(a, "guide-search");
        tap(a, "When something doesn’t work");
        Intent i = shadowOf(a).getNextStartedActivity();
        assertEquals("trouble", i.getStringExtra(GuideActivity.EXTRA_TOPIC));
        assertEquals("battery", i.getStringExtra(GuideActivity.EXTRA_FIND));
        // further down than one screen
        GuideActivity t = Robolectric.buildActivity(GuideActivity.class, i.putExtra(GuideActivity.EXTRA_FIND, "maker of the app")).setup().get();
        idle();
        assertTrue("scrolled to the line", t.scroll.getScrollY() > 0);
        ScreensTest.shot(t, "guide-found");
        field(a.getWindow().getDecorView()).setText("zzzz");
        idle();
        tap(a, c.getString(R.string.guide_all));
        assertNotNull(see(a, "Every word quick add knows"));
    }

    @Test
    public void everyTopicCanBeShown() {
        for (Guide.Topic t : Guide.topics(c)) {
            GuideActivity a = open(t.id);
            assertNotNull(t.id, see(a, t.title));
            for (String[] o : t.open) assertNotNull(t.id, see(a, o[1]));
            a.finish();
        }
    }

    @Test
    public void picturesOfTopics() {
        if (System.getenv("SCREENSHOTS") == null) return;
        for (String id : new String[]{"start", "quick", "words", "reminders", "examples", "lists", "search", "day", "rules", "backup"}) {
            GuideActivity a = open(id);
            ScreensTest.shot(a, "guide-" + id);
            a.scroll.scrollBy(0, Ui.dp(a, 720));
            idle();
            ScreensTest.shot(a, "guide-" + id + "-2");
            a.finish();
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-xhdpi")
    public void onATabletInTheDark() {
        GuideActivity a = open("search");
        ScreensTest.shot(a, "guide-tablet");
        assertNotNull(see(a, "Search like a pro"));
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp-port-mdpi")
    public void onATinyPhone() {
        for (String id : new String[]{"words", "search", "reminders"}) {
            GuideActivity a = open(id);
            for (TextView t : texts(a.getWindow().getDecorView(), new ArrayList<>())) {
                if (t.isShown() && t.getText().length() > 0) assertTrue(id + ": " + t.getText(), t.getWidth() > 0 && t.getHeight() > 0);
            }
            ScreensTest.shot(a, "guide-tiny-" + id);
            a.finish();
        }
    }

    @Test
    public void triesAnExampleInQuickAdd() {
        GuideActivity a = open("quick");
        tap(a, "Report fri 5pm +Work");
        AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog();
        View top = d.getWindow().getDecorView();
        assertEquals("Report fri 5pm +Work", field(top).getText().toString());
        ScreensTest.shot(top, "guide-try");
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals(1, repo.tasks().size());
        assertEquals("Report", repo.tasks().get(0).title);
        assertEquals(17 * 60, repo.tasks().get(0).dueTime);
        tap(a, c.getString(R.string.undo));
        assertTrue(repo.tasks().isEmpty());
    }

    @Test
    public void triesASearchAndLeadsBack() {
        task("High", LocalDate.now().toEpochDay() + 1, Model.P_HIGH);
        task("Other", Model.NO_DATE, Model.P_LOW);
        GuideActivity a = open("search");
        tap(a, "!high due:week");
        Intent i = shadowOf(a).getNextStartedActivity();
        MainActivity m = Robolectric.buildActivity(MainActivity.class, i).setup().get();
        idle();
        assertNotNull(see(m, "High"));
        assertNull(see(m, "Other"));
        ScreensTest.shot(m, "guide-to-tasks");
        tap(m, c.getString(R.string.guide_back));
        assertEquals("search", shadowOf(m).getNextStartedActivity().getStringExtra(GuideActivity.EXTRA_TOPIC));
    }

    @Test
    public void opensTheViewItIsAbout() {
        int[][] views = {{0, CalendarPage.MONTH}, {1, CalendarPage.WEEK}, {2, CalendarPage.DAY}, {3, CalendarPage.TIMELINE}};
        String[] names = {"month", "week", "day", "timeline"};
        for (int[] v : views) {
            MainActivity m = Robolectric.buildActivity(MainActivity.class, GuideActivity.target(c, names[v[0]], names[v[0]])).setup().get();
            idle();
            assertEquals(names[v[0]], v[1], m.prefs.calendarView());
            m.finish();
        }
        MainActivity m = Robolectric.buildActivity(MainActivity.class, GuideActivity.target(c, "matrix", "matrix")).setup().get();
        idle();
        assertTrue(m.prefs.boardMatrix());
        assertNotNull(see(m, c.getString(R.string.matrix_do)));
        // the app was open already
        m.onNewIntent(GuideActivity.target(c, "board", "board"));
        idle();
        assertFalse(m.prefs.boardMatrix());
    }

    @Test
    public void canBeFoundFromTheApp() {
        MainActivity m = Robolectric.buildActivity(MainActivity.class).setup().get();
        idle();
        // an empty app offers it
        tap(m, c.getString(R.string.how_to_use));
        assertEquals(GuideActivity.class.getName(), shadowOf(m).getNextStartedActivity().getComponent().getClassName());
        SettingsActivity s = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        idle();
        tap(s, c.getString(R.string.how_to_use));
        assertEquals(GuideActivity.class.getName(), shadowOf(s).getNextStartedActivity().getComponent().getClassName());
        ScreensTest.shot(s, "guide-settings");
        HabitsActivity h = Robolectric.buildActivity(HabitsActivity.class).setup().get();
        idle();
        ArrayList<View> help = new ArrayList<>();
        h.getWindow().getDecorView().findViewsWithText(help, c.getString(R.string.how_to_use), View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        help.get(0).performClick();
        assertEquals("habits", shadowOf(h).getNextStartedActivity().getStringExtra(GuideActivity.EXTRA_TOPIC));
    }
}
