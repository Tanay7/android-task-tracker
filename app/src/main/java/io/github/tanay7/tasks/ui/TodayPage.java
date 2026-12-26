package io.github.tanay7.tasks.ui;

import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.data.Stats;
import io.github.tanay7.tasks.data.TaskQuery;

/** Today: progress for the day, running timers, overdue, due today, the coming week and what got done. */
final class TodayPage extends Page {

    private Grid grid;
    private final List<Model.Task> visible = new ArrayList<>();
    private final Handler ticker = new Handler(Looper.getMainLooper());
    private final List<Runnable> clocks = new ArrayList<>();
    private boolean resumed = true;
    /** Sections opened with "Show all" (long ones start with their first few tasks). */
    private final java.util.Set<Integer> open = new java.util.HashSet<>();

    TodayPage(MainActivity a) {
        super(a);
    }

    @Override
    String title() {
        return c.getString(R.string.tab_today);
    }

    @Override
    View create() {
        grid = new Grid(c, 340);
        return scrolling(grid, 1280);
    }

    @Override
    List<Model.Task> visibleTasks() {
        return visible;
    }

    @Override
    QuickAdd.Defaults quickAddDefaults() {
        QuickAdd.Defaults d = new QuickAdd.Defaults();
        d.due = LocalDate.now().toEpochDay();
        return d;
    }

    @Override
    void appbarActions(LinearLayout bar) {
        a.addBarAction(R.drawable.ic_search, R.string.search_all, () -> More.search(a));
        a.addBarAction(R.drawable.ic_apps, R.string.more_tools, () -> More.show(a));
    }

    @Override
    void onResumed() {
        resumed = true;
        tick();
    }

    @Override
    void onPaused() {
        resumed = false;
        ticker.removeCallbacksAndMessages(null);
    }

    private void tick() {
        ticker.removeCallbacksAndMessages(null);
        if (clocks.isEmpty() || !resumed) return;
        for (Runnable r : clocks) r.run();
        ticker.postDelayed(this::tick, 1000);
    }

