package io.github.tanay7.tasks.system;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.ui.MainActivity;
import io.github.tanay7.tasks.ui.TaskActivity;

/** Invisible: a tap in the widget's list either ticks a task off or opens it. */
public class WidgetAction extends Activity {

    static final String EXTRA_ID = "id", EXTRA_DONE = "done";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Intent in = getIntent();
        long id = in.getLongExtra(EXTRA_ID, 0);
        Repo repo = Repo.get(this);
        Model.Task t = id > 0 ? repo.task(id) : null;
        if (t != null && in.getBooleanExtra(EXTRA_DONE, false)) {
            if (!Model.isClosed(repo.kind(t.statusId))) repo.toggleDone(id);
        } else if (t != null) {
            Intent main = new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            Intent open = new Intent(this, TaskActivity.class).putExtra(TaskActivity.EXTRA_ID, id);
            startActivities(new Intent[]{main, open});
        }
        finish();
    }
}
