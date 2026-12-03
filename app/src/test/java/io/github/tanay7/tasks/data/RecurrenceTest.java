package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;

import org.junit.Test;

public class RecurrenceTest {

    @Test
    public void parsesWhatItWrites() {
        for (String rule : new String[]{Recurrence.daily(1), Recurrence.daily(5), Recurrence.weekly(2, 0b0100101),
                Recurrence.monthly(1, 31), Recurrence.monthly(3, 15), Recurrence.yearly(1)}) {
            assertTrue(rule, Recurrence.valid(rule));
            assertTrue(rule, Recurrence.valid(rule + ";after"));
        }
        assertFalse(Recurrence.valid(""));
        assertFalse(Recurrence.valid("X:1"));
        assertFalse(Recurrence.valid("D:0"));
        assertNull(Recurrence.parse("garbage"));
    }

    @Test
    public void daily() {
        LocalDate d = LocalDate.of(2026, 12, 3);
        assertEquals(d.plusDays(1), Recurrence.nextDue(Recurrence.daily(1), d, d));
        assertEquals(d.plusDays(3), Recurrence.nextDue(Recurrence.daily(3), d, d));
    }

    @Test
    public void weeklyOnChosenDays() {
        String monThu = Recurrence.weekly(1, 0b0001001);
        LocalDate thu = LocalDate.of(2026, 12, 3);
        assertEquals(LocalDate.of(2026, 12, 7), Recurrence.nextDue(monThu, thu, thu));
        assertEquals(LocalDate.of(2026, 12, 10), Recurrence.nextDue(monThu, LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 7)));
        // every weekday skips the weekend
        LocalDate fri = LocalDate.of(2026, 12, 4);
        assertEquals(LocalDate.of(2026, 12, 7), Recurrence.nextDue(Recurrence.weekly(1, Recurrence.WEEKDAYS), fri, fri));
    }

    @Test
    public void monthlyLastDayAndShortMonths() {
        String last = Recurrence.monthly(1, 31);
        assertEquals(LocalDate.of(2027, 2, 28), Recurrence.nextDue(last, LocalDate.of(2027, 1, 31), LocalDate.of(2027, 1, 31)));
        assertEquals(LocalDate.of(2027, 3, 31), Recurrence.nextDue(last, LocalDate.of(2027, 2, 28), LocalDate.of(2027, 2, 28)));
        String the30th = Recurrence.monthly(1, 30);
        assertEquals(LocalDate.of(2027, 2, 28), Recurrence.nextDue(the30th, LocalDate.of(2027, 1, 30), LocalDate.of(2027, 1, 30)));
    }

    @Test
    public void lateCompletionSkipsMissedOccurrences() {
        String daily = Recurrence.daily(1);
        LocalDate due = LocalDate.of(2026, 12, 1);
        LocalDate doneOn = LocalDate.of(2026, 12, 3);
        // not three copies for the days missed: the next one after the day it was done
        assertEquals(LocalDate.of(2026, 12, 4), Recurrence.nextDue(daily, due, doneOn));
        // "after" counts from the day it was done
        assertEquals(LocalDate.of(2026, 12, 10), Recurrence.nextDue(Recurrence.daily(7) + ";after", due, doneOn));
    }

    @Test
    public void earlyCompletionKeepsTheSchedule() {
        String weekly = Recurrence.weekly(1, 0b0000001);
        LocalDate due = LocalDate.of(2026, 12, 7);
        LocalDate doneOn = LocalDate.of(2026, 12, 3);
        assertEquals(LocalDate.of(2026, 12, 14), Recurrence.nextDue(weekly, due, doneOn));
    }

    @Test
    public void yearlyOnLeapDay() {
        LocalDate leap = LocalDate.of(2028, 2, 29);
        LocalDate next = Recurrence.nextDue(Recurrence.yearly(1), leap, leap);
        assertEquals(2029, next.getYear());
        assertEquals(2, next.getMonthValue());
    }
}
