package io.github.tanay7.tasks.system;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.DbBackup;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/**
 * Automatic backups: "tasks-backup-2026-12-03_143005.zip" (the database, every setting and every
 * attached file; ".zip.enc" with a password; ".db" before 1.2) in the
 * folder the user picked, on schedule (daily, weekly or monthly) and, when chosen, each time the
 * app is left with something changed. The folder keeps the latest backups, as many as chosen
 * ({@link Prefs#backupKeep}, 3 at first); backups saved there by hand are never deleted. A new
 * installation with no tasks or notes never pushes the backups out. Also lists a folder's backups for the
 * restore screen.
 */
public final class AutoBackup {

    public static final String PREFIX = "tasks-backup-";
    static final String ACTION_BACKUP = "io.github.tanay7.tasks.BACKUP";
    private static final long HOUR = 3_600_000L, DAY = 24 * HOUR;
    /** After a failed automatic backup, wait this long before the next try. */
    static final long RETRY = 6 * HOUR;

    /** Held while a backup is made, so two never run at once. */
    public static final Object RUN = new Object();

    /** True while the app has opened another app for a result (a file picker): that isn't leaving it. */
    public static volatile boolean awayOnPurpose;

    private AutoBackup() {}

    public static boolean isDue(Prefs prefs, long now) {
        int days = prefs.backupDays();
        return days > 0 && prefs.backupFolder() != null && now - prefs.lastBackup() >= days * DAY - HOUR;
    }

    /** Runs a backup when one is due; returns true when a file was written. Safe to call often, on any thread. */
    public static boolean runIfDue(Context c) {
        synchronized (RUN) {
            Prefs prefs = new Prefs(c);
            long now = System.currentTimeMillis();
            if (!isDue(prefs, now)) return false;
            // after a failure, not again for a while (the folder may be back later)
            if (prefs.backupError() != null && now - prefs.backupAttempt() < RETRY) return false;
            return attempt(c, prefs);
        }
    }

    /**
     * The app has just been left: backs up in the background when "Back up every time you leave
     * the app" is on, a folder is chosen and the app wasn't only opening a file picker.
     */
    public static void onLeave(Context c) {
        Prefs prefs = new Prefs(c);
        if (awayOnPurpose || !prefs.backupOnLeave() || prefs.backupFolder() == null) return;
        BackupJob.start(c, BackupJob.LEFT);
    }

    /** Backs up when the tasks or the settings changed since the last backup; returns true when a file was written. */
    public static boolean runIfChanged(Context c) {
        synchronized (RUN) {
            Prefs prefs = new Prefs(c);
            if (prefs.backupFolder() == null || fingerprint(c, prefs).equals(prefs.backupFingerprint())) return false;
            return attempt(c, prefs);
        }
    }

