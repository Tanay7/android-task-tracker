package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/** Search operators: #tag, +project, !priority, due:, before:, after:, is:, has:, -not and "phrases". */
public class SearchTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 9);
    private static final long TODO = 1, DOING = 2, DONE = 3, CANCELLED = 4;

    private final Map<Long, Integer> kinds = new HashMap<>();
    private final List<Model.Task> all = new ArrayList<>();

    private final Search.Lookup lookup = new Search.Lookup() {
        @Override public String project(long id) { return id == 1 ? "Home" : id == 2 ? "Day job" : null; }
        @Override public String tag(long id) { return id == 1 ? "errand" : id == 2 ? "to buy" : null; }
        @Override public String status(long id) { return id == TODO ? "To do" : id == DOING ? "In progress" : id == DONE ? "Done" : "Cancelled"; }
        @Override public boolean blocked(Model.Task t) { return t.title.startsWith("Paint"); }
        @Override public boolean hasDependencies(Model.Task t) { return t.title.startsWith("Paint"); }
        @Override public String extra(Model.Task t) { return (project(t.projectId) != null ? project(t.projectId) : "") + " #" + t.tagIds; }
    };

    public SearchTest() {
        kinds.put(TODO, Model.KIND_TODO);
        kinds.put(DOING, Model.KIND_ACTIVE);
        kinds.put(DONE, Model.KIND_DONE);
        kinds.put(CANCELLED, Model.KIND_CANCELLED);
        task(1, "Buy milk", TODO, 1, Model.P_LOW, TODAY, 1, 2);
        task(2, "Quarterly report", DOING, 2, Model.P_URGENT, TODAY.minusDays(2));
        task(3, "Paint the fence", TODO, 1, Model.P_MEDIUM, null);
        task(4, "Call the bank", DONE, 0, Model.P_HIGH, TODAY.plusDays(1));
        task(5, "Old idea", CANCELLED, 0, Model.P_NONE, null);
        task(6, "Plan the trip to Lisbon", TODO, 0, Model.P_HIGH, TODAY.plusDays(20));
        Model.Task milk = all.get(0);
        milk.notes = "oat, not dairy";
        milk.pinned = true;
        Model.Task report = all.get(1);
        report.subTotal = 3;
        report.repeat = "monthly";
        report.timerStart = 1;
        all.get(5).attachments = 2;
        all.get(5).remindOffset = 60;
        all.get(5).estimate = 90;
        Model.Task bank = all.get(3);
        bank.completed = TODAY.plusDays(3).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private void task(long id, String title, long status, long project, int priority, LocalDate due, long... tags) {
        Model.Task t = new Model.Task();
        t.id = id;
        t.title = title;
        t.statusId = status;
        t.projectId = project;
        t.priority = priority;
        t.due = due != null ? due.toEpochDay() : Model.NO_DATE;
        for (long tag : tags) t.tagIds.add(tag);
        all.add(t);
    }

    private List<String> find(String text) {
        TaskQuery q = new TaskQuery();
        q.text = text;
        q.sort = TaskQuery.SORT_CREATED;
        List<String> out = new ArrayList<>();
        for (Model.Task t : q.apply(all, kinds, new HashMap<>(), TODAY, lookup)) out.add(t.title);
        java.util.Collections.sort(out);
        return out;
    }

    private static List<String> list(String... titles) {
        List<String> l = new ArrayList<>(Arrays.asList(titles));
        java.util.Collections.sort(l);
        return l;
    }

    @Test
    public void wordsAndPhrases() {
        assertEquals(list("Buy milk"), find("milk"));
        assertEquals(list("Buy milk"), find("oat"));
        assertEquals(list("Paint the fence", "Plan the trip to Lisbon"), find("the"));
        assertEquals(list("Paint the fence"), find("\"the fence\""));
        assertEquals(list("Plan the trip to Lisbon"), find("the -fence"));
        assertEquals("words search the project too", list("Quarterly report"), find("job"));
        assertEquals(list(), find("the fence trip"));
    }

    @Test
    public void tagsProjectsAndStatuses() {
        assertEquals(list("Buy milk"), find("#errand"));
        assertEquals(list("Buy milk"), find("#\"to buy\""));
        assertEquals(list("Buy milk", "Paint the fence"), find("+home"));
        assertEquals(list("Quarterly report"), find("+\"day job\""));
        assertEquals(list("Paint the fence"), find("+home -#errand"));
        assertEquals(list("Quarterly report"), find("status:\"in progress\""));
        assertEquals("a status asked for shows finished ones", list("Call the bank"), find("status:done"));
    }

    @Test
    public void priority() {
        assertEquals(list("Quarterly report"), find("!urgent"));
        assertEquals(list("Quarterly report"), find("!4"));
        assertEquals("finished tasks stay hidden", list("Plan the trip to Lisbon"), find("!high"));
        assertEquals(list("Buy milk", "Paint the fence", "Plan the trip to Lisbon"), find("-!urgent"));
    }

    @Test
    public void dates() {
        assertEquals(list("Buy milk"), find("due:today"));
        assertEquals(list("Quarterly report"), find("due:overdue"));
        assertEquals(list("Paint the fence"), find("due:none"));
        assertEquals(list("Buy milk", "Plan the trip to Lisbon"), find("due:month"));
        assertEquals(list("Buy milk"), find("due:week"));
        assertEquals(list("Plan the trip to Lisbon"), find("due:2026-12-29"));
        assertEquals(list("Quarterly report"), find("before:today"));
        assertEquals(list("Plan the trip to Lisbon"), find("after:+7"));
        assertEquals(list(), find("due:someday"));
    }

    @Test
    public void isAndHas() {
        assertEquals(list("Call the bank"), find("is:done"));
        assertEquals(list("Call the bank", "Old idea"), find("is:closed"));
        assertEquals(list("Old idea"), find("is:cancelled"));
        assertEquals(list("Call the bank"), find("is:late"));
        assertEquals(list("Quarterly report"), find("is:active"));
        assertEquals(list("Buy milk"), find("is:pinned"));
        assertEquals(list("Quarterly report"), find("is:repeating is:timer is:overdue"));
        assertEquals(list("Paint the fence"), find("is:blocked"));
        assertEquals(list("Buy milk", "Plan the trip to Lisbon", "Quarterly report"), find("-is:blocked"));
        assertEquals(list("Quarterly report"), find("has:subtasks"));
        assertEquals(list("Plan the trip to Lisbon"), find("has:attachments has:reminder has:estimate"));
        assertEquals(list("Buy milk"), find("has:notes"));
        assertEquals(list("Paint the fence"), find("has:dependencies"));
    }

    @Test
    public void textThatOnlyLooksLikeAnOperator() {
        Search s = Search.parse("ratio 3:2 email:x");
        Model.Task t = new Model.Task();
        t.title = "ratio 3:2 email:x";
        assertTrue(s.matches(t, Model.KIND_TODO, TODAY, lookup));
        assertFalse(Search.parse("is:").wantsClosed());
        assertTrue("a lone dash is a word", Search.parse("-").matches(t, Model.KIND_TODO, TODAY, lookup) == t.title.contains("-"));
        assertTrue(Search.parse("   ").isEmpty());
        assertEquals(Arrays.asList("#\"to buy\"", "x"), Search.tokens("  #\"to buy\"   x "));
    }
}
