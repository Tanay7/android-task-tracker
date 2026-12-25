package io.github.tanay7.tasks.data;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * What a new task will probably need, from similar tasks before it: the project, priority, tags, how long
 * it takes, and the day. Everything is counted on the phone; nothing is learned or sent anywhere.
 */
public final class Suggest {

    /** Words that say nothing about what the task is. */
    private static final Set<String> SMALL = new HashSet<>(Arrays.asList("the", "an", "to", "for", "of", "and", "my", "in", "on", "at",
            "with", "from", "is", "it", "or", "by"));
    private static final int MOST = 12;

    public static final class Idea {
        /** The most similar task's title. */
        public String like = "";
        public long due = Model.NO_DATE;
        public int time = Model.NO_TIME, priority, estimate;
        public long project;
        public final List<Long> tags = new ArrayList<>();
    }

    private static final class Known {
        final Model.Task task;
        final Set<String> words;

        Known(Model.Task task) {
            this.task = task;
            this.words = words(task.title);
        }
    }

    private final List<Known> known = new ArrayList<>();

    public Suggest(List<Model.Task> tasks) {
        for (Model.Task t : tasks) known.add(new Known(t));
    }

    static Set<String> words(String s) {
        Set<String> out = new HashSet<>();
        for (String w : s.toLowerCase(Locale.getDefault()).split("[^\\p{L}\\p{N}]+")) if (w.length() > 1 && !SMALL.contains(w)) out.add(w);
        return out;
    }

    private static float similar(Set<String> a, Set<String> b) {
        int both = 0;
        for (String w : a) if (b.contains(w)) both++;
        return 2f * both / (a.size() + b.size());
    }

    /** Null when nothing like it was there before, or it says nothing. */
    public Idea of(String title, LocalDate today) {
        Set<String> words = words(title);
        if (words.isEmpty()) return null;
        List<Object[]> found = new ArrayList<>();
        for (Known k : known) {
            float s = k.words.isEmpty() ? 0 : similar(words, k.words);
            if (s >= 0.6f) found.add(new Object[]{s, k.task});
        }
        if (found.isEmpty()) return null;
        // the most alike first, then the latest
        found.sort((x, y) -> {
            int c = Float.compare((Float) y[0], (Float) x[0]);
            return c != 0 ? c : Long.compare(((Model.Task) y[1]).created, ((Model.Task) x[1]).created);
        });
        List<Model.Task> like = new ArrayList<>();
        for (Object[] f : found.subList(0, Math.min(MOST, found.size()))) like.add((Model.Task) f[1]);

        Idea out = new Idea();
        out.like = like.get(0).title;
        Long project = most(like, t -> t.projectId);
        if (project != null) out.project = project;
        Integer priority = most(like, t -> t.priority);
        if (priority != null) out.priority = priority;
        Integer time = most(like, t -> t.dueTime);
        if (time != null) out.time = time;
        Set<Long> tags = new HashSet<>();
        for (Model.Task t : like) tags.addAll(t.tagIds);
        for (Long tag : tags) {
            int n = 0;
            for (Model.Task t : like) if (t.tagIds.contains(tag)) n++;
            if (n * 2 > like.size()) out.tags.add(tag);
        }
        Collections.sort(out.tags);
        List<Long> minutes = new ArrayList<>();
        for (Model.Task t : like) {
            if (t.spent >= 60) minutes.add(t.spent / 60);
            else if (t.estimate > 0) minutes.add((long) t.estimate);
        }
        if (minutes.size() * 2 > like.size()) out.estimate = (int) (long) median(minutes);
        out.due = day(like, today);
        if (out.due == Model.NO_DATE) out.time = Model.NO_TIME;
        return out.due == Model.NO_DATE && out.project == 0 && out.priority == 0 && out.tags.isEmpty() && out.estimate == 0 ? null : out;
    }

    /** What more than half of them have in common, or null. */
    private static <T> T most(List<Model.Task> like, Function<Model.Task, T> what) {
        Map<T, Integer> n = new HashMap<>();
        for (Model.Task t : like) n.merge(what.apply(t), 1, Integer::sum);
        for (Map.Entry<T, Integer> e : n.entrySet()) if (e.getValue() * 2 > like.size()) return e.getKey();
        return null;
    }

    private static long median(List<Long> l) {
        Collections.sort(l);
        return l.get(l.size() / 2);
    }

    /** The same day of the month, the same weekday, or as long after it was written down as before. */
    private static long day(List<Model.Task> like, LocalDate today) {
        Set<Long> dues = new HashSet<>();
        List<Long> waits = new ArrayList<>();
        ZoneId zone = ZoneId.systemDefault();
        for (Model.Task t : like) {
            if (!t.hasDue()) continue;
            dues.add(t.due);
            long wait = t.due - Stats.day(t.created, zone).toEpochDay();
            if (wait >= 0 && wait <= 60) waits.add(wait);
        }
        // mostly without a date
        if (dues.isEmpty() || waits.size() * 2 < like.size() && dues.size() * 2 < like.size()) return Model.NO_DATE;
        if (dues.size() >= 2) {
            Integer monthDay = common(dues, d -> LocalDate.ofEpochDay(d).getDayOfMonth());
            if (monthDay != null) {
                for (int i = 0; i < 62; i++) {
                    LocalDate d = today.plusDays(i);
                    if (d.getDayOfMonth() == monthDay && !dues.contains(d.toEpochDay())) return d.toEpochDay();
                }
            }
            java.time.DayOfWeek week = common(dues, d -> LocalDate.ofEpochDay(d).getDayOfWeek());
            if (week != null) {
                for (int i = 0; i < 14; i++) {
                    LocalDate d = today.plusDays(i);
                    if (d.getDayOfWeek() == week && !dues.contains(d.toEpochDay())) return d.toEpochDay();
                }
            }
        }
        return waits.isEmpty() ? Model.NO_DATE : today.toEpochDay() + median(waits);
    }

    private static <T> T common(Set<Long> days, Function<Long, T> what) {
        T first = null;
        for (Long d : days) {
            T v = what.apply(d);
            if (first == null) first = v;
            else if (!first.equals(v)) return null;
        }
        return first;
    }
}
