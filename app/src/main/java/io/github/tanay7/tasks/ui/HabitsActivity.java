package io.github.tanay7.tasks.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Habits;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;

/** Habits: today's ticks, the last week of each, streaks, and the ones put away. */
public class HabitsActivity extends BaseActivity implements Repo.Listener {

    private LinearLayout list;
    private boolean archived;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        archived = state != null && state.getBoolean("archived");
        list = screen(getString(R.string.habits));
        help("habits");
        action(R.drawable.ic_add, R.string.new_habit, () -> HabitViews.edit(this, repo, null));
        repo.addListener(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // the day may have changed since
        fill();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("archived", archived);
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

    private void fill() {
        list.removeAllViews();
        long today = Ui.today().toEpochDay();
        List<Model.Habit> all = repo.habits().all();
        int put = 0;
        for (Model.Habit h : all) if (h.archived) put++;
        if (all.size() == put) {
            LinearLayout card = Kit.card(this);
            card.addView(Kit.empty(this, "🌱", getString(R.string.habits_empty), getString(R.string.habits_empty_sub),
                    getString(R.string.new_habit), () -> HabitViews.edit(this, repo, null)));
            list.addView(card, Kit.lp(Kit.MATCH, Kit.WRAP));
        } else {
            list.addView(today(today), Kit.lp(Kit.MATCH, Kit.WRAP));
            for (Model.Habit h : all) if (!h.archived) habit(h, today);
        }
        FlowLayout ideas = Kit.flow(this);
        HabitViews.ideas(this, repo, ideas);
        if (all.size() - put < 5 && ideas.getChildCount() > 0) {
            list.addView(Kit.label(this, getString(R.string.ideas)));
            list.addView(ideas, Kit.lp(Kit.MATCH, Kit.WRAP));
        }
        if (put > 0) {
            View show = Kit.button(this, getString(archived ? R.string.hide_archived : R.string.show_archived, put), 2, v -> {
                archived = !archived;
                fill();
            });
            LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
            lp.topMargin = Ui.dp(this, 12);
            list.addView(show, lp);
            if (archived) for (Model.Habit h : all) if (h.archived) old(h);
        }
    }

    private View today(long today) {
        List<Model.Habit> on = repo.habits().on(today);
        int done = 0;
        for (Model.Habit h : on) if (Habits.done(h, today)) done++;
        LinearLayout hero = Kit.hero(this);
        LinearLayout row = Kit.row(this);
        LinearLayout words = Kit.column(this);
        words.addView(Kit.white(this, on.isEmpty() ? getString(R.string.no_habits_today)
                : done == on.size() ? getString(R.string.habits_all_done) : getString(R.string.habits_left, on.size() - done), 20, true, 1f));
        words.addView(Kit.white(this, Ui.longDay(today), 14, false, 0.85f));
        row.addView(words, Kit.weight(1));
        RingView ring = new RingView(this, 0x40FFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xD9FFFFFF);
        ring.set(on.isEmpty() ? 0 : done / (float) on.size(), done + "/" + on.size(), getString(R.string.today));
        row.addView(ring, Kit.lp(Ui.dp(this, 88), Ui.dp(this, 88)));
        hero.addView(row);
        return hero;
    }

    private void habit(Model.Habit h, long today) {
        LinearLayout card = Kit.card(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        card.addView(HabitViews.row(this, repo, h, today, () -> HabitViews.details(this, repo, h)));
        card.addView(HabitViews.week(this, repo, h));
        LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
        lp.topMargin = Ui.dp(this, 12);
        list.addView(card, lp);
    }

    private void old(Model.Habit h) {
        LinearLayout row = Kit.listRow(this, Kit.emoji(this, h.emoji, h.color, 36), h.name,
                getString(R.string.best_streak) + ": " + Habits.best(h, Ui.today().toEpochDay()), null);
        Kit.clickable(row, v -> HabitViews.details(this, repo, h));
        list.addView(row);
    }
}
