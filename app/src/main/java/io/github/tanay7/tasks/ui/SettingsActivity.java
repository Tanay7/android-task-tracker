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

import java.util.ArrayList;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.system.Reminders;

/** Appearance, organising, behaviour, notifications, backup and data. Everything stays on the device. */
public class SettingsActivity extends BaseActivity {

    private static final int REQ_NOTIFY = 4;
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
        guide();
        appearance();
        organise();
        behaviour();
        quickAccess();
        notifications();
        data();
        privacy();
        about();
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    private LinearLayout section(int title) {
        return Kit.section(this, list, getString(title));
    }

    private LinearLayout row(LinearLayout card, int icon, CharSequence title, CharSequence subtitle, CharSequence value, Runnable onClick) {
        return Kit.settingRow(this, card, icon, title, subtitle, value, onClick);
    }

    private void toggle(LinearLayout card, CharSequence title, CharSequence subtitle, boolean on, Kit.BoolCallback cb) {
        Kit.settingSwitch(this, card, title, subtitle, on, cb);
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
        row(card, R.drawable.ic_flame, getString(R.string.habits), getString(R.string.habits_sub), null, () -> More.habits(this));
        row(card, R.drawable.ic_target, getString(R.string.goals), getString(R.string.goals_sub), null, () -> More.goals(this));
        int templates = io.github.tanay7.tasks.data.Templates.list(prefs).size();
        row(card, R.drawable.ic_bookmark, getString(R.string.templates), getResources().getQuantityString(R.plurals.n_templates,
                templates, templates), null, this::manageTemplates);
        row(card, R.drawable.ic_tag, getString(R.string.tags), getString(R.string.tags_sub),
                String.valueOf(repo.tags().size()), () -> manage(ManageActivity.TAGS));
        row(card, R.drawable.ic_magic, getString(R.string.rules), getString(R.string.rules_sub), String.valueOf(repo.rules().all().size()),
                () -> manage(ManageActivity.RULES));
        row(card, R.drawable.ic_table, getString(R.string.fields), getString(R.string.fields_sub), String.valueOf(repo.fields().size()),
                () -> manage(ManageActivity.FIELDS));
        int trash = repo.trash().size() + repo.notes().trash().size();
        row(card, R.drawable.ic_delete, getString(R.string.trash), prefs.trashDays() > 0
                ? getString(R.string.trash_sub, prefs.trashDays()) : getString(R.string.trash_sub_never),
                String.valueOf(trash), () -> manage(ManageActivity.TRASH));
    }

    private void manage(int mode) {
        startActivity(new Intent(this, ManageActivity.class).putExtra(ManageActivity.EXTRA_MODE, mode));
    }

    /** Adding tasks from outside the app. */
    private void quickAccess() {
        LinearLayout card = section(R.string.quick_access);
        row(card, R.drawable.ic_add, getString(R.string.add_tile), getString(R.string.add_tile_sub), null, () -> Tips.addTile(this, false));
        row(card, R.drawable.ic_thought, getString(R.string.add_thought_tile), getString(R.string.add_thought_tile_sub), null, () -> Tips.addTile(this, true));
        row(card, R.drawable.ic_apps, getString(R.string.add_widget), getString(R.string.add_widget_sub), null, () -> Tips.addWidget(this));
    }

