package io.github.tanay7.tasks.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.content.Intent;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;

import io.github.tanay7.tasks.data.Backups;
import io.github.tanay7.tasks.data.Crypto;
import io.github.tanay7.tasks.data.DbBackup;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/** Automatic backups: names, the folder keeping the latest ones, what counts as a change, the schedule. */
@RunWith(RobolectricTestRunner.class)
public class AutoBackupTest {

    private static final ZoneId UTC = ZoneOffset.UTC;
    private Context c;
    private Repo repo;
    private Prefs prefs;

    @Before
    public void setUp() {
        Repo.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        prefs = new Prefs(c);
        prefs.raw().edit().clear().commit();
        AutoBackup.awayOnPurpose = false;
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private static String[] file(String name, long size, long modified) {
        return new String[]{name, name, Long.toString(size), Long.toString(modified)};
    }

    private static long at(int y, int m, int d, int h, int min) {
        return LocalDateTime.of(y, m, d, h, min).atZone(UTC).toInstant().toEpochMilli();
    }

    private void addTask(String title) {
        Model.Task t = new Model.Task();
        t.title = title;
        t.statusId = repo.todoStatus();
        repo.save(t, Collections.emptyList());
    }

    @Test
    public void fileNames_sortByTime() {
        assertEquals("2026-12-03_070509", AutoBackup.stamp(LocalDateTime.of(2026, 12, 3, 7, 5, 9)));
    }

    @Test
    public void theFoldersBackups_newestFirst_otherFilesLeftOut() {
        List<String[]> rows = Arrays.asList(
                file("tasks-backup-2026-12-01_080000.db", 2000, 0),
                file("tasks-backup-2026-12-03_143005.db.enc", 3000, 0),
                file("tasks-backup-2026-12-02.json", 900, at(2026, 12, 2, 18, 45)),   // by hand, time from the file
                file("tasks-backup-2026-11-20.db", 1500, at(2026, 11, 22, 9, 0)),      // by hand, copied later: day only
                file("tasks-backup-2026-12-03_143005 (1).db", 3000, 0),                // a copy a file app renamed
                file("tasks-backup-2026-02-30_100000.db", 10, 0),                     // no such day
                file("tasks-backup-2026-12-03_253000.db", 10, 0),                     // no such hour
                file("holiday.jpg", 5, 0),
                file("budget-backup-2026-12-03_100000.db", 5, 0),
                file("tasks-backup-2026-12-03.txt", 5, 0));
        List<AutoBackup.Found> found = AutoBackup.group(rows, UTC);
        List<String> names = new ArrayList<>();
        for (AutoBackup.Found f : found) names.add(f.name);
        assertEquals(Arrays.asList("tasks-backup-2026-12-03_143005.db.enc", "tasks-backup-2026-12-03_143005 (1).db",
                "tasks-backup-2026-12-02.json", "tasks-backup-2026-12-01_080000.db", "tasks-backup-2026-11-20.db"), names);
        AutoBackup.Found latest = found.get(0);
        assertTrue(latest.encrypted());
        assertTrue(latest.automatic);
        assertTrue(latest.withTime);
        assertEquals(at(2026, 12, 3, 14, 30) + 5000, latest.time);
        assertEquals(3000, latest.size);
        assertFalse("a renamed copy is never deleted", found.get(1).automatic);
        AutoBackup.Found byHand = found.get(2);
        assertFalse(byHand.automatic);
        assertTrue(byHand.withTime);
        assertEquals(at(2026, 12, 2, 18, 45), byHand.time);
        assertFalse(found.get(4).withTime);
    }

    @Test
    public void theFolderKeepsTheLatest_asManyAsChosen_atLeastOne() {
        List<AutoBackup.Found> five = new ArrayList<>();
        for (int d = 5; d >= 1; d--) five.add(new AutoBackup.Found("id" + d, "n" + d, 1, d, true, true));
        assertEquals(Arrays.asList("id2", "id1"), ids(AutoBackup.toDelete(five, 3)));
        assertEquals(4, AutoBackup.toDelete(five, 1).size());
        assertEquals("never all of them", 4, AutoBackup.toDelete(five, 0).size());
        assertTrue(AutoBackup.toDelete(five, 30).isEmpty());
    }

    private static List<String> ids(List<AutoBackup.Found> list) {
        List<String> out = new ArrayList<>();
        for (AutoBackup.Found f : list) out.add(f.id);
        return out;
    }

    @Test
    public void nothingNew_meansNoBackup_butATaskOrASettingDoes() {
        repo.addSamples();
        String before = AutoBackup.fingerprint(c, prefs);
        assertEquals("the same tasks and settings", before, AutoBackup.fingerprint(c, prefs));
        prefs.tasksQuery("milk");
        prefs.statsPeriod(2);
        assertEquals("a search or the stats period isn't worth a backup", before, AutoBackup.fingerprint(c, prefs));
        addTask("new");
        String afterTask = AutoBackup.fingerprint(c, prefs);
        assertNotEquals("a task was added", before, afterTask);
        prefs.theme(Prefs.THEME_SEPIA);
        assertNotEquals("a setting changed", afterTask, AutoBackup.fingerprint(c, prefs));
        assertFalse("no folder: nothing to do", AutoBackup.runIfChanged(c));
    }

    @Test
    public void whenBackupsAreDue_andTheWaitAfterAFailure() {
        long now = at(2026, 12, 3, 12, 0);
        assertFalse("off without a folder", AutoBackup.isDue(prefs, now));
        assertEquals(0, AutoBackup.nextRun(prefs, now));
        prefs.backupFolder("content://f/tree/root");
        assertFalse("off until a frequency is chosen", AutoBackup.isDue(prefs, now));
        prefs.backupDays(7);
        assertTrue("never backed up", AutoBackup.isDue(prefs, now));
        prefs.lastBackup(now - 3 * 86_400_000L);
        assertFalse(AutoBackup.isDue(prefs, now));
        assertEquals(now + 4 * 86_400_000L - 3_600_000L, AutoBackup.nextRun(prefs, now));
        prefs.lastBackup(now - 7 * 86_400_000L + 1_800_000L);
        assertTrue("an hour early is fine (alarms are inexact)", AutoBackup.isDue(prefs, now));
        prefs.backupError("folder gone");
        prefs.backupAttempt(now - 60_000L);
        assertEquals("waits after a failure", now - 60_000L + AutoBackup.RETRY, AutoBackup.nextRun(prefs, now));
        prefs.backupError(null);
        assertEquals("never in the past", now + 60_000L, AutoBackup.nextRun(prefs, now));
    }

    @Test
    public void backUpNow_writesAZip_andKeepsTheLatest() throws Exception {
        TestFolder folder = TestFolder.create("test.folder");
        prefs.backupFolder(folder.tree().toString());
        prefs.backupKeep(2);
        repo.addSamples();
        folder.put("tasks-backup-2026-01-01_090000.db", new byte[]{1}, 0);
        folder.put("tasks-backup-2026-01-02_090000.db", new byte[]{2}, 0);
        folder.put("tasks-backup-2026-01-01.json", new byte[]{3}, 0);  // saved by hand: stays
        AutoBackup.runNow(c);
        assertEquals("the oldest automatic one went", Collections.singletonList("tasks-backup-2026-01-01_090000.db"),
                folder.deleted);
        assertTrue(folder.files.containsKey("tasks-backup-2026-01-01.json"));
        String made = null;
        for (String name : folder.files.keySet()) if (name.startsWith("tasks-backup-" + java.time.LocalDate.now())) made = name;
        assertNotNull(made);
        assertTrue(made.endsWith(".zip"));
        byte[] data = folder.files.get(made);
        assertTrue(DbBackup.looksLikeZip(data));
        assertTrue(prefs.lastBackup() > 0);
        assertNull(prefs.backupError());

        // nothing changed since: no new file; a change: one more
        int files = folder.files.size();
        assertFalse(AutoBackup.runIfChanged(c));
        assertEquals(files, folder.files.size());

        // with a password the automatic backup is encrypted
        prefs.backupPassword("pass1234");
        Thread.sleep(1100); // a new name (to the second)
        assertTrue(AutoBackup.runIfChanged(c));
        String enc = null;
        for (String name : folder.files.keySet()) if (name.endsWith(".zip.enc")) enc = name;
        assertNotNull(enc);
        assertTrue(Crypto.isEncrypted(folder.files.get(enc)));
        assertTrue(DbBackup.looksLikeZip(Backups.decrypt(folder.files.get(enc), "pass1234")));
        int automatic = 0;
        for (AutoBackup.Found f : AutoBackup.backups(c.getContentResolver(), folder.tree())) if (f.automatic) automatic++;
        assertEquals("still the latest 2", 2, automatic);
    }

    @Test
    public void aNewInstallation_neverPushesTheBackupsOut() {
        TestFolder folder = TestFolder.create("test.fresh");
        folder.put("tasks-backup-2026-11-01_090000.db", new byte[]{1}, 0);
        prefs.backupFolder(folder.tree().toString());
        prefs.backupDays(1);
        prefs.backupKeep(1);
        assertFalse(AutoBackup.runIfDue(c));
        assertNotNull("why it didn't back up is shown", prefs.backupError());
        assertEquals(1, folder.files.size());
        assertTrue(folder.deleted.isEmpty());
        // once there is a task, it backs up as usual (after the wait that follows a failure)
        addTask("first");
        prefs.backupAttempt(0);
        assertTrue(AutoBackup.runIfDue(c));
        assertNull(prefs.backupError());
    }

    @Test
    public void aFolderThatCantBeWritten_leavesNoHalfFile_andSaysWhy() {
        TestFolder folder = TestFolder.create("test.full");
        prefs.backupFolder(folder.tree().toString());
        repo.addSamples();
        folder.failAfter = 100;
        try {
            AutoBackup.runNow(c);
            fail();
        } catch (Exception expected) {
            assertTrue(String.valueOf(expected.getMessage()).contains("No space"));
        }
        assertTrue("the half-written file was deleted", folder.files.isEmpty());
        assertEquals(1, folder.deleted.size());
        assertEquals(0, prefs.lastBackup());

        folder.failAfter = -1;
        folder.refuse = "tasks-backup";
        prefs.backupDays(1);
        assertFalse(AutoBackup.runIfDue(c));
        assertNotNull(prefs.backupError());
        // and it waits before trying again
        folder.refuse = null;
        assertFalse(AutoBackup.runIfDue(c));
        assertTrue(folder.files.isEmpty());
    }

    @Test
    public void aBackupFolderFromAnotherPhone_isForgotten_ourOwnIsKept() {
        TestFolder folder = TestFolder.create("test.access");
        prefs.backupFolder(folder.tree().toString());
        assertTrue("no lasting access: forgotten", AutoBackup.forgetFolderWithoutAccess(c, prefs));
        assertNull(prefs.backupFolder());
        c.getContentResolver().takePersistableUriPermission(folder.tree(),
                Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        prefs.backupFolder(folder.tree().toString());
        assertFalse(AutoBackup.forgetFolderWithoutAccess(c, prefs));
        assertEquals(folder.tree().toString(), prefs.backupFolder());
    }

    @Test
    public void openingTheFilePicker_isNotLeavingTheApp() {
        ActivityController<io.github.tanay7.tasks.ui.SettingsActivity> ctl =
                Robolectric.buildActivity(io.github.tanay7.tasks.ui.SettingsActivity.class).setup();
        ctl.get().startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), 1);
        assertTrue(AutoBackup.awayOnPurpose);
        ctl.pause().stop().start();
        assertFalse("back in the app", AutoBackup.awayOnPurpose);
        ctl.get().startActivityForResult(new Intent(ctl.get(), io.github.tanay7.tasks.ui.SettingsActivity.class), 2);
        assertFalse("another screen of the app is not leaving it", AutoBackup.awayOnPurpose);
    }

