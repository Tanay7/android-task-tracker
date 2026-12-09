package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** Templates keep a task's details, subtasks and when it's due, and come back with a backup. */
@RunWith(RobolectricTestRunner.class)
public class TemplatesTest {

    private Prefs prefs;
    private Repo repo;

    @Before
    public void setUp() {
        Repo.reset();
        Context c = RuntimeEnvironment.getApplication();
        prefs = new Prefs(c);
        prefs.raw().edit().clear().commit();
        repo = Repo.get(c);
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    @Test
    public void aTemplateMakesTheSameTaskOnAnotherDay() {
        long tag = repo.tagId("travel", 0xFF2196F3);
        Model.Task t = new Model.Task();
        t.title = "Pack for the trip";
        t.notes = "Check the weather";
        t.priority = Model.P_HIGH;
        t.tagIds.add(tag);
        t.tagIds.add(999L); // gone
        t.due = 100 + 3;
        t.dueTime = 9 * 60;
        t.remindOffset = 30;
        t.estimate = 45;
        Model.Subtask s1 = new Model.Subtask();
        s1.title = "Passport";
        s1.done = true;
        Model.Subtask s2 = new Model.Subtask();
        s2.title = "Charger";
        Templates.save(prefs, Templates.of("Trip", t, Arrays.asList(s1, s2), 100));

        Templates.Template x = Templates.list(prefs).get(0);
        assertEquals(3, x.dueIn);
        Model.Task n = new Model.Task();
        List<Model.Subtask> subs = new ArrayList<>();
        Templates.apply(x, n, subs, 500, repo);
        assertEquals("Pack for the trip", n.title);
        assertEquals("Check the weather", n.notes);
        assertEquals(Model.P_HIGH, n.priority);
        assertEquals(Arrays.asList(tag), n.tagIds);
        assertEquals(503, n.due);
        assertEquals(9 * 60, n.dueTime);
        assertEquals(30, n.remindOffset);
        assertEquals(45, n.estimate);
        assertEquals(2, subs.size());
        assertEquals("Passport", subs.get(0).title);
        assertTrue("subtasks start undone", !subs.get(0).done);
    }

    @Test
    public void savedByNameAndDeleted() {
        Model.Task t = new Model.Task();
        t.title = "A";
        Templates.save(prefs, Templates.of("Weekly review", t, new ArrayList<>(), 0));
        t.title = "B";
        Templates.save(prefs, Templates.of("weekly review", t, new ArrayList<>(), 0));
        assertEquals("the same name replaces it", 1, Templates.list(prefs).size());
        assertEquals("B", Templates.list(prefs).get(0).title);
        Templates.save(prefs, Templates.of("Groceries", t, new ArrayList<>(), 0));
        Templates.delete(prefs, "WEEKLY REVIEW");
        assertEquals(1, Templates.list(prefs).size());
        assertEquals("Groceries", Templates.list(prefs).get(0).name);
        assertEquals(Model.NO_DATE, Templates.list(prefs).get(0).dueIn < 0 ? Model.NO_DATE : 0);
    }

    @Test
    public void backupsCarryThem() {
        Model.Task t = new Model.Task();
        t.title = "Call";
        Templates.save(prefs, Templates.of("Call", t, new ArrayList<>(), 0));
        Map<String, String> saved = prefs.backedUp(false);
        assertTrue(saved.containsKey("templates"));
        prefs.raw().edit().clear().commit();
        prefs.restoreBackedUp(saved, false);
        assertEquals("Call", Templates.list(prefs).get(0).name);
        prefs.raw().edit().putString("templates", "not json").commit();
        assertTrue(Templates.list(prefs).isEmpty());
    }
}
