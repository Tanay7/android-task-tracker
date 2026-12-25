package io.github.tanay7.tasks.ui;

import android.content.Intent;
import android.view.View;

import java.util.Collections;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;

/** A screen beside the tabs with rows of tasks to open and tick off. */
abstract class TaskScreen extends BaseActivity implements Repo.Listener, TaskRow.Host {

    @Override
    public void open(Model.Task t) {
        startActivity(new Intent(this, TaskActivity.class).putExtra(TaskActivity.EXTRA_ID, t.id));
    }

    @Override
    public void toggleDone(Model.Task t, View from) {
        boolean closed = Model.isClosed(repo.kind(t.statusId));
        Repo.Change ch = repo.toggleDone(t.id);
        if (!closed) Ui.tick(from);
        snack(getString(closed ? R.string.reopened : R.string.done_task, t.title), getString(R.string.undo), () -> repo.undo(ch));
    }

    @Override
    public boolean swipes() {
        return prefs.swipe();
    }

    @Override
    public void reschedule(Model.Task t) {
        Pickers.date(this, t.due, t.hasDue(), day -> {
            if (day == t.due) return;
            Repo.Change ch = repo.setDue(Collections.singletonList(t.id), day);
            snack(day == Model.NO_DATE ? getString(R.string.date_removed, t.title) : getString(R.string.moved_to, t.title, Ui.day(this, day)),
                    getString(R.string.undo), () -> repo.undo(ch));
        });
    }

    /** Held down: nothing to choose several for here, so it opens. */
    @Override
    public void toggleSelected(Model.Task t) {
        open(t);
    }

    @Override
    public boolean selecting() {
        return false;
    }

    @Override
    public boolean isSelected(long id) {
        return false;
    }
}
