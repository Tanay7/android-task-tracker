package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** Database-file backups: everything and every setting comes back; anything else is refused with nothing changed. */
@RunWith(RobolectricTestRunner.class)
public class DbBackupTest {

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
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private static List<String> titles(List<Model.Task> tasks) {
        List<String> out = new ArrayList<>();
        for (Model.Task t : tasks) out.add(t.title + "|" + t.statusId + "|" + t.due + "|" + t.priority + "|" + t.subDone + "/" + t.subTotal);
        Collections.sort(out);
        return out;
    }

    private long add(String title) {
        Model.Task t = new Model.Task();
        t.title = title;
        t.statusId = repo.todoStatus();
        repo.save(t, Collections.emptyList());
        for (Model.Task x : repo.tasks()) if (x.title.equals(title)) return x.id;
        throw new AssertionError(title);
    }

    @Test
    public void everythingAndEverySetting_comeBack() throws Exception {
        repo.addSamples();
        repo.delete(Collections.singletonList(repo.tasks().get(0).id));
        List<String> before = titles(repo.tasks());
        int trash = repo.trash().size(), statuses = repo.statuses().size(), tags = repo.tags().size();
        prefs.theme(Prefs.THEME_WALNUT);
        prefs.accent(7);
        prefs.font("inter");
        prefs.digest(true);
        prefs.digestTime(7 * 60 + 15);
        prefs.backupDays(7);
        prefs.backupKeep(5);
        prefs.backupPassword("hunter22");
        byte[] backup = DbBackup.export(c, repo, prefs);
        assertTrue(DbBackup.looksLikeDatabase(backup));

        // everything changes afterwards
        repo.deleteEverything();
        add("made after the backup");
        prefs.raw().edit().clear().commit();
        prefs.lastTab(3);

        final int[] told = {0};
        repo.addListener(() -> told[0]++);
        DbBackup.Info info = DbBackup.restore(c, repo, prefs, backup);
        assertEquals(before.size(), info.tasks);
        assertEquals(before, titles(repo.tasks()));
        assertEquals(trash, repo.trash().size());
        assertEquals(statuses, repo.statuses().size());
        assertEquals(tags, repo.tags().size());
        assertTrue("the screens were told", told[0] > 0);
        assertEquals(Prefs.THEME_WALNUT, prefs.theme());
        assertEquals(7, prefs.accent());
        assertEquals("inter", prefs.font());
        assertTrue(prefs.digest());
        assertEquals(7 * 60 + 15, prefs.digestTime());
        assertEquals(7, prefs.backupDays());
        assertEquals(5, prefs.backupKeep());
        assertEquals("a database backup carries the backup password", "hunter22", prefs.backupPassword());
        assertEquals("how things stand on this phone isn't touched", 3, prefs.lastTab());

        // the same Repo goes on working, and the settings table stays out of the app's database
        long id = add("after the restore");
        assertEquals("after the restore", repo.task(id).title);
        try (Cursor cur = repo.db().rawQuery("SELECT 1 FROM sqlite_master WHERE name=?", new String[]{DbBackup.SETTINGS_TABLE})) {
            assertFalse(cur.moveToFirst());
        }
    }

    @Test
    public void aBackupIsOneMoment_andLeavesTheAppsDatabaseAlone() throws Exception {
        repo.addSamples();
        File db = repo.databaseFile(), wal = new File(db.getPath() + "-wal");
        long size = db.length(), walSize = wal.length();
        byte[] backup = DbBackup.export(c, repo, prefs);
        assertEquals("nothing is written to the app's own database", size, db.length());
        assertEquals(walSize, wal.length());
        File f = new File(c.getCacheDir(), "check.db");
        Files.write(f.toPath(), backup);
        DbBackup.Info info = DbBackup.check(f);
        assertEquals(repo.tasks().size(), info.tasks);
        assertTrue(info.made > 0);
        assertTrue(info.settings != null);
        try (SQLiteDatabase d = SQLiteDatabase.openDatabase(f.getPath(), null, SQLiteDatabase.OPEN_READONLY)) {
            assertEquals("the schema version comes with it", Db.VERSION, d.getVersion());
        }
        assertEquals("no copies are left behind", 0, leftovers());
    }

    private int leftovers() {
        int n = 0;
        File[] files = c.getCacheDir().listFiles();
        if (files != null) for (File f : files) if (f.getName().startsWith("backup-") || f.getName().startsWith("restore-")) n++;
        return n;
    }

    @Test
    public void aPlainCopyOfTheDatabase_restores_andKeepsTheSettings() throws Exception {
        repo.addSamples();
        int n = repo.tasks().size();
        File copy = new File(c.getCacheDir(), "plain.db");
        repo.db().execSQL("VACUUM INTO ?", new Object[]{copy.getPath()});
        byte[] plain = Files.readAllBytes(copy.toPath());
        repo.deleteEverything();
        prefs.theme(Prefs.THEME_SEPIA);
        DbBackup.Info info = DbBackup.restore(c, repo, prefs, plain);
        assertNull("no settings in it", info.settings);
        assertEquals(n, repo.tasks().size());
        assertEquals(Prefs.THEME_SEPIA, prefs.theme());
    }

