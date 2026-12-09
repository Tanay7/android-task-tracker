package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** A task can wait on others: blocked until they are finished or cancelled, never in a circle. */
@RunWith(RobolectricTestRunner.class)
public class DependenciesTest {

    private Context c;
    private Repo repo;

    @Before
    public void setUp() {
        Repo.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        new Prefs(c).raw().edit().clear().commit();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private long add(String title, Long... waitsOn) {
        Model.Task t = new Model.Task();
        t.title = title;
        t.statusId = repo.todoStatus();
        t.dependsOn.addAll(Arrays.asList(waitsOn));
        repo.save(t, Collections.emptyList());
        return t.id;
    }

    private long status(int kind) {
        for (Model.Status s : repo.statuses()) if (s.kind == kind) return s.id;
        throw new AssertionError(kind);
    }

    @Test
    public void blockedUntilFinished() {
        long buy = add("Buy paint");
        long tape = add("Tape the edges");
        long paint = add("Paint the room", buy, tape);
        Model.Task p = repo.task(paint);
        assertTrue(p.blocked);
        assertEquals(Arrays.asList(buy, tape), p.dependsOn);
        assertEquals(1, repo.waitingOn(buy).size());

        repo.setStatus(Collections.singletonList(buy), status(Model.KIND_DONE));
        assertTrue("still waits on the tape", repo.task(paint).blocked);
        repo.setStatus(Collections.singletonList(tape), status(Model.KIND_CANCELLED));
        assertFalse(repo.task(paint).blocked);
        assertEquals(2, repo.task(paint).dependsOn.size());

        // a task in the trash doesn't count
        long more = add("Buy more paint");
        Model.Task again = repo.task(paint);
        again.dependsOn.add(more);
        repo.save(again, repo.subtasks(paint));
        assertTrue(repo.task(paint).blocked);
        repo.delete(Collections.singletonList(more));
        assertFalse(repo.task(paint).blocked);
        // deleted for good: gone from the list
        repo.purge(Collections.singletonList(more));
        assertEquals(Arrays.asList(buy, tape), repo.task(paint).dependsOn);
    }

    @Test
    public void neverInACircle() {
        long a = add("A");
        long b = add("B", a);
        long c3 = add("C", b);
        assertTrue(repo.waitsOn(c3, a));
        assertFalse(repo.waitsOn(a, c3));
        Model.Task first = repo.task(a);
        first.dependsOn.add(c3);
        first.dependsOn.add(a);
        repo.save(first, Collections.emptyList());
        assertTrue("A can't wait on C, which waits on A, or on itself", repo.task(a).dependsOn.isEmpty());
        assertFalse(repo.task(a).blocked);
    }

    @Test
    public void copiedWithATaskAndKeptInBackups() throws Exception {
        long buy = add("Buy tickets");
        long go = add("Go to the concert", buy);
        long copy = repo.duplicate(go);
        assertEquals(Collections.singletonList(buy), repo.task(copy).dependsOn);

        ByteArrayOutputStream json = new ByteArrayOutputStream();
        Backup.write(repo, json);
        repo.deleteEverything();
        Backup.restore(repo, new ByteArrayInputStream(json.toByteArray()));
        assertTrue(repo.task(go).blocked);
        assertEquals(Collections.singletonList(buy), repo.task(go).dependsOn);
    }

    @Test
    public void aBackupFromBeforeDependenciesStillRestores() throws Exception {
        add("Old task");
        Prefs prefs = new Prefs(c);
        byte[] db = DbBackup.export(c, repo, prefs);
        File f = new File(c.getCacheDir(), "v2.db");
        Files.write(f.toPath(), db);
        SQLiteDatabase old = SQLiteDatabase.openDatabase(f.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
        old.execSQL("DROP TABLE task_deps");
        old.setVersion(2);
        old.close();
        repo.deleteEverything();
        DbBackup.restore(c, repo, prefs, Files.readAllBytes(f.toPath()));
        long old1 = repo.tasks().get(0).id;
        long next = add("Next", old1);
        assertTrue(repo.task(next).blocked);
    }
}
