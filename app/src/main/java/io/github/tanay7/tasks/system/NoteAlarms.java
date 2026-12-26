package io.github.tanay7.tasks.system;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.time.LocalDate;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Habits;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Notes;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.ui.MainActivity;
import io.github.tanay7.tasks.ui.NoteActivity;

/**
 * Reminders of notes, of single things on a checklist, and of habits. One alarm for whatever is
 * next; when it rings, everything due since the last time shows, also what came while the phone
 * was off (up to a day late).
 */
public final class NoteAlarms {

    static final String TAG_NOTE = "note", TAG_ITEM = "item", TAG_HABIT = "habit";
    private static final String CHECKED = "notes_checked";
    private static final long DAY = 86_400_000L;

    private NoteAlarms() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("alarms", Context.MODE_PRIVATE);
    }

    /** What rang up to: since the last check, but at most a day back. */
    private static long since(Context c, long now) {
        long checked = prefs(c).getLong(CHECKED, now);
        return Math.max(now - DAY, Math.min(checked, now));
    }

    /** Sets the alarm for the next reminder, or none. */
    public static void schedule(Context c) {
        long now = System.currentTimeMillis();
        SharedPreferences sp = prefs(c);
        if (!sp.contains(CHECKED)) sp.edit().putLong(CHECKED, now).apply();
        long next = next(Repo.get(c), since(c, now), now);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        PendingIntent pi = Reminders.alarm(c, AlarmReceiver.ACTION_NOTES, -2);
        if (next == Long.MAX_VALUE) am.cancel(pi);
        else if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
        else am.setWindow(AlarmManager.RTC_WAKEUP, next, 5 * 60_000L, pi);
    }

    /** The first reminder after {@code since}, or Long.MAX_VALUE. */
    static long next(Repo repo, long since, long now) {
        long next = Long.MAX_VALUE;
        for (Model.Note n : repo.notes().every()) {
            if (n.remindAt > since) next = Math.min(next, n.remindAt);
            for (Model.NoteItem i : n.items) if (i.remindAt > since && !i.done()) next = Math.min(next, i.remindAt);
        }
        long today = Repo.dateTime(now).toLocalDate().toEpochDay();
        for (Model.Habit h : repo.habits().all()) {
            if (h.archived || h.remind < 0) continue;
            for (long d = today; d < today + 8; d++) {
                long at = Repo.millis(LocalDate.ofEpochDay(d), h.remind);
                if (!Habits.isFor(h, d) || at <= since || Habits.done(h, d)) continue;
                next = Math.min(next, at);
                break;
            }
        }
        return next;
    }

    /** The alarm: shows what is due and sets the next one. */
    static void ring(Context c) {
        Repo repo = Repo.get(c);
        long now = System.currentTimeMillis(), since = since(c, now);
        for (Model.Note n : repo.notes().every()) {
            if (n.remindAt > since && n.remindAt <= now) show(c, n);
            for (Model.NoteItem i : n.items) if (i.remindAt > since && i.remindAt <= now && !i.done()) show(c, n, i);
        }
        long today = Repo.dateTime(now).toLocalDate().toEpochDay();
        for (Model.Habit h : repo.habits().on(today)) {
            if (h.remind < 0 || Habits.done(h, today)) continue;
            long at = Repo.millis(LocalDate.ofEpochDay(today), h.remind);
            if (at > since && at <= now) show(c, h, today);
        }
        prefs(c).edit().putLong(CHECKED, now).apply();
        schedule(c);
        NotesWidget.updateAll(c);
    }

    private static Notification.Builder builder(Context c, String title, String text) {
        return new Notification.Builder(c, Reminders.CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setColor(c.getColor(R.color.brand));
    }

    private static void post(Context c, String tag, long id, Notification.Builder b) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null && nm.areNotificationsEnabled()) nm.notify(tag, (int) id, b.build());
    }

    private static Notification.Action action(Context c, int text, String action, long id) {
        return new Notification.Action.Builder(null, c.getString(text), Reminders.alarm(c, action, id)).build();
    }

    private static String name(Context c, Model.Note n) {
        return !n.title.isEmpty() ? n.title : c.getString(n.kind == Notes.KIND_LIST ? R.string.checklist
                : n.kind == Notes.KIND_THOUGHT ? R.string.thought : R.string.note);
    }

    /** Opens the Notes page: its lists and "notes", or the "thoughts". */
    static PendingIntent notes(Context c, String part) {
        Intent i = new Intent(c, MainActivity.class).setAction("open-" + part).putExtra(MainActivity.EXTRA_TAB, Prefs.TAB_NOTES)
                .putExtra(MainActivity.EXTRA_GO, part).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c, 1000 + Prefs.TAB_NOTES, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void show(Context c, Model.Note n) {
        String text = n.body;
        if (n.kind == Notes.KIND_LIST) {
            StringBuilder b = new StringBuilder();
            for (Model.NoteItem i : n.items) if (!i.done() && b.length() < 400) b.append(b.length() > 0 ? "\n" : "").append("• ").append(i.title);
            text = b.toString();
        }
        PendingIntent open = notes(c, "notes");
        if (n.kind == Notes.KIND_THOUGHT) open = notes(c, "thoughts");
        if (n.kind == Notes.KIND_TEXT) {
            open = PendingIntent.getActivity(c, (int) n.id, new Intent(c, NoteActivity.class).setAction("open-note")
                            .putExtra(NoteActivity.EXTRA_ID, n.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        }
        post(c, TAG_NOTE, n.id, builder(c, name(c, n), text.length() > 1000 ? text.substring(0, 1000) : text).setContentIntent(open)
                .addAction(action(c, R.string.snooze_1h, AlarmReceiver.ACTION_NOTE_SNOOZE, n.id)));
    }

    private static void show(Context c, Model.Note n, Model.NoteItem i) {
        post(c, TAG_ITEM, i.id, builder(c, i.title, name(c, n)).setContentIntent(notes(c, "notes"))
                .addAction(action(c, R.string.mark_done, AlarmReceiver.ACTION_ITEM_DONE, i.id))
                .addAction(action(c, R.string.snooze_1h, AlarmReceiver.ACTION_ITEM_SNOOZE, i.id)));
    }

    private static void show(Context c, Model.Habit h, long today) {
        int streak = Habits.streak(h, today);
        String text = streak > 0 ? c.getResources().getQuantityString(R.plurals.habit_keep, streak, streak) : c.getString(R.string.habit_start);
        Intent open = new Intent(c, io.github.tanay7.tasks.ui.HabitsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        post(c, TAG_HABIT, h.id, builder(c, (h.emoji + " " + h.name).trim(), text)
                .setContentIntent(PendingIntent.getActivity(c, 5000, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .addAction(action(c, R.string.mark_done, AlarmReceiver.ACTION_HABIT_DONE, h.id)));
    }

    /** A notification's button. */
    static void onAction(Context c, String action, long id) {
        Repo repo = Repo.get(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        long later = System.currentTimeMillis() + 60 * 60_000L;
        String tag = TAG_ITEM;
        Model.NoteItem i = repo.notes().item(id);
        switch (action) {
            case AlarmReceiver.ACTION_ITEM_DONE:
                if (i != null && !i.done()) repo.notes().tick(i, true);
                break;
            case AlarmReceiver.ACTION_ITEM_SNOOZE:
                if (i != null) repo.notes().remind(i, later);
                break;
            case AlarmReceiver.ACTION_NOTE_SNOOZE:
                tag = TAG_NOTE;
                if (repo.notes().get(id) != null) repo.notes().remind(id, later);
                break;
            case AlarmReceiver.ACTION_HABIT_DONE: {
                tag = TAG_HABIT;
                Model.Habit h = repo.habits().get(id);
                long today = LocalDate.now().toEpochDay();
                if (h != null && !Habits.done(h, today)) repo.habits().tap(h, today);
                break;
            }
            default:
                return;
        }
        if (nm != null) nm.cancel(tag, (int) id);
    }

    /** Takes down reminders of what is done or gone by now. */
    static void tidy(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        Repo repo = Repo.get(c);
        long today = LocalDate.now().toEpochDay();
        for (android.service.notification.StatusBarNotification s : nm.getActiveNotifications()) {
            boolean keep = true;
            if (TAG_ITEM.equals(s.getTag())) {
                Model.NoteItem i = repo.notes().item(s.getId());
                keep = i != null && !i.done();
            } else if (TAG_NOTE.equals(s.getTag())) {
                keep = repo.notes().get(s.getId()) != null;
            } else if (TAG_HABIT.equals(s.getTag())) {
                Model.Habit h = repo.habits().get(s.getId());
                keep = h != null && !Habits.done(h, today);
            }
            if (!keep) nm.cancel(s.getTag(), s.getId());
        }
    }
}
