package io.github.tanay7.tasks.system;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Sets the alarms again after a restart, an app update or a clock change. Exported, so it only
 * acts on the system's own broadcasts, which other apps can't send.
 */
public class SystemReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;
        switch (action) {
            case Intent.ACTION_BOOT_COMPLETED:
            case Intent.ACTION_MY_PACKAGE_REPLACED:
            case Intent.ACTION_TIMEZONE_CHANGED:
            case Intent.ACTION_TIME_CHANGED:
            case "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED":
                Reminders.dropOldAlarms(c);
                Reminders.forget();
                Reminders.scheduleAll(c);
                NoteAlarms.schedule(c);
                Focus.restore(c);
                AutoBackup.schedule(c);
                TaskWidget.updateAll(c);
                NotesWidget.updateAll(c);
                break;
            default:
                break;
        }
    }
}
