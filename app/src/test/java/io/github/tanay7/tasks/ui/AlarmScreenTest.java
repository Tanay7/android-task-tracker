package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.view.View;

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

/** The full-screen alarm, and setting one (with several reminders) in the editor. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
public class AlarmScreenTest {

    private Context c;
    private Repo repo;

    @Before
    public void setUp() {
        Repo.reset();
        ShadowDialog.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        new Prefs(c).raw().edit().clear().commit();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private long add(String title, boolean alarm) {
        Model.Task t = new Model.Task();
        t.title = title;
        t.notes = "Papers are in the blue folder";
        t.statusId = repo.todoStatus();
        t.due = Ui.today().toEpochDay();
        t.dueTime = 17 * 60;
        t.remindOffset = 0;
        t.alarm = alarm;
        repo.save(t, null);
        return t.id;
    }

    private void ring(long id) {
        new io.github.tanay7.tasks.system.AlarmReceiver().onReceive(c, new Intent("io.github.tanay7.tasks.REMIND").putExtra("id", id));
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    private void tap(View root, String text) {
        View t = NotesPageTest.find(root, text);
        assertNotNull("no \"" + text + "\"", t);
        while (!t.hasOnClickListeners()) t = (View) t.getParent();
        t.performClick();
        idle();
    }

    @Test
    public void oneAlarmAfterTheOther() {
        long a = add("Take a xerox of the passport", true), b = add("Call the bank", true);
        ring(a);
        ring(b);
        ActivityController<AlarmActivity> ctl = Robolectric.buildActivity(AlarmActivity.class,
                new Intent(c, AlarmActivity.class).putExtra(AlarmActivity.EXTRA_ID, a)).setup();
        idle();
        ctl.recreate();
        idle();
        View root = ctl.get().getWindow().getDecorView();
        ScreensTest.shot(ctl.get(), "phone-alarm");
        tap(root, c.getString(R.string.snooze_10m));
        assertTrue(repo.task(a).remindAt > System.currentTimeMillis() + 9 * 60_000L);
        root = ctl.get().getWindow().getDecorView();
        assertNotNull("the other one that rings", NotesPageTest.find(root, "Call the bank"));
        assertFalse(ctl.get().isFinishing());
        tap(root, c.getString(R.string.mark_done));
        assertEquals(Model.KIND_DONE, repo.kind(repo.task(b).statusId));
        assertTrue(ctl.get().isFinishing());
        assertEquals(0, c.getSystemService(NotificationManager.class).getActiveNotifications().length);
    }

    @Test
    public void stoppedItStaysQuietly() {
        long a = add("Xerox", true);
        ring(a);
        AlarmActivity s = Robolectric.buildActivity(AlarmActivity.class,
                new Intent(c, AlarmActivity.class).putExtra(AlarmActivity.EXTRA_ID, a)).setup().get();
        idle();
        tap(s.getWindow().getDecorView(), c.getString(R.string.stop_alarm));
        assertTrue(s.isFinishing());
        assertEquals(1, c.getSystemService(NotificationManager.class).getActiveNotifications().length);
        // the notification's Done while the screen is open closes it
        ring(a);
        s = Robolectric.buildActivity(AlarmActivity.class, new Intent(c, AlarmActivity.class).putExtra(AlarmActivity.EXTRA_ID, a)).setup().get();
        repo.toggleDone(a);
        idle();
        assertTrue(s.isFinishing());
    }

    @Test
    public void severalRemindersInTheEditor() {
        long id = add("Exam", false);
        TaskActivity a = Robolectric.buildActivity(TaskActivity.class, new Intent(c, TaskActivity.class)
                .putExtra(TaskActivity.EXTRA_ID, id)).setup().get();
        idle();
        View root = a.getWindow().getDecorView();
        tap(root, c.getString(R.string.more_reminders));
        AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog();
        // 1 hour and 1 day before
        for (int i : new int[]{5, 7}) d.getListView().performItemClick(null, i, i);
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertNotNull(NotesPageTest.find(root, "1 day before, 1 h before"));
        tap(root, c.getString(R.string.nag));
        tap(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "Every 10 min");
        tap(root, c.getString(R.string.alarm_style));
        idle();
        ScreensTest.shot(a, "phone-editor-reminders");
        for (android.app.Dialog x = ShadowDialog.getLatestDialog(); x != null && x.isShowing(); x = null) x.dismiss();
        tap(root, c.getString(R.string.save));
        Model.Task t = repo.task(id);
        assertEquals("[60, 1440]", t.reminders.toString());
        assertEquals(10, t.nag);
        assertTrue(t.alarm);
    }
}
