package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import java.util.Collections;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** Saved views, and long settings in backups. */
@RunWith(RobolectricTestRunner.class)
public class ViewsTest {

    private Prefs prefs;

    @Before
    public void setUp() {
        Context c = RuntimeEnvironment.getApplication();
        prefs = new Prefs(c);
        prefs.raw().edit().clear().commit();
    }

    private static TaskQuery query(int due, String text) {
        TaskQuery q = new TaskQuery();
        q.due = due;
        q.group = TaskQuery.GROUP_PROJECT;
        q.text = text;
        return q;
    }

    @Test
    public void saveOpenReplaceRenameDelete() {
        assertTrue(Views.list(prefs).isEmpty());
        assertFalse(Views.save(prefs, "  ", query(1, "")));
        assertTrue(Views.save(prefs, "Late", query(TaskQuery.DUE_OVERDUE, "")));
        assertTrue(Views.save(prefs, "Calls; \"mum\"", query(TaskQuery.DUE_WEEK, "call -sam;x=1")));
        List<Views.View> all = Views.list(prefs);
        assertEquals("Calls; \"mum\"", all.get(1).name);
        TaskQuery q = all.get(1).open();
        assertEquals("call -sam;x=1", q.text);
        assertEquals(TaskQuery.DUE_WEEK, q.due);
        assertEquals(TaskQuery.GROUP_PROJECT, q.group);
        assertTrue(all.get(1).shows(q));
        assertFalse(all.get(0).shows(q));

        assertTrue(Views.save(prefs, "LATE", query(TaskQuery.DUE_TODAY, "")));
        assertEquals(2, Views.list(prefs).size());
        assertEquals(TaskQuery.DUE_TODAY, Views.list(prefs).get(0).open().due);
        assertFalse("taken", Views.rename(prefs, "late", "calls; \"MUM\""));
        assertTrue(Views.rename(prefs, "late", "Now"));
        Views.first(prefs, "Calls; \"mum\"");
        assertEquals("Now", Views.list(prefs).get(1).name);
        Views.delete(prefs, "now");
        assertEquals(1, Views.list(prefs).size());
    }

    @Test
    public void aFullListTakesNoMore() {
        for (int i = 0; i < Views.MAX; i++) assertTrue(Views.save(prefs, "v" + i, query(1, "")));
        assertFalse(Views.save(prefs, "one more", query(1, "")));
        assertTrue("the same name still can", Views.save(prefs, "v3", query(2, "")));
        prefs.raw().edit().putString("views", "[{\"name\":\"ok\"},{bro").commit();
        assertTrue("damaged", Views.list(prefs).size() <= 1);
    }

    /** A restore skipped every setting longer than 4,000 characters: with some notes in them, all templates. */
    @Test
    public void manyTemplatesAndViewsSurviveABackup() {
        char[] notes = new char[3000];
        java.util.Arrays.fill(notes, 'n');
        for (int i = 0; i < 20; i++) {
            Model.Task t = new Model.Task();
            t.title = "Template " + i;
            t.notes = new String(notes);
            Templates.save(prefs, Templates.of(t.title, t, Collections.emptyList(), 0));
        }
        Views.save(prefs, "Late", query(TaskQuery.DUE_OVERDUE, ""));
        java.util.Map<String, String> backup = prefs.backedUp(false);
        prefs.raw().edit().clear().commit();
        prefs.restoreBackedUp(backup, false);
        assertEquals(20, Templates.list(prefs).size());
        assertEquals(3000, Templates.list(prefs).get(19).notes.length());
        assertEquals("Late", Views.list(prefs).get(0).name);
    }
}
