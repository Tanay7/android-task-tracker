package io.github.tanay7.tasks.data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The filters, sort order and grouping of the Tasks page. Plain Java; saved as a short text. */
public final class TaskQuery {

    public static final int DUE_ANY = 0, DUE_OVERDUE = 1, DUE_TODAY = 2, DUE_WEEK = 3, DUE_NONE = 4, DUE_SCHEDULED = 5;
    public static final int SORT_SMART = 0, SORT_DUE = 1, SORT_PRIORITY = 2, SORT_CREATED = 3, SORT_UPDATED = 4,
            SORT_TITLE = 5, SORT_STATUS = 6;
    public static final int GROUP_NONE = 0, GROUP_STATUS = 1, GROUP_PROJECT = 2, GROUP_DUE = 3, GROUP_PRIORITY = 4;

    public String text = "";
    /** Empty = every status (finished ones only with {@link #showClosed}). */
    public final Set<Long> statuses = new LinkedHashSet<>();
    /** -1 = any project, 0 = no project. */
    public long project = -1;
    /** -1 = any tag. */
    public long tag = -1;
    public final Set<Integer> priorities = new LinkedHashSet<>();
    public int due = DUE_ANY;
    public boolean showClosed;
    public int sort = SORT_SMART;
    public boolean reverse;
    public int group = GROUP_NONE;

    public boolean isFiltered() {
        return !text.isEmpty() || !statuses.isEmpty() || project != -1 || tag != -1 || !priorities.isEmpty()
                || due != DUE_ANY;
    }

    public void clearFilters() {
        text = "";
        statuses.clear();
        project = -1;
        tag = -1;
        priorities.clear();
        due = DUE_ANY;
    }

    // ------------------------------------------------------------------ saving

    public String encode() {
        StringBuilder b = new StringBuilder();
        b.append("s=").append(join(statuses)).append(";p=").append(project).append(";t=").append(tag)
                .append(";pr=").append(join(priorities)).append(";d=").append(due).append(";c=").append(showClosed ? 1 : 0)
                .append(";o=").append(sort).append(";r=").append(reverse ? 1 : 0).append(";g=").append(group);
        return b.toString();
    }

    public static TaskQuery decode(String s) {
        TaskQuery q = new TaskQuery();
        if (s == null || s.isEmpty()) return q;
        for (String part : s.split(";")) {
            int eq = part.indexOf('=');
            if (eq < 0) continue;
            String k = part.substring(0, eq), v = part.substring(eq + 1);
            try {
                switch (k) {
                    case "s": for (String x : split(v)) q.statuses.add(Long.parseLong(x)); break;
                    case "p": q.project = Long.parseLong(v); break;
                    case "t": q.tag = Long.parseLong(v); break;
                    case "pr": for (String x : split(v)) q.priorities.add(Integer.parseInt(x)); break;
                    case "d": q.due = Integer.parseInt(v); break;
                    case "c": q.showClosed = v.equals("1"); break;
                    case "o": q.sort = Integer.parseInt(v); break;
                    case "r": q.reverse = v.equals("1"); break;
                    case "g": q.group = Integer.parseInt(v); break;
                    default: break;
                }
            } catch (NumberFormatException ignored) {
                // a damaged setting: keep the default for it
            }
        }
        return q;
    }

    private static String join(Set<?> set) {
        StringBuilder b = new StringBuilder();
        for (Object o : set) {
            if (b.length() > 0) b.append(',');
            b.append(o);
        }
        return b.toString();
    }

    private static String[] split(String v) {
        return v.isEmpty() ? new String[0] : v.split(",");
    }

    // ------------------------------------------------------------------ filtering

    /**
     * @param kinds      status id → kind
     * @param statusPos  status id → position (for sorting by status)
     * @param names      extra text to search per task id (project and tag names), may be null
     */
    public List<Model.Task> apply(List<Model.Task> all, Map<Long, Integer> kinds, Map<Long, Integer> statusPos,
                                  LocalDate today, final Map<Long, String> names) {
        return apply(all, kinds, statusPos, today, new Search.Lookup() {
            @Override public String project(long id) { return null; }
            @Override public String tag(long id) { return null; }
            @Override public String status(long id) { return null; }
            @Override public boolean blocked(Model.Task t) { return false; }
            @Override public boolean hasDependencies(Model.Task t) { return false; }
            @Override public String extra(Model.Task t) { return names != null ? names.get(t.id) : null; }
        });
    }

