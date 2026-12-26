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
 * The Notes page: checklists of small things ("buy a pen") that need no date or status, plain
 * notes, and the thoughts of the day. They are apart from the tasks: no due dates, no statistics.
 */
public final class Notes {

    /** A thought is a note of its own kind: no title, and the time it came up. */
    public static final int KIND_LIST = 0, KIND_TEXT = 1, KIND_THOUGHT = 2;
    /** A drawing: its picture and, to go on with it, its lines ({@link Sketch}) are the files. */
    public static final int KIND_DRAWING = 3;
    private static final String SKETCH = "application/x-task-tracker-drawing";
    /** The longest text of a note (the database reads a row in one piece of at most 2 MB). */
    public static final int MAX_TEXT = 300_000;
    /** The longest line that a list takes from another app; anything longer reads better as a note. */
    private static final int LONG_LINE = 300;

    private static final Pattern BULLET = Pattern.compile("^(?:[-*•–·◦▪]\\s+|\\d{1,3}[.)]\\s+)?(?:([☐☑✓✔✅])\\s*|\\[([ xX]?)]\\s*)?(.*)$",
            Pattern.DOTALL);

    private final Repo repo;
    private List<Model.Note> cache, thoughts, drawings, trash;
    private int cached = -1;

    Notes(Repo repo) {
        this.repo = repo;
    }

    // ================================================================ reading

    /** Every list and note with its items: pinned ones first, then the newest. Don't change them. */
    public List<Model.Note> all() {
        read();
        return cache;
    }

    /** Every thought, the latest first. {@link Model.Note#pinned} is its star. */
    public List<Model.Note> thoughts() {
        read();
        return thoughts;
    }

    /** Every drawing: pinned ones first, then the newest. */
    public List<Model.Note> drawings() {
        read();
        return drawings;
    }

    /** All of them that aren't in the trash, for the reminders. */
    public List<Model.Note> every() {
        List<Model.Note> out = new ArrayList<>(all());
        out.addAll(thoughts());
        out.addAll(drawings());
        return out;
    }

    /** Deleted notes, the latest first. */
    public List<Model.Note> trash() {
        read();
        return trash;
    }

    private void read() {
        if (cache != null && cached == repo.version()) return;
        List<Model.Note> out = new ArrayList<>(), minds = new ArrayList<>(), art = new ArrayList<>(), gone = new ArrayList<>();
        java.util.Map<Long, Model.Note> byId = new java.util.HashMap<>();
        try (Cursor c = repo.db().rawQuery("SELECT id, title, body, kind, pinned, created, updated, color, folder, deleted,"
                + " remind_at, prices FROM notes ORDER BY pinned DESC, id DESC", null)) {
            while (c.moveToNext()) {
                Model.Note n = new Model.Note();
                n.id = c.getLong(0);
                n.title = c.getString(1);
                n.body = c.getString(2);
                n.kind = c.getInt(3);
                n.pinned = c.getInt(4) != 0;
                n.created = c.getLong(5);
                n.updated = c.getLong(6);
                n.color = c.getInt(7);
                n.folder = c.getString(8);
                n.deleted = c.getLong(9);
                n.remindAt = c.getLong(10);
                n.prices = c.getInt(11) != 0;
                (n.deleted != 0 ? gone : n.kind == KIND_THOUGHT ? minds : n.kind == KIND_DRAWING ? art : out).add(n);
                byId.put(n.id, n);
            }
        }
        // what is left to do in its order, then what was ticked, the latest first
        try (Cursor c = repo.db().rawQuery("SELECT id, note_id, title, position, done_at, qty, price, remind_at FROM note_items"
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
                i.qty = c.getDouble(5);
                i.price = c.getDouble(6);
                i.remindAt = c.getLong(7);
                n.items.add(i);
            }
        }
        for (Model.Attachment a : repo.noteFiles()) {
            Model.Note n = byId.get(a.noteId);
            if (n != null) n.files.add(a);
        }
        gone.sort((x, y) -> Long.compare(y.deleted, x.deleted));
        minds.sort((x, y) -> x.created != y.created ? Long.compare(y.created, x.created) : Long.compare(y.id, x.id));
        cache = Collections.unmodifiableList(out);
        thoughts = Collections.unmodifiableList(minds);
        drawings = Collections.unmodifiableList(art);
        trash = Collections.unmodifiableList(gone);
        cached = repo.version();
    }

