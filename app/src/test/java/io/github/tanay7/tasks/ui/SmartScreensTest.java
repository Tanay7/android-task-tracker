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

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

import java.util.concurrent.TimeUnit;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Notes;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.data.Rules;

/** Suggestions in quick add, rules, own fields, the weekly review and the search over everything. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
public class SmartScreensTest {

    private Context c;
    private Repo repo;
    private long today;

    @Before
    public void setUp() {
        Repo.reset();
        ShadowDialog.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        new Prefs(c).raw().edit().clear().putBoolean("seen_welcome", true).commit();
        today = Ui.today().toEpochDay();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS);
    }

    private static View see(View root, String text) {
        View exact = NotesPageTest.find(root, text);
        return exact != null ? exact : part(root, text);
    }

    /** The first text with it in. */
    private static View part(View v, String text) {
        if (v instanceof android.widget.TextView && !(v instanceof EditText) && v.isShown()
                && ((android.widget.TextView) v).getText().toString().contains(text)) return v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                View f = part(((ViewGroup) v).getChildAt(i), text);
                if (f != null) return f;
            }
        }
        return null;
    }

    private static void tap(View root, String text) {
        View t = see(root, text);
        assertNotNull("no \"" + text + "\"", t);
        while (!t.hasOnClickListeners()) t = (View) t.getParent();
        t.performClick();
        idle();
    }

    private static AlertDialog dialog() {
        idle();
        return (AlertDialog) ShadowDialog.getLatestDialog();
    }

    private static View top() {
        return dialog().getWindow().getDecorView();
    }

    private static EditText field(View v) {
        if (v instanceof EditText) return (EditText) v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                EditText f = field(((ViewGroup) v).getChildAt(i));
                if (f != null) return f;
            }
        }
        return null;
    }

    private static View root(Activity a) {
        return a.getWindow().getDecorView();
    }

    private Model.Task task(String title, long due) {
        Model.Task t = new Model.Task();
        t.title = title;
        t.due = due;
        repo.save(t, null);
        return repo.task(t.id);
    }

    @Test
    public void quickAddOffersWhatWasThereBefore() {
        Model.Task old = task("Pay the electricity bill", today + 3);
        old.priority = Model.P_HIGH;
        old.tagIds.add(repo.tagId("home", 0xFF16A34A));
        repo.save(old, null);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        QuickAdd.show(a, repo, null);
        AlertDialog d = dialog();
        field(top()).setText("Call the plumber");
        idle();
        assertNull(see(top(), "As before"));
        field(top()).setText("Pay electricity bill");
        idle();
        ScreensTest.shot(top(), "phone-suggest");
        tap(top(), "As before");
        assertNull(see(top(), "As before"));
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals(2, repo.tasks().size());
        Model.Task t = null;
        for (Model.Task x : repo.tasks()) if (x.id != old.id) t = x;
        assertEquals("Pay electricity bill", t.title);
        assertEquals(today + 3, t.due);
        assertEquals(Model.P_HIGH, t.priority);
        assertEquals(old.tagIds, t.tagIds);

        // what is typed wins, and it can be switched off
        QuickAdd.show(a, repo, null);
        field(top()).setText("Pay electricity bill !low tomorrow #home");
        idle();
        View like = see(top(), "As before");
        assertTrue(like == null || !((android.widget.TextView) like).getText().toString().contains("High"));
        a.prefs.suggest(false);
        field(top()).setText("Pay electricity bill");
        idle();
        assertNull(see(top(), "As before"));
    }

    @Test
    public void rulesAreMadeAndSaidInWords() {
        repo.tagId("urgent", 0xFFDC2626);
        ManageActivity a = Robolectric.buildActivity(ManageActivity.class, new Intent().putExtra(ManageActivity.EXTRA_MODE, ManageActivity.RULES)).setup().get();
        idle();
        tap(root(a), c.getString(R.string.new_rule));
        AlertDialog form = dialog();
        View box = top();
        assertFalse(form.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
        tap(box, c.getString(R.string.rule_choose));
        tap(top(), c.getString(R.string.has_a_tag));
        tap(top(), "#urgent");
        assertNotNull(see(box, "has the tag #urgent"));
        assertFalse(form.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
        tap(box, c.getString(R.string.rule_choose));
        tap(top(), c.getString(R.string.set_priority));
        tap(top(), "High");
        ScreensTest.shot(box, "phone-rule");
        form.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals(1, repo.rules().all().size());
        assertNotNull(see(root(a), "When a task has the tag #urgent"));
        assertNotNull(see(root(a), "Then set the priority to High"));
        int[][] others = {{Rules.IF_PROJECT, Rules.THEN_PIN}, {Rules.IF_PRIORITY, Rules.THEN_REMIND}, {Rules.IF_STATUS, Rules.THEN_ALARM},
                {Rules.IF_TITLE, Rules.THEN_DUE}, {Rules.IF_TAG, Rules.THEN_PROJECT}, {Rules.IF_TAG, Rules.THEN_STATUS}};
        for (int[] o : others) {
            Rules.Rule r = new Rules.Rule();
            r.cond = o[0];
            r.condValue = "1";
            r.act = o[1];
            r.actValue = "2";
            r.enabled = true;
            repo.rules().save(r);
        }
        idle();
        assertNotNull(see(root(a), "make it due in 2 days"));
        ScreensTest.shot(a, "phone-rules");

        // quick add says what a rule did
        MainActivity m = Robolectric.buildActivity(MainActivity.class).setup().get();
        QuickAdd.show(m, repo, null);
        field(top()).setText("Fix the roof #urgent");
        idle();
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals(Model.P_HIGH, repo.tasks().get(0).priority);
        assertNotNull(see(root(m), "applied"));
    }

    @Test
    public void ownFieldsInATask() {
        Model.Task t = task("Buy a pen", Model.NO_DATE);
        TaskActivity a = Robolectric.buildActivity(TaskActivity.class, new Intent().putExtra(TaskActivity.EXTRA_ID, t.id)).setup().get();
        idle();
        String[][] make = {{"Cost", "Money"}, {"Shop", "Phone number"}, {"Page", "Link"}};
        for (String[] m : make) {
            tap(root(a), c.getString(R.string.add_field));
            field(top()).setText(m[0]);
            tap(top(), m[1]);
            dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            idle();
        }
        assertEquals(3, repo.fields().size());
        assertEquals(Model.Field.PHONE, repo.fields().get(1).kind);
        String[][] values = {{"Cost", "12.5"}, {"Shop", "+91 98765 43210"}, {"Page", "example.com/pen"}};
        for (String[] v : values) {
            tap(root(a), v[0]);
            field(top()).setText(v[1]);
            dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            idle();
        }
        assertNotNull(see(root(a), Ui.money(c, 12.5)));
        HabitsGoalsScreenTest.described(root(a), c.getString(R.string.call)).performClick();
        Intent i = shadowOf(a).getNextStartedActivity();
        assertEquals(Intent.ACTION_DIAL, i.getAction());
        assertEquals("+91 98765 43210", i.getData().getSchemeSpecificPart());
        HabitsGoalsScreenTest.described(root(a), c.getString(R.string.open_the_link)).performClick();
        i = shadowOf(a).getNextStartedActivity();
        assertEquals("https://example.com/pen", i.getDataString());
        FieldViews.use(a, repo.fields().get(2), "file:///data/data/secret");
        assertNull(shadowOf(a).getNextStartedActivity());
        View cost = see(root(a), "Cost");
        cost.getParent().requestChildFocus(cost, cost);
        View scroll = cost;
        while (!(scroll instanceof android.widget.ScrollView)) scroll = (View) scroll.getParent();
        android.graphics.Rect r = new android.graphics.Rect(0, 0, 1, 1);
        ((ViewGroup) scroll).offsetDescendantRectToMyCoords(cost, r);
        scroll.scrollTo(0, r.top - 600);
        ScreensTest.shot(a, "phone-fields");

        ManageActivity m = Robolectric.buildActivity(ManageActivity.class, new Intent().putExtra(ManageActivity.EXTRA_MODE, ManageActivity.FIELDS)).setup().get();
        idle();
        assertNotNull(see(root(m), "Shop"));
        tap(root(m), "Page");
        field(top()).setText("Web page");
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals("Web page", repo.fields().get(2).name);
    }

    @Test
    public void theWeeklyReview() {
        repo.addSamples();
        java.time.LocalDate from = ReviewActivity.reviewed(c);
        for (int i = 0; i < 6; i++) {
            Model.Task t = task(new String[]{"Send the invoices", "Book flights", "Clean the garage", "Read the contract", "Fix the bike", "Call the bank"}[i], from.toEpochDay() + i / 2);
            if (i < 4) repo.toggleDone(t.id);
        }
        HabitsGoalsScreenTest.habit(repo, "💧", "Drink water", 0xFF0284C7, 8, 127, 1, 2, 3, 4, 5);
        ReviewActivity a = Robolectric.buildActivity(ReviewActivity.class).setup().get();
        idle();
        assertFalse(ReviewActivity.due(c, a.prefs));
        ScreensTest.shot(a, "phone-review");
        assertNotNull(see(root(a), "Drink water"));
        // whatever slipped until now, from here to today
        HabitsGoalsScreenTest.described(root(a), c.getString(R.string.previous_week)).performClick();
        idle();
        for (Model.Task x : repo.tasks()) if (x.hasDue() && x.due < from.toEpochDay()) repo.setDue(java.util.Collections.singletonList(x.id), today + 30);
        task("Late one", from.minusWeeks(1).toEpochDay());
        idle();
        assertNotNull(see(root(a), "Slipped (1)"));
        tap(root(a), c.getString(R.string.move_to_today));
        assertNull(see(root(a), "Slipped (1)"));
        tap(root(a), c.getString(R.string.undo));
        assertNotNull(see(root(a), "Slipped (1)"));
    }

    @Test
    public void searchesEverything() {
        repo.addSamples();
        Model.Task t = task("Take the car to the garage", today);
        repo.toggleDone(t.id);
        long note = repo.notes().create(Notes.KIND_LIST, "Shopping", "");
        repo.notes().add(note, Notes.parse("Milk\nCar wax\nBread"));
        repo.notes().create(Notes.KIND_TEXT, "Ideas", "A long story about nothing much at all, and then in the end the car of my dreams: red, old and fast.");
        Model.Attachment f = new Model.Attachment();
        f.taskId = repo.tasks().get(0).id;
        f.name = "car-insurance.pdf";
        f.mime = "application/pdf";
        f.file = "x.pdf";
        f.size = 1000;
        repo.addAttachment(f);
        Model.Goal g = new Model.Goal();
        g.name = "Sell the car";
        repo.goals().save(g);
        SearchActivity a = Robolectric.buildActivity(SearchActivity.class).setup().get();
        idle();
        assertNotNull(see(root(a), c.getString(R.string.search_all_empty)));
        field(root(a)).setText("car");
        idle();
        ScreensTest.shot(a, "phone-search");
        for (String s : new String[]{"Take the car", "Shopping", "Ideas", "car-insurance.pdf", "Sell the car"}) assertNotNull(s, see(root(a), s));
        assertNotNull(see(root(a), "All 6"));
        tap(root(a), "Notes 3");
        assertNull(see(root(a), "car-insurance.pdf"));
        tap(root(a), "Shopping");
        Intent i = shadowOf(a).getNextStartedActivity();
        assertEquals(note, i.getLongExtra(NoteActivity.EXTRA_ID, 0));
        // files only has one: back to everything when the notes don't have it
        field(root(a)).setText("insurance");
        idle();
        tap(root(a), "car-insurance.pdf");
        assertEquals(f.taskId, shadowOf(a).getNextStartedActivity().getLongExtra(TaskActivity.EXTRA_ID, 0));
        field(root(a)).setText("zzz");
        idle();
        assertNotNull(see(root(a), c.getString(R.string.nothing_found)));
    }
}
