package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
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
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowToast;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Attachments;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.system.Lock;

/** Quick add: the line, its buttons, suggestions, lists; and what other apps share. */
@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
public class QuickAddTest {

    private Context c;
    private Repo repo;
    private final long today = LocalDate.now().toEpochDay();

    @Before
    public void setUp() {
        Repo.reset();
        Lock.reset();
        ShadowDialog.reset();
        ShadowToast.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        new Prefs(c).raw().edit().clear().commit();
    }

    @After
    public void tearDown() {
        Repo.reset();
        Lock.reset();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    private static AlertDialog dialog() {
        idle();
        return (AlertDialog) ShadowDialog.getLatestDialog();
    }

    private static <T extends View> T find(View v, Class<T> type, String text) {
        if (type.isInstance(v) && v.isShown() && (text == null || ((TextView) v).getText().toString().contains(text))) return type.cast(v);
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                T found = find(((ViewGroup) v).getChildAt(i), type, text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static EditText field(AlertDialog d) {
        return find(d.getWindow().getDecorView(), EditText.class, null);
    }

    private static void tap(AlertDialog d, String text) {
        TextView t = find(d.getWindow().getDecorView(), TextView.class, text);
        assertNotNull("no \"" + text + "\"", t);
        View v = t;
        while (!v.hasOnClickListeners()) v = (View) v.getParent();
        v.performClick();
        idle();
    }

    private static void choose(AlertDialog d, String text) {
        tap(d, text);
    }

    private MainActivity main() {
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    private AlertDialog open() {
        MainActivity a = main();
        QuickAdd.show(a, repo, null);
        return dialog();
    }

    private Model.Task only() {
        assertEquals(1, repo.tasks().size());
        return repo.tasks().get(0);
    }

    @Test
    public void theHelpIsShownUntilTyping() {
        AlertDialog d = open();
        assertNotNull(find(d.getWindow().getDecorView(), TextView.class, "Type naturally"));
        assertFalse(d.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
        field(d).setText("Buy milk");
        idle();
        assertNull(find(d.getWindow().getDecorView(), TextView.class, "Type naturally"));
        assertTrue(d.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
    }

    @Test
    public void theButtonsSetTheSameAsTheText() {
        AlertDialog d = open();
        field(d).setText("Call Sam tomorrow");
        tap(d, "📅");
        choose(dialog(), c.getString(R.string.today));
        tap(d, "⚑");
        choose(dialog(), Ui.priority(c, Model.P_URGENT));
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals("Call Sam", only().title);
        assertEquals("the tap came last", today, only().due);
        assertEquals(Model.P_URGENT, only().priority);
    }

    @Test
    public void whatIsTypedLastWins_andNoDateKeepsTheWords() {
        AlertDialog d = open();
        field(d).setText("Report");
        tap(d, "📅");
        choose(dialog(), c.getString(R.string.today));
        field(d).setText("Report tomorrow");
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals(today + 1, only().due);
        repo.purge(Repo.ids(repo.tasks()));

        d = open();
        field(d).setText("Watch Friday the movie");
        tap(d, "📅");
        choose(dialog(), c.getString(R.string.no_date));
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals(Model.NO_DATE, only().due);
        assertEquals("Watch Friday the movie", only().title);
    }

    @Test
    public void suggestionsForTagsProjectsAndPriorities() {
        long tag = repo.tagId("groceries", 0xFF00FF00);
        repo.tagId("office", 0xFF00FF00);
        Model.Project p = new Model.Project();
        p.name = "Big Move";
        p.emoji = "🏠";
        p.color = 0xFF0000FF;
        repo.saveProject(p);
        AlertDialog d = open();
        View root = d.getWindow().getDecorView();
        EditText f = field(d);
        f.setText("Milk #gro");
        f.setSelection(f.length());
        f.append("c");
        idle();
        assertNull("only what matches", find(root, TextView.class, "#office"));
        tap(d, "#groceries");
        assertEquals("Milk ", f.getText().toString());
        f.append("+mov");
        idle();
        tap(d, "Big Move");
        f.append("!hi");
        idle();
        tap(d, Ui.priority(c, Model.P_HIGH));
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        Model.Task t = only();
        assertEquals("Milk", t.title);
        assertTrue(t.tagIds.contains(tag));
        assertEquals(p.id, t.projectId);
        assertEquals(Model.P_HIGH, t.priority);
    }

    @Test
    public void theKeyboardsDoneAddsAndStaysForTheNext() {
        AlertDialog d = open();
        for (String s : new String[]{"One !high", "Two"}) {
            field(d).setText(s);
            field(d).onEditorAction(EditorInfo.IME_ACTION_DONE);
            idle();
            assertTrue(d.isShowing());
            assertEquals("", field(d).getText().toString());
        }
        assertEquals(2, repo.tasks().size());
        assertNotNull(find(d.getWindow().getDecorView(), TextView.class, "Two"));
        field(d).onEditorAction(EditorInfo.IME_ACTION_DONE);
        idle();
        assertFalse("nothing typed: finished", d.isShowing());
    }

    @Test
    public void aPastedListMakesATaskForEachLine() {
        AlertDialog d = open();
        field(d).setText("- Milk\n* Eggs tomorrow\n\n3. Bread\n[ ] Tea");
        idle();
        assertEquals(c.getString(R.string.add_n, 4), d.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        List<String> titles = new ArrayList<>();
        for (Model.Task t : repo.tasks()) titles.add(t.title + (t.hasDue() ? "+" + (t.due - today) : ""));
        titles.sort(null);
        assertEquals(Arrays.asList("Bread", "Eggs+1", "Milk", "Tea"), titles);
    }

    @Test
    public void orOneTaskWithAChecklist() {
        AlertDialog d = open();
        field(d).setText("Shopping\nMilk\nEggs");
        tap(d, c.getString(R.string.as_checklist));
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals("Shopping", only().title);
        List<Model.Subtask> subs = repo.subtasks(only().id);
        assertEquals(2, subs.size());
        assertEquals("Milk", subs.get(0).title);
    }

    @Test
    public void detailsKeepsANewProject() {
        MainActivity a = main();
        QuickAdd.show(a, repo, null);
        AlertDialog d = dialog();
        field(d).setText("Paint +Garage");
        d.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
        idle();
        Intent i = shadowOf(a).getNextStartedActivity();
        assertEquals("Paint", i.getStringExtra(TaskActivity.EXTRA_TITLE));
        assertEquals("Garage", repo.project(i.getLongExtra(TaskActivity.EXTRA_PROJECT, 0)).name);
    }

    @Test
    public void turningThePhoneKeepsWhatIsTyped() {
        ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
        QuickAdd.show(ctl.get(), repo, null);
        AlertDialog d = dialog();
        field(d).setText("Half typed");
        tap(d, "⚑");
        choose(dialog(), Ui.priority(c, Model.P_LOW));
        Bundle state = new Bundle();
        ctl.saveInstanceState(state).pause().stop().destroy();
        Robolectric.buildActivity(MainActivity.class).create(state).start().restoreInstanceState(state).resume().visible();
        d = dialog();
        assertTrue(d.isShowing());
        assertEquals("Half typed", field(d).getText().toString());
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals(Model.P_LOW, only().priority);
    }

    // ---------------------------------------------------------------- other apps

    private ActivityController<AddActivity> share(Intent i) {
        return Robolectric.buildActivity(AddActivity.class, i).setup();
    }

    @Test
    public void aSharedPage_isATitleWithTheLinkInTheNotes() {
        ActivityController<AddActivity> ctl = share(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "10 recipes for today").putExtra(Intent.EXTRA_TEXT, "https://example.com/r"));
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals("a page's title isn't read for dates", "10 recipes for today", only().title);
        assertEquals(Model.NO_DATE, only().due);
        assertEquals("https://example.com/r", only().notes);
        assertTrue("back to the other app", ctl.get().isFinishing());
        assertEquals(c.getString(R.string.added_task, "10 recipes for today"), ShadowToast.getTextOfLatestToast());
    }

    @Test
    public void selectedText() {
        share(new Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain").putExtra(Intent.EXTRA_PROCESS_TEXT, "Meet Ana tomorrow 5pm"));
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertEquals("Meet Ana", only().title);
        assertEquals(today + 1, only().due);
        assertEquals(17 * 60, only().dueTime);
    }

    @Test
    public void longTextAndLists() {
        QuickAdd.Defaults d = AddActivity.fromText("", "Hello,\nplease send the form.\nThanks");
        assertEquals("Hello,", d.text);
        assertEquals("Hello,\nplease send the form.\nThanks", d.notes);
        d = AddActivity.fromText("", "☐ Milk\n☐ Eggs");
        assertEquals(Arrays.asList("Milk", "Eggs"), QuickAdd.lines(d.text));
        assertEquals("", d.notes);
        char[] many = new char[500];
        Arrays.fill(many, 'x');
        d = AddActivity.fromText("", new String(many));
        assertEquals(141, d.text.length());
        assertEquals(500, d.notes.length());
        assertTrue(AddActivity.fromText("", "https://example.com/a?b=c").plain);
    }

    @Test
    public void sharedFilesAreAttached() throws Exception {
        Uri ok = Uri.parse("content://photos/1.txt"), own = Uri.parse("content://io.github.tanay7.tasks.attachments/files/x");
        shadowOf(c.getContentResolver()).registerInputStream(ok, new ByteArrayInputStream("hello".getBytes()));
        ArrayList<Uri> uris = new ArrayList<>(Arrays.asList(ok, own, Uri.parse("file:///data/data/x/tasks.db"),
                Uri.parse("content://10@io.github.tanay7.tasks.attachments/files/x")));
        ActivityController<AddActivity> ctl = share(new Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris));
        assertEquals("only another app's files", 1, AddActivity.streams(ctl.get().getIntent()).size());
        AlertDialog d = dialog();
        field(d).setText("Look at this");
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        AddActivity.awaitImports();
        idle();
        assertEquals("added also when the copy ends after Add", 1, repo.attachments(only().id).size());
        assertTrue(ctl.get().isFinishing());
    }

    @Test
    public void cancellingLeavesNoFile() throws Exception {
        Uri ok = Uri.parse("content://photos/1.txt");
        shadowOf(c.getContentResolver()).registerInputStream(ok, new ByteArrayInputStream("hello".getBytes()));
        ActivityController<AddActivity> ctl = share(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, ok));
        AddActivity.awaitImports();
        dialog().dismiss();
        idle();
        assertTrue(ctl.get().isFinishing());
        String[] left = Attachments.dir(c).list();
        assertEquals(0, left == null ? 0 : left.length);
        assertEquals(0, repo.tasks().size());
    }

    @Test
    public void detailsTakesTheFilesAlong() throws Exception {
        Uri ok = Uri.parse("content://photos/1.txt");
        shadowOf(c.getContentResolver()).registerInputStream(ok, new ByteArrayInputStream("hello".getBytes()));
        ActivityController<AddActivity> ctl = share(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_STREAM, ok).putExtra(Intent.EXTRA_TEXT, "Note"));
        dialog().getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
        AddActivity.awaitImports();
        idle();
        Intent i = shadowOf(ctl.get()).getNextStartedActivity();
        assertEquals("Note", i.getStringExtra(TaskActivity.EXTRA_TITLE));
        TaskActivity t = Robolectric.buildActivity(TaskActivity.class, i).setup().get();
        String name = new org.json.JSONArray(i.getStringExtra(TaskActivity.EXTRA_ATTACHMENTS)).getJSONObject(0).getString("name");
        assertNotNull(find(t.getWindow().getDecorView(), TextView.class, name));
    }

    @Test
    public void withTheAppLock_onlyAfterUnlocking() {
        Prefs prefs = new Prefs(c);
        Lock.setPin(prefs, "1234");
        Lock.reset();
        ActivityController<AddActivity> ctl = share(new Intent(Intent.ACTION_PROCESS_TEXT).putExtra(Intent.EXTRA_PROCESS_TEXT, "Secret"));
        idle();
        assertNull(ShadowDialog.getLatestDialog());
        assertEquals(LockActivity.class.getName(), shadowOf(ctl.get()).getNextStartedActivity().getComponent().getClassName());
        ctl.pause();
        Lock.unlock();
        ctl.resume();
        assertTrue(dialog().isShowing());
    }
}
