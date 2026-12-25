package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;

/** Streaks and rates of habits, and the progress of goals. */
@RunWith(RobolectricTestRunner.class)
public class HabitsGoalsTest {

    private Repo repo;
    private final long today = LocalDate.now().toEpochDay();

    @Before
    public void setUp() {
        Repo.reset();
        repo = Repo.get(RuntimeEnvironment.getApplication());
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private Model.Habit habit(String name, int target, int days) {
        Model.Habit h = new Model.Habit();
        h.name = name;
        h.target = target;
        h.days = days;
        repo.habits().save(h);
        return repo.habits().get(h.id);
    }

    @Test
    public void streaksGoOnUntilADayIsMissed() {
        long id = habit("Read", 1, 127).id;
        for (int back : new int[]{1, 2, 3, 5, 6, 7, 8, 9}) repo.habits().set(id, today - back, 1);
        Model.Habit h = repo.habits().get(id);
        assertEquals("today can still be done", 3, Habits.streak(h, today));
        assertEquals(5, Habits.best(h, today));
        repo.habits().tap(h, today);
        h = repo.habits().get(id);
        assertEquals(4, Habits.streak(h, today));
        assertArrayEquals(new int[]{9, 10}, Habits.rate(h, today - 29, today));
        repo.habits().tap(h, today);
        assertFalse("a second tap takes it back", Habits.done(repo.habits().get(id), today));
    }

    @Test
    public void severalTimesADay() {
        long id = habit("Water", 3, 127).id;
        for (int i = 1; i <= 3; i++) {
            repo.habits().tap(repo.habits().get(id), today);
            assertEquals(i, Habits.count(repo.habits().get(id), today));
            assertEquals(i == 3, Habits.done(repo.habits().get(id), today));
        }
    }

    @Test
    public void daysItIsNotForDontEndAStreak() {
        // Mondays and Thursdays
        long id = habit("Gym", 1, 1 | 8).id;
        LocalDate monday = LocalDate.of(2026, 3, 2);
        assertEquals(DayOfWeek.MONDAY, monday.getDayOfWeek());
        for (int d : new int[]{0, 3, 7, 10}) repo.habits().set(id, monday.plusDays(d).toEpochDay(), 1);
        Model.Habit h = repo.habits().get(id);
        assertEquals(4, Habits.streak(h, monday.plusDays(13).toEpochDay()));
        assertEquals("Monday is over", 0, Habits.streak(h, monday.plusDays(15).toEpochDay()));
        assertFalse(Habits.isFor(h, monday.plusDays(1).toEpochDay()));
        assertArrayEquals(new int[]{4, 5}, Habits.rate(h, monday.toEpochDay(), monday.plusDays(15).toEpochDay()));
    }

    @Test
    public void deletedComesBackWithItsHistoryAndArchivedIsNotForToday() {
        Model.Habit h = habit("Walk", 1, 127);
        repo.habits().set(h.id, today - 1, 1);
        h = repo.habits().get(h.id);
        repo.habits().delete(h.id);
        assertNull(repo.habits().get(h.id));
        repo.habits().restore(h);
        Model.Habit back = repo.habits().get(h.id);
        assertEquals("Walk", back.name);
        assertEquals(1, Habits.streak(back, today));
        assertEquals(1, repo.habits().on(today).size());
        back.archived = true;
        repo.habits().save(back);
        assertTrue(repo.habits().on(today).isEmpty());
        assertEquals(1, repo.habits().all().size());
    }

    private long task(String title) {
        Model.Task t = new Model.Task();
        t.title = title;
        t.statusId = repo.todoStatus();
        repo.save(t, null);
        return t.id;
    }

    @Test
    public void goalsCountTheirTasks() {
        Model.Goal g = new Model.Goal();
        g.name = "Learn to swim";
        g.target = today + 30;
        long id = repo.goals().save(g);
        long a = task("Find a pool"), b = task("Buy goggles"), c = task("Give up"), other = task("Other");
        Repo.Change ch = repo.setGoal(Arrays.asList(a, b, c), id);
        assertEquals(3, repo.goals().get(id).total);
        repo.toggleDone(a);
        repo.setStatus(Collections.singletonList(c), repo.firstOfKind(Model.KIND_CANCELLED).id);
        Model.Goal now = repo.goals().get(id);
        assertEquals("cancelled ones don't count", 2, now.total);
        assertEquals(0.5f, now.progress(), 0.001f);
        assertEquals(0, repo.task(other).goalId);
        repo.goals().delete(id);
        assertEquals("the tasks stay", 0, repo.task(a).goalId);
        repo.goals().save(g);
        assertEquals(1, ch.before.stream().filter(t -> t.id == a).count());
    }
}