    @Test
    public void leavingTheApp_backsUpWhenAskedTo() throws Exception {
        TestFolder folder = TestFolder.create("test.leave");
        prefs.backupFolder(folder.tree().toString());
        repo.addSamples();
        ActivityController<io.github.tanay7.tasks.ui.SettingsActivity> ctl =
                Robolectric.buildActivity(io.github.tanay7.tasks.ui.SettingsActivity.class).setup();
        ctl.pause().stop();
        Thread.sleep(300);
        assertTrue("off by default", folder.files.isEmpty());
        prefs.backupOnLeave(true);
        assertTrue(jobs().isEmpty());
        ctl.restart().resume().pause().stop();
        // as a job, so that Android lets a large backup finish
        assertEquals(1, jobs().size());
        assertEquals(BackupJob.class.getName(), jobs().get(0).getService().getClassName());
        BackupJob.run(c, jobs().get(0).getId());
        assertEquals(String.valueOf(prefs.backupError()), 1, folder.files.size());
        BackupJob.run(c, jobs().get(0).getId());
        assertEquals("nothing changed since", 1, folder.files.size());
    }

    private java.util.List<android.app.job.JobInfo> jobs() {
        return c.getSystemService(android.app.job.JobScheduler.class).getAllPendingJobs();
    }