    @Override
    void refresh() {
        view();
        grid.removeAllViews();
        visible.clear();
        clocks.clear();
        List<Model.Task> all = repo.tasks();
        if (all.isEmpty()) {
            welcome();
            return;
        }
        long today = LocalDate.now().toEpochDay();
        Map<Long, Integer> kinds = repo.kinds();
        Map<Long, Integer> pos = new java.util.HashMap<>();
        for (Model.Status s : repo.statuses()) pos.put(s.id, s.position);
        java.util.Comparator<Model.Task> order = TaskQuery.comparator(TaskQuery.SORT_SMART, pos, kinds);

        List<Model.Task> overdue = new ArrayList<>(), dueToday = new ArrayList<>(), upcoming = new ArrayList<>(),
                doneToday = new ArrayList<>(), pinned = new ArrayList<>(), running = new ArrayList<>();
        LocalDate now = LocalDate.now();
        for (Model.Task t : all) {
            int kind = kinds.containsKey(t.statusId) ? kinds.get(t.statusId) : Model.KIND_TODO;
            boolean closed = Model.isClosed(kind);
            if (t.timerStart > 0) running.add(t);
            if (closed) {
                if (kind == Model.KIND_DONE && t.completed > 0 && Stats.day(t.completed, java.time.ZoneId.systemDefault()).equals(now)) {
                    doneToday.add(t);
                }
                continue;
            }
            if (t.hasDue() && t.due < today) overdue.add(t);
            else if (t.hasDue() && t.due == today) dueToday.add(t);
            else if (t.hasDue() && t.due <= today + 7) upcoming.add(t);
            else if (t.pinned) pinned.add(t);
            else if (!t.hasDue() && kind == Model.KIND_ACTIVE) pinned.add(t);
        }
        Collections.sort(overdue, order);
        Collections.sort(dueToday, order);
        Collections.sort(upcoming, order);
        Collections.sort(pinned, order);
        Collections.sort(doneToday, (x, y) -> Long.compare(y.completed, x.completed));

        hero(dueToday.size(), overdue.size(), doneToday.size());
        if (!running.isEmpty()) timers(running);
        plan(overdue.size());
        if (ReviewActivity.due(c, a.prefs)) {
            offer(R.drawable.ic_trend, c.getString(R.string.weekly_review), c.getString(R.string.weekly_review_offer), () -> More.review(a));
        }

        if (!overdue.isEmpty()) {
            LinearLayout card = taskCard(c.getString(R.string.overdue_n, overdue.size()), c.getString(R.string.move_to_today), () -> {
                Repo.Change ch = repo.setDue(Repo.ids(overdue), today);
                a.snack(c.getString(R.string.moved_n_today, overdue.size()), c.getString(R.string.undo), () -> repo.undo(ch));
            });
            ((TextView) ((LinearLayout) card.getChildAt(0)).getChildAt(0)).setTextColor(c.getColor(R.color.danger));
            fill(card, R.string.overdue, overdue, 10, false);
            grid.addView(card);
        }

        habits(today);

        if (dueToday.isEmpty()) {
            LinearLayout card = Kit.card(c);
            card.addView(Kit.header(c, c.getString(R.string.due_today), null, null));
            card.addView(Kit.empty(c, doneToday.isEmpty() ? "☀️" : "🎉", c.getString(doneToday.isEmpty()
                            ? R.string.nothing_today : R.string.all_done_today), c.getString(R.string.nothing_today_sub),
                    c.getString(R.string.add_task), () -> QuickAdd.show(a, repo, quickAddDefaults())));
            grid.addView(card);
        } else {
            LinearLayout card = taskCard(c.getString(R.string.due_today_n, dueToday.size()), null, null);
            fill(card, R.string.due_today, dueToday, 30, false);
            grid.addView(card);
        }

        if (a.prefs.thoughtsToday()) {
            grid.addView(Thoughts.card(a, taskCard(c.getString(R.string.thoughts), c.getString(R.string.see_all), () -> Thoughts.show(a))));
        }

        if (!pinned.isEmpty()) {
            LinearLayout card = taskCard(c.getString(R.string.pinned_and_active), null, null);
            fill(card, R.string.pinned_and_active, pinned, 10, false);
            grid.addView(card);
        }

        if (!upcoming.isEmpty()) {
            LinearLayout card = taskCard(c.getString(R.string.next_7_days), c.getString(R.string.calendar),
                    () -> a.show(io.github.tanay7.tasks.data.Prefs.TAB_CALENDAR));
            Collections.sort(upcoming, (x, y) -> x.due != y.due ? Long.compare(x.due, y.due) : order.compare(x, y));
            fill(card, R.string.next_7_days, upcoming, 20, true);
            grid.addView(card);
        }

        if (!doneToday.isEmpty()) {
            boolean open = a.prefs.completedTodayOpen();
            LinearLayout card = taskCard(c.getString(R.string.done_today_n, doneToday.size()),
                    c.getString(open ? R.string.hide : R.string.show), () -> {
                        a.prefs.completedTodayOpen(!open);
                        refresh();
                    });
            if (open) fill(card, R.string.show, doneToday, 10, false);
            grid.addView(card);
        }
        View tip = Tips.card(a, this::refresh);
        if (tip != null) grid.addView(tip);
        tick();
    }

    /** Today's habits, to tick where the day's tasks are. */
    private void habits(long today) {
        List<Model.Habit> on = repo.habits().on(today);
        if (on.isEmpty()) return;
        int done = 0;
        for (Model.Habit h : on) if (io.github.tanay7.tasks.data.Habits.done(h, today)) done++;
        LinearLayout card = taskCard(c.getString(R.string.habits_n, done, on.size()), c.getString(R.string.see_all), () -> More.habits(a));
        for (Model.Habit h : on) {
            LinearLayout row = HabitViews.row(c, repo, h, today, () -> HabitViews.details(a, repo, h));
            row.setPadding(Ui.dp(c, 4), 0, 0, 0);
            card.addView(row);
        }
        grid.addView(card);
    }

