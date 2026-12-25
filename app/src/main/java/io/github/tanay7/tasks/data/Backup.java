package io.github.tanay7.tasks.data;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Readable backups (a JSON file with every task, status, project, tag, subtask and activity, and
 * the settings except the backup password) and a CSV of the tasks for spreadsheets. Database-file
 * backups are {@link DbBackup}. Files only: nothing goes online.
 */
public final class Backup {

    private Backup() {}

    public static final String FORMAT = "task-tracker-backup";
    public static final int FORMAT_VERSION = 1;

    private static final String[] TABLES = {"statuses", "projects", "tags", "tasks", "task_tags", "task_deps", "subtasks", "events", "attachments", "notes", "note_items",
            "goals", "habits", "habit_log", "custom_fields", "rules"};

    public static void write(Repo repo, OutputStream out) throws IOException {
        write(repo, null, out);
    }

    /** Writes everything, with the settings when {@code prefs} is given (never the backup password). */
    public static void write(Repo repo, Prefs prefs, OutputStream out) throws IOException {
        try {
            JSONObject root = new JSONObject();
            root.put("format", FORMAT);
            root.put("version", FORMAT_VERSION);
            root.put("db_version", Db.VERSION);
            root.put("exported", System.currentTimeMillis());
            if (prefs != null) {
                JSONObject settings = new JSONObject();
                for (Map.Entry<String, String> e : prefs.backedUp(false).entrySet()) settings.put(e.getKey(), e.getValue());
                root.put("settings", settings);
            }
            SQLiteDatabase db = repo.db();
            for (String table : TABLES) {
                JSONArray rows = new JSONArray();
                try (Cursor c = db.rawQuery("SELECT * FROM " + table, null)) {
                    String[] cols = c.getColumnNames();
                    while (c.moveToNext()) {
                        JSONObject row = new JSONObject();
                        for (int i = 0; i < cols.length; i++) {
                            switch (c.getType(i)) {
                                case Cursor.FIELD_TYPE_INTEGER: row.put(cols[i], c.getLong(i)); break;
                                case Cursor.FIELD_TYPE_FLOAT: row.put(cols[i], c.getDouble(i)); break;
                                case Cursor.FIELD_TYPE_NULL: break;
                                default: row.put(cols[i], c.getString(i)); break;
                            }
                        }
                        rows.put(row);
                    }
                }
                root.put(table, rows);
            }
            out.write(root.toString(1).getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }

    /** Thrown for a file that is not one of this app's backups. */
    public static class NotABackup extends IOException {
        public NotABackup(String m) {
            super(m);
        }
    }

    /** Thrown for a backup made by a newer version of the app, which this one can't read. */
    public static final class NewerBackup extends NotABackup {
        public NewerBackup() {
            super("newer");
        }
    }

    /** Replaces everything with the backup. Nothing changes if the file cannot be read. */
    public static int restore(Repo repo, InputStream in) throws IOException {
        return restore(repo, null, in);
    }

    /**
     * Replaces everything with the backup, and the settings with its settings when it has them
     * and {@code prefs} is given (the backup password stays as it is). Nothing changes if the
     * file cannot be read. Returns the number of tasks.
     */
    public static int restore(Repo repo, Prefs prefs, InputStream in) throws IOException {
        JSONObject root;
        try {
            root = new JSONObject(readAll(in));
        } catch (JSONException e) {
            throw new NotABackup("not JSON");
        }
        if (!FORMAT.equals(root.optString("format"))) throw new NotABackup("format");
        if (root.optInt("version", 0) > FORMAT_VERSION || root.optInt("db_version", 0) > Db.VERSION) throw new NewerBackup();
        int tasks = 0;
        SQLiteDatabase db = repo.db();
        db.beginTransaction();
        try {
            for (String table : TABLES) {
                JSONArray rows = root.optJSONArray(table);
                if (rows == null) {
                    if (table.equals("statuses") || table.equals("tasks")) throw new NotABackup("missing " + table);
                    continue;
                }
            }
            for (String table : TABLES) db.delete(table, null, null);
            for (String table : TABLES) {
                JSONArray rows = root.optJSONArray(table);
                if (rows == null) continue;
                for (int i = 0; i < rows.length(); i++) {
                    JSONObject row = rows.getJSONObject(i);
                    ContentValues v = new ContentValues();
                    java.util.Iterator<String> keys = row.keys();
                    while (keys.hasNext()) {
                        String k = keys.next();
                        if (!k.matches("[a-z_]+")) continue;
                        Object o = row.get(k);
                        if (o instanceof Integer || o instanceof Long) v.put(k, ((Number) o).longValue());
                        else if (o instanceof Number) v.put(k, ((Number) o).doubleValue());
                        else if (o instanceof Boolean) v.put(k, (Boolean) o ? 1 : 0);
                        else v.put(k, String.valueOf(o));
                    }
                    if (db.insertWithOnConflict(table, null, v, SQLiteDatabase.CONFLICT_REPLACE) == -1) {
                        throw new NotABackup("bad row in " + table);
                    }
                    if (table.equals("tasks")) tasks++;
                }
            }
            try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM statuses", null)) {
                if (!c.moveToFirst() || c.getInt(0) == 0) throw new NotABackup("no statuses");
            }
            db.setTransactionSuccessful();
        } catch (JSONException | android.database.SQLException e) {
            throw new NotABackup(String.valueOf(e.getMessage()));
        } finally {
            db.endTransaction();
        }
        JSONObject settings = root.optJSONObject("settings");
        if (prefs != null && settings != null) {
            Map<String, String> values = new java.util.HashMap<>();
            java.util.Iterator<String> keys = settings.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                Object v = settings.opt(k);
                if (v instanceof String) values.put(k, (String) v);
            }
            prefs.restoreBackedUp(values, false);
        }
        repo.changed(Collections.emptyList());
        return tasks;
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) {
            b.write(buf, 0, n);
            if (b.size() > 64 * 1024 * 1024) throw new NotABackup("too big");
        }
        return b.toString("UTF-8");
    }

    // ------------------------------------------------------------------ CSV

    /** One row per task (also finished ones; not the trash). */
    public static void writeCsv(Repo repo, OutputStream out, String[] header, String[] priorityNames) throws IOException {
        StringBuilder b = new StringBuilder("﻿");
        row(b, (Object[]) header);
        DateTimeFormatter dt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        List<Model.Task> tasks = repo.tasks();
        for (Model.Task t : tasks) {
            Model.Project p = repo.project(t.projectId);
            StringBuilder tags = new StringBuilder();
            for (Long id : t.tagIds) {
                Model.Tag tag = repo.tag(id);
                if (tag == null) continue;
                if (tags.length() > 0) tags.append(", ");
                tags.append(tag.name);
            }
            row(b, t.title, repo.status(t.statusId).name,
                    priorityNames[Math.max(0, Math.min(priorityNames.length - 1, t.priority))],
                    p == null ? "" : p.name, tags,
                    t.hasDue() ? LocalDate.ofEpochDay(t.due).toString() : "",
                    t.dueTime >= 0 ? String.format(java.util.Locale.ROOT, "%02d:%02d", t.dueTime / 60, t.dueTime % 60) : "",
                    Repo.dateTime(t.created).format(dt),
                    t.completed > 0 ? Repo.dateTime(t.completed).format(dt) : "",
                    t.estimate > 0 ? String.valueOf(t.estimate) : "",
                    t.spent > 0 ? String.valueOf(Math.round(t.spent / 60.0)) : "",
                    t.repeat, t.subTotal > 0 ? t.subDone + "/" + t.subTotal : "", t.notes);
        }
        out.write(b.toString().getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    private static void row(StringBuilder b, Object... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) b.append(',');
            b.append(csv(String.valueOf(cells[i])));
        }
        b.append("\r\n");
    }

    static String csv(String s) {
        // a leading = + - @ would make a spreadsheet run it as a formula
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    /** Count of the rows in each table, for the "Data" screen. */
    public static Map<String, Integer> counts(Repo repo) {
        Map<String, Integer> m = new java.util.LinkedHashMap<>();
        for (String table : TABLES) {
            try (Cursor c = repo.db().rawQuery("SELECT COUNT(*) FROM " + table, null)) {
                m.put(table, c.moveToFirst() ? c.getInt(0) : 0);
            }
        }
        return m;
    }
}
