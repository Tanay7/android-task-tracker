package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Looper;
import android.view.DragEvent;
import android.view.View;
import android.view.ViewGroup;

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
import org.robolectric.util.ReflectionHelpers;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.system.PhoneCalendar;

/** The week, the day by the hour, the timeline, and the phone's events in them. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
public class CalendarViewsTest {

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

    private Model.Task task(String title, long start, long due, int time, int estimate, int priority) {
        Model.Task t = new Model.Task();
        t.title = title;
        t.statusId = repo.todoStatus();
        t.start = start;
        t.due = due;
        t.dueTime = time;
        t.estimate = estimate;
        t.priority = priority;
        repo.save(t, null);
        return t;
    }

    private MainActivity main(int view) {
        new Prefs(c).calendarView(view);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.show(Prefs.TAB_CALENDAR);
        idle();
        return a;
    }

    /** A drag event as Android would send it. */
    static DragEvent drag(int action, long task, float x, float y, Object local) {
        DragEvent e = ReflectionHelpers.callConstructor(DragEvent.class);
        ClipDescription d = new ClipDescription("task", new String[]{ClipDescription.MIMETYPE_TEXT_PLAIN});
        ReflectionHelpers.setField(e, "mAction", action);
        ReflectionHelpers.setField(e, "mX", x);
        ReflectionHelpers.setField(e, "mY", y);
        ReflectionHelpers.setField(e, "mClipDescription", d);
        ReflectionHelpers.setField(e, "mLocalState", local);
        if (action == DragEvent.ACTION_DROP) {
            ReflectionHelpers.setField(e, "mClipData", new ClipData(d, new ClipData.Item(String.valueOf(task))));
        }
        return e;
    }

    private static View.OnDragListener target(View v) {
        Object info = ReflectionHelpers.callInstanceMethod(View.class, v, "getListenerInfo");
        return ReflectionHelpers.getField(info, "mOnDragListener");
    }

    private static boolean drop(View on, long task, float x, float y, Object local) {
        View.OnDragListener l = target(on);
        assertNotNull(l);
        assertTrue(l.onDrag(on, drag(DragEvent.ACTION_DRAG_STARTED, task, 0, 0, local)));
        l.onDrag(on, drag(DragEvent.ACTION_DRAG_ENTERED, task, x, y, local));
        l.onDrag(on, drag(DragEvent.ACTION_DRAG_LOCATION, task, x, y, local));
        boolean done = l.onDrag(on, drag(DragEvent.ACTION_DROP, task, x, y, local));
        l.onDrag(on, drag(DragEvent.ACTION_DRAG_ENDED, task, 0, 0, local));
        idle();
        return done;
    }

    private static <T extends View> T find(View v, Class<T> type) {
        if (type.isInstance(v)) return type.cast(v);
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                T f = find(((ViewGroup) v).getChildAt(i), type);
                if (f != null) return f;
            }
        }
        return null;
    }

    /** The nearest view around {@code v} that takes drops. */
    private static View around(View v) {
        while (target(v) == null) v = (View) v.getParent();
        return v;
    }

    @Test
    public void dayByTheHour() {
        Model.Task meeting = task("Team meeting", Model.NO_DATE, today, 10 * 60, 60, 2);
        task("Call Sam", Model.NO_DATE, today, 10 * 60 + 30, 0, 0);
        task("Write the report", Model.NO_DATE, today, 14 * 60, 120, 3);
        Model.Task gym = task("Gym", Model.NO_DATE, today, Model.NO_TIME, 45, 0);
        Model.Task late = task("Pay the bill", Model.NO_DATE, today - 2, Model.NO_TIME, 0, 4);
        MainActivity a = main(CalendarPage.DAY);
        View root = a.getWindow().getDecorView();
        HoursView hours = find(root, HoursView.class);
        assertEquals(3, hours.getChildCount());
        ((android.widget.ScrollView) hours.getParent()).scrollTo(0, hours.y(8 * 60));
        ScreensTest.shot(a, "phone-day");
        // both at half past ten share the width
        assertTrue(hours.getChildAt(0).getWidth() < hours.getWidth() / 2);
        assertTrue(hours.getChildAt(2).getWidth() > hours.getWidth() / 2);

        assertTrue(drop(hours, gym.id, 300, hours.y(16 * 60 + 10), 0));
        assertEquals("to the nearest quarter", 16 * 60 + 15, repo.task(gym.id).dueTime);
        assertTrue(drop(hours, late.id, 300, hours.y(18 * 60), 0));
        assertEquals(today, repo.task(late.id).due);
        assertEquals(18 * 60, repo.task(late.id).dueTime);
        // held in its middle
        drop(hours, meeting.id, 300, hours.y(12 * 60) + 90, 90);
        assertEquals(12 * 60, repo.task(meeting.id).dueTime);
        HabitsGoalsScreenTest.described(root, c.getString(R.string.undo));
        View undo = NotesPageTest.find(root, c.getString(R.string.undo));
        undo.performClick();
        idle();
        assertEquals(10 * 60, repo.task(meeting.id).dueTime);
        // back to the tray: no time
        View tray = around(NotesPageTest.find(root, c.getString(R.string.tap_an_hour)));
        assertTrue(drop(tray, meeting.id, 10, 10, 0));
        assertEquals(Model.NO_TIME, repo.task(meeting.id).dueTime);
        assertEquals(today, repo.task(meeting.id).due);
        // tapping an hour adds a task there
        long now = android.os.SystemClock.uptimeMillis();
        hours.onTouchEvent(android.view.MotionEvent.obtain(now, now, android.view.MotionEvent.ACTION_DOWN, 300, hours.y(20 * 60 + 40), 0));
        hours.performClick();
        idle();
        AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog();
        find(d.getWindow().getDecorView(), android.widget.EditText.class).setText("Read");
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        Model.Task read = null;
        for (Model.Task t : repo.tasks()) if (t.title.equals("Read")) read = t;
        assertEquals(20 * 60 + 30, read.dueTime);
        assertEquals(today, read.due);
    }

    @Test
    public void weekWithTasksMovedBetweenDays() {
        long monday = Ui.today().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay();
        Model.Task t = task("Buy paint", Model.NO_DATE, monday, Model.NO_TIME, 0, 2);
        task("Dentist", Model.NO_DATE, monday + 2, 9 * 60, 30, 3);
        task("Water the plants", Model.NO_DATE, monday + 2, Model.NO_TIME, 0, 0);
        task("Party", Model.NO_DATE, monday + 5, 19 * 60, 0, 0);
        Model.Task some = task("Clean the garage", Model.NO_DATE, Model.NO_DATE, Model.NO_TIME, 0, 0);
        MainActivity a = main(CalendarPage.WEEK);
        View root = a.getWindow().getDecorView();
        ScreensTest.shot(a, "phone-week");
        View friday = around(HabitsGoalsScreenTest.described(root, Ui.longDay(monday + 4)));
        assertTrue(drop(friday, t.id, 5, 5, 0));
        assertEquals(monday + 4, repo.task(t.id).due);
        assertTrue(drop(around(NotesPageTest.find(root, c.getString(R.string.no_date))), t.id, 5, 5, 0));
        assertEquals(Model.NO_DATE, repo.task(t.id).due);
        drop(around(HabitsGoalsScreenTest.described(root, Ui.longDay(monday + 1))), some.id, 5, 5, 0);
        assertEquals(monday + 1, repo.task(some.id).due);
        HabitsGoalsScreenTest.described(root, c.getString(R.string.next_week)).performClick();
        idle();
        assertNull(NotesPageTest.find(root, "Dentist"));
        assertNotNull(HabitsGoalsScreenTest.described(root, Ui.longDay(monday + 9)));
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    public void weekSideBySideOnATablet() {
        long monday = Ui.today().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay();
        Model.Task t = task("Buy paint", Model.NO_DATE, monday, Model.NO_TIME, 0, 2);
        repo.addSamples();
        MainActivity a = main(CalendarPage.WEEK);
        View root = a.getWindow().getDecorView();
        ScreensTest.shot(a, "tablet-week");
        View sunday = around(HabitsGoalsScreenTest.described(root, Ui.longDay(monday + 6)));
        drop(sunday, t.id, 5, 5, 0);
        assertEquals(monday + 6, repo.task(t.id).due);
        ScreensTest.shot(main(CalendarPage.DAY), "tablet-day");
        ScreensTest.shot(main(CalendarPage.TIMELINE), "tablet-timeline");
    }

    @Test
    public void timelineWithArrows() {
        Model.Task plan = task("Plan the kitchen", today - 6, today + 3, Model.NO_TIME, 0, 0);
        Model.Subtask s1 = new Model.Subtask(), s2 = new Model.Subtask();
        s1.title = "Measure";
        s1.done = true;
        s2.title = "Choose";
        List<Model.Subtask> subs = new ArrayList<>();
        subs.add(s1);
        subs.add(s2);
        repo.save(plan, subs);
        Model.Task buy = task("Buy the tiles", today + 4, today + 9, Model.NO_TIME, 0, 0);
        buy.dependsOn.add(plan.id);
        repo.save(buy, null);
        Model.Task lay = task("Lay the floor", today + 8, today + 18, Model.NO_TIME, 0, 0);
        lay.dependsOn.add(buy.id);
        repo.save(lay, null);
        task("Late", Model.NO_DATE, today - 3, Model.NO_TIME, 0, 0);
        task("No date at all", Model.NO_DATE, Model.NO_DATE, Model.NO_TIME, 0, 0);
        MainActivity a = main(CalendarPage.TIMELINE);
        TimelineView v = find(a.getWindow().getDecorView(), TimelineView.class);
        assertEquals(4, v.getChildCount());
        ScreensTest.shot(a, "phone-timeline");
        View bar = HabitsGoalsScreenTest.described(v, "Buy the tiles");
        int day = v.x(today + 1) - v.x(today);
        assertTrue(drop(v, buy.id, bar.getLeft() + 10 + 2 * day, bar.getTop(), new float[]{bar.getLeft() + 10, 2}));
        assertEquals(today + 6, repo.task(buy.id).start);
        assertEquals(today + 11, repo.task(buy.id).due);
        assertFalse("dropped where it was", drop(v, buy.id, 10, 0, new float[]{10, 2}));
        HabitsGoalsScreenTest.described(v, "Lay the floor").performClick();
        assertEquals(lay.id, shadowOf(a).getNextStartedActivity().getLongExtra(TaskActivity.EXTRA_ID, 0));
        for (int zoom : new int[]{0, 2}) {
            new Prefs(c).timelineZoom(zoom);
            main(CalendarPage.TIMELINE);
        }
    }

    /** Stands in for Android's calendar. */
    public static class FakeCalendar extends ContentProvider {
        static Object[][] rows;
        static int asked;
        @Override public boolean onCreate() { return true; }
        @Override public Cursor query(Uri uri, String[] p, String s, String[] args, String sort) {
            asked++;
            MatrixCursor m = new MatrixCursor(p);
            for (Object[] r : rows) m.addRow(r);
            return m;
        }
        @Override public String getType(Uri uri) { return null; }
        @Override public Uri insert(Uri uri, ContentValues v) { throw new AssertionError("only read"); }
        @Override public int delete(Uri uri, String s, String[] a) { throw new AssertionError("only read"); }
        @Override public int update(Uri uri, ContentValues v, String s, String[] a) { throw new AssertionError("only read"); }
    }

    @Test
    public void phoneCalendarEvents() throws Exception {
        LocalDate d = Ui.today();
        long utc = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        FakeCalendar.rows = new Object[][]{
                {1L, "Lunch with Ria", Repo.millis(d, 13 * 60), Repo.millis(d, 14 * 60), 0, 0xFFE11D48, "Cafe"},
                {2L, "Holiday", utc, utc + 86400000L, 1, 0xFF12A150, null},
                {3L, null, Repo.millis(d, 23 * 60), Repo.millis(d.plusDays(1), 60), 0, 0xFF0284C7, ""}};
        Robolectric.setupContentProvider(FakeCalendar.class, "com.android.calendar");
        task("Report", Model.NO_DATE, today, 9 * 60, 60, 0);
        MainActivity a = main(CalendarPage.DAY);
        View root = a.getWindow().getDecorView();
        assertNull("off at first", NotesPageTest.find(root, "Holiday"));
        HabitsGoalsScreenTest.described(root, c.getString(R.string.phone_calendar_show)).performClick();
        assertEquals(Manifest.permission.READ_CALENDAR, shadowOf(a).getLastRequestedPermission().requestedPermissions[0]);
        a.onRequestPermissionsResult(MainActivity.REQ_CALENDAR, new String[0], new int[0]);
        idle();
        assertFalse("not allowed", new Prefs(c).phoneCalendar());
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.READ_CALENDAR);
        HabitsGoalsScreenTest.described(root, c.getString(R.string.phone_calendar_show)).performClick();
        PhoneCalendar.waitForIt();
        idle();
        assertNotNull(NotesPageTest.find(root, "Holiday"));
        HoursView hours = find(root, HoursView.class);
        assertEquals("report, lunch, and the one over midnight", 3, hours.getChildCount());
        ((android.widget.ScrollView) hours.getParent()).scrollTo(0, hours.y(8 * 60));
        ScreensTest.shot(a, "phone-day-events");
        View lunch = NotesPageTest.find(root, "Lunch with Ria");
        while (!lunch.hasOnClickListeners()) lunch = (View) lunch.getParent();
        lunch.performClick();
        Intent open = shadowOf(a).getNextStartedActivity();
        assertEquals("content://com.android.calendar/events/1", open.getDataString());
        // over midnight: also on the next day, until one
        HabitsGoalsScreenTest.described(root, c.getString(R.string.next_day)).performClick();
        PhoneCalendar.waitForIt();
        idle();
        assertNull(NotesPageTest.find(root, "Holiday"));
        assertEquals(1, hours.getChildCount());
        // the month marks the day and lists them
        ((CalendarPage) a.currentPage()).open(CalendarPage.MONTH, today);
        idle();
        assertNotNull(NotesPageTest.find(root, "Lunch with Ria"));
        ScreensTest.shot(a, "phone-month-events");
        PhoneCalendar.waitForIt();
        idle();
        int asked = FakeCalendar.asked;
        for (int i = 0; i < 3; i++) {
            a.refreshNow();
            PhoneCalendar.waitForIt();
            idle();
        }
        assertEquals("not read again and again", asked, FakeCalendar.asked);
        ((CalendarPage) a.currentPage()).open(CalendarPage.WEEK, today);
        idle();
        assertNotNull(NotesPageTest.find(root, "Holiday"));
    }
}
