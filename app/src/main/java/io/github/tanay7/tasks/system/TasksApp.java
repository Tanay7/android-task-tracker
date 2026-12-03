package io.github.tanay7.tasks.system;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/** Wires reminders and the widget to every data change, and tidies the trash once per start. */
public class TasksApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        Reminders.createChannels(this);
        final Handler main = new Handler(Looper.getMainLooper());
        final boolean[] widgetPosted = {false};
        Repo.hooks = (c, ids) -> {
            Reminders.onChanged(c, ids);
            // many changes in a row (bulk edits) update the widget once
            if (!widgetPosted[0]) {
                widgetPosted[0] = true;
                main.post(() -> {
                    widgetPosted[0] = false;
                    TaskWidget.updateAll(c);
                });
            }
        };
        main.post(() -> {
            Prefs prefs = new Prefs(this);
            Repo repo = Repo.get(this);
            if (prefs.trashDays() > 0) repo.purgeOldTrash(prefs.trashDays());
            Reminders.scheduleAll(this);
        });
    }
}
