package io.github.tanay7.tasks.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import io.github.tanay7.tasks.R;

/**
 * Every read and write of the app's data. Lists are cached until the next change, so screens can
 * filter and count in memory.
 */
public final class Repo {

    /** Told about every change (reminders, home-screen widget). */
    public interface Hooks {
        void onTasksChanged(Context c, Collection<Long> taskIds);

        /** Notes or habits changed. */
        default void onNotesChanged(Context c) {}
    }

    public static volatile Hooks hooks;

    public interface Listener {
        void onDataChanged();
    }

    private static Repo instance;

    public static synchronized Repo get(Context c) {
        if (instance == null) instance = new Repo(c.getApplicationContext(), Db.NAME);
        return instance;
    }

    /** Closes the database and forgets it (after a restore, and between tests). */
    public static synchronized void reset() {
        if (instance != null) instance.helper.close();
        instance = null;
    }

    private final Context app;
    private final String name;
    private Db helper;
    private volatile SQLiteDatabase db;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    private List<Model.Status> statuses;
    private List<Model.Project> projects;
    private List<Model.Tag> tags;
    private List<Model.Task> tasks;

    private Repo(Context app, String name) {
        this.app = app;
        this.name = name;
        open();
    }

    private void open() {
        helper = new Db(app, name);
        db = helper.getWritableDatabase();
    }

    /** The database file. */
    public java.io.File databaseFile() {
        return app.getDatabasePath(name);
    }

