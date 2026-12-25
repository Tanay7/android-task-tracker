package io.github.tanay7.tasks.data;

import android.content.ContentValues;
import android.database.Cursor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Automatic rules: "when a task gets #urgent, raise its priority to High". A rule works at the
 * moment its condition becomes true (a new task, or a change), so what it did can be changed by hand.
 */
public final class Rules {

    /** Conditions. The value is an id, a priority or the text to look for. */
    public static final int IF_TAG = 0, IF_PROJECT = 1, IF_PRIORITY = 2, IF_TITLE = 3, IF_STATUS = 4;
    /** Actions. The value is an id, a priority or a number of days or minutes. */
    public static final int THEN_PRIORITY = 0, THEN_TAG = 1, THEN_PROJECT = 2, THEN_DUE = 3, THEN_PIN = 4, THEN_REMIND = 5,
            THEN_ALARM = 6, THEN_STATUS = 7;

    public static final class Rule {
        public long id;
        public int cond, act;
        public String condValue = "", actValue = "";
        public boolean enabled = true;
    }

    private final Repo repo;

    Rules(Repo repo) {
        this.repo = repo;
    }

    public List<Rule> all() {
        List<Rule> out = new ArrayList<>();
        try (Cursor c = repo.db().rawQuery("SELECT id, cond, cond_value, act, act_value, enabled FROM rules ORDER BY id", null)) {
            while (c.moveToNext()) {
                Rule r = new Rule();
                r.id = c.getLong(0);
                r.cond = c.getInt(1);
                r.condValue = c.getString(2);
                r.act = c.getInt(3);
                r.actValue = c.getString(4);
                r.enabled = c.getInt(5) != 0;
                out.add(r);
            }
        }
        return out;
    }

    public void save(Rule r) {
        ContentValues v = new ContentValues();
        v.put("cond", r.cond);
        v.put("cond_value", r.condValue.trim());
        v.put("act", r.act);
        v.put("act_value", r.actValue.trim());
        v.put("enabled", r.enabled ? 1 : 0);
        if (r.id == 0) r.id = repo.db().insertOrThrow("rules", null, v);
        else repo.db().update("rules", v, "id=?", Repo.args(r.id));
        repo.notesChanged();
    }

    public void delete(long id) {
        repo.db().delete("rules", "id=?", Repo.args(id));
        repo.notesChanged();
    }

    /** Changes {@code t} (about to be saved over {@code old}, null when new) and returns the rules that did something. */
    List<Rule> apply(Model.Task t, Model.Task old) {
        if (t.deleted != 0) return Collections.emptyList();
        List<Rule> did = new ArrayList<>();
        for (Rule r : all()) {
            if (r.enabled && matches(r, t) && (old == null || !matches(r, old)) && run(r, t)) did.add(r);
        }
        return did;
    }

    private static long number(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static boolean matches(Rule r, Model.Task t) {
        long n = number(r.condValue);
        switch (r.cond) {
            case IF_TAG: return t.tagIds.contains(n);
            case IF_PROJECT: return n > 0 && t.projectId == n;
            case IF_PRIORITY: return n > 0 && t.priority >= n;
            case IF_TITLE: return !r.condValue.trim().isEmpty() && t.title.toLowerCase(Locale.getDefault())
                    .contains(r.condValue.trim().toLowerCase(Locale.getDefault()));
            case IF_STATUS: return t.statusId == n;
            default: return false;
        }
    }

    /** False when there was nothing to change (or what it names is gone). */
    private boolean run(Rule r, Model.Task t) {
        long n = number(r.actValue);
        switch (r.act) {
            case THEN_PRIORITY:
                // raises it: a higher one chosen by hand stays
                if (t.priority >= n || n > Model.P_URGENT) return false;
                t.priority = (int) n;
                return true;
            case THEN_TAG:
                if (repo.tag(n) == null || t.tagIds.contains(n)) return false;
                t.tagIds.add(n);
                return true;
            case THEN_PROJECT:
                if (repo.project(n) == null || t.projectId == n) return false;
                t.projectId = n;
                return true;
            case THEN_DUE:
                if (t.hasDue() || n < 0) return false;
                t.due = LocalDate.now().plusDays(n).toEpochDay();
                return true;
            case THEN_PIN:
                if (t.pinned) return false;
                t.pinned = true;
                return true;
            case THEN_REMIND:
                if (n < 0 || t.remindAt > 0 || t.remindOffset >= 0 || !t.hasDue()) return false;
                t.remindOffset = (int) n;
                return true;
            case THEN_ALARM:
                if (t.alarm) return false;
                t.alarm = true;
                return true;
            case THEN_STATUS:
                for (Model.Status s : repo.statuses()) {
                    if (s.id != n || t.statusId == n) continue;
                    t.statusId = n;
                    return true;
                }
                return false;
            default:
                return false;
        }
    }
}
