package io.github.tanay7.tasks.ui;

import android.app.AlertDialog;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.data.TaskQuery;

/**
 * "Plan my day": the late tasks, then those without a date, one at a time, each with one tap for
 * when. Each answer is saved at once; Back takes the last one back, and the end offers to undo all.
 */
final class Planner {

    /** Of the tasks without a date, only the first: planning a day isn't going through everything. */
    static final int MAX_UNDATED = 15;

    private final MainActivity a;
    private final Repo repo;
    private final List<Long> ids;
    private final List<Repo.Change> changes = new ArrayList<>();
    private int at;
    private LinearLayout box;
    private AlertDialog dialog;

    private Planner(MainActivity a, List<Model.Task> tasks) {
        this.a = a;
        repo = a.repo;
        ids = new ArrayList<>(Repo.ids(tasks));
    }

    /** What there is to plan: late tasks and open ones without a date (not those waiting for another). */
    static List<Model.Task> toPlan(Repo repo) {
        long today = LocalDate.now().toEpochDay();
        Map<Long, Integer> kinds = repo.kinds();
        List<Model.Task> late = new ArrayList<>(), undated = new ArrayList<>();
        for (Model.Task t : repo.tasks()) {
            Integer k = kinds.get(t.statusId);
            if (k != null && Model.isClosed(k)) continue;
            if (t.hasDue() && t.due < today) late.add(t);
            else if (!t.hasDue() && !t.blocked) undated.add(t);
        }
        Collections.sort(late, TaskQuery.comparator(TaskQuery.SORT_SMART, null, kinds));
        Collections.sort(undated, TaskQuery.comparator(TaskQuery.SORT_SMART, null, kinds));
        late.addAll(undated.subList(0, Math.min(MAX_UNDATED, undated.size())));
        return late;
    }

    static void start(MainActivity a) {
        List<Model.Task> tasks = toPlan(a.repo);
        if (tasks.isEmpty()) {
            a.snack(a.getString(R.string.plan_nothing), null, null);
            return;
        }
        new Planner(a, tasks).open();
    }

    private void open() {
        box = Kit.column(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 4), Ui.dp(a, 20), 0);
        ScrollView sv = new ScrollView(a);
        sv.addView(box);
        dialog = BaseActivity.show(new AlertDialog.Builder(a).setTitle(R.string.plan_my_day).setView(sv)
                .setNegativeButton(R.string.close, null).setNeutralButton(R.string.back, null));
        // Back is a step back, not the end
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> back());
        dialog.setOnDismissListener(d -> ended());
        fill();
    }

    private void fill() {
        // gone meanwhile (a widget, a notification)
        while (at < ids.size() && gone(ids.get(at))) ids.remove(at);
        if (at >= ids.size()) {
            dialog.dismiss();
            return;
        }
        Model.Task t = repo.task(ids.get(at));
        box.removeAllViews();
        box.addView(ProgressView.of(a, at / (float) ids.size(), a.getColor(R.color.primary), 5));
        TextView n = Kit.text(a, a.getString(R.string.plan_step, at + 1, ids.size()), 12, R.color.text3);
        n.setPadding(0, Ui.dp(a, 8), 0, 0);
        box.addView(n);
        TextView title = Kit.lines(Kit.bold(a, t.title, 20, R.color.text), 5);
        title.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 4));
        title.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Kit.clickable(title, v -> a.open(t));
        box.addView(title);
        FlowLayout meta = Kit.flow(a);
        if (t.hasDue()) meta.addView(Kit.meta(a, R.drawable.ic_calendar, Ui.due(a, t), a.getColor(R.color.danger)));
        if (t.priority > 0) meta.addView(Kit.meta(a, R.drawable.ic_flag, Ui.priority(a, t.priority), Ui.priorityColor(a, t.priority)));
        Model.Project p = repo.project(t.projectId);
        if (p != null) meta.addView(Kit.meta(a, 0, (p.emoji + " " + p.name).trim(), Appearance.ink(p.color)));
        box.addView(meta);

        LocalDate today = LocalDate.now();
        LocalDate weekend = today.with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SATURDAY));
        LocalDate week = today.with(java.time.temporal.TemporalAdjusters.next(Ui.weekStart(a)));
        LinearLayout first = Kit.row(a);
        first.setPadding(0, Ui.dp(a, 16), 0, 0);
        first.addView(big(R.string.today, 0, v -> due(t, today.toEpochDay())), Kit.weight(1));
        first.addView(Kit.hspace(a, 8));
        first.addView(big(R.string.tomorrow, 1, v -> due(t, today.plusDays(1).toEpochDay())), Kit.weight(1));
        box.addView(first);
        FlowLayout more = Kit.flow(a);
        more.setPadding(0, Ui.dp(a, 12), 0, Ui.dp(a, 4));
        // on Friday and Saturday that is one of the two above
        if (weekend.isAfter(today.plusDays(1))) {
            more.addView(Kit.chip(a, a.getString(R.string.this_weekend), false, v -> due(t, weekend.toEpochDay())));
        }
        if (week.isAfter(today.plusDays(1))) {
            more.addView(Kit.chip(a, a.getString(R.string.next_week), false, v -> due(t, week.toEpochDay())));
        }
        more.addView(Kit.chip(a, a.getString(R.string.pick_date), false, v -> Pickers.calendar(a, today.toEpochDay(), day -> due(t, day))));
        if (t.hasDue()) more.addView(Kit.chip(a, a.getString(R.string.no_date), false, v -> due(t, Model.NO_DATE)));
        more.addView(Kit.chip(a, "✓ " + a.getString(R.string.done), false, v -> next(repo.toggleDone(t.id))));
        more.addView(Kit.chip(a, a.getString(R.string.skip), false, v -> next(null)));
        box.addView(more);
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(at > 0 ? View.VISIBLE : View.INVISIBLE);
    }

    private TextView big(int label, int style, View.OnClickListener l) {
        TextView b = Kit.button(a, a.getString(label), style, l);
        b.setGravity(Gravity.CENTER);
        return b;
    }

    private boolean gone(long id) {
        Model.Task t = repo.task(id);
        return t == null || t.deleted != 0;
    }

    private void due(Model.Task t, long day) {
        next(t.due == day ? null : repo.setDue(Collections.singletonList(t.id), day));
    }

    /** null: skipped, nothing to take back. */
    private void next(Repo.Change ch) {
        changes.add(ch);
        at++;
        fill();
    }

    private void back() {
        if (at == 0) return;
        at--;
        Repo.Change ch = changes.remove(changes.size() - 1);
        if (ch != null) repo.undo(ch);
        fill();
    }

    private void ended() {
        List<Repo.Change> made = new ArrayList<>();
        for (Repo.Change ch : changes) if (ch != null) made.add(0, ch);
        // through all of them: no reminder to plan until tomorrow
        if (at >= ids.size()) a.prefs.plannedDay(LocalDate.now().toEpochDay());
        a.refreshNow();
        if (made.isEmpty()) return;
        a.snack(a.getString(R.string.plan_done, made.size()), a.getString(R.string.undo), () -> {
            for (Repo.Change ch : made) repo.undo(ch);
        });
    }
}
