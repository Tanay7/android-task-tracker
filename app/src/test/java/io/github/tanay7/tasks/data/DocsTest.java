package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** The example files in docs/data-and-backups.md are ones the app really reads. */
@RunWith(RobolectricTestRunner.class)
public class DocsTest {

    @Before
    @After
    public void reset() {
        Repo.reset();
    }

    /** The {@code n}th example in the page, from 0. */
    private static String example(int n) throws Exception {
        // from the project's folder, where scripts/test.sh runs, or from app/, where Gradle does
        File f = new File(new File("app/src").isDirectory() ? "." : "..", "docs/data-and-backups.md");
        String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        return s.split("```json\n")[n + 1].split("```")[0];
    }

    @Test
    public void theReadableBackupRestores() throws Exception {
        Repo repo = Repo.get(RuntimeEnvironment.getApplication());
        Prefs prefs = new Prefs(RuntimeEnvironment.getApplication());
        assertEquals(1, Backup.restore(repo, prefs, new ByteArrayInputStream(example(0).getBytes(StandardCharsets.UTF_8))));
        Model.Task t = repo.tasks().get(0);
        assertEquals("Call mum", t.title);
        assertEquals("2026-12-03", java.time.LocalDate.ofEpochDay(t.due).toString());
        assertEquals(18 * 60, t.dueTime);
        assertEquals("₹", prefs.raw().getString("currency", ""));
    }

    @Test
    public void theDrawingIsOne() throws Exception {
        Sketch s = Sketch.read(example(1));
        assertNotNull(s);
        assertEquals(Sketch.DOTTED, s.paper);
        assertEquals(0xFF111827, s.strokes.get(0).color);
        assertEquals(12, s.strokes.get(0).width, 0);
        assertEquals(420, s.strokes.get(0).x(1), 0);
        assertEquals(0.85f, s.strokes.get(0).part(1), 0.001f);
    }
}
