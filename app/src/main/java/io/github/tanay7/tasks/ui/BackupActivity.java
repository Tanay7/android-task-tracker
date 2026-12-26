package io.github.tanay7.tasks.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDate;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Backup;
import io.github.tanay7.tasks.data.Crypto;
import io.github.tanay7.tasks.data.DbBackup;
import io.github.tanay7.tasks.data.Ics;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.system.AutoBackup;
import io.github.tanay7.tasks.system.Reminders;

/**
 * Backup & restore: full backups by hand (.zip with the database, settings and attachments;
 * password-protected .zip.enc), the readable JSON
 * backup, the backup password, automatic backups to a folder (how often, how many to keep, on
 * leaving the app) and the exports. Restoring is {@link RestoreActivity}. Everything stays on
 * the device or in the folder chosen: the app has no internet access.
 */
public class BackupActivity extends BaseActivity {

    private static final int REQ_DB = 1, REQ_JSON = 2, REQ_FOLDER = 4, REQ_ICS = 5;
    static final int[] FREQUENCIES = {0, 1, 7, 30};
    static final int[] KEEP = {1, 2, 3, 5, 10, 20, 30};

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        list = screen(getString(R.string.backup_restore));
        help("backup");
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // a backup on leaving the app, or a restore, may have changed what is shown
        if (list != null) build();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }

    /** One line for Settings: automatic backups and the last one, or what this screen does. */
    static String summary(Context c, Prefs prefs) {
        if (prefs.backupFolder() == null || prefs.backupDays() == 0) {
            return c.getString(prefs.backupFolder() != null && prefs.backupOnLeave() ? R.string.backup_summary_on_leave
                    : R.string.backup_summary_off);
        }
        String last = prefs.lastBackup() == 0 ? c.getString(R.string.never) : Ui.dateTime(c, prefs.lastBackup());
        return c.getString(R.string.backup_summary_on, frequency(c, prefs.backupDays()), last);
    }

    static String frequency(Context c, int days) {
        return c.getString(days == 1 ? R.string.daily : days == 7 ? R.string.weekly : days == 30 ? R.string.monthly
                : R.string.off);
    }

    static String folderName(String folder) {
        String seg = Uri.parse(folder).getLastPathSegment();
        if (seg == null) return folder;
        // "primary:Documents/Backups" → "Documents/Backups"
        int colon = seg.indexOf(':');
        String name = colon >= 0 && colon < seg.length() - 1 ? seg.substring(colon + 1) : seg;
        return name.isEmpty() ? seg : name;
    }

    private void build() {
        int y = scroll.getScrollY();
        list.removeAllViews();
        String stamp = LocalDate.now().toString();
        boolean locked = prefs.backupPassword() != null;

        LinearLayout now = Kit.section(this, list, getString(R.string.backup_section));
        Kit.settingRow(this, now, R.drawable.ic_save, getString(R.string.backup_now),
                getString(locked ? R.string.backup_now_sub_locked : R.string.backup_now_sub), null,
                () -> create(REQ_DB, locked ? "application/octet-stream" : "application/zip",
                        AutoBackup.PREFIX + stamp + ".zip" + (locked ? ".enc" : "")));
        Kit.settingRow(this, now, R.drawable.ic_note, getString(R.string.backup_json), getString(R.string.backup_json_sub), null,
                () -> create(REQ_JSON, "application/json", AutoBackup.PREFIX + stamp + ".json"));
        Kit.settingRow(this, now, R.drawable.ic_upload, getString(R.string.restore_backup), getString(R.string.restore_backup_sub),
                null, () -> startActivity(new Intent(this, RestoreActivity.class)));
        Kit.settingRow(this, now, R.drawable.ic_lock, getString(R.string.backup_password),
                getString(locked ? R.string.backup_password_on : R.string.backup_password_off), null, this::passwordOptions);

        LinearLayout auto = Kit.section(this, list, getString(R.string.auto_backup));
        String folder = prefs.backupFolder();
        Kit.settingRow(this, auto, R.drawable.ic_folder, getString(R.string.backup_folder),
                folder == null ? getString(R.string.choose_folder) : folderName(folder), null, this::chooseFolder);
        Kit.settingRow(this, auto, R.drawable.ic_repeat, getString(R.string.backup_frequency), null,
                frequency(this, prefs.backupDays()), this::pickFrequency);
        Kit.settingRow(this, auto, R.drawable.ic_history, getString(R.string.backup_keep), null,
                getResources().getQuantityString(R.plurals.backup_keep_value, prefs.backupKeep(), prefs.backupKeep()),
                this::pickKeep);
        Kit.settingSwitch(this, auto, getString(R.string.backup_on_leave), getString(R.string.backup_on_leave_sub),
                prefs.backupOnLeave(), on -> {
                    prefs.backupOnLeave(on);
                    if (on && prefs.backupFolder() == null) chooseFolder();
                });
        if (folder != null) {
            String last = prefs.lastBackup() == 0 ? getString(R.string.never) : Ui.dateTime(this, prefs.lastBackup());
            Kit.settingRow(this, auto, R.drawable.ic_download, getString(R.string.backup_to_folder_now),
                    getString(R.string.last_backup, last), null, this::backupToFolder);
            if (prefs.backupError() != null) {
                TextView failed = Kit.bold(this, "⚠  " + getString(R.string.backup_failed_line, prefs.backupError()), 14,
                        R.color.danger);
                failed.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
                auto.addView(failed);
            }
        }
        TextView note = Kit.text(this, getString(R.string.auto_backup_note), 13, R.color.text3);
        note.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 10));
        auto.addView(note);

        LinearLayout export = Kit.section(this, list, getString(R.string.export_section));
        Kit.settingRow(this, export, R.drawable.ic_table, getString(R.string.export_csv), getString(R.string.export_csv_sub), null,
                () -> startActivity(ExportActivity.open(this, ExportActivity.TASKS, 0, true)));
        Kit.settingRow(this, export, R.drawable.ic_print, getString(R.string.export_pdf), getString(R.string.export_pdf_sub), null,
                () -> startActivity(ExportActivity.open(this, ExportActivity.TASKS, 0, false)));
        Kit.settingRow(this, export, R.drawable.ic_calendar, getString(R.string.export_ics), getString(R.string.export_ics_sub), null,
                () -> create(REQ_ICS, "text/calendar", "tasks-" + stamp + ".ics"));

        TextView privacy = Kit.text(this, getString(R.string.backup_privacy), 13, R.color.text3);
        privacy.setPadding(Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 4), 0);
        list.addView(privacy);
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    // ---------------------------------------------------------------- choices

    private void single(int title, String[] items, int checked, Kit.IntCallback cb) {
        show(new AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(items, checked, (d, w) -> {
            d.dismiss();
            cb.on(w);
        }).setNegativeButton(android.R.string.cancel, null));
    }

    private void pickFrequency() {
        String[] names = new String[FREQUENCIES.length];
        int checked = 0;
        for (int i = 0; i < FREQUENCIES.length; i++) {
            names[i] = frequency(this, FREQUENCIES[i]);
            if (FREQUENCIES[i] == prefs.backupDays()) checked = i;
        }
        single(R.string.backup_frequency, names, checked, i -> {
            prefs.backupDays(FREQUENCIES[i]);
            AutoBackup.schedule(this);
            if (FREQUENCIES[i] > 0 && prefs.backupFolder() == null) chooseFolder();
            build();
        });
    }

    private void pickKeep() {
        String[] names = new String[KEEP.length];
        int checked = 2;
        for (int i = 0; i < KEEP.length; i++) {
            names[i] = getResources().getQuantityString(R.plurals.backup_keep_value, KEEP[i], KEEP[i]);
            if (KEEP[i] == prefs.backupKeep()) checked = i;
        }
        single(R.string.backup_keep, names, checked, i -> {
            prefs.backupKeep(KEEP[i]);
            build();
        });
    }

    private void chooseFolder() {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQ_FOLDER);
    }

    /** A password box for the dialogs. */
    static EditText passwordField(Context c, int hint) {
        EditText e = Kit.field(c);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setHint(hint);
        e.setSingleLine(true);
        LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
        lp.topMargin = Ui.dp(c, 10);
        e.setLayoutParams(lp);
        return e;
    }

    /** Set, change or remove the backup password. */
    private void passwordOptions() {
        LinearLayout form = Kit.column(this);
        int p = Ui.dp(this, 22);
        form.setPadding(p, Ui.dp(this, 4), p, 0);
        form.addView(Kit.text(this, getString(R.string.backup_password_explain), 14, R.color.text2));
        final EditText first = passwordField(this, R.string.new_password);
        final EditText second = passwordField(this, R.string.repeat_password);
        form.addView(first);
        form.addView(second);
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(R.string.backup_password).setView(form)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(android.R.string.cancel, null);
        if (prefs.backupPassword() != null) {
            b.setNeutralButton(R.string.remove_password, (d, w) -> {
                prefs.backupPassword(null);
                Ui.toast(this, getString(R.string.backup_password_removed));
                build();
            });
        }
        final AlertDialog dlg = show(b);
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String a = first.getText().toString(), c = second.getText().toString();
            if (a.length() < Crypto.MIN_PASSWORD) {
                first.setError(getString(R.string.password_too_short, Crypto.MIN_PASSWORD));
                return;
            }
            if (!a.equals(c)) {
                second.setError(getString(R.string.passwords_differ));
                return;
            }
            prefs.backupPassword(a);
            dlg.dismiss();
            Ui.toast(this, getString(R.string.backup_password_set));
            build();
        });
    }

    // ---------------------------------------------------------------- files

    private void create(int request, String mime, String name) {
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(mime).putExtra(Intent.EXTRA_TITLE, name), request);
    }

    private interface Work {
        String run() throws Exception;
    }

    /** Runs {@code work} in the background, then shows its message (or the error) and refreshes the screen. */
    private void background(final Work work) {
        io.execute(() -> {
            String message;
            try {
                message = work.run();
            } catch (Exception e) {
                message = getString(R.string.backup_failed, e.getMessage() != null ? e.getMessage() : e.toString());
            }
            final String m = message;
            main.post(() -> {
                if (isDestroyed()) return;
                if (m != null) Ui.toast(this, m);
                build();
            });
        });
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        if (request == REQ_FOLDER) {
            folderChosen(uri);
            return;
        }
        final Context app = getApplicationContext();
        background(() -> {
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException(getString(R.string.cannot_open_file));
                if (request == REQ_DB) {
                    DbBackup.writeFull(app, repo, prefs, out);
                    return getString(R.string.backup_saved);
                } else if (request == REQ_JSON) {
                    Backup.write(repo, prefs, out);
                    return getString(R.string.backup_saved);
                } else {
                    int n = Ics.write(repo, out, System.currentTimeMillis(), java.time.ZoneId.systemDefault());
                    return getResources().getQuantityString(R.plurals.ics_saved, n, n);
                }
            } catch (Exception e) {
                AutoBackup.discard(app.getContentResolver(), uri);
                throw e;
            }
        });
    }

    /** Keeps lasting access to the folder; false when the picker can't give it (instead of a crash). */
    static boolean keepAccess(Context c, Uri tree) {
        try {
            c.getContentResolver().takePersistableUriPermission(tree,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    /** Lets go of the access to a folder that is no longer the backup folder. */
    static void releaseAccess(Context c, String old, Uri now) {
        if (old == null || old.equals(now.toString())) return;
        try {
            c.getContentResolver().releasePersistableUriPermission(Uri.parse(old),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (SecurityException ignored) {
            // it had none
        }
    }

    private void folderChosen(Uri tree) {
        if (!keepAccess(this, tree)) {
            // a picker that can't give lasting access: backups would fail after a restart
            Ui.toast(this, getString(R.string.folder_no_access));
            return;
        }
        releaseAccess(this, prefs.backupFolder(), tree);
        prefs.backupFolder(tree.toString());
        prefs.backupError(null);
        if (prefs.backupDays() == 0 && !prefs.backupOnLeave()) prefs.backupDays(7);
        AutoBackup.schedule(this);
        build();
        backupOrOfferRestore(tree);
    }

    /**
     * A new installation (no tasks) choosing a folder with backups in it is offered the latest of
     * them, instead of a backup that would push them out; otherwise a backup is made at once.
     */
    private void backupOrOfferRestore(final Uri tree) {
        io.execute(() -> {
            boolean offer;
            try {
                offer = repo.isEmpty() && !AutoBackup.backups(getContentResolver(), tree).isEmpty();
            } catch (Exception e) {
                offer = false;
            }
            final boolean o = offer;
            main.post(() -> {
                if (isDestroyed()) return;
                if (o) startActivity(new Intent(this, RestoreActivity.class).putExtra(RestoreActivity.EXTRA_OFFER, true));
                else backupToFolder();
            });
        });
    }

    private void backupToFolder() {
        final Context app = getApplicationContext();
        background(() -> {
            try {
                AutoBackup.runNow(app);
            } catch (Exception e) {
                prefs.backupError(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
                throw e;
            }
            Reminders.cancelBackupFailed(app);
            AutoBackup.schedule(app);
            return getString(R.string.backup_saved);
        });
    }
}
