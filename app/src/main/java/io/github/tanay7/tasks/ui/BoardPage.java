package io.github.tanay7.tasks.ui;

import android.content.ClipData;
import android.content.ClipDescription;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.data.TaskQuery;

/**
 * A board with a column per status. Long-press a card and drag it to another column to change its
 * status; the ⋯ button on each card does the same without dragging.
 */
final class BoardPage extends Page {

    private static final String DRAG_LABEL = "task";
    private static final int DONE_LIMIT = 30;

    private HorizontalScrollView hs;
    private LinearLayout columns;
    private LinearLayout filters;
    private long project = -1;

    BoardPage(MainActivity a) {
        super(a);
    }

    @Override
    String title() {
        return c.getString(R.string.tab_board);
    }

    @Override
    View create() {
        LinearLayout col = Kit.column(c);
        HorizontalScrollView fs = new HorizontalScrollView(c);
        fs.setHorizontalScrollBarEnabled(false);
        filters = Kit.row(c);
        filters.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), Ui.dp(c, 8));
        fs.addView(filters);
        col.addView(fs);
        hs = new HorizontalScrollView(c);
        hs.setFillViewport(true);
        hs.setHorizontalScrollBarEnabled(true);
        columns = Kit.row(c);
        columns.setGravity(Gravity.TOP);
        columns.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 12), 0);
        hs.addView(columns, new FrameLayout.LayoutParams(Kit.WRAP, Kit.MATCH));
        col.addView(hs, new LinearLayout.LayoutParams(Kit.MATCH, 0, 1));
        return col;
    }

    @Override
    void scrollToTop() {
        hs.smoothScrollTo(0, 0);
    }

    @Override
    QuickAdd.Defaults quickAddDefaults() {
        QuickAdd.Defaults d = new QuickAdd.Defaults();
        if (project > 0) d.project = project;
        return d;
    }

    @Override
    void appbarActions(LinearLayout bar) {
        a.addBarAction(R.drawable.ic_edit, R.string.manage_statuses, () ->
                c.startActivity(new android.content.Intent(c, ManageActivity.class).putExtra(ManageActivity.EXTRA_MODE, ManageActivity.STATUSES)));
    }

    @Override
    void refresh() {
        view();
        fillFilters();
        columns.removeAllViews();
        if (a.prefs.boardMatrix()) {
            matrix();
            return;
        }
        List<Model.Status> statuses = new ArrayList<>();
        for (Model.Status s : repo.statuses()) {
            if (s.kind == Model.KIND_CANCELLED && !a.prefs.showCancelledOnBoard()) continue;
            statuses.add(s);
        }
        Map<Long, List<Model.Task>> by = new HashMap<>();
        for (Model.Status s : statuses) by.put(s.id, new ArrayList<>());
        for (Model.Task t : repo.tasks()) {
            if (project != -1 && t.projectId != project) continue;
            List<Model.Task> l = by.get(t.statusId);
            if (l != null) l.add(t);
        }
        Map<Long, Integer> kinds = repo.kinds();
        int width = Ui.widthDp(c) - (a.pageBottomInset > 0 || Ui.widthDp(c) >= 600 ? 88 : 0) - 24;
        int n = Math.max(1, statuses.size());
        int colDp;
        if (Ui.widthDp(c) < 600) colDp = Math.min(320, (int) (Ui.widthDp(c) * 0.82f));
        else colDp = Math.max(260, Math.min(360, (width - 12 * n) / n));
        for (Model.Status s : statuses) {
            List<Model.Task> list = by.get(s.id);
            if (s.kind == Model.KIND_DONE) {
                Collections.sort(list, (x, y) -> Long.compare(y.completed, x.completed));
            } else {
                Collections.sort(list, TaskQuery.comparator(TaskQuery.SORT_SMART, null, kinds));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(c, colDp), Kit.MATCH);
            lp.setMarginEnd(Ui.dp(c, 12));
            columns.addView(column(s, list), lp);
        }
    }

    // ---------------------------------------------------------------- priority matrix

    /** Open tasks in four boxes: urgent (due by tomorrow or late) and important (high or urgent priority). */
    static int quadrant(Model.Task t, long today) {
        boolean important = t.priority >= Model.P_HIGH;
        boolean urgent = t.hasDue() && t.due <= today + 1;
        return important ? (urgent ? 0 : 1) : (urgent ? 2 : 3);
    }

    private void matrix() {
        List<List<Model.Task>> boxes = new ArrayList<>();
        for (int i = 0; i < 4; i++) boxes.add(new ArrayList<>());
        Map<Long, Integer> kinds = repo.kinds();
        long today = java.time.LocalDate.now().toEpochDay();
        for (Model.Task t : repo.tasks()) {
            if (project != -1 && t.projectId != project) continue;
            Integer k = kinds.get(t.statusId);
            if (k != null && Model.isClosed(k)) continue;
            boxes.get(quadrant(t, today)).add(t);
        }
        int[] titles = {R.string.matrix_do, R.string.matrix_plan, R.string.matrix_soon, R.string.matrix_later};
        int[] subs = {R.string.matrix_do_sub, R.string.matrix_plan_sub, R.string.matrix_soon_sub, R.string.matrix_later_sub};
        int[] colors = {R.color.danger, R.color.primary, R.color.warning, R.color.text3};
        int width = Ui.widthDp(c) - (a.pageBottomInset > 0 || Ui.widthDp(c) >= 600 ? 88 : 0) - 24;
        int colDp = Ui.widthDp(c) < 600 ? Math.min(320, (int) (Ui.widthDp(c) * 0.82f)) : Math.max(260, Math.min(360, (width - 48) / 4));
        for (int i = 0; i < 4; i++) {
            List<Model.Task> list = boxes.get(i);
            Collections.sort(list, TaskQuery.comparator(TaskQuery.SORT_SMART, null, kinds));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(c, colDp), Kit.MATCH);
            lp.setMarginEnd(Ui.dp(c, 12));
            columns.addView(box(c.getString(titles[i]), c.getString(subs[i]), c.getColor(colors[i]), list), lp);
        }
    }

    private View box(String title, String sub, int color, List<Model.Task> tasks) {
        LinearLayout col = Kit.column(c);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.dp(c, 18));
        bg.setColor(c.getColor(R.color.surface2));
        col.setBackground(bg);
        col.setPadding(Ui.dp(c, 8), Ui.dp(c, 10), Ui.dp(c, 8), 0);
        LinearLayout head = Kit.row(c);
        head.setPadding(Ui.dp(c, 6), 0, Ui.dp(c, 6), Ui.dp(c, 2));
        head.addView(Kit.dot(c, color, 10));
        head.addView(Kit.hspace(c, 8));
        TextView name = Kit.single(Kit.bold(c, title, 15, R.color.text));
        name.setAccessibilityHeading(true);
        head.addView(name, Kit.weight(1));
        head.addView(Kit.pill(c, String.valueOf(tasks.size()), color));
        col.addView(head);
        TextView hint = Kit.text(c, sub, 12, R.color.text3);
        hint.setPadding(Ui.dp(c, 24), 0, Ui.dp(c, 6), Ui.dp(c, 8));
        col.addView(hint);
        ScrollView sv = new ScrollView(c);
        sv.setClipToPadding(false);
        sv.setFillViewport(true);
        LinearLayout cards = Kit.column(c);
        cards.setPadding(0, 0, 0, Ui.dp(c, 100) + a.pageBottomInset);
        for (Model.Task t : tasks) {
            Model.Status s = repo.status(t.statusId);
            if (s == null) continue;
            LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
            lp.bottomMargin = Ui.dp(c, 8);
            cards.addView(card(t, s), lp);
        }
        if (tasks.isEmpty()) {
            TextView empty = Kit.text(c, c.getString(R.string.matrix_empty), 13, R.color.text3);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(Ui.dp(c, 8), Ui.dp(c, 24), Ui.dp(c, 8), Ui.dp(c, 24));
            cards.addView(empty, Kit.lp(Kit.MATCH, Kit.WRAP));
        }
        sv.addView(cards);
        col.addView(sv, new LinearLayout.LayoutParams(Kit.MATCH, 0, 1));
        col.setContentDescription(c.getString(R.string.board_column_desc, title, tasks.size()));
        return col;
    }

    private void fillFilters() {
        filters.removeAllViews();
        addFilter(c.getString(R.string.priority_matrix), a.prefs.boardMatrix(), 0, () -> a.prefs.boardMatrix(!a.prefs.boardMatrix()));
        addFilter(c.getString(R.string.all_projects), project == -1, 0, () -> project = -1);
        for (Model.Project p : repo.activeProjects()) {
            addFilter((p.emoji + " " + p.name).trim(), project == p.id, p.color, () -> project = p.id);
        }
        addFilter(c.getString(R.string.no_project), project == 0, 0, () -> project = 0);
    }

    private void addFilter(String label, boolean on, int color, Runnable r) {
        TextView chip = color != 0 ? Kit.colorChip(c, label, color, on, v -> {
            r.run();
            refresh();
        }) : Kit.chip(c, label, on, v -> {
            r.run();
            refresh();
        });
        LinearLayout.LayoutParams lp = Kit.lp(Kit.WRAP, Kit.WRAP);
        lp.setMarginEnd(Ui.dp(c, 8));
        filters.addView(chip, lp);
    }

    private View column(Model.Status s, List<Model.Task> tasks) {
        LinearLayout col = Kit.column(c);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.dp(c, 18));
        bg.setColor(c.getColor(R.color.surface2));
        col.setBackground(bg);
        col.setPadding(Ui.dp(c, 8), Ui.dp(c, 10), Ui.dp(c, 8), 0);
        LinearLayout.LayoutParams outer = new LinearLayout.LayoutParams(Kit.MATCH, Kit.MATCH);
        col.setLayoutParams(outer);

        LinearLayout head = Kit.row(c);
        head.setPadding(Ui.dp(c, 6), 0, Ui.dp(c, 2), Ui.dp(c, 8));
        head.addView(Kit.dot(c, Appearance.ink(s.color), 10));
        head.addView(Kit.hspace(c, 8));
        TextView name = Kit.single(Kit.bold(c, s.name, 15, R.color.text));
        name.setAccessibilityHeading(true);
        head.addView(name, Kit.weight(1));
        head.addView(Kit.pill(c, String.valueOf(tasks.size()), s.color));
        ImageButton add = Kit.iconButton(c, R.drawable.ic_add, R.string.add_task, v -> {
            QuickAdd.Defaults d = quickAddDefaults();
            d.status = s.id;
            QuickAdd.show(a, repo, d);
        });
        add.setLayoutParams(Kit.lp(Ui.dp(c, 40), Ui.dp(c, 40)));
        head.addView(add);
        col.addView(head);

        ScrollView sv = new ScrollView(c);
        sv.setClipToPadding(false);
        sv.setFillViewport(true);
        LinearLayout cards = Kit.column(c);
        cards.setPadding(0, 0, 0, Ui.dp(c, 100) + a.pageBottomInset);
        int shown = 0;
        for (Model.Task t : tasks) {
            if (s.kind == Model.KIND_DONE && shown >= DONE_LIMIT) break;
            LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
            lp.bottomMargin = Ui.dp(c, 8);
            cards.addView(card(t, s), lp);
            shown++;
        }
        if (tasks.size() > shown) {
            TextView more = Kit.text(c, c.getString(R.string.n_more, tasks.size() - shown), 13, R.color.text3);
            more.setGravity(Gravity.CENTER);
            more.setPadding(0, Ui.dp(c, 6), 0, Ui.dp(c, 6));
            cards.addView(more);
        }
        if (tasks.isEmpty()) {
            TextView empty = Kit.text(c, c.getString(R.string.board_drop_here), 13, R.color.text3);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(Ui.dp(c, 8), Ui.dp(c, 24), Ui.dp(c, 8), Ui.dp(c, 24));
            cards.addView(empty, Kit.lp(Kit.MATCH, Kit.WRAP));
        }
        sv.addView(cards);
        col.addView(sv, new LinearLayout.LayoutParams(Kit.MATCH, 0, 1));

        // dropping a dragged card here moves it to this status
        col.setOnDragListener((v, e) -> {
            switch (e.getAction()) {
                case DragEvent.ACTION_DRAG_STARTED:
                    return e.getClipDescription() != null && DRAG_LABEL.contentEquals(e.getClipDescription().getLabel());
                case DragEvent.ACTION_DRAG_ENTERED:
                    bg.setStroke(Ui.dp(c, 2), c.getColor(R.color.primary));
                    return true;
                case DragEvent.ACTION_DRAG_EXITED:
                case DragEvent.ACTION_DRAG_ENDED:
                    bg.setStroke(0, 0);
                    return true;
                case DragEvent.ACTION_DROP: {
                    bg.setStroke(0, 0);
                    try {
                        long id = Long.parseLong(e.getClipData().getItemAt(0).getText().toString());
                        move(id, s);
                    } catch (RuntimeException ignored) {
                        return false;
                    }
                    return true;
                }
                default:
                    return true;
            }
        });
        col.setContentDescription(c.getString(R.string.board_column_desc, s.name, tasks.size()));
        return col;
    }

    private void move(long id, Model.Status to) {
        Model.Task t = repo.task(id);
        if (t == null || t.statusId == to.id) return;
        Repo.Change ch = repo.setStatus(Collections.singletonList(id), to.id);
        String msg = ch.nextDue != null ? c.getString(R.string.done_next, Ui.day(c, ch.nextDue.toEpochDay()))
                : c.getString(R.string.moved_to, t.title, to.name);
        a.snack(msg, c.getString(R.string.undo), () -> repo.undo(ch));
    }

    private View card(Model.Task t, Model.Status s) {
        LinearLayout card = Kit.column(c);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 4), Ui.dp(c, 10));
        card.setElevation(Ui.dp(c, 1));
        boolean closed = Model.isClosed(s.kind);
        LinearLayout top = Kit.row(c);
        top.setGravity(Gravity.TOP);
        if (t.priority > 0) {
            View bar = new View(c);
            GradientDrawable d = new GradientDrawable();
            d.setCornerRadius(Ui.dp(c, 2));
            d.setColor(Ui.priorityColor(c, t.priority));
            bar.setBackground(d);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(Ui.dp(c, 4), Ui.dp(c, 18));
            bl.setMargins(0, Ui.dp(c, 2), Ui.dp(c, 8), 0);
            top.addView(bar, bl);
        }
        TextView title = Kit.lines(Kit.text(c, t.title, 15, closed ? R.color.text3 : R.color.text), 4);
        if (closed) title.setPaintFlags(title.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        top.addView(title, Kit.weight(1));
        ImageButton more = Kit.iconButton(c, R.drawable.ic_more, R.string.move_to_status, v -> Pickers.status(c, repo, t.statusId,
                id -> move(t.id, repo.status(id))));
        more.setLayoutParams(Kit.lp(Ui.dp(c, 36), Ui.dp(c, 36)));
        top.addView(more);
        card.addView(top);

        FlowLayout meta = Kit.flow(c);
        meta.setPadding(0, Ui.dp(c, 6), Ui.dp(c, 8), 0);
        long today = Ui.today().toEpochDay();
        if (t.hasDue()) {
            int color = closed ? c.getColor(R.color.text3) : t.due < today ? c.getColor(R.color.danger)
                    : t.due == today ? c.getColor(R.color.primary) : c.getColor(R.color.text2);
            meta.addView(Kit.meta(c, R.drawable.ic_calendar, Ui.due(c, t), color));
        }
        Model.Project p = repo.project(t.projectId);
        if (p != null && project == -1) meta.addView(Kit.meta(c, 0, (p.emoji + " " + p.name).trim(), Appearance.ink(p.color)));
        if (t.repeats()) meta.addView(Kit.meta(c, R.drawable.ic_repeat, "", c.getColor(R.color.text3)));
        if (t.timerStart > 0) meta.addView(Kit.meta(c, R.drawable.ic_timer, c.getString(R.string.timer_running), c.getColor(R.color.primary)));
        for (Long tagId : t.tagIds) {
            Model.Tag tag = repo.tag(tagId);
            if (tag != null) meta.addView(Kit.meta(c, 0, "#" + tag.name, Appearance.ink(tag.color)));
        }
        if (meta.getChildCount() > 0) card.addView(meta);
        if (t.subTotal > 0) {
            LinearLayout sub = Kit.row(c);
            sub.setPadding(0, Ui.dp(c, 8), Ui.dp(c, 8), 0);
            sub.addView(ProgressView.of(c, t.subDone / (float) t.subTotal, c.getColor(R.color.success), 5), Kit.weight(1));
            TextView n = Kit.text(c, t.subDone + "/" + t.subTotal, 12, R.color.text3);
            n.setPadding(Ui.dp(c, 8), 0, 0, 0);
            sub.addView(n);
            card.addView(sub);
        }
        Kit.tappableCard(card, v -> a.open(t));
        card.setOnLongClickListener(v -> {
            Ui.tick(v);
            ClipData data = new ClipData(new ClipDescription(DRAG_LABEL, new String[]{ClipDescription.MIMETYPE_TEXT_PLAIN}),
                    new ClipData.Item(String.valueOf(t.id)));
            v.startDragAndDrop(data, new View.DragShadowBuilder(v), null, 0);
            return true;
        });
        card.setContentDescription(t.title + ", " + s.name + (t.hasDue() ? ", " + Ui.due(c, t) : ""));
        return card;
    }
}
