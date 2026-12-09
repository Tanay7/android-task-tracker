package io.github.tanay7.tasks.data;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Search text with operators, as typed in the Tasks search box. Words match the title, notes,
 * project and tags; every part must match.
 *
 * <pre>
 *   word  "exact phrase"           in the title, notes, project or tags
 *   -word  -#tag  -is:done          leaves out what matches
 *   #tag  +project  status:name     by name (quotes for spaces: #"to buy")
 *   !urgent !high !medium !low !none   or !4 … !0
 *   due:today tomorrow overdue week month none any 2026-12-24
 *   before:2026-12-24  after:2026-12-24
 *   is:open done cancelled closed active waiting pinned repeating overdue late blocked timer
 *   has:subtasks attachments notes reminder due estimate time dependencies
 * </pre>
 */
public final class Search {

    /** What a search needs to know beyond the task itself. */
    public interface Lookup {
        String project(long id);

        String tag(long id);

        String status(long id);

        /** Waits on a task that isn't finished. */
        boolean blocked(Model.Task t);

        /** Waits on other tasks at all. */
        boolean hasDependencies(Model.Task t);

        /** Extra text to search for plain words (project and tag names). */
        String extra(Model.Task t);
    }

    private static final class Term {
        boolean not;
        String key; // null for a plain word or phrase
        String value;
    }

    private final List<Term> terms = new ArrayList<>();
    private boolean wantsClosed;

    private Search() {}

    public static Search parse(String text) {
        Search s = new Search();
        for (String token : tokens(text == null ? "" : text)) {
            Term t = new Term();
            String v = token;
            if (v.length() > 1 && v.startsWith("-")) {
                t.not = true;
                v = v.substring(1);
            }
            if (v.length() > 1 && (v.charAt(0) == '#' || v.charAt(0) == '+' || v.charAt(0) == '!')) {
                t.key = v.substring(0, 1);
                t.value = v.substring(1);
            } else {
                int colon = v.indexOf(':');
                String key = colon > 0 ? v.substring(0, colon).toLowerCase(Locale.ROOT) : "";
                if (colon > 0 && colon < v.length() - 1 && isOperator(key)) {
                    t.key = key;
                    t.value = v.substring(colon + 1);
                } else {
                    t.value = v;
                }
            }
            t.value = unquote(t.value).toLowerCase(Locale.getDefault());
            if (t.value.isEmpty()) continue;
            if (!t.not && "is".equals(t.key) && (t.value.equals("done") || t.value.equals("cancelled")
                    || t.value.equals("closed") || t.value.equals("canceled") || t.value.equals("late"))) s.wantsClosed = true;
            if (!t.not && "status".equals(t.key)) s.wantsClosed = true;
            s.terms.add(t);
        }
        return s;
    }

    private static boolean isOperator(String key) {
        switch (key) {
            case "is": case "has": case "due": case "before": case "after": case "status": case "tag": case "project":
                return true;
            default:
                return false;
        }
    }

