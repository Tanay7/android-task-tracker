package io.github.tanay7.tasks.system;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/**
 * Wires reminders and the widget to every data change, tidies the trash once per start, runs a
 * backup that is due and notices when the app is left (for "Back up every time you leave the app").
 */
public class TasksApp extends Application {

    private static final long DAY = 24L * 60 * 60 * 1000;

    @Override
    public void onCreate() {
        super.onCreate();
        ProblemReports.install(this);
        Reminders.createChannels(this);
        final Handler main = new Handler(Looper.getMainLooper());
        Repo.hooks = new Repo.Hooks() {
            private boolean widgetPosted, notesPosted;

            @Override
            public void onTasksChanged(android.content.Context c, java.util.Collection<Long> ids) {
                Reminders.onChanged(c, ids);
                // many changes in a row (bulk edits) update the widget once
                if (!widgetPosted) {
                    widgetPosted = true;
                    main.post(() -> {
                        widgetPosted = false;
                        TaskWidget.updateAll(c);
                    });
                }
                // everything changed: a restore, or deleting it all
                if (ids.isEmpty()) onNotesChanged(c);
            }

            @Override
            public void onNotesChanged(android.content.Context c) {
                if (notesPosted) return;
                notesPosted = true;
                main.post(() -> {
                    notesPosted = false;
                    NoteAlarms.schedule(c);
                    NoteAlarms.tidy(c);
                    NotesWidget.updateAll(c);
                });
            }
        };
        main.post(() -> {
            Prefs prefs = new Prefs(this);
            Repo repo = Repo.get(this);
            if (prefs.trashDays() > 0) repo.purgeOldTrash(prefs.trashDays());
            boolean dropped = Reminders.dropOldAlarms(this);
            Reminders.scheduleAll(this);
            NoteAlarms.schedule(this);
            AutoBackup.schedule(this);
            if (dropped) {
                Focus.restore(this);
                TaskWidget.updateAll(this);
            }
            if (AutoBackup.isDue(prefs, System.currentTimeMillis())) {
                new Thread(() -> AutoBackup.runIfDue(this), "backup-due").start();
            }
            // files left by an editor closed while a file was being attached, a photo never taken, or an app
            // stopped in the middle of a backup or a restore
            new Thread(() -> {
                try {
                    io.github.tanay7.tasks.data.Attachments.cleanup(this, repo, DAY);
                    AttachmentProvider.cleanupCaptures(this, DAY);
                    AttachmentProvider.cleanupExports(this, DAY);
                    ProblemReports.collectExits(this);
                    io.github.tanay7.tasks.data.DbBackup.tidy(this);
                    AutoBackup.discardUnfinished(this);
                } catch (RuntimeException ignored) {
                    // tried again at the next start
                }
            }, "attachments-cleanup").start();
        });
        registerActivityLifecycleCallbacks(new Leaving());
    }

    /** Counts the app's started screens: when the last one stops (not for a rotation), the app was left. */
    static final class Leaving implements ActivityLifecycleCallbacks {
        private int started;

        @Override
        public void onActivityStarted(Activity a) {
            if (started == 0) Lock.onReturn(new io.github.tanay7.tasks.data.Prefs(a));
            started++;
            AutoBackup.awayOnPurpose = false;
        }

        @Override
        public void onActivityStopped(Activity a) {
            started = Math.max(0, started - 1);
            if (started == 0 && !a.isChangingConfigurations()) {
                Lock.onLeave(AutoBackup.awayOnPurpose);
                AutoBackup.onLeave(a);
            }
        }

        @Override public void onActivityCreated(Activity a, Bundle b) {}
        @Override public void onActivityResumed(Activity a) {}
        @Override public void onActivityPaused(Activity a) {}
        @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
        @Override public void onActivityDestroyed(Activity a) {}
    }
}
