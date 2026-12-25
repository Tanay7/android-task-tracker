package io.github.tanay7.tasks.ui;

import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalTime;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.system.Reminders;

/** An alarm-style reminder, over the lock screen: done, snooze or stop. The sound is the notification's. */
public class AlarmActivity extends BaseActivity implements Repo.Listener {

    public static final String EXTRA_ID = "id";
    private long id;

    /** Android lets this app show alarms full screen (a switch in the phone's settings). */
    static boolean allowed(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        return nm == null || nm.canUseFullScreenIntent();
    }

    static void checkAllowed(BaseActivity a) {
        if (allowed(a)) return;
        show(new AlertDialog.Builder(a).setTitle(R.string.full_screen_alarms).setMessage(R.string.full_screen_ask)
                .setPositiveButton(R.string.open_settings, (d, w) -> openSettings(a))
                .setNegativeButton(android.R.string.cancel, null));
    }

    static void openSettings(BaseActivity a) {
        try {
            a.startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + a.getPackageName())));
        } catch (RuntimeException e) {
            Ui.toast(a, a.getString(R.string.not_available));
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        id = state != null ? state.getLong(EXTRA_ID) : getIntent().getLongExtra(EXTRA_ID, 0);
        repo.addListener(this);
        build();
        interceptBack(true, this::stop);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        id = intent.getLongExtra(EXTRA_ID, 0);
        build();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong(EXTRA_ID, id);
    }

    @Override
    protected void onDestroy() {
        repo.removeListener(this);
        super.onDestroy();
    }

    /** Over the lock screen, also with the app lock: it shows no more than the notification does. */
    @Override
    protected boolean isLockScreen() {
        return true;
    }

    /** Dealt with elsewhere (the notification's buttons). */
    @Override
    public void onDataChanged() {
        if (!isFinishing() && !open(id)) next();
    }

    private boolean open(long task) {
        Model.Task t = repo.task(task);
        return t != null && t.deleted == 0 && !Model.isClosed(repo.kind(t.statusId));
    }

    private void build() {
        if (!open(id)) {
            next();
            return;
        }
        Model.Task t = repo.task(id);
        LinearLayout root = Kit.column(this);
        root.setBackgroundColor(getColor(R.color.bg));
        LinearLayout c = Kit.column(this);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = Ui.dp(this, 24);
        c.setPadding(p, p, p, p);
        Ui.limitWidth(c, 560);
        LocalTime now = LocalTime.now();
        TextView time = Kit.bold(this, Ui.time(this, now.getHour() * 60 + now.getMinute()), 44, R.color.text);
        time.setGravity(Gravity.CENTER);
        c.addView(Kit.glyph(this, R.drawable.ic_alarm, getColor(R.color.primary), 72));
        c.addView(Kit.space(this, 16));
        c.addView(time);
        c.addView(Kit.space(this, 20));
        TextView title = Kit.lines(Kit.bold(this, t.title, 26, R.color.text), 5);
        title.setGravity(Gravity.CENTER);
        title.setAccessibilityHeading(true);
        c.addView(title);
        if (t.hasDue()) {
            TextView due = Kit.text(this, getString(R.string.due_x, Ui.due(this, t)), 16, R.color.text2);
            due.setGravity(Gravity.CENTER);
            due.setPadding(0, Ui.dp(this, 8), 0, 0);
            c.addView(due);
        }
        if (!t.notes.isEmpty()) {
            TextView notes = Kit.lines(Kit.text(this, t.notes, 15, R.color.text2), 4);
            notes.setGravity(Gravity.CENTER);
            notes.setPadding(0, Ui.dp(this, 10), 0, 0);
            c.addView(notes);
        }
        c.addView(Kit.space(this, 28));
        c.addView(big(Kit.button(this, getString(R.string.mark_done), 0, v -> {
            repo.setStatus(java.util.Collections.singletonList(id), repo.doneStatus());
            Reminders.dismiss(this, id);
            next();
        })));
        TextView label = Kit.text(this, getString(R.string.snooze_in), 13, R.color.text2);
        label.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 6));
        label.setGravity(Gravity.CENTER);
        c.addView(label);
        LinearLayout row = Kit.row(this);
        row.addView(Kit.button(this, getString(R.string.snooze_10m), 1, v -> snooze(10)), Kit.weight(1));
        row.addView(Kit.hspace(this, 10));
        row.addView(Kit.button(this, getString(R.string.one_hour), 1, v -> snooze(60)), Kit.weight(1));
        c.addView(row, Kit.lp(Kit.MATCH, Kit.WRAP));
        c.addView(Kit.space(this, 18));
        c.addView(big(Kit.button(this, getString(t.nag > 0 ? R.string.stop_reminding : R.string.stop_alarm), 2, v -> {
            if (t.nag > 0) repo.stopNagging(id);
            stop();
        })));
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout middle = Kit.column(this);
        middle.setGravity(Gravity.CENTER);
        middle.addView(c, Kit.lp(Kit.MATCH, Kit.WRAP));
        sv.addView(middle);
        root.addView(sv, Kit.lp(Kit.MATCH, Kit.MATCH));
        setContentView(root);
        Ui.applyInsets(root, middle, middle);
    }

    private TextView big(TextView b) {
        b.setLayoutParams(Kit.lp(Kit.MATCH, Ui.dp(this, 56)));
        return b;
    }

    private void snooze(int minutes) {
        repo.snooze(id, System.currentTimeMillis() + minutes * 60_000L);
        Reminders.dismiss(this, id);
        next();
    }

    private void stop() {
        Reminders.quiet(this, id);
        next();
    }

    /** Another alarm that still rings, or the end. */
    private void next() {
        List<Long> ringing = Reminders.ringing(this);
        ringing.remove(id);
        for (long other : ringing) {
            if (!open(other)) continue;
            id = other;
            build();
            return;
        }
        finish();
    }
}
