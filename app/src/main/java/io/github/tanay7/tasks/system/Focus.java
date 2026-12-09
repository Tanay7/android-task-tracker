package io.github.tanay7.tasks.system;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.time.Instant;
import java.time.ZoneId;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.ui.FocusActivity;
import io.github.tanay7.tasks.ui.MainActivity;

/**
 * The focus timer: focus sessions on one task with a short break after each and a long break after
 * every few. A focus session runs the task's own timer, so it counts as tracked time. How it stands
 * is kept in a small file of its own (never in a backup), and an alarm ends each session or break
 * on time even when the app is closed. A break ends in Ready: the next session waits for Start.
 */
public final class Focus {

    public static final int IDLE = 0, WORK = 1, BREAK = 2, LONG_BREAK = 3, READY = 4;

    static final String ACTION = "io.github.tanay7.tasks.FOCUS";
    static final String EXTRA_OP = "op";
    static final int OP_END = 0, OP_PAUSE = 1, OP_RESUME = 2, OP_NEXT = 3, OP_STOP = 4;
    private static final String FILE = "focus";
    private static final int NOTIFICATION_ID = 7000;

    private Focus() {}

    public static final class State {
        public long task;
        public int phase;
        /** When the session or break ends (while it runs). */
        public long end;
        /** Milliseconds left while paused; 0 while running. */
        public long left;
        /** How long the session or break is, in milliseconds. */
        public long length;
        /** Focus sessions finished on this task since it was started. */
        public int rounds;
        /** Focus sessions finished today. */
        public int today;
        long day;

        public boolean active() { return phase != IDLE; }
        public boolean timed() { return phase == WORK || phase == BREAK || phase == LONG_BREAK; }
        public boolean paused() { return timed() && left > 0; }
        public long remaining(long now) { return !timed() ? 0 : paused() ? left : Math.max(0, end - now); }
        public boolean onBreak() { return phase == BREAK || phase == LONG_BREAK; }
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    private static long day(long millis) {
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay();
    }

    public static State state(Context c) {
        return state(c, System.currentTimeMillis());
    }

    static State state(Context c, long now) {
        SharedPreferences p = sp(c);
        State s = new State();
        s.task = p.getLong("task", 0);
        s.phase = p.getInt("phase", IDLE);
        s.end = p.getLong("end", 0);
        s.left = p.getLong("left", 0);
        s.length = p.getLong("length", 0);
        s.rounds = p.getInt("rounds", 0);
        s.day = p.getLong("day", 0);
        s.today = s.day == day(now) ? p.getInt("today", 0) : 0;
        if (s.phase < IDLE || s.phase > READY) s.phase = IDLE;
        return s;
    }

    /** Whether the focus timer shows this task's running timer (so it needs no notification of its own). */
    static boolean covers(Context c, long task) {
        State s = state(c);
        return s.phase == WORK && s.task == task;
    }

    // ---------------------------------------------------------------- what the buttons do

    /** Starts a focus session on the task now; one on another task ends first. */
    public static void start(Context c, long task) {
        start(c, task, System.currentTimeMillis());
    }

    static void start(Context c, long task, long now) {
        State s = state(c, now);
        advance(c, s, now);
        if (s.active() && s.task != task) {
            end(c, s, now);
            s.rounds = 0;
        } else if (s.phase == WORK) {
            return;
        }
        s.task = task;
        begin(c, s, WORK, now);
        commit(c, s, false);
    }

    public static void pause(Context c) {
        pause(c, System.currentTimeMillis());
    }

    static void pause(Context c, long now) {
        State s = state(c, now);
        boolean ended = advance(c, s, now);
        if (s.timed() && !s.paused()) {
            s.left = Math.max(1, s.end - now);
            if (s.phase == WORK) Repo.get(c).stopTimer(s.task, now);
        }
        commit(c, s, ended);
    }

    public static void resume(Context c) {
        resume(c, System.currentTimeMillis());
    }

    static void resume(Context c, long now) {
        State s = state(c, now);
        if (!s.paused()) return;
        s.end = now + s.left;
        s.left = 0;
        if (s.phase == WORK) Repo.get(c).startTimer(s.task, now);
        commit(c, s, false);
    }

