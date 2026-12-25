package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowToast;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Notes;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/** The Notes page, the note editor and "Save to Notes", as they are tapped and typed in. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xhdpi")
public class NotesPageTest {

    private Context c;
    private Repo repo;
    private ActivityController<MainActivity> ctl;

    @Before
    public void setUp() {
        Repo.reset();
        ShadowDialog.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        new Prefs(c).raw().edit().clear().commit();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    private MainActivity open() {
        ctl = Robolectric.buildActivity(MainActivity.class, new Intent(c, MainActivity.class)
                .putExtra(MainActivity.EXTRA_TAB, Prefs.TAB_NOTES)).setup();
        idle();
        return ctl.get();
    }

    private static View root(MainActivity a) {
        return a.getWindow().getDecorView();
    }

    private static <T extends View> List<T> all(View v, Class<T> type, List<T> out) {
        if (type.isInstance(v) && v.isShown()) out.add(type.cast(v));
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), type, out);
        return out;
    }

    private static List<EditText> fields(View v) {
        return all(v, EditText.class, new ArrayList<>());
    }

    private static TextView find(View v, String text) {
        for (TextView t : all(v, TextView.class, new ArrayList<>())) {
            if (!(t instanceof EditText) && t.getText().toString().equals(text)) return t;
        }
        return null;
    }

    private void tap(View root, String text) {
        View t = find(root, text);
        assertNotNull("no \"" + text + "\"", t);
        while (!t.hasOnClickListeners()) t = (View) t.getParent();
        t.performClick();
        idle();
    }

    private void tap(View root, int text) {
        tap(root, c.getString(text));
    }

    private static View described(View v, String text) {
        for (View x : all(v, View.class, new ArrayList<>())) if (text.contentEquals(String.valueOf(x.getContentDescription()))) return x;
        throw new AssertionError("no " + text);
    }

    private static View dialog() {
        return ShadowDialog.getLatestDialog().getWindow().getDecorView();
    }

    private static void ok() {
        ((AlertDialog) ShadowDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
    }

    private static void write(EditText f, String text) {
        f.requestFocus();
        f.setText(text);
        f.onEditorAction(EditorInfo.IME_ACTION_DONE);
        idle();
    }

    private String titles(int note) {
        StringBuilder b = new StringBuilder();
        for (Model.NoteItem i : repo.notes().all().get(note).items) b.append(i.done() ? "x" : "").append(i.title).append('/');
        return b.toString();
    }

    @Test
    public void writeThingsDownOneAfterTheOther() {
        MainActivity a = open();
        EditText f = fields(root(a)).get(0);
        assertEquals(c.getString(R.string.first_item_hint), f.getHint().toString());
        write(f, "Buy a pen from Amazon");
        write(f, "Take a xerox");
        assertSame("the same field, so the keyboard stays", f, fields(root(a)).get(0));
        assertTrue(f.hasFocus());
        assertEquals("", f.getText().toString());
        assertEquals("Buy a pen from Amazon/Take a xerox/", titles(0));
        write(f, "- milk\n- bread");
        assertEquals("Buy a pen from Amazon/Take a xerox/milk/bread/", titles(0));

        ((CheckBox) described(root(a), "Take a xerox")).performClick();
        idle();
        assertEquals("Buy a pen from Amazon/milk/bread/xTake a xerox/", titles(0));
        assertNotNull(find(root(a), c.getString(R.string.n_of_n, 1, 4)));
        ScreensTest.shot(a, "phone-notes-typed");
        tap(root(a), R.string.clear);
        assertEquals("Buy a pen from Amazon/milk/bread/", titles(0));
        tap(root(a), R.string.undo);
        assertEquals("Buy a pen from Amazon/milk/bread/xTake a xerox/", titles(0));
    }

    @Test
    public void whatIsTypedSurvivesTurningThePhoneAndLeaving() {
        MainActivity a = open();
        fields(root(a)).get(0).setText("half a thou");
        ctl.recreate();
        idle();
        assertEquals("half a thou", fields(root(ctl.get())).get(0).getText().toString());
        ctl.pause().stop().destroy();
        // another start of the app
        a = open();
        assertEquals("half a thou", fields(root(a)).get(0).getText().toString());
        assertTrue("not added by itself", repo.notes().all().isEmpty());
        write(fields(root(a)).get(0), "half a thought");
        ctl.pause().stop().destroy();
        assertEquals("", fields(root(open())).get(0).getText().toString());
    }

    @Test
    public void aLineBecomesATask() {
        repo.notes().add(0, Notes.parse("Pay the rent tomorrow\nmilk"));
        MainActivity a = open();
        tap(root(a), "Pay the rent tomorrow");
        tap(dialog(), R.string.make_task);
        assertEquals("only when the task is added", 2, repo.notes().all().get(0).items.size());
        ok();
        assertEquals("milk/", titles(0));
        assertEquals("Pay the rent", repo.tasks().get(0).title);
        assertEquals(java.time.LocalDate.now().plusDays(1).toEpochDay(), repo.tasks().get(0).due);
    }

    @Test
    public void editMoveDeleteAndOpenTheLink() {
        long shopping = repo.notes().create(Notes.KIND_LIST, "Shopping", "");
        repo.notes().add(0, Notes.parse("pen https://www.amazon.in/dp/B00."));
        long quick = repo.notes().quick().id;
        assertEquals(shopping, quick);
        repo.notes().create(Notes.KIND_LIST, "Office", "");
        MainActivity a = open();
        tap(root(a), "pen https://www.amazon.in/dp/B00.");
        ScreensTest.shot(dialog(), "phone-note-item");
        tap(dialog(), "Open amazon.in");
        assertEquals("https://www.amazon.in/dp/B00", shadowOf(a).getNextStartedActivity().getDataString());
        fields(dialog()).get(0).setText("Blue pen");
        ok();
        assertEquals("Blue pen", repo.notes().get(shopping).items.get(0).title);
        tap(root(a), "Blue pen");
        tap(dialog(), R.string.to_other_list);
        tap(dialog(), "Office");
        assertTrue(repo.notes().get(shopping).items.isEmpty());
        assertEquals("Blue pen/", titles(0));
        tap(root(a), "Blue pen");
        tap(dialog(), R.string.delete);
        assertEquals("", titles(0));
        tap(root(a), R.string.undo);
        assertEquals("Blue pen/", titles(0));
    }

    @Test
    public void aNewChecklistIsReadyToTypeIn() {
        MainActivity a = open();
        described(root(a), c.getString(R.string.new_note_or_list)).performClick();
        idle();
        tap(dialog(), R.string.checklist);
        fields(dialog()).get(0).setText("Shopping");
        ok();
        assertEquals("Shopping", repo.notes().all().get(0).title);
        View focus = root(a).findFocus();
        assertTrue(focus instanceof EditText);
        write((EditText) focus, "milk");
        assertEquals("milk/", titles(0));
    }

    @Test
    public void aPlainNoteSavesItself() {
        ActivityController<NoteActivity> n = Robolectric.buildActivity(NoteActivity.class, new Intent(c, NoteActivity.class)).setup();
        idle();
        List<EditText> f = fields(n.get().getWindow().getDecorView());
        f.get(0).setText("Wifi");
        f.get(1).setText("Ask Sam, see https://example.com/help");
        ScreensTest.shot(n.get(), "phone-note");
        n.recreate();
        idle();
        assertEquals("Ask Sam, see https://example.com/help", fields(n.get().getWindow().getDecorView()).get(1).getText().toString());
        assertNotNull(find(n.get().getWindow().getDecorView(), "Open example.com"));
        n.pause().stop().destroy();
        assertEquals("once, also after turning the phone", 1, repo.notes().all().size());
        assertEquals("Wifi", repo.notes().all().get(0).title);

        // opened and closed without a word: nothing is made
        Robolectric.buildActivity(NoteActivity.class, new Intent(c, NoteActivity.class)).setup().pause().stop().destroy();
        assertEquals(1, repo.notes().all().size());

        MainActivity a = open();
        assertNotNull("the quick list is offered next to it", find(root(a), c.getString(R.string.quick_list)));
        described(root(a), c.getString(R.string.more_options)).performClick();
        idle();
        tap(dialog(), R.string.to_checklist);
        assertEquals(Notes.KIND_LIST, repo.notes().all().get(0).kind);
        described(root(a), c.getString(R.string.more_options)).performClick();
        idle();
        tap(dialog(), R.string.delete);
        assertTrue(repo.notes().all().isEmpty());
        assertEquals("Wifi", repo.notes().trash().get(0).title);
        tap(root(a), R.string.undo);
        assertEquals("Wifi", repo.notes().all().get(0).title);
    }

    @Test
    public void searchShowsWithManyNotes() {
        for (int i = 0; i < NotesPage.SEARCH_FROM; i++) repo.notes().create(Notes.KIND_TEXT, "Note " + i, "text " + i);
        repo.notes().add(0, Notes.parse("needle"));
        MainActivity a = open();
        EditText search = fields(root(a)).get(0);
        assertEquals(c.getString(R.string.search_notes), search.getHint().toString());
        search.setText("NEEDLE");
        idle();
        assertNotNull(find(root(a), "needle"));
        assertNull(find(root(a), "Note 1"));
        search.setText("nothing like it");
        idle();
        assertNotNull(find(root(a), c.getString(R.string.no_notes_found)));
        search.setText("");
        idle();
        assertNotNull(find(root(a), "Note 1"));
    }

    @Test
    public void saveToNotesFromAnotherApp() {
        SaveNoteActivity s = Robolectric.buildActivity(SaveNoteActivity.class, new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "Pilot pen").putExtra(Intent.EXTRA_TEXT, "https://amzn.in/d/1")).create().get();
        assertTrue(s.isFinishing());
        assertEquals("Pilot pen https://amzn.in/d/1/", titles(0));
        assertEquals(c.getString(R.string.saved_to_notes), ShadowToast.getTextOfLatestToast());
        Robolectric.buildActivity(SaveNoteActivity.class, new Intent(Intent.ACTION_PROCESS_TEXT)
                .putExtra(Intent.EXTRA_PROCESS_TEXT, "take a xerox")).create();
        assertEquals("Pilot pen https://amzn.in/d/1/take a xerox/", titles(0));
        Robolectric.buildActivity(SaveNoteActivity.class, new Intent(Intent.ACTION_SEND)).create();
        assertEquals(c.getString(R.string.nothing_to_save), ShadowToast.getTextOfLatestToast());
        assertFalse(repo.isEmpty());
    }

    @Test
    public void pricesFoldersAndReminders() {
        long id = repo.notes().create(Notes.KIND_LIST, "Shopping", "");
        repo.notes().create(Notes.KIND_TEXT, "Ideas", "text");
        new Prefs(c).currency("₹");
        MainActivity a = open();
        repo.notes().prices(id, true);
        idle();
        EditText f = null;
        for (EditText e : fields(root(a))) if (c.getString(R.string.add_priced_hint).contentEquals(String.valueOf(e.getHint()))) f = e;
        write(f, "3 x Pen 10");
        write(f, "Milk 60.5");
        assertNotNull(find(root(a), "Total ₹90.50"));
        assertNotNull(find(root(a), "Pen\n3 × ₹10"));
        repo.notes().tick(repo.notes().get(id).items.get(0), true);
        idle();
        assertNotNull(find(root(a), "Left ₹60.50 · Total ₹90.50"));
        // the item's dialog changes quantity and price
        tap(root(a), "Milk");
        assertEquals("60.5", fields(dialog()).get(2).getText().toString());
        fields(dialog()).get(1).setText("2");
        fields(dialog()).get(2).setText("30");
        ok();
        assertEquals(60, repo.notes().get(id).items.get(0).cost(), 0.001);
        // a reminder for one thing
        tap(root(a), "Milk\n2 × ₹30");
        tap(dialog(), R.string.remind_me);
        tap(dialog(), R.string.tomorrow_morning);
        assertTrue(repo.notes().get(id).items.get(0).remindAt > System.currentTimeMillis());
        // folders: chips show once there is one
        repo.notes().folder(id, "Home");
        repo.notes().color(id, Ui.PALETTE[8]);
        idle();
        ScreensTest.shot(a, "phone-notes-prices");
        tap(root(a), "Home");
        assertNull(find(root(a), "Ideas"));
        tap(root(a), R.string.all_notes);
        assertNotNull(find(root(a), "Ideas"));
    }

    @Test
    public void aNoteWithNothingInItGoesAgain() {
        ActivityController<NoteActivity> n = Robolectric.buildActivity(NoteActivity.class, new Intent(c, NoteActivity.class)
                .putExtra(NoteActivity.EXTRA_FOLDER, "Work")).setup();
        idle();
        View root = n.get().getWindow().getDecorView();
        tap(root, "🔔 " + c.getString(R.string.remind_me));
        tap(dialog(), R.string.tomorrow_morning);
        assertEquals(1, repo.notes().all().size());
        assertEquals("Work", repo.notes().all().get(0).folder);
        n.recreate();
        n.get().finish();
        n.pause().stop().destroy();
        assertTrue(repo.notes().all().isEmpty());
    }

    @Test
    public void theTrashBringsNotesBack() {
        long id = repo.notes().add(0, Notes.parse("pen"));
        repo.notes().delete(id);
        ManageActivity m = Robolectric.buildActivity(ManageActivity.class, new Intent(c, ManageActivity.class)
                .putExtra(ManageActivity.EXTRA_MODE, ManageActivity.TRASH)).setup().get();
        idle();
        assertNotNull(find(m.getWindow().getDecorView(), "Quick list"));
        described(m.getWindow().getDecorView(), c.getString(R.string.restore)).performClick();
        idle();
        assertEquals("pen/", titles(0));
        assertNotNull(find(m.getWindow().getDecorView(), c.getString(R.string.trash_empty)));
    }

    @Test
    public void addFromTheWidget() {
        long id = repo.notes().create(Notes.KIND_LIST, "Shopping", "");
        AddItemActivity a = Robolectric.buildActivity(AddItemActivity.class, new Intent(c, AddItemActivity.class)
                .putExtra(AddItemActivity.EXTRA_LIST, id)).setup().get();
        idle();
        fields(dialog()).get(0).setText("milk\nbread");
        ok();
        assertEquals("milk/bread/", titles(0));
        assertTrue(a.isFinishing());
    }
}
