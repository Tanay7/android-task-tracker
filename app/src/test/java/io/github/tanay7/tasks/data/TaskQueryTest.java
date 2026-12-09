package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

public class TaskQueryTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);
    private final Map<Long, Integer> kinds = new HashMap<>();
    private final Map<Long, Integer> pos = new HashMap<>();
    private final List<Model.Task> all = new ArrayList<>();

    public TaskQueryTest() {
        kinds.put(1L, Model.KIND_TODO);
        kinds.put(2L, Model.KIND_ACTIVE);
        kinds.put(3L, Model.KIND_DONE);
        for (long i = 1; i <= 3; i++) pos.put(i, (int) i);
        add(1, "Buy milk", 0, Model.P_LOW, TODAY.minusDays(1));
        add(2, "Write report", 5, Model.P_HIGH, TODAY);
        add(1, "Plan trip", 5, Model.P_NONE, null);
        add(3, "Call bank", 0, Model.P_URGENT, TODAY.minusDays(2));
        add(1, "Gym", 0, Model.P_MEDIUM, TODAY.plusDays(3));
    }

    private void add(long status, String title, long project, int priority, LocalDate due) {
        Model.Task t = new Model.Task();
        t.id = all.size() + 1;
        t.title = title;
        t.statusId = status;
        t.projectId = project;
        t.priority = priority;
        t.due = due == null ? Model.NO_DATE : due.toEpochDay();
        t.created = all.size();
        all.add(t);
    }

    private List<String> titles(TaskQuery q) {
        List<String> out = new ArrayList<>();
        for (Model.Task t : q.apply(all, kinds, pos, TODAY, (java.util.Map<Long, String>) null)) out.add(t.title);
        return out;
    }

    @Test
    public void hidesFinishedUnlessAsked() {
        TaskQuery q = new TaskQuery();
        assertFalse(titles(q).contains("Call bank"));
        q.showClosed = true;
        assertTrue(titles(q).contains("Call bank"));
    }

    @Test
    public void dueFilters() {
        TaskQuery q = new TaskQuery();
        q.due = TaskQuery.DUE_OVERDUE;
        assertEquals(java.util.Collections.singletonList("Buy milk"), titles(q));
        q.due = TaskQuery.DUE_TODAY;
        assertEquals(2, titles(q).size());
        q.due = TaskQuery.DUE_NONE;
        assertEquals(java.util.Collections.singletonList("Plan trip"), titles(q));
        q.due = TaskQuery.DUE_WEEK;
        assertEquals(2, titles(q).size());
    }

    @Test
    public void textProjectAndPriority() {
        TaskQuery q = new TaskQuery();
        q.text = "REPORT";
        assertEquals(java.util.Collections.singletonList("Write report"), titles(q));
        q.text = "";
        q.project = 5;
        assertEquals(2, titles(q).size());
        q.project = -1;
        q.priorities.add(Model.P_MEDIUM);
        assertEquals(java.util.Collections.singletonList("Gym"), titles(q));
    }

    @Test
    public void sortByDueThenReverse() {
        TaskQuery q = new TaskQuery();
        q.sort = TaskQuery.SORT_DUE;
        List<String> t = titles(q);
        assertEquals("Buy milk", t.get(0));
        assertEquals("Plan trip", t.get(t.size() - 1));
        q.reverse = true;
        assertEquals("Plan trip", titles(q).get(0));
    }

    @Test
    public void encodesAndDecodes() {
        TaskQuery q = new TaskQuery();
        q.statuses.add(2L);
        q.project = 5;
        q.tag = 9;
        q.priorities.add(3);
        q.due = TaskQuery.DUE_WEEK;
        q.showClosed = true;
        q.sort = TaskQuery.SORT_PRIORITY;
        q.reverse = true;
        q.group = TaskQuery.GROUP_PROJECT;
        TaskQuery back = TaskQuery.decode(q.encode());
        assertEquals(q.encode(), back.encode());
        assertTrue(back.isFiltered());
        back.clearFilters();
        assertFalse(back.isFiltered());
        // damaged settings fall back to defaults
        assertEquals(-1, TaskQuery.decode("p=x;zz").project);
    }
}