    @Test
    public void otherFiles_areRefused_andNothingChanges() throws Exception {
        repo.addSamples();
        List<String> before = titles(repo.tasks());
        prefs.theme(Prefs.THEME_DARK);

        List<byte[]> bad = new ArrayList<>();
        bad.add("not a database at all".getBytes(StandardCharsets.UTF_8));
        bad.add(new byte[0]);
        // an SQLite database of another app
        File other = new File(c.getCacheDir(), "other.db");
        try (SQLiteDatabase d = SQLiteDatabase.openOrCreateDatabase(other, null)) {
            d.execSQL("CREATE TABLE notes(id INTEGER PRIMARY KEY, text TEXT)");
            d.setVersion(4);
        }
        bad.add(Files.readAllBytes(other.toPath()));
        // a backup cut short
        byte[] good = DbBackup.export(c, repo, prefs);
        bad.add(java.util.Arrays.copyOf(good, good.length / 2));
        for (byte[] b : bad) {
            try {
                DbBackup.restore(c, repo, prefs, b);
                fail("restored a file that isn't a backup");
            } catch (java.io.IOException expected) {
                // refused
            }
            assertEquals(before, titles(repo.tasks()));
            assertEquals(Prefs.THEME_DARK, prefs.theme());
        }
        assertEquals(0, leftovers());
    }

    @Test
    public void aBackupFromANewerVersion_isRefused() throws Exception {
        repo.addSamples();
        File f = new File(c.getCacheDir(), "newer.db");
        Files.write(f.toPath(), DbBackup.export(c, repo, prefs));
        try (SQLiteDatabase d = SQLiteDatabase.openDatabase(f.getPath(), null, SQLiteDatabase.OPEN_READWRITE)) {
            d.setVersion(Db.VERSION + 1);
        }
        try {
            DbBackup.restore(c, repo, prefs, Files.readAllBytes(f.toPath()));
            fail();
        } catch (Backup.NewerBackup expected) {
            // "update the app first"
        }
    }

    @Test
    public void withAPassword_theFileIsEncrypted() throws Exception {
        repo.addSamples();
        prefs.backupPassword("open sesame");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        DbBackup.write(c, repo, prefs, out);
        byte[] sealed = out.toByteArray();
        assertTrue(Crypto.isEncrypted(sealed));
        assertFalse(DbBackup.looksLikeDatabase(sealed));
        byte[] plain = Crypto.decrypt(sealed, "open sesame");
        int n = repo.tasks().size();
        repo.deleteEverything();
        DbBackup.restore(c, repo, prefs, plain);
        assertEquals(n, repo.tasks().size());

        prefs.backupPassword(null);
        out.reset();
        DbBackup.write(c, repo, prefs, out);
        assertTrue("without a password: a plain database file", DbBackup.looksLikeDatabase(out.toByteArray()));
    }

    @Test
    public void jsonBackups_carryTheSettings_butNeverThePassword() throws Exception {
        repo.addSamples();
        prefs.theme(Prefs.THEME_MIDNIGHT);
        prefs.compact(true);
        prefs.backupPassword("keep me out");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Backup.write(repo, prefs, out);
        String json = new String(out.toByteArray(), StandardCharsets.UTF_8);
        assertFalse(json.contains("keep me out"));
        assertTrue(json.contains("\"settings\""));

        prefs.theme(Prefs.THEME_LIGHT);
        prefs.compact(false);
        prefs.backupPassword("the current one");
        Backup.restore(repo, prefs, new ByteArrayInputStream(out.toByteArray()));
        assertEquals(Prefs.THEME_MIDNIGHT, prefs.theme());
        assertTrue(prefs.compact());
        assertEquals("the password stays as it was", "the current one", prefs.backupPassword());

        // a JSON backup without settings (made before they were added) leaves them alone
        ByteArrayOutputStream old = new ByteArrayOutputStream();
        Backup.write(repo, old);
        prefs.theme(Prefs.THEME_BLACK);
        Backup.restore(repo, prefs, new ByteArrayInputStream(old.toByteArray()));
        assertEquals(Prefs.THEME_BLACK, prefs.theme());
    }

    @Test
    public void damagedSettings_areSkipped_notApplied() {
        prefs.theme(Prefs.THEME_DARK);
        prefs.startTab(2);
        Map<String, String> v = new HashMap<>();
        v.put("theme", "i:9999");          // out of range
        v.put("start_tab", "s:board");     // wrong type
        v.put("haptics", "b:maybe");       // not a yes/no
        v.put("accent", "i:12");           // fine
        v.put("digest_time", "i:notanumber");
        prefs.restoreBackedUp(v, false);
        assertEquals(Prefs.THEME_DARK, prefs.theme());
        assertEquals(2, prefs.startTab());
        assertEquals(12, prefs.accent());
        assertTrue("left at its default", prefs.haptics());
    }

    @Test
    public void theSettingsABackupCarries_roundTrip() {
        prefs.theme(Prefs.THEME_HIGH_CONTRAST);
        prefs.weekStartsSunday(true);
        prefs.font("lato");
        prefs.backupFolder("content://x/tree/y");
        prefs.backupPassword("pw123456");
        prefs.lastBackup(42);
        Map<String, String> all = prefs.backedUp(true), open = prefs.backedUp(false);
        assertTrue(all.containsKey("backup_password"));
        assertFalse(open.containsKey("backup_password"));
        assertFalse("how things stand isn't a setting to carry", all.containsKey("last_backup"));
        prefs.raw().edit().clear().commit();
        prefs.restoreBackedUp(all, true);
        assertEquals(Prefs.THEME_HIGH_CONTRAST, prefs.theme());
        assertTrue(prefs.weekStartsSunday());
        assertEquals("lato", prefs.font());
        assertEquals("content://x/tree/y", prefs.backupFolder());
        assertEquals("pw123456", prefs.backupPassword());
        assertEquals(0, prefs.lastBackup());
        assertArrayEquals(all.keySet().toArray(), prefs.backedUp(true).keySet().toArray());
    }
}
