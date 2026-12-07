package io.github.tanay7.tasks.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

/**
 * Database-file backups: a consistent copy of the whole SQLite database ("tasks.db") with every
 * setting in it, so one file brings back the tasks, the look and the behaviour. Restoring checks
 * the file before anything is replaced.
 */
public final class DbBackup {

    /** Held while the database is copied for a backup or replaced by a restore, so the two never overlap. */
    public static final Object SWAP = new Object();

    /** The table a backup carries its settings in (only in backup files, never in the app's own database). */
    static final String SETTINGS_TABLE = "backup_settings";
    static final String FORMAT = "task-tracker";

    private static final byte[] MAGIC = "SQLite format 3\u0000".getBytes(StandardCharsets.US_ASCII);
    private static final String[] TABLES = {"statuses", "projects", "tags", "tasks", "task_tags", "subtasks", "events"};
    /** Refuse a backup file bigger than this (a picked video, not a backup). */
    public static final long MAX_SIZE = 200L * 1024 * 1024;
    /** The largest database inside a backup. */
    private static final long MAX_DB = 64L * 1024 * 1024;
    /** In a .zip backup: the database, and the attached files under "attachments/". */
    static final String DB_ENTRY = "tasks.db", FILES = "attachments/";
    /** Refuse to unpack more than this (a damaged or hostile file). */
    private static final long MAX_UNPACKED = 1L << 30;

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
     * Safe on any thread.
     */
    public static byte[] export(Context c, Repo repo, Prefs prefs) throws IOException {
        File tmp = new File(c.getCacheDir(), "backup-" + System.nanoTime() + ".db");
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
            return Files.readAllBytes(tmp.toPath());
        } catch (android.database.SQLException e) {
            throw new IOException("Could not copy the database: " + e.getMessage(), e);
        } finally {
            deleteWithSidecars(tmp);
        }
    }

    /** {@link #export}, encrypted when a backup password is set, written to {@code out}. */
    public static void write(Context c, Repo repo, Prefs prefs, OutputStream out) throws IOException {
        byte[] data = export(c, repo, prefs);
        String password = prefs.backupPassword();
        if (password != null) {
            try {
                data = Crypto.encrypt(data, password);
            } catch (java.security.GeneralSecurityException e) {
                throw new IOException("Could not encrypt the backup", e);
            }
        }
        out.write(data);
        out.flush();
    }

    public static boolean looksLikeZip(byte[] head) {
        return head != null && head.length >= 4 && head[0] == 'P' && head[1] == 'K' && head[2] == 3 && head[3] == 4;
    }

    /**
     * A full backup: a zip with the database and every setting ({@link #export}, "tasks.db") and
     * every attached file ("attachments/…"), encrypted when a backup password is set. Safe on any
     * thread.
     */
    public static void writeFull(Context c, Repo repo, Prefs prefs, OutputStream out) throws IOException {
        String password = prefs.backupPassword();
        if (password == null) {
            zip(c, repo, prefs, out);
        } else {
            java.io.ByteArrayOutputStream plain = new java.io.ByteArrayOutputStream();
            zip(c, repo, prefs, plain);
            try {
                out.write(Crypto.encrypt(plain.toByteArray(), password));
            } catch (java.security.GeneralSecurityException e) {
                throw new IOException("Could not encrypt the backup", e);
            }
        }
        out.flush();
    }

    private static void zip(Context c, Repo repo, Prefs prefs, OutputStream out) throws IOException {
        byte[] db = export(c, repo, prefs);
        java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(out);
        zip.putNextEntry(new java.util.zip.ZipEntry(DB_ENTRY));
        zip.write(db);
        zip.closeEntry();
        for (String name : repo.attachmentFiles()) {
            File f = Attachments.file(c, name);
            if (f == null || !f.isFile()) continue;
            zip.putNextEntry(new java.util.zip.ZipEntry(FILES + name));
            try (InputStream in = new FileInputStream(f)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) zip.write(buf, 0, n);
            }
            zip.closeEntry();
        }
        zip.finish();
    }

    /**
     * Restores a full backup: the database (checked first, as for a .db file), then its attached
     * files. Files of the replaced tasks go. Call on the main thread.
     */
    public static Info restoreZip(Context c, Repo repo, Prefs prefs, byte[] data) throws IOException {
        byte[] db = null;
        try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(data))) {
            java.util.zip.ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if (!DB_ENTRY.equals(e.getName())) continue;
                java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
                copyLimited(zip, b, MAX_DB);
                db = b.toByteArray();
                break;
            }
        }
        if (db == null) throw new Backup.NotABackup("no database in the zip");
        Info info = restore(c, repo, prefs, db);
        File dir = Attachments.dir(c);
        long total = 0;
        try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(data))) {
            java.util.zip.ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                String name = e.getName();
                if (e.isDirectory() || !name.startsWith(FILES)) continue;
                name = name.substring(FILES.length());
                if (!Attachments.safeName(name)) continue;
                try (OutputStream out = new FileOutputStream(new File(dir, name))) {
                    total += copyLimited(zip, out, MAX_UNPACKED - total);
                }
            }
        }
        Attachments.cleanup(c, repo, 0);
        return info;
    }

    private static long copyLimited(InputStream in, OutputStream out, long limit) throws IOException {
        byte[] buf = new byte[16384];
        long done = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            done += n;
            if (done > limit) throw new Backup.NotABackup("too big");
            out.write(buf, 0, n);
        }
        return done;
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
            throw new Backup.NotABackup("damaged");
        }
        try {
            try (Cursor c = d.rawQuery("PRAGMA quick_check", null)) {
                if (!c.moveToFirst() || !"ok".equalsIgnoreCase(c.getString(0))) throw new Backup.NotABackup("damaged");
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
            throw new Backup.NotABackup("damaged");
        } finally {
            d.close();
        }
    }

    /**
     * Replaces the app's data and settings with a database backup (already decrypted). Nothing
     * changes when the file is not a Task Tracker database this version can open. Call on the
     * main thread (the screens are told). Returns what the backup held.
     */
    public static Info restore(Context c, Repo repo, Prefs prefs, byte[] data) throws IOException {
        if (data.length > MAX_SIZE) throw new Backup.NotABackup("too big");
        File tmp = new File(c.getCacheDir(), "restore-" + System.nanoTime() + ".db");
        try {
            try (OutputStream out = new FileOutputStream(tmp)) {
                out.write(data);
            }
            Info info = check(tmp);
            SQLiteDatabase d = SQLiteDatabase.openDatabase(tmp.getPath(), null,
                    SQLiteDatabase.OPEN_READWRITE | SQLiteDatabase.NO_LOCALIZED_COLLATORS);
            try {
                // the settings go to the settings, not into the app's database
                d.execSQL("DROP TABLE IF EXISTS " + SETTINGS_TABLE);
            } finally {
                d.close();
            }
            synchronized (SWAP) {
                repo.replaceDatabase(tmp);
            }
            if (info.settings != null) prefs.restoreBackedUp(info.settings, true);
            Attachments.cleanup(c, repo, 0);
            return info;
        } finally {
            deleteWithSidecars(tmp);
        }
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static void deleteWithSidecars(File f) {
        for (String suffix : new String[]{"", "-journal", "-wal", "-shm"}) {
            File x = new File(f.getPath() + suffix);
            if (x.exists()) //noinspection ResultOfMethodCallIgnored
                x.delete();
        }
    }
}
