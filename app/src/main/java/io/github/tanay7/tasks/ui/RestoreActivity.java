package io.github.tanay7.tasks.ui;

import android.Manifest;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Backup;
import io.github.tanay7.tasks.data.Crypto;
import io.github.tanay7.tasks.data.DbBackup;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.system.AutoBackup;
import io.github.tanay7.tasks.system.Reminders;
import io.github.tanay7.tasks.system.TaskWidget;

/**
 * Restore backup: the backups in the backup folder, the latest first, with their date, time and
 * size; tap one to restore it. Any other backup file (.zip, .db, .json, password-protected .enc) can be
 * picked too. With {@link #EXTRA_OFFER} (a new installation), it asks for the folder when there is
 * none and offers the latest backup as soon as it is found.
 */
public class RestoreActivity extends BaseActivity {

    /** Offer the latest backup straight away (and ask for the folder first when there is none). */
    static final String EXTRA_OFFER = "offer";

    private static final int REQ_FOLDER = 1, REQ_FILE = 2, REQ_NOTIFY = 3;

    /** What the last restore said: shown once, also after a rotation. */
    private static String restoreNotes;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout list;
    /** The folder's backups, the latest first; null while they are being read. */
    private List<AutoBackup.Found> found;
    private String error;
    private boolean offerLatest;
    private AlertDialog working;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        list = screen(getString(R.string.restore_backup));
        help("restore");
        if (state == null && getIntent().getBooleanExtra(EXTRA_OFFER, false)) {
            offerLatest = true;
            if (prefs.backupFolder() == null) chooseFolder();
        }
        load();
        showRestoreNotes();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (working != null) working.dismiss();
        io.shutdownNow();
    }

    private void chooseFolder() {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQ_FOLDER);
    }

    /** Reads the folder's backups in the background, then shows them (and offers the latest when asked). */
    private void load() {
        found = null;
        error = null;
        render();
        final String folder = prefs.backupFolder();
        if (folder == null) return;
        io.execute(() -> {
            List<AutoBackup.Found> f = null;
            String e = null;
            try {
                f = AutoBackup.backups(getContentResolver(), Uri.parse(folder));
            } catch (Exception ex) {
                e = getString(R.string.restore_no_access);
            }
            final List<AutoBackup.Found> result = f;
            final String problem = e;
            main.post(() -> {
                if (isDestroyed() || !folder.equals(prefs.backupFolder())) return;
                found = result != null ? result : new ArrayList<>();
                error = problem;
                render();
                if (offerLatest && error == null && !found.isEmpty()) {
                    offerLatest = false;
                    confirm(found.get(0), true);
                }
            });
        });
    }

    private void render() {
        list.removeAllViews();
        String folder = prefs.backupFolder();
        LinearLayout card = Kit.section(this, list, getString(R.string.restore_folder_title));
        Kit.settingRow(this, card, R.drawable.ic_folder,
                folder == null ? getString(R.string.restore_choose_folder) : BackupActivity.folderName(folder),
                getString(folder == null ? R.string.restore_choose_folder_sub : R.string.restore_change_folder), null,
                this::chooseFolder);
        if (folder != null) {
            String message = error != null ? error : found == null ? getString(R.string.restore_looking)
                    : found.isEmpty() ? getString(R.string.restore_none) : null;
            if (message != null) {
                TextView t = Kit.text(this, message, 14, error != null ? R.color.danger : R.color.text3);
                t.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 12));
                card.addView(t);
            } else {
                for (int i = 0; i < found.size(); i++) {
                    final AutoBackup.Found f = found.get(i);
                    final boolean latest = i == 0;
                    Kit.settingRow(this, card, f.encrypted() ? R.drawable.ic_lock : R.drawable.ic_save, when(f), details(f),
                            latest ? getString(R.string.restore_latest) : null, () -> confirm(f, latest));
                }
            }
        }
        LinearLayout other = Kit.section(this, list, getString(R.string.restore_other_title));
        Kit.settingRow(this, other, R.drawable.ic_upload, getString(R.string.restore_other_file),
                getString(R.string.restore_other_file_sub), null,
                () -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*"), REQ_FILE));
        TextView note = Kit.text(this, getString(R.string.restore_warning), 13, R.color.text3);
        note.setPadding(Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 4), 0);
        list.addView(note);
    }

    /** "Thu, 3 Dec 2026, 14:30" (or only the day, for a backup whose time isn't known). */
    private String when(AutoBackup.Found f) {
        int flags = DateUtils.FORMAT_SHOW_WEEKDAY | DateUtils.FORMAT_ABBREV_WEEKDAY | DateUtils.FORMAT_SHOW_DATE
                | DateUtils.FORMAT_SHOW_YEAR | DateUtils.FORMAT_ABBREV_MONTH;
        return DateUtils.formatDateTime(this, f.time, f.withTime ? flags | DateUtils.FORMAT_SHOW_TIME : flags);
    }

    /** The file's name and size. */
    private String details(AutoBackup.Found f) {
        // the size never breaks between its number and unit
        return f.size > 0 ? f.name + "  ·  " + Formatter.formatShortFileSize(this, f.size).replace(' ', '\u00A0') : f.name;
    }

    private void confirm(final AutoBackup.Found f, boolean latest) {
        show(new AlertDialog.Builder(this).setTitle(latest ? R.string.restore_latest_q : R.string.restore_this_q)
                .setMessage(when(f) + "\n" + f.name + "\n\n" + getString(R.string.restore_warning))
                .setPositiveButton(R.string.restore, (d, w) -> {
                    String folder = prefs.backupFolder();
                    if (folder == null) return;
                    Uri tree = Uri.parse(folder);
                    read(DocumentsContract.buildDocumentUriUsingTree(tree, f.id), folder);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    // ---------------------------------------------------------------- results

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        if (request == REQ_FOLDER) {
            if (!BackupActivity.keepAccess(this, uri)) {
                Ui.toast(this, getString(R.string.folder_no_access));
                return;
            }
            // the folder of the backups is the backup folder; nothing is backed up now
            BackupActivity.releaseAccess(this, prefs.backupFolder(), uri);
            prefs.backupFolder(uri.toString());
            prefs.backupError(null);
            AutoBackup.schedule(this);
            offerLatest = true;
            load();
        } else if (request == REQ_FILE) {
            Ui.confirm(this, getString(R.string.restore_this_q), getString(R.string.restore_warning),
                    getString(R.string.restore), () -> read(uri, null));
        }
    }

    // ---------------------------------------------------------------- restoring

    /** Reads a backup file; asks for its password when it has one; then restores it. */
    private void read(final Uri uri, final String folder) {
        working(R.string.restore_reading);
        io.execute(() -> {
            try {
                final byte[] bytes = readAll(uri);
                main.post(() -> {
                    if (isDestroyed()) return;
                    done();
                    if (Crypto.isEncrypted(bytes)) askPassword(bytes, folder);
                    else restoreBytes(bytes, null, folder);
                });
            } catch (Exception e) {
                failed(e);
            }
        });
    }

    private void askPassword(final byte[] bytes, final String folder) {
        LinearLayout form = Kit.column(this);
        int p = Ui.dp(this, 22);
        form.setPadding(p, Ui.dp(this, 4), p, 0);
        form.addView(Kit.text(this, getString(R.string.backup_is_protected), 14, R.color.text2));
        final EditText field = BackupActivity.passwordField(this, R.string.backup_password);
        form.addView(field);
        show(new AlertDialog.Builder(this).setTitle(R.string.restore_backup).setView(form)
                .setPositiveButton(R.string.restore, (d, w) -> restoreBytes(bytes, field.getText().toString(), folder))
                .setNegativeButton(android.R.string.cancel, null));
    }

    /**
     * Restores a database or JSON backup, decrypting it first when a password is given.
     * {@code folder}: the folder it came from, which stays the backup folder unless the restored
     * settings name one this installation can use.
     */
    void restoreBytes(final byte[] data, final String password, final String folder) {
        working(R.string.restore_working);
        io.execute(() -> {
            byte[] bytes = data;
            if (password != null) {
                try {
                    bytes = Crypto.decrypt(data, password);
                } catch (java.security.GeneralSecurityException e) {
                    main.post(() -> {
                        done();
                        Ui.toast(this, getString(R.string.wrong_backup_password));
                    });
                    return;
                }
            }
            final byte[] plain = bytes;
            // the database is replaced where the screens use it: on the main thread
            main.post(() -> {
                if (isDestroyed()) return;
                try {
                    replace(plain, folder);
                } catch (Exception e) {
                    done();
                    Ui.toast(this, message(e));
                }
            });
        });
    }

    private void replace(byte[] data, String folder) throws IOException {
        Context c = getApplicationContext();
        String passwordBefore = prefs.backupPassword();
        // the reminders of the tasks that are about to go
        List<Long> before = new ArrayList<>();
        for (Model.Task t : repo.tasks()) before.add(t.id);
        for (Model.Task t : repo.trash()) before.add(t.id);

        int tasks;
        boolean database = DbBackup.looksLikeDatabase(data) || DbBackup.looksLikeZip(data);
        if (DbBackup.looksLikeZip(data)) {
            tasks = DbBackup.restoreZip(c, repo, prefs, data).tasks;
        } else if (database) {
            tasks = DbBackup.restore(c, repo, prefs, data).tasks;
        } else {
            tasks = Backup.restore(repo, prefs, new ByteArrayInputStream(data));
        }

        for (Long id : before) Reminders.cancel(c, id);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.cancelAll();
        Reminders.scheduleAll(c);
        Reminders.scheduleDigest(c);
        Reminders.updateTimers(c);
        TaskWidget.updateAll(c);

        List<String> notes = new ArrayList<>();
        notes.add(getResources().getQuantityString(R.plurals.restore_n_tasks, tasks, tasks));
        boolean forgot = AutoBackup.forgetFolderWithoutAccess(c, prefs);
        if (folder != null && prefs.backupFolder() == null) {
            // the folder the backup came from stays the backup folder
            prefs.backupFolder(folder);
        } else if (forgot) {
            notes.add(getString(R.string.restore_choose_backup_folder));
        }
        if (database && !Objects.equals(passwordBefore, prefs.backupPassword())) {
            notes.add(getString(prefs.backupPassword() != null ? R.string.restore_password_from_backup
                    : R.string.restore_no_password));
        }
        // the restored settings' schedule; nothing new to back up until something changes
        prefs.backupError(null);
        AutoBackup.schedule(c);
        restoreNotes = android.text.TextUtils.join("\n\n", notes);
        done();
        askNotificationPermission();
        showRestoreNotes();
    }

    private String message(Exception e) {
        if (e instanceof Backup.NewerBackup) return getString(R.string.restore_newer);
        if (e instanceof Backup.NotABackup) return getString(R.string.not_a_backup);
        if (e instanceof TooLarge) return getString(R.string.file_too_large);
        return getString(R.string.import_failed, e.getMessage() != null ? e.getMessage() : e.toString());
    }

    private void failed(Exception e) {
        main.post(() -> {
            if (isDestroyed()) return;
            done();
            Ui.toast(this, message(e));
        });
    }

    private void working(int text) {
        done();
        working = show(new AlertDialog.Builder(this).setMessage(text).setCancelable(false));
    }

    private void done() {
        if (working != null) working.dismiss();
        working = null;
    }

    /** "Backup restored" with what the restore said; then the app starts again from its first screen, as restored. */
    private void showRestoreNotes() {
        if (restoreNotes == null) return;
        String notes = restoreNotes;
        restoreNotes = null;
        AlertDialog d = show(new AlertDialog.Builder(this).setTitle(R.string.restore_done).setMessage(notes)
                .setPositiveButton(android.R.string.ok, null));
        d.setOnDismissListener(x -> {
            if (isFinishing()) return;
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK
                    | Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
        });
    }

    /** After a restore with reminders or the morning summary: Android needs permission to show them. */
    private void askNotificationPermission() {
        boolean any = prefs.digest();
        for (Model.Task t : repo.tasks()) any |= t.remindAt > 0 || t.remindOffset >= 0;
        if (any && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
        }
    }

    /** A file far too big to be a backup (a video picked by mistake). */
    static final class TooLarge extends IOException {
    }

    private byte[] readAll(Uri uri) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException(getString(R.string.cannot_open_file));
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[16384];
            int n;
            while ((n = in.read(chunk)) > 0) {
                buf.write(chunk, 0, n);
                if (buf.size() > DbBackup.MAX_SIZE) throw new TooLarge();
            }
            return buf.toByteArray();
        }
    }
}
