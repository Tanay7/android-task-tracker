package io.github.tanay7.tasks.system;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Collections;

import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/**
 * Reminder, digest, backup and focus alarms and the notification buttons. Not exported: only this
 * app's own alarms and notifications reach it (the system's broadcasts go to {@link SystemReceiver}).
 */
public class AlarmReceiver extends BroadcastReceiver {

    static final String EXTRA_ID = "id";
    static final String ACTION_REMIND = "io.github.tanay7.tasks.REMIND";
    static final String ACTION_DIGEST = "io.github.tanay7.tasks.DIGEST";
    static final String ACTION_DONE = "io.github.tanay7.tasks.DONE";
    static final String ACTION_SNOOZE = "io.github.tanay7.tasks.SNOOZE";
    static final String ACTION_TOMORROW = "io.github.tanay7.tasks.TOMORROW";
    static final String ACTION_STOP_TIMER = "io.github.tanay7.tasks.STOP_TIMER";

    static final String ACTION_STOP_NAG = "io.github.tanay7.tasks.STOP_NAG";
    static final String ACTION_QUIET = "io.github.tanay7.tasks.QUIET";
    static final String ACTION_NOTES = "io.github.tanay7.tasks.NOTES";
    static final String ACTION_NOTE_SNOOZE = "io.github.tanay7.tasks.NOTE_SNOOZE";
    static final String ACTION_ITEM_DONE = "io.github.tanay7.tasks.ITEM_DONE";
    static final String ACTION_ITEM_SNOOZE = "io.github.tanay7.tasks.ITEM_SNOOZE";
    static final String ACTION_HABIT_DONE = "io.github.tanay7.tasks.HABIT_DONE";

    @Override
    public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;
        Repo repo = Repo.get(c);
        long id = intent.getLongExtra(EXTRA_ID, 0);
        switch (action) {
            case ACTION_REMIND: {
                Model.Task t = repo.task(id);
                if (t != null && t.deleted == 0 && !Model.isClosed(repo.kind(t.statusId))) Reminders.notifyTask(c, t);
                // the next one in line gets this one's alarm
                Reminders.scheduleAll(c);
                break;
            }
            case ACTION_DIGEST:
                Reminders.notifyDigest(c);
                Reminders.scheduleDigest(c);
                break;
            case ACTION_DONE: {
                Reminders.dismiss(c, id);
                Model.Task t = repo.task(id);
                if (t != null && !Model.isClosed(repo.kind(t.statusId))) repo.toggleDone(id);
                break;
            }
            case ACTION_SNOOZE:
                Reminders.dismiss(c, id);
                if (repo.task(id) != null) repo.snooze(id, System.currentTimeMillis() + 60 * 60_000L);
                break;
            case ACTION_TOMORROW: {
                Reminders.dismiss(c, id);
                Model.Task t = repo.task(id);
                if (t == null) break;
                LocalDate tomorrow = LocalDate.now().plusDays(1);
                if (t.hasDue() && t.due < tomorrow.toEpochDay()) {
                    // moves the due date; an offset reminder moves with it
                    repo.setDue(Collections.singletonList(id), tomorrow.toEpochDay());
                } else {
                    int m = t.dueTime >= 0 ? t.dueTime : new Prefs(c).reminderTime();
                    long at = tomorrow.atTime(LocalTime.of(m / 60, m % 60)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
                    repo.snooze(id, at);
                }
                break;
            }
            case ACTION_STOP_NAG:
                Reminders.dismiss(c, id);
                repo.stopNagging(id);
                break;
            case ACTION_QUIET:
                Reminders.quiet(c, id);
                break;
            case ACTION_NOTES:
                NoteAlarms.ring(c);
                break;
            case ACTION_NOTE_SNOOZE:
            case ACTION_ITEM_DONE:
            case ACTION_ITEM_SNOOZE:
            case ACTION_HABIT_DONE:
                NoteAlarms.onAction(c, action, id);
                break;
            case ACTION_STOP_TIMER:
                repo.stopTimer(id);
                break;
            case Focus.ACTION:
                Focus.onAction(c, intent.getIntExtra(Focus.EXTRA_OP, Focus.OP_END));
                break;
            case AutoBackup.ACTION_BACKUP: {
                final PendingResult result = goAsync();
                final Context app = c.getApplicationContext();
                new Thread(() -> {
                    try {
                        scheduledBackup(app);
                    } finally {
                        result.finish();
                    }
                }, "scheduled-backup").start();
                break;
            }
            default:
                break;
        }
    }

    /** The scheduled backup: made when due; a notification when it failed; then the next one is set. */
    static void scheduledBackup(Context c) {
        Prefs prefs = new Prefs(c);
        if (AutoBackup.runIfDue(c)) {
            Reminders.cancelBackupFailed(c);
        } else if (prefs.backupError() != null && AutoBackup.isDue(prefs, System.currentTimeMillis())) {
            Reminders.notifyBackupFailed(c, prefs.backupError());
        }
        AutoBackup.schedule(c);
    }
}
