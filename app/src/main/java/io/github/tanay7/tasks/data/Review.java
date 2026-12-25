package io.github.tanay7.tasks.data;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** One week looked back on: what was finished, what slipped, and what comes next. */
public final class Review {

    public LocalDate from;
    /** Finished in the week, the latest first. */
    public final List<Model.Task> done = new ArrayList<>();
    /** Due in the week, that day over, and still open. */
    public final List<Model.Task> slipped = new ArrayList<>();
    /** Open and due in the seven days after the week. */
    public final List<Model.Task> next = new ArrayList<>();
    public final int[] perDay = new int[7];
    public int created, doneBefore, late;
    /** The day of the week with the most finished (0 = the first), or -1. */
    public int best = -1;

    public static Review of(List<Model.Task> tasks, Map<Long, Integer> kinds, LocalDate from, LocalDate today, ZoneId zone) {
        Review r = new Review();
        r.from = from;
        long first = from.toEpochDay(), now = today.toEpochDay();
        for (Model.Task t : tasks) {
            Integer k = kinds.get(t.statusId);
            int kind = k == null ? Model.KIND_TODO : k;
            long made = Stats.day(t.created, zone).toEpochDay();
            if (made >= first && made < first + 7) r.created++;
            if (kind == Model.KIND_DONE && t.completed > 0) {
                long day = Stats.day(t.completed, zone).toEpochDay();
                if (day >= first && day < first + 7) {
                    r.done.add(t);
                    r.perDay[(int) (day - first)]++;
                    if (t.hasDue() && day > t.due) r.late++;
                } else if (day >= first - 7 && day < first) {
                    r.doneBefore++;
                }
            } else if (!Model.isClosed(kind) && t.hasDue()) {
                if (t.due >= first && t.due < first + 7 && t.due < now) r.slipped.add(t);
                else if (t.due >= first + 7 && t.due < first + 14) r.next.add(t);
            }
        }
        for (int i = 0; i < 7; i++) if (r.perDay[i] > 0 && (r.best < 0 || r.perDay[i] > r.perDay[r.best])) r.best = i;
        r.done.sort((x, y) -> Long.compare(y.completed, x.completed));
        r.slipped.sort((x, y) -> y.priority != x.priority ? Integer.compare(y.priority, x.priority) : TaskQuery.cmpDue(x, y));
        r.next.sort(TaskQuery::cmpDue);
        return r;
    }
}
