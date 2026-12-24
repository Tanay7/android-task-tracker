package io.github.tanay7.tasks.data;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.tanay7.tasks.R;

/**
 * The Notes page: checklists of small things ("buy a pen") that need no date or status, and plain
 * notes. They are apart from the tasks: no reminders, no statistics.
 */
public final class Notes {

    public static final int KIND_LIST = 0, KIND_TEXT = 1;
    /** The longest text of a note (the database reads a row in one piece of at most 2 MB). */
    public static final int MAX_TEXT = 300_000;
    /** The longest line that a list takes from another app; anything longer reads better as a note. */
    private static final int LONG_LINE = 300;

    private static final Pattern BULLET = Pattern.compile("^(?:[-*•–·◦▪]\\s+|\\d{1,3}[.)]\\s+)?(?:([☐☑✓✔✅])\\s*|\\[([ xX]?)]\\s*)?(.*)$",
            Pattern.DOTALL);

    private final Repo repo;
    private List<Model.Note> cache;
    private int cached = -1;

    Notes(Repo repo) {
        this.repo = repo;
    }

    // ================================================================ reading

    /** Every note with its items: pinned ones first, then the newest. Don't change them. */
    public List<Model.Note> all() {
        if (cache != null && cached == repo.version()) return cache;
        List<Model.Note> out = new ArrayList<>();
        java.util.Map<Long, Model.Note> byId = new java.util.HashMap<>();
        try (Cursor c = repo.db().rawQuery("SELECT id, title, body, kind, pinned, created, updated FROM notes"
                + " ORDER BY pinned DESC, id DESC", null)) {
            while (c.moveToNext()) {
                Model.Note n = new Model.Note();
                n.id = c.getLong(0);
                n.title = c.getString(1);
                n.body = c.getString(2);
                n.kind = c.getInt(3);
                n.pinned = c.getInt(4) != 0;
                n.created = c.getLong(5);
                n.updated = c.getLong(6);
                out.add(n);
                byId.put(n.id, n);
            }
        }
        // what is left to do in its order, then what was ticked, the latest first
        try (Cursor c = repo.db().rawQuery("SELECT id, note_id, title, position, done_at FROM note_items"
                + " ORDER BY done_at > 0, done_at DESC, position, id", null)) {
            while (c.moveToNext()) {
                Model.Note n = byId.get(c.getLong(1));
                if (n == null) continue;
                Model.NoteItem i = new Model.NoteItem();
                i.id = c.getLong(0);
                i.noteId = n.id;
                i.title = c.getString(2);
                i.position = c.getInt(3);
                i.doneAt = c.getLong(4);
                n.items.add(i);
            }
        }
        cache = Collections.unmodifiableList(out);
        cached = repo.version();
        return cache;
    }

    public Model.Note get(long id) {
        for (Model.Note n : all()) if (n.id == id) return n;
        return null;
    }

    /** The checklist that quick notes go to: the one on top. Null when there is none yet. */
    public Model.Note quick() {
        for (Model.Note n : all()) if (n.kind == KIND_LIST) return n;
        return null;
    }

    // ================================================================ writing

    /** A new, empty checklist or note. */
    public long create(int kind, String title, String body) {
        long id = insert(kind, title, body, false);
        repo.notesChanged();
        return id;
    }

    private long insert(int kind, String title, String body, boolean pinned) {
        long now = System.currentTimeMillis();
        ContentValues v = new ContentValues();
        v.put("title", title.trim());
        v.put("body", cut(body));
        v.put("kind", kind);
        v.put("pinned", pinned ? 1 : 0);
        v.put("created", now);
        v.put("updated", now);
        return repo.db().insertOrThrow("notes", null, v);
    }

