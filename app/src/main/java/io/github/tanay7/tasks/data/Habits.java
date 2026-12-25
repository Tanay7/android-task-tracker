package io.github.tanay7.tasks.data;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Habits: things to do again and again, on chosen days, one or more times a day. */
public final class Habits {

    private final Repo repo;
    private List<Model.Habit> cache;
    private int cached = -1;

    Habits(Repo repo) {
        this.repo = repo;
    }

    // ================================================================ reading

    /** Every habit with its log; the archived ones last. */
    public List<Model.Habit> all() {
        if (cache != null && cached == repo.version()) return cache;
        List<Model.Habit> out = new ArrayList<>();
        Map<Long, Model.Habit> byId = new HashMap<>();
        try (Cursor c = repo.db().rawQuery("SELECT id, name, emoji, color, days, target, remind, archived, created FROM habits"
                + " ORDER BY archived, id", null)) {
            while (c.moveToNext()) {
                Model.Habit h = new Model.Habit();
                h.id = c.getLong(0);
                h.name = c.getString(1);
                h.emoji = c.getString(2);
                h.color = c.getInt(3);
                h.days = c.getInt(4);
                h.target = Math.max(1, c.getInt(5));
                h.remind = c.getInt(6);
                h.archived = c.getInt(7) != 0;
                h.created = c.getLong(8);
                out.add(h);
                byId.put(h.id, h);
            }
        }
        if (!out.isEmpty()) {
            try (Cursor c = repo.db().rawQuery("SELECT habit_id, day, count FROM habit_log WHERE count > 0", null)) {
                while (c.moveToNext()) {
                    Model.Habit h = byId.get(c.getLong(0));
                    if (h != null) h.log.put(c.getLong(1), c.getInt(2));
                }
            }
        }
        cache = Collections.unmodifiableList(out);
        cached = repo.version();
        return cache;
    }

    public Model.Habit get(long id) {
        for (Model.Habit h : all()) if (h.id == id) return h;
        return null;
    }

    /** The habits for a day. */
    public List<Model.Habit> on(long day) {
        List<Model.Habit> out = new ArrayList<>();
        for (Model.Habit h : all()) if (!h.archived && isFor(h, day)) out.add(h);
        return out;
    }

    public static boolean isFor(Model.Habit h, long day) {
        return (h.days >> (LocalDate.ofEpochDay(day).getDayOfWeek().getValue() - 1) & 1) != 0;
    }

    public static int count(Model.Habit h, long day) {
        Integer n = h.log.get(day);
        return n == null ? 0 : n;
    }

    public static boolean done(Model.Habit h, long day) {
        return count(h, day) >= h.target;
    }

    /** Days in a row (only the days it is for); a today that isn't done yet doesn't end it. */
    public static int streak(Model.Habit h, long today) {
        if (h.log.isEmpty()) return 0;
        int n = 0;
        long first = h.log.firstKey();
        for (long d = done(h, today) ? today : today - 1; d >= first; d--) {
            if (!isFor(h, d)) {
                if (done(h, d)) n++;
                continue;
            }
            if (!done(h, d)) break;
            n++;
        }
        return n;
    }

    public static int best(Model.Habit h, long today) {
        int best = 0, n = 0;
        if (h.log.isEmpty()) return 0;
        for (long d = h.log.firstKey(); d <= today; d++) {
            if (done(h, d)) best = Math.max(best, ++n);
            else if (isFor(h, d) && d != today) n = 0;
        }
        return best;
    }

    /** {done, due} on the days it is for, from {@code from} (or the day it was made) to {@code to}. */
    public static int[] rate(Model.Habit h, long from, long to) {
        long first = Stats.day(h.created, java.time.ZoneId.systemDefault()).toEpochDay();
        if (!h.log.isEmpty()) first = Math.min(first, h.log.firstKey());
        int done = 0, due = 0;
        for (long d = Math.max(from, first); d <= to; d++) {
            if (!isFor(h, d)) continue;
            due++;
            if (done(h, d)) done++;
        }
        return new int[]{done, due};
    }

    // ================================================================ writing

    public long save(Model.Habit h) {
        ContentValues v = new ContentValues();
        v.put("name", h.name.trim());
        v.put("emoji", h.emoji);
        v.put("color", h.color);
        v.put("days", h.days);
        v.put("target", h.target);
        v.put("remind", h.remind);
        v.put("archived", h.archived ? 1 : 0);
        if (h.created == 0) h.created = System.currentTimeMillis();
        v.put("created", h.created);
        if (h.id == 0) h.id = repo.db().insertOrThrow("habits", null, v);
        else repo.db().update("habits", v, "id=?", Repo.args(h.id));
        repo.notesChanged();
        return h.id;
    }

    /** One more time on a day; once it is done, the next tap starts that day again. */
    public void tap(Model.Habit h, long day) {
        set(h.id, day, done(h, day) ? 0 : count(h, day) + 1);
    }

    public void set(long id, long day, int count) {
        write(id, day, count);
        repo.notesChanged();
    }

    private void write(long id, long day, int count) {
        ContentValues v = new ContentValues();
        v.put("habit_id", id);
        v.put("day", day);
        v.put("count", Math.max(0, count));
        repo.db().insertWithOnConflict("habit_log", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void delete(long id) {
        repo.db().delete("habit_log", "habit_id=?", Repo.args(id));
        repo.db().delete("habits", "id=?", Repo.args(id));
        repo.notesChanged();
    }

    /** Puts a deleted habit back, with its log. */
    public void restore(Model.Habit h) {
        SQLiteDatabase db = repo.db();
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("id", h.id);
            v.put("name", h.name);
            db.replaceOrThrow("habits", null, v);
            for (Map.Entry<Long, Integer> e : h.log.entrySet()) write(h.id, e.getKey(), e.getValue());
            save(h);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        repo.notesChanged();
    }
}
