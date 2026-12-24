package io.github.tanay7.tasks.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlarmManager;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeMap;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowAlarmManager;

import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/** Reminder alarms: only the next ones are set (Android crashes an app with more than 500), topped up as they ring. */
@RunWith(RobolectricTestRunner.class)
public class RemindersTest {

    private static final long MIN = 60_000L;
    private Context c;
    private Repo repo;

    @Before
    public void setUp() {
        Repo.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        new Prefs(c).raw().edit().clear().commit();
        shadowOf(Looper.getMainLooper()).idle();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private long add(String title, long remindAt) {
        Model.Task t = new Model.Task();
        t.title = title;
        t.statusId = repo.todoStatus();
        t.remindAt = remindAt;
        repo.save(t, Collections.emptyList());
        return t.id;
    }

    /** Task id → time of its alarm. */
    private TreeMap<Long, Long> alarms() {
        TreeMap<Long, Long> out = new TreeMap<>();
        for (ShadowAlarmManager.ScheduledAlarm a : shadowOf(c.getSystemService(AlarmManager.class)).getScheduledAlarms()) {
            Intent i = shadowOf(a.operation).getSavedIntent();
            if (AlarmReceiver.ACTION_REMIND.equals(i.getAction())) out.put(i.getLongExtra(AlarmReceiver.EXTRA_ID, 0), a.getTriggerAtMs());
        }
        return out;
    }

    @Test
    public void onlyTheNextRemindersHaveAnAlarm() {
        long now = System.currentTimeMillis();
        List<Long> ids = new ArrayList<>();
        // the latest first: each new one is sooner than all before it
        for (int i = 0; i < 260; i++) ids.add(add("t" + i, now + (1000 - i) * MIN));
        assertTrue("never near Android's 500: " + alarms().size(), alarms().size() <= 2 * Reminders.MAX_ALARMS);
        Reminders.scheduleAll(c);
        TreeMap<Long, Long> set = alarms();
        assertEquals(Reminders.MAX_ALARMS, set.size());
        assertTrue("the soonest is set", set.containsKey(ids.get(259)));
        assertFalse("the last one waits", set.containsKey(ids.get(0)));

        // finishing one gives its alarm to the next in line
        repo.toggleDone(ids.get(259));
        assertFalse(alarms().containsKey(ids.get(259)));
        new AlarmReceiver().onReceive(c, new Intent(AlarmReceiver.ACTION_REMIND).putExtra(AlarmReceiver.EXTRA_ID, ids.get(258)));
        set = alarms();
        assertEquals(Reminders.MAX_ALARMS, set.size());
        assertTrue(set.containsKey(ids.get(159)));
    }

    @Test
    public void movedAndRemovedRemindersFollow() {
        long now = System.currentTimeMillis();
        long id = add("Call", now + 30 * MIN);
        assertEquals(now + 30 * MIN, (long) alarms().get(id));
        repo.snooze(id, now + 90 * MIN);
        assertEquals(now + 90 * MIN, (long) alarms().get(id));
        repo.delete(Collections.singletonList(id));
        assertTrue(alarms().isEmpty());
    }

    @Test
    public void setAgainAfterARestartOrAClockChange() {
        long id = add("Call", System.currentTimeMillis() + 30 * MIN);
        c.getSystemService(AlarmManager.class).cancelAll();
        assertTrue(alarms().isEmpty());
        new SystemReceiver().onReceive(c, new Intent(Intent.ACTION_BOOT_COMPLETED));
        assertTrue(alarms().containsKey(id));
    }

    @Test
    public void anUpdateDropsTheAlarmsOfOlderVersionsOnce() {
        c.getSharedPreferences("alarms", Context.MODE_PRIVATE).edit().clear().commit();
        assertTrue(Reminders.dropOldAlarms(c));
        assertFalse(Reminders.dropOldAlarms(c));
    }
}
