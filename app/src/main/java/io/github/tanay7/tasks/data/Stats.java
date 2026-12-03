package io.github.tanay7.tasks.data;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Completion rates and the other numbers on the Stats page. Plain Java: computed from the task list.
 *
 * <p>A period of N days looks at the tasks that mattered in it: created in it, due in it (up to
 * today) or finished in it. The completion rate is the share of those that are done, leaving out
 * cancelled ones. "All time" looks at every task.
 */
public final class Stats {

    public static final class Rate {
        public int done;
        public int total;

        public float value() {
            return total == 0 ? 0f : done / (float) total;
        }

        public int percent() {
            return Math.round(value() * 100);
        }
    }

    public int periodDays;
    public LocalDate periodStart;

    public int scope;
    public int created;
    public int completed;
    public int cancelled;
    public int open;
    public int inProgress;
    public int waiting;
    public int overdue;
    public int dueSoon;

    public final Rate completion = new Rate();
    public final Rate onTime = new Rate();
    public final Rate today = new Rate();
    public final Rate week = new Rate();
    public final Rate subtasks = new Rate();

    /** Average days from creation to completion, -1 if nothing was finished. */
    public double avgDaysToComplete = -1;
    public int streak;
    public int bestStreak;

    /** Completions per day from {@link #perDayStart}, the last one being today. */
    public int[] perDay = new int[0];
    public LocalDate perDayStart;

    /** Created and completed per week, last 12 weeks (index 11 = this week). */
    public static final int WEEKS = 12;
    public final int[] createdPerWeek = new int[WEEKS];
    public final int[] completedPerWeek = new int[WEEKS];
    public LocalDate firstWeekStart;

    /** Status id → number of tasks in scope. */
    public final Map<Long, Integer> byStatus = new LinkedHashMap<>();
    public final Map<Long, Rate> byProject = new LinkedHashMap<>();
    public final Map<Long, Rate> byTag = new LinkedHashMap<>();
    public final Rate[] byPriority = new Rate[Model.PRIORITY_COUNT];
    /** Completions in the period by weekday, Monday first. */
    public final int[] byWeekday = new int[7];
    /** Completions in the period by hour of the day. */
    public final int[] byHour = new int[24];
    /** All-time completions by epoch day (for the heatmap and streaks). */
    public final Map<Long, Integer> doneByDay = new HashMap<>();

    public long trackedSeconds;
    public final Map<Long, Long> trackedByProject = new LinkedHashMap<>();
    /** Finished tasks with an estimate: minutes estimated vs seconds tracked. */
    public int estimated;
    public long estimateMinutes;
    public long estimateSpentSeconds;

    public Stats() {
        for (int i = 0; i < byPriority.length; i++) byPriority[i] = new Rate();
    }

    public static LocalDate day(long millis, ZoneId zone) {
        return Instant.ofEpochMilli(millis).atZone(zone).toLocalDate();
    }

