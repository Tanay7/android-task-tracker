package io.github.tanay7.tasks.ui;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Habits;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.data.Review;

/** The weekly review: what got done, what slipped (to move on from here), habits, goals and the week ahead. */
public class ReviewActivity extends TaskScreen {

    private LinearLayout list;
    private long day;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        day = state != null ? state.getLong("day") : reviewed(this).toEpochDay();
        list = screen(getString(R.string.weekly_review));
        help("review");
        action(R.drawable.ic_print, R.string.export_print, () -> startActivity(ExportActivity.open(this, ExportActivity.REVIEW,
                LocalDate.ofEpochDay(day).with(TemporalAdjusters.previousOrSame(Ui.weekStart(this))).toEpochDay(), false)));
        prefs.reviewSeen(reviewed(this).toEpochDay());
        repo.addListener(this);
        fill();
    }

    /** The week to look back on: until the evening of its last day that is the one before. */
    static LocalDate reviewed(android.content.Context c) {
        LocalDate today = Ui.today(), start = today.with(TemporalAdjusters.previousOrSame(Ui.weekStart(c)));
        boolean over = today.toEpochDay() - start.toEpochDay() == 6;
        return over ? start : today.equals(start) ? start.minusWeeks(1) : start;
    }

    /** On the last day of a week and the first of the next, until it was looked at. */
    static boolean due(android.content.Context c, io.github.tanay7.tasks.data.Prefs prefs) {
        LocalDate today = Ui.today(), start = today.with(TemporalAdjusters.previousOrSame(Ui.weekStart(c)));
        long into = today.toEpochDay() - start.toEpochDay();
        return (into == 6 || into == 0) && prefs.reviewSeen() < reviewed(c).toEpochDay();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong("day", day);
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

    private void go(int weeks) {
        day += 7L * weeks;
        fill();
    }

    private LinearLayout card(CharSequence title, CharSequence action, Runnable run) {
        LinearLayout card = Kit.card(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 10));
        card.addView(Kit.header(this, title, action, run));
        LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
        lp.topMargin = Ui.dp(this, 12);
        list.addView(card, lp);
        return card;
    }

    private void fill() {
        list.removeAllViews();
        LocalDate from = LocalDate.ofEpochDay(day).with(TemporalAdjusters.previousOrSame(Ui.weekStart(this))), today = Ui.today();
        long first = from.toEpochDay();
        Review r = Review.of(repo.tasks(), repo.kinds(), from, today, ZoneId.systemDefault());

        LinearLayout head = Kit.row(this);
        head.addView(Kit.iconButton(this, R.drawable.ic_chevron_left, R.string.previous_week, v -> go(-1)));
        TextView name = Kit.single(Kit.bold(this, WeekPlan.range(from), 17, R.color.text));
        name.setGravity(Gravity.CENTER);
        name.setAccessibilityHeading(true);
        head.addView(name, Kit.weight(1));
        android.widget.ImageButton later = Kit.iconButton(this, R.drawable.ic_chevron_right, R.string.next_week, v -> go(1));
        // nothing to look back on yet
        boolean last = from.plusWeeks(1).isAfter(today);
        later.setEnabled(!last);
        later.setAlpha(last ? 0.3f : 1);
        head.addView(later);
        list.addView(head);

        LinearLayout hero = Kit.hero(this);
        int n = r.done.size(), more = n - r.doneBefore;
        hero.addView(Kit.white(this, getResources().getQuantityString(R.plurals.review_finished, n, n), 24, true, 1f));
        hero.addView(Kit.white(this, more == 0 ? getString(R.string.review_same) : getResources().getQuantityString(more > 0
                ? R.plurals.review_more : R.plurals.review_fewer, Math.abs(more), Math.abs(more)), 14, false, 0.9f));
        LinearLayout stats = Kit.row(this);
        stats.setPadding(0, Ui.dp(this, 16), 0, 0);
        stats.addView(stat(String.valueOf(r.created), getString(R.string.stat_created)), Kit.weight(1));
        stats.addView(stat(String.valueOf(r.slipped.size()), getString(R.string.slipped)), Kit.weight(1));
        stats.addView(stat(r.best < 0 ? "–" : Ui.weekdayShort(from.plusDays(r.best).getDayOfWeek()), getString(R.string.best_day)), Kit.weight(1));
        long time = repo.tracked(Repo.millis(from, 0), Repo.millis(from.plusWeeks(1), 0));
        stats.addView(stat(time < 60 ? "–" : Ui.duration(this, time), getString(R.string.time_tracked)), Kit.weight(1));
        hero.addView(stats);
        list.addView(hero, Kit.lp(Kit.MATCH, Kit.WRAP));

        if (!r.slipped.isEmpty()) {
            LinearLayout card = card(getString(R.string.slipped_n, r.slipped.size()), getString(R.string.move_to_today), () -> move(r.slipped));
            card.addView(Kit.text(this, getString(R.string.slipped_sub), 13, R.color.text2));
            rows(card, r.slipped, 20);
        }

        LinearLayout finished = card(getString(R.string.finished_n, n), null, null);
        if (n == 0) {
            finished.addView(Kit.text(this, getString(R.string.review_nothing), 14, R.color.text2));
        } else {
            BarChart chart = new BarChart(this, getColor(R.color.success), 0);
            String[] labels = new String[7];
            for (int i = 0; i < 7; i++) labels[i] = Ui.weekdayShort(from.plusDays(i).getDayOfWeek());
            chart.set(r.perDay, null, labels, r.best);
            finished.addView(chart);
            if (r.late > 0) finished.addView(Kit.text(this, getResources().getQuantityString(R.plurals.review_late, r.late, r.late), 13, R.color.text2));
            rows(finished, r.done, 8);
        }

        long to = Math.min(first + 6, today.toEpochDay());
        LinearLayout habits = null;
        for (Model.Habit h : repo.habits().all()) {
            int[] rate = Habits.rate(h, first, to);
            if (h.archived || rate[1] == 0) continue;
            if (habits == null) habits = card(getString(R.string.habits), getString(R.string.see_all), () -> More.habits(this));
            bar(habits, (h.emoji + " " + h.name).trim(), getString(R.string.n_of_m, rate[0], rate[1]), rate[0] / (float) rate[1], h.color);
        }
        LinearLayout goals = null;
        for (Model.Goal g : repo.goals().all()) {
            if (g.doneAt > 0) continue;
            if (goals == null) goals = card(getString(R.string.goals), getString(R.string.see_all), () -> More.goals(this));
            int now = 0;
            for (Model.Task t : r.done) if (t.goalId == g.id) now++;
            bar(goals, (g.emoji + " " + g.name).trim(), now > 0 ? getString(R.string.plus_this_week, now) : Ui.percent(g.progress()), g.progress(), g.color);
        }

        List<Model.Note> thoughts = repo.notes().thoughts(first, first + 6);
        if (!thoughts.isEmpty()) {
            LinearLayout card = card(getString(R.string.thoughts_n, thoughts.size()), getString(R.string.see_all), () -> Thoughts.show(this));
            for (Model.Note t : thoughts.subList(0, Math.min(6, thoughts.size()))) card.addView(Thoughts.row(this, repo, t, 3));
            if (thoughts.size() > 6) card.addView(Kit.text(this, getString(R.string.and_n_more, thoughts.size() - 6), 13, R.color.text3));
        }

        if (!r.next.isEmpty()) {
            LinearLayout next = card(getString(R.string.week_after_n, r.next.size()), null, null);
            rows(next, r.next, 10);
        }
    }

    private LinearLayout stat(String value, String label) {
        LinearLayout col = Kit.column(this);
        TextView v = Kit.single(Kit.white(this, value, 20, true, 1f));
        Kit.fit(v, 11);
        col.addView(v);
        TextView l = Kit.single(Kit.white(this, label, 12, false, 0.8f));
        Kit.fit(l, 8);
        col.addView(l);
        return col;
    }

    private void bar(LinearLayout card, String name, String value, float part, int color) {
        LinearLayout row = Kit.row(this);
        row.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 4));
        row.addView(Kit.single(Kit.text(this, name, 15, R.color.text)), Kit.weight(1));
        row.addView(Kit.text(this, value, 13, R.color.text2));
        card.addView(row);
        card.addView(ProgressView.of(this, part, Appearance.ink(color), 7));
        card.addView(Kit.space(this, 6));
    }

    private void rows(LinearLayout card, List<Model.Task> tasks, int most) {
        for (Model.Task t : tasks.subList(0, Math.min(most, tasks.size()))) card.addView(TaskRow.build(this, repo, this, t, true, true));
        if (tasks.size() > most) card.addView(Kit.text(this, getString(R.string.and_n_more, tasks.size() - most), 13, R.color.text3));
    }

    private void move(List<Model.Task> tasks) {
        Repo.Change ch = repo.setDue(new ArrayList<>(Repo.ids(tasks)), Ui.today().toEpochDay());
        snack(getString(R.string.moved_n_today, tasks.size()), getString(R.string.undo), () -> repo.undo(ch));
    }
}
