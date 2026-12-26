package io.github.tanay7.tasks.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PushbackInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Full backups: a zip with a consistent copy of the whole SQLite database ("tasks.db"), every setting in
 * it, and the attached files, so one file brings back the tasks, the look and the behaviour. Files are
 * written and read as a stream: how big a backup can be depends on the free storage, not on the memory.
 * A restore has two steps. {@link #unpack} reads and checks all of it, next to the app's data;
 * {@link #restore} then puts it in place.
 */
public final class DbBackup {

    /** Held while the database is copied for a backup or replaced by a restore, so the two never overlap. */
    public static final Object SWAP = new Object();

    /** The table a backup carries its settings in (only in backup files, never in the app's own database). */
    static final String SETTINGS_TABLE = "backup_settings";
    static final String FORMAT = "task-tracker";

    private static final byte[] MAGIC = "SQLite format 3\u0000".getBytes(StandardCharsets.US_ASCII);
    private static final String[] TABLES = {"statuses", "projects", "tags", "tasks", "task_tags", "subtasks", "events"};
    /** In a .zip backup: the database, and the attached files under "attachments/". */
    static final String DB_ENTRY = "tasks.db", FILES = "attachments/";
    /** So much storage stays free while a backup is unpacked: a phone without any doesn't work well. */
    static long reserve = 50L * 1024 * 1024;

    private DbBackup() {}

    /** True when {@code head} starts like an SQLite database. */
    public static boolean looksLikeDatabase(byte[] head) {
        if (head == null || head.length < MAGIC.length) return false;
        for (int i = 0; i < MAGIC.length; i++) if (head[i] != MAGIC[i]) return false;
        return true;
    }

    /**
     * A copy of the database, made with {@code VACUUM INTO} (one consistent moment, also while the
     * app is writing), with the settings ({@link Prefs#backedUp}, the backup password too) in it.
     * Safe on any thread. The caller deletes it ({@link #deleteWithSidecars}).
     */
    static File export(Context c, Repo repo, Prefs prefs) throws IOException {
        File tmp = new File(c.getCacheDir(), "backup-" + RUN + "-" + NUMBER.incrementAndGet() + ".db");
        boolean made = false;
        try {
            synchronized (SWAP) {
                repo.db().execSQL("VACUUM INTO ?", new Object[]{tmp.getPath()});
            }
            SQLiteDatabase d = SQLiteDatabase.openDatabase(tmp.getPath(), null,
                    SQLiteDatabase.OPEN_READWRITE | SQLiteDatabase.NO_LOCALIZED_COLLATORS);
            try {
                d.execSQL("DROP TABLE IF EXISTS " + SETTINGS_TABLE);
                d.execSQL("CREATE TABLE " + SETTINGS_TABLE + "(key TEXT PRIMARY KEY, value TEXT NOT NULL)");
                d.beginTransaction();
                try {
                    put(d, "format", FORMAT);
                    put(d, "settings_version", String.valueOf(Prefs.SETTINGS_VERSION));
                    put(d, "made", String.valueOf(System.currentTimeMillis()));
                    for (Map.Entry<String, String> e : prefs.backedUp(true).entrySet()) put(d, "pref." + e.getKey(), e.getValue());
                    d.setTransactionSuccessful();
                } finally {
                    d.endTransaction();
                }
            } finally {
                d.close();
            }
            made = true;
            return tmp;
        } catch (android.database.SQLException e) {
            throw new IOException("Could not copy the database: " + e.getMessage(), e);
        } finally {
            if (!made) deleteWithSidecars(tmp);
        }
    }

    public static boolean looksLikeZip(byte[] head) {
        return head != null && head.length >= 4 && head[0] == 'P' && head[1] == 'K' && head[2] == 3 && head[3] == 4;
    }

    /** The first thing in it is a {. */
    private static boolean looksLikeJson(byte[] head) {
        String s = new String(head, StandardCharsets.UTF_8);
        return s.startsWith("\uFEFF") ? s.substring(1).trim().startsWith("{") : s.trim().startsWith("{");
    }

    /**
     * A full backup: a zip with the database and every setting ({@link #export}, "tasks.db") and
     * every attached file ("attachments/…"), encrypted when a backup password is set. Safe on any
     * thread.
     */
    public static void writeFull(Context c, Repo repo, Prefs prefs, OutputStream out) throws IOException {
        String password = prefs.backupPassword();
        File db = export(c, repo, prefs);
        try {
            if (password == null) {
                OutputStream b = new BufferedOutputStream(out, 1 << 16);
                zip(c, repo, db, b);
                b.flush();
            } else {
                Crypto.Sealer s = Crypto.seal(out, password);
                zip(c, repo, db, s);
                s.finish();
            }
        } catch (java.security.GeneralSecurityException e) {
            throw new IOException("Could not encrypt the backup", e);
        } finally {
            deleteWithSidecars(db);
        }
    }

    private static void zip(Context c, Repo repo, File db, OutputStream out) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(out);
        entry(zip, DB_ENTRY, db);
        // most of them are photos, which don't get smaller: not much time for trying
        zip.setLevel(Deflater.BEST_SPEED);
        for (String name : repo.attachmentFiles()) {
            File f = Attachments.file(c, name);
            if (f != null && f.isFile()) entry(zip, FILES + name, f);
        }
        zip.finish();
    }

    private static void entry(ZipOutputStream zip, String name, File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            zip.putNextEntry(new ZipEntry(name));
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) zip.write(buf, 0, n);
            zip.closeEntry();
        }
    }

    // ================================================================ reading a backup

    /** Thrown for a password-protected backup when no password is given. */
    public static final class Locked extends IOException {
    }

    /** Thrown when the storage would get full. */
    public static final class NoSpace extends IOException {
    }

    /** A backup that was read and checked, in a folder of its own. {@link #delete} it, restored or not. */
    public static final class Unpacked {
        private final File dir;
        /** One of the two: the database of a full backup, or a readable one. */
        private File db, json;
        /** Of a full backup. */
        private Info info;

        private Unpacked(File dir) {
            this.dir = dir;
        }

        /** With every setting, the backup password too. */
        public boolean full() {
            return db != null;
        }

        public void delete() {
            deleteAll(dir);
        }
    }

    /** Folders with this at the start of their name are in use; others were left by an app that was stopped. */
    private static final String RUN = java.util.UUID.randomUUID().toString();
    private static final java.util.concurrent.atomic.AtomicInteger NUMBER = new java.util.concurrent.atomic.AtomicInteger();

    /** Where backups are unpacked: on the same storage as the app's data, so that files only have to be moved. */
    static File folder(Context c) {
        return new File(c.getNoBackupFilesDir(), "restore");
    }

    /** Deletes what a backup or a restore left when the app was stopped in the middle. Safe on any thread. */
    public static void tidy(Context c) {
        File[] left = folder(c).listFiles();
        if (left != null) for (File f : left) if (!f.getName().startsWith(RUN)) deleteAll(f);
        left = c.getCacheDir().listFiles();
        if (left != null) for (File f : left) if (f.getName().matches("backup-.*\\.db.*") && !f.getName().contains(RUN)) deleteAll(f);
    }

    private static void deleteAll(File f) {
        File[] in = f.listFiles();
        if (in != null) for (File x : in) deleteAll(x);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    /** Throws {@link NoSpace} when a backup of that many bytes can't be unpacked. */
    public static void needSpace(Context c, long size) throws NoSpace {
        if (c.getNoBackupFilesDir().getUsableSpace() - reserve < size) throw new NoSpace();
    }

    /**
     * Reads any backup (.zip, .db or .json, password-protected or not) and checks that this version can
     * restore it. Nothing in the app changes. Slow: call on a background thread. Throws {@link Locked}
     * when it needs a password, a GeneralSecurityException when that is wrong, {@link Backup.NotABackup}
     * for any other file, and {@link NoSpace}.
     */
    public static Unpacked unpack(Context c, InputStream from, String password) throws IOException, java.security.GeneralSecurityException {
        Unpacked u = new Unpacked(new File(folder(c), RUN + "-" + NUMBER.incrementAndGet()));
        boolean ok = false;
        try {
            if (!u.dir.mkdirs()) throw new IOException("No folder to unpack it in");
            PushbackInputStream in = new PushbackInputStream(new BufferedInputStream(from, 1 << 16), MAGIC.length);
            byte[] head = peek(in);
            if (Crypto.isEncrypted(head)) {
                if (password == null) throw new Locked();
                in = new PushbackInputStream(Crypto.open(in, password), MAGIC.length);
                head = peek(in);
            }
            File db = new File(u.dir, DB_ENTRY);
            if (looksLikeZip(head)) {
                unzip(in, u.dir, db);
            } else if (looksLikeDatabase(head)) {
                copy(in, db, Long.MAX_VALUE);
            } else if (looksLikeJson(head)) {
                u.json = new File(u.dir, "backup.json");
                copy(in, u.json, Backup.MAX);
            } else {
                throw new Backup.NotABackup("another kind of file");
            }
            if (u.json == null) {
                u.info = check(db);
                // the settings go to the settings, not into the app's database
                SQLiteDatabase d = SQLiteDatabase.openDatabase(db.getPath(), null,
                        SQLiteDatabase.OPEN_READWRITE | SQLiteDatabase.NO_LOCALIZED_COLLATORS);
                try {
                    d.execSQL("DROP TABLE IF EXISTS " + SETTINGS_TABLE);
                } finally {
                    d.close();
                }
                u.db = db;
            }
            ok = true;
            return u;
        } finally {
            if (!ok) u.delete();
        }
    }

    private static byte[] peek(PushbackInputStream in) throws IOException {
        byte[] head = new byte[MAGIC.length];
        int size = 0, n;
        while (size < head.length && (n = in.read(head, size, head.length - size)) > 0) size += n;
        in.unread(head, 0, size);
        return java.util.Arrays.copyOf(head, size);
    }

    /** The database to {@code db}, and the attached files to their own folder in {@code dir}. */
    private static void unzip(InputStream in, File dir, File db) throws IOException {
        File files = new File(dir, FILES);
        if (!files.mkdirs()) throw new IOException("No folder to unpack it in");
        End end = new End(in);
        try {
            ZipInputStream zip = new ZipInputStream(end);
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                String name = e.getName();
                if (name.equals(DB_ENTRY)) {
                    copy(zip, db, Long.MAX_VALUE);
                } else if (name.startsWith(FILES) && Attachments.safeName(name.substring(FILES.length()))) {
                    copy(zip, new File(files, name.substring(FILES.length())), Long.MAX_VALUE);
                }
            }
            byte[] rest = new byte[1 << 13];
            //noinspection StatementWithEmptyBody
            while (end.read(rest, 0, rest.length) > 0) {
                // to the end of the file
            }
        } catch (ZipException | EOFException e) {
            throw new Backup.Damaged();
        }
        // cut off between two files, it would look like a backup with fewer files
        if (!end.complete()) throw new Backup.Damaged();
        if (!db.isFile()) throw new Backup.NotABackup("no database in the zip");
    }

    /** Remembers the end of what was read: that of a complete zip has the mark PK\5\6, at most 64 KB from the end. */
    private static final class End extends FilterInputStream {
        private static final int KEEP = 22 + 0xFFFF;
        private final byte[] last = new byte[2 * KEEP];
        private int size;

        End(InputStream in) {
            super(in);
        }

        @Override
        public int read() throws IOException {
            byte[] b = new byte[1];
            return read(b, 0, 1) < 0 ? -1 : b[0] & 0xFF;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            int n = super.read(b, off, Math.min(len, KEEP));
            if (n <= 0) return n;
            if (size + n > last.length) {
                System.arraycopy(last, size - KEEP, last, 0, KEEP);
                size = KEEP;
            }
            System.arraycopy(b, off, last, size, n);
            size += n;
            return n;
        }

        boolean complete() {
            for (int i = size - 22; i >= 0; i--) {
                if (last[i] == 'P' && last[i + 1] == 'K' && last[i + 2] == 5 && last[i + 3] == 6) return true;
            }
            return false;
        }
    }

    private static void copy(InputStream in, File to, long most) throws IOException {
        try (OutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[1 << 16];
            long done = 0, look = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                if (done >= look) {
                    // now and then
                    if (to.getUsableSpace() < reserve) throw new NoSpace();
                    look = done + (8 << 20);
                }
                done += n;
                if (done > most) throw new Backup.NotABackup("too big");
                out.write(buf, 0, n);
            }
        }
    }

    private static void put(SQLiteDatabase d, String key, String value) {
        ContentValues v = new ContentValues();
        v.put("key", key);
        v.put("value", value);
        d.insertWithOnConflict(SETTINGS_TABLE, null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** What a backup file holds, for the restore screen and its tests. */
    public static final class Info {
        public int tasks;
        /** The settings it carries ({@link Prefs#backedUp}), or null for a plain copy of the database. */
        public Map<String, String> settings;
        public long made;
    }

    /**
     * Checks that {@code f} is a Task Tracker database this version can open (not damaged, not
     * from a newer version, with its tables and at least one status) and reads what it holds.
     */
    public static Info check(File f) throws IOException {
        byte[] head = new byte[MAGIC.length];
        try (InputStream in = new FileInputStream(f)) {
            int n = 0;
            while (n < head.length) {
                int r = in.read(head, n, head.length - n);
                if (r < 0) break;
                n += r;
            }
        }
        if (!looksLikeDatabase(head)) throw new Backup.NotABackup("not a database");
        SQLiteDatabase d;
        try {
            d = SQLiteDatabase.openDatabase(f.getPath(), null,
                    SQLiteDatabase.OPEN_READWRITE | SQLiteDatabase.NO_LOCALIZED_COLLATORS);
        } catch (SQLiteException e) {
            throw new Backup.Damaged();
        }
        try {
            try (Cursor c = d.rawQuery("PRAGMA quick_check", null)) {
                if (!c.moveToFirst() || !"ok".equalsIgnoreCase(c.getString(0))) throw new Backup.Damaged();
            }
            int version = d.getVersion();
            if (version > Db.VERSION) throw new Backup.NewerBackup();
            for (String table : TABLES) {
                try (Cursor c = d.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", new String[]{table})) {
                    if (!c.moveToFirst()) throw new Backup.NotABackup("missing " + table);
                }
            }
            if (version < 1) throw new Backup.NotABackup("no version");
            Info info = new Info();
            try (Cursor c = d.rawQuery("SELECT COUNT(*) FROM statuses", null)) {
                if (!c.moveToFirst() || c.getInt(0) == 0) throw new Backup.NotABackup("no statuses");
            }
            try (Cursor c = d.rawQuery("SELECT COUNT(*) FROM tasks WHERE deleted=0", null)) {
                info.tasks = c.moveToFirst() ? c.getInt(0) : 0;
            }
            boolean hasSettings;
            try (Cursor c = d.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", new String[]{SETTINGS_TABLE})) {
                hasSettings = c.moveToFirst();
            }
            if (hasSettings) {
                Map<String, String> settings = new HashMap<>();
                try (Cursor c = d.rawQuery("SELECT key, value FROM " + SETTINGS_TABLE, null)) {
                    while (c.moveToNext()) {
                        String key = c.getString(0), value = c.getString(1);
                        if (key == null || value == null) continue;
                        if (key.startsWith("pref.")) settings.put(key.substring(5), value);
                        else if (key.equals("made")) info.made = parseLong(value);
                    }
                }
                info.settings = settings;
            }
            return info;
        } catch (android.database.SQLException e) {
            throw new Backup.Damaged();
        } finally {
            d.close();
        }
    }

    /**
     * Replaces the app's data with an unpacked backup: everything with a full one, all but the attached
     * files with a readable one. Quick, as its files are only moved. Call on the main thread (the screens
     * are told). Returns what the backup held.
     */
    public static Info restore(Context c, Repo repo, Prefs prefs, Unpacked u) throws IOException {
        if (u.json != null) {
            Info info = new Info();
            try (InputStream in = new FileInputStream(u.json)) {
                info.tasks = Backup.restore(repo, prefs, in);
            }
            return info;
        }
        // first the files: should one fail, the database is still the old one, and has all of its own
        File[] files = new File(u.dir, FILES).listFiles();
        if (files != null) {
            for (File f : files) {
                Files.move(f.toPath(), new File(Attachments.dir(c), f.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        synchronized (SWAP) {
            repo.replaceDatabase(u.db);
        }
        if (u.info.settings != null) prefs.restoreBackedUp(u.info.settings, true);
        Attachments.cleanup(c, repo, 0);
        return u.info;
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static void deleteWithSidecars(File f) {
        for (String suffix : new String[]{"", "-journal", "-wal", "-shm"}) {
            File x = new File(f.getPath() + suffix);
            if (x.exists()) //noinspection ResultOfMethodCallIgnored
                x.delete();
        }
    }
}
