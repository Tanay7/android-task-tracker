package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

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

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Csv;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Notes;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/** Thoughts: written down on the Notes page, on Today and over other apps, and what becomes of them. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xhdpi")
public class ThoughtsTest {

    private Context c;
    private Repo repo;
    private Notes notes;
    private ActivityController<MainActivity> ctl;

    @Before
    public void setUp() {
        Repo.reset();
        ShadowDialog.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        notes = repo.notes();
        new Prefs(c).raw().edit().clear().commit();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    private MainActivity open(int tab, String go) {
        ctl = Robolectric.buildActivity(MainActivity.class, new Intent(c, MainActivity.class).putExtra(MainActivity.EXTRA_TAB, tab)
                .putExtra(MainActivity.EXTRA_GO, go)).setup();
        idle();
        return ctl.get();
    }

    private MainActivity open() {
        return open(Prefs.TAB_NOTES, "thoughts");
    }

    private static View root(Activity a) {
        return a.getWindow().getDecorView();
    }

    private static <V extends View> List<V> all(View v, Class<V> type, List<V> out) {
        if (type.isInstance(v) && v.isShown()) out.add(type.cast(v));
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), type, out);
        return out;
    }

    private static EditText field(View v) {
        return all(v, EditText.class, new ArrayList<>()).get(0);
    }

    private void tap(View root, String text) {
        View t = NotesPageTest.find(root, text);
        assertNotNull("no \"" + text + "\"", t);
        while (!t.hasOnClickListeners()) t = (View) t.getParent();
        t.performClick();
        idle();
    }

    private void tap(View root, int text) {
        tap(root, c.getString(text));
    }

    private static View dialog() {
        return ShadowDialog.getLatestDialog().getWindow().getDecorView();
    }

    private static void button(int which) {
        ((AlertDialog) ShadowDialog.getLatestDialog()).getButton(which).performClick();
        idle();
    }

    /** Written on another day. */
    private long at(LocalDate day, int minute, String text) {
        Model.Note n = notes.get(notes.think(text));
        n.created = Repo.millis(day, minute);
        notes.restore(n);
        return n.id;
    }

    private String bodies() {
        StringBuilder b = new StringBuilder();
        for (Model.Note n : notes.thoughts()) b.append(n.body).append('|');
        return b.toString();
    }

    @Test
    public void writeOneAndItShowsWithItsTime() {
        MainActivity a = open();
        assertNotNull(NotesPageTest.find(root(a), c.getString(R.string.no_thoughts)));
        EditText f = field(root(a));
        assertNull("nothing to save yet", NotesPageTest.find(root(a), c.getString(R.string.save)));
        f.requestFocus();
        f.setText("  Why is the sky blue?\nAsk Sam  ");
        tap(root(a), R.string.save);
        assertEquals("Why is the sky blue?\nAsk Sam|", bodies());
        assertEquals("", f.getText().toString());
        assertEquals("", a.prefs.thoughtDraft());
        assertNotNull(NotesPageTest.find(root(a), "Why is the sky blue?\nAsk Sam"));
        assertNotNull(NotesPageTest.find(root(a), Thoughts.time(c, notes.thoughts().get(0))));
        assertNotNull(NotesPageTest.find(root(a), Ui.day(c, LocalDate.now().toEpochDay())));
        // they are no notes: not among the lists, and no checklist for quick notes
        assertTrue(notes.all().isEmpty());
        assertNull(notes.quick());
    }

    @Test
    public void whatIsTypedStaysTyped() {
        MainActivity a = open();
        EditText f = field(root(a));
        f.requestFocus();
        f.setText("half a thou");
        ctl.recreate();
        idle();
        assertEquals("half a thou", field(root(ctl.get())).getText().toString());
        assertTrue(notes.thoughts().isEmpty());
        // the same draft on Today
        ctl.get().show(Prefs.TAB_TODAY);
        repo.addSamples();
        idle();
        tap(root(ctl.get()), "half a thou");
        EditText d = field(dialog());
        assertEquals("half a thou", d.getText().toString());
        d.setText("half a thought");
        ShadowDialog.getLatestDialog().cancel();
        idle();
        ctl.get().show(Prefs.TAB_NOTES);
        idle();
        assertEquals("tapped away, it waits", "half a thought", field(root(ctl.get())).getText().toString());
    }

    @Test
    public void todayHasAPlaceToWrite() {
        repo.addSamples();
        notes.purge(new ArrayList<>(notes.thoughts()));
        at(LocalDate.now().minusDays(1), 600, "yesterday's");
        MainActivity a = open(Prefs.TAB_TODAY, null);
        assertNull(NotesPageTest.find(root(a), "yesterday's"));
        tap(root(a), R.string.thought_hint);
        field(dialog()).setText("Paint the door green");
        button(AlertDialog.BUTTON_POSITIVE);
        assertEquals("Paint the door green|yesterday's|", bodies());
        assertNotNull(NotesPageTest.find(root(a), "Paint the door green"));
        assertNotNull("ready for the next one", NotesPageTest.find(root(a), c.getString(R.string.thought_hint)));
        a.prefs.thoughtsToday(false);
        a.refreshNow();
        assertNull(NotesPageTest.find(root(a), "Paint the door green"));
    }

    @Test
    public void overAnotherApp() {
        ActivityController<AddItemActivity> q = Robolectric.buildActivity(AddItemActivity.class,
                new Intent(c, AddItemActivity.class).putExtra(AddItemActivity.EXTRA_THOUGHT, true)).setup();
        idle();
        field(dialog()).setText("From the tile");
        button(AlertDialog.BUTTON_POSITIVE);
        assertEquals("From the tile|", bodies());
        assertEquals(c.getString(R.string.thought_saved), ShadowToast.getTextOfLatestToast());
        assertTrue(q.get().isFinishing());
        // Cancel writes nothing and drops the text
        q = Robolectric.buildActivity(AddItemActivity.class, new Intent(c, AddItemActivity.class).putExtra(AddItemActivity.EXTRA_THOUGHT, true)).setup();
        idle();
        field(dialog()).setText("no");
        button(AlertDialog.BUTTON_NEGATIVE);
        assertEquals("From the tile|", bodies());
        assertEquals("", new Prefs(c).thoughtDraft());
    }

    @Test
    public void starsTagsAndSearch() {
        LocalDate today = LocalDate.now();
        long one = at(today, 540, "A lamp made of jars #idea #home");
        at(today, 600, "Call it Lampjar? #Idea");
        at(today.minusDays(1), 700, "Page#2 of a&b has no tag, item #1 neither");
        for (int i = 0; i < 4; i++) at(today.minusDays(2 + i), 700, "plain " + i);
        assertEquals(Arrays.asList("idea", "home"), notes.thoughtTags());
        notes.pin(one, true);
        assertEquals("a star doesn't change the order", "Call it Lampjar? #Idea", notes.thoughts().get(0).body);
        MainActivity a = open();
        tap(root(a), "#idea");
        assertNotNull(NotesPageTest.find(root(a), "Call it Lampjar? #Idea"));
        assertNull(NotesPageTest.find(root(a), "plain 0"));
        tap(root(a), "★ 1");
        assertNull(NotesPageTest.find(root(a), "Call it Lampjar? #Idea"));
        assertNotNull(NotesPageTest.find(root(a), "A lamp made of jars #idea #home"));
        tap(root(a), c.getString(R.string.all_n, 7));
        EditText search = all(root(a), EditText.class, new ArrayList<>()).get(1);
        search.setText("LAMPJAR");
        idle();
        assertNotNull(NotesPageTest.find(root(a), "Call it Lampjar? #Idea"));
        assertNull(NotesPageTest.find(root(a), "A lamp made of jars #idea #home"));
        search.setText("zebra");
        idle();
        assertNotNull(NotesPageTest.find(root(a), c.getString(R.string.no_thoughts_found)));
        // the last one with a star loses it: the filter goes with it
        search.setText("");
        tap(root(a), "★ 1");
        notes.pin(one, false);
        idle();
        assertNotNull(NotesPageTest.find(root(a), "plain 0"));
    }

    @Test
    public void lookingBack() {
        LocalDate today = LocalDate.now();
        assertNull(notes.lookBack(today));
        at(today.minusDays(3), 600, "three days");
        assertNull(notes.lookBack(today));
        at(today.minusWeeks(1), 600, "a week");
        assertEquals("a week", notes.lookBack(today).body);
        at(today.minusYears(2), 600, "two years");
        long starred = at(today.minusYears(2), 500, "two years, the better one");
        notes.pin(starred, true);
        assertEquals("two years, the better one", notes.lookBack(today).body);
        MainActivity a = open();
        assertNotNull(NotesPageTest.find(root(a), c.getString(R.string.looking_back, Ui.day(c, today.minusYears(2).toEpochDay()))));
    }

    @Test
    public void whatBecomesOfOne() {
        long id = notes.think("Buy a stand tomorrow\nthe one Sam has");
        MainActivity a = open();
        String text = "Buy a stand tomorrow\nthe one Sam has";
        // changed, and starred with one tap: both are kept
        tap(root(a), text);
        field(dialog()).setText("Buy a stand tomorrow\nthe wooden one");
        tap(dialog(), R.string.add_star);
        text = "Buy a stand tomorrow\nthe wooden one";
        assertEquals(text, notes.get(id).body);
        assertTrue(notes.get(id).pinned);

        tap(root(a), text);
        tap(dialog(), R.string.make_task);
        assertEquals("Buy a stand tomorrow", field(dialog()).getText().toString());
        button(AlertDialog.BUTTON_POSITIVE);
        assertEquals(1, repo.tasks().size());
        Model.Task t = repo.tasks().get(0);
        assertEquals("Buy a stand", t.title);
        assertEquals("the wooden one", t.notes);
        assertEquals(LocalDate.now().plusDays(1).toEpochDay(), t.due);
        assertEquals("the thought stays", text + "|", bodies());
        ShadowDialog.getLatestDialog().dismiss();

        tap(root(a), text);
        tap(dialog(), R.string.put_on_list);
        assertEquals(2, notes.quick().items.size());
        assertEquals(c.getString(R.string.quick_list), notes.quick().title);
        tap(root(a), R.string.undo);
        assertNull(notes.quick());

        tap(root(a), text);
        tap(dialog(), R.string.to_note);
        assertEquals("", bodies());
        assertEquals(Notes.KIND_TEXT, notes.all().get(0).kind);
        assertFalse("a star is no pin", notes.all().get(0).pinned);
        tap(root(a), R.string.undo);
        assertEquals(text + "|", bodies());
        assertTrue(notes.get(id).pinned);

        tap(root(a), text);
        tap(dialog(), R.string.delete);
        assertEquals("", bodies());
        assertEquals(1, notes.trash().size());
        tap(root(a), R.string.undo);
        assertEquals(text + "|", bodies());
    }

    @Test
    public void severalLists() {
        long a1 = notes.create(Notes.KIND_LIST, "Shop", ""), a2 = notes.create(Notes.KIND_LIST, "Home", "");
        notes.prices(a1, true);
        notes.think("2 x Lamp 30");
        MainActivity a = open();
        tap(root(a), "2 x Lamp 30");
        tap(dialog(), R.string.put_on_list);
        tap(dialog(), "Shop");
        assertEquals("Lamp", notes.get(a1).items.get(0).title);
        assertEquals(30, notes.get(a1).items.get(0).price, 0);
        assertTrue(notes.get(a2).items.isEmpty());
        tap(root(a), R.string.undo);
        assertTrue(notes.get(a1).items.isEmpty());
    }

    @Test
    public void foundEverywhere() throws Exception {
        notes.think("Penguins can't fly #facts");
        at(LocalDate.now().minusDays(20), 60, "An old one, about \"birds\"");
        SearchActivity s = Robolectric.buildActivity(SearchActivity.class).setup().get();
        field(root(s)).setText("penguins");
        idle();
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
        tap(root(s), "Penguins can't fly #facts");
        assertEquals("Penguins can't fly #facts", field(dialog()).getText().toString());
        ShadowDialog.getLatestDialog().dismiss();

        ReviewActivity r = Robolectric.buildActivity(ReviewActivity.class, new Intent()).setup().get();
        idle();
        assertTrue("this week's or last week's", NotesPageTest.find(root(r), c.getString(R.string.thoughts_n, 1)) != null
                || !Ui.today().with(java.time.temporal.TemporalAdjusters.previousOrSame(Ui.weekStart(c))).isBefore(ReviewActivity.reviewed(c)));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Csv.thoughts(notes.thoughts(), out, c.getResources().getStringArray(R.array.csv_thoughts));
        String csv = out.toString(StandardCharsets.UTF_8.name());
        assertTrue(csv, csv.contains("Thought") && csv.contains("Penguins can't fly") && csv.contains("\"An old one, about \"\"birds\"\"\""));
        int pages = Report.thoughts(c, notes.thoughts()).draw(new Paper.Pages() {
            @Override
            public android.graphics.Canvas start(int number) {
                return null;
            }

            @Override
            public void end(int number) {}
        }, 595, 842);
        assertEquals(1, pages);
    }

    @Test
    public void inABackupAndFromTheTrash() throws Exception {
        long id = at(LocalDate.now().minusDays(400), 77, "Keep me #safe");
        notes.pin(id, true);
        long when = notes.get(id).created;
        notes.delete(notes.think("in the trash"));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        io.github.tanay7.tasks.data.Backup.write(repo, out);
        notes.purge(new ArrayList<>(notes.thoughts()));
        notes.purge(new ArrayList<>(notes.trash()));
        assertEquals("", bodies());
        io.github.tanay7.tasks.data.Backup.restore(repo, new java.io.ByteArrayInputStream(out.toByteArray()));
        notes.bringBack(notes.trash().get(0).id);
        assertEquals("in the trash|Keep me #safe|", bodies());
        assertEquals(when, notes.get(id).created);
        assertTrue(notes.get(id).pinned);
    }

    @Test
    public void manyAreShownInSteps() {
        for (int i = 0; i < 130; i++) notes.think("Number " + i);
        MainActivity a = open();
        assertNotNull(NotesPageTest.find(root(a), "Number 129"));
        assertNull(NotesPageTest.find(root(a), "Number 5"));
        tap(root(a), c.getString(R.string.older_thoughts, 30));
        assertNotNull(NotesPageTest.find(root(a), "Number 5"));
    }

    // ---------------------------------------------------------------- pictures

    private void samples() {
        LocalDate d = LocalDate.now();
        repo.addSamples();
        notes.purge(new ArrayList<>(notes.thoughts()));
        at(d, 8 * 60 + 12, "What if the balcony had a herb garden? Basil, mint, coriander. #home #idea");
        notes.pin(at(d, 11 * 60 + 40, "The best meetings are the ones that end early."), true);
        notes.remind(at(d, 13 * 60 + 5, "Ask Riya which app she uses for train tickets"), System.currentTimeMillis() + 86_400_000L);
        at(d.minusDays(1), 22 * 60 + 31, "Dreamt about flying over the old school again. Everyone was there, even Mr. Das with his umbrella.");
        at(d.minusDays(1), 7 * 60 + 50, "Podcast idea: people explain their job to a child #idea #podcast");
        at(d.minusDays(4), 18 * 60, "Learn to make proper filter coffee #home");
        notes.pin(at(d.minusYears(1), 600, "This time next year I want to be running five kilometres without stopping."), true);
    }

    @Test
    public void pictures() throws Exception {
        if (System.getenv("SCREENSHOTS") == null) return;
        samples();
        MainActivity a = open();
        ScreensTest.shot(a, "thoughts");
        a.show(Prefs.TAB_TODAY);
        idle();
        a.currentPage().scroll.scrollTo(0, Ui.dp(a, 420));
        idle();
        ScreensTest.shot(a, "thoughts-today");
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-xhdpi")
    public void picturesOnATablet() throws Exception {
        samples();
        MainActivity a = open();
        assertNotNull(NotesPageTest.find(root(a), "The best meetings are the ones that end early."));
        if (System.getenv("SCREENSHOTS") != null) ScreensTest.shot(a, "thoughts-tablet");
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp-port-hdpi")
    public void picturesOnASmallPhone() throws Exception {
        samples();
        MainActivity a = open();
        if (System.getenv("SCREENSHOTS") != null) ScreensTest.shot(a, "thoughts-small");
    }
}
