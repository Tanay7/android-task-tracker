package io.github.tanay7.tasks.system;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.service.notification.StatusBarNotification;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.ui.AlarmActivity;
import io.github.tanay7.tasks.ui.MainActivity;
import io.github.tanay7.tasks.ui.TaskActivity;

/**
 * Task reminders (exact alarms when allowed, otherwise the closest the system gives), the morning
 * digest and the ongoing notification of a running timer. All local: nothing leaves the device.
 */
public final class Reminders {

    public static final String CHANNEL_REMINDERS = "reminders", CHANNEL_DIGEST = "digest", CHANNEL_TIMER = "timer",
            CHANNEL_BACKUP = "backup", CHANNEL_FOCUS = "focus", CHANNEL_ALARM = "alarm";
    /** An alarm that nobody stops rings this long, then stays as a quiet reminder. */
    static final long RING_MS = 5 * 60_000L;
    static final String TAG_TASK = "task", TAG_TIMER = "timer";
    static final int DIGEST_ID = 1, BACKUP_ID = 2;

    private Reminders() {}

    public static void createChannels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel r = new NotificationChannel(CHANNEL_REMINDERS, c.getString(R.string.channel_reminders),
                NotificationManager.IMPORTANCE_HIGH);
        r.setDescription(c.getString(R.string.channel_reminders_desc));
        nm.createNotificationChannel(r);
        NotificationChannel a = new NotificationChannel(CHANNEL_ALARM, c.getString(R.string.channel_alarm),
                NotificationManager.IMPORTANCE_HIGH);
        a.setDescription(c.getString(R.string.channel_alarm_desc));
        a.setSound(android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI, new android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        a.enableVibration(true);
        a.setVibrationPattern(new long[]{0, 700, 500, 700, 1200});
        a.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(a);
        NotificationChannel d = new NotificationChannel(CHANNEL_DIGEST, c.getString(R.string.channel_digest),
                NotificationManager.IMPORTANCE_DEFAULT);
        d.setDescription(c.getString(R.string.channel_digest_desc));
        nm.createNotificationChannel(d);
        NotificationChannel t = new NotificationChannel(CHANNEL_TIMER, c.getString(R.string.channel_timer),
                NotificationManager.IMPORTANCE_LOW);
        t.setDescription(c.getString(R.string.channel_timer_desc));
        t.setShowBadge(false);
        nm.createNotificationChannel(t);
        NotificationChannel f = new NotificationChannel(CHANNEL_FOCUS, c.getString(R.string.channel_focus),
                NotificationManager.IMPORTANCE_HIGH);
        f.setDescription(c.getString(R.string.channel_focus_desc));
        f.setShowBadge(false);
        nm.createNotificationChannel(f);
        NotificationChannel b = new NotificationChannel(CHANNEL_BACKUP, c.getString(R.string.channel_backup),
                NotificationManager.IMPORTANCE_DEFAULT);
        b.setDescription(c.getString(R.string.channel_backup_desc));
        nm.createNotificationChannel(b);
    }

