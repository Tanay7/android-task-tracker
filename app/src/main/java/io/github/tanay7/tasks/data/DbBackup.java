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
    /** Refuse anything bigger: a picked video, not a backup. */
    public static final long MAX_SIZE = 64L * 1024 * 1024;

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
