package io.github.tanay7.tasks.data;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Task templates: a task's details and subtasks kept under a name, to start new tasks from. A due
 * date is kept as "so many days after the day it's used". Stored with the settings, so backups
 * carry them.
 */
public final class Templates {

    public static final int MAX = 50;

    public static final class Template {
        public String name = "";
        public String title = "";
        public String notes = "";
        public int priority;
        public long projectId;
        public List<Long> tagIds = new ArrayList<>();
        public String repeat = "";
        public int estimate;
        /** Days after the day it's used, or -1 for no due date. */
        public int dueIn = -1;
        public int dueTime = Model.NO_TIME;
        public int remindOffset = Model.REMIND_ABSOLUTE;
        /** Minutes before the due time. */
        public List<Integer> reminders = new ArrayList<>();
        public boolean alarm;
        public int nag;
        public List<String> subtasks = new ArrayList<>();
    }

    private Templates() {}

    /** A template of a task, its due date counted from {@code today} (epoch day). */
    public static Template of(String name, Model.Task t, List<Model.Subtask> subs, long today) {
        Template x = new Template();
        x.name = name;
        x.title = t.title;
        x.notes = t.notes;
        x.priority = t.priority;
        x.projectId = t.projectId;
        x.tagIds = new ArrayList<>(t.tagIds);
        x.repeat = t.repeat;
        x.estimate = t.estimate;
        x.dueIn = t.hasDue() ? (int) Math.max(0, t.due - today) : -1;
        x.dueTime = t.hasDue() ? t.dueTime : Model.NO_TIME;
        x.remindOffset = t.hasDue() ? t.remindOffset : Model.REMIND_ABSOLUTE;
        if (t.hasDue()) x.reminders = new ArrayList<>(t.reminders);
        x.alarm = t.alarm;
        x.nag = Math.abs(t.nag);
        for (Model.Subtask s : subs) x.subtasks.add(s.title);
        return x;
    }

    /** Fills a new task (and its subtasks) from a template, used on {@code today}. */
    public static void apply(Template x, Model.Task t, List<Model.Subtask> subs, long today, Repo repo) {
        t.title = x.title;
        t.notes = x.notes;
        t.priority = x.priority;
        t.projectId = repo == null || repo.project(x.projectId) != null ? x.projectId : 0;
        t.tagIds.clear();
        for (Long id : x.tagIds) if (repo == null || repo.tag(id) != null) t.tagIds.add(id);
        t.repeat = x.repeat;
        t.estimate = x.estimate;
        t.due = x.dueIn >= 0 ? today + x.dueIn : Model.NO_DATE;
        t.dueTime = x.dueIn >= 0 ? x.dueTime : Model.NO_TIME;
        t.remindOffset = x.dueIn >= 0 ? x.remindOffset : Model.REMIND_ABSOLUTE;
        t.remindAt = 0;
        t.reminders = new ArrayList<>(x.reminders);
        t.alarm = x.alarm;
        t.nag = x.nag;
        subs.clear();
        for (String s : x.subtasks) {
            Model.Subtask st = new Model.Subtask();
            st.title = s;
            subs.add(st);
        }
    }

    public static List<Template> list(Prefs prefs) {
        List<Template> out = new ArrayList<>();
        String raw = prefs.raw().getString("templates", null);
        if (raw == null) return out;
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length() && out.size() < MAX; i++) {
                JSONObject o = a.getJSONObject(i);
                Template x = new Template();
                x.name = o.optString("name", "");
                x.title = o.optString("title", "");
                x.notes = o.optString("notes", "");
                x.priority = Math.max(Model.P_NONE, Math.min(Model.P_URGENT, o.optInt("priority", 0)));
                x.projectId = o.optLong("project", 0);
                JSONArray tags = o.optJSONArray("tags");
                if (tags != null) for (int j = 0; j < tags.length(); j++) x.tagIds.add(tags.getLong(j));
                x.repeat = o.optString("repeat", "");
                x.estimate = Math.max(0, o.optInt("estimate", 0));
                x.dueIn = Math.max(-1, Math.min(3660, o.optInt("dueIn", -1)));
                x.dueTime = o.optInt("dueTime", Model.NO_TIME);
                x.remindOffset = o.optInt("remindOffset", Model.REMIND_ABSOLUTE);
                x.reminders = Fields.numbers(o.optString("reminders", ""));
                x.alarm = o.optBoolean("alarm");
                x.nag = Math.max(0, Math.min(1440, o.optInt("nag", 0)));
                JSONArray subs = o.optJSONArray("subtasks");
                if (subs != null) for (int j = 0; j < subs.length(); j++) x.subtasks.add(subs.getString(j));
                if (!x.name.isEmpty()) out.add(x);
            }
        } catch (JSONException e) {
            // damaged: whatever was read
        }
        return out;
    }

    private static void store(Prefs prefs, List<Template> all) {
        JSONArray a = new JSONArray();
        try {
            for (Template x : all) {
                JSONArray tags = new JSONArray();
                for (Long id : x.tagIds) tags.put(id);
                JSONArray subs = new JSONArray();
                for (String s : x.subtasks) subs.put(s);
                a.put(new JSONObject().put("name", x.name).put("title", x.title).put("notes", x.notes)
                        .put("priority", x.priority).put("project", x.projectId).put("tags", tags).put("repeat", x.repeat)
                        .put("estimate", x.estimate).put("dueIn", x.dueIn).put("dueTime", x.dueTime)
                        .put("remindOffset", x.remindOffset).put("reminders", Fields.text(x.reminders))
                        .put("alarm", x.alarm).put("nag", x.nag).put("subtasks", subs));
            }
        } catch (JSONException e) {
            return;
        }
        prefs.raw().edit().putString("templates", a.toString()).apply();
    }

    /** Adds a template, or replaces the one with the same name. */
    public static void save(Prefs prefs, Template x) {
        List<Template> all = list(prefs);
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).name.equalsIgnoreCase(x.name)) {
                all.set(i, x);
                store(prefs, all);
                return;
            }
        }
        all.add(x);
        while (all.size() > MAX) all.remove(0);
        store(prefs, all);
    }

    public static void delete(Prefs prefs, String name) {
        List<Template> all = list(prefs);
        for (int i = all.size() - 1; i >= 0; i--) if (all.get(i).name.equalsIgnoreCase(name)) all.remove(i);
        store(prefs, all);
    }
}