    /** Offers to plan the day, until that was done today (late tasks since then bring it back). */
    private void plan(int late) {
        if (late == 0 && a.prefs.plannedDay() == LocalDate.now().toEpochDay()) return;
        int n = Planner.toPlan(repo).size();
        if (n < 2) return;
        offer(R.drawable.ic_magic, c.getString(R.string.plan_my_day), late > 0 ? c.getString(R.string.plan_sub_late, late, n - late)
                : c.getString(R.string.plan_sub, n), () -> Planner.start(a));
    }

    private void offer(int icon, String title, String about, Runnable open) {
        LinearLayout card = Kit.card(c);
        LinearLayout row = Kit.row(c);
        row.addView(Kit.glyph(c, icon, c.getColor(R.color.primary), 40));
        row.addView(Kit.hspace(c, 12));
        LinearLayout words = Kit.column(c);
        words.addView(Kit.bold(c, title, 16, R.color.text));
        words.addView(Kit.text(c, about, 13, R.color.text2));
        row.addView(words, Kit.weight(1));
        row.addView(Kit.vector(c, R.drawable.ic_chevron_right, c.getColor(R.color.text3), 22));
        card.addView(row);
        Kit.tappableCard(card, v -> open.run());
        Grid.wide(card);
        grid.addView(card);
    }

    /** The section's first {@code few} tasks (all once "Show all" was tapped), with a line per day when {@code days}. */
    private void fill(LinearLayout card, int section, List<Model.Task> tasks, int few, boolean days) {
        // not worth a button for two more
        int n = open.contains(section) || tasks.size() <= few + 2 ? tasks.size() : few;
        long lastDay = Long.MIN_VALUE;
        for (Model.Task t : tasks.subList(0, n)) {
            if (days && t.due != lastDay) {
                lastDay = t.due;
                TextView d = Kit.label(c, Ui.day(c, t.due));
                d.setPadding(Ui.dp(c, 6), Ui.dp(c, 10), 0, Ui.dp(c, 2));
                card.addView(d);
            }
            card.addView(TaskRow.build(c, repo, a, t, true, section == R.string.show || a.prefs.compact()));
            visible.add(t);
        }
        if (n < tasks.size()) {
            card.addView(Kit.button(c, c.getString(R.string.show_all_n, tasks.size()), 2, v -> {
                open.add(section);
                refresh();
            }));
        }
    }

    private void hero(int dueToday, int overdue, int doneToday) {
        Stats s = repo.stats(7);
        LinearLayout hero = Kit.hero(c);
        Grid.wide(hero);
        LinearLayout top = Kit.row(c);
        LinearLayout texts = Kit.column(c);
        texts.addView(Kit.white(c, Ui.greeting(c), 22, true, 1f));
        texts.addView(Kit.white(c, Ui.longDay(LocalDate.now().toEpochDay()), 14, false, 0.85f));
        String summary;
        if (s.today.total == 0) summary = c.getString(R.string.hero_free);
        else if (s.today.done == s.today.total) summary = c.getString(R.string.hero_all_done);
        else summary = c.getString(R.string.hero_left, s.today.total - s.today.done);
        TextView sum = Kit.white(c, summary, 15, false, 0.95f);
        sum.setPadding(0, Ui.dp(c, 10), 0, 0);
        texts.addView(sum);
        top.addView(texts, Kit.weight(1));
        RingView ring = new RingView(c, 0x40FFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xD9FFFFFF);
        ring.set(s.today.value(), s.today.total == 0 ? "–" : Ui.percent(s.today.value()),
                c.getString(R.string.n_of_m, s.today.done, s.today.total));
        top.addView(ring, Kit.lp(Ui.dp(c, 96), Ui.dp(c, 96)));
        hero.addView(top);

        LinearLayout stats = Kit.row(c);
        stats.setPadding(0, Ui.dp(c, 16), 0, 0);
        stats.addView(heroStat(String.valueOf(dueToday), c.getString(R.string.stat_due_today)), Kit.weight(1));
        stats.addView(heroStat(String.valueOf(overdue), c.getString(R.string.stat_overdue)), Kit.weight(1));
        stats.addView(heroStat(String.valueOf(doneToday), c.getString(R.string.stat_done_today)), Kit.weight(1));
        stats.addView(heroStat(s.streak + (s.streak > 0 ? " 🔥" : ""), c.getString(R.string.stat_streak)), Kit.weight(1));
        hero.addView(stats);
        Kit.tappableCard(hero, v -> a.show(io.github.tanay7.tasks.data.Prefs.TAB_STATS));
        grid.addView(hero);
    }

