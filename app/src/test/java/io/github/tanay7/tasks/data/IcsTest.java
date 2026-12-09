package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** The calendar file: open tasks with a date, valid iCalendar that any calendar app reads. */
@RunWith(RobolectricTestRunner.class)
public class IcsTest {

    private Repo repo;

    @Before
    public void setUp() {
        Repo.reset();
        Context c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        new Prefs(c).raw().edit().clear().commit();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private Model.Task add(String title, LocalDate due, int minute) {
        Model.Task t = new Model.Task();
        t.title = title;
        t.statusId = repo.todoStatus();
        if (due != null) t.due = due.toEpochDay();
        t.dueTime = minute;
        repo.save(t, Collections.emptyList());
        return t;
    }

    private String export() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Ics.write(repo, out, 0, ZoneId.of("Asia/Kolkata"));
        return out.toString(StandardCharsets.UTF_8.name());
    }

    @Test
    public void openTasksWithADateBecomeEvents() throws Exception {
        add("Dentist; then lunch, maybe", LocalDate.of(2027, 1, 15), 9 * 60 + 30).estimate = 0;
        Model.Task allDay = add("Pay rent", LocalDate.of(2027, 2, 1), Model.NO_TIME);
        allDay.priority = Model.P_URGENT;
        allDay.remindOffset = 0;
        repo.save(allDay, Collections.emptyList());
        add("Someday", null, Model.NO_TIME);
        Model.Task done = add("Already done", LocalDate.of(2027, 1, 2), Model.NO_TIME);
        done.statusId = repo.doneStatus();
        repo.save(done, Collections.emptyList());

        String ics = export();
        assertTrue(ics.startsWith("BEGIN:VCALENDAR\r\nVERSION:2.0\r\n"));
        assertTrue(ics.endsWith("END:VCALENDAR\r\n"));
        assertEquals(2, ics.split("BEGIN:VEVENT", -1).length - 1);
        // 9:30 in India is 4:00 UTC; half an hour without an estimate
        assertTrue(ics.contains("DTSTART:20270115T040000Z\r\nDTEND:20270115T043000Z\r\n"));
        assertTrue(ics.contains("SUMMARY:Dentist\\; then lunch\\, maybe\r\n"));
        assertTrue(ics.contains("DTSTART;VALUE=DATE:20270201\r\nDTEND;VALUE=DATE:20270202\r\n"));
        assertTrue(ics.contains("PRIORITY:1\r\n"));
        assertTrue(ics.contains("BEGIN:VALARM"));
        assertFalse(ics.contains("Someday"));
        assertFalse(ics.contains("Already done"));
    }

    @Test
    public void longLinesAreFoldedWithoutSplittingCharacters() throws Exception {
        StringBuilder title = new StringBuilder();
        for (int i = 0; i < 40; i++) title.append("café ✓ ");
        add(title.toString(), LocalDate.of(2027, 3, 3), Model.NO_TIME);
        String ics = export();
        for (String line : ics.split("\r\n")) {
            assertTrue(line, line.getBytes(StandardCharsets.UTF_8).length <= 75);
        }
        String unfolded = ics.replace("\r\n ", "");
        assertTrue(unfolded.contains("SUMMARY:" + title.toString().trim()) || unfolded.contains("SUMMARY:" + title));
    }
}
