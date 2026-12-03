package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertEquals;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/** Completion rates, on-time rate, streaks and the per-day counts. */
public class StatsTest {

    private static final ZoneId UTC = ZoneOffset.UTC;
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);
    private static final long TODO = 1, ACTIVE = 2, DONE = 3, CANCELLED = 4;
    private final Map<Long, Integer> kinds = new HashMap<>();
    private final List<Model.Task> tasks = new ArrayList<>();
    private long nextId = 1;

    public StatsTest() {
        kinds.put(TODO, Model.KIND_TODO);
        kinds.put(ACTIVE, Model.KIND_ACTIVE);
        kinds.put(DONE, Model.KIND_DONE);
        kinds.put(CANCELLED, Model.KIND_CANCELLED);
    }

    private static long at(LocalDate d, int hour) {
        return d.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli();
    }

    private Model.Task add(long status, LocalDate created, LocalDate due, LocalDate done) {
        Model.Task t = new Model.Task();
        t.id = nextId++;
        t.title = "t" + t.id;
        t.statusId = status;
        t.created = at(created, 9);
        t.due = due == null ? Model.NO_DATE : due.toEpochDay();
        t.completed = done == null ? 0 : at(done, 15);
        tasks.add(t);
        return t;
    }

    private Stats stats(int period) {
        return Stats.compute(tasks, kinds, TODAY, UTC, period, DayOfWeek.MONDAY);
    }

    @Test
    public void completionLeavesOutCancelled() {
        add(DONE, TODAY.minusDays(3), null, TODAY.minusDays(1));
        add(DONE, TODAY.minusDays(3), null, TODAY);
        add(TODO, TODAY.minusDays(2), null, null);
        add(CANCELLED, TODAY.minusDays(2), null, null);
        Stats s = stats(30);
        assertEquals(2, s.completion.done);
        assertEquals(3, s.completion.total);
        assertEquals(67, s.completion.percent());
        assertEquals(1, s.cancelled);
        assertEquals(2, s.completed);
    }

    @Test
    public void onTimeAndOverdue() {
        add(DONE, TODAY.minusDays(9), TODAY.minusDays(5), TODAY.minusDays(6)); // early
        add(DONE, TODAY.minusDays(9), TODAY.minusDays(5), TODAY.minusDays(5)); // on the day
        add(DONE, TODAY.minusDays(9), TODAY.minusDays(5), TODAY.minusDays(2)); // late
        add(TODO, TODAY.minusDays(9), TODAY.minusDays(1), null);               // overdue
        add(ACTIVE, TODAY.minusDays(9), TODAY.plusDays(1), null);              // due soon
        Stats s = stats(30);
        assertEquals(2, s.onTime.done);
        assertEquals(3, s.onTime.total);
        assertEquals(1, s.overdue);
        assertEquals(1, s.dueSoon);
        assertEquals(1, s.inProgress);
    }

    @Test
    public void todayCountsDueAndFinishedToday() {
        add(DONE, TODAY.minusDays(1), TODAY, TODAY);
        add(TODO, TODAY.minusDays(1), TODAY, null);
        add(DONE, TODAY.minusDays(4), TODAY.minusDays(2), TODAY); // overdue one finished today
        add(TODO, TODAY.minusDays(1), TODAY.plusDays(1), null);  // not today
        Stats s = stats(7);
        assertEquals(2, s.today.done);
        assertEquals(3, s.today.total);
    }

    @Test
    public void streaks() {
        for (int d : new int[]{0, 1, 2, 5, 6, 7, 8}) add(DONE, TODAY.minusDays(20), null, TODAY.minusDays(d));
        Stats s = stats(0);
        assertEquals(3, s.streak);
        assertEquals(4, s.bestStreak);
    }

    @Test
    public void streakSurvivesUntilTheDayEnds() {
        add(DONE, TODAY.minusDays(20), null, TODAY.minusDays(1));
        add(DONE, TODAY.minusDays(20), null, TODAY.minusDays(2));
        assertEquals(2, stats(0).streak);
    }

    @Test
    public void perDayBars() {
        add(DONE, TODAY.minusDays(20), null, TODAY);
        add(DONE, TODAY.minusDays(20), null, TODAY);
        add(DONE, TODAY.minusDays(20), null, TODAY.minusDays(6));
        Stats s = stats(7);
        assertEquals(7, s.perDay.length);
        assertEquals(2, s.perDay[6]);
        assertEquals(1, s.perDay[0]);
        assertEquals(TODAY.minusDays(6), s.perDayStart);
    }

    @Test
    public void periodLeavesOutOldWork() {
        add(DONE, TODAY.minusDays(200), null, TODAY.minusDays(190));
        add(DONE, TODAY.minusDays(3), null, TODAY.minusDays(1));
        assertEquals(1, stats(30).completed);
        assertEquals(2, stats(0).completed);
    }

    @Test
    public void byProjectAndPriority() {
        Model.Task a = add(DONE, TODAY.minusDays(3), null, TODAY);
        a.projectId = 7;
        a.priority = Model.P_HIGH;
        Model.Task b = add(TODO, TODAY.minusDays(3), null, null);
        b.projectId = 7;
        b.priority = Model.P_HIGH;
        Stats s = stats(30);
        assertEquals(1, s.byProject.get(7L).done);
        assertEquals(2, s.byProject.get(7L).total);
        assertEquals(2, s.byPriority[Model.P_HIGH].total);
    }

    @Test
    public void nothingAtAll() {
        Stats s = stats(30);
        assertEquals(0, s.completion.total);
        assertEquals(0, s.completion.percent());
        assertEquals(-1, s.avgDaysToComplete, 0.0001);
    }
}