    private View heroStat(String value, String label) {
        LinearLayout col = Kit.column(c);
        TextView v = Kit.single(Kit.white(c, value, 20, true, 1f));
        Kit.fit(v, 12);
        col.addView(v);
        TextView l = Kit.single(Kit.white(c, label, 12, false, 0.8f));
        Kit.fit(l, 8);
        col.addView(l);
        return col;
    }

    private void timers(List<Model.Task> running) {
        LinearLayout card = Kit.card(c);
        Grid.wide(card);
        card.addView(Kit.header(c, c.getString(R.string.tracking_time), null, null));
        for (Model.Task t : running) {
            LinearLayout row = Kit.row(c);
            row.setMinimumHeight(Ui.dp(c, 52));
            row.addView(Kit.glyph(c, R.drawable.ic_timer, c.getColor(R.color.primary), 36));
            row.addView(Kit.hspace(c, 12));
            LinearLayout texts = Kit.column(c);
            texts.addView(Kit.single(Kit.text(c, t.title, 16, R.color.text)));
            TextView clock = Kit.bold(c, Ui.clock(t.spentNow(System.currentTimeMillis())), 14, R.color.primary);
            clock.setFontFeatureSettings("tnum");
            texts.addView(clock);
            clocks.add(() -> clock.setText(Ui.clock(t.spentNow(System.currentTimeMillis()))));
            row.addView(texts, Kit.weight(1));
            row.addView(Kit.button(c, c.getString(R.string.stop), 1, v -> repo.stopTimer(t.id)));
            Kit.clickable(row, v -> a.open(t));
            card.addView(row);
        }
        grid.addView(card);
    }

    private void welcome() {
        LinearLayout card = Kit.card(c);
        Grid.wide(card);
        LinearLayout box = Kit.empty(c, "✅", c.getString(R.string.welcome_title), c.getString(R.string.welcome_sub),
                c.getString(R.string.add_first_task), () -> QuickAdd.show(a, repo, quickAddDefaults()));
        TextView samples = Kit.button(c, c.getString(R.string.add_samples), 2, v -> repo.addSamples());
        LinearLayout.LayoutParams lp = Kit.lp(Kit.WRAP, Kit.WRAP);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.topMargin = Ui.dp(c, 4);
        box.addView(samples, lp);
        // a new phone: the latest backup from the backup folder, or any backup file
        TextView restore = Kit.button(c, c.getString(R.string.restore_a_backup), 2, v -> c.startActivity(
                new android.content.Intent(c, RestoreActivity.class).putExtra(RestoreActivity.EXTRA_OFFER, true)));
        LinearLayout.LayoutParams rp = Kit.lp(Kit.WRAP, Kit.WRAP);
        rp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(restore, rp);
        TextView guide = Kit.button(c, c.getString(R.string.how_to_use), 2, v -> a.startActivity(GuideActivity.open(c, null)));
        LinearLayout.LayoutParams gp = Kit.lp(Kit.WRAP, Kit.WRAP);
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(guide, gp);
        card.addView(box);
        grid.addView(card);
    }
}
