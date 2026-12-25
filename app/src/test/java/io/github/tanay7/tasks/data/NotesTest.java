package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** The checklists and notes: what is stored, undone, shared, converted and backed up. */
@RunWith(RobolectricTestRunner.class)
public class NotesTest {

    private Context c;
    private Repo repo;
    private Notes notes;

    @Before
    public void setUp() {
        Repo.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        notes = repo.notes();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private long list(String title, String lines) {
        long id = notes.create(Notes.KIND_LIST, title, "");
        return notes.add(id, Notes.parse(lines));
    }

    /** "a, b | c": what is left, then what is ticked. */
    private String shown(long id) {
        StringBuilder open = new StringBuilder(), done = new StringBuilder();
        for (Model.NoteItem i : notes.get(id).items) {
            StringBuilder b = i.done() ? done : open;
            b.append(b.length() > 0 ? ", " : "").append(i.title);
        }
        return open + (done.length() > 0 ? " | " + done : "");
    }

    private Model.NoteItem item(long id, String title) {
        for (Model.NoteItem i : notes.get(id).items) if (i.title.equals(title)) return i;
        throw new AssertionError(title);
    }

    @Test
    public void theFirstThingMakesTheQuickList() {
        assertTrue(repo.isEmpty());
        assertNull(notes.quick());
        long id = notes.add(0, Notes.parse("buy a pen"));
        assertEquals("Quick list", notes.get(id).title);
        assertTrue(notes.get(id).pinned);
        assertFalse("notes count: a backup of them is worth keeping", repo.isEmpty());
        list("Shopping", "milk");
        assertEquals("still the one on top", id, notes.add(0, Notes.parse("take a xerox")));
        assertEquals("buy a pen, take a xerox", shown(id));
        assertTrue("notes are no tasks", repo.tasks().isEmpty());
    }

    @Test
    public void tickEditMoveAndUndo() {
        long id = list("Shopping", "milk\nbread\neggs");
        notes.tick(item(id, "milk"), true);
        assertEquals("bread, eggs | milk", shown(id));
        assertEquals(1, notes.get(id).done());
        notes.toTop(item(id, "eggs"));
        notes.edit(item(id, "bread"), " brown\nbread ");
        assertEquals("eggs, brown bread | milk", shown(id));

        Model.Note before = notes.get(id);
        notes.clearDone(id);
        assertEquals("eggs, brown bread", shown(id));
        notes.restore(before);
        assertEquals("eggs, brown bread | milk", shown(id));
        notes.untickAll(id);
        assertEquals("eggs, milk, brown bread".length(), shown(id).length());

        long other = list("Office", "xerox");
        Model.Note from = notes.get(id), to = notes.get(other);
        notes.move(item(id, "eggs"), other);
        assertEquals("xerox, eggs", shown(other));
        assertEquals(2, notes.get(id).items.size());
        notes.restore(to);
        notes.restore(from);
        assertEquals("xerox", shown(other));
        assertEquals(3, notes.get(id).items.size());

        Model.Note whole = notes.get(id);
        notes.delete(id);
        assertNull(notes.get(id));
        notes.restore(whole);
        assertEquals(3, notes.get(id).items.size());
        assertEquals("Shopping", notes.get(id).title);
    }

    @Test
    public void pinnedFirstThenTheNewest() {
        long a = list("A", "1"), b = list("B", "1"), d = notes.create(Notes.KIND_TEXT, "D", "text");
        notes.pin(a, true);
        StringBuilder order = new StringBuilder();
        for (Model.Note n : notes.all()) order.append(n.title);
        assertEquals("ADB", order.toString());
        assertEquals(b, notes.get(b).id);
        assertEquals(d, notes.get(d).id);
    }

    @Test
    public void aNoteTurnsIntoAChecklistAndBack() {
        long id = notes.create(Notes.KIND_TEXT, "Trip", "- passport\n2. tickets\n\n[x] visa\n☑ hotel\nplain line");
        notes.convert(id);
        Model.Note n = notes.get(id);
        assertEquals(Notes.KIND_LIST, n.kind);
        assertEquals(5, n.items.size());
        assertEquals(2, n.done());
        assertEquals("passport, tickets, plain line", shown(id).substring(0, shown(id).indexOf(" |")));
        notes.convert(id);
        n = notes.get(id);
        assertEquals(Notes.KIND_TEXT, n.kind);
        assertTrue(n.items.isEmpty());
        assertTrue(n.body, n.body.startsWith("☐ passport\n☐ tickets\n☐ plain line\n☑ "));
        notes.convert(id);
        assertEquals("nothing is lost on the way", 2, notes.get(id).done());
    }

    @Test
    public void numbersInAThingAreNotAListsNumbers() {
        List<Model.NoteItem> l = Notes.parse("2 pens\n3.5 m of cable\n-5 degrees jacket\n1) glue\nx-ray");
        StringBuilder b = new StringBuilder();
        for (Model.NoteItem i : l) b.append(i.title).append('/');
        assertEquals("2 pens/3.5 m of cable/-5 degrees jacket/glue/x-ray/", b.toString());
    }

    @Test
    public void whatOtherAppsShareFindsItsPlace() {
        // a product: its name and link, on the checklist on top
        long quick = notes.keep("Pilot V5 pen", "https://www.amazon.in/dp/B00");
        assertEquals("Pilot V5 pen https://www.amazon.in/dp/B00", shown(quick));
        assertEquals(quick, notes.keep("", "take a xerox"));
        // a list becomes a checklist
        long list = notes.keep("", "Shopping:\n- milk\n[x] bread\n- eggs");
        assertEquals("Shopping", notes.get(list).title);
        assertEquals("milk, eggs | bread", shown(list));
        // anything longer is a note
        long note = notes.keep("Meeting", "First line\nSecond line\nThird line");
        assertEquals(Notes.KIND_TEXT, notes.get(note).kind);
        assertEquals("First line\nSecond line\nThird line", notes.get(note).body);
        assertEquals(0, notes.keep(" ", "\n "));
        assertEquals(3, notes.all().size());
    }

    @Test
    public void bothKindsOfBackupCarryThem() throws Exception {
        long id = list("Shopping", "milk\n[x] bread");
        notes.create(Notes.KIND_TEXT, "Ideas", "Line 1\nLine 2");
        Prefs prefs = new Prefs(c);
        ByteArrayOutputStream json = new ByteArrayOutputStream();
        Backup.write(repo, prefs, json);
        byte[] db = DbBackup.export(c, repo, prefs);

        repo.deleteEverything();
        assertTrue(notes.all().isEmpty());
        assertTrue(repo.isEmpty());
        Backup.restore(repo, prefs, new ByteArrayInputStream(json.toByteArray()));
        assertEquals("milk | bread", shown(id));
        assertEquals("Line 1\nLine 2", notes.all().get(0).body);

        repo.deleteEverything();
        DbBackup.restore(c, repo, prefs, db);
        assertEquals("milk | bread", shown(id));
        assertEquals(2, notes.all().size());
    }

    /** An update from 1.4, and a backup made with it: the tasks stay, and notes can be added. */
    @Test
    public void aDatabaseFromBeforeNotesIsUpgraded() throws Exception {
        Model.Task t = new Model.Task();
        t.title = "Old task";
        t.statusId = repo.todoStatus();
        repo.save(t, null);
        byte[] db = DbBackup.export(c, repo, new Prefs(c));
        File f = new File(c.getCacheDir(), "v3.db");
        Files.write(f.toPath(), db);
        SQLiteDatabase old = SQLiteDatabase.openDatabase(f.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
        old.execSQL("DROP TABLE notes");
        old.execSQL("DROP TABLE note_items");
        old.setVersion(3);
        old.close();
        DbBackup.restore(c, repo, new Prefs(c), Files.readAllBytes(f.toPath()));
        assertEquals("Old task", repo.tasks().get(0).title);
        assertTrue(notes.all().isEmpty());
        assertEquals("pen", shown(notes.add(0, Notes.parse("pen"))));
    }

    @Test
    public void aThousandThingsAreReadAtOnce() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 1000; i++) b.append("Thing ").append(i).append('\n');
        long id = list("Long", b.toString());
        assertEquals(1000, notes.get(id).items.size());
        assertEquals("Thing 999", notes.get(id).items.get(999).title);
    }