    /**
     * @param kinds     status id → {@link Model} kind (unknown ids count as to do)
     * @param periodDays 0 for all time
     * @param weekStart first day of the week (Monday or Sunday)
     */
    public static Stats compute(List<Model.Task> tasks, Map<Long, Integer> kinds, LocalDate today, ZoneId zone,
                                int periodDays, DayOfWeek weekStart) {
        Stats s = new Stats();
        s.periodDays = periodDays;
        LocalDate start = periodDays > 0 ? today.minusDays(periodDays - 1) : null;
        s.periodStart = start;
        long todayDay = today.toEpochDay();
        LocalDate weekFrom = today.with(TemporalAdjusters.previousOrSame(weekStart));
        LocalDate weekTo = weekFrom.plusDays(6);
        s.firstWeekStart = weekFrom.minusWeeks(WEEKS - 1);

        int bars = periodDays > 0 ? Math.min(periodDays, 90) : 30;
        s.perDay = new int[bars];
        s.perDayStart = today.minusDays(bars - 1);

        double daysSum = 0;
        int daysCount = 0;

        for (Model.Task t : tasks) {
            if (t.deleted != 0) continue;
            Integer k = kinds.get(t.statusId);
            int kind = k == null ? Model.KIND_TODO : k;
            boolean done = kind == Model.KIND_DONE;
            boolean cancelled = kind == Model.KIND_CANCELLED;
            LocalDate createdOn = day(t.created, zone);
            LocalDate doneOn = done && t.completed > 0 ? day(t.completed, zone) : null;
            LocalDate due = t.hasDue() ? LocalDate.ofEpochDay(t.due) : null;

            // ---- independent of the period
            if (doneOn != null) s.doneByDay.merge(doneOn.toEpochDay(), 1, Integer::sum);
            if (!Model.isClosed(kind) && due != null) {
                if (t.due < todayDay) s.overdue++;
                else if (t.due <= todayDay + 2) s.dueSoon++;
            }
            boolean todayTask = (due != null && due.equals(today) && !cancelled) || today.equals(doneOn);
            if (todayTask) {
                s.today.total++;
                if (done) s.today.done++;
            }
            boolean weekTask = (due != null && !due.isBefore(weekFrom) && !due.isAfter(weekTo) && !cancelled)
                    || (doneOn != null && !doneOn.isBefore(weekFrom) && !doneOn.isAfter(weekTo));
            if (weekTask) {
                s.week.total++;
                if (done) s.week.done++;
            }
            if (!createdOn.isBefore(s.firstWeekStart)) {
                int w = (int) ((createdOn.toEpochDay() - s.firstWeekStart.toEpochDay()) / 7);
                if (w >= 0 && w < WEEKS) s.createdPerWeek[w]++;
            }
            if (doneOn != null && !doneOn.isBefore(s.firstWeekStart)) {
                int w = (int) ((doneOn.toEpochDay() - s.firstWeekStart.toEpochDay()) / 7);
                if (w >= 0 && w < WEEKS) s.completedPerWeek[w]++;
            }
            if (doneOn != null && !doneOn.isBefore(s.perDayStart) && !doneOn.isAfter(today)) {
                s.perDay[(int) (doneOn.toEpochDay() - s.perDayStart.toEpochDay())]++;
            }

            // ---- in the period?
            boolean inScope = start == null
                    || !createdOn.isBefore(start)
                    || (due != null && !due.isBefore(start) && !due.isAfter(today))
                    || (doneOn != null && !doneOn.isBefore(start));
            if (!inScope) continue;
            s.scope++;
            s.byStatus.merge(t.statusId, 1, Integer::sum);
            if (start == null || !createdOn.isBefore(start)) s.created++;
            if (cancelled) s.cancelled++;
            else if (kind == Model.KIND_ACTIVE) s.inProgress++;
            else if (kind == Model.KIND_WAITING) s.waiting++;
            else if (!done) s.open++;

            boolean finishedInPeriod = doneOn != null && (start == null || !doneOn.isBefore(start));
            if (finishedInPeriod) {
                s.completed++;
                s.byWeekday[doneOn.getDayOfWeek().getValue() - 1]++;
                ZonedDateTime at = Instant.ofEpochMilli(t.completed).atZone(zone);
                s.byHour[at.getHour()]++;
                daysSum += Math.max(0, (t.completed - t.created) / 86_400_000d);
                daysCount++;
                if (due != null) {
                    s.onTime.total++;
                    if (!doneOn.isAfter(due)) s.onTime.done++;
                }
                if (t.estimate > 0) {
                    s.estimated++;
                    s.estimateMinutes += t.estimate;
                    s.estimateSpentSeconds += t.spent;
                }
            }

            if (!cancelled) {
                s.completion.total++;
                if (done) s.completion.done++;
                Rate p = s.byProject.get(t.projectId);
                if (p == null) s.byProject.put(t.projectId, p = new Rate());
                p.total++;
                if (done) p.done++;
                int pr = Math.max(0, Math.min(Model.PRIORITY_COUNT - 1, t.priority));
                s.byPriority[pr].total++;
                if (done) s.byPriority[pr].done++;
                for (Long tag : t.tagIds) {
                    Rate r = s.byTag.get(tag);
                    if (r == null) s.byTag.put(tag, r = new Rate());
                    r.total++;
                    if (done) r.done++;
                }
                s.subtasks.total += t.subTotal;
                s.subtasks.done += t.subDone;
            }
            if (t.spent > 0) {
                s.trackedSeconds += t.spent;
                s.trackedByProject.merge(t.projectId, t.spent, Long::sum);
            }
        }
        s.avgDaysToComplete = daysCount == 0 ? -1 : daysSum / daysCount;
        streaks(s, todayDay);
        return s;
    }

    /** Current streak: days in a row with something finished, up to today (or yesterday if nothing yet today). */
    static void streaks(Stats s, long today) {
        long d = s.doneByDay.containsKey(today) ? today : today - 1;
        int cur = 0;
        while (s.doneByDay.containsKey(d)) {
            cur++;
            d--;
        }
        s.streak = cur;
        int best = 0;
        for (Long day : s.doneByDay.keySet()) {
            if (s.doneByDay.containsKey(day - 1)) continue; // not the start of a run
            int run = 0;
            long x = day;
            while (s.doneByDay.containsKey(x)) {
                run++;
                x++;
            }
            best = Math.max(best, run);
        }
        s.bestStreak = best;
    }
}