    /** Adds lines to a checklist; with {@code id} 0 to the one on top, which is made when there is none. */
    public long add(long id, List<Model.NoteItem> items) {
        if (items.isEmpty()) return id;
        SQLiteDatabase db = repo.db();
        db.beginTransaction();
        try {
            if (id == 0) {
                Model.Note quick = quick();
                id = quick != null ? quick.id
                        : insert(KIND_LIST, repo.context().getString(R.string.quick_list), "", true);
            }
            insertItems(id, items);
            touch(id);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        repo.notesChanged();
        return id;
    }

    private void insertItems(long id, List<Model.NoteItem> items) {
        int at = 0;
        try (Cursor c = repo.db().rawQuery("SELECT MAX(position) FROM note_items WHERE note_id=?", Repo.args(id))) {
            if (c.moveToFirst() && !c.isNull(0)) at = c.getInt(0) + 1;
        }
        for (Model.NoteItem i : items) {
            ContentValues v = new ContentValues();
            v.put("note_id", id);
            v.put("title", i.title);
            v.put("position", at++);
            v.put("done_at", i.doneAt);
            repo.db().insertOrThrow("note_items", null, v);
        }
    }

    private void touch(long id) {
        ContentValues v = new ContentValues();
        v.put("updated", System.currentTimeMillis());
        repo.db().update("notes", v, "id=?", Repo.args(id));
    }

    private void note(long id, ContentValues v) {
        v.put("updated", System.currentTimeMillis());
        repo.db().update("notes", v, "id=?", Repo.args(id));
        repo.notesChanged();
    }

    private void item(Model.NoteItem i, String column, Object value) {
        ContentValues v = new ContentValues();
        if (value instanceof String) v.put(column, (String) value);
        else v.put(column, ((Number) value).longValue());
        repo.db().update("note_items", v, "id=?", Repo.args(i.id));
        touch(i.noteId);
        repo.notesChanged();
    }

    /** Saves a plain note's title and text. */
    public void save(long id, String title, String body) {
        ContentValues v = new ContentValues();
        v.put("title", title.trim());
        v.put("body", cut(body));
        note(id, v);
    }

    public void rename(long id, String title) {
        ContentValues v = new ContentValues();
        v.put("title", title.trim());
        note(id, v);
    }

    public void pin(long id, boolean pinned) {
        ContentValues v = new ContentValues();
        v.put("pinned", pinned ? 1 : 0);
        note(id, v);
    }

    public void tick(Model.NoteItem i, boolean done) {
        item(i, "done_at", done ? System.currentTimeMillis() : 0L);
    }

    public void edit(Model.NoteItem i, String title) {
        item(i, "title", title.trim().replaceAll("\\s*\\R\\s*", " "));
    }

    public void toTop(Model.NoteItem i) {
        int first = 0;
        try (Cursor c = repo.db().rawQuery("SELECT MIN(position) FROM note_items WHERE note_id=?", Repo.args(i.noteId))) {
            if (c.moveToFirst() && !c.isNull(0)) first = c.getInt(0) - 1;
        }
        item(i, "position", first);
    }

    /** To the end of another checklist. */
    public void move(Model.NoteItem i, long to) {
        SQLiteDatabase db = repo.db();
        db.beginTransaction();
        try {
            db.delete("note_items", "id=?", Repo.args(i.id));
            touch(i.noteId);
            insertItems(to, Collections.singletonList(i));
            touch(to);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        repo.notesChanged();
    }

    public void remove(long itemId) {
        repo.db().delete("note_items", "id=?", Repo.args(itemId));
        repo.notesChanged();
    }

    /** Removes what is ticked. */
    public void clearDone(long id) {
        repo.db().delete("note_items", "note_id=? AND done_at > 0", Repo.args(id));
        touch(id);
        repo.notesChanged();
    }

    /** Unticks everything: a list that is used again (packing, the monthly shopping). */
    public void untickAll(long id) {
        ContentValues v = new ContentValues();
        v.put("done_at", 0);
        repo.db().update("note_items", v, "note_id=?", Repo.args(id));
        touch(id);
        repo.notesChanged();
    }

    public void delete(long id) {
        SQLiteDatabase db = repo.db();
        db.beginTransaction();
        try {
            db.delete("note_items", "note_id=?", Repo.args(id));
            db.delete("notes", "id=?", Repo.args(id));
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        repo.notesChanged();
    }

    /** Puts a note back as it was in {@code n} (from {@link #get} before the change): the Undo of everything here. */
    public void restore(Model.Note n) {
        SQLiteDatabase db = repo.db();
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("id", n.id);
            v.put("title", n.title);
            v.put("body", n.body);
            v.put("kind", n.kind);
            v.put("pinned", n.pinned ? 1 : 0);
            v.put("created", n.created);
            v.put("updated", n.updated);
            db.replaceOrThrow("notes", null, v);
            db.delete("note_items", "note_id=?", Repo.args(n.id));
            for (Model.NoteItem i : n.items) {
                ContentValues iv = new ContentValues();
                iv.put("id", i.id);
                iv.put("note_id", n.id);
                iv.put("title", i.title);
                iv.put("position", i.position);
                iv.put("done_at", i.doneAt);
                db.replaceOrThrow("note_items", null, iv);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        repo.notesChanged();
    }

    /** A plain note becomes a checklist with one item for each line, and the other way round. */
    public void convert(long id) {
        Model.Note n = get(id);
        if (n == null) return;
        SQLiteDatabase db = repo.db();
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("kind", n.kind == KIND_LIST ? KIND_TEXT : KIND_LIST);
            v.put("body", n.kind == KIND_LIST ? cut(items(n)) : "");
            v.put("updated", System.currentTimeMillis());
            db.update("notes", v, "id=?", Repo.args(id));
            db.delete("note_items", "note_id=?", Repo.args(id));
            if (n.kind == KIND_TEXT) insertItems(id, parse(n.body));
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        repo.notesChanged();
    }

    // ================================================================ text

    private static String cut(String s) {
        return s.length() <= MAX_TEXT ? s : s.substring(0, MAX_TEXT);
    }

    /** One item for each line, without bullets and numbers; "[x]" and "☑" are ticked. */
    public static List<Model.NoteItem> parse(String text) {
        List<Model.NoteItem> out = new ArrayList<>();
        for (String line : text.split("\\R")) {
            Matcher m = BULLET.matcher(line.trim());
            if (!m.matches()) continue;
            Model.NoteItem i = new Model.NoteItem();
            i.title = m.group(3).trim();
            boolean ticked = m.group(1) != null && !m.group(1).equals("☐") || m.group(2) != null && !m.group(2).trim().isEmpty();
            i.doneAt = ticked ? System.currentTimeMillis() : 0;
            if (!i.title.isEmpty()) out.add(i);
        }
        return out;
    }

    private static String items(Model.Note n) {
        StringBuilder b = new StringBuilder();
        for (Model.NoteItem i : n.items) b.append(b.length() > 0 ? "\n" : "").append(i.done() ? "☑ " : "☐ ").append(i.title);
        return b.toString();
    }

    /** The whole note as text, to share it. */
    public static String text(Model.Note n) {
        String body = n.kind == KIND_LIST ? items(n) : n.body;
        return n.title.isEmpty() ? body : body.isEmpty() ? n.title : n.title + "\n" + body;
    }

    /**
     * Text from another app: a line or two (a product's name and its link) goes on the checklist on
     * top, a list becomes a checklist of its own and anything longer a note. Returns the note's id,
     * or 0 when there was nothing in it.
     */
    public long keep(String subject, String text) {
        subject = subject.trim().replaceAll("\\s+", " ");
        text = text.trim();
        String[] lines = text.split("\\R+");
        String whole = subject.isEmpty() || text.contains(subject) ? text : (subject + "\n" + text).trim();
        if (whole.isEmpty()) return 0;
        if (lines.length <= 2 && whole.length() <= LONG_LINE && !marked(lines)) {
            Model.NoteItem i = new Model.NoteItem();
            i.title = whole.replaceAll("\\s*\\R\\s*", " ");
            return add(0, Collections.singletonList(i));
        }
        if (marked(lines)) {
            // "Shopping:" over the list is its title
            String title = subject;
            if (title.isEmpty() && !mark(lines[0])) {
                title = lines[0].trim().replaceFirst("\\s*:$", "");
                text = text.substring(text.indexOf(lines[0]) + lines[0].length());
            }
            long id = create(KIND_LIST, title, "");
            return add(id, parse(text));
        }
        return create(KIND_TEXT, subject, text);
    }

    private static boolean mark(String line) {
        Matcher m = BULLET.matcher(line.trim());
        return m.matches() && m.start(3) > 0;
    }

    /** At least half of the lines start with a bullet, a number or a box. */
    private static boolean marked(String[] lines) {
        int marks = 0;
        for (String l : lines) if (mark(l)) marks++;
        return lines.length > 1 && marks * 2 >= lines.length;
    }
}
