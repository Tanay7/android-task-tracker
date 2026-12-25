package io.github.tanay7.tasks.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import io.github.tanay7.tasks.R;

/** The SQLite database (on the phone only: the app never goes online). */
final class Db extends SQLiteOpenHelper {

    static final String NAME = "tasks.db";
    static final int VERSION = 5;

    private final Context context;

    Db(Context c, String name) {
        super(c, name, null, VERSION);
        context = c;
        setWriteAheadLoggingEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE statuses(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL,"
                + " color INTEGER NOT NULL, kind INTEGER NOT NULL, position INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE projects(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL,"
                + " color INTEGER NOT NULL, emoji TEXT NOT NULL DEFAULT '', archived INTEGER NOT NULL DEFAULT 0,"
                + " position INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE tags(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL COLLATE NOCASE,"
                + " color INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE tasks(id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL,"
                + " notes TEXT NOT NULL DEFAULT '', status_id INTEGER NOT NULL, priority INTEGER NOT NULL DEFAULT 0,"
                + " project_id INTEGER NOT NULL DEFAULT 0, due INTEGER NOT NULL DEFAULT -1,"
                + " due_time INTEGER NOT NULL DEFAULT -1, start INTEGER NOT NULL DEFAULT -1,"
                + " remind_at INTEGER NOT NULL DEFAULT 0, remind_offset INTEGER NOT NULL DEFAULT -1,"
                + " repeat TEXT NOT NULL DEFAULT '', estimate INTEGER NOT NULL DEFAULT 0,"
                + " spent INTEGER NOT NULL DEFAULT 0, timer_start INTEGER NOT NULL DEFAULT 0,"
                + " created INTEGER NOT NULL, updated INTEGER NOT NULL, completed INTEGER NOT NULL DEFAULT 0,"
                + " deleted INTEGER NOT NULL DEFAULT 0, pinned INTEGER NOT NULL DEFAULT 0,"
                + " position INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE task_tags(task_id INTEGER NOT NULL, tag_id INTEGER NOT NULL,"
                + " PRIMARY KEY(task_id, tag_id))");
        db.execSQL("CREATE TABLE subtasks(id INTEGER PRIMARY KEY AUTOINCREMENT, task_id INTEGER NOT NULL,"
                + " title TEXT NOT NULL, done INTEGER NOT NULL DEFAULT 0, position INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE events(id INTEGER PRIMARY KEY AUTOINCREMENT, task_id INTEGER NOT NULL,"
                + " at INTEGER NOT NULL, kind INTEGER NOT NULL, value TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE INDEX tasks_deleted ON tasks(deleted)");
        db.execSQL("CREATE INDEX subtasks_task ON subtasks(task_id)");
        db.execSQL("CREATE INDEX events_task ON events(task_id)");
        db.execSQL("CREATE INDEX task_tags_tag ON task_tags(tag_id)");
        createAttachments(db);
        createDependencies(db);
        createNotes(db);
        createMore(db);
        seed(db);
    }

    /** The statuses and projects a new install starts with (all can be renamed, recoloured or removed). */
    private void seed(SQLiteDatabase db) {
        Object[][] statuses = {
                {R.string.status_todo, 0xFF64748B, Model.KIND_TODO},
                {R.string.status_in_progress, 0xFF2F6BFF, Model.KIND_ACTIVE},
                {R.string.status_waiting, 0xFFD97706, Model.KIND_WAITING},
                {R.string.status_review, 0xFF7C3AED, Model.KIND_ACTIVE},
                {R.string.status_done, 0xFF12A150, Model.KIND_DONE},
                {R.string.status_cancelled, 0xFF9CA3AF, Model.KIND_CANCELLED},
        };
        for (int i = 0; i < statuses.length; i++) {
            ContentValues v = new ContentValues();
            v.put("name", context.getString((Integer) statuses[i][0]));
            v.put("color", (Integer) statuses[i][1]);
            v.put("kind", (Integer) statuses[i][2]);
            v.put("position", i);
            db.insert("statuses", null, v);
        }
        Object[][] projects = {
                {R.string.project_personal, 0xFF0D9488, "🏠"},
                {R.string.project_work, 0xFF2F6BFF, "💼"},
        };
        for (int i = 0; i < projects.length; i++) {
            ContentValues v = new ContentValues();
            v.put("name", context.getString((Integer) projects[i][0]));
            v.put("color", (Integer) projects[i][1]);
            v.put("emoji", (String) projects[i][2]);
            v.put("position", i);
            db.insert("projects", null, v);
        }
    }