    /** A focus session: ends it early and takes the break. A break or Ready: starts the next session. */
    public static void next(Context c) {
        next(c, System.currentTimeMillis());
    }

    static void next(Context c, long now) {
        State s = state(c, now);
        if (!s.active()) return;
        if (advance(c, s, now) && s.onBreak()) {
            // the session ran out just now: that was the step
            commit(c, s, false);
            return;
        }
        if (s.phase == WORK) {
            if (s.paused()) s.left = 0;
            finishWork(c, s, now);
        } else {
            begin(c, s, WORK, now);
        }
        commit(c, s, false);
    }

    public static void stop(Context c) {
        stop(c, System.currentTimeMillis());
    }

    static void stop(Context c, long now) {
        State s = state(c, now);
        advance(c, s, now);
        end(c, s, now);
        commit(c, s, false);
    }

    /**
     * Ends whatever has run out (from the alarm, or while the timer is on screen) and, when something
     * did, says so with a sound. The task may have gone (deleted, or a restore): then it all stops.
     */
    public static void check(Context c) {
        check(c, System.currentTimeMillis());
    }

    static void check(Context c, long now) {
        State s = state(c, now);
        if (!s.active()) return;
        Model.Task t = Repo.get(c).task(s.task);
        if (t == null || t.deleted != 0) {
            end(c, s, now);
            commit(c, s, false);
            return;
        }
        if (advance(c, s, now)) commit(c, s, true);
    }

    /** After a restart or a clock change: the alarm again, and the notification. */
    static void restore(Context c) {
        State s = state(c);
        if (!s.active()) return;
        check(c);
        commit(c, state(c), false);
    }

    // ---------------------------------------------------------------- the steps

    private static void begin(Context c, State s, int phase, long at) {
        Prefs prefs = new Prefs(c);
        int minutes = phase == WORK ? prefs.focusWork() : phase == BREAK ? prefs.focusBreak() : prefs.focusLongBreak();
        s.phase = phase;
        s.length = minutes * 60_000L;
        s.end = at + s.length;
        s.left = 0;
        if (phase == WORK) Repo.get(c).startTimer(s.task, at);
    }

    /** The session is done at {@code at}: its time is tracked up to then, and a break starts then. */
    private static void finishWork(Context c, State s, long at) {
        Repo.get(c).stopTimer(s.task, at);
        long d = day(at);
        s.today = s.day == d ? s.today + 1 : 1;
        s.day = d;
        s.rounds++;
        begin(c, s, s.rounds % new Prefs(c).focusRounds() == 0 ? LONG_BREAK : BREAK, at);
    }

    /** Moves past every session and break that ran out by {@code now}; whether any did. */
    static boolean advance(Context c, State s, long now) {
        boolean any = false;
        while (s.timed() && !s.paused() && s.end <= now) {
            any = true;
            if (s.phase == WORK) {
                finishWork(c, s, s.end);
            } else {
                s.phase = READY;
                s.end = 0;
                s.length = 0;
            }
        }
        return any;
    }

    private static void end(Context c, State s, long now) {
        if (s.phase == WORK && !s.paused()) Repo.get(c).stopTimer(s.task, now);
        s.phase = IDLE;
        s.task = 0;
        s.end = s.left = s.length = 0;
        s.rounds = 0;
    }

    private static void commit(Context c, State s, boolean alert) {
        sp(c).edit().putLong("task", s.task).putInt("phase", s.phase).putLong("end", s.end).putLong("left", s.left)
                .putLong("length", s.length).putInt("rounds", s.rounds).putLong("day", s.day).putInt("today", s.today)
                .commit();
        schedule(c, s);
        show(c, s, alert);
        Reminders.updateTimers(c);
    }

    // ---------------------------------------------------------------- alarm and notification

