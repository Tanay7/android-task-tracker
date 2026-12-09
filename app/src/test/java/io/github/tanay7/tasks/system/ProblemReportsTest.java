package io.github.tanay7.tasks.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** Crashes are written down on the phone, offered once, and only the latest 20 are kept. */
@RunWith(RobolectricTestRunner.class)
public class ProblemReportsTest {

    private Context c;

    @Before
    public void setUp() {
        c = RuntimeEnvironment.getApplication();
        ProblemReports.deleteAll(c);
    }

    @Test
    public void aCrashIsWrittenDownAndOfferedOnce() throws Exception {
        assertNull(ProblemReports.unseen(c));
        ProblemReports.record(c, new Thread("worker"), new IllegalStateException("boom"));
        ProblemReports.Report r = ProblemReports.unseen(c);
        assertNotNull(r);
        assertEquals("Task Tracker closed unexpectedly (IllegalStateException)", r.title);
        String text = r.text();
        assertTrue(text, text.contains("java.lang.IllegalStateException: boom"));
        assertTrue(text.contains("thread \"worker\""));
        assertTrue(text.contains("Android: "));
        ProblemReports.markSeen(c, r);
        assertNull(ProblemReports.unseen(c));
        assertEquals(1, ProblemReports.list(c).size());
    }

    @Test
    public void onlyTheLatestAreKept() throws Exception {
        for (int i = 0; i < ProblemReports.KEEP + 5; i++) {
            ProblemReports.record(c, Thread.currentThread(), new RuntimeException("n" + i));
            Thread.sleep(2);
        }
        assertEquals(ProblemReports.KEEP, ProblemReports.list(c).size());
        assertTrue(ProblemReports.list(c).get(0).text().contains("n" + (ProblemReports.KEEP + 4)));
        ProblemReports.deleteAll(c);
        assertTrue(ProblemReports.list(c).isEmpty());
    }

    @Test
    public void anAnrTraceIsCutToWhatMatters() {
        String trace = "----- pid 123 -----\nSubject: Input dispatching timed out\n\n\"Signal Catcher\" daemon\n  at x\n\n"
                + "\"main\" prio=5 tid=1 Blocked\n  at io.github.tanay7.tasks.data.Repo.query(Repo.java:1)\n  at y\n\n\"other\"\n  at z\n";
        String s = ProblemReports.anrSummary(trace);
        assertTrue(s.startsWith("Subject: Input dispatching timed out"));
        assertTrue(s.contains("Repo.query"));
        assertFalse(s.contains("Signal Catcher"));
        assertFalse(s.contains("\"other\""));
    }
}
