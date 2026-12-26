package io.github.tanay7.tasks.data;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.webkit.MimeTypeMap;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

/** Attached photos and files: kept by the app, copied with a task, deleted with it, and in full backups. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AttachmentsTest {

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
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("txt", "text/plain");
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("pdf", "application/pdf");
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private long add(String title) {
        Model.Task t = new Model.Task();
        t.title = title;
        t.statusId = repo.todoStatus();
        repo.save(t, Collections.emptyList());
        for (Model.Task x : repo.tasks()) if (x.title.equals(title)) return x.id;
        throw new AssertionError(title);
    }

    private File photo(int w, int h) throws Exception {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.eraseColor(Color.rgb(30, 120, 200));
        File f = new File(c.getCacheDir(), "camera.jpg");
        try (FileOutputStream out = new FileOutputStream(f)) {
            b.compress(Bitmap.CompressFormat.JPEG, 90, out);
        }
        return f;
    }

    private File text(String name, String content) throws Exception {
        File f = new File(c.getCacheDir(), name);
        Files.write(f.toPath(), content.getBytes(StandardCharsets.UTF_8));
        return f;
    }

    private Model.Attachment attach(long taskId, File src, String name, String mime) throws Exception {
        Model.Attachment a = Attachments.importFile(c, src, name, mime);
        a.taskId = taskId;
        repo.addAttachment(a);
        return a;
    }

    @Test
    public void aBigPhotoIsMadeSmaller() throws Exception {
        Model.Attachment a = Attachments.importFile(c, photo(4000, 3000), "IMG_1234.jpg", "image/jpeg");
        assertEquals("image/jpeg", a.mime);
        assertEquals("IMG_1234.jpg", a.name);
        assertTrue(a.file.endsWith(".jpg"));
        assertTrue(Attachments.safeName(a.file));
        File kept = Attachments.file(c, a.file);
        assertTrue(kept.isFile());
        assertEquals(kept.length(), a.size);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(kept.getPath(), o);
        assertEquals(Attachments.MAX_SIDE, o.outWidth);
        assertEquals(1536, o.outHeight);
        assertTrue(Attachments.thumbnail(c, a, 96).getHeight() >= 96);
    }

    @Test
    public void otherFilesAreKeptAsTheyAre() throws Exception {
        Model.Attachment a = Attachments.importFile(c, text("x", "Gate B12, seat 14A"), "boarding pass.txt", null);
        assertEquals("boarding pass.txt", a.name);
        assertEquals("text/plain", a.mime);
        assertFalse(a.isImage());
        assertTrue(a.file.endsWith(".txt"));
        assertEquals("Gate B12, seat 14A", new String(Files.readAllBytes(Attachments.file(c, a.file).toPath()), StandardCharsets.UTF_8));
    }

    @Test
    public void aFileOverTheLimitIsRefused() throws Exception {
        File big = new File(c.getCacheDir(), "big.bin");
        try (RandomAccessFile r = new RandomAccessFile(big, "rw")) {
            r.setLength(Attachments.MAX_FILE + 1);
        }
        try {
            Attachments.importFile(c, big, "big.bin", null);
            fail();
        } catch (Attachments.TooLarge expected) {
            // refused
        }
        String[] left = Attachments.dir(c).list();
        assertEquals(0, left == null ? 0 : left.length);
    }

    @Test
    public void onlyNamesTheAppMakesArePaths() {
        assertTrue(Attachments.safeName("0b7e-1.jpg"));
        assertFalse(Attachments.safeName("../tasks.db"));
        assertFalse(Attachments.safeName("a/b.jpg"));
        assertFalse(Attachments.safeName(".hidden"));
        assertFalse(Attachments.safeName(""));
        assertEquals(null, Attachments.file(c, "../../databases/tasks.db"));
    }

    @Test
    public void attachmentsGoWithTheirTask() throws Exception {
        long id = add("Trip");
        Model.Attachment pic = attach(id, photo(800, 600), "map.jpg", "image/jpeg");
        Model.Attachment doc = attach(id, text("t", "ticket"), "ticket.pdf", "application/pdf");
        assertEquals(2, repo.task(id).attachments);
        assertEquals(2, repo.attachments(id).size());
        for (Model.Task t : repo.tasks()) if (t.id == id) assertEquals(2, t.attachments);

        // a duplicate has copies of its own
        long copy = repo.duplicate(id);
        List<Model.Attachment> copies = repo.attachments(copy);
        assertEquals(2, copies.size());
        for (Model.Attachment a : copies) {
            assertNotEquals(pic.file, a.file);
            assertNotEquals(doc.file, a.file);
            assertTrue(Attachments.file(c, a.file).isFile());
        }

        // removing one deletes its file
        repo.deleteAttachment(doc);
        assertFalse(Attachments.file(c, doc.file).exists());
        assertEquals(1, repo.attachments(id).size());

        // in the trash the files stay; deleted for good, they go
        repo.delete(Collections.singletonList(id));
        assertTrue(Attachments.file(c, pic.file).isFile());
        repo.purge(Collections.singletonList(id));
        assertFalse(Attachments.file(c, pic.file).exists());
        assertEquals(0, repo.attachments(id).size());
        assertTrue(Attachments.file(c, copies.get(0).file).isFile());

        repo.deleteEverything();
        String[] left = Attachments.dir(c).list();
        assertEquals(0, left == null ? 0 : left.length);
    }

    @Test
    public void aFullBackupBringsBackTheFiles() throws Exception {
        long id = add("Receipts");
        Model.Attachment pic = attach(id, photo(640, 480), "receipt.jpg", "image/jpeg");
        Model.Attachment doc = attach(id, text("i", "invoice 42"), "invoice.txt", "text/plain");
        byte[] picBytes = Files.readAllBytes(Attachments.file(c, pic.file).toPath());
        prefs.weekStartsSunday(true);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        DbBackup.writeFull(c, repo, prefs, out);
        byte[] zip = out.toByteArray();
        assertTrue(DbBackup.looksLikeZip(zip));
        assertFalse(DbBackup.looksLikeDatabase(zip));

        repo.deleteEverything();
        prefs.weekStartsSunday(false);
        assertEquals(0, repo.tasks().size());

        DbBackup.Info info = Backups.restore(c, repo, prefs, zip);
        assertEquals(1, info.tasks);
        Model.Task back = repo.tasks().get(0);
        assertEquals("Receipts", back.title);
        assertEquals(2, back.attachments);
        List<Model.Attachment> atts = repo.attachments(back.id);
        assertEquals("receipt.jpg", atts.get(0).name);
        assertArrayEquals(picBytes, Files.readAllBytes(Attachments.file(c, atts.get(0).file).toPath()));
        assertEquals("invoice 42", new String(Files.readAllBytes(Attachments.file(c, atts.get(1).file).toPath()), StandardCharsets.UTF_8));
        assertEquals(doc.file, atts.get(1).file);
        assertTrue(prefs.weekStartsSunday());
    }

    @Test
    public void aFullBackupWithAPasswordIsEncrypted() throws Exception {
        long id = add("Secret");
        attach(id, text("s", "plans"), "plans.txt", "text/plain");
        prefs.backupPassword("open sesame");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        DbBackup.writeFull(c, repo, prefs, out);
        assertTrue(Crypto.isEncrypted(out.toByteArray()));
        byte[] zip = Backups.decrypt(out.toByteArray(), "open sesame");
        assertTrue(DbBackup.looksLikeZip(zip));
        repo.deleteEverything();
        Backups.restore(c, repo, prefs, zip);
        assertEquals(1, repo.attachments(repo.tasks().get(0).id).size());
    }

    @Test
    public void aBackupFromBeforeAttachmentsStillRestores() throws Exception {
        add("Old task");
        byte[] db = Backups.db(c, repo, prefs);
        // make it look like version 1: no attachments table yet
        File f = new File(c.getCacheDir(), "v1.db");
        Files.write(f.toPath(), db);
        SQLiteDatabase old = SQLiteDatabase.openDatabase(f.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
        old.execSQL("DROP TABLE attachments");
        old.setVersion(1);
        old.close();
        byte[] v1 = Files.readAllBytes(f.toPath());

        repo.deleteEverything();
        Backups.restore(c, repo, prefs, v1);
        Model.Task t = repo.tasks().get(0);
        assertEquals("Old task", t.title);
        assertEquals(0, t.attachments);
        attach(t.id, text("n", "new"), "new.txt", "text/plain");
        assertEquals(1, repo.attachments(t.id).size());
    }

    @Test
    public void aBackupCannotWriteOutsideTheAttachments() throws Exception {
        add("Task");
        byte[] db = Backups.db(c, repo, prefs);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            z.putNextEntry(new ZipEntry("tasks.db"));
            z.write(db);
            z.putNextEntry(new ZipEntry("attachments/../../shared_prefs/evil.xml"));
            z.write("x".getBytes(StandardCharsets.UTF_8));
            z.putNextEntry(new ZipEntry("../evil.txt"));
            z.write("x".getBytes(StandardCharsets.UTF_8));
        }
        Backups.restore(c, repo, prefs, out.toByteArray());
        assertEquals(1, repo.tasks().size());
        assertFalse(new File(c.getFilesDir().getParentFile(), "shared_prefs/evil.xml").exists());
        assertFalse(new File(c.getFilesDir(), "evil.txt").exists());
        assertFalse(new File(c.getFilesDir().getParentFile(), "evil.txt").exists());
    }

    @Test
    public void aZipWithoutTheDatabaseIsRefused() throws Exception {
        long id = add("Keep me");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            z.putNextEntry(new ZipEntry("photos/cat.jpg"));
            z.write(new byte[]{1, 2, 3});
        }
        try {
            Backups.restore(c, repo, prefs, out.toByteArray());
            fail();
        } catch (Backup.NotABackup expected) {
            // nothing changed
        }
        assertEquals("Keep me", repo.task(id).title);
    }

    @Test
    public void filesNoAttachmentUsesAreCleanedUp() throws Exception {
        long id = add("Task");
        Model.Attachment kept = attach(id, text("k", "kept"), "kept.txt", "text/plain");
        Model.Attachment stray = Attachments.importFile(c, text("s", "stray"), "stray.txt", "text/plain");
        // just made: an editor may still add it
        assertEquals(0, Attachments.cleanup(c, repo, 60_000));
        assertTrue(Attachments.file(c, stray.file).isFile());
        assertTrue(Attachments.file(c, stray.file).setLastModified(System.currentTimeMillis() - 120_000));
        assertEquals(1, Attachments.cleanup(c, repo, 60_000));
        assertFalse(Attachments.file(c, stray.file).exists());
        assertTrue(Attachments.file(c, kept.file).isFile());
    }

    /** A file of that size attached to the task, which can't be made smaller by a zip. */
    private File attachRandom(long task, int size, int seed) throws Exception {
        java.util.Random r = new java.util.Random(seed);
        File f = new File(c.getCacheDir(), "random.bin");
        byte[] b = new byte[1 << 20];
        try (FileOutputStream out = new FileOutputStream(f)) {
            for (int left = size; left > 0; left -= b.length) {
                r.nextBytes(b);
                out.write(b, 0, Math.min(left, b.length));
            }
        }
        return Attachments.file(c, attach(task, f, "file" + seed + ".bin", "application/octet-stream").file);
    }

    private static String sum(File f) throws Exception {
        java.security.MessageDigest d = java.security.MessageDigest.getInstance("SHA-256");
        try (java.io.InputStream in = new java.io.FileInputStream(f)) {
            byte[] b = new byte[1 << 16];
            int n;
            while ((n = in.read(b)) > 0) d.update(b, 0, n);
        }
        return new java.math.BigInteger(1, d.digest()).toString(16);
    }

    private int unpacked() {
        String[] left = DbBackup.folder(c).list();
        return left == null ? 0 : left.length;
    }

    @Test
    public void aBackupOfMoreThan200Mb_comesBack_withAndWithoutAPassword() throws Exception {
        long id = add("Many files");
        java.util.Map<String, String> sums = new java.util.TreeMap<>();
        for (int i = 0; i < 9; i++) {
            File f = attachRandom(id, 24 << 20, i);
            sums.put(f.getName(), sum(f));
        }
        for (String password : new String[]{null, "open sesame"}) {
            prefs.backupPassword(password);
            File backup = new File(c.getCacheDir(), "big");
            try (FileOutputStream out = new FileOutputStream(backup)) {
                DbBackup.writeFull(c, repo, prefs, out);
            }
            assertTrue("more than 200 MB", backup.length() > 200L << 20);
            repo.deleteEverything();
            assertEquals(0, Attachments.dir(c).list().length);
            try (java.io.InputStream in = new java.io.FileInputStream(backup)) {
                assertEquals(1, Backups.restore(c, repo, prefs, in, password).tasks);
            }
            assertTrue(backup.delete());
            java.util.Map<String, String> back = new java.util.TreeMap<>();
            for (File f : Attachments.dir(c).listFiles()) back.put(f.getName(), sum(f));
            assertEquals(sums, back);
            assertEquals(9, repo.attachments(repo.tasks().get(0).id).size());
        }
        assertEquals("nothing left behind", 0, unpacked());
    }

    @Test
    public void aProtectedBackupFromVersion2_2_comesBack() throws Exception {
        long id = add("Old one");
        attach(id, text("s", "plans"), "plans.txt", "text/plain");
        byte[] file = Backups.encryptOld(Backups.full(c, repo, prefs), "open sesame");
        repo.deleteEverything();
        Backups.restore(c, repo, prefs, new java.io.ByteArrayInputStream(file), "open sesame");
        assertEquals(1, repo.attachments(repo.tasks().get(0).id).size());
    }

    /** Refused with nothing changed and nothing left behind. */
    private void refused(String what, byte[] file, String password, Class<? extends Exception> why) throws Exception {
        List<Model.Task> tasks = repo.tasks();
        String[] files = Attachments.dir(c).list();
        try {
            Backups.restore(c, repo, prefs, new java.io.ByteArrayInputStream(file), password);
            fail(what);
        } catch (Exception e) {
            assertTrue(what + ": " + e, why.isInstance(e));
        }
        assertEquals(tasks.size(), repo.tasks().size());
        assertEquals(tasks.get(0).title, repo.tasks().get(0).title);
        assertEquals(new java.util.TreeSet<>(java.util.Arrays.asList(files)),
                new java.util.TreeSet<>(java.util.Arrays.asList(Attachments.dir(c).list())));
        assertEquals(what, 0, unpacked());
    }

    @Test
    public void anIncompleteBackup_isRefused_andNothingChanges() throws Exception {
        long id = add("In the backup");
        attach(id, text("a", "first"), "first.txt", "text/plain");
        attachRandom(id, 300_000, 1);
        byte[] zip = Backups.full(c, repo, prefs);
        prefs.backupPassword("open sesame");
        byte[] locked = Backups.full(c, repo, prefs);
        prefs.backupPassword(null);
        repo.deleteEverything();
        attach(add("On the phone"), text("b", "mine"), "mine.txt", "text/plain");

        // cut off in the list at the end (every file is there), between two files, and in the middle of one
        int list = lastIndexOf(zip, new byte[]{'P', 'K', 5, 6}), second = secondFile(zip);
        for (int size : new int[]{list, list - 40, second, second + 10, zip.length / 2, 100}) {
            refused("a zip of " + size + " bytes", java.util.Arrays.copyOf(zip, size), null, Backup.Damaged.class);
        }
        byte[] changed = zip.clone();
        changed[zip.length / 2] ^= 1;
        refused("a changed file", changed, null, Backup.Damaged.class);
        refused("a protected backup cut short", java.util.Arrays.copyOf(locked, locked.length - 1000), "open sesame", Backup.Damaged.class);
        refused("the wrong password", locked, "open sesame!", java.security.GeneralSecurityException.class);
        refused("no password", locked, null, DbBackup.Locked.class);

        Backups.restore(c, repo, prefs, new java.io.ByteArrayInputStream(locked), "open sesame");
        assertEquals("In the backup", repo.tasks().get(0).title);
    }

    private static int lastIndexOf(byte[] in, byte[] what) {
        for (int i = in.length - what.length; i >= 0; i--) {
            if (java.util.Arrays.equals(java.util.Arrays.copyOfRange(in, i, i + what.length), what)) return i;
        }
        throw new AssertionError();
    }

    /** Where the second file in a zip starts. */
    private static int secondFile(byte[] zip) {
        for (int i = 4; i < zip.length; i++) if (zip[i] == 'P' && zip[i + 1] == 'K' && zip[i + 2] == 3 && zip[i + 3] == 4) return i;
        throw new AssertionError();
    }

    @Test
    public void aFullPhone_isNoticed_beforeAnythingChanges() throws Exception {
        long id = add("Task");
        attach(id, text("a", "text"), "a.txt", "text/plain");
        byte[] zip = Backups.full(c, repo, prefs);
        long before = DbBackup.reserve;
        DbBackup.reserve = Long.MAX_VALUE / 2;
        try {
            refused("no space", zip, null, DbBackup.NoSpace.class);
        } finally {
            DbBackup.reserve = before;
        }
        DbBackup.needSpace(c, 1);
        try {
            DbBackup.needSpace(c, Long.MAX_VALUE / 2);
            fail();
        } catch (DbBackup.NoSpace expected) {
            // too large for the phone
        }
    }

    @Test
    public void whatAStoppedRestoreLeft_isDeletedAtTheNextStart() throws Exception {
        add("Task");
        File left = new File(DbBackup.folder(c), "before-1/attachments");
        assertTrue(left.mkdirs());
        Files.write(new File(left, "x.jpg").toPath(), new byte[10]);
        File copy = new File(c.getCacheDir(), "backup-before-1.db");
        Files.write(copy.toPath(), new byte[10]);
        DbBackup.Unpacked inUse = DbBackup.unpack(c, new java.io.ByteArrayInputStream(Backups.full(c, repo, prefs)), null);
        DbBackup.tidy(c);
        assertFalse(copy.exists());
        assertEquals("only the one in use stays", 1, unpacked());
        assertEquals(1, DbBackup.restore(c, repo, prefs, inUse).tasks);
        inUse.delete();
        assertEquals(0, unpacked());
    }
}
