package io.github.tanay7.tasks.data;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a task typed in one line, e.g. {@code Pay rent tomorrow 9am !high #bills +Home every month}:
 * dates (today, tomorrow, weekdays, "in 3 days", "dec 5", 2026-12-05), times (9am, 18:30, noon),
 * priority (!1 … !4, !urgent, !high, !medium, !low, !!!), #tags, +project or @project and repeats
 * (daily, every 2 weeks, every monday, weekdays, monthly, yearly). Words it understood are taken out
 * of the title. English keywords; everything else stays in the title.
 */
public final class QuickParse {

    private QuickParse() {}

    public static final class Result {
        public String title = "";
        public LocalDate due;
        public int time = Model.NO_TIME;
        /** -1 = not given. */
        public int priority = -1;
        public final List<String> tags = new ArrayList<>();
        public String project;
        public String repeat = "";

        public boolean hasExtras() {
            return due != null || time != Model.NO_TIME || priority >= 0 || !tags.isEmpty() || project != null
                    || !repeat.isEmpty();
        }
    }

    private static final String[] MONTHS = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct",
            "nov", "dec"};
    private static final String[] DAYS = {"mon", "tue", "wed", "thu", "fri", "sat", "sun"};

    private static final Pattern TIME_AMPM = Pattern.compile("(\\d{1,2})(?::(\\d{2}))?(am|pm|a|p)");
    private static final Pattern TIME_24 = Pattern.compile("(\\d{1,2}):(\\d{2})");
    private static final Pattern ISO = Pattern.compile("(\\d{4})-(\\d{1,2})-(\\d{1,2})");
    private static final Pattern NUMBER = Pattern.compile("\\d{1,3}");
    private static final Pattern ORDINAL = Pattern.compile("(\\d{1,2})(st|nd|rd|th)?");
    private static final Pattern YEAR = Pattern.compile("\\d{4}");

    public static Result parse(String input, LocalDate today) {
        return parse(input, today, true);
    }

    /** @param dates false: days, times and repeats stay in the title */
    public static Result parse(String input, LocalDate today, boolean dates) {
        Result r = new Result();
        if (input == null) return r;
        String[] raw = input.trim().split("\\s+");
        if (raw.length == 1 && raw[0].isEmpty()) return r;
        String[] low = new String[raw.length];
        for (int i = 0; i < raw.length; i++) low[i] = clean(raw[i].toLowerCase(Locale.ROOT));
        boolean[] used = new boolean[raw.length];

        for (int i = 0; i < raw.length; i++) {
            if (used[i]) continue;
            String w = raw[i];
            String l = low[i];
            int n;
            if (w.length() > 1 && w.charAt(0) == '#') {
                String tag = stripTrailing(w.substring(1));
                if (!tag.isEmpty()) {
                    if (!containsIgnoreCase(r.tags, tag)) r.tags.add(tag);
                    used[i] = true;
                }
            } else if (w.length() > 1 && (w.charAt(0) == '+' || w.charAt(0) == '@') && Character.isLetter(w.charAt(1))) {
                r.project = stripTrailing(w.substring(1)).replace('_', ' ');
                used[i] = true;
            } else if (w.startsWith("!") && (n = priority(l)) >= 0) {
                r.priority = n;
                used[i] = true;
            } else if (!dates) {
                continue;
            } else if ((n = repeat(low, i, r, today)) > 0) {
                mark(used, i, n);
            } else if ((n = date(low, i, r, today)) > 0) {
                mark(used, i, n);
            } else if ((n = time(low, i, r)) > 0) {
                mark(used, i, n);
            } else if ((l.equals("on") || l.equals("due") || l.equals("by")) && i + 1 < raw.length
                    && (n = date(low, i + 1, r, today)) > 0) {
                mark(used, i, n + 1);
            } else if (l.equals("at") && i + 1 < raw.length && (n = time(low, i + 1, r)) > 0) {
                mark(used, i, n + 1);
            } else if (l.equals("at") && i + 1 < raw.length && NUMBER.matcher(low[i + 1]).matches()) {
                int h = Integer.parseInt(low[i + 1]);
                if (h >= 0 && h <= 23) {
                    r.time = h * 60;
                    mark(used, i, 2);
                }
            }
        }

        StringBuilder title = new StringBuilder();
        for (int i = 0; i < raw.length; i++) {
            if (used[i]) continue;
            if (title.length() > 0) title.append(' ');
            title.append(raw[i]);
        }
        r.title = title.toString().trim();
        if (r.title.isEmpty()) r.title = input.trim();

        // a time without a day: today, or tomorrow when the time has passed is the caller's choice; use today
        if (r.time != Model.NO_TIME && r.due == null) r.due = today;
        if (!r.repeat.isEmpty() && r.due == null) r.due = Recurrence.firstOnOrAfter(r.repeat, today);
        return r;
    }

    private static void mark(boolean[] used, int from, int count) {
        for (int k = from; k < from + count && k < used.length; k++) used[k] = true;
    }

    /** Lower-case word without surrounding punctuation (but keeps ':' and '-' inside). */
    private static String clean(String w) {
        int s = 0, e = w.length();
        while (s < e && ",.;()".indexOf(w.charAt(s)) >= 0) s++;
        while (e > s && ",.;()".indexOf(w.charAt(e - 1)) >= 0) e--;
        return w.substring(s, e);
    }

    private static String stripTrailing(String s) {
        int e = s.length();
        while (e > 0 && ",.;:!?)".indexOf(s.charAt(e - 1)) >= 0) e--;
        return s.substring(0, e);
    }

    private static boolean containsIgnoreCase(List<String> list, String s) {
        for (String x : list) if (x.equalsIgnoreCase(s)) return true;
        return false;
    }

    static int priority(String w) {
        switch (w) {
            case "!1": case "!urgent": case "!!!!": case "!p1": return Model.P_URGENT;
            case "!2": case "!high": case "!!!": case "!p2": return Model.P_HIGH;
            case "!3": case "!medium": case "!med": case "!!": case "!p3": return Model.P_MEDIUM;
            case "!4": case "!low": case "!p4": return Model.P_LOW;
            default: return -1;
        }
    }

    // ------------------------------------------------------------------ dates

    /** ISO weekday (1 = Monday) of a whole word: "mon", "monday", "tues", "thurs"; -1 if none. */
    static int weekday(String w) {
        for (int d = 0; d < 7; d++) {
            if (w.equals(DAYS[d]) || w.equals(DayOfWeek.of(d + 1).name().toLowerCase(Locale.ROOT))) return d + 1;
        }
        switch (w) {
            case "tues": return 2;
            case "weds": return 3;
            case "thur": case "thurs": return 4;
            default: return -1;
        }
    }

    static int month(String w) {
        if (w.length() < 3) return -1;
        for (int m = 0; m < 12; m++) {
            String full = java.time.Month.of(m + 1).name().toLowerCase(Locale.ROOT);
            if (w.equals(MONTHS[m]) || w.equals(full) || (w.equals("sept") && m == 8)) return m + 1;
        }
        return -1;
    }

    /** Next date (strictly after today) falling on that ISO weekday. */
    private static LocalDate nextWeekday(LocalDate today, int dow) {
        return today.with(TemporalAdjusters.next(DayOfWeek.of(dow)));
    }

    /** Reads a date at position i; returns how many words it used (0 = none). */
    static int date(String[] w, int i, Result r, LocalDate today) {
        String a = w[i];
        String b = i + 1 < w.length ? w[i + 1] : "";
        String c = i + 2 < w.length ? w[i + 2] : "";
        switch (a) {
            case "today": case "tod": r.due = today; return 1;
            case "tonight":
                r.due = today;
                if (r.time == Model.NO_TIME) r.time = 20 * 60;
                return 1;
            case "tomorrow": case "tmr": case "tmrw": case "tom": r.due = today.plusDays(1); return 1;
            case "weekend": r.due = weekendOf(today); return 1;
            default: break;
        }
        if ((a.equals("this") || a.equals("next")) && !b.isEmpty()) {
            if (b.equals("week")) {
                r.due = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
                if (a.equals("this")) r.due = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY));
                return 2;
            }
            if (b.equals("weekend")) {
                r.due = weekendOf(today);
                if (a.equals("next") && today.getDayOfWeek().getValue() >= 6) r.due = r.due.plusWeeks(1);
                return 2;
            }
            if (b.equals("month")) {
                r.due = a.equals("next") ? today.withDayOfMonth(1).plusMonths(1) : today.withDayOfMonth(today.lengthOfMonth());
                return 2;
            }
            if (b.equals("year") && a.equals("next")) {
                r.due = today.withDayOfYear(1).plusYears(1);
                return 2;
            }
            int d = weekday(b);
            if (d > 0) {
                r.due = nextWeekday(today, d);
                return 2;
            }
        }
        int d = weekday(a);
        if (d > 0) {
            r.due = nextWeekday(today, d);
            return 1;
        }
        if (a.equals("in") && !b.isEmpty()) {
            int n = -1;
            if (NUMBER.matcher(b).matches()) n = Integer.parseInt(b);
            else if (b.equals("a") || b.equals("an") || b.equals("one")) n = 1;
            else if (b.equals("two")) n = 2;
            else if (b.equals("three")) n = 3;
            if (n >= 0) {
                String unit = c.endsWith("s") ? c.substring(0, c.length() - 1) : c;
                switch (unit) {
                    case "day": r.due = today.plusDays(n); return 3;
                    case "week": r.due = today.plusWeeks(n); return 3;
                    case "month": r.due = today.plusMonths(n); return 3;
                    case "year": r.due = today.plusYears(n); return 3;
                    default: break;
                }
            }
        }
        Matcher iso = ISO.matcher(a);
        if (iso.matches()) {
            try {
                r.due = LocalDate.of(Integer.parseInt(iso.group(1)), Integer.parseInt(iso.group(2)),
                        Integer.parseInt(iso.group(3)));
                return 1;
            } catch (java.time.DateTimeException e) {
                return 0;
            }
        }
        // "dec 5", "december 5th", "dec 5 2027"
        int m = month(a);
        Matcher ord = ORDINAL.matcher(b);
        if (m > 0 && ord.matches()) {
            int year = YEAR.matcher(c).matches() ? Integer.parseInt(c) : -1;
            LocalDate dd = monthDay(today, m, Integer.parseInt(ord.group(1)), year);
            if (dd != null) {
                r.due = dd;
                return year > 0 ? 3 : 2;
            }
        }
        // "5 dec", "5th of december", "5 dec 2027"
        Matcher ordA = ORDINAL.matcher(a);
        if (ordA.matches()) {
            int off = b.equals("of") ? 1 : 0;
            String mw = i + 1 + off < w.length ? w[i + 1 + off] : "";
            String yw = i + 2 + off < w.length ? w[i + 2 + off] : "";
            int m2 = month(mw);
            if (m2 > 0) {
                int year = YEAR.matcher(yw).matches() ? Integer.parseInt(yw) : -1;
                LocalDate dd = monthDay(today, m2, Integer.parseInt(ordA.group(1)), year);
                if (dd != null) {
                    r.due = dd;
                    return 2 + off + (year > 0 ? 1 : 0);
                }
            }
        }
        return 0;
    }

    private static LocalDate weekendOf(LocalDate today) {
        return today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));
    }

    /** That day this year, or next year if it has passed; null if no such day. */
    private static LocalDate monthDay(LocalDate today, int month, int day, int year) {
        try {
            if (year > 0) return LocalDate.of(year, month, day);
            LocalDate d = LocalDate.of(today.getYear(), month, day);
            return d.isBefore(today) ? LocalDate.of(today.getYear() + 1, month, Math.min(day,
                    java.time.YearMonth.of(today.getYear() + 1, month).lengthOfMonth())) : d;
        } catch (java.time.DateTimeException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ times

    static int time(String[] w, int i, Result r) {
        String a = w[i];
        if (a.equals("noon") || a.equals("midday")) {
            r.time = 12 * 60;
            return 1;
        }
        if (a.equals("midnight")) {
            r.time = 0;
            return 1;
        }
        if (a.equals("morning")) {
            r.time = 9 * 60;
            return 1;
        }
        if (a.equals("evening")) {
            r.time = 18 * 60;
            return 1;
        }
        Matcher m = TIME_AMPM.matcher(a);
        if (m.matches()) {
            int h = Integer.parseInt(m.group(1));
            int min = m.group(2) != null ? Integer.parseInt(m.group(2)) : 0;
            if (h < 1 || h > 12 || min > 59) return 0;
            boolean pm = m.group(3).startsWith("p");
            if (h == 12) h = 0;
            r.time = (h + (pm ? 12 : 0)) * 60 + min;
            return 1;
        }
        // "9 am" / "9 pm"
        if (NUMBER.matcher(a).matches() && i + 1 < w.length && (w[i + 1].equals("am") || w[i + 1].equals("pm"))) {
            int h = Integer.parseInt(a);
            if (h < 1 || h > 12) return 0;
            if (h == 12) h = 0;
            r.time = (h + (w[i + 1].equals("pm") ? 12 : 0)) * 60;
            return 2;
        }
        Matcher t = TIME_24.matcher(a);
        if (t.matches()) {
            int h = Integer.parseInt(t.group(1)), min = Integer.parseInt(t.group(2));
            if (h > 23 || min > 59) return 0;
            r.time = h * 60 + min;
            return 1;
        }
        return 0;
    }

    // ------------------------------------------------------------------ repeats

    static int repeat(String[] w, int i, Result r, LocalDate today) {
        String a = w[i];
        String b = i + 1 < w.length ? w[i + 1] : "";
        String c = i + 2 < w.length ? w[i + 2] : "";
        switch (a) {
            case "daily": r.repeat = Recurrence.daily(1); return 1;
            case "weekly": r.repeat = Recurrence.weekly(1, 0); return 1;
            case "fortnightly": r.repeat = Recurrence.weekly(2, 0); return 1;
            case "monthly": r.repeat = Recurrence.monthly(1, 0); return 1;
            case "yearly": case "annually": r.repeat = Recurrence.yearly(1); return 1;
            case "weekdays": r.repeat = Recurrence.weekly(1, Recurrence.WEEKDAYS); return 1;
            default: break;
        }
        if (!a.equals("every") || b.isEmpty()) return 0;
        String unit = b;
        int n = 1, used = 2;
        if (NUMBER.matcher(b).matches() && !c.isEmpty()) {
            n = Math.max(1, Integer.parseInt(b));
            unit = c;
            used = 3;
        } else if (b.equals("other") && !c.isEmpty()) {
            n = 2;
            unit = c;
            used = 3;
        }
        String u = unit.endsWith("s") && unit.length() > 3 && weekday(unit) < 0 ? unit.substring(0, unit.length() - 1) : unit;
        switch (u) {
            case "day": r.repeat = Recurrence.daily(n); return used;
            case "week": r.repeat = Recurrence.weekly(n, 0); return used;
            case "month": r.repeat = Recurrence.monthly(n, 0); return used;
            case "year": r.repeat = Recurrence.yearly(n); return used;
            case "weekday": r.repeat = Recurrence.weekly(1, Recurrence.WEEKDAYS); return used;
            case "weekend": r.repeat = Recurrence.weekly(1, Recurrence.WEEKEND); return used;
            default: break;
        }
        // "every monday", "every mon and thu", "every tue, fri"
        int mask = 0, k = i + used - 1;
        while (k < w.length) {
            String word = w[k];
            String bare = word.endsWith("s") && weekday(word) < 0 ? word.substring(0, word.length() - 1) : word;
            int d = weekday(bare);
            if (d > 0) {
                mask |= 1 << (d - 1);
                k++;
            } else if ((word.equals("and") || word.equals("&")) && mask != 0 && k + 1 < w.length && weekday(w[k + 1]) > 0) {
                k++;
            } else {
                break;
            }
        }
        if (mask != 0) {
            r.repeat = Recurrence.weekly(n, mask);
            if (r.due == null) r.due = Recurrence.firstOnOrAfter(r.repeat, today);
            return k - i;
        }
        return 0;
    }
}