    @Test
    public void coloursFoldersPricesAndReminders() throws Exception {
        long id = list("Shopping", "milk"), other = list("Office", "xerox");
        notes.folder(id, " Home  things ");
        notes.folder(other, "home things");
        assertEquals("one folder, however it is written", "[Home things]", notes.folders().toString());
        notes.color(id, 0xFF123456);
        notes.prices(id, true);
        notes.price(item(id, "milk"), 2, 30.5);
        notes.remind(id, 5000);
        notes.remind(item(id, "milk"), 7000);
        Model.NoteItem i = new Model.NoteItem();
        i.title = "2 x Pen 10";
        Notes.readPrice(i);
        assertEquals("Pen 2.0 10.0", i.title + " " + i.qty + " " + i.price);
        i = new Model.NoteItem();
        i.title = "Tea ₹1,5";
        Notes.readPrice(i);
        assertEquals("Tea 1.0 1.5", i.title + " " + i.qty + " " + i.price);
        i.title = "Bread";
        Notes.readPrice(i);
        assertEquals("Bread", i.title);
        assertEquals(61, Notes.total(notes.get(id))[0], 0.001);
        assertTrue(Notes.text(notes.get(id)), Notes.text(notes.get(id)).endsWith("☐ 2 x milk 30.5"));

        Prefs prefs = new Prefs(c);
        ByteArrayOutputStream json = new ByteArrayOutputStream();
        Backup.write(repo, prefs, json);
        Model.Note before = notes.get(id);
        repo.deleteEverything();
        Backup.restore(repo, prefs, new ByteArrayInputStream(json.toByteArray()));
        for (int round = 0; round < 2; round++) {
            Model.Note n = notes.get(id);
            assertEquals("Home things", n.folder);
            assertEquals(0xFF123456, n.color);
            assertTrue(n.prices);
            assertEquals(5000, n.remindAt);
            assertEquals(7000, n.items.get(0).remindAt);
            assertEquals(30.5, n.items.get(0).price, 0);
            // and the same from Undo
            notes.color(id, 0);
            notes.clearDone(id);
            notes.restore(before);
        }
    }

