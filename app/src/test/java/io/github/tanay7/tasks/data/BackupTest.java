package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Collections;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public class BackupTest {

    private Repo repo;

    @Before
    public void setUp() {
        Repo.reset();
        Context c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    @Test
    public void roundTrip() throws Exception {
        repo.addSamples();
        Model.Task t = new Model.Task();
        t.title = "Ünïcode \"quotes\", commas\nand lines";
        t.statusId = repo.todoStatus();
        t.due = LocalDate.now().toEpochDay();
        t.repeat = Recurrence.weekly(1, Recurrence.WEEKDAYS);
        Model.Subtask s = new Model.Subtask();
        s.title = "sub";
        repo.save(t, Collections.singletonList(s));
        int before = repo.tasks().size();
        int statuses = repo.statuses().size();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Backup.write(repo, out);

        repo.deleteEverything();
        assertTrue(repo.tasks().isEmpty());
        int n = Backup.restore(repo, new ByteArrayInputStream(out.toByteArray()));
        assertEquals(before, n);
        assertEquals(before, repo.tasks().size());
        assertEquals(statuses, repo.statuses().size());
        Model.Task back = null;
        for (Model.Task x : repo.tasks()) if (x.title.startsWith("Ünïcode")) back = x;
        assertEquals(t.title, back.title);
        assertEquals(t.repeat, back.repeat);
        assertEquals(1, back.subTotal);
    }

    @Test
    public void refusesOtherFiles() throws Exception {
        repo.addSamples();
        int before = repo.tasks().size();
        for (String junk : new String[]{"", "hello", "{}", "{\"format\":\"other\"}", "[1,2]"}) {
            try {
                Backup.restore(repo, new ByteArrayInputStream(junk.getBytes(StandardCharsets.UTF_8)));
                fail("restored " + junk);
            } catch (Backup.NotABackup expected) {
                // the data stays as it was
            }
        }
        assertEquals(before, repo.tasks().size());
    }

    @Test
    public void csvEscapesFormulasAndQuotes() throws Exception {
        Model.Task t = new Model.Task();
        t.title = "=HYPERLINK(\"x\")";
        t.statusId = repo.todoStatus();
        t.notes = "a, \"b\"";
        repo.save(t, null);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Csv.tasks(repo, repo.tasks(), out, new String[]{"Title", "Status", "Priority", "Project", "Tags", "Due", "Time", "Created",
                "Completed", "Estimate", "Tracked", "Repeat", "Subtasks", "Notes", "Start", "Goal"}, new String[]{"None", "Low", "Medium", "High", "Urgent"});
        String csv = new String(out.toByteArray(), StandardCharsets.UTF_8);
        assertTrue(csv, csv.contains("\"'=HYPERLINK(\"\"x\"\")\""));
        assertTrue(csv, csv.contains("\"a, \"\"b\"\"\""));
    }
}