    /** Version 3: a task that waits on others is blocked until they are finished or cancelled. */
    static void createDependencies(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS task_deps(task_id INTEGER NOT NULL, depends_on INTEGER NOT NULL,"
                + " PRIMARY KEY(task_id, depends_on))");
        db.execSQL("CREATE INDEX IF NOT EXISTS task_deps_on ON task_deps(depends_on)");
    }

    /** Version 4: the Notes page. An item of a checklist is ticked when done_at isn't 0. */
    static void createNotes(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS notes(id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL DEFAULT '',"
                + " body TEXT NOT NULL DEFAULT '', kind INTEGER NOT NULL DEFAULT 0, pinned INTEGER NOT NULL DEFAULT 0,"
                + " created INTEGER NOT NULL DEFAULT 0, updated INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE IF NOT EXISTS note_items(id INTEGER PRIMARY KEY AUTOINCREMENT, note_id INTEGER NOT NULL,"
                + " title TEXT NOT NULL, position INTEGER NOT NULL DEFAULT 0, done_at INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX IF NOT EXISTS note_items_note ON note_items(note_id)");
    }

    /**
     * Version 5: goals, habits, automatic rules and custom fields; alarms, repeated and extra
     * reminders of a task; colours, folders, reminders, prices, files and the trash of the notes.
     */
    static void createMore(SQLiteDatabase db) {
        String number = " INTEGER NOT NULL DEFAULT 0", text = " TEXT NOT NULL DEFAULT ''";
        add(db, "tasks", "goal_id", number);
        add(db, "tasks", "alarm", number);
        add(db, "tasks", "nag", number);
        add(db, "tasks", "reminders", text);
        add(db, "tasks", "fields", text);
        add(db, "attachments", "note_id", number);
        for (String c : new String[]{"color", "deleted", "remind_at", "prices"}) add(db, "notes", c, number);
        add(db, "notes", "folder", text);
        add(db, "note_items", "remind_at", number);
        add(db, "note_items", "qty", " REAL NOT NULL DEFAULT 1");
        add(db, "note_items", "price", " REAL NOT NULL DEFAULT 0");
        db.execSQL("CREATE TABLE IF NOT EXISTS goals(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL,"
                + " emoji TEXT NOT NULL DEFAULT '', color INTEGER NOT NULL DEFAULT 0, target INTEGER NOT NULL DEFAULT -1,"
                + " notes TEXT NOT NULL DEFAULT '', done_at INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE IF NOT EXISTS habits(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL,"
                + " emoji TEXT NOT NULL DEFAULT '', color INTEGER NOT NULL DEFAULT 0, days INTEGER NOT NULL DEFAULT 127,"
                + " target INTEGER NOT NULL DEFAULT 1, remind INTEGER NOT NULL DEFAULT -1, archived INTEGER NOT NULL DEFAULT 0,"
                + " created INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE IF NOT EXISTS habit_log(habit_id INTEGER NOT NULL, day INTEGER NOT NULL,"
                + " count INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(habit_id, day))");
        db.execSQL("CREATE TABLE IF NOT EXISTS custom_fields(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL,"
                + " kind INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE IF NOT EXISTS rules(id INTEGER PRIMARY KEY AUTOINCREMENT, cond INTEGER NOT NULL,"
                + " cond_value TEXT NOT NULL DEFAULT '', act INTEGER NOT NULL, act_value TEXT NOT NULL DEFAULT '',"
                + " enabled INTEGER NOT NULL DEFAULT 1)");
    }

    /** Adds a column, unless it is there. */
    private static void add(SQLiteDatabase db, String table, String column, String type) {
        try (android.database.Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null)) {
            while (c.moveToNext()) if (c.getString(1).equals(column)) return;
        }
        db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + column + type);
    }

    static void createAttachments(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS attachments(id INTEGER PRIMARY KEY AUTOINCREMENT, task_id INTEGER NOT NULL,"
                + " name TEXT NOT NULL, mime TEXT NOT NULL DEFAULT '', file TEXT NOT NULL,"
                + " size INTEGER NOT NULL DEFAULT 0, added INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX IF NOT EXISTS attachments_task ON attachments(task_id)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) createAttachments(db);
        if (oldVersion < 3) createDependencies(db);
        if (oldVersion < 4) createNotes(db);
        if (oldVersion < 5) createMore(db);
    }
}