    /** As above, with names for #tag, +project and status: in the search text. */
    public List<Model.Task> apply(List<Model.Task> all, Map<Long, Integer> kinds, Map<Long, Integer> statusPos,
                                  LocalDate today, Search.Lookup lookup) {
        List<Model.Task> out = new ArrayList<>();
        Search search = Search.parse(text);
        long t0 = today.toEpochDay();
        for (Model.Task t : all) {
            Integer k = kinds.get(t.statusId);
            int kind = k == null ? Model.KIND_TODO : k;
            if (!statuses.isEmpty()) {
                if (!statuses.contains(t.statusId)) continue;
            } else if (!showClosed && Model.isClosed(kind) && !search.wantsClosed()) {
                continue;
            }
            if (project != -1 && t.projectId != project) continue;
            if (tag != -1 && !t.tagIds.contains(tag)) continue;
            if (!priorities.isEmpty() && !priorities.contains(t.priority)) continue;
            if (!dueMatches(t, t0, kind)) continue;
            if (!search.isEmpty() && !search.matches(t, kind, today, lookup)) continue;
            out.add(t);
        }
        Collections.sort(out, comparator(sort, statusPos, kinds));
        if (reverse) Collections.reverse(out);
        return out;
    }

    private boolean dueMatches(Model.Task t, long today, int kind) {
        switch (due) {
            case DUE_OVERDUE: return t.hasDue() && t.due < today && !Model.isClosed(kind);
            case DUE_TODAY: return t.hasDue() && t.due <= today && (t.due == today || !Model.isClosed(kind));
            case DUE_WEEK: return t.hasDue() && t.due >= today && t.due <= today + 6;
            case DUE_NONE: return !t.hasDue();
            case DUE_SCHEDULED: return t.hasDue();
            default: return true;
        }
    }

    // ------------------------------------------------------------------ sorting

    static int cmpDue(Model.Task a, Model.Task b) {
        boolean ha = a.hasDue(), hb = b.hasDue();
        if (ha != hb) return ha ? -1 : 1;
        if (a.due != b.due) return Long.compare(a.due, b.due);
        return Integer.compare(a.dueTime, b.dueTime);
    }

    public static Comparator<Model.Task> comparator(int sort, Map<Long, Integer> statusPos, Map<Long, Integer> kinds) {
        Comparator<Model.Task> byPriority = (a, b) -> Integer.compare(b.priority, a.priority);
        Comparator<Model.Task> byCreated = (a, b) -> Long.compare(b.created, a.created);
        switch (sort) {
            case SORT_DUE:
                return ((Comparator<Model.Task>) TaskQuery::cmpDue).thenComparing(byPriority).thenComparing(byCreated);
            case SORT_PRIORITY:
                return byPriority.thenComparing(TaskQuery::cmpDue).thenComparing(byCreated);
            case SORT_CREATED:
                return byCreated;
            case SORT_UPDATED:
                return (a, b) -> Long.compare(b.updated, a.updated);
            case SORT_TITLE:
                return (a, b) -> a.title.compareToIgnoreCase(b.title);
            case SORT_STATUS:
                return ((Comparator<Model.Task>) (a, b) -> Integer.compare(pos(statusPos, a), pos(statusPos, b)))
                        .thenComparing(TaskQuery::cmpDue).thenComparing(byPriority);
            default: {
                // pinned first, open before finished, then by date, then most important
                Comparator<Model.Task> pinned = (a, b) -> Boolean.compare(b.pinned, a.pinned);
                Comparator<Model.Task> closed = (a, b) -> Boolean.compare(isClosed(kinds, a), isClosed(kinds, b));
                return pinned.thenComparing(closed).thenComparing(TaskQuery::cmpDue).thenComparing(byPriority)
                        .thenComparing(byCreated);
            }
        }
    }

    private static int pos(Map<Long, Integer> statusPos, Model.Task t) {
        Integer p = statusPos == null ? null : statusPos.get(t.statusId);
        return p == null ? Integer.MAX_VALUE : p;
    }

    private static boolean isClosed(Map<Long, Integer> kinds, Model.Task t) {
        Integer k = kinds == null ? null : kinds.get(t.statusId);
        return k != null && Model.isClosed(k);
    }
}
