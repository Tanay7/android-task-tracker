package io.github.tanay7.tasks.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.service.notification.StatusBarNotification;

import java.time.LocalDate;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowAlarmManager;

import io.github.tanay7.tasks.data.Habits;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Notes;
import io.github.tanay7.tasks.data.Repo;

/** Reminders of notes, single things on a checklist and habits: one alarm, for whatever is next. */
@RunWith(RobolectricTestRunner.class)
public class NoteAlarmsTest {

    private static final long MIN = 60_000L;
    private Context c;
    private Repo repo;

    @Before
    public void setUp() {
        Repo.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        idle();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    private Long alarm() {
        idle();
        for (ShadowAlarmManager.ScheduledAlarm a : shadowOf(c.getSystemService(AlarmManager.class)).getScheduledAlarms()) {
            if (AlarmReceiver.ACTION_NOTES.equals(shadowOf(a.operation).getSavedIntent().getAction())) return a.getTriggerAtMs();
        }
        return null;
    }

    private Notification shown(String tag, long id) {
        for (StatusBarNotification s : c.getSystemService(NotificationManager.class).getActiveNotifications()) {
            if (tag.equals(s.getTag()) && s.getId() == id) return s.getNotification();
        }
        return null;
    }

    private void checkedAgo(long ms) {
        c.getSharedPreferences("alarms", Context.MODE_PRIVATE).edit().putLong("notes_checked", System.currentTimeMillis() - ms).commit();
    }

    private void ring() {
        new AlarmReceiver().onReceive(c, new Intent(AlarmReceiver.ACTION_NOTES));
    }

    @Test
    public void theNextOneHasTheAlarm() {
        assertNull(alarm());
        long now = System.currentTimeMillis();
        long id = repo.notes().add(0, Notes.parse("take a xerox\nbuy a pen"));
        Model.NoteItem xerox = repo.notes().get(id).items.get(0), pen = repo.notes().get(id).items.get(1);
        repo.notes().remind(pen, now + 60 * MIN);
        assertEquals(now + 60 * MIN, (long) alarm());
        repo.notes().remind(xerox, now + 30 * MIN);
        assertEquals(now + 30 * MIN, (long) alarm());
        repo.notes().tick(xerox, true);
        assertEquals("done: it needn't ring", now + 60 * MIN, (long) alarm());
        repo.notes().delete(id);
        assertNull(alarm());
    }

    @Test
    public void whatCameWhileThePhoneWasOffStillShows() {
        long now = System.currentTimeMillis();
        long id = repo.notes().add(0, Notes.parse("take a xerox\nold"));
        idle();
        checkedAgo(3 * 24 * 60 * MIN);
        Model.NoteItem xerox = repo.notes().get(id).items.get(0);
        repo.notes().remind(xerox, now - 20 * MIN);
        repo.notes().remind(repo.notes().get(id).items.get(1), now - 40 * 60 * MIN);
        assertTrue("at once", alarm() <= now);
        ring();
        Notification n = shown(NoteAlarms.TAG_ITEM, xerox.id);
        assertEquals("take a xerox", n.extras.getString(Notification.EXTRA_TITLE));
        assertEquals("Quick list", n.extras.getString(Notification.EXTRA_TEXT));
        assertNull("days late is too late", shown(NoteAlarms.TAG_ITEM, repo.notes().get(id).items.get(1).id));
        assertNull("once", alarm());

        // its buttons
        new AlarmReceiver().onReceive(c, new Intent(AlarmReceiver.ACTION_ITEM_SNOOZE).putExtra(AlarmReceiver.EXTRA_ID, xerox.id));
        assertNull(shown(NoteAlarms.TAG_ITEM, xerox.id));
        assertTrue(alarm() > now + 50 * MIN);
        new AlarmReceiver().onReceive(c, new Intent(AlarmReceiver.ACTION_ITEM_DONE).putExtra(AlarmReceiver.EXTRA_ID, xerox.id));
        assertEquals(1, repo.notes().get(id).done());
        assertNull(alarm());
    }

    @Test
    public void aWholeListAndANote() {
        long now = System.currentTimeMillis();
        long list = repo.notes().add(0, Notes.parse("milk\n[x] bread\neggs"));
        long note = repo.notes().create(Notes.KIND_TEXT, "Call Sam", "about the trip");
        checkedAgo(5 * MIN);
        repo.notes().remind(list, now - MIN);
        repo.notes().remind(note, now - MIN);
        ring();
        assertEquals("• milk\n• eggs", shown(NoteAlarms.TAG_NOTE, list).extras.getString(Notification.EXTRA_TEXT));
        assertEquals("Call Sam", shown(NoteAlarms.TAG_NOTE, note).extras.getString(Notification.EXTRA_TITLE));
        repo.notes().delete(note);
        idle();
        assertNull("its reminder goes with it", shown(NoteAlarms.TAG_NOTE, note));
        assertNotNull(shown(NoteAlarms.TAG_NOTE, list));
    }

    @Test
    public void habitsRemindOnTheirDaysUntilDone() {
        long today = LocalDate.now().toEpochDay();
        Model.Habit h = new Model.Habit();
        h.name = "Walk";
        h.emoji = "🚶";
        h.remind = 0;
        repo.habits().save(h);
        // midnight has passed today: tomorrow's is next
        checkedAgo(0);
        repo.habits().set(h.id, today - 1, 1);
        assertEquals(Repo.millis(LocalDate.now().plusDays(1), 0), (long) alarm());
        checkedAgo(24 * 60 * MIN);
        ring();
        Notification n = shown(NoteAlarms.TAG_HABIT, h.id);
        assertEquals("🚶 Walk", n.extras.getString(Notification.EXTRA_TITLE));
        assertTrue(n.extras.getString(Notification.EXTRA_TEXT).startsWith("1 day done"));
        new AlarmReceiver().onReceive(c, new Intent(AlarmReceiver.ACTION_HABIT_DONE).putExtra(AlarmReceiver.EXTRA_ID, h.id));
        assertTrue(Habits.done(repo.habits().get(h.id), today));
        assertNull(shown(NoteAlarms.TAG_HABIT, h.id));
        // only on the day after tomorrow's weekday
        h.days = 1 << (LocalDate.now().plusDays(2).getDayOfWeek().getValue() - 1);
        repo.habits().save(h);
        assertEquals(Repo.millis(LocalDate.now().plusDays(2), 0), (long) alarm());
    }
}
