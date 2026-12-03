package io.github.tanay7.tasks.ui;

import android.Manifest;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Backup;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.system.Reminders;

/** Appearance, organising, behaviour, notifications, backups and exports. Everything stays on the device. */
public class SettingsActivity extends BaseActivity {

    private static final int REQ_EXPORT = 1, REQ_IMPORT = 2, REQ_CSV = 3, REQ_NOTIFY = 4;
    private static final int[] TRASH_DAYS = {7, 30, 90, 0};

    private LinearLayout list;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        list = screen(getString(R.string.settings));
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // permission or exact-alarm state may have changed in the system settings
        if (list != null) build();
    }

    private void build() {
        int y = scroll.getScrollY();
        list.removeAllViews();
        appearance();
        organise();
        behaviour();
        notifications();
        data();
        about();
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    private LinearLayout section(int title) {
        list.addView(Kit.label(this, getString(title)));
        LinearLayout card = Kit.card(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 4));
        list.addView(card, Kit.lp(Kit.MATCH, Kit.WRAP));
        return card;
    }

    private LinearLayout row(LinearLayout card, int icon, CharSequence title, CharSequence subtitle, CharSequence value, Runnable onClick) {
        LinearLayout row = Kit.listRow(this, icon == 0 ? null : Kit.glyph(this, icon, getColor(R.color.primary), 36), title, subtitle, value);
        if (onClick != null) Kit.clickable(row, v -> onClick.run());
        if (card.getChildCount() > 0) card.addView(Kit.divider(this));
        card.addView(row);
        return row;
    }

    private void toggle(LinearLayout card, CharSequence title, CharSequence subtitle, boolean on, Kit.BoolCallback cb) {
        if (card.getChildCount() > 0) card.addView(Kit.divider(this));
        card.addView(Kit.switchRow(this, title.toString(), subtitle == null ? null : subtitle.toString(), on, cb));
    }

    // ---------------------------------------------------------------- sections

    private void appearance() {
        LinearLayout card = section(R.string.appearance);
        int theme = Math.max(0, Math.min(Prefs.THEME_COUNT - 1, prefs.theme()));
        int accent = Math.max(0, Math.min(Appearance.ACCENT_NAMES.length - 1, prefs.accent()));
        String font = getString(R.string.font_system);
        for (int i = 0; i < Typo.KEYS.length; i++) if (Typo.KEYS[i].equals(prefs.font())) font = getString(Typo.NAMES[i]);
        row(card, R.drawable.ic_palette, getString(R.string.theme_and_colors),
                getString(Appearance.THEME_NAMES[theme]) + " · " + Appearance.ACCENT_NAMES[accent] + " · " + font, null,
                () -> startActivity(new Intent(this, AppearanceActivity.class)));
    }

    private void organise() {
        LinearLayout card = section(R.string.organise);
        row(card, R.drawable.ic_board, getString(R.string.statuses), getString(R.string.statuses_sub),
                String.valueOf(repo.statuses().size()), () -> manage(ManageActivity.STATUSES));
        row(card, R.drawable.ic_folder, getString(R.string.projects), getString(R.string.projects_sub),
                String.valueOf(repo.projects().size()), () -> manage(ManageActivity.PROJECTS));
        row(card, R.drawable.ic_tag, getString(R.string.tags), getString(R.string.tags_sub),
                String.valueOf(repo.tags().size()), () -> manage(ManageActivity.TAGS));
        int trash = repo.trash().size();
        row(card, R.drawable.ic_delete, getString(R.string.trash), prefs.trashDays() > 0
                ? getString(R.string.trash_sub, prefs.trashDays()) : getString(R.string.trash_sub_never),
                String.valueOf(trash), () -> manage(ManageActivity.TRASH));
    }

    private void manage(int mode) {
        startActivity(new Intent(this, ManageActivity.class).putExtra(ManageActivity.EXTRA_MODE, mode));
    }

    private void behaviour() {
        LinearLayout card = section(R.string.behaviour);
        String[] tabs = new String[MainActivity.TAB_NAMES.length];
        for (int i = 0; i < tabs.length; i++) tabs[i] = getString(MainActivity.TAB_NAMES[i]);
        int start = Math.max(0, Math.min(tabs.length - 1, prefs.startTab()));
        row(card, R.drawable.ic_apps, getString(R.string.start_screen), null, tabs[start], () -> single(R.string.start_screen, tabs, start, i -> {
            prefs.startTab(i);
            build();
        }));
        String[] week = {getString(R.string.monday), getString(R.string.sunday)};
        row(card, R.drawable.ic_calendar, getString(R.string.week_starts), null, week[prefs.weekStartsSunday() ? 1 : 0],
                () -> single(R.string.week_starts, week, prefs.weekStartsSunday() ? 1 : 0, i -> {
                    prefs.weekStartsSunday(i == 1);
                    build();
                }));
        String[] pr = Ui.priorities(this);
        row(card, R.drawable.ic_flag, getString(R.string.default_priority), getString(R.string.default_priority_sub),
                pr[Math.max(0, Math.min(pr.length - 1, prefs.defaultPriority()))],
                () -> single(R.string.default_priority, pr, prefs.defaultPriority(), i -> {
                    prefs.defaultPriority(i);
                    build();
                }));
        String[] trash = new String[TRASH_DAYS.length];
        int current = TRASH_DAYS.length - 1;
        for (int i = 0; i < TRASH_DAYS.length; i++) {
            trash[i] = TRASH_DAYS[i] > 0 ? getResources().getQuantityString(R.plurals.n_days, TRASH_DAYS[i], TRASH_DAYS[i])
                    : getString(R.string.never);
            if (TRASH_DAYS[i] == prefs.trashDays()) current = i;
        }
        final int cur = current;
        row(card, R.drawable.ic_delete, getString(R.string.empty_trash_after), null, trash[cur],
                () -> single(R.string.empty_trash_after, trash, cur, i -> {
                    prefs.trashDays(TRASH_DAYS[i]);
                    if (TRASH_DAYS[i] > 0) repo.purgeOldTrash(TRASH_DAYS[i]);
                    build();
                }));
        toggle(card, getString(R.string.confirm_delete), getString(R.string.confirm_delete_sub), prefs.confirmDelete(), prefs::confirmDelete);
        toggle(card, getString(R.string.haptics), getString(R.string.haptics_sub), prefs.haptics(), prefs::haptics);
        toggle(card, getString(R.string.board_cancelled), getString(R.string.board_cancelled_sub), prefs.showCancelledOnBoard(),
                prefs::showCancelledOnBoard);
    }

    private void notifications() {
        LinearLayout card = section(R.string.notifications);
        boolean allowed = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        row(card, R.drawable.ic_bell, getString(R.string.notifications_permission),
                getString(allowed ? R.string.notifications_on : R.string.notifications_off), null, () -> {
                    if (!allowed && !prefs.askedNotifications()) {
                        prefs.askedNotifications(true);
                        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
                    } else {
                        startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
                    }
                });
        AlarmManager am = getSystemService(AlarmManager.class);
        boolean exact = am == null || am.canScheduleExactAlarms();
        row(card, R.drawable.ic_timer, getString(R.string.exact_alarms),
                getString(exact ? R.string.exact_alarms_on : R.string.exact_alarms_off), null, () -> {
                    Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName()));
                    try {
                        startActivity(i);
                    } catch (RuntimeException e) {
                        Ui.toast(this, getString(R.string.not_available));
                    }
                });
        row(card, R.drawable.ic_today, getString(R.string.default_reminder_time), getString(R.string.default_reminder_time_sub),
                Ui.time(this, prefs.reminderTime()), () -> Pickers.time(this, prefs.reminderTime(), m -> {
                    if (m < 0) return;
                    prefs.reminderTime(m);
                    Reminders.scheduleAll(this);
                    build();
                }));
        toggle(card, getString(R.string.daily_digest), getString(R.string.daily_digest_sub, Ui.time(this, prefs.digestTime())),
                prefs.digest(), on -> {
                    prefs.digest(on);
                    Reminders.scheduleDigest(this);
                    if (on && !allowed) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
                    build();
                });
        if (prefs.digest()) {
            row(card, 0, getString(R.string.digest_time), null, Ui.time(this, prefs.digestTime()),
                    () -> Pickers.time(this, prefs.digestTime(), m -> {
                        if (m < 0) return;
                        prefs.digestTime(m);
                        Reminders.scheduleDigest(this);
                        build();
                    }));
        }
    }

    private void data() {
        LinearLayout card = section(R.string.data);
        Map<String, Integer> counts = Backup.counts(repo);
        row(card, R.drawable.ic_download, getString(R.string.export_backup), getString(R.string.export_backup_sub,
                counts.containsKey("tasks") ? counts.get("tasks") : 0), null, () -> create(REQ_EXPORT, "application/json",
                "tasks-backup-" + LocalDate.now() + ".json"));
        row(card, R.drawable.ic_upload, getString(R.string.import_backup), getString(R.string.import_backup_sub), null, () -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                    .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "application/octet-stream"});
            launch(i, REQ_IMPORT);
        });
        row(card, R.drawable.ic_table, getString(R.string.export_csv), getString(R.string.export_csv_sub), null,
                () -> create(REQ_CSV, "text/csv", "tasks-" + LocalDate.now() + ".csv"));
        row(card, R.drawable.ic_sparkle, getString(R.string.add_samples), getString(R.string.add_samples_sub), null, () -> {
            repo.addSamples();
            Ui.toast(this, getString(R.string.samples_added));
            build();
        });
        TextView danger = (TextView) ((LinearLayout) row(card, R.drawable.ic_warning, getString(R.string.delete_everything),
                getString(R.string.delete_everything_sub), null, this::deleteEverything).getChildAt(2)).getChildAt(0);
        danger.setTextColor(getColor(R.color.danger));
    }

    private void about() {
        LinearLayout card = section(R.string.about);
        String version;
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            version = "";
        }
        row(card, R.drawable.ic_info, getString(R.string.app_name), getString(R.string.version_x, version), null, null);
        row(card, R.drawable.ic_lock, getString(R.string.privacy), getString(R.string.privacy_sub), null, null);
        row(card, R.drawable.ic_note, getString(R.string.quick_add_help), getString(R.string.quick_add_help_sub), null, null);
        row(card, R.drawable.ic_font, getString(R.string.licenses), getString(R.string.licenses_sub), null, null);
    }

    // ---------------------------------------------------------------- helpers

    private void single(int title, String[] items, int checked, Kit.IntCallback cb) {
        show(new AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(items, checked, (d, w) -> {
            d.dismiss();
            cb.on(w);
        }).setNegativeButton(android.R.string.cancel, null));
    }

    private void create(int req, String type, String name) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type)
                .putExtra(Intent.EXTRA_TITLE, name);
        launch(i, req);
    }

    private void launch(Intent i, int req) {
        try {
            startActivityForResult(i, req);
        } catch (RuntimeException e) {
            Ui.toast(this, getString(R.string.no_file_app));
        }
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == REQ_EXPORT) {
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException("no stream");
                Backup.write(repo, out);
                Ui.toast(this, getString(R.string.backup_saved));
            } catch (IOException | RuntimeException e) {
                Ui.toast(this, getString(R.string.backup_failed, String.valueOf(e.getMessage())));
            }
        } else if (req == REQ_CSV) {
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException("no stream");
                Backup.writeCsv(repo, out, getResources().getStringArray(R.array.csv_header), Ui.priorities(this));
                Ui.toast(this, getString(R.string.csv_saved));
            } catch (IOException | RuntimeException e) {
                Ui.toast(this, getString(R.string.backup_failed, String.valueOf(e.getMessage())));
            }
        } else if (req == REQ_IMPORT) {
            Ui.confirm(this, getString(R.string.import_q), getString(R.string.import_msg), getString(R.string.replace), () -> {
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IOException("no stream");
                    int n = Backup.restore(repo, in);
                    Reminders.scheduleAll(this);
                    Ui.toast(this, getResources().getQuantityString(R.plurals.restored_n, n, n));
                    build();
                } catch (Backup.NotABackup e) {
                    Ui.toast(this, getString(R.string.not_a_backup));
                } catch (IOException | RuntimeException e) {
                    Ui.toast(this, getString(R.string.import_failed, String.valueOf(e.getMessage())));
                }
            });
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        build();
    }

    private void deleteEverything() {
        Ui.confirm(this, getString(R.string.delete_everything_q), getString(R.string.delete_everything_msg),
                getString(R.string.delete_everything), () -> {
                    List<Long> all = new ArrayList<>();
                    for (Model.Task t : repo.tasks()) all.add(t.id);
                    for (Long id : all) Reminders.cancel(this, id);
                    repo.deleteEverything();
                    Ui.toast(this, getString(R.string.everything_deleted));
                    build();
                });
    }
}