    @Test
    public void theTrashKeepsThemForAWhile() {
        long id = list("Shopping", "milk"), old = list("Old", "x");
        notes.delete(id);
        notes.delete(old);
        assertTrue(notes.all().isEmpty());
        assertEquals(2, notes.trash().size());
        assertNull("not to be changed from there", notes.get(id));
        repo.db().execSQL("UPDATE notes SET deleted=? WHERE id=?", new Object[]{System.currentTimeMillis() - 31 * 86_400_000L, old});
        repo.notesChanged();
        repo.purgeOldTrash(30);
        assertEquals(1, notes.trash().size());
        notes.bringBack(id);
        assertEquals("milk", shown(id));
        notes.delete(id);
        repo.emptyTrash();
        assertTrue(repo.isEmpty());
    }

    /** An update from 1.5: tasks, notes and files as they were, and the new columns there. */
    @Test
    public void aDatabaseOfVersion4IsUpgraded() throws Exception {
        File f = new File(c.getCacheDir(), "v4.db");
        SQLiteDatabase old = SQLiteDatabase.openOrCreateDatabase(f, null);
        SQLiteDatabase now = repo.db();
        // the tables as they were: today's without what version 5 added
        String added = "goal_id|alarm|nag|reminders|fields|note_id|color|deleted|remind_at|prices|folder|qty|price";
        try (android.database.Cursor t = now.rawQuery("SELECT name, sql FROM sqlite_master WHERE type='table' AND name NOT IN"
                + " ('goals','habits','habit_log','custom_fields','rules','sqlite_sequence','android_metadata')", null)) {
            while (t.moveToNext()) {
                String sql = t.getString(1);
                boolean later = !sql.contains("statuses(") && !sql.contains("projects(");
                if (later) sql = sql.replaceAll(", (" + added.replace("|deleted", t.getString(0).equals("tasks") ? "" : "|deleted")
                        .replace("|color", t.getString(0).equals("tags") ? "" : "|color")
                        .replace("|remind_at", t.getString(0).equals("tasks") ? "" : "|remind_at") + ") (INTEGER|TEXT|REAL) NOT NULL DEFAULT ('')?[0-9]*", "");
                old.execSQL(sql);
            }
        }
        old.execSQL("INSERT INTO statuses SELECT 1, 'To do', 0, 0, 0");
        old.execSQL("INSERT INTO tasks(id, title, status_id, created, updated) VALUES(5, 'Old task', 1, 1, 1)");
        old.execSQL("INSERT INTO notes(id, title, kind, created, updated) VALUES(3, 'Shopping', 0, 1, 1)");
        old.execSQL("INSERT INTO note_items(note_id, title) VALUES(3, 'milk')");
        try (android.database.Cursor x = old.rawQuery("SELECT * FROM tasks", null)) {
            assertEquals("no new column yet", -1, x.getColumnIndex("goal_id"));
        }
        old.setVersion(4);
        old.close();
        DbBackup.restore(c, repo, new Prefs(c), Files.readAllBytes(f.toPath()));
        assertEquals("Old task", repo.tasks().get(0).title);
        assertTrue(repo.tasks().get(0).reminders.isEmpty());
        assertEquals("milk", shown(3));
        assertEquals(1, item(3, "milk").qty, 0);
        notes.folder(3, "Home");
        assertEquals("Home", notes.get(3).folder);
    }
}
