package io.github.tanay7.tasks.data;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Saved views of the Tasks page: filters, sort order, grouping and search text kept under a name,
 * back with one tap. Stored with the settings, so backups carry them.
 */
public final class Views {

    public static final int MAX = 30;
    static final int MAX_NAME = 40;

    public static final class View {
        public final String name;
        /** {@link TaskQuery#encode()}, and the search text (which that leaves out). */
        public final String query, text;

        public View(String name, String query, String text) {
            this.name = name;
            this.query = query;
            this.text = text;
        }

        public TaskQuery open() {
            TaskQuery q = TaskQuery.decode(query);
            q.text = text;
            return q;
        }

        /** This is what the page shows now. */
        public boolean shows(TaskQuery q) {
            return q.text.trim().equals(text) && q.encode().equals(TaskQuery.decode(query).encode());
        }
    }

    private Views() {}

    public static List<View> list(Prefs prefs) {
        List<View> out = new ArrayList<>();
        String raw = prefs.raw().getString("views", null);
        if (raw == null) return out;
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length() && out.size() < MAX; i++) {
                JSONObject o = a.getJSONObject(i);
                String name = o.optString("name", "").trim();
                if (!name.isEmpty()) out.add(new View(name, o.optString("query", ""), o.optString("text", "")));
            }
        } catch (JSONException e) {
            // damaged: whatever was read
        }
        return out;
    }

    private static void store(Prefs prefs, List<View> all) {
        JSONArray a = new JSONArray();
        try {
            for (View v : all) a.put(new JSONObject().put("name", v.name).put("query", v.query).put("text", v.text));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        prefs.raw().edit().putString("views", a.toString()).apply();
    }

    private static int find(List<View> all, String name) {
        for (int i = 0; i < all.size(); i++) if (all.get(i).name.equalsIgnoreCase(name)) return i;
        return -1;
    }

    /** Keeps what the page shows under a name, in the place of the view that had it. False when there are too many. */
    public static boolean save(Prefs prefs, String name, TaskQuery q) {
        name = name.trim();
        if (name.length() > MAX_NAME) name = name.substring(0, MAX_NAME).trim();
        if (name.isEmpty()) return false;
        List<View> all = list(prefs);
        View v = new View(name, q.encode(), q.text.trim());
        int at = find(all, name);
        if (at >= 0) all.set(at, v);
        else if (all.size() >= MAX) return false;
        else all.add(v);
        store(prefs, all);
        return true;
    }

    /** False when another view has that name. */
    public static boolean rename(Prefs prefs, String from, String to) {
        List<View> all = list(prefs);
        int at = find(all, from), other = find(all, to.trim());
        if (at < 0 || to.trim().isEmpty() || (other >= 0 && other != at)) return false;
        all.set(at, new View(to.trim().substring(0, Math.min(MAX_NAME, to.trim().length())), all.get(at).query, all.get(at).text));
        store(prefs, all);
        return true;
    }

    public static void delete(Prefs prefs, String name) {
        List<View> all = list(prefs);
        int at = find(all, name);
        if (at < 0) return;
        all.remove(at);
        store(prefs, all);
    }

    /** To the front of the row. */
    public static void first(Prefs prefs, String name) {
        List<View> all = list(prefs);
        int at = find(all, name);
        if (at <= 0) return;
        all.add(0, all.remove(at));
        store(prefs, all);
    }
}