    /** The names of the folders in use, in alphabetical order. */
    public List<String> folders() {
        java.util.TreeSet<String> names = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Model.Note n : all()) if (!n.folder.isEmpty()) names.add(n.folder);
        return new ArrayList<>(names);
    }

    public Model.NoteItem item(long itemId) {
        for (Model.Note n : all()) for (Model.NoteItem i : n.items) if (i.id == itemId) return i;
        return null;
    }

    public Model.Note get(long id) {
        for (Model.Note n : all()) if (n.id == id) return n;
        for (Model.Note n : thoughts()) if (n.id == id) return n;
        for (Model.Note n : drawings()) if (n.id == id) return n;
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
        return create(kind, title, body, "");
    }

    public long create(int kind, String title, String body, String folder) {
        long id = insert(kind, title, body, false);
        if (folder != null && !folder.isEmpty()) folder(id, folder);
        else repo.notesChanged();
        return id;
    }

    /** Writes down a thought, with the time of now. Returns its id, or 0 when there is nothing in it. */
    public long think(String text) {
        text = text.trim();
        return text.isEmpty() ? 0 : create(KIND_THOUGHT, "", text);
    }

    /** A thought to go on with becomes a plain note. */
    public void keepAsNote(long id) {
        ContentValues v = new ContentValues();
        v.put("kind", KIND_TEXT);
        // the star has no meaning there: pinned would put it on top
        v.put("pinned", 0);
        note(id, v);
    }

    /** Keeps a drawing: a new one for {@code id} 0, else in the place of what that one was. Returns its id. */
    public long draw(long id, Sketch s) throws java.io.IOException {
        java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
        android.graphics.Bitmap b = s.picture();
        b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, png);
        b.recycle();
        Model.Note old = id == 0 ? null : get(id);
        List<Model.Attachment> files = new ArrayList<>();
        SQLiteDatabase db = repo.db();
        boolean kept = false;
        db.beginTransaction();
        try {
            files.add(Attachments.write(repo.context(), "drawing.png", "image/png", png.toByteArray()));
            files.add(Attachments.write(repo.context(), "drawing.json", SKETCH, s.json().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            if (old == null) id = insert(KIND_DRAWING, "", "", false);
            else touch(id);
            db.delete("attachments", "note_id=?", Repo.args(id));
            for (Model.Attachment a : files) file(id, a);
            db.setTransactionSuccessful();
            kept = true;
        } finally {
            db.endTransaction();
            // on a full disk the drawing stays as it was
            for (Model.Attachment a : kept ? old == null ? new ArrayList<Model.Attachment>() : old.files : files) {
                Attachments.delete(repo.context(), a.file);
            }
        }
        repo.notesChanged();
        return id;
    }

    private void file(long note, Model.Attachment a) {
        ContentValues v = new ContentValues();
        v.put("task_id", 0);
        v.put("note_id", note);
        v.put("name", a.name);
        v.put("mime", a.mime);
        v.put("file", a.file);
        v.put("size", a.size);
        v.put("added", a.added);
        repo.db().insertOrThrow("attachments", null, v);
    }

    /** The lines of a drawing, or null when they are missing or can't be read. */
    public Sketch sketch(Model.Note n) {
        for (Model.Attachment a : n.files) {
            java.io.File f = SKETCH.equals(a.mime) ? Attachments.file(repo.context(), a.file) : null;
            if (f == null || !f.isFile()) continue;
            try {
                return Sketch.read(new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8));
            } catch (java.io.IOException e) {
                return null;
            }
        }
        return null;
    }

    /** The same drawing once more, on its own. Returns the new one's id, or 0 when its lines are missing. */
    public long copyDrawing(long id) throws java.io.IOException {
        Model.Note n = get(id);
        Sketch s = n == null ? null : sketch(n);
        if (s == null) return 0;
        long copy = draw(0, s);
        if (!n.title.isEmpty()) rename(copy, n.title);
        return copy;
    }

    private static final Pattern TAG = Pattern.compile("(?<![\\p{L}\\p{N}_&/#])#([\\p{L}_][\\p{L}\\p{N}_-]*)");

    /** Where the #words in a text are: {from, to} each. */
    public static List<int[]> tags(String text) {
        List<int[]> out = new ArrayList<>();
        Matcher m = TAG.matcher(text);
        while (m.find()) out.add(new int[]{m.start(), m.end()});
        return out;
    }

    /** Whether #tag (in small letters, without the #) is in a text. */
    public static boolean tagged(String text, String tag) {
        for (int[] t : tags(text)) if (low(text.substring(t[0] + 1, t[1])).equals(tag)) return true;
        return false;
    }

    /** The #words of all thoughts in small letters, the most used first. */
    public List<String> thoughtTags() {
        java.util.Map<String, Integer> count = new java.util.TreeMap<>();
        for (Model.Note n : thoughts()) {
            java.util.Set<String> in = new java.util.HashSet<>();
            for (int[] t : tags(n.body)) in.add(low(n.body.substring(t[0] + 1, t[1])));
            for (String s : in) count.merge(s, 1, Integer::sum);
        }
        List<String> out = new ArrayList<>(count.keySet());
        out.sort((x, y) -> count.get(y) - count.get(x));
        return out;
    }

    private static String low(String s) {
        return s.toLowerCase(java.util.Locale.getDefault());
    }

    private static long dayOf(Model.Note n) {
        return Repo.dateTime(n.created).toLocalDate().toEpochDay();
    }

    /** The thoughts of some days (both included), the latest first. */
    public List<Model.Note> thoughts(long from, long to) {
        List<Model.Note> out = new ArrayList<>();
        for (Model.Note n : thoughts()) {
            long day = dayOf(n);
            if (day >= from && day <= to) out.add(n);
        }
        return out;
    }

    /** A thought from this day some years ago, else half a year, a month or a week ago. Null: there is none. */
    public Model.Note lookBack(java.time.LocalDate today) {
        List<Long> days = new ArrayList<>();
        for (int y = 1; y <= 20; y++) days.add(today.minusYears(y).toEpochDay());
        days.add(today.minusMonths(6).toEpochDay());
        days.add(today.minusMonths(1).toEpochDay());
        days.add(today.minusWeeks(1).toEpochDay());
        Model.Note best = null;
        int at = days.size();
        for (Model.Note n : thoughts()) {
            int i = days.indexOf(dayOf(n));
            if (i >= 0 && (i < at || i == at && n.pinned && !best.pinned)) {
                best = n;
                at = i;
            }
        }
        return best;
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
            v.put("qty", i.qty);
            v.put("price", i.price);
            v.put("remind_at", i.remindAt);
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

    /** 0 for no colour. */
    public void color(long id, int color) {
        ContentValues v = new ContentValues();
        v.put("color", color);
        note(id, v);
    }

    /** An empty name takes it out of its folder. */
    public void folder(long id, String name) {
        name = name.trim().replaceAll("\\s+", " ");
        // the same folder, however it is written
        for (String f : folders()) if (f.equalsIgnoreCase(name)) name = f;
        ContentValues v = new ContentValues();
        v.put("folder", name);
        note(id, v);
    }

    public void prices(long id, boolean on) {
        ContentValues v = new ContentValues();
        v.put("prices", on ? 1 : 0);
        note(id, v);
    }

    /** 0 for no reminder. */
    public void remind(long id, long at) {
        ContentValues v = new ContentValues();
        v.put("remind_at", at);
        note(id, v);
    }

    public void remind(Model.NoteItem i, long at) {
        item(i, "remind_at", at);
    }

    public void price(Model.NoteItem i, double qty, double price) {
        ContentValues v = new ContentValues();
        v.put("qty", qty);
        v.put("price", price);
        repo.db().update("note_items", v, "id=?", Repo.args(i.id));
        touch(i.noteId);
        repo.notesChanged();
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

    /** Puts a note in the trash. */
    public void delete(long id) {
        ContentValues v = new ContentValues();
        v.put("deleted", System.currentTimeMillis());
        repo.db().update("notes", v, "id=?", Repo.args(id));
        repo.notesChanged();
    }

    /** Takes a note out of the trash. */
    public void bringBack(long id) {
        ContentValues v = new ContentValues();
        v.put("deleted", 0);
        repo.db().update("notes", v, "id=?", Repo.args(id));
        repo.notesChanged();
    }

    /** Deletes notes for good, with their files. */
    public void purge(List<Model.Note> notes) {
        if (notes.isEmpty()) return;
        SQLiteDatabase db = repo.db();
        db.beginTransaction();
        try {
            for (Model.Note n : notes) {
                for (Model.Attachment a : n.files) Attachments.delete(repo.context(), a.file);
                db.delete("attachments", "note_id=?", Repo.args(n.id));
                db.delete("note_items", "note_id=?", Repo.args(n.id));
                db.delete("notes", "id=?", Repo.args(n.id));
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        repo.notesChanged();
    }

    void purgeOld(long before) {
        List<Model.Note> old = new ArrayList<>();
        for (Model.Note n : trash()) if (n.deleted < before) old.add(n);
        purge(old);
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
            v.put("color", n.color);
            v.put("folder", n.folder);
            v.put("deleted", n.deleted);
            v.put("remind_at", n.remindAt);
            v.put("prices", n.prices ? 1 : 0);
            db.replaceOrThrow("notes", null, v);
            db.delete("note_items", "note_id=?", Repo.args(n.id));
            for (Model.NoteItem i : n.items) {
                ContentValues iv = new ContentValues();
                iv.put("id", i.id);
                iv.put("note_id", n.id);
                iv.put("title", i.title);
                iv.put("position", i.position);
                iv.put("done_at", i.doneAt);
                iv.put("qty", i.qty);
                iv.put("price", i.price);
                iv.put("remind_at", i.remindAt);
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

    private static final Pattern PRICED = Pattern.compile("^(?:(\\d{1,5}(?:[.,]\\d{1,3})?)\\s*[x×*]\\s+)?(.+?)"
            + "(?:\\s+[^\\w\\s]?\\s?(\\d{1,9}(?:[.,]\\d{1,2})?))?$", Pattern.CASE_INSENSITIVE);

    /** For a list with prices: "3 x Pen 10" is three pens at 10 each, "Milk 60" one at 60. */
    public static void readPrice(Model.NoteItem i) {
        Matcher m = PRICED.matcher(i.title);
        if (!m.matches()) return;
        if (m.group(1) != null) i.qty = number(m.group(1));
        if (m.group(3) != null) i.price = number(m.group(3));
        i.title = m.group(2).trim();
    }

    /** A number typed by hand ("2,50" as "2.50"), or 0. */
    public static double number(String s) {
        try {
            double d = Double.parseDouble(s.trim().replace(',', '.'));
            return Double.isFinite(d) && d >= 0 ? d : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** {everything, what is ticked} of a list with prices. */
    public static double[] total(Model.Note n) {
        double all = 0, ticked = 0;
        for (Model.NoteItem i : n.items) {
            all += i.cost();
            if (i.done()) ticked += i.cost();
        }
        return new double[]{all, ticked};
    }

    /** "2" or "2.5". */
    public static String plain(double d) {
        java.math.BigDecimal b = java.math.BigDecimal.valueOf(d).setScale(3, java.math.RoundingMode.HALF_UP).stripTrailingZeros();
        return b.scale() < 0 ? b.setScale(0).toPlainString() : b.toPlainString();
    }

    private static String items(Model.Note n) {
        StringBuilder b = new StringBuilder();
        for (Model.NoteItem i : n.items) {
            b.append(b.length() > 0 ? "\n" : "").append(i.done() ? "☑ " : "☐ ");
            if (n.prices && i.qty != 1) b.append(plain(i.qty)).append(" x ");
            b.append(i.title);
            if (n.prices && i.price > 0) b.append(' ').append(plain(i.price));
        }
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
