package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.util.Arrays;

import org.junit.Test;

/** The quick-add parser: dates, times, priorities, tags, projects and repeats out of plain text. */
public class QuickParseTest {

    /** A Thursday. */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);

    private static QuickParse.Result p(String s) {
        return QuickParse.parse(s, TODAY);
    }

    @Test
    public void plainTitleStaysAsItIs() {
        QuickParse.Result r = p("Write the report");
        assertEquals("Write the report", r.title);
        assertFalse(r.hasExtras());
        assertNull(r.due);
    }

    @Test
    public void relativeDays() {
        assertEquals(TODAY, p("Call mum today").due);
        assertEquals(TODAY.plusDays(1), p("Call mum tomorrow").due);
        assertEquals(TODAY.plusDays(3), p("Pay rent in 3 days").due);
        assertEquals(TODAY.plusWeeks(2), p("Dentist in 2 weeks").due);
        assertEquals("Call mum", p("Call mum tomorrow").title);
    }

    @Test
    public void weekdaysAreTheNextOne() {
        assertEquals(LocalDate.of(2026, 12, 4), p("Report fri").due);
        assertEquals(LocalDate.of(2026, 12, 7), p("Report monday").due);
        // the same weekday as today means next week
        assertEquals(LocalDate.of(2026, 12, 10), p("Gym thursday").due);
        assertEquals(LocalDate.of(2026, 12, 8), p("Gym tues").due);
        assertEquals(LocalDate.of(2026, 12, 7), p("Plan next week").due);
    }

    @Test
    public void monthNamesAndIsoDates() {
        assertEquals(LocalDate.of(2026, 12, 24), p("Wrap presents dec 24").due);
        assertEquals(LocalDate.of(2027, 1, 5), p("Taxes 5th of january").due);
        assertEquals(LocalDate.of(2027, 3, 1), p("Trip 2027-03-01").due);
        // a day already gone this year means next year
        assertEquals(LocalDate.of(2027, 11, 1), p("Renew nov 1").due);
    }

    @Test
    public void timesWithAndWithoutDates() {
        QuickParse.Result r = p("Call mum tomorrow 6pm");
        assertEquals(TODAY.plusDays(1), r.due);
        assertEquals(18 * 60, r.time);
        assertEquals("Call mum", r.title);
        assertEquals(9 * 60 + 30, p("Standup at 9:30am").time);
        assertEquals(21 * 60, p("Movie 21:00").time);
        assertEquals(12 * 60, p("Lunch noon").time);
        // a time alone is today
        assertEquals(TODAY, p("Stretch 5pm").due);
    }

    @Test
    public void priorityTagsAndProject() {
        QuickParse.Result r = p("Fix the leak !high #home #urgent-ish +House");
        assertEquals(Model.P_HIGH, r.priority);
        assertEquals(Arrays.asList("home", "urgent-ish"), r.tags);
        assertEquals("House", r.project);
        assertEquals("Fix the leak", r.title);
        assertEquals(Model.P_HIGH, p("Taxes !!!").priority);
        // like p1..p4 elsewhere: !1 is the most urgent
        assertEquals(Model.P_URGENT, p("Tidy !1").priority);
        assertEquals(Model.P_LOW, p("Tidy !4").priority);
        assertEquals(Model.P_MEDIUM, p("Tidy !medium").priority);
    }

    @Test
    public void repeats() {
        assertEquals(Recurrence.daily(1), p("Walk daily").repeat);
        assertEquals(Recurrence.weekly(1, Recurrence.WEEKDAYS), p("Standup every weekday 9am").repeat);
        assertEquals(Recurrence.daily(3), p("Water plants every 3 days").repeat);
        QuickParse.Result gym = p("Gym every mon and thu 7am");
        assertEquals(Recurrence.weekly(1, 0b0001001), gym.repeat);
        // the first one is the next matching day
        assertEquals(LocalDate.of(2026, 12, 3), gym.due);
        assertEquals(7 * 60, gym.time);
        assertTrue(Recurrence.valid(p("Rent monthly").repeat));
        assertTrue(Recurrence.valid(p("Birthday yearly").repeat));
    }

    @Test
    public void aMonthAloneIsNotADate() {
        QuickParse.Result r = p("Plan the trip in may");
        assertNull(r.due);
        assertEquals("Plan the trip in may", r.title);
    }

    @Test
    public void onlyExtrasKeepsTheTextAsTitle() {
        QuickParse.Result r = p("tomorrow");
        assertEquals(TODAY.plusDays(1), r.due);
        assertEquals("tomorrow", r.title);
    }

    @Test
    public void emptyInput() {
        assertEquals("", p("").title);
        assertEquals("", p("   ").title);
    }
}
