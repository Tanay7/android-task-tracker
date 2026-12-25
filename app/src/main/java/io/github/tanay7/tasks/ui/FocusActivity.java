package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.system.Focus;

/**
 * The focus timer on screen: a ring counting down the session or break, its buttons, the sessions
 * done, and the lengths. Everything it does goes through {@link Focus}, which also runs it while
 * this screen is closed.
 */
public class FocusActivity extends BaseActivity {

    static final String EXTRA_TASK = "task";
    static final int[] WORK = {10, 15, 20, 25, 30, 40, 45, 50, 60, 90};
    static final int[] BREAKS = {1, 2, 3, 5, 10, 15};
    static final int[] LONG_BREAKS = {10, 15, 20, 25, 30, 45};
    static final int[] ROUNDS = {2, 3, 4, 5, 6, 8};

    static Intent open(Context c, long task) {
        return new Intent(c, FocusActivity.class).putExtra(EXTRA_TASK, task);
    }

    private final Handler ticker = new Handler(Looper.getMainLooper());
    /** The task to start on when the timer is not on one. */
    private long chosen;
    private RingView ring;
    private TextView taskTitle, hint, stats;
    private LinearLayout dots, buttons, other, lengths;
    private String shown = "";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        chosen = getIntent().getLongExtra(EXTRA_TASK, 0);
        LinearLayout col = screen(getString(R.string.focus_timer));
        help("focus");
        taskTitle = Kit.lines(Kit.bold(this, "", 20, R.color.text), 2);
        taskTitle.setGravity(Gravity.CENTER);
        taskTitle.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 16));
        col.addView(taskTitle, Kit.lp(Kit.MATCH, Kit.WRAP));
        ring = new RingView(this, getColor(R.color.track), getColor(R.color.primary), getColor(R.color.text), getColor(R.color.text2));
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(Ui.dp(this, 240), Ui.dp(this, 240));
        rl.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(ring, rl);
        dots = Kit.row(this);
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 4));
        col.addView(dots, Kit.lp(Kit.MATCH, Kit.WRAP));
        hint = Kit.text(this, "", 14, R.color.text2);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(Ui.dp(this, 16), Ui.dp(this, 4), Ui.dp(this, 16), Ui.dp(this, 12));
        col.addView(hint, Kit.lp(Kit.MATCH, Kit.WRAP));
        buttons = Kit.row(this);
        buttons.setGravity(Gravity.CENTER);
        col.addView(buttons, Kit.lp(Kit.MATCH, Kit.WRAP));
        other = Kit.column(this);
        other.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(other, Kit.lp(Kit.MATCH, Kit.WRAP));
        stats = Kit.text(this, "", 13, R.color.text3);
        stats.setGravity(Gravity.CENTER);
        stats.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 8));
        col.addView(stats, Kit.lp(Kit.MATCH, Kit.WRAP));
        lengths = Kit.column(this);
        col.addView(lengths, Kit.lp(Kit.MATCH, Kit.WRAP));
        fillLengths();
        update();
    }

    @Override
    protected void onResume() {
        super.onResume();
        shown = "";
        tick();
    }

    @Override
    protected void onPause() {
        super.onPause();
        ticker.removeCallbacksAndMessages(null);
    }

    private void tick() {
        ticker.removeCallbacksAndMessages(null);
        Focus.check(this);
        update();
        ticker.postDelayed(this::tick, 250);
    }

    /** The task on screen: the timer's, else the one this screen was opened for. */
    private long taskId(Focus.State s) {
        return s.active() ? s.task : chosen;
    }

    private void update() {
        Focus.State s = Focus.state(this);
        long now = System.currentTimeMillis();
        long id = taskId(s);
        Model.Task t = id == 0 ? null : repo.task(id);
        int rounds = prefs.focusRounds();
        long remaining = s.timed() ? s.remaining(now) : prefs.focusWork() * 60_000L;
        float fraction = s.timed() && s.length > 0 ? remaining / (float) s.length : s.active() ? 0f : 1f;
        ring.set(fraction, Focus.clock(remaining), s.active() ? phaseName(s) : getString(R.string.focus));
        String key = s.phase + "/" + s.paused() + "/" + id + "/" + s.rounds + "/" + s.today + "/" + (t == null ? "" : t.title + t.spent)
                + "/" + rounds;
        if (key.equals(shown)) return;
        shown = key;

        ring.setArcColor(getColor(s.onBreak() ? R.color.success : R.color.primary));
        boolean running = s.timed() && !s.paused();
        if (running) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        taskTitle.setText(t == null ? "" : t.title);
        taskTitle.setVisibility(t == null ? View.GONE : View.VISIBLE);
        if (t != null) {
            final long open = t.id;
            Kit.clickable(taskTitle, v -> startActivity(new Intent(this, TaskActivity.class).putExtra(TaskActivity.EXTRA_ID, open)));
        }

        dots.removeAllViews();
        int done = s.phase == Focus.LONG_BREAK ? rounds : s.rounds % rounds;
        for (int i = 0; i < rounds; i++) {
            View d = Kit.dot(this, getColor(i < done ? R.color.primary : R.color.track), 10);
            ((LinearLayout.LayoutParams) d.getLayoutParams()).setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
            dots.addView(d);
        }
        dots.setContentDescription(getString(R.string.focus_session_n, Math.min(done + 1, rounds), rounds));
        dots.setVisibility(s.active() ? View.VISIBLE : View.INVISIBLE);

        if (t == null) hint.setText(R.string.focus_no_task);
        else if (s.phase == Focus.READY) hint.setText(R.string.focus_ready_hint);
        else if (s.onBreak()) hint.setText(getString(R.string.focus_then, t.title));
        else if (s.phase == Focus.WORK) hint.setText(getString(R.string.focus_session_n, s.rounds % rounds + 1, rounds));
        else hint.setText(R.string.focus_idle_hint);

        buttons.removeAllViews();
        if (s.timed()) {
            button(getString(s.paused() ? R.string.resume : R.string.pause), 0, s.paused() ? R.drawable.ic_play : R.drawable.ic_pause,
                    () -> {
                        if (s.paused()) Focus.resume(this);
                        else Focus.pause(this);
                    });
            button(getString(s.phase == Focus.WORK ? R.string.break_now : R.string.skip_break), 1, 0, () -> Focus.next(this));
            button(getString(R.string.stop), 2, 0, () -> Focus.stop(this));
        } else if (s.phase == Focus.READY) {
            button(getString(R.string.start), 0, R.drawable.ic_play, () -> Focus.next(this));
            button(getString(R.string.stop), 2, 0, () -> Focus.stop(this));
        } else if (t != null) {
            button(getString(R.string.start_focus), 0, R.drawable.ic_play, () -> Focus.start(this, chosen));
        }

        other.removeAllViews();
        if (s.active() && chosen != 0 && chosen != s.task) {
            Model.Task mine = repo.task(chosen);
            if (mine != null) {
                TextView note = Kit.text(this, getString(R.string.focus_on_other, t == null ? "" : t.title), 13, R.color.text3);
                note.setGravity(Gravity.CENTER);
                note.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 4));
                other.addView(note, Kit.lp(Kit.MATCH, Kit.WRAP));
                other.addView(Kit.button(this, getString(R.string.focus_switch), 2, v -> {
                    Focus.start(this, chosen);
                    shown = "";
                    update();
                }));
            }
        }

        String line = getResources().getQuantityString(R.plurals.n_focus_today, s.today, s.today);
        if (t != null) line += " · " + getString(R.string.focus_tracked, Ui.duration(this, t.spentNow(now)));
        stats.setText(line);
    }

    private String phaseName(Focus.State s) {
        if (s.paused()) return getString(R.string.paused);
        switch (s.phase) {
            case Focus.WORK: return getString(R.string.focus);
            case Focus.BREAK: return getString(R.string.short_break);
            case Focus.LONG_BREAK: return getString(R.string.long_break);
            default: return getString(R.string.focus_ready);
        }
    }

    private void button(String text, int style, int icon, Runnable r) {
        TextView b = Kit.button(this, text, style, v -> {
            r.run();
            shown = "";
            update();
        });
        if (icon != 0) {
            android.graphics.drawable.Drawable d = getDrawable(icon).mutate();
            int sz = Ui.dp(this, 20);
            d.setBounds(0, 0, sz, sz);
            d.setTint(getColor(style == 0 ? R.color.on_primary : R.color.primary));
            b.setCompoundDrawablesRelative(d, null, null, null);
            b.setCompoundDrawablePadding(Ui.dp(this, 6));
        }
        LinearLayout.LayoutParams lp = Kit.lp(Kit.WRAP, Kit.WRAP);
        lp.setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        buttons.addView(b, lp);
    }

    // ---------------------------------------------------------------- lengths

    private void fillLengths() {
        lengths.removeAllViews();
        LinearLayout card = Kit.section(this, lengths, getString(R.string.focus_lengths));
        length(card, R.drawable.ic_timer, getString(R.string.focus), WORK, prefs.focusWork(), false, prefs::focusWork);
        length(card, 0, getString(R.string.short_break), BREAKS, prefs.focusBreak(), false, prefs::focusBreak);
        length(card, 0, getString(R.string.long_break), LONG_BREAKS, prefs.focusLongBreak(), false, prefs::focusLongBreak);
        length(card, 0, getString(R.string.long_break_after), ROUNDS, prefs.focusRounds(), true, prefs::focusRounds);
    }

    private void length(LinearLayout card, int icon, String title, int[] values, int current, boolean sessions, Kit.IntCallback set) {
        String[] labels = new String[values.length];
        int checked = -1;
        for (int i = 0; i < values.length; i++) {
            labels[i] = label(values[i], sessions);
            if (values[i] == current) checked = i;
        }
        final int sel = checked;
        Kit.settingRow(this, card, icon, title, null, label(current, sessions), () ->
                show(new android.app.AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(labels, sel, (d, w) -> {
                    d.dismiss();
                    set.on(values[w]);
                    fillLengths();
                    shown = "";
                    update();
                }).setNegativeButton(android.R.string.cancel, null)));
    }

    private String label(int v, boolean sessions) {
        return sessions ? getResources().getQuantityString(R.plurals.n_sessions, v, v) : Ui.duration(this, v * 60L);
    }
}