    @Test
    public void aScheduledBackup_isAJobToo() {
        TestFolder folder = TestFolder.create("test.job");
        prefs.backupFolder(folder.tree().toString());
        prefs.backupDays(1);
        repo.addSamples();
        new AlarmReceiver().onReceive(c, new android.content.Intent(c, AlarmReceiver.class).setAction(AutoBackup.ACTION_BACKUP));
        assertEquals(1, jobs().size());
        BackupJob.run(c, jobs().get(0).getId());
        assertEquals(String.valueOf(prefs.backupError()), 1, folder.files.size());
        assertNull(prefs.backupUnfinished());
    }

    @Test
    public void aBackupCutOffWhenTheAppWasStopped_isDeleted() throws Exception {
        TestFolder folder = TestFolder.create("test.unfinished");
        prefs.backupFolder(folder.tree().toString());
        repo.addSamples();
        folder.put("tasks-backup-2026-11-01_090000.zip", new byte[]{1}, 0);
        folder.put("tasks-backup-2026-11-02_090000.zip", new byte[]{1}, 0);
        prefs.backupUnfinished(folder.doc("tasks-backup-2026-11-02_090000.zip").toString());
        AutoBackup.discardUnfinished(c);
        assertEquals(Collections.singletonList("tasks-backup-2026-11-02_090000.zip"), folder.deleted);
        assertNull(prefs.backupUnfinished());
        AutoBackup.discardUnfinished(c);
        assertEquals(1, folder.deleted.size());
    }
}
