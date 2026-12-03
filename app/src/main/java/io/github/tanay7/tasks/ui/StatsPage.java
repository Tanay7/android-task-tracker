package io.github.tanay7.tasks.ui;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Stats;
import io.github.tanay7.tasks.data.TaskQuery;

/** Completion rates and how the work went: per day, week, status, project, priority, tag, weekday and hour. */
final class StatsPage extends Page {

    static final int[] PERIODS = {7, 30, 90, 0};
    private Grid grid;

    StatsPage(MainActivity a) {
        super(a);
    }

    @Override
    String title() {
        return c.getString(R.string.tab_stats);
    }

    @Override
    boolean showFab() {
        return false;
    }

    @Override
    View create() {
        grid = new Grid(c, 340);
        return scrolling(grid, 1280);
    }

    @Override
    void refresh() {
        view();
        grid.removeAllViews();
        int periodIndex = Math.max(0, Math.min(PERIODS.length - 1, a.prefs.statsPeriod()));
        int days = PERIODS[periodIndex];
        Stats s = repo.stats(days);

        String[] names = {c.getString(R.string.period_7), c.getString(R.string.period_30), c.getString(R.string.period_90),
                c.getString(R.string.period_all)};
        LinearLayout seg = Kit.segmented(c, names, periodIndex, i -> {
            a.prefs.statsPeriod(i);
            refresh();
        });
        Grid.wide(seg);
        grid.addView(seg);

        if (repo.tasks().isEmpty()) {
            LinearLayout card = Kit.card(c);
            Grid.wide(card);
            card.addView(Kit.empty(c, "📊", c.getString(R.string.stats_empty), c.getString(R.string.stats_empty_sub), null, null));
            grid.addView(card);
            return;
        }
        hero(s);
        perDay(s, days);
        createdVsDone(s);
        statuses(s);
        projects(s);
        priorities(s);
        tags(s);
        habits(s);
        when(s);
        heatmap(s);
        time(s);
    }

    private void hero(Stats s) {
        LinearLayout hero = Kit.hero(c);
        Grid.wide(hero);
        LinearLayout top = Kit.row(c);
        RingView ring = new RingView(c, 0x40FFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xD9FFFFFF);
        ring.set(s.completion.value(), Ui.percent(s.completion.value()), c.getString(R.string.completed_lower));
        top.addView(ring, Kit.lp(Ui.dp(c, 112), Ui.dp(c, 112)));
        top.addView(Kit.hspace(c, 18));
        LinearLayout texts = Kit.column(c);
        texts.addView(Kit.white(c, c.getString(R.string.completion_rate), 20, true, 1f));
        texts.addView(Kit.white(c, c.getString(R.string.completion_rate_sub, s.completion.done, s.completion.total), 14, false, 0.9f));
        TextView period = Kit.white(c, s.periodStart == null ? c.getString(R.string.period_all_long)
                : c.getString(R.string.period_since, Ui.day(c, s.periodStart.toEpochDay())), 13, false, 0.75f);
        period.setPadding(0, Ui.dp(c, 6), 0, 0);
        texts.addView(period);
        top.addView(texts, Kit.weight(1));
        hero.addView(top);
        LinearLayout row = Kit.row(c);
        row.setPadding(0, Ui.dp(c, 16), 0, 0);
        row.addView(heroStat(String.valueOf(s.completed), c.getString(R.string.stat_completed)), Kit.weight(1));
        row.addView(heroStat(String.valueOf(s.created), c.getString(R.string.stat_created)), Kit.weight(1));
        row.addView(heroStat(s.onTime.total == 0 ? "–" : Ui.percent(s.onTime.value()), c.getString(R.string.stat_on_time)), Kit.weight(1));
        row.addView(heroStat(String.valueOf(s.overdue), c.getString(R.string.stat_overdue)), Kit.weight(1));
        hero.addView(row);
        grid.addView(hero);

        // small tiles
        LinearLayout tiles = Kit.row(c);
        Grid.wide(tiles);
        tiles.addView(tile(c.getString(R.string.today), Ui.percent(s.today.value()), c.getString(R.string.n_of_m, s.today.done, s.today.total),
                s.today.value(), c.getColor(R.color.primary)), tileLp(true));
        tiles.addView(tile(c.getString(R.string.this_week), Ui.percent(s.week.value()), c.getString(R.string.n_of_m, s.week.done, s.week.total),
                s.week.value(), c.getColor(R.color.info)), tileLp(true));
        tiles.addView(tile(c.getString(R.string.subtasks), s.subtasks.total == 0 ? "–" : Ui.percent(s.subtasks.value()),
                c.getString(R.string.n_of_m, s.subtasks.done, s.subtasks.total), s.subtasks.value(), c.getColor(R.color.success)), tileLp(false));
        grid.addView(tiles);
    }

