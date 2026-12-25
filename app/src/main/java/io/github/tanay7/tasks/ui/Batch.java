package io.github.tanay7.tasks.ui;

import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;

/** What can be done to the selected tasks at once (app bar while selecting). */
final class Batch {

    private Batch() {}

    static void actions(MainActivity a, LinearLayout bar) {
        Repo repo = a.repo;
        a.addBarAction(R.drawable.ic_check, R.string.mark_selected_done, () -> {
            List<Long> ids = new ArrayList<>(a.selected);
            Repo.Change ch = repo.setStatus(ids, repo.doneStatus());
            a.selected.clear();
            a.snack(a.getString(R.string.n_done, ids.size()), a.getString(R.string.undo), () -> repo.undo(ch));
        });
        a.addBarAction(R.drawable.ic_board, R.string.status, () -> Pickers.status(a, repo, -1, s -> apply(a, repo.setStatus(ids(a), s))));
        a.addBarAction(R.drawable.ic_calendar, R.string.due_date, () -> Pickers.date(a, Model.NO_DATE, true, d -> apply(a, repo.setDue(ids(a), d))));
        a.addBarAction(R.drawable.ic_flag, R.string.priority, () -> Pickers.priority(a, -1, p -> apply(a, repo.setPriority(ids(a), p))));
        a.addBarAction(R.drawable.ic_folder, R.string.project, () -> Pickers.project(a, repo, -1, p -> apply(a, repo.setProject(ids(a), p))));
        a.addBarAction(R.drawable.ic_tag, R.string.add_tag, () -> Pickers.tags(a, repo, new java.util.HashSet<>(), set -> {
            Repo.Change last = null;
            for (Long tag : set) last = repo.addTag(ids(a), tag);
            if (last != null) a.snack(a.getString(R.string.updated_n, a.selected.size()), null, null);
        }));
        a.addBarAction(R.drawable.ic_pin, R.string.pin, () -> {
            boolean anyUnpinned = false;
            for (Model.Task t : repo.tasks()) if (a.selected.contains(t.id) && !t.pinned) anyUnpinned = true;
            apply(a, repo.setPinned(ids(a), anyUnpinned));
        });
        if (!a.currentPage().visibleTasks().isEmpty()) {
            a.addBarAction(R.drawable.ic_select_all, R.string.select_all, () -> {
                for (Model.Task t : a.currentPage().visibleTasks()) a.selected.add(t.id);
                a.refreshNow();
            });
        }
        a.addBarAction(R.drawable.ic_print, R.string.export_print, () -> {
            List<Model.Task> tasks = new ArrayList<>();
            // as they are shown, then those chosen elsewhere
            for (Model.Task t : a.currentPage().visibleTasks()) if (a.selected.contains(t.id)) tasks.add(t);
            for (Model.Task t : repo.tasks()) if (a.selected.contains(t.id) && !tasks.contains(t)) tasks.add(t);
            a.startActivity(ExportActivity.tasks(a, "", tasks));
        });
        a.addBarAction(R.drawable.ic_delete, R.string.delete, () -> delete(a));
    }

    private static List<Long> ids(MainActivity a) {
        return new ArrayList<>(a.selected);
    }

    private static void apply(MainActivity a, Repo.Change ch) {
        int n = ch.before.size();
        a.snack(a.getString(R.string.updated_n, n), a.getString(R.string.undo), () -> a.repo.undo(ch));
    }

    static void delete(MainActivity a) {
        List<Long> ids = ids(a);
        Runnable go = () -> {
            Repo.Change ch = a.repo.delete(ids);
            a.selected.clear();
            a.snack(a.getString(R.string.n_deleted, ids.size()), a.getString(R.string.undo), () -> a.repo.undo(ch));
        };
        if (a.prefs.confirmDelete()) {
            Ui.confirm(a, a.getString(R.string.delete_q, ids.size()), a.getString(R.string.delete_msg), a.getString(R.string.delete), go);
        } else {
            go.run();
        }
    }
}