    private static boolean attempt(Context c, Prefs prefs) {
        prefs.backupAttempt(System.currentTimeMillis());
        try {
            runNow(c);
            return true;
        } catch (Exception e) {
            // the folder was deleted, its permission taken back, the storage is full: shown on the
            // Backup screen, and as a notification when a scheduled backup fails
            prefs.backupError(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            return false;
        }
    }

    /** Backs up to the folder now. Throws when there is no folder or it can't be written. */
    public static void runNow(Context c) throws Exception {
        synchronized (RUN) {
            Prefs prefs = new Prefs(c);
            String folder = prefs.backupFolder();
            if (folder == null) throw new IllegalStateException(c.getString(R.string.backup_no_folder));
            Uri tree = Uri.parse(folder);
            ContentResolver cr = c.getContentResolver();
            discardUnfinished(c);
            Repo repo = Repo.get(c);
            // a new installation, before its backup is restored, must not push the backups out of the folder
            if (repo.isEmpty() && !backups(cr, tree).isEmpty()) {
                throw new IllegalStateException(c.getString(R.string.backup_nothing_yet));
            }
            String name = PREFIX + stamp(LocalDateTime.now()) + ".zip" + (prefs.backupPassword() != null ? ".enc" : "");
            Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
            Uri doc = DocumentsContract.createDocument(cr, parent, "application/octet-stream", name);
            if (doc != null) prefs.backupUnfinished(doc.toString());
            try {
                write(cr, doc, out -> DbBackup.writeFull(c, repo, prefs, out));
            } finally {
                prefs.backupUnfinished(null);
            }
            prefs.lastBackup(System.currentTimeMillis());
            prefs.backupError(null);
            prefs.backupFingerprint(fingerprint(c, prefs));
            prune(cr, tree, prefs.backupKeep());
        }
    }

    /** Writes a backup file. */
    interface Content {
        void writeTo(OutputStream out) throws Exception;
    }

    /**
     * Writes {@code content} into the new file {@code doc}. When that fails part way (the folder
     * went, the storage is full), the half-written file is deleted, so that it never stands in the
     * folder as a backup.
     */
    static void write(ContentResolver cr, Uri doc, Content content) throws Exception {
        if (doc == null) throw new IllegalStateException("Cannot create the backup file");
        try (OutputStream out = cr.openOutputStream(doc, "w")) {
            if (out == null) throw new IllegalStateException("Cannot write the backup file");
            content.writeTo(out);
        } catch (Exception e) {
            discard(cr, doc);
            throw e;
        }
    }

    /** Deletes a half-written backup. */
    public static void discard(ContentResolver cr, Uri doc) {
        try {
            DocumentsContract.deleteDocument(cr, doc);
        } catch (Exception ignored) {
            // best effort: the error is reported anyway, and a restore refuses the file
        }
    }

    /** Deletes the backup that was being written when Android stopped the app. Safe on any thread. */
    public static void discardUnfinished(Context c) {
        synchronized (RUN) {
            Prefs prefs = new Prefs(c);
            String doc = prefs.backupUnfinished();
            if (doc == null) return;
            discard(c.getContentResolver(), Uri.parse(doc));
            prefs.backupUnfinished(null);
        }
    }

    /**
     * After a restore: Android gives each installation of the app its own access to folders, so
     * the backup folder from a backup is only kept where this installation may still write to it
     * (the same phone). Returns true when it was forgotten.
     */
    public static boolean forgetFolderWithoutAccess(Context c, Prefs prefs) {
        String folder = prefs.backupFolder();
        if (folder == null) return false;
        for (UriPermission p : c.getContentResolver().getPersistedUriPermissions()) {
            if (p.isWritePermission() && p.getUri().toString().equals(folder)) return false;
        }
        prefs.backupFolder(null);
        return true;
    }

    // ---------------------------------------------------------------- schedule

    private static PendingIntent alarm(Context c) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION_BACKUP);
        return PendingIntent.getBroadcast(c, 9, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** When the next automatic backup should run (ms), or 0 when they are off. */
    static long nextRun(Prefs prefs, long now) {
        if (prefs.backupFolder() == null || prefs.backupDays() <= 0) return 0;
        long at = prefs.lastBackup() + prefs.backupDays() * DAY - HOUR;
        if (prefs.backupError() != null) at = Math.max(at, prefs.backupAttempt() + RETRY);
        return Math.max(at, now + 60_000L);
    }

    /** Sets (or cancels) the alarm for the next automatic backup. An inexact alarm: it doesn't wake the phone. */
    public static void schedule(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        long at = nextRun(new Prefs(c), System.currentTimeMillis());
        if (at == 0) am.cancel(alarm(c));
        else am.setWindow(AlarmManager.RTC, at, HOUR, alarm(c));
    }

    // ---------------------------------------------------------------- what changed

    /** "2026-11-03_143005": the date first, so that names sort by time. */
    static String stamp(LocalDateTime t) {
        return String.format(Locale.ROOT, "%04d-%02d-%02d_%02d%02d%02d", t.getYear(), t.getMonthValue(), t.getDayOfMonth(),
                t.getHour(), t.getMinute(), t.getSecond());
    }

    /**
     * What the tasks and settings are now: the database files (size and time of change) and the
     * settings a backup carries. Equal fingerprints mean there is nothing new to back up.
     */
    static String fingerprint(Context c, Prefs prefs) {
        StringBuilder sb = new StringBuilder();
        File db = Repo.get(c).databaseFile();
        for (File f : new File[]{db, new File(db.getPath() + "-wal")}) {
            sb.append(f.getName()).append(':').append(f.length()).append(':').append(f.lastModified()).append(';');
        }
        // the page's filters and the open sections change by just using the app: not worth a backup
        Map<String, String> settings = new TreeMap<>(prefs.backedUp(true));
        for (String k : Prefs.PAGE_STATE) settings.remove(k);
        sb.append(settings);
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte x : hash) hex.append(String.format(Locale.ROOT, "%02x", x));
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            return sb.toString();
        }
    }

    // ---------------------------------------------------------------- the folder's backups

    /** Keeps the latest {@code keep} automatic backups in the folder and deletes the older ones. */
    static void prune(ContentResolver cr, Uri tree, int keep) {
        List<Found> automatic = new ArrayList<>();
        try {
            for (Found f : backups(cr, tree)) if (f.automatic) automatic.add(f);
        } catch (RuntimeException e) {
            return;
        }
        for (Found old : toDelete(automatic, keep)) {
            try {
                DocumentsContract.deleteDocument(cr, DocumentsContract.buildDocumentUriUsingTree(tree, old.id));
            } catch (Exception ignored) {
                // best effort
            }
        }
    }

    /** Of the automatic backups, newest first, those to delete: all but the latest {@code keep} (at least one is kept). */
    static List<Found> toDelete(List<Found> newestFirst, int keep) {
        int kept = Math.min(Math.max(keep, 1), newestFirst.size());
        return new ArrayList<>(newestFirst.subList(kept, newestFirst.size()));
    }

    /** A backup in a folder, as the restore screen lists it. */
    public static final class Found {
        public final String id, name;
        public final long size;
        /** When it was made; {@link #withTime} is false when only its day is known. */
        public final long time;
        public final boolean withTime;
        /** Made by an automatic backup (date and time in its name, a .zip or .db file). */
        public final boolean automatic;

        Found(String id, String name, long size, long time, boolean withTime, boolean automatic) {
            this.id = id;
            this.name = name;
            this.size = size;
            this.time = time;
            this.withTime = withTime;
            this.automatic = automatic;
        }

        public boolean encrypted() {
            return name.toLowerCase(Locale.ROOT).endsWith(".enc");
        }
    }

    /**
     * "tasks-backup-2026-12-03_143005.db" (automatic), "tasks-backup-2026-12-03.json" (saved by
     * hand), with ".enc" for a password, and " (1)" for a copy a file app renamed.
     */
    private static final Pattern NAME = Pattern.compile(
            "tasks-backup-(\\d{4})-(\\d{2})-(\\d{2})(?:_(\\d{2})(\\d{2})(\\d{2}))?(?: ?\\(\\d+\\))?\\.(db|zip|json)(\\.enc)?",
            Pattern.CASE_INSENSITIVE);

    /**
     * The backups in a folder, newest first. Throws when the folder can't be read, for example
     * when this installation of the app has no access to it.
     */
    public static List<Found> backups(ContentResolver cr, Uri tree) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        List<String[]> rows = new ArrayList<>();
        try (Cursor cur = cr.query(children, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED}, null, null, null)) {
            if (cur == null) throw new IllegalStateException("Cannot read the folder");
            while (cur.moveToNext()) {
                rows.add(new String[]{cur.getString(0), cur.getString(1), cur.isNull(2) ? "0" : Long.toString(cur.getLong(2)),
                        cur.isNull(3) ? "0" : Long.toString(cur.getLong(3))});
            }
        }
        return group(rows, ZoneId.systemDefault());
    }

    /** {@link #backups} from the folder's files: {document id, name, size, time of change (ms)}. */
    static List<Found> group(List<String[]> rows, ZoneId zone) {
        List<Found> out = new ArrayList<>();
        for (String[] r : rows) {
            String name = r[1];
            if (name == null) continue;
            Matcher m = NAME.matcher(name);
            if (!m.matches()) continue;
            long size = parse(r[2]), modified = parse(r[3]);
            LocalDate day;
            LocalDateTime at;
            try {
                day = LocalDate.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
                at = m.group(4) == null ? day.atStartOfDay()
                        : day.atTime(Integer.parseInt(m.group(4)), Integer.parseInt(m.group(5)), Integer.parseInt(m.group(6)));
            } catch (DateTimeException | NumberFormatException e) {
                continue;
            }
            boolean withTime = m.group(4) != null;
            long time = at.atZone(zone).toInstant().toEpochMilli();
            // saved by hand: its name has the day; the file's time of change gives the time, when it is that day
            if (!withTime && modified > 0 && Instant.ofEpochMilli(modified).atZone(zone).toLocalDate().equals(day)) {
                time = modified;
                withTime = true;
            }
            boolean automatic = m.group(4) != null && !m.group(7).equalsIgnoreCase("json") && !name.contains("(");
            out.add(new Found(r[0], name, size, time, withTime, automatic));
        }
        Collections.sort(out, (a, b) -> a.time != b.time ? Long.compare(b.time, a.time) : b.name.compareTo(a.name));
        return out;
    }

    private static long parse(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
