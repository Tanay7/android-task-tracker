package io.github.tanay7.tasks.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.app.NotificationManager;
import android.content.Context;

import java.util.Collections;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;

import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/** The focus timer: sessions count as tracked time, breaks follow, a long one after every few, and it survives being closed. */
@RunWith(RobolectricTestRunner.class)
public class FocusTest {

    private static final long MIN = 60_000L;
    private Context c;
    private Repo repo;
    private long task;

    @Before
    public void setUp() {
        Repo.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        new Prefs(c).raw().edit().clear().commit();
        c.getSharedPreferences("focus", Context.MODE_PRIVATE).edit().clear().commit();
        Shadows.shadowOf((Application) c).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
        Reminders.createChannels(c);
        Model.Task t = new Model.Task();
        t.title = "Write the report";
        t.statusId = repo.todoStatus();
        repo.save(t, Collections.emptyList());
        task = t.id;
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    @Test
    public void aSessionIsTrackedTimeThenABreak() {
        long now = System.currentTimeMillis();
        Focus.start(c, task, now);
        Focus.State s = Focus.state(c, now);
        assertEquals(Focus.WORK, s.phase);
        assertEquals(25 * MIN, s.remaining(now));
        assertTrue(repo.task(task).timerStart > 0);
        assertTrue(Focus.covers(c, task));
        // working on it moves it to In progress, like the task's own timer
        assertEquals(Model.KIND_ACTIVE, repo.kind(repo.task(task).statusId));

        // the alarm comes late: the session still ends on time
        Focus.check(c, now + 27 * MIN);
        s = Focus.state(c, now + 27 * MIN);
        assertEquals(Focus.BREAK, s.phase);
        assertEquals(1, s.today);
        assertEquals(0, repo.task(task).timerStart);
        assertEquals(25 * 60, repo.task(task).spent);
        assertEquals(now + 30 * MIN, s.end);
        assertFalse(Focus.covers(c, task));

        // the break ends: the next session waits for Start
        Focus.check(c, now + 31 * MIN);
        assertEquals(Focus.READY, Focus.state(c, now + 31 * MIN).phase);
        Focus.next(c, now + 40 * MIN);
        assertEquals(Focus.WORK, Focus.state(c, now + 40 * MIN).phase);
    }

    @Test
    public void pauseStopsTheClockAndResumeGoesOn() {
        long now = System.currentTimeMillis();
        Focus.start(c, task, now);
        Focus.pause(c, now + 10 * MIN);
        Focus.State s = Focus.state(c, now + 10 * MIN);
        assertTrue(s.paused());
        assertEquals(15 * MIN, s.remaining(now + 60 * MIN));
        assertEquals(10 * 60, repo.task(task).spent);
        assertEquals(0, repo.task(task).timerStart);
        // nothing runs out while paused
        Focus.check(c, now + 60 * MIN);
        assertEquals(Focus.WORK, Focus.state(c, now + 60 * MIN).phase);

        Focus.resume(c, now + 60 * MIN);
        s = Focus.state(c, now + 60 * MIN);
        assertFalse(s.paused());
        assertEquals(now + 75 * MIN, s.end);
        Focus.check(c, now + 75 * MIN);
        assertEquals(25 * 60, repo.task(task).spent);
    }

    @Test
    public void aLongBreakAfterEveryFewSessions() {
        new Prefs(c).focusRounds(2);
        long now = System.currentTimeMillis();
        Focus.start(c, task, now);
        Focus.next(c, now + 5 * MIN); // break now
        assertEquals(Focus.BREAK, Focus.state(c, now + 5 * MIN).phase);
        Focus.next(c, now + 6 * MIN); // skip the break
        Focus.check(c, now + 31 * MIN);
        Focus.State s = Focus.state(c, now + 31 * MIN);
        assertEquals(Focus.LONG_BREAK, s.phase);
        assertEquals(2, s.today);
        assertEquals(15 * MIN, s.length);
        assertEquals((5 + 25) * 60, repo.task(task).spent);
    }

    @Test
    public void stopKeepsTheTimeSoFarAndClearsTheNotification() {
        long now = System.currentTimeMillis();
        Focus.start(c, task, now);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        assertEquals(1, nm.getActiveNotifications().length);
        Focus.stop(c, now + 7 * MIN);
        assertFalse(Focus.state(c).active());
        assertEquals(7 * 60, repo.task(task).spent);
        assertEquals(0, nm.getActiveNotifications().length);
    }

    @Test
    public void anotherTaskTakesOverAndADeletedTaskEndsIt() {
        Model.Task t = new Model.Task();
        t.title = "Second";
        t.statusId = repo.todoStatus();
        repo.save(t, Collections.emptyList());
        long now = System.currentTimeMillis();
        Focus.start(c, task, now);
        Focus.start(c, t.id, now + 3 * MIN);
        assertEquals(t.id, Focus.state(c).task);
        assertEquals(3 * 60, repo.task(task).spent);
        assertTrue(repo.task(t.id).timerStart > 0);

        repo.delete(Collections.singletonList(t.id));
        Focus.check(c, now + 4 * MIN);
        assertFalse(Focus.state(c).active());
    }
}
