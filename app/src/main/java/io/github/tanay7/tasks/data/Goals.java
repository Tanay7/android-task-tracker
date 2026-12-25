package io.github.tanay7.tasks.data;

import android.content.ContentValues;
import android.database.Cursor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Goals: each is reached with the tasks linked to it. */
public final class Goals {

    private final Repo repo;
    private List<Model.Goal> cache;
    private int cached = -1;

    Goals(Repo repo) {
        this.repo = repo;
    }

    /** Every goal with its progress: open ones by their date, then those reached. */
    public List<Model.Goal> all() {
        if (cache != null && cached == repo.version()) return cache;
        List<Model.Goal> out = new ArrayList<>();
        Map<Long, Model.Goal> byId = new HashMap<>();
        try (Cursor c = repo.db().rawQuery("SELECT id, name, emoji, color, target, notes, done_at, created FROM goals"
                + " ORDER BY done_at > 0, target < 0, target, id", null)) {
            while (c.moveToNext()) {
                Model.Goal g = new Model.Goal();
                g.id = c.getLong(0);
                g.name = c.getString(1);
                g.emoji = c.getString(2);
                g.color = c.getInt(3);
                g.target = c.getLong(4);
                g.notes = c.getString(5);
                g.doneAt = c.getLong(6);
                g.created = c.getLong(7);
                out.add(g);
                byId.put(g.id, g);
            }
        }
        if (!out.isEmpty()) {
            for (Model.Task t : repo.tasks()) {
                Model.Goal g = t.goalId == 0 ? null : byId.get(t.goalId);
                int k = repo.kind(t.statusId);
                if (g == null || k == Model.KIND_CANCELLED) continue;
                g.total++;
                if (k == Model.KIND_DONE) g.done++;
            }
        }
        cache = Collections.unmodifiableList(out);
        cached = repo.version();
        return cache;
    }

    public Model.Goal get(long id) {
        if (id != 0) for (Model.Goal g : all()) if (g.id == id) return g;
        return null;
    }

    public List<Model.Task> tasks(long id) {
        List<Model.Task> out = new ArrayList<>();
        for (Model.Task t : repo.tasks()) if (t.goalId == id) out.add(t);
        out.sort(TaskQuery.comparator(TaskQuery.SORT_SMART, null, repo.kinds()));
        return out;
    }

    public long save(Model.Goal g) {
        ContentValues v = new ContentValues();
        v.put("name", g.name.trim());
        v.put("emoji", g.emoji);
        v.put("color", g.color);
        v.put("target", g.target);
        v.put("notes", g.notes);
        v.put("done_at", g.doneAt);
        if (g.created == 0) g.created = System.currentTimeMillis();
        v.put("created", g.created);
        if (g.id == 0) g.id = repo.db().insertOrThrow("goals", null, v);
        else repo.db().update("goals", v, "id=?", Repo.args(g.id));
        repo.notesChanged();
        return g.id;
    }

    /** Its tasks stay, without a goal. */
    public void delete(long id) {
        ContentValues v = new ContentValues();
        v.put("goal_id", 0);
        repo.db().update("tasks", v, "goal_id=?", Repo.args(id));
        repo.db().delete("goals", "id=?", Repo.args(id));
        repo.changed(Collections.emptyList());
    }
}