    /** Splits on spaces, keeping "quoted parts" together (also after an operator: #"to buy"). */
    static List<String> tokens(String text) {
        List<String> out = new ArrayList<>();
        StringBuilder b = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '"' || ch == '“' || ch == '”') {
                quoted = !quoted;
                b.append('"');
            } else if (Character.isWhitespace(ch) && !quoted) {
                if (b.length() > 0) out.add(b.toString());
                b.setLength(0);
            } else {
                b.append(ch);
            }
        }
        if (b.length() > 0) out.add(b.toString());
        return out;
    }

    private static String unquote(String v) {
        return v.replace("\"", "").trim();
    }

    public boolean isEmpty() {
        return terms.isEmpty();
    }

    /** Asks for finished or cancelled tasks, which the list otherwise hides. */
    public boolean wantsClosed() {
        return wantsClosed;
    }

    public boolean matches(Model.Task t, int kind, LocalDate today, Lookup lookup) {
        for (Term term : terms) {
            if (matches(term, t, kind, today, lookup) == term.not) return false;
        }
        return true;
    }

    private static boolean matches(Term term, Model.Task t, int kind, LocalDate today, Lookup l) {
        String v = term.value;
        long d0 = today.toEpochDay();
        if (term.key == null) {
            String extra = l != null ? l.extra(t) : null;
            String hay = (t.title + "\n" + t.notes + (extra != null ? "\n" + extra : "")).toLowerCase(Locale.getDefault());
            return hay.contains(v);
        }
        switch (term.key) {
            case "#":
            case "tag":
                if (l == null) return false;
                for (Long id : t.tagIds) if (same(l.tag(id), v)) return true;
                return false;
            case "+":
            case "project":
                return l != null && same(l.project(t.projectId), v);
            case "status":
                return l != null && same(l.status(t.statusId), v);
            case "!":
                return t.priority == priority(v);
            case "due":
                return due(v, t, kind, today);
            case "before": {
                LocalDate when = date(v, today);
                return when != null && t.hasDue() && t.due < when.toEpochDay();
            }
            case "after": {
                LocalDate when = date(v, today);
                return when != null && t.hasDue() && t.due > when.toEpochDay();
            }
            case "is":
                switch (v) {
                    case "open": return !Model.isClosed(kind);
                    case "todo": return kind == Model.KIND_TODO;
                    case "active": case "doing": case "started": return kind == Model.KIND_ACTIVE;
                    case "waiting": return kind == Model.KIND_WAITING;
                    case "done": case "finished": case "complete": case "completed": return kind == Model.KIND_DONE;
                    case "cancelled": case "canceled": return kind == Model.KIND_CANCELLED;
                    case "closed": return Model.isClosed(kind);
                    case "pinned": return t.pinned;
                    case "repeating": case "recurring": return t.repeats();
                    case "overdue": return t.hasDue() && t.due < d0 && !Model.isClosed(kind);
                    case "late": return t.hasDue() && t.completed > 0 && kind == Model.KIND_DONE
                            && java.time.Instant.ofEpochMilli(t.completed).atZone(java.time.ZoneId.systemDefault())
                            .toLocalDate().toEpochDay() > t.due;
                    case "blocked": return l != null && l.blocked(t) && !Model.isClosed(kind);
                    case "timer": case "running": return t.timerStart > 0;
                    default: return false;
                }
            case "has":
                switch (v) {
                    case "subtask": case "subtasks": return t.subTotal > 0;
                    case "attachment": case "attachments": case "file": case "files": case "photo": case "photos":
                        return t.attachments > 0;
                    case "note": case "notes": return !t.notes.isEmpty();
                    case "reminder": case "reminders": return t.remindAt > 0 || t.remindOffset >= 0;
                    case "due": case "date": return t.hasDue();
                    case "estimate": return t.estimate > 0;
                    case "time": return t.spent > 0 || t.timerStart > 0;
                    case "dependency": case "dependencies": case "deps": return l != null && l.hasDependencies(t);
                    default: return false;
                }
            default:
                return false;
        }
    }

    private static boolean same(String name, String v) {
        return name != null && name.toLowerCase(Locale.getDefault()).equals(v);
    }

    static int priority(String v) {
        switch (v) {
            case "4": case "urgent": case "u": return Model.P_URGENT;
            case "3": case "high": case "h": return Model.P_HIGH;
            case "2": case "medium": case "med": case "m": return Model.P_MEDIUM;
            case "1": case "low": case "l": return Model.P_LOW;
            case "0": case "none": case "no": return Model.P_NONE;
            default: return -1;
        }
    }

    private static boolean due(String v, Model.Task t, int kind, LocalDate today) {
        long d0 = today.toEpochDay();
        switch (v) {
            case "none": case "no": return !t.hasDue();
            case "any": case "yes": return t.hasDue();
            case "overdue": return t.hasDue() && t.due < d0 && !Model.isClosed(kind);
            case "today": return t.hasDue() && t.due == d0;
            case "tomorrow": return t.hasDue() && t.due == d0 + 1;
            case "yesterday": return t.hasDue() && t.due == d0 - 1;
            case "week": return t.hasDue() && t.due >= d0 && t.due <= d0 + 6;
            case "thisweek": {
                long start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay();
                return t.hasDue() && t.due >= start && t.due <= start + 6;
            }
            case "month": return t.hasDue() && t.due >= d0 && t.due <= d0 + 30;
            default: {
                LocalDate when = date(v, today);
                return when != null && t.hasDue() && t.due == when.toEpochDay();
            }
        }
    }

    /** "2026-12-24", "today", "tomorrow" or "+3" (days from today), else null. */
    static LocalDate date(String v, LocalDate today) {
        if (v.equals("today")) return today;
        if (v.equals("tomorrow")) return today.plusDays(1);
        if (v.equals("yesterday")) return today.minusDays(1);
        if (v.matches("[+-]\\d{1,4}")) return today.plusDays(Integer.parseInt(v.replace("+", "")));
        try {
            return LocalDate.parse(v);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
