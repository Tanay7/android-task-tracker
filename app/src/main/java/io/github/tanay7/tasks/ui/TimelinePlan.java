package io.github.tanay7.tasks.ui;

import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;

/** The timeline (Gantt chart) of the open tasks that have a date. */
final class TimelinePlan implements CalendarPage.Mode, TimelineView.Host {

    private static final float[] DAY_DP = {44, 16, 5};
    private static final int MOST = 200;

    private final CalendarPage page;
    private final MainActivity a;
    private final Repo repo;
    private LinearLayout root;
    private FrameLayout body;
    private ScrollView scroll;
    private HorizontalScrollView wide;
    private TimelineView view;
    private TimelineView.Head head;
    private LinearLayout chart;
    private boolean placed;

    TimelinePlan(CalendarPage page) {
        this.page = page;
        this.a = page.a;
        this.repo = page.repo;
    }

    @Override
    public View view() {
        if (root != null) return root;
        root = Kit.column(a);
        LinearLayout zoom = Kit.segmented(a, new String[]{a.getString(R.string.zoom_days), a.getString(R.string.zoom_weeks), a.getString(R.string.zoom_months)},
                a.prefs.timelineZoom(), i -> {
                    a.prefs.timelineZoom(i);
                    placed = false;
                    refresh();
                });
        root.addView(zoom, page.bar(6));
        body = new FrameLayout(a);
        root.addView(body, new LinearLayout.LayoutParams(Kit.MATCH, 0, 1));
        wide = new HorizontalScrollView(a);
        wide.setFillViewport(true);
        chart = Kit.column(a);
        head = new TimelineView.Head(a);
        chart.addView(head);
        scroll = new ScrollView(a);
        scroll.setFillViewport(true);
        view = new TimelineView(a, scroll, this);
        scroll.addView(view, new FrameLayout.LayoutParams(Kit.WRAP, Kit.WRAP));
        chart.addView(scroll, new LinearLayout.LayoutParams(Kit.WRAP, 0, 1));
        wide.addView(chart, new FrameLayout.LayoutParams(Kit.WRAP, Kit.MATCH));
        return root;
    }

    @Override
    public ScrollView scroller() {
        return scroll;
    }

    void today() {
        placed = false;
    }

    @Override
    public void refresh() {
        long today = Ui.today().toEpochDay(), first = today - 14, last = today + 45;
        List<TimelineView.Row> rows = new ArrayList<>();
        long week = Repo.millis(Ui.today().minusDays(7), 0);
        for (Model.Task t : repo.tasks()) {
            if (!t.hasDue() && t.start == Model.NO_DATE) continue;
            int k = repo.kind(t.statusId);
            // what was finished lately stays, to see where things are
            if (k == Model.KIND_CANCELLED || k == Model.KIND_DONE && t.completed < week) continue;
            rows.add(new TimelineView.Row(t));
        }
        rows.sort((x, y) -> x.from != y.from ? Long.compare(x.from, y.from) : x.to != y.to ? Long.compare(x.to, y.to)
                : Long.compare(x.task.id, y.task.id));
        body.removeAllViews();
        if (rows.isEmpty()) {
            LinearLayout empty = Kit.empty(a, "📏", a.getString(R.string.timeline_empty), a.getString(R.string.timeline_empty_sub),
                    a.getString(R.string.add_task), () -> QuickAdd.show(a, repo, page.quickAddDefaults()));
            body.addView(empty);
            return;
        }
        if (rows.size() > MOST) rows = new ArrayList<>(rows.subList(0, MOST));
        for (TimelineView.Row r : rows) {
            // not further than two years either way, whatever was typed
            first = Math.max(today - 730, Math.min(first, r.from - 3));
            last = Math.min(today + 730, Math.max(last, r.to + 21));
        }
        float dayDp = DAY_DP[Math.max(0, Math.min(2, a.prefs.timelineZoom()))];
        // no empty space at the end
        last = Math.max(last, first + (long) (Ui.widthDp(a) / dayDp) + 1);
        float day = dayDp * a.getResources().getDisplayMetrics().density;
        head.set(first, last, day);
        view.set(rows, first, last, day);
        body.addView(wide, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
        if (!placed) {
            placed = true;
            wide.post(() -> {
                int x = Math.max(0, view.x(today) - wide.getWidth() / 4);
                wide.scrollTo(wide.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? view.getWidth() - x - wide.getWidth() : x, 0);
            });
        }
    }

    // ---------------------------------------------------------------- TimelineView.Host

    @Override
    public int color(Model.Task t) {
        int k = repo.kind(t.statusId);
        if (k == Model.KIND_DONE) return a.getColor(R.color.success);
        if (t.hasDue() && t.due < Ui.today().toEpochDay()) return a.getColor(R.color.danger);
        Model.Project p = repo.project(t.projectId);
        return p != null ? Appearance.ink(p.color) : Appearance.ink(repo.status(t.statusId).color);
    }

    @Override
    public void open(Model.Task t) {
        a.open(t);
    }

    @Override
    public void shift(long id, int days) {
        Model.Task t = repo.task(id);
        if (t == null) return;
        long start = t.start == Model.NO_DATE ? Model.NO_DATE : t.start + days, due = t.hasDue() ? t.due + days : t.due;
        Repo.Change ch = repo.setDates(id, start, due);
        a.snack(a.getString(R.string.moved_to, t.title, start != Model.NO_DATE && due != Model.NO_DATE && start != due
                ? Ui.day(a, start) + " – " + Ui.day(a, due) : Ui.day(a, due != Model.NO_DATE ? due : start)),
                a.getString(R.string.undo), () -> repo.undo(ch));
    }

    @Override
    public void accessible(View v, Model.Task t) {
        PlanViews.reschedule(a, v, t);
    }
}
