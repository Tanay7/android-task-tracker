package io.github.tanay7.tasks.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.data.TaskQuery;

/** All goals, or (with {@link #EXTRA_ID}) one of them with its tasks. */
public class GoalsActivity extends BaseActivity implements Repo.Listener, TaskRow.Host {

    static final String EXTRA_ID = "goal";

    private LinearLayout list;
    private long id;

    static Intent open(Context c, long id) {
        return new Intent(c, GoalsActivity.class).putExtra(EXTRA_ID, id);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        id = getIntent().getLongExtra(EXTRA_ID, 0);
        if (id != 0 && repo.goals().get(id) == null) {
            finish();
            return;
        }
        list = screen(getString(id == 0 ? R.string.goals : R.string.goal));
        if (id == 0) {
            action(R.drawable.ic_add, R.string.new_goal, this::add);
        } else {
            action(R.drawable.ic_edit, R.string.edit_goal, () -> GoalViews.edit(this, repo, repo.goals().get(id), null));
            action(R.drawable.ic_delete, R.string.delete, this::delete);
        }
        repo.addListener(this);
        fill();
    }

    @Override
    protected void onDestroy() {
        repo.removeListener(this);
        super.onDestroy();
    }

    @Override
    public void onDataChanged() {
        list.post(this::fill);
    }

    private void add() {
        GoalViews.edit(this, repo, null, made -> startActivity(open(this, made)));
    }

    private void fill() {
        if (isFinishing()) return;
        list.removeAllViews();
        if (id != 0) {
            one(repo.goals().get(id));
            return;
        }
        List<Model.Goal> all = repo.goals().all();
        if (all.isEmpty()) {
            LinearLayout card = Kit.card(this);
            card.addView(Kit.empty(this, "🎯", getString(R.string.goals_empty), getString(R.string.goals_empty_sub),
                    getString(R.string.new_goal), this::add));
            list.addView(card, Kit.lp(Kit.MATCH, Kit.WRAP));
            return;
        }
        boolean reached = false;
        for (Model.Goal g : all) {
            if (g.doneAt > 0 && !reached) {
                reached = true;
                list.addView(Kit.label(this, getString(R.string.goals_reached)));
            }
            LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
            lp.bottomMargin = Ui.dp(this, 12);
            list.addView(GoalViews.card(this, g, () -> startActivity(open(this, g.id))), lp);
        }
    }

    // ---------------------------------------------------------------- one goal

