package io.github.tanay7.tasks.data;

import java.time.LocalDate;

/**
 * Repeat rules, stored as text: {@code UNIT:INTERVAL[:EXTRA][;after]}.
 * <ul>
 *   <li>{@code D:n} every n days</li>
 *   <li>{@code W:n:mask} every n weeks on the weekdays in mask (bit 0 = Monday … bit 6 = Sunday; 0 = the due date's weekday)</li>
 *   <li>{@code M:n:day} every n months on that day of the month (31 = the last day; 0 = the due date's day)</li>
 *   <li>{@code Y:n} every n years</li>
 * </ul>
 * {@code ;after} counts from the day the task was finished instead of its due date.
 */
public final class Recurrence {

    private Recurrence() {}

    public static final char DAILY = 'D', WEEKLY = 'W', MONTHLY = 'M', YEARLY = 'Y';
    public static final int WEEKDAYS = 0b0011111, WEEKEND = 0b1100000;

    /** A parsed rule. */
    public static final class Rule {
        public char unit;
        public int interval = 1;
        public int extra;
        public boolean after;

        public Rule() {}

        public Rule(char unit, int interval, int extra, boolean after) {
            this.unit = unit;
            this.interval = Math.max(1, interval);
            this.extra = extra;
            this.after = after;
        }

        @Override
        public String toString() {
            StringBuilder b = new StringBuilder().append(unit).append(':').append(interval);
            if (unit == WEEKLY || unit == MONTHLY) b.append(':').append(extra);
            if (after) b.append(";after");
            return b.toString();
        }
    }

    public static String daily(int n) {
        return new Rule(DAILY, n, 0, false).toString();
    }

    public static String weekly(int n, int mask) {
        return new Rule(WEEKLY, n, mask, false).toString();
    }

    public static String monthly(int n, int day) {
        return new Rule(MONTHLY, n, day, false).toString();
    }

    public static String yearly(int n) {
        return new Rule(YEARLY, n, 0, false).toString();
    }

    /** Null for an empty or unreadable rule. */
    public static Rule parse(String rule) {
        if (rule == null || rule.isEmpty()) return null;
        try {
            boolean after = rule.endsWith(";after");
            String body = after ? rule.substring(0, rule.length() - 6) : rule;
            String[] parts = body.split(":");
            if (parts.length < 2 || parts[0].length() != 1) return null;
            char unit = parts[0].charAt(0);
            if (unit != DAILY && unit != WEEKLY && unit != MONTHLY && unit != YEARLY) return null;
            int interval = Integer.parseInt(parts[1]);
            int extra = parts.length > 2 ? Integer.parseInt(parts[2]) : 0;
            if (interval < 1 || interval > 999) return null;
            if (unit == WEEKLY && (extra < 0 || extra > 127)) return null;
            if (unit == MONTHLY && (extra < 0 || extra > 31)) return null;
            return new Rule(unit, interval, extra, after);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static boolean valid(String rule) {
        return parse(rule) != null;
    }

    /** The first occurrence strictly after {@code from}. */
    public static LocalDate next(Rule r, LocalDate from) {
        switch (r.unit) {
            case DAILY:
                return from.plusDays(r.interval);
            case WEEKLY: {
                int mask = r.extra & 0x7F;
                if (mask == 0) return from.plusWeeks(r.interval);
                int dow = from.getDayOfWeek().getValue(); // 1 = Monday
                for (int k = dow + 1; k <= 7; k++) {
                    if ((mask & (1 << (k - 1))) != 0) return from.plusDays(k - dow);
                }
                LocalDate monday = from.minusDays(dow - 1).plusWeeks(r.interval);
                for (int k = 1; k <= 7; k++) {
                    if ((mask & (1 << (k - 1))) != 0) return monday.plusDays(k - 1);
                }
                return from.plusWeeks(r.interval);
            }
            case MONTHLY: {
                int day = r.extra > 0 ? r.extra : from.getDayOfMonth();
                LocalDate m = from.withDayOfMonth(1).plusMonths(r.interval);
                return m.withDayOfMonth(Math.min(day, m.lengthOfMonth()));
            }
            default:
                return from.plusYears(r.interval);
        }
    }

    /**
     * When the next copy of a repeating task is due, once it is finished on {@code doneOn}.
     * Counting from the due date, it skips occurrences up to and including {@code doneOn}, so
     * finishing an overdue task does not leave a trail of overdue copies.
     */
    public static LocalDate nextDue(String rule, LocalDate due, LocalDate doneOn) {
        Rule r = parse(rule);
        if (r == null) return null;
        if (r.after || due == null) return next(r, doneOn);
        LocalDate n = next(r, due);
        int guard = 0;
        while (!n.isAfter(doneOn) && guard++ < 10000) n = next(r, n);
        return n;
    }

    /** Whether a weekly rule's mask matches the given day (for first occurrences). */
    public static boolean onWeekday(int mask, LocalDate d) {
        return (mask & (1 << (d.getDayOfWeek().getValue() - 1))) != 0;
    }

    /** The first day on or after {@code from} that a rule falls on (weekly masks); otherwise from itself. */
    public static LocalDate firstOnOrAfter(String rule, LocalDate from) {
        Rule r = parse(rule);
        if (r == null || r.unit != WEEKLY || (r.extra & 0x7F) == 0) return from;
        LocalDate d = from;
        for (int i = 0; i < 7; i++, d = d.plusDays(1)) if (onWeekday(r.extra, d)) return d;
        return from;
    }
}