    private LinearLayout.LayoutParams tileLp(boolean gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Kit.WRAP, 1);
        if (gap) lp.setMarginEnd(Ui.dp(c, 10));
        return lp;
    }

    private View tile(String label, String value, String sub, float fraction, int color) {
        LinearLayout t = Kit.card(c);
        t.setPadding(Ui.dp(c, 12), Ui.dp(c, 12), Ui.dp(c, 12), Ui.dp(c, 12));
        t.addView(Kit.single(Kit.text(c, label, 13, R.color.text3)));
        TextView v = Kit.single(Kit.bold(c, value, 22, R.color.text));
        Kit.fit(v, 12);
        t.addView(v);
        TextView s = Kit.single(Kit.text(c, sub, 12, R.color.text3));
        Kit.fit(s, 8);
        t.addView(s);
        View bar = ProgressView.of(c, fraction, color, 5);
        ((LinearLayout.LayoutParams) bar.getLayoutParams()).topMargin = Ui.dp(c, 8);
        t.addView(bar);
        return t;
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

    private void perDay(Stats s, int days) {
        LinearLayout card = Kit.card(c);
        card.addView(Kit.header(c, c.getString(R.string.completed_per_day), null, null));
        BarChart chart = new BarChart(c, c.getColor(R.color.success), 0);
        String[] labels = new String[s.perDay.length];
        DateTimeFormatter f = DateTimeFormatter.ofPattern(s.perDay.length <= 7 ? "EEE" : "d MMM", Locale.getDefault());
        int total = 0, best = 0;
        for (int i = 0; i < labels.length; i++) {
            labels[i] = s.perDayStart.plusDays(i).format(f);
            total += s.perDay[i];
            best = Math.max(best, s.perDay[i]);
        }
        chart.set(s.perDay, null, labels, s.perDay.length - 1);
        card.addView(chart);
        float avg = s.perDay.length == 0 ? 0 : total / (float) s.perDay.length;
        card.addView(note(c.getString(R.string.per_day_note, String.format(Locale.getDefault(), "%.1f", avg), best)));
        grid.addView(card);
    }

    private void createdVsDone(Stats s) {
        LinearLayout card = Kit.card(c);
        card.addView(Kit.header(c, c.getString(R.string.created_vs_completed), null, null));
        BarChart chart = new BarChart(c, c.getColor(R.color.info), c.getColor(R.color.success));
        String[] labels = new String[Stats.WEEKS];
        DateTimeFormatter f = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault());
        for (int i = 0; i < labels.length; i++) labels[i] = s.firstWeekStart.plusWeeks(i).format(f);
        chart.set(s.createdPerWeek, s.completedPerWeek, labels, -1);
        card.addView(chart);
        LinearLayout legend = Kit.row(c);
        legend.setPadding(0, Ui.dp(c, 8), 0, 0);
        legend.addView(legendItem(c.getColor(R.color.info), c.getString(R.string.created)));
        legend.addView(Kit.hspace(c, 16));
        legend.addView(legendItem(c.getColor(R.color.success), c.getString(R.string.completed)));
        card.addView(legend);
        grid.addView(card);
    }

    private View legendItem(int color, String label) {
        LinearLayout r = Kit.row(c);
        r.addView(Kit.dot(c, color, 10));
        r.addView(Kit.hspace(c, 6));
        r.addView(Kit.text(c, label, 13, R.color.text2));
        return r;
    }

    private TextView note(String s) {
        TextView t = Kit.text(c, s, 13, R.color.text3);
        t.setPadding(0, Ui.dp(c, 8), 0, 0);
        return t;
    }

    private void statuses(Stats s) {
        LinearLayout card = Kit.card(c);
        card.addView(Kit.header(c, c.getString(R.string.by_status), null, null));
        List<Model.Status> st = repo.statuses();
        int[] values = new int[st.size()], colors = new int[st.size()];
        int total = 0;
        for (int i = 0; i < st.size(); i++) {
            Integer n = s.byStatus.get(st.get(i).id);
            values[i] = n == null ? 0 : n;
            colors[i] = Appearance.ink(st.get(i).color);
            total += values[i];
        }
        DonutChart donut = new DonutChart(c);
        donut.set(values, colors, String.valueOf(total), c.getString(R.string.tasks_lower));
        LinearLayout.LayoutParams dl = Kit.lp(Kit.WRAP, Kit.WRAP);
        dl.gravity = Gravity.CENTER_HORIZONTAL;
        dl.bottomMargin = Ui.dp(c, 8);
        card.addView(donut, dl);
        for (int i = 0; i < st.size(); i++) {
            Model.Status status = st.get(i);
            final long id = status.id;
            LinearLayout row = Kit.row(c);
            row.setMinimumHeight(Ui.dp(c, 40));
            row.addView(Kit.dot(c, colors[i], 10));
            row.addView(Kit.hspace(c, 10));
            row.addView(Kit.single(Kit.text(c, status.name, 15, R.color.text)), Kit.weight(1));
            row.addView(Kit.bold(c, values[i] + "  ·  " + (total == 0 ? "0%" : Ui.percent(values[i] / (float) total)), 14, R.color.text2));
            Kit.clickable(row, v -> openTasks(q -> {
                q.statuses.add(id);
            }));
            card.addView(row);
        }
        grid.addView(card);
    }

    private interface QueryEdit { void apply(TaskQuery q); }

    /** Opens the Tasks page with a filter. */
    private void openTasks(QueryEdit edit) {
        TaskQuery q = new TaskQuery();
        q.showClosed = true;
        edit.apply(q);
        a.prefs.tasksQuery(q.encode());
        a.recreatePagesQuery();
    }

    private void rateRow(LinearLayout card, View lead, String name, Stats.Rate r, int color, Runnable onClick) {
        LinearLayout box = Kit.column(c);
        box.setPadding(0, Ui.dp(c, 6), 0, Ui.dp(c, 6));
        LinearLayout row = Kit.row(c);
        if (lead != null) {
            row.addView(lead);
            row.addView(Kit.hspace(c, 10));
        }
        row.addView(Kit.single(Kit.text(c, name, 15, R.color.text)), Kit.weight(1));
        row.addView(Kit.bold(c, Ui.percent(r.value()), 14, R.color.text));
        TextView n = Kit.text(c, "  " + c.getString(R.string.n_of_m, r.done, r.total), 13, R.color.text3);
        row.addView(n);
        box.addView(row);
        View bar = ProgressView.of(c, r.value(), color, 6);
        ((LinearLayout.LayoutParams) bar.getLayoutParams()).topMargin = Ui.dp(c, 6);
        box.addView(bar);
        if (onClick != null) Kit.clickable(box, v -> onClick.run());
        box.setContentDescription(name + ", " + Ui.percent(r.value()) + ", " + c.getString(R.string.n_of_m, r.done, r.total));
        card.addView(box);
    }

    private void projects(Stats s) {
        if (s.byProject.isEmpty()) return;
        LinearLayout card = Kit.card(c);
        card.addView(Kit.header(c, c.getString(R.string.by_project), null, null));
        for (Model.Project p : repo.projects()) {
            Stats.Rate r = s.byProject.get(p.id);
            if (r == null) continue;
            rateRow(card, Kit.emoji(c, p.emoji.isEmpty() ? "📁" : p.emoji, p.color, 30), p.name, r, Appearance.ink(p.color),
                    () -> openTasks(q -> q.project = p.id));
        }
        Stats.Rate none = s.byProject.get(0L);
        if (none != null) {
            rateRow(card, Kit.emoji(c, "📥", c.getColor(R.color.text3), 30), c.getString(R.string.no_project), none,
                    c.getColor(R.color.text2), () -> openTasks(q -> q.project = 0));
        }
        grid.addView(card);
    }

    private void priorities(Stats s) {
        LinearLayout card = Kit.card(c);
        card.addView(Kit.header(c, c.getString(R.string.by_priority), null, null));
        boolean any = false;
        for (int p = Model.P_URGENT; p >= Model.P_NONE; p--) {
            Stats.Rate r = s.byPriority[p];
            if (r.total == 0) continue;
            any = true;
            final int pr = p;
            rateRow(card, Kit.vector(c, R.drawable.ic_flag, Ui.priorityColor(c, p), 20), Ui.priority(c, p), r,
                    Ui.priorityColor(c, p), () -> openTasks(q -> q.priorities.add(pr)));
        }
        if (any) grid.addView(card);
    }

    private void tags(Stats s) {
        if (s.byTag.isEmpty()) return;
        LinearLayout card = Kit.card(c);
        card.addView(Kit.header(c, c.getString(R.string.by_tag), null, null));
        List<Map.Entry<Long, Stats.Rate>> list = new ArrayList<>(s.byTag.entrySet());
        list.sort((x, y) -> Integer.compare(y.getValue().total, x.getValue().total));
        int n = 0;
        for (Map.Entry<Long, Stats.Rate> e : list) {
            Model.Tag t = repo.tag(e.getKey());
            if (t == null || n++ >= 8) continue;
            rateRow(card, null, "#" + t.name, e.getValue(), Appearance.ink(t.color), () -> openTasks(q -> q.tag = t.id));
        }
        grid.addView(card);
    }

    private void habits(Stats s) {
        LinearLayout card = Kit.card(c);
        card.addView(Kit.header(c, c.getString(R.string.streaks_speed), null, null));
        LinearLayout r1 = Kit.row(c);
        r1.addView(Kit.stat(c, c.getString(R.string.current_streak), c.getResources().getQuantityString(R.plurals.n_days, s.streak, s.streak),
                c.getColor(R.color.warning)), Kit.weight(1));
        r1.addView(Kit.stat(c, c.getString(R.string.best_streak), c.getResources().getQuantityString(R.plurals.n_days, s.bestStreak, s.bestStreak),
                c.getColor(R.color.text)), Kit.weight(1));
        card.addView(r1);
        card.addView(Kit.space(c, 14));
        LinearLayout r2 = Kit.row(c);
        String avg = s.avgDaysToComplete < 0 ? "–" : s.avgDaysToComplete < 1
                ? c.getString(R.string.under_a_day) : c.getString(R.string.days_decimal, String.format(Locale.getDefault(), "%.1f", s.avgDaysToComplete));
        r2.addView(Kit.stat(c, c.getString(R.string.avg_to_complete), avg, c.getColor(R.color.text)), Kit.weight(1));
        r2.addView(Kit.stat(c, c.getString(R.string.in_progress_now), String.valueOf(s.inProgress), c.getColor(R.color.info)), Kit.weight(1));
        card.addView(r2);
        card.addView(Kit.space(c, 14));
        LinearLayout r3 = Kit.row(c);
        r3.addView(Kit.stat(c, c.getString(R.string.waiting_now), String.valueOf(s.waiting), c.getColor(R.color.warning)), Kit.weight(1));
        r3.addView(Kit.stat(c, c.getString(R.string.due_soon), String.valueOf(s.dueSoon), c.getColor(R.color.primary)), Kit.weight(1));
        card.addView(r3);
        grid.addView(card);
    }

    private void when(Stats s) {
        LinearLayout card = Kit.card(c);
        card.addView(Kit.header(c, c.getString(R.string.when_you_finish), null, null));
        DayOfWeek first = Ui.weekStart(c);
        int[] wd = new int[7];
        String[] wl = new String[7];
        int bestDay = -1;
        for (int i = 0; i < 7; i++) {
            DayOfWeek d = first.plus(i);
            wd[i] = s.byWeekday[d.getValue() - 1];
            wl[i] = Ui.weekdayShort(d);
            if (wd[i] > 0 && (bestDay < 0 || wd[i] > wd[bestDay])) bestDay = i;
        }
        BarChart days = new BarChart(c, c.getColor(R.color.primary), 0);
        days.set(wd, null, wl, bestDay);
        card.addView(days);
        int bestHour = -1;
        String[] hl = new String[24];
        for (int h = 0; h < 24; h++) {
            hl[h] = String.valueOf(h);
            if (s.byHour[h] > 0 && (bestHour < 0 || s.byHour[h] > s.byHour[bestHour])) bestHour = h;
        }
        BarChart hours = new BarChart(c, c.getColor(R.color.info), 0);
        hours.set(s.byHour, null, hl, bestHour);
        card.addView(Kit.label(c, c.getString(R.string.by_hour)));
        card.addView(hours);
        if (bestDay >= 0 && bestHour >= 0) {
            card.addView(note(c.getString(R.string.most_productive, first.plus(bestDay).getDisplayName(java.time.format.TextStyle.FULL,
                    Locale.getDefault()), Ui.time(c, bestHour * 60))));
        }
        grid.addView(card);
    }

    private void heatmap(Stats s) {
        LinearLayout card = Kit.card(c);
        Grid.wide(card);
        card.addView(Kit.header(c, c.getString(R.string.activity), null, null));
        HeatmapView h = new HeatmapView(c);
        h.set(s.doneByDay, LocalDate.now(), Ui.weekStart(c));
        card.addView(h, Kit.lp(Kit.MATCH, Kit.WRAP));
        grid.addView(card);
    }

    private void time(Stats s) {
        if (s.trackedSeconds == 0 && s.estimated == 0) return;
        LinearLayout card = Kit.card(c);
        card.addView(Kit.header(c, c.getString(R.string.time_tracked), null, null));
        card.addView(Kit.stat(c, c.getString(R.string.total_tracked), Ui.duration(c, s.trackedSeconds), c.getColor(R.color.primary)));
        long max = 1;
        for (long v : s.trackedByProject.values()) max = Math.max(max, v);
        for (Map.Entry<Long, Long> e : s.trackedByProject.entrySet()) {
            Model.Project p = repo.project(e.getKey());
            String name = p == null ? c.getString(R.string.no_project) : (p.emoji + " " + p.name).trim();
            int color = p == null ? c.getColor(R.color.text2) : Appearance.ink(p.color);
            LinearLayout row = Kit.row(c);
            row.setPadding(0, Ui.dp(c, 10), 0, Ui.dp(c, 4));
            row.addView(Kit.single(Kit.text(c, name, 15, R.color.text)), Kit.weight(1));
            row.addView(Kit.bold(c, Ui.duration(c, e.getValue()), 14, R.color.text2));
            card.addView(row);
            card.addView(ProgressView.of(c, e.getValue() / (float) max, color, 6));
        }
        if (s.estimated > 0) {
            float ratio = s.estimateMinutes == 0 ? 0 : s.estimateSpentSeconds / 60f / s.estimateMinutes;
            card.addView(note(c.getString(R.string.estimate_accuracy, s.estimated, Ui.duration(c, s.estimateMinutes * 60),
                    Ui.duration(c, s.estimateSpentSeconds), Ui.percent(ratio))));
        }
        grid.addView(card);
    }

    static int periodIndex(Prefs p) {
        return Math.max(0, Math.min(PERIODS.length - 1, p.statsPeriod()));
    }
}
