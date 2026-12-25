package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Suggestions from past tasks, automatic rules, custom fields and the weekly review. */
@RunWith(RobolectricTestRunner.class)
public class SmartTest {

    private static final ZoneId ZONE = ZoneId.systemDefault();
    /** A Wednesday. */
    private final LocalDate today = LocalDate.of(2026, 12, 9);
    private Repo repo;

    @Before
    public void setUp() {
        Repo.reset();
        repo = Repo.get(RuntimeEnvironment.getApplication());
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private static long at(LocalDate d) {
        return d.atTime(10, 0).atZone(ZONE).toInstant().toEpochMilli();
    }

    private static Model.Task task(String title, LocalDate created, LocalDate due) {
        Model.Task t = new Model.Task();
        t.title = title;
        t.created = at(created);
        if (due != null) t.due = due.toEpochDay();
        return t;
    }

    @Test
    public void suggestsWhatSimilarTasksHad() {
        List<Model.Task> past = new ArrayList<>();
        for (int m = 9; m <= 12; m++) {
            Model.Task t = task("Pay the rent", LocalDate.of(2026, m, 1), LocalDate.of(2026, m, 5));
            t.priority = Model.P_HIGH;
            t.projectId = 3;
            t.dueTime = 9 * 60;
            t.tagIds.add(7L);
            if (m == 9) t.tagIds.add(8L);
            past.add(t);
        }
        past.add(task("Rent a car", LocalDate.of(2026, 5, 1), null));
        Suggest.Idea i = new Suggest(past).of("pay rent", today);
        assertEquals("Pay the rent", i.like);
        // the 5th again: the next one that isn't there yet
        assertEquals(LocalDate.of(2027, 1, 5).toEpochDay(), i.due);
        assertEquals(9 * 60, i.time);
        assertEquals(Model.P_HIGH, i.priority);
        assertEquals(3, i.project);
        assertEquals(Collections.singletonList(7L), i.tags);
        assertNull(new Suggest(past).of("Call mum", today));
        assertNull(new Suggest(past).of("the", today));
        assertNull(new Suggest(Collections.emptyList()).of("pay rent", today));
        // nothing to say about it
        assertNull(new Suggest(past).of("Rent a car", today));
    }

    @Test
    public void suggestsTheWeekdayOrTheUsualWait() {
        List<Model.Task> past = new ArrayList<>();
        LocalDate friday = LocalDate.of(2026, 11, 20);
        past.add(task("Water the plants", friday.minusDays(2), friday));
        past.add(task("Water plants", friday.plusDays(4), friday.plusDays(7)));
        Suggest.Idea i = new Suggest(past).of("Water plants", today);
        assertEquals(DayOfWeek.FRIDAY, LocalDate.ofEpochDay(i.due).getDayOfWeek());
        assertEquals(today.plusDays(2).toEpochDay(), i.due);

        Model.Task report = task("Send report to Anna", today.minusDays(20), today.minusDays(17));
        report.spent = 45 * 60;
        i = new Suggest(Collections.singletonList(report)).of("Send report to Ben", today);
        assertEquals(today.plusDays(3).toEpochDay(), i.due);
        assertEquals(45, i.estimate);
    }

    private Rules.Rule rule(int cond, Object value, int act, Object then) {
        Rules.Rule r = new Rules.Rule();
        r.cond = cond;
        r.condValue = String.valueOf(value);
        r.act = act;
        r.actValue = String.valueOf(then);
        r.enabled = true;
        repo.rules().save(r);
        return r;
    }

    @Test
    public void rulesRunWhenATaskStartsToMatch() {
        long urgent = repo.tagId("urgent", 0xFFDC2626), money = repo.tagId("money", 0xFF16A34A);
        Rules.Rule r = rule(Rules.IF_TAG, urgent, Rules.THEN_PRIORITY, Model.P_HIGH);
        rule(Rules.IF_TITLE, "pay", Rules.THEN_TAG, money);
        rule(Rules.IF_PRIORITY, Model.P_HIGH, Rules.THEN_DUE, 1);

        Model.Task t = new Model.Task();
        t.title = "Pay the bill";
        t.tagIds.add(urgent);
        Repo.Change ch = repo.save(t, null);
        t = repo.task(t.id);
        assertEquals(3, ch.rules.size());
        assertEquals(Model.P_HIGH, t.priority);
        assertTrue(t.tagIds.contains(money));
        assertEquals(LocalDate.now().toEpochDay() + 1, t.due);

        // changed by hand: it stays so, as nothing new matches
        t.priority = Model.P_LOW;
        t.due = Model.NO_DATE;
        repo.save(t, null);
        assertEquals(Model.P_LOW, repo.task(t.id).priority);
        assertFalse(repo.task(t.id).hasDue());

        r.enabled = false;
        repo.rules().save(r);
        Model.Task other = new Model.Task();
        other.title = "Call";
        other.tagIds.add(urgent);
        assertTrue(repo.save(other, null).rules.isEmpty());
        assertEquals(Model.P_NONE, repo.task(other.id).priority);
        repo.rules().delete(r.id);
        assertEquals(2, repo.rules().all().size());
    }

    @Test
    public void ownFieldsAreKeptAndDeleted() {
        Model.Field cost = new Model.Field();
        cost.name = " Cost ";
        cost.kind = Model.Field.MONEY;
        repo.saveField(cost);
        assertEquals("Cost", repo.fields().get(0).name);
        Model.Task t = new Model.Task();
        t.title = "Buy a pen";
        t.fields.put(cost.id, "12.50");
        repo.save(t, null);
        assertEquals("12.50", repo.task(t.id).fields.get(cost.id));
        assertEquals("Cost", repo.field(cost.id).name);
        cost.name = "Price";
        repo.saveField(cost);
        assertEquals("Price", repo.field(cost.id).name);
        repo.deleteField(cost.id);
        assertNull(repo.field(cost.id));
        assertTrue(repo.task(t.id).fields.isEmpty());
    }

    private static Model.Task done(String title, LocalDate day, LocalDate due) {
        Model.Task t = task(title, day.minusDays(30), due);
        t.statusId = 3;
        t.completed = at(day);
        return t;
    }

    @Test
    public void theWeekLookedBackOn() {
        Map<Long, Integer> kinds = new HashMap<>();
        kinds.put(1L, Model.KIND_TODO);
        kinds.put(3L, Model.KIND_DONE);
        kinds.put(4L, Model.KIND_CANCELLED);
        LocalDate monday = LocalDate.of(2026, 12, 7);
        Model.Task open = task("Slipped", monday, monday), urgent = task("Slipped, urgent", monday.minusDays(20), monday.plusDays(1));
        urgent.priority = Model.P_URGENT;
        Model.Task cancelled = task("Cancelled", monday.minusDays(9), monday);
        cancelled.statusId = 4;
        for (Model.Task t : Arrays.asList(open, urgent)) t.statusId = 1;
        Model.Task notYet = task("Today", monday.minusDays(9), today), after = task("Next week", monday.minusDays(9), monday.plusDays(8));
        notYet.statusId = after.statusId = 1;
        List<Model.Task> all = Arrays.asList(open, urgent, cancelled, notYet, after,
                done("a", monday, null), done("b", monday.plusDays(1), monday), done("c", monday.plusDays(1), monday.plusDays(3)),
                done("before", monday.minusDays(1), null), done("long ago", monday.minusDays(8), null));
        Review r = Review.of(all, kinds, monday, today, ZONE);
        assertEquals(3, r.done.size());
        assertEquals(1, r.doneBefore);
        assertEquals(1, r.late);
        assertEquals(1, r.best);
        assertEquals(1, r.created);
        assertEquals(Arrays.asList(urgent, open), r.slipped);
        assertEquals(Collections.singletonList(after), r.next);
        assertNotNull(r.from);
        assertEquals(-1, Review.of(Collections.emptyList(), kinds, monday, today, ZONE).best);
    }
}