    private void one(Model.Goal g) {
        if (g == null) {
            finish();
            return;
        }
        LinearLayout hero = Kit.hero(this);
        LinearLayout top = Kit.row(this);
        LinearLayout words = Kit.column(this);
        words.addView(Kit.white(this, (g.emoji + " " + g.name).trim(), 21, true, 1f));
        words.addView(Kit.white(this, GoalViews.progress(this, g), 14, false, 0.9f));
        if (g.target != Model.NO_DATE) words.addView(Kit.white(this, Ui.longDay(g.target), 14, false, 0.8f));
        top.addView(words, Kit.weight(1));
        RingView ring = new RingView(this, 0x40FFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xD9FFFFFF);
        ring.set(g.progress(), Ui.percent(g.progress()), "");
        top.addView(ring, Kit.lp(Ui.dp(this, 92), Ui.dp(this, 92)));
        hero.addView(top);
        if (!g.notes.isEmpty()) {
            android.widget.TextView why = Kit.white(this, g.notes, 14, false, 0.9f);
            why.setPadding(0, Ui.dp(this, 12), 0, 0);
            hero.addView(why);
        }
        list.addView(hero, Kit.lp(Kit.MATCH, Kit.WRAP));

        LinearLayout buttons = Kit.row(this);
        buttons.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        boolean all = g.total > 0 && g.done == g.total;
        LinearLayout.LayoutParams gap = Kit.weight(1);
        gap.setMarginEnd(Ui.dp(this, 10));
        buttons.addView(Kit.button(this, getString(R.string.link_tasks), 1, v -> link(g)), gap);
        buttons.addView(Kit.button(this, getString(g.doneAt > 0 ? R.string.not_reached : R.string.mark_reached), all && g.doneAt == 0 ? 0 : 1,
                v -> reach(g)), Kit.weight(1));
        list.addView(buttons);

        LinearLayout card = Kit.card(this);
        card.setPadding(Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 8));
        LinearLayout header = Kit.header(this, getString(R.string.tab_tasks), getString(R.string.add_task), () -> newTask(g));
        header.setPadding(Ui.dp(this, 4), 0, 0, Ui.dp(this, 4));
        card.addView(header);
        List<Model.Task> tasks = repo.goals().tasks(g.id);
        if (tasks.isEmpty()) {
            android.widget.TextView none = Kit.text(this, getString(R.string.goal_steps), 14, R.color.text2);
            none.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 14));
            card.addView(none);
        }
        for (Model.Task t : tasks) card.addView(TaskRow.build(this, repo, this, t, true, prefs.compact()));
        list.addView(card, Kit.lp(Kit.MATCH, Kit.WRAP));
    }

    private void newTask(Model.Goal g) {
        QuickAdd.Defaults d = new QuickAdd.Defaults();
        d.goal = g.id;
        QuickAdd.show(this, repo, d, new QuickAdd.Host() {
            @Override
            public void added(List<Long> ids, String message) {
                snack(message, getString(R.string.undo), () -> repo.purge(ids));
            }

            @Override
            public void closed(Intent details) {
                if (details != null) startActivity(details);
            }
        });
    }

    /** Ticks which of the open tasks belong to it. */
    private void link(Model.Goal g) {
        List<Model.Task> tasks = new ArrayList<>();
        java.util.Map<Long, Integer> kinds = repo.kinds();
        for (Model.Task t : repo.tasks()) if (t.goalId == g.id || !Model.isClosed(repo.kind(t.statusId))) tasks.add(t);
        tasks.sort(TaskQuery.comparator(TaskQuery.SORT_SMART, null, kinds));
        if (tasks.isEmpty()) {
            newTask(g);
            return;
        }
        String[] names = new String[tasks.size()];
        boolean[] on = new boolean[names.length];
        for (int i = 0; i < names.length; i++) {
            Model.Goal other = tasks.get(i).goalId == g.id ? null : repo.goals().get(tasks.get(i).goalId);
            names[i] = tasks.get(i).title + (other == null ? "" : " (" + (other.emoji + " " + other.name).trim() + ")");
            on[i] = tasks.get(i).goalId == g.id;
        }
        show(new AlertDialog.Builder(this).setTitle(R.string.link_tasks)
                .setMultiChoiceItems(names, on, (d, i, checked) -> on[i] = checked)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    List<Long> in = new ArrayList<>(), out = new ArrayList<>();
                    for (int i = 0; i < on.length; i++) {
                        Model.Task t = tasks.get(i);
                        if (on[i] && t.goalId != g.id) in.add(t.id);
                        else if (!on[i] && t.goalId == g.id) out.add(t.id);
                    }
                    if (!in.isEmpty()) repo.setGoal(in, g.id);
                    if (!out.isEmpty()) repo.setGoal(out, 0);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void reach(Model.Goal g) {
        boolean reached = g.doneAt == 0;
        g.doneAt = reached ? System.currentTimeMillis() : 0;
        repo.goals().save(g);
        if (reached) snack(getString(R.string.goal_congrats, g.name), getString(R.string.undo), () -> {
            Model.Goal now = repo.goals().get(g.id);
            if (now == null) return;
            now.doneAt = 0;
            repo.goals().save(now);
        });
    }

    private void delete() {
        Model.Goal g = repo.goals().get(id);
        if (g == null) return;
        Ui.confirm(this, getString(R.string.delete_named_q, g.name), getString(R.string.delete_goal_sub), getString(R.string.delete), () -> {
            repo.goals().delete(g.id);
            finish();
        });
    }

    // ---------------------------------------------------------------- TaskRow.Host

    @Override
    public void open(Model.Task t) {
        startActivity(new Intent(this, TaskActivity.class).putExtra(TaskActivity.EXTRA_ID, t.id));
    }

    @Override
    public void toggleDone(Model.Task t, View from) {
        Repo.Change ch = repo.toggleDone(t.id);
        Ui.tick(from);
        snack(t.title, getString(R.string.undo), () -> repo.undo(ch));
    }

    /** Held down: takes the task out of the goal. */
    @Override
    public void toggleSelected(Model.Task t) {
        Ui.confirm(this, getString(R.string.unlink_q, t.title), null, getString(R.string.unlink),
                () -> repo.setGoal(Collections.singletonList(t.id), 0));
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