    /** A scheduled backup failed: says why; a tap opens Backup & restore. */
    public static void notifyBackupFailed(Context c, String why) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null || !nm.areNotificationsEnabled()) return;
        Intent i = new Intent().setClassName(c, "io.github.tanay7.tasks.ui.BackupActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        String text = c.getString(R.string.backup_failed_auto, why);
        Notification n = new Notification.Builder(c, CHANNEL_BACKUP)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(c.getString(R.string.backup_failed_title))
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setColor(c.getColor(R.color.brand))
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(c, 4000, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .build();
        nm.notify(BACKUP_ID, n);
    }

    public static void cancelBackupFailed(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(BACKUP_ID);
    }

    // ---------------------------------------------------------------- alarms

    static PendingIntent alarm(Context c, String action, long id) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(action).putExtra(AlarmReceiver.EXTRA_ID, id);
        return PendingIntent.getBroadcast(c, (int) id, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** When the task should remind, or 0 for never (closed, deleted, past or no reminder). */
    static long when(Repo repo, Model.Task t, long now) {
        if (t == null || t.deleted != 0 || Model.isClosed(repo.kind(t.statusId))) return 0;
        return repo.nextReminder(t, now);
    }

    /**
     * How many reminders have an alarm at once: the next ones. Android allows an app 500 alarms and
     * crashes it on one more; the later reminders get theirs as the ones before them ring.
     */
    static final int MAX_ALARMS = 100;
    private static final String ALARMS_FILE = "alarms";

    /** The reminders with an alarm set by this process, and when: the same one isn't set twice. */
    private static final Map<Long, Long> set = new HashMap<>();
    private static Context owner;

    private static void begin(Context c) {
        Context app = c.getApplicationContext();
        if (owner != app) {
            owner = app;
            set.clear();
        }
        long now = System.currentTimeMillis();
        set.values().removeIf(at -> at <= now);
    }

    public static synchronized void schedule(Context c, Model.Task t) {
        if (t == null) return;
        begin(c);
        long at = when(Repo.get(c), t, System.currentTimeMillis());
        if (at == 0 || (set.size() >= MAX_ALARMS && !set.containsKey(t.id) && at > Collections.max(set.values()))) {
            cancelAlarm(c, t.id);
        } else {
            setAlarm(c, t.id, at);
        }
        if (set.size() > 2 * MAX_ALARMS) scheduleAll(c);
        else remember(c);
    }

    private static void setAlarm(Context c, long id, long at) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        Long already = set.get(id);
        if (am == null || (already != null && already == at)) return;
        PendingIntent pi = alarm(c, AlarmReceiver.ACTION_REMIND, id);
        if (am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } else {
            // without the exact-alarm permission: within a few minutes of the time
            am.setWindow(AlarmManager.RTC_WAKEUP, at, 5 * 60_000L, pi);
        }
        set.put(id, at);
    }

    private static void cancelAlarm(Context c, long id) {
        set.remove(id);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am != null) am.cancel(alarm(c, AlarmReceiver.ACTION_REMIND, id));
    }

    /** Alarms outlive the app's process, so which tasks have one is kept in a file. */
    private static void remember(Context c) {
        Set<String> ids = new HashSet<>();
        for (Long id : set.keySet()) ids.add(String.valueOf(id));
        SharedPreferences sp = c.getSharedPreferences(ALARMS_FILE, Context.MODE_PRIVATE);
        if (!ids.equals(sp.getStringSet("ids", null))) sp.edit().putStringSet("ids", ids).apply();
    }

    /** Forgets what is set, so that every alarm is set again (a restart or a clock change dropped or moved them). */
    static synchronized void forget() {
        set.clear();
    }

    /**
     * Before version 1.4 every reminder had an alarm. Drops them all once, also the app's other
     * alarms (the caller sets those again); false when that was done before.
     */
    static synchronized boolean dropOldAlarms(Context c) {
        SharedPreferences sp = c.getSharedPreferences(ALARMS_FILE, Context.MODE_PRIVATE);
        if (sp.getBoolean("limited", false)) return false;
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am != null) am.cancelAll();
        set.clear();
        sp.edit().putBoolean("limited", true).putStringSet("ids", new HashSet<>()).apply();
        return true;
    }

    public static synchronized void cancel(Context c, long id) {
        begin(c);
        cancelAlarm(c, id);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(TAG_TASK, (int) id);
    }

    /** After changes to some tasks (or all of them when {@code ids} is empty). */
    public static void onChanged(Context c, Collection<Long> ids) {
        Repo repo = Repo.get(c);
        if (ids == null || ids.isEmpty()) {
            scheduleAll(c);
        } else {
            Map<Long, Model.Task> open = new HashMap<>();
            // many at once (bulk edits): from the list, instead of a query for each
            if (ids.size() > 3) for (Model.Task t : repo.tasks()) open.put(t.id, t);
            for (Long id : ids) {
                Model.Task t = ids.size() > 3 ? open.get(id) : repo.task(id);
                if (t == null || t.deleted != 0 || Model.isClosed(repo.kind(t.statusId))) cancel(c, id);
                else schedule(c, t);
            }
        }
        updateTimers(c);
    }

    public static synchronized void scheduleAll(Context c) {
        begin(c);
        Repo repo = Repo.get(c);
        long now = System.currentTimeMillis();
        List<long[]> next = new ArrayList<>();
        for (Model.Task t : repo.tasks()) {
            if (t.remindAt <= 0 && t.remindOffset < 0 && t.reminders.isEmpty()) continue;
            long at = when(repo, t, now);
            if (at > 0) next.add(new long[]{at, t.id});
        }
        next.sort((x, y) -> Long.compare(x[0], y[0]));
        Set<Long> keep = new HashSet<>();
        for (int i = 0; i < Math.min(MAX_ALARMS, next.size()); i++) keep.add(next.get(i)[1]);
        Set<Long> had = new HashSet<>(set.keySet());
        for (String id : c.getSharedPreferences(ALARMS_FILE, Context.MODE_PRIVATE).getStringSet("ids", Collections.emptySet())) {
            had.add(Long.parseLong(id));
        }
        for (Long id : had) if (!keep.contains(id)) cancelAlarm(c, id);
        for (long[] n : next) if (keep.contains(n[1])) setAlarm(c, n[1], n[0]);
        remember(c);
        scheduleDigest(c);
        updateTimers(c);
    }

    public static void scheduleDigest(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        PendingIntent pi = alarm(c, AlarmReceiver.ACTION_DIGEST, -1);
        Prefs prefs = new Prefs(c);
        if (!prefs.digest()) {
            am.cancel(pi);
            return;
        }
        int m = prefs.digestTime();
        LocalDateTime at = LocalDate.now().atTime(LocalTime.of(m / 60, m % 60));
        if (!at.isAfter(LocalDateTime.now())) at = at.plusDays(1);
        am.setWindow(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), 10 * 60_000L, pi);
    }

    // ---------------------------------------------------------------- notifications

    static PendingIntent openTask(Context c, long id) {
        Intent i = new Intent(c, TaskActivity.class).putExtra(TaskActivity.EXTRA_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        Intent main = new Intent(c, MainActivity.class);
        return PendingIntent.getActivities(c, (int) id, new Intent[]{main, i},
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent openApp(Context c, int tab) {
        Intent i = new Intent(c, MainActivity.class).putExtra(MainActivity.EXTRA_TAB, tab)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c, 1000 + tab, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static String dueText(Context c, Model.Task t) {
        if (!t.hasDue()) return "";
        LocalDate d = LocalDate.ofEpochDay(t.due);
        LocalDate today = LocalDate.now();
        String day = d.equals(today) ? c.getString(R.string.today) : d.equals(today.plusDays(1)) ? c.getString(R.string.tomorrow)
                : d.equals(today.minusDays(1)) ? c.getString(R.string.yesterday)
                : d.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM));
        if (t.dueTime >= 0) {
            day += " · " + LocalTime.of(t.dueTime / 60, t.dueTime % 60)
                    .format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT));
        }
        return c.getString(R.string.due_x, day);
    }

    static void notifyTask(Context c, Model.Task t) {
        notifyTask(c, t, t.alarm);
    }

    /** With {@code ring} like an alarm clock: over the lock screen, with the alarm sound until it is stopped. */
    static void notifyTask(Context c, Model.Task t, boolean ring) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null || !nm.areNotificationsEnabled()) return;
        String text = dueText(c, t);
        if (!t.notes.isEmpty()) text = text.isEmpty() ? t.notes : text + "\n" + t.notes;
        Notification.Builder b = new Notification.Builder(c, ring ? CHANNEL_ALARM : CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(t.title)
                .setContentText(text.isEmpty() ? c.getString(R.string.reminder) : text)
                .setStyle(new Notification.BigTextStyle().bigText(text.isEmpty() ? c.getString(R.string.reminder) : text))
                .setCategory(ring ? Notification.CATEGORY_ALARM : Notification.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setColor(c.getColor(R.color.brand))
                .setContentIntent(openTask(c, t.id))
                .addAction(new Notification.Action.Builder(null, c.getString(R.string.mark_done),
                        alarm(c, AlarmReceiver.ACTION_DONE, t.id)).build())
                .addAction(new Notification.Action.Builder(null, c.getString(R.string.snooze_1h),
                        alarm(c, AlarmReceiver.ACTION_SNOOZE, t.id)).build())
                // two actions and Stop, when it would come back every few minutes
                .addAction(t.nag > 0 ? new Notification.Action.Builder(null, c.getString(R.string.stop_reminding),
                        alarm(c, AlarmReceiver.ACTION_STOP_NAG, t.id)).build()
                        : new Notification.Action.Builder(null, c.getString(R.string.tomorrow),
                        alarm(c, AlarmReceiver.ACTION_TOMORROW, t.id)).build());
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (ring) {
            Intent full = new Intent(c, AlarmActivity.class).putExtra(AlarmActivity.EXTRA_ID, t.id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
            PendingIntent open = PendingIntent.getActivity(c, (int) t.id, full, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            // swiped away: the timer that quiets it isn't needed any more
            b.setFullScreenIntent(open, true).setContentIntent(open).setAutoCancel(false).setOngoing(true)
                    .setDeleteIntent(alarm(c, AlarmReceiver.ACTION_QUIET, t.id));
            Notification n = b.build();
            n.flags |= Notification.FLAG_INSISTENT;
            nm.notify(TAG_TASK, (int) t.id, n);
            if (am != null) {
                am.setWindow(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + RING_MS, 60_000L, alarm(c, AlarmReceiver.ACTION_QUIET, t.id));
            }
            return;
        }
        nm.notify(TAG_TASK, (int) t.id, b.build());
    }

    /** Stops the sound: what rang stays as a quiet reminder. */
    public static void quiet(Context c, long id) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am != null) am.cancel(alarm(c, AlarmReceiver.ACTION_QUIET, id));
        if (nm == null || !ringing(c, id)) return;
        Repo repo = Repo.get(c);
        Model.Task t = repo.task(id);
        nm.cancel(TAG_TASK, (int) id);
        if (t == null || t.deleted != 0 || Model.isClosed(repo.kind(t.statusId))) return;
        String text = dueText(c, t);
        nm.notify(TAG_TASK, (int) id, new Notification.Builder(c, CHANNEL_REMINDERS)
                // without a sound of its own (what the compatibility library's setSilent does)
                .setGroup("silent").setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(t.title)
                .setContentText(text.isEmpty() ? c.getString(R.string.reminder) : text)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setColor(c.getColor(R.color.brand))
                .setContentIntent(openTask(c, id))
                .addAction(new Notification.Action.Builder(null, c.getString(R.string.mark_done),
                        alarm(c, AlarmReceiver.ACTION_DONE, id)).build())
                .addAction(new Notification.Action.Builder(null, c.getString(R.string.snooze_1h),
                        alarm(c, AlarmReceiver.ACTION_SNOOZE, id)).build())
                .build());
    }

    static boolean ringing(Context c, long id) {
        return ringing(c).contains(id);
    }

    /** The tasks whose alarm rings now. */
    public static List<Long> ringing(Context c) {
        List<Long> out = new ArrayList<>();
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return out;
        for (StatusBarNotification s : nm.getActiveNotifications()) {
            if (TAG_TASK.equals(s.getTag()) && CHANNEL_ALARM.equals(s.getNotification().getChannelId())) out.add((long) s.getId());
        }
        return out;
    }

    /** Takes a reminder down (its task was dealt with on another screen). */
    public static void dismiss(Context c, long id) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (nm != null) nm.cancel(TAG_TASK, (int) id);
        if (am != null) am.cancel(alarm(c, AlarmReceiver.ACTION_QUIET, id));
    }

    static void notifyDigest(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null || !nm.areNotificationsEnabled()) return;
        Repo repo = Repo.get(c);
        Map<Long, Integer> kinds = repo.kinds();
        long today = LocalDate.now().toEpochDay();
        int due = 0, overdue = 0;
        Notification.InboxStyle inbox = new Notification.InboxStyle();
        int lines = 0;
        for (Model.Task t : repo.tasks()) {
            Integer k = kinds.get(t.statusId);
            if (k != null && Model.isClosed(k)) continue;
            if (!t.hasDue() || t.due > today) continue;
            if (t.due < today) overdue++;
            else due++;
            if (lines++ < 6) inbox.addLine((t.due < today ? "⚠ " : "• ") + t.title);
        }
        if (due + overdue == 0) return;
        String title = c.getString(R.string.digest_title, due, overdue);
        inbox.setBigContentTitle(title);
        if (lines > 6) inbox.setSummaryText(c.getString(R.string.and_n_more, lines - 6));
        Notification n = new Notification.Builder(c, CHANNEL_DIGEST)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(c.getString(R.string.digest_text))
                .setStyle(inbox)
                .setColor(c.getColor(R.color.brand))
                .setAutoCancel(true)
                .setContentIntent(openApp(c, Prefs.TAB_TODAY))
                .build();
        nm.notify(DIGEST_ID, n);
    }

    /** Keeps one ongoing notification with a running clock per running timer. */
    public static void updateTimers(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        Repo repo = Repo.get(c);
        List<Model.Task> running = repo.runningTimers();
        Set<Integer> keep = new HashSet<>();
        long now = System.currentTimeMillis();
        for (Model.Task t : running) {
            // a focus session shows its own countdown
            if (Focus.covers(c, t.id)) continue;
            keep.add((int) t.id);
            if (!nm.areNotificationsEnabled()) continue;
            Notification n = new Notification.Builder(c, CHANNEL_TIMER)
                    .setSmallIcon(R.drawable.ic_timer)
                    .setContentTitle(t.title)
                    .setContentText(c.getString(R.string.timer_running))
                    .setUsesChronometer(true)
                    .setShowWhen(true)
                    .setWhen(now - t.spentNow(now) * 1000L)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setCategory(Notification.CATEGORY_STOPWATCH)
                    .setColor(c.getColor(R.color.brand))
                    .setContentIntent(openTask(c, t.id))
                    .addAction(new Notification.Action.Builder(null, c.getString(R.string.stop),
                            alarm(c, AlarmReceiver.ACTION_STOP_TIMER, t.id)).build())
                    .build();
            nm.notify(TAG_TIMER, (int) t.id, n);
        }
        for (StatusBarNotification s : nm.getActiveNotifications()) {
            if (TAG_TIMER.equals(s.getTag()) && !keep.contains(s.getId())) nm.cancel(TAG_TIMER, s.getId());
        }
    }
}