    /**
     * Replaces the database with {@code file} (checked by {@link DbBackup#check} first), which
     * is moved into place. The Repo stays the same object, so screens and listeners keep working;
     * a file from an older version is upgraded when it is opened. Hold {@link DbBackup#SWAP}.
     */
    void replaceDatabase(java.io.File file) throws java.io.IOException {
        helper.close();
        java.io.File target = databaseFile();
        try {
            for (String suffix : new String[]{"-wal", "-shm", "-journal"}) {
                java.io.File f = new java.io.File(target.getPath() + suffix);
                if (f.exists() && !f.delete()) throw new java.io.IOException("Cannot replace " + f.getName());
            }
            java.io.File parent = target.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new java.io.IOException("No folder");
            java.nio.file.Files.move(file.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } finally {
            open();
        }
        changed(Collections.emptyList());
    }

    /** Every task, also the finished ones and those in the trash (safe on any thread). */
    public int taskCount() {
        try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM tasks", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    /** No tasks (also none finished or in the trash) and no notes: a new installation. Safe on any thread. */
    public boolean isEmpty() {
        if (taskCount() > 0) return false;
        try (Cursor c = db.rawQuery("SELECT 1 FROM notes LIMIT 1", null)) {
            return !c.moveToFirst();
        }
    }

    private final Notes notes = new Notes(this);

    /** The checklists and notes of the Notes page. */
    public Notes notes() {
        return notes;
    }

    private final Habits habits = new Habits(this);
    private final Goals goals = new Goals(this);
    private final Rules rules = new Rules(this);

    public Habits habits() {
        return habits;
    }

    public Goals goals() {
        return goals;
    }

    public Rules rules() {
        return rules;
    }

    /** Notes, habits or the like changed: the tasks are as they were. */
    void notesChanged() {
        version++;
        Hooks h = hooks;
        if (h != null) h.onNotesChanged(app);
        for (Listener l : listeners) l.onDataChanged();
    }

    SQLiteDatabase db() {
        return db;
    }

    Context context() {
        return app;
    }

    public void addListener(Listener l) {
        listeners.add(l);
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    private volatile int version;

    /** Goes up with every change: a screen that showed this version is still right. */
    public int version() {
        return version;
    }

    /** Forgets the caches and tells everyone. */
    void changed(Collection<Long> taskIds) {
        version++;
        statuses = null;
        projects = null;
        tags = null;
        tasks = null;
        Hooks h = hooks;
        if (h != null) h.onTasksChanged(app, taskIds);
        for (Listener l : listeners) l.onDataChanged();
    }

    private static List<Long> one(long id) {
        return Collections.singletonList(id);
    }

    // ================================================================ statuses

    public List<Model.Status> statuses() {
        if (statuses == null) {
            List<Model.Status> list = new ArrayList<>();
            try (Cursor c = db.rawQuery("SELECT id, name, color, kind, position FROM statuses ORDER BY position, id", null)) {
                while (c.moveToNext()) {
                    list.add(new Model.Status(c.getLong(0), c.getString(1), c.getInt(2), c.getInt(3), c.getInt(4)));
                }
            }
            statuses = list;
        }
        return statuses;
    }

    public Model.Status status(long id) {
        for (Model.Status s : statuses()) if (s.id == id) return s;
        List<Model.Status> all = statuses();
        return all.isEmpty() ? new Model.Status(id, "?", 0xFF888888, Model.KIND_TODO, 0) : all.get(0);
    }

    public int kind(long statusId) {
        for (Model.Status s : statuses()) if (s.id == statusId) return s.kind;
        return Model.KIND_TODO;
    }

    public Map<Long, Integer> kinds() {
        Map<Long, Integer> m = new HashMap<>();
        for (Model.Status s : statuses()) m.put(s.id, s.kind);
        return m;
    }

    public Model.Status firstOfKind(int kind) {
        for (Model.Status s : statuses()) if (s.kind == kind) return s;
        return null;
    }

    /** Where finished tasks go (the first Done status). */
    public long doneStatus() {
        Model.Status s = firstOfKind(Model.KIND_DONE);
        return s != null ? s.id : statuses().get(statuses().size() - 1).id;
    }

    /** Where new and reopened tasks go (the first To do status). */
    public long todoStatus() {
        Model.Status s = firstOfKind(Model.KIND_TODO);
        return s != null ? s.id : statuses().get(0).id;
    }

    public long saveStatus(Model.Status s) {
        ContentValues v = new ContentValues();
        v.put("name", s.name);
        v.put("color", s.color);
        v.put("kind", s.kind);
        if (s.id == 0) {
            v.put("position", statuses().size());
            s.id = db.insert("statuses", null, v);
        } else {
            db.update("statuses", v, "id=?", args(s.id));
        }
        changed(Collections.emptyList());
        return s.id;
    }

    public int tasksIn(long statusId) {
        int n = 0;
        for (Model.Task t : tasks()) if (t.statusId == statusId) n++;
        return n;
    }

    /** Whether a status may go: a To do and a Done status must always remain. */
    public boolean canDeleteStatus(long id) {
        Model.Status s = status(id);
        if (s.kind != Model.KIND_TODO && s.kind != Model.KIND_DONE) return statuses().size() > 1;
        int same = 0;
        for (Model.Status o : statuses()) if (o.kind == s.kind) same++;
        return same > 1;
    }

    public void deleteStatus(long id, long moveTo) {
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("status_id", moveTo);
            db.update("tasks", v, "status_id=?", args(id));
            db.delete("statuses", "id=?", args(id));
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        renumber("statuses", statuses(), id);
        changed(Collections.emptyList());
    }

    public void moveStatus(long id, int delta) {
        List<Model.Status> list = new ArrayList<>(statuses());
        int i = -1;
        for (int k = 0; k < list.size(); k++) if (list.get(k).id == id) i = k;
        int j = i + delta;
        if (i < 0 || j < 0 || j >= list.size()) return;
        Collections.swap(list, i, j);
        db.beginTransaction();
        try {
            for (int k = 0; k < list.size(); k++) setPosition("statuses", list.get(k).id, k);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        changed(Collections.emptyList());
    }

    private void setPosition(String table, long id, int position) {
        ContentValues v = new ContentValues();
        v.put("position", position);
        db.update(table, v, "id=?", args(id));
    }

    private void renumber(String table, List<?> before, long removed) {
        int p = 0;
        for (Object o : before) {
            long id = o instanceof Model.Status ? ((Model.Status) o).id : ((Model.Project) o).id;
            if (id != removed) setPosition(table, id, p++);
        }
    }

    // ================================================================ projects

    public List<Model.Project> projects() {
        if (projects == null) {
            List<Model.Project> list = new ArrayList<>();
            try (Cursor c = db.rawQuery("SELECT id, name, color, emoji, archived, position FROM projects ORDER BY position, id", null)) {
                while (c.moveToNext()) {
                    Model.Project p = new Model.Project();
                    p.id = c.getLong(0);
                    p.name = c.getString(1);
                    p.color = c.getInt(2);
                    p.emoji = c.getString(3);
                    p.archived = c.getInt(4) != 0;
                    p.position = c.getInt(5);
                    list.add(p);
                }
            }
            projects = list;
        }
        return projects;
    }

    public List<Model.Project> activeProjects() {
        List<Model.Project> list = new ArrayList<>();
        for (Model.Project p : projects()) if (!p.archived) list.add(p);
        return list;
    }

    /** Null for "no project" or one that no longer exists. */
    public Model.Project project(long id) {
        if (id == 0) return null;
        for (Model.Project p : projects()) if (p.id == id) return p;
        return null;
    }

    public Model.Project projectByName(String name) {
        for (Model.Project p : projects()) if (p.name.equalsIgnoreCase(name.trim())) return p;
        return null;
    }

    public long saveProject(Model.Project p) {
        ContentValues v = new ContentValues();
        v.put("name", p.name);
        v.put("color", p.color);
        v.put("emoji", p.emoji == null ? "" : p.emoji);
        v.put("archived", p.archived ? 1 : 0);
        if (p.id == 0) {
            v.put("position", projects().size());
            p.id = db.insert("projects", null, v);
        } else {
            db.update("projects", v, "id=?", args(p.id));
        }
        changed(Collections.emptyList());
        return p.id;
    }

    public void deleteProject(long id) {
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("project_id", 0);
            db.update("tasks", v, "project_id=?", args(id));
            db.delete("projects", "id=?", args(id));
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        renumber("projects", projects(), id);
        changed(Collections.emptyList());
    }

    public void moveProject(long id, int delta) {
        List<Model.Project> list = new ArrayList<>(projects());
        int i = -1;
        for (int k = 0; k < list.size(); k++) if (list.get(k).id == id) i = k;
        int j = i + delta;
        if (i < 0 || j < 0 || j >= list.size()) return;
        Collections.swap(list, i, j);
        db.beginTransaction();
        try {
            for (int k = 0; k < list.size(); k++) setPosition("projects", list.get(k).id, k);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        changed(Collections.emptyList());
    }

    public int tasksInProject(long id) {
        int n = 0;
        for (Model.Task t : tasks()) if (t.projectId == id) n++;
        return n;
    }

    // ================================================================ tags

    public List<Model.Tag> tags() {
        if (tags == null) {
            List<Model.Tag> list = new ArrayList<>();
            try (Cursor c = db.rawQuery("SELECT id, name, color FROM tags ORDER BY name COLLATE NOCASE", null)) {
                while (c.moveToNext()) {
                    Model.Tag t = new Model.Tag();
                    t.id = c.getLong(0);
                    t.name = c.getString(1);
                    t.color = c.getInt(2);
                    list.add(t);
                }
            }
            tags = list;
        }
        return tags;
    }

    public Model.Tag tag(long id) {
        for (Model.Tag t : tags()) if (t.id == id) return t;
        return null;
    }

    /** The tag with this name, made if there is none yet. */
    public long tagId(String name, int color) {
        String n = name.trim();
        for (Model.Tag t : tags()) if (t.name.equalsIgnoreCase(n)) return t.id;
        Model.Tag t = new Model.Tag();
        t.name = n;
        t.color = color;
        return saveTag(t);
    }

    public long saveTag(Model.Tag t) {
        ContentValues v = new ContentValues();
        v.put("name", t.name);
        v.put("color", t.color);
        if (t.id == 0) t.id = db.insert("tags", null, v);
        else db.update("tags", v, "id=?", args(t.id));
        changed(Collections.emptyList());
        return t.id;
    }

    public void deleteTag(long id) {
        db.delete("task_tags", "tag_id=?", args(id));
        db.delete("tags", "id=?", args(id));
        changed(Collections.emptyList());
    }

    public int tasksWithTag(long id) {
        int n = 0;
        for (Model.Task t : tasks()) if (t.tagIds.contains(id)) n++;
        return n;
    }

    // ================================================================ tasks: reading

    private static final String TASK_COLS = "id, title, notes, status_id, priority, project_id, due, due_time, start,"
            + " remind_at, remind_offset, repeat, estimate, spent, timer_start, created, updated, completed, deleted,"
            + " pinned, position, goal_id, alarm, nag, reminders, fields";

    private static Model.Task readTask(Cursor c) {
        Model.Task t = new Model.Task();
        t.id = c.getLong(0);
        t.title = c.getString(1);
        t.notes = c.getString(2);
        t.statusId = c.getLong(3);
        t.priority = c.getInt(4);
        t.projectId = c.getLong(5);
        t.due = c.getLong(6);
        t.dueTime = c.getInt(7);
        t.start = c.getLong(8);
        t.remindAt = c.getLong(9);
        t.remindOffset = c.getInt(10);
        t.repeat = c.getString(11);
        t.estimate = c.getInt(12);
        t.spent = c.getLong(13);
        t.timerStart = c.getLong(14);
        t.created = c.getLong(15);
        t.updated = c.getLong(16);
        t.completed = c.getLong(17);
        t.deleted = c.getLong(18);
        t.pinned = c.getInt(19) != 0;
        t.position = c.getInt(20);
        t.goalId = c.getLong(21);
        t.alarm = c.getInt(22) != 0;
        t.nag = c.getInt(23);
        t.reminders = Fields.numbers(c.getString(24));
        t.fields = Fields.read(c.getString(25));
        return t;
    }

    private List<Model.Task> query(String where, String[] args) {
        List<Model.Task> list = new ArrayList<>();
        Map<Long, Model.Task> byId = new HashMap<>();
        try (Cursor c = db.rawQuery("SELECT " + TASK_COLS + " FROM tasks WHERE " + where, args)) {
            while (c.moveToNext()) {
                Model.Task t = readTask(c);
                list.add(t);
                byId.put(t.id, t);
            }
        }
        if (list.isEmpty()) return list;
        try (Cursor c = db.rawQuery("SELECT task_id, tag_id FROM task_tags", null)) {
            while (c.moveToNext()) {
                Model.Task t = byId.get(c.getLong(0));
                if (t != null) t.tagIds.add(c.getLong(1));
            }
        }
        try (Cursor c = db.rawQuery("SELECT task_id, COUNT(*), SUM(done) FROM subtasks GROUP BY task_id", null)) {
            while (c.moveToNext()) {
                Model.Task t = byId.get(c.getLong(0));
                if (t != null) {
                    t.subTotal = c.getInt(1);
                    t.subDone = c.getInt(2);
                }
            }
        }
        try (Cursor c = db.rawQuery("SELECT task_id, COUNT(*) FROM attachments WHERE note_id = 0 GROUP BY task_id", null)) {
            while (c.moveToNext()) {
                Model.Task t = byId.get(c.getLong(0));
                if (t != null) t.attachments = c.getInt(1);
            }
        }
        // what each task waits on (tasks in the trash don't count), and whether it is still blocked
        try (Cursor c = db.rawQuery("SELECT d.task_id, d.depends_on, s.kind FROM task_deps d JOIN tasks o ON o.id = d.depends_on"
                + " LEFT JOIN statuses s ON s.id = o.status_id WHERE o.deleted = 0 ORDER BY o.position, o.id", null)) {
            while (c.moveToNext()) {
                Model.Task t = byId.get(c.getLong(0));
                if (t == null) continue;
                t.dependsOn.add(c.getLong(1));
                if (c.isNull(2) || !Model.isClosed(c.getInt(2))) t.blocked = true;
            }
        }
        return list;
    }

    // ================================================================ dependencies

    /**
     * Whether {@code task} waits on {@code other}, directly or through tasks in between. A task
     * can't wait on one that waits on it: that would block both for ever.
     */
    public boolean waitsOn(long task, long other) {
        java.util.ArrayDeque<Long> todo = new java.util.ArrayDeque<>();
        Set<Long> seen = new java.util.HashSet<>();
        todo.add(task);
        while (!todo.isEmpty()) {
            long at = todo.poll();
            if (!seen.add(at)) continue;
            try (Cursor c = db.rawQuery("SELECT depends_on FROM task_deps WHERE task_id=?", args(at))) {
                while (c.moveToNext()) {
                    long next = c.getLong(0);
                    if (next == other) return true;
                    todo.add(next);
                }
            }
        }
        return false;
    }

    /** Open tasks that wait on {@code id} directly (blocked or ready to start). */
    public List<Model.Task> waitingOn(long id) {
        List<Model.Task> out = new ArrayList<>();
        for (Model.Task t : query("deleted = 0 AND id IN (SELECT task_id FROM task_deps WHERE depends_on = ?)", args(id))) {
            Integer k = kinds().get(t.statusId);
            if (k == null || !Model.isClosed(k)) out.add(t);
        }
        return out;
    }

    // ================================================================ attachments

    public List<Model.Attachment> attachments(long taskId) {
        List<Model.Attachment> out = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT id, task_id, name, mime, file, size, added FROM attachments WHERE task_id=? AND note_id=0 ORDER BY id",
                args(taskId))) {
            while (c.moveToNext()) {
                Model.Attachment a = new Model.Attachment();
                a.id = c.getLong(0);
                a.taskId = c.getLong(1);
                a.name = c.getString(2);
                a.mime = c.getString(3);
                a.file = c.getString(4);
                a.size = c.getLong(5);
                a.added = c.getLong(6);
                out.add(a);
            }
        }
        return out;
    }

    /** Every file of tasks and notes, also of those in the trash. */
    public List<Model.Attachment> files() {
        List<Model.Attachment> out = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT id, task_id, name, mime, file, size, added, note_id FROM attachments ORDER BY added DESC", null)) {
            while (c.moveToNext()) {
                Model.Attachment a = new Model.Attachment();
                a.id = c.getLong(0);
                a.taskId = c.getLong(1);
                a.name = c.getString(2);
                a.mime = c.getString(3);
                a.file = c.getString(4);
                a.size = c.getLong(5);
                a.added = c.getLong(6);
                a.noteId = c.getLong(7);
                out.add(a);
            }
        }
        return out;
    }

    /** Every file of a note, for {@link Notes}. */
    List<Model.Attachment> noteFiles() {
        List<Model.Attachment> out = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT id, name, mime, file, size, added, note_id FROM attachments WHERE note_id>0 ORDER BY id", null)) {
            while (c.moveToNext()) {
                Model.Attachment a = new Model.Attachment();
                a.id = c.getLong(0);
                a.name = c.getString(1);
                a.mime = c.getString(2);
                a.file = c.getString(3);
                a.size = c.getLong(4);
                a.added = c.getLong(5);
                a.noteId = c.getLong(6);
                out.add(a);
            }
        }
        return out;
    }

    /** Every attached file's own name (safe on any thread). */
    public Set<String> attachmentFiles() {
        Set<String> out = new java.util.HashSet<>();
        try (Cursor c = db.rawQuery("SELECT file FROM attachments", null)) {
            while (c.moveToNext()) out.add(c.getString(0));
        }
        return out;
    }

    /** Attaches a file the app already keeps ({@link Attachments#importUri}) to a task or a note. */
    public long addAttachment(Model.Attachment a) {
        ContentValues v = new ContentValues();
        v.put("task_id", a.noteId > 0 ? 0 : a.taskId);
        v.put("note_id", a.noteId);
        v.put("name", a.name);
        v.put("mime", a.mime);
        v.put("file", a.file);
        v.put("size", a.size);
        v.put("added", a.added > 0 ? a.added : System.currentTimeMillis());
        a.id = db.insert("attachments", null, v);
        if (a.noteId > 0) {
            notesChanged();
            return a.id;
        }
        touch(a.taskId);
        changed(one(a.taskId));
        return a.id;
    }

    /** Removes an attachment and its file. */
    public void deleteAttachment(Model.Attachment a) {
        db.delete("attachments", "id=?", args(a.id));
        Attachments.delete(app, a.file);
        if (a.noteId > 0) {
            notesChanged();
            return;
        }
        touch(a.taskId);
        changed(one(a.taskId));
    }

    private void touch(long taskId) {
        ContentValues v = new ContentValues();
        v.put("updated", System.currentTimeMillis());
        db.update("tasks", v, "id=?", args(taskId));
    }

    /** Every task that is not in the trash. */
    public List<Model.Task> tasks() {
        if (tasks == null) tasks = Collections.unmodifiableList(query("deleted = 0", null));
        return tasks;
    }

    public List<Model.Task> trash() {
        List<Model.Task> list = query("deleted != 0", null);
        Collections.sort(list, (a, b) -> Long.compare(b.deleted, a.deleted));
        return list;
    }

    /** A fresh copy of one task (also from the trash), or null. */
    public Model.Task task(long id) {
        List<Model.Task> l = query("id = ?", args(id));
        return l.isEmpty() ? null : l.get(0);
    }

    public List<Model.Subtask> subtasks(long taskId) {
        List<Model.Subtask> list = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT id, task_id, title, done, position FROM subtasks WHERE task_id=?"
                + " ORDER BY position, id", args(taskId))) {
            while (c.moveToNext()) {
                Model.Subtask s = new Model.Subtask();
                s.id = c.getLong(0);
                s.taskId = c.getLong(1);
                s.title = c.getString(2);
                s.done = c.getInt(3) != 0;
                s.position = c.getInt(4);
                list.add(s);
            }
        }
        return list;
    }

    public List<Model.Event> events(long taskId) {
        List<Model.Event> list = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT id, task_id, at, kind, value FROM events WHERE task_id=? ORDER BY at DESC, id DESC",
                args(taskId))) {
            while (c.moveToNext()) {
                Model.Event e = new Model.Event();
                e.id = c.getLong(0);
                e.taskId = c.getLong(1);
                e.at = c.getLong(2);
                e.kind = c.getInt(3);
                e.value = c.getString(4);
                list.add(e);
            }
        }
        return list;
    }

    public List<Model.Task> runningTimers() {
        List<Model.Task> list = new ArrayList<>();
        for (Model.Task t : tasks()) if (t.timerStart > 0) list.add(t);
        return list;
    }

    public Stats stats(int periodDays) {
        DayOfWeek ws = new Prefs(app).weekStartsSunday() ? DayOfWeek.SUNDAY : DayOfWeek.MONDAY;
        return Stats.compute(tasks(), kinds(), LocalDate.now(), ZoneId.systemDefault(), periodDays, ws);
    }

    // ================================================================ tasks: writing

    /** What a change did, so it can be undone. */
    public static final class Change {
        public final List<Model.Task> before = new ArrayList<>();
        public final List<Long> spawned = new ArrayList<>();
        /** The automatic rules that changed something. */
        public final List<Rules.Rule> rules = new ArrayList<>();
        /** The due date of the next copy of a repeating task, if one was made. */
        public LocalDate nextDue;

        public boolean isEmpty() {
            return before.isEmpty() && spawned.isEmpty();
        }
    }

    /** The reminder time from the due date and offset. 0 when it cannot be worked out. */
    public long remindTime(Model.Task t) {
        if (t.remindOffset < 0 || !t.hasDue()) return t.remindOffset < 0 ? t.remindAt : 0;
        int minute = t.dueTime >= 0 ? t.dueTime : new Prefs(app).reminderTime();
        LocalDateTime at = LocalDate.ofEpochDay(t.due).atTime(LocalTime.of(minute / 60, minute % 60))
                .minusMinutes(t.remindOffset);
        return at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    /**
     * The next time the task reminds after {@code now}: its reminder, one of the extra ones before
     * the due time, or (until it is done) the reminder repeated every so many minutes. 0 for never.
     */
    public long nextReminder(Model.Task t, long now) {
        long main = remindTime(t), next = main > now ? main : 0;
        if (t.nag > 0 && main > 0 && main <= now) {
            long every = t.nag * 60_000L;
            next = main + ((now - main) / every + 1) * every;
        }
        if (t.hasDue() && !t.reminders.isEmpty()) {
            Model.Task at = new Model.Task();
            at.due = t.due;
            at.dueTime = t.dueTime;
            for (int minutes : t.reminders) {
                at.remindOffset = minutes;
                long one = remindTime(at);
                if (one > now && (next == 0 || one < next)) next = one;
            }
        }
        return next;
    }

    /** Stops the repeated reminders until the task gets another reminder. */
    public Change stopNagging(long id) {
        return bulk(one(id), t -> {
            if (t.nag <= 0) return false;
            t.nag = -t.nag;
            return true;
        });
    }

    /** Moves a task to a day and a time (dragged in the day planner or the week). */
    public Change setTime(long id, long day, int minute) {
        return bulk(one(id), t -> {
            t.due = day;
            t.dueTime = minute;
            return true;
        });
    }

    /** Start and due date together (dragged on the timeline). */
    public Change setDates(long id, long start, long due) {
        return bulk(one(id), t -> {
            t.start = start;
            t.due = due;
            return true;
        });
    }

    // ---- custom fields

    private Map<Long, Model.Field> fieldCache;
    private int fieldsCached = -1;

    public Model.Field field(long id) {
        if (fieldCache == null || fieldsCached != version()) {
            fieldCache = new HashMap<>();
            for (Model.Field f : fields()) fieldCache.put(f.id, f);
            fieldsCached = version();
        }
        return fieldCache.get(id);
    }

    public List<Model.Field> fields() {
        List<Model.Field> out = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT id, name, kind FROM custom_fields ORDER BY id", null)) {
            while (c.moveToNext()) {
                Model.Field f = new Model.Field();
                f.id = c.getLong(0);
                f.name = c.getString(1);
                f.kind = c.getInt(2);
                out.add(f);
            }
        }
        return out;
    }

    public long saveField(Model.Field f) {
        ContentValues v = new ContentValues();
        v.put("name", f.name.trim());
        v.put("kind", f.kind);
        if (f.id == 0) f.id = db.insert("custom_fields", null, v);
        else db.update("custom_fields", v, "id=?", args(f.id));
        notesChanged();
        return f.id;
    }

    /** Removes the field, and what the tasks have in it. */
    public void deleteField(long id) {
        db.beginTransaction();
        try {
            for (Model.Task t : query("fields != ''", null)) if (t.fields.remove(id) != null) writeRow(t);
            db.delete("custom_fields", "id=?", args(id));
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        changed(Collections.emptyList());
    }

    /** Seconds of tracked time in the activity log between two moments. */
    public long tracked(long from, long to) {
        try (Cursor c = db.rawQuery("SELECT SUM(CAST(value AS INTEGER)) FROM events WHERE kind=" + Model.Event.TIME
                + " AND at>=? AND at<?", args(from, to))) {
            return c.moveToFirst() ? Math.max(0, c.getLong(0)) : 0;
        }
    }

    private ContentValues values(Model.Task t) {
        ContentValues v = new ContentValues();
        v.put("title", t.title == null ? "" : t.title);
        v.put("notes", t.notes == null ? "" : t.notes);
        v.put("status_id", t.statusId);
        v.put("priority", t.priority);
        v.put("project_id", t.projectId);
        v.put("due", t.due);
        v.put("due_time", t.dueTime);
        v.put("start", t.start);
        v.put("remind_at", t.remindAt);
        v.put("remind_offset", t.remindOffset);
        v.put("repeat", t.repeat == null ? "" : t.repeat);
        v.put("estimate", t.estimate);
        v.put("spent", t.spent);
        v.put("timer_start", t.timerStart);
        v.put("created", t.created);
        v.put("updated", t.updated);
        v.put("completed", t.completed);
        v.put("deleted", t.deleted);
        v.put("pinned", t.pinned ? 1 : 0);
        v.put("position", t.position);
        v.put("goal_id", t.goalId);
        v.put("alarm", t.alarm ? 1 : 0);
        v.put("nag", t.nag);
        v.put("reminders", Fields.text(t.reminders));
        v.put("fields", Fields.write(t.fields));
        return v;
    }

    /** Writes a task's row and tags exactly as given (no history, no side effects). */
    long writeRow(Model.Task t) {
        ContentValues v = values(t);
        if (t.id > 0 && exists(t.id)) {
            db.update("tasks", v, "id=?", args(t.id));
        } else {
            if (t.id > 0) v.put("id", t.id);
            t.id = db.insert("tasks", null, v);
        }
        db.delete("task_tags", "task_id=?", args(t.id));
        for (Long tag : new LinkedHashSet<>(t.tagIds)) {
            ContentValues tv = new ContentValues();
            tv.put("task_id", t.id);
            tv.put("tag_id", tag);
            db.insertWithOnConflict("task_tags", null, tv, SQLiteDatabase.CONFLICT_IGNORE);
        }
        db.delete("task_deps", "task_id=?", args(t.id));
        for (Long on : new LinkedHashSet<>(t.dependsOn)) {
            if (on == t.id || !exists(on) || waitsOn(on, t.id)) continue;
            ContentValues dv = new ContentValues();
            dv.put("task_id", t.id);
            dv.put("depends_on", on);
            db.insertWithOnConflict("task_deps", null, dv, SQLiteDatabase.CONFLICT_IGNORE);
        }
        return t.id;
    }

    private boolean exists(long id) {
        try (Cursor c = db.rawQuery("SELECT 1 FROM tasks WHERE id=?", args(id))) {
            return c.moveToFirst();
        }
    }

    void writeSubtasks(long taskId, List<Model.Subtask> subs) {
        db.delete("subtasks", "task_id=?", args(taskId));
        int p = 0;
        for (Model.Subtask s : subs) {
            if (s.title == null || s.title.trim().isEmpty()) continue;
            ContentValues v = new ContentValues();
            v.put("task_id", taskId);
            v.put("title", s.title.trim());
            v.put("done", s.done ? 1 : 0);
            v.put("position", p++);
            s.id = db.insert("subtasks", null, v);
            s.taskId = taskId;
        }
    }

    void event(long taskId, int kind, String value, long at) {
        ContentValues v = new ContentValues();
        v.put("task_id", taskId);
        v.put("at", at);
        v.put("kind", kind);
        v.put("value", value == null ? "" : value);
        db.insert("events", null, v);
    }

    /**
     * Saves a task (new when its id is 0). Subtasks are replaced when given (null leaves them).
     * Finishing a repeating task makes its next copy.
     */
    public Change save(Model.Task t, List<Model.Subtask> subs) {
        Change ch = new Change();
        db.beginTransaction();
        try {
            saveInTx(t, subs, ch, System.currentTimeMillis());
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        List<Long> ids = new ArrayList<>();
        ids.add(t.id);
        ids.addAll(ch.spawned);
        changed(ids);
        return ch;
    }

    private void saveInTx(Model.Task t, List<Model.Subtask> subs, Change ch, long now) {
        Model.Task old = t.id > 0 ? task(t.id) : null;
        if (old != null) ch.before.add(old);
        ch.rules.addAll(rules.apply(t, old));
        // a new time to remind starts the repeated reminders again
        if (t.nag < 0 && (old == null || remindTime(old) != remindTime(t))) t.nag = -t.nag;
        int oldKind = old == null ? -1 : kind(old.statusId);
        int newKind = kind(t.statusId);
        if (newKind == Model.KIND_DONE) {
            // stays finished at the time it was finished; a new task keeps a time it was given
            if (oldKind == Model.KIND_DONE && old.completed > 0) t.completed = old.completed;
            else if (old != null || t.completed == 0) t.completed = now;
        } else {
            t.completed = 0;
        }
        if (Model.isClosed(newKind) && t.timerStart > 0) {
            t.spent = t.spentNow(now);
            t.timerStart = 0;
        }
        if (t.remindOffset >= 0) {
            if (t.hasDue()) t.remindAt = remindTime(t);
            else {
                t.remindAt = 0;
                t.remindOffset = Model.REMIND_ABSOLUTE;
            }
        }
        if (t.created == 0) t.created = now;
        t.updated = now;
        writeRow(t);
        if (subs != null) writeSubtasks(t.id, subs);
        if (old == null) event(t.id, Model.Event.CREATED, "", now);
        if (old == null ? newKind != Model.KIND_TODO : old.statusId != t.statusId) {
            event(t.id, Model.Event.STATUS, status(t.statusId).name, now);
        }
        if (old != null && old.spent != t.spent && t.spent > old.spent && old.timerStart > 0 && t.timerStart == 0) {
            event(t.id, Model.Event.TIME, String.valueOf(t.spent - old.spent), now);
        }
        if (newKind == Model.KIND_DONE && oldKind != Model.KIND_DONE && t.repeats()) spawnNext(t, ch, now);
    }

    /** The next copy of a repeating task that was just finished. */
    private void spawnNext(Model.Task t, Change ch, long now) {
        LocalDate doneOn = Stats.day(now, ZoneId.systemDefault());
        LocalDate due = t.hasDue() ? LocalDate.ofEpochDay(t.due) : null;
        LocalDate next = Recurrence.nextDue(t.repeat, due, doneOn);
        if (next == null) return;
        Model.Task n = t.copy();
        n.id = 0;
        n.statusId = todoStatus();
        n.completed = 0;
        n.spent = 0;
        n.timerStart = 0;
        n.created = now;
        n.updated = now;
        n.nag = Math.abs(t.nag);
        if (t.hasDue() && t.start != Model.NO_DATE) n.start = t.start + (next.toEpochDay() - t.due);
        else n.start = Model.NO_DATE;
        if (t.remindOffset < 0 && t.remindAt > 0 && due != null) {
            // an absolute reminder keeps its distance to the due date
            n.remindAt = t.remindAt + (next.toEpochDay() - t.due) * 86_400_000L;
        }
        n.due = next.toEpochDay();
        if (n.remindOffset >= 0) n.remindAt = remindTime(n);
        writeRow(n);
        List<Model.Subtask> subs = subtasks(t.id);
        for (Model.Subtask s : subs) s.done = false;
        writeSubtasks(n.id, subs);
        event(n.id, Model.Event.CREATED, "", now);
        event(t.id, Model.Event.REPEATED, String.valueOf(n.due), now);
        ch.spawned.add(n.id);
        ch.nextDue = next;
    }

    private Change bulk(Collection<Long> ids, TaskEdit edit) {
        Change ch = new Change();
        long now = System.currentTimeMillis();
        List<Long> touched = new ArrayList<>();
        db.beginTransaction();
        try {
            for (Long id : ids) {
                Model.Task t = task(id);
                if (t == null) continue;
                if (!edit.apply(t)) continue;
                saveInTx(t, null, ch, now);
                touched.add(id);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        touched.addAll(ch.spawned);
        changed(touched);
        return ch;
    }

    private interface TaskEdit {
        /** Changes the task; false to leave it as it is. */
        boolean apply(Model.Task t);
    }

    public Change setStatus(Collection<Long> ids, long statusId) {
        return bulk(ids, t -> {
            if (t.statusId == statusId) return false;
            t.statusId = statusId;
            return true;
        });
    }

    /** Ticks a task off, or reopens a finished (or cancelled) one. */
    public Change toggleDone(long id) {
        Model.Task t = task(id);
        if (t == null) return new Change();
        boolean closed = Model.isClosed(kind(t.statusId));
        return setStatus(one(id), closed ? todoStatus() : doneStatus());
    }

    public Change setPriority(Collection<Long> ids, int priority) {
        return bulk(ids, t -> {
            t.priority = priority;
            return true;
        });
    }

    public Change setProject(Collection<Long> ids, long projectId) {
        return bulk(ids, t -> {
            t.projectId = projectId;
            return true;
        });
    }

    /** 0 for none. */
    public Change setGoal(Collection<Long> ids, long goalId) {
        return bulk(ids, t -> {
            t.goalId = goalId;
            return true;
        });
    }

    /** Moves the due date, keeping the time (no date also drops the time). */
    public Change setDue(Collection<Long> ids, long day) {
        return bulk(ids, t -> {
            t.due = day;
            if (day == Model.NO_DATE) t.dueTime = Model.NO_TIME;
            return true;
        });
    }

    public Change addTag(Collection<Long> ids, long tagId) {
        return bulk(ids, t -> {
            if (t.tagIds.contains(tagId)) return false;
            t.tagIds.add(tagId);
            return true;
        });
    }

    public Change setPinned(Collection<Long> ids, boolean pinned) {
        return bulk(ids, t -> {
            t.pinned = pinned;
            return true;
        });
    }

    public Change snooze(long id, long until) {
        return bulk(one(id), t -> {
            t.remindAt = until;
            t.remindOffset = Model.REMIND_ABSOLUTE;
            return true;
        });
    }

    /** Puts tasks in the trash (running timers are stopped and kept). */
    public Change delete(Collection<Long> ids) {
        long now = System.currentTimeMillis();
        return bulk(ids, t -> {
            if (t.timerStart > 0) {
                t.spent = t.spentNow(now);
                t.timerStart = 0;
            }
            t.deleted = now;
            return true;
        });
    }

    public Change restore(Collection<Long> ids) {
        Change ch = bulk(ids, t -> {
            t.deleted = 0;
            return true;
        });
        long now = System.currentTimeMillis();
        for (Long id : ids) event(id, Model.Event.RESTORED, "", now);
        return ch;
    }

    /** Deletes for good. */
    public void purge(Collection<Long> ids) {
        db.beginTransaction();
        try {
            for (Long id : ids) purgeOne(id);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        changed(ids);
    }

    private void purgeOne(long id) {
        for (Model.Attachment a : attachments(id)) Attachments.delete(app, a.file);
        db.delete("attachments", "task_id=?", args(id));
        db.delete("tasks", "id=?", args(id));
        db.delete("task_tags", "task_id=?", args(id));
        db.delete("task_deps", "task_id=? OR depends_on=?", args(id, id));
        db.delete("subtasks", "task_id=?", args(id));
        db.delete("events", "task_id=?", args(id));
    }

    public void emptyTrash() {
        List<Long> ids = new ArrayList<>();
        for (Model.Task t : trash()) ids.add(t.id);
        purge(ids);
        notes.purge(new ArrayList<>(notes.trash()));
    }

    /** Deletes tasks that have been in the trash longer than the given days. */
    public int purgeOldTrash(int days) {
        long limit = System.currentTimeMillis() - days * 86_400_000L;
        List<Long> ids = new ArrayList<>();
        for (Model.Task t : trash()) if (t.deleted < limit) ids.add(t.id);
        if (!ids.isEmpty()) purge(ids);
        notes.purgeOld(limit);
        return ids.size();
    }

    /** Puts tasks back as they were before a change, and removes copies it made. */
    public void undo(Change ch) {
        List<Long> ids = new ArrayList<>();
        db.beginTransaction();
        try {
            for (Long id : ch.spawned) {
                purgeOne(id);
                ids.add(id);
            }
            for (Model.Task t : ch.before) {
                writeRow(t);
                ids.add(t.id);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        changed(ids);
    }

    /** A copy of a task, not started, with its subtasks unticked. Returns the new id. */
    public long duplicate(long id) {
        Model.Task t = task(id);
        if (t == null) return 0;
        List<Model.Subtask> subs = subtasks(id);
        for (Model.Subtask s : subs) s.done = false;
        t.id = 0;
        t.statusId = todoStatus();
        t.completed = 0;
        t.spent = 0;
        t.timerStart = 0;
        t.created = 0;
        t.deleted = 0;
        t.title = app.getString(R.string.copy_of, t.title);
        save(t, subs);
        // the copy has its own copies of the files
        for (Model.Attachment a : attachments(id)) {
            String copy = Attachments.copy(app, a.file);
            if (copy == null) continue;
            a.taskId = t.id;
            a.file = copy;
            a.added = 0;
            addAttachment(a);
        }
        return t.id;
    }

    // ---- subtasks and time

    public void setSubtaskDone(long subId, boolean done) {
        ContentValues v = new ContentValues();
        v.put("done", done ? 1 : 0);
        long taskId = 0;
        try (Cursor c = db.rawQuery("SELECT task_id FROM subtasks WHERE id=?", args(subId))) {
            if (c.moveToFirst()) taskId = c.getLong(0);
        }
        db.update("subtasks", v, "id=?", args(subId));
        changed(one(taskId));
    }

    public void startTimer(long id) {
        startTimer(id, System.currentTimeMillis());
    }

    /** Starts the task's timer as of {@code at} (a focus session that began then). */
    public void startTimer(long id, long at) {
        Model.Task t = task(id);
        if (t == null || t.timerStart > 0) return;
        ContentValues v = new ContentValues();
        v.put("timer_start", at);
        // working on it: a to-do task moves to the first In progress status
        if (kind(t.statusId) == Model.KIND_TODO) {
            Model.Status active = firstOfKind(Model.KIND_ACTIVE);
            if (active != null) {
                v.put("status_id", active.id);
                event(id, Model.Event.STATUS, active.name, System.currentTimeMillis());
            }
        }
        db.update("tasks", v, "id=?", args(id));
        changed(one(id));
    }

    public void stopTimer(long id) {
        stopTimer(id, System.currentTimeMillis());
    }

    /** Stops the task's timer as of {@code now}: a focus session that ended on time, though noticed later. */
    public void stopTimer(long id, long now) {
        Model.Task t = task(id);
        if (t == null || t.timerStart == 0) return;
        long add = Math.max(0, (now - t.timerStart) / 1000);
        ContentValues v = new ContentValues();
        v.put("timer_start", 0);
        v.put("spent", t.spent + add);
        db.update("tasks", v, "id=?", args(id));
        if (add > 0) event(id, Model.Event.TIME, String.valueOf(add), now);
        changed(one(id));
    }

    /** Adds (or with a negative number takes off) tracked time by hand. */
    public void addTime(long id, long seconds) {
        Model.Task t = task(id);
        if (t == null) return;
        ContentValues v = new ContentValues();
        v.put("spent", Math.max(0, t.spent + seconds));
        db.update("tasks", v, "id=?", args(id));
        event(id, Model.Event.TIME, String.valueOf(seconds), System.currentTimeMillis());
        changed(one(id));
    }

    // ================================================================ everything

    public void deleteEverything() {
        db.beginTransaction();
        try {
            for (String table : new String[]{"tasks", "task_tags", "task_deps", "subtasks", "events", "tags", "attachments",
                    "notes", "note_items", "goals", "habits", "habit_log", "custom_fields", "rules"}) db.delete(table, null, null);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        changed(Collections.emptyList());
        Attachments.cleanup(app, this, 0);
    }

    /** A few example tasks to look around with. */
    public void addSamples() {
        long today = LocalDate.now().toEpochDay();
        long work = 0, home = 0;
        for (Model.Project p : projects()) {
            if (p.name.equals(app.getString(R.string.project_work))) work = p.id;
            if (p.name.equals(app.getString(R.string.project_personal))) home = p.id;
        }
        Model.Status active = firstOfKind(Model.KIND_ACTIVE);
        Model.Status waiting = firstOfKind(Model.KIND_WAITING);
        Object[][] rows = {
                {R.string.sample_1, today, 10 * 60, Model.P_HIGH, work, active != null ? active.id : todoStatus(), ""},
                {R.string.sample_2, today, Model.NO_TIME, Model.P_MEDIUM, home, todoStatus(), ""},
                {R.string.sample_3, today + 1, 17 * 60 + 30, Model.P_URGENT, work, todoStatus(), ""},
                {R.string.sample_4, today - 1, Model.NO_TIME, Model.P_LOW, home, todoStatus(), ""},
                {R.string.sample_5, today + 3, Model.NO_TIME, Model.P_NONE, work, waiting != null ? waiting.id : todoStatus(), ""},
                {R.string.sample_6, today, 7 * 60, Model.P_NONE, home, todoStatus(), Recurrence.daily(1)},
                {R.string.sample_7, Model.NO_DATE, Model.NO_TIME, Model.P_LOW, home, todoStatus(), ""},
                {R.string.sample_8, today - 2, Model.NO_TIME, Model.P_MEDIUM, work, doneStatus(), ""},
        };
        long tagId = tagId(app.getString(R.string.sample_tag), 0xFFDB2777);
        for (Object[] r : rows) {
            Model.Task t = new Model.Task();
            t.title = app.getString((Integer) r[0]);
            t.due = (Long) r[1];
            t.dueTime = (Integer) r[2];
            t.priority = (Integer) r[3];
            t.projectId = (Long) r[4];
            t.statusId = (Long) r[5];
            t.repeat = (String) r[6];
            if (t.priority >= Model.P_HIGH) t.tagIds.add(tagId);
            List<Model.Subtask> subs = new ArrayList<>();
            if (r[0].equals(R.string.sample_1)) {
                for (int s : new int[]{R.string.sample_sub_1, R.string.sample_sub_2, R.string.sample_sub_3}) {
                    Model.Subtask st = new Model.Subtask();
                    st.title = app.getString(s);
                    st.done = s == R.string.sample_sub_1;
                    subs.add(st);
                }
                t.estimate = 90;
                t.notes = app.getString(R.string.sample_notes);
            }
            save(t, subs);
        }
        if (notes.all().isEmpty()) {
            notes.create(Notes.KIND_TEXT, app.getString(R.string.sample_note), app.getString(R.string.sample_note_text));
            notes.add(0, Notes.parse(app.getString(R.string.sample_list)));
        }
        if (notes.thoughts().isEmpty()) notes.think(app.getString(R.string.sample_thought));
    }

    static String[] args(long id) {
        return new String[]{String.valueOf(id)};
    }

    static String[] args(long a, long b) {
        return new String[]{String.valueOf(a), String.valueOf(b)};
    }

    public static Set<Long> ids(List<Model.Task> list) {
        Set<Long> s = new LinkedHashSet<>();
        for (Model.Task t : list) s.add(t.id);
        return s;
    }

    public static long millis(LocalDate d, int minute) {
        return d.atTime(minute / 60, minute % 60).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    public static LocalDateTime dateTime(long millis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
    }
}