    private void behaviour() {
        LinearLayout card = section(R.string.behaviour);
        String[] tabs = new String[MainActivity.TAB_ORDER.length];
        int first = 0;
        for (int i = 0; i < tabs.length; i++) {
            tabs[i] = getString(MainActivity.TAB_NAMES[MainActivity.TAB_ORDER[i]]);
            if (MainActivity.TAB_ORDER[i] == prefs.startTab()) first = i;
        }
        final int start = first;
        row(card, R.drawable.ic_apps, getString(R.string.start_screen), null, tabs[start], () -> single(R.string.start_screen, tabs, start, i -> {
            prefs.startTab(MainActivity.TAB_ORDER[i]);
            build();
        }));
        String[] week = {getString(R.string.monday), getString(R.string.sunday)};
        row(card, R.drawable.ic_calendar, getString(R.string.week_starts), null, week[prefs.weekStartsSunday() ? 1 : 0],
                () -> single(R.string.week_starts, week, prefs.weekStartsSunday() ? 1 : 0, i -> {
                    prefs.weekStartsSunday(i == 1);
                    build();
                }));
        toggle(card, getString(R.string.phone_calendar), getString(R.string.phone_calendar_sub),
                io.github.tanay7.tasks.system.PhoneCalendar.on(this), on -> {
                    prefs.phoneCalendar(on);
                    if (on && !io.github.tanay7.tasks.system.PhoneCalendar.allowed(this)) {
                        requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, MainActivity.REQ_CALENDAR);
                    }
                });
        String[] pr = Ui.priorities(this);
        row(card, R.drawable.ic_flag, getString(R.string.default_priority), getString(R.string.default_priority_sub),
                pr[Math.max(0, Math.min(pr.length - 1, prefs.defaultPriority()))],
                () -> single(R.string.default_priority, pr, prefs.defaultPriority(), i -> {
                    prefs.defaultPriority(i);
                    build();
                }));
        row(card, R.drawable.ic_money, getString(R.string.currency), getString(R.string.currency_sub), prefs.currency(), () ->
                Pickers.text(this, getString(R.string.currency), prefs.currency(), R.string.currency_hint, false, v -> {
                    prefs.currency(v.length() > 5 ? v.substring(0, 5) : v);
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
        toggle(card, getString(R.string.swipe_tasks), getString(R.string.swipe_tasks_sub), prefs.swipe(), prefs::swipe);
        toggle(card, getString(R.string.thoughts_on_today), getString(R.string.thoughts_on_today_sub), prefs.thoughtsToday(), prefs::thoughtsToday);
        toggle(card, getString(R.string.suggest_title), getString(R.string.suggest_sub), prefs.suggest(), prefs::suggest);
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
        boolean full = AlarmActivity.allowed(this);
        row(card, R.drawable.ic_alarm, getString(R.string.full_screen_alarms),
                getString(full ? R.string.full_screen_on : R.string.full_screen_off), null, () -> AlarmActivity.openSettings(this));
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

    private static final int REQ_SET_PIN = 31, REQ_REMOVE_PIN = 32;
    private static final int[] LOCK_DELAYS = {0, 60, 300, 900, 3600};

    private void privacy() {
        LinearLayout card = section(R.string.privacy_section);
        boolean on = prefs.lockEnabled();
        toggle(card, getString(R.string.app_lock), getString(R.string.app_lock_sub), on, v -> {
            if (v && !prefs.lockEnabled()) startActivityForResult(LockActivity.setPin(this), REQ_SET_PIN);
            else if (!v && prefs.lockEnabled()) startActivityForResult(LockActivity.checkPin(this), REQ_REMOVE_PIN);
        });
        if (on) {
            row(card, R.drawable.ic_lock, getString(R.string.change_pin), null, null,
                    () -> startActivityForResult(LockActivity.setPin(this), REQ_SET_PIN));
            if (LockActivity.biometricAvailable(this)) {
                toggle(card, getString(R.string.biometric_unlock), getString(R.string.biometric_unlock_sub), prefs.biometric(),
                        prefs::biometric);
            }
            String[] delays = {getString(R.string.lock_immediately), getString(R.string.lock_1_min), getString(R.string.lock_5_min),
                    getString(R.string.lock_15_min), getString(R.string.lock_1_hour)};
            int cur = 0;
            for (int i = 0; i < LOCK_DELAYS.length; i++) if (LOCK_DELAYS[i] == prefs.lockDelay()) cur = i;
            final int chosen = cur;
            row(card, R.drawable.ic_timer, getString(R.string.lock_after), null, delays[cur],
                    () -> single(R.string.lock_after, delays, chosen, i -> {
                        prefs.lockDelay(LOCK_DELAYS[i]);
                        build();
                    }));
        }
        toggle(card, getString(R.string.secure_screen), getString(R.string.secure_screen_sub), prefs.secureScreen(), v -> {
            prefs.secureScreen(v);
            if (v) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
            else getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_REMOVE_PIN && resultCode == RESULT_OK) prefs.clearPin();
        if (requestCode == REQ_SET_PIN || requestCode == REQ_REMOVE_PIN) build();
    }

    private void manageTemplates() {
        List<io.github.tanay7.tasks.data.Templates.Template> all = io.github.tanay7.tasks.data.Templates.list(prefs);
        if (all.isEmpty()) {
            show(new AlertDialog.Builder(this).setTitle(R.string.templates).setMessage(R.string.templates_none)
                    .setPositiveButton(android.R.string.ok, null));
            return;
        }
        String[] names = new String[all.size()];
        for (int i = 0; i < names.length; i++) names[i] = all.get(i).name;
        show(new AlertDialog.Builder(this).setTitle(R.string.templates).setItems(names, (d, w) ->
                Ui.confirm(this, getString(R.string.delete_template_q, names[w]), getString(R.string.delete_template_msg),
                        getString(R.string.delete), () -> {
                            io.github.tanay7.tasks.data.Templates.delete(prefs, names[w]);
                            build();
                        })).setNegativeButton(android.R.string.cancel, null));
    }

    private void data() {
        LinearLayout card = section(R.string.data);
        row(card, R.drawable.ic_save, getString(R.string.backup_restore), BackupActivity.summary(this, prefs), null,
                () -> startActivity(new Intent(this, BackupActivity.class)));
        row(card, R.drawable.ic_sparkle, getString(R.string.add_samples), getString(R.string.add_samples_sub), null, () -> {
            repo.addSamples();
            Ui.toast(this, getString(R.string.samples_added));
            build();
        });
        TextView danger = (TextView) ((LinearLayout) row(card, R.drawable.ic_warning, getString(R.string.delete_everything),
                getString(R.string.delete_everything_sub), null, this::deleteEverything).getChildAt(2)).getChildAt(0);
        danger.setTextColor(getColor(R.color.danger));
    }

    private void guide() {
        LinearLayout card = Kit.card(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 4));
        row(card, R.drawable.ic_help, getString(R.string.how_to_use), getString(R.string.how_to_use_sub), null,
                () -> startActivity(GuideActivity.open(this, null)));
        list.addView(card, Kit.lp(Kit.MATCH, Kit.WRAP));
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
        row(card, R.drawable.ic_sparkle, getString(R.string.built_by), null, null, null);
        row(card, R.drawable.ic_lock, getString(R.string.privacy), getString(R.string.privacy_sub), null, null);
        row(card, R.drawable.ic_note, getString(R.string.quick_add_help), getString(R.string.quick_add_help_sub), null,
                () -> startActivity(GuideActivity.open(this, "quick")));
        row(card, R.drawable.ic_font, getString(R.string.licenses), getString(R.string.licenses_sub), null, null);
        int problems = io.github.tanay7.tasks.system.ProblemReports.list(this).size();
        row(card, R.drawable.ic_warning, getString(R.string.problem_reports), problems == 0 ? getString(R.string.problem_none)
                : getResources().getQuantityString(R.plurals.n_problems, problems, problems), null, () -> Problems.list(this));
    }

    // ---------------------------------------------------------------- helpers

    private void single(int title, String[] items, int checked, Kit.IntCallback cb) {
        show(new AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(items, checked, (d, w) -> {
            d.dismiss();
            cb.on(w);
        }).setNegativeButton(android.R.string.cancel, null));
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
