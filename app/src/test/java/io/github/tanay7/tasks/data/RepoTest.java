package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public class RepoTest {

    private Context c;
    private Repo repo;

    @Before
    public void setUp() {
        Repo.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private Model.Task task(String title) {
        Model.Task t = new Model.Task();
        t.title = title;
        t.statusId = repo.todoStatus();
        return t;
    }

    @Test
    public void seedsStatusesAndProjects() {
        List<Model.Status> s = repo.statuses();
        assertEquals(6, s.size());
        assertEquals(Model.KIND_TODO, s.get(0).kind);
        assertNotNull(repo.firstOfKind(Model.KIND_DONE));
        assertNotNull(repo.firstOfKind(Model.KIND_CANCELLED));
        assertEquals(2, repo.projects().size());
    }

    @Test
    public void saveReadAndSubtasks() {
        Model.Task t = task("Report");
        t.priority = Model.P_HIGH;
        t.due = LocalDate.now().toEpochDay();
        t.tagIds.add(repo.tagId("work", 0xFF2F6BFF));
        Model.Subtask a = new Model.Subtask();
        a.title = "Draft";
        Model.Subtask b = new Model.Subtask();
        b.title = "Review";
        b.done = true;
        repo.save(t, Arrays.asList(a, b));
        assertTrue(t.id > 0);
        Model.Task back = repo.task(t.id);
        assertEquals("Report", back.title);
        assertEquals(Model.P_HIGH, back.priority);
        assertEquals(1, back.tagIds.size());
        assertEquals(2, back.subTotal);
        assertEquals(1, back.subDone);
        assertEquals(2, repo.subtasks(t.id).size());
        assertEquals(Model.Event.CREATED, repo.events(t.id).get(repo.events(t.id).size() - 1).kind);
    }

    @Test
    public void doneSetsCompletionAndUndoPutsItBack() {
        Model.Task t = task("Pay rent");
        repo.save(t, null);
        Repo.Change ch = repo.toggleDone(t.id);
        Model.Task done = repo.task(t.id);
        assertEquals(Model.KIND_DONE, repo.kind(done.statusId));
        assertTrue(done.completed > 0);
        repo.undo(ch);
        Model.Task back = repo.task(t.id);
        assertEquals(repo.todoStatus(), back.statusId);
        assertEquals(0, back.completed);
    }

    @Test
    public void finishingARepeatingTaskMakesTheNextOne() {
        Model.Task t = task("Walk");
        t.due = LocalDate.now().toEpochDay();
        t.repeat = Recurrence.daily(1);
        Model.Subtask s = new Model.Subtask();
        s.title = "Shoes";
        s.done = true;
        repo.save(t, Collections.singletonList(s));
        Repo.Change ch = repo.toggleDone(t.id);
        assertEquals(1, ch.spawned.size());
        assertEquals(LocalDate.now().plusDays(1), ch.nextDue);
        Model.Task next = repo.task(ch.spawned.get(0));
        assertEquals("Walk", next.title);
        assertEquals(repo.todoStatus(), next.statusId);
        assertEquals(LocalDate.now().plusDays(1).toEpochDay(), next.due);
        assertEquals(1, next.subTotal);
        assertEquals(0, next.subDone);
        // undo takes the copy away too
        repo.undo(ch);
        assertNull(repo.task(ch.spawned.get(0)));
        // reopening and finishing again does not double up
        repo.toggleDone(t.id);
        int copies = 0;
        for (Model.Task x : repo.tasks()) if (x.title.equals("Walk")) copies++;
        assertEquals(2, copies);
    }

    @Test
    public void trashRestoreAndPurge() {
        Model.Task t = task("Old");
        repo.save(t, null);
        repo.delete(Collections.singletonList(t.id));
        assertTrue(repo.tasks().isEmpty());
        assertEquals(1, repo.trash().size());
        repo.restore(Collections.singletonList(t.id));
        assertEquals(1, repo.tasks().size());
        repo.delete(Collections.singletonList(t.id));
        repo.emptyTrash();
        assertTrue(repo.trash().isEmpty());
        assertNull(repo.task(t.id));
    }

    @Test
    public void deletingAStatusMovesItsTasks() {
        Model.Status review = null;
        for (Model.Status s : repo.statuses()) if (s.kind == Model.KIND_ACTIVE && review == null) review = s;
        Model.Task t = task("Check");
        t.statusId = review.id;
        repo.save(t, null);
        long todo = repo.todoStatus();
        repo.deleteStatus(review.id, todo);
        assertEquals(todo, repo.task(t.id).statusId);
        assertEquals(5, repo.statuses().size());
        for (int i = 0; i < repo.statuses().size(); i++) assertEquals(i, repo.statuses().get(i).position);
    }

    @Test
    public void lastDoneStatusCannotGo() {
        long done = repo.doneStatus();
        assertFalse(repo.canDeleteStatus(done));
        Model.Status extra = new Model.Status(0, "Shipped", 0xFF12A150, Model.KIND_DONE, 0);
        repo.saveStatus(extra);
        assertTrue(repo.canDeleteStatus(done));
    }

    @Test
    public void timerMovesToInProgressAndTracksTime() {
        Model.Task t = task("Focus");
        repo.save(t, null);
        repo.startTimer(t.id);
        Model.Task running = repo.task(t.id);
        assertTrue(running.timerStart > 0);
        assertEquals(Model.KIND_ACTIVE, repo.kind(running.statusId));
        assertEquals(1, repo.runningTimers().size());
        repo.stopTimer(t.id);
        assertEquals(0, repo.task(t.id).timerStart);
        repo.addTime(t.id, 1800);
        assertEquals(1800, repo.task(t.id).spent, 2);
        repo.addTime(t.id, -5000);
        assertEquals(0, repo.task(t.id).spent);
    }

    @Test
    public void finishingStopsTheTimer() {
        Model.Task t = task("Focus");
        repo.save(t, null);
        repo.startTimer(t.id);
        repo.toggleDone(t.id);
        assertEquals(0, repo.task(t.id).timerStart);
    }

    @Test
    public void reminderFollowsTheDueDate() {
        Model.Task t = task("Dentist");
        t.due = LocalDate.now().plusDays(2).toEpochDay();
        t.dueTime = 10 * 60;
        t.remindOffset = 30;
        repo.save(t, null);
        long expected = Repo.millis(LocalDate.now().plusDays(2), 9 * 60 + 30);
        assertEquals(expected, repo.task(t.id).remindAt);
        repo.setDue(Collections.singletonList(t.id), LocalDate.now().plusDays(3).toEpochDay());
        assertEquals(Repo.millis(LocalDate.now().plusDays(3), 9 * 60 + 30), repo.task(t.id).remindAt);
    }

    @Test
    public void duplicateCopiesSubtasksUnticked() {
        Model.Task t = task("Pack");
        Model.Subtask s = new Model.Subtask();
        s.title = "Passport";
        s.done = true;
        repo.save(t, Collections.singletonList(s));
        long copy = repo.duplicate(t.id);
        Model.Task d = repo.task(copy);
        assertTrue(d.title.startsWith("Pack"));
        assertEquals(1, d.subTotal);
        assertEquals(0, d.subDone);
    }

    @Test
    public void projectDeleteKeepsTasks() {
        Model.Project p = repo.projects().get(0);
        Model.Task t = task("Thing");
        t.projectId = p.id;
        repo.save(t, null);
        repo.deleteProject(p.id);
        assertEquals(0, repo.task(t.id).projectId);
    }

    @Test
    public void samplesAndStats() {
        repo.addSamples();
        assertTrue(repo.tasks().size() >= 8);
        Stats s = repo.stats(30);
        assertTrue(s.completion.total > 0);
        assertTrue(s.completed >= 1);
        List<Long> ids = new ArrayList<>(Repo.ids(repo.tasks()));
        repo.setPriority(ids, Model.P_LOW);
        for (Model.Task t : repo.tasks()) assertEquals(Model.P_LOW, t.priority);
    }
}