    private static PendingIntent op(Context c, int op) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION).putExtra(EXTRA_OP, op);
        return PendingIntent.getBroadcast(c, NOTIFICATION_ID + op, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void schedule(Context c, State s) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        PendingIntent pi = op(c, OP_END);
        if (!s.timed() || s.paused()) {
            am.cancel(pi);
        } else if (am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.end, pi);
        } else {
            // without the exact-alarm permission it may be a little late; the screen itself is on time
            am.setWindow(AlarmManager.RTC_WAKEUP, s.end, 60_000L, pi);
        }
    }

    static String phaseName(Context c, State s) {
        if (s.paused()) return c.getString(R.string.paused);
        switch (s.phase) {
            case WORK: return c.getString(R.string.focus);
            case BREAK: return c.getString(R.string.short_break);
            case LONG_BREAK: return c.getString(R.string.long_break);
            case READY: return c.getString(R.string.focus_ready);
            default: return "";
        }
    }

    private static void show(Context c, State s, boolean alert) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        if (!s.active()) {
            nm.cancel(NOTIFICATION_ID);
            return;
        }
        if (!nm.areNotificationsEnabled()) return;
        Model.Task t = Repo.get(c).task(s.task);
        String task = t == null ? "" : t.title;
        Intent main = new Intent(c, MainActivity.class);
        Intent focus = new Intent(c, FocusActivity.class);
        PendingIntent open = PendingIntent.getActivities(c, NOTIFICATION_ID, new Intent[]{main, focus},
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, alert ? Reminders.CHANNEL_FOCUS : Reminders.CHANNEL_TIMER)
                .setSmallIcon(R.drawable.ic_timer)
                .setColor(c.getColor(R.color.brand))
                .setContentIntent(open)
                .setOngoing(s.timed())
                .setOnlyAlertOnce(!alert)
                .setCategory(s.timed() ? Notification.CATEGORY_STOPWATCH : Notification.CATEGORY_REMINDER);
        if (s.timed() && !s.paused()) {
            b.setUsesChronometer(true).setChronometerCountDown(true).setShowWhen(true).setWhen(s.end);
        } else {
            b.setShowWhen(false);
        }
        String text;
        if (s.phase == WORK) {
            b.setContentTitle(task);
            text = s.paused() ? c.getString(R.string.focus_paused_left, clock(s.left))
                    : c.getString(R.string.focus_session_n, s.rounds % new Prefs(c).focusRounds() + 1, new Prefs(c).focusRounds());
        } else if (s.onBreak()) {
            b.setContentTitle(alert ? c.getString(R.string.focus_break_now) : phaseName(c, s));
            text = c.getString(R.string.focus_then, task);
        } else {
            b.setContentTitle(c.getString(R.string.focus_break_over));
            text = c.getString(R.string.focus_next_on, task);
        }
        b.setContentText(text);
        if (s.timed()) {
            b.addAction(new Notification.Action.Builder(null, c.getString(s.paused() ? R.string.resume : R.string.pause),
                    op(c, s.paused() ? OP_RESUME : OP_PAUSE)).build());
        }
        if (s.onBreak() || s.phase == READY) {
            b.addAction(new Notification.Action.Builder(null, c.getString(s.phase == READY ? R.string.start : R.string.skip_break),
                    op(c, OP_NEXT)).build());
        }
        b.addAction(new Notification.Action.Builder(null, c.getString(R.string.stop), op(c, OP_STOP)).build());
        nm.notify(NOTIFICATION_ID, b.build());
    }

    /** "12:05" left, or "1:02:05". */
    public static String clock(long millis) {
        long sec = (millis + 999) / 1000;
        if (sec >= 3600) return String.format(java.util.Locale.getDefault(), "%d:%02d:%02d", sec / 3600, (sec / 60) % 60, sec % 60);
        return String.format(java.util.Locale.getDefault(), "%d:%02d", sec / 60, sec % 60);
    }

    /** The notification's buttons and the alarm. */
    static void onAction(Context c, int op) {
        switch (op) {
            case OP_PAUSE: pause(c); break;
            case OP_RESUME: resume(c); break;
            case OP_NEXT: next(c); break;
            case OP_STOP: stop(c); break;
            default: check(c); break;
        }
    }
}
