package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Collections;

import io.github.tanay7.tasks.R;

/** The tables for spreadsheets: tasks with own fields, notes, habits and goals. */
@RunWith(RobolectricTestRunner.class)
public class CsvTest {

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

    private static String[] header(int id) {
        return RuntimeEnvironment.getApplication().getResources().getStringArray(id);
    }

    private static String[] lines(ByteArrayOutputStream out) {
        String s = new String(out.toByteArray(), StandardCharsets.UTF_8);
        assertEquals('\uFEFF', s.charAt(0));
        assertTrue(s.endsWith("\r\n"));
        return s.substring(1).split("\r\n");
    }

    private static int columns(String line) {
        return line.split(",", -1).length;
    }

    @Test
    public void tasksWithTheirGoalAndFields() throws Exception {
        Model.Field cost = new Model.Field(), shop = new Model.Field();
        cost.name = "Cost";
        cost.kind = Model.Field.MONEY;
        shop.name = "Shop, phone";
        shop.kind = Model.Field.PHONE;
        repo.saveField(cost);
        repo.saveField(shop);
        Model.Goal g = new Model.Goal();
        g.name = "Move house";
        repo.goals().save(g);
        Model.Task t = new Model.Task();
        t.title = "Buy paint";
        t.priority = Model.P_HIGH;
        t.start = LocalDate.of(2026, 12, 1).toEpochDay();
        t.goalId = g.id;
        t.fields.put(cost.id, "-12.50");
        t.fields.put(shop.id, "+91 98765");
        repo.save(t, null);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Csv.tasks(repo, repo.tasks(), out, header(R.array.csv_header), new String[]{"None", "Low", "Medium", "High", "Urgent"});
        String[] l = lines(out);
        assertEquals(2, l.length);
        assertTrue(l[0], l[0].endsWith("Notes,Start date,Goal,Cost,\"Shop, phone\""));
        // the money counts as a number, the phone number can't be run as a formula
        assertTrue(l[1], l[1].endsWith(",2026-12-01,Move house,-12.5,'+91 98765"));
        assertTrue(l[1], l[1].startsWith("Buy paint,To do,High,"));
        assertEquals(columns(l[0]) - 1, columns(l[1]));
    }

    @Test
    public void notesHabitsAndGoals() throws Exception {
        long list = repo.notes().create(Notes.KIND_LIST, "Shopping", "", "Home");
        repo.notes().prices(list, true);
        repo.notes().add(list, Notes.parse("Milk\nPens"));
        repo.notes().price(repo.notes().get(list).items.get(1), 3, 1.5);
        repo.notes().tick(repo.notes().get(list).items.get(0), true);
        repo.notes().create(Notes.KIND_TEXT, "Idea", "two\nlines");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Csv.notes(repo.notes().all(), out, header(R.array.csv_notes));
        String all = String.join("|", lines(out));
        assertTrue(all, all.contains("Shopping,Home,Pens,,3,1.5,4.5,"));
        assertTrue(all, all.contains("Shopping,Home,Milk," + LocalDate.now()));
        assertTrue(all, all.contains("Idea,,\"two\nlines\","));

        Model.Habit h = new Model.Habit();
        h.name = "Water";
        h.target = 2;
        repo.habits().save(h);
        long day = LocalDate.of(2026, 12, 3).toEpochDay();
        repo.habits().set(h.id, day, 2);
        repo.habits().set(h.id, day + 1, 1);
        out = new ByteArrayOutputStream();
        Csv.habits(repo.habits().all(), out, header(R.array.csv_habits));
        assertEquals("Habit,Date,Times,Goal,Done|Water,2026-12-03,2,2,1|Water,2026-12-04,1,2,0", String.join("|", lines(out)));

        Model.Goal g = new Model.Goal();
        g.name = "Learn";
        g.target = day;
        repo.goals().save(g);
        out = new ByteArrayOutputStream();
        Csv.goals(repo.goals().all(), out, header(R.array.csv_goals));
        assertEquals("Learn,2026-12-03,0,0,0%,,", lines(out)[1]);
        out = new ByteArrayOutputStream();
        Csv.goals(Collections.emptyList(), out, header(R.array.csv_goals));
        assertEquals(1, lines(out).length);
    }

    @Test
    public void amountsAsTheyAreTyped() {
        String[] typed = {"12.5", "-3", "2,50", "1,250", "1,25,000.50", ".5", "7."};
        double[] meant = {12.5, -3, 2.5, 1250, 125000.5, 0.5, 7};
        for (int i = 0; i < typed.length; i++) assertEquals(typed[i], meant[i], Fields.number(typed[i]), 0);
        for (String s : new String[]{"", "about 50", "1.2.3", "NaN", "1e5", "-", "."}) assertTrue(s, Double.isNaN(Fields.number(s)));
    }

    @Test
    public void nothingIsRunAsAFormula() {
        for (String s : new String[]{"=1+1", "+1", "-1", "@x", "\tx"}) assertTrue(Csv.cell(s).startsWith("'"));
        assertEquals("a", Csv.cell("a"));
        assertEquals("\"a\"\"b\"", Csv.cell("a\"b"));
    }
}
