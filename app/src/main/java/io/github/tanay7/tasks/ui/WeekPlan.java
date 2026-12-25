package io.github.tanay7.tasks.ui;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.data.TaskQuery;
import io.github.tanay7.tasks.system.PhoneCalendar;

/** A week: the days under each other on a phone, side by side on a wide screen. Drag tasks between them. */
final class WeekPlan implements CalendarPage.Mode {

    private final CalendarPage page;
    private final MainActivity a;
    private final Repo repo;
    private View outer;
    private LinearLayout root, strip, days;
    private TextView title;
    private ScrollView scroll;
    private final View[] sections = new View[7];
    private long scrolledTo = Long.MIN_VALUE;

    WeekPlan(CalendarPage page) {
        this.page = page;
        this.a = page.a;
        this.repo = page.repo;
    }

    private boolean columns() {
        return Ui.widthDp(a) >= 900;
    }

    @Override
    public View view() {
        if (root != null) return outer;
        root = Kit.column(a);
        LinearLayout head = page.head(R.string.previous_week, R.string.next_week, d -> page.go(page.day() + 7L * d));
        title = (TextView) head.getChildAt(1);
        Kit.clickable(title, v -> Pickers.date(a, page.day(), false, page::go));
        root.addView(head);
        root.setPadding(Ui.dp(a, 16), 0, Ui.dp(a, 16), 0);
        if (columns()) {
            days = Kit.row(a);
            days.setGravity(Gravity.TOP);
            root.addView(days, new LinearLayout.LayoutParams(Kit.MATCH, 0, 1));
            return outer = root;
        }
        strip = Kit.row(a);
        root.addView(strip, Kit.margins(Kit.MATCH, Kit.WRAP, a, 0, 0, 0, 6));
        scroll = new ScrollView(a);
        scroll.setClipToPadding(false);
        days = Kit.column(a);
        days.setPadding(0, 0, 0, Ui.dp(a, 100));
        scroll.addView(days, new FrameLayout.LayoutParams(Kit.MATCH, Kit.WRAP));
        root.addView(scroll, new LinearLayout.LayoutParams(Kit.MATCH, 0, 1));
        return outer = page.middle(root, 792);
    }

    @Override
    public ScrollView scroller() {
        return scroll;
    }

    private static String range(LocalDate from) {
        LocalDate to = from.plusDays(6);
        DateTimeFormatter day = DateTimeFormatter.ofPattern("d", Locale.getDefault()), full = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault());
        return (from.getMonth() == to.getMonth() ? from.format(day) : from.format(full)) + " – "
                + to.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()));
    }

    @Override
    public void refresh() {
        LocalDate first = LocalDate.ofEpochDay(page.day()).with(TemporalAdjusters.previousOrSame(Ui.weekStart(a)));
        long from = first.toEpochDay(), today = Ui.today().toEpochDay();
        title.setText(range(first));
        List<List<Model.Task>> byDay = new ArrayList<>();
        for (int i = 0; i < 7; i++) byDay.add(new ArrayList<>());
        List<Model.Task> late = new ArrayList<>(), someday = new ArrayList<>();
        for (Model.Task t : repo.tasks()) {
            boolean closed = Model.isClosed(repo.kind(t.statusId));
            if (t.hasDue() && t.due >= from && t.due < from + 7) byDay.get((int) (t.due - from)).add(t);
            else if (closed) continue;
            else if (!t.hasDue()) someday.add(t);
            else if (t.due < from && today >= from && today < from + 7) late.add(t);
        }
        java.util.Comparator<Model.Task> order = TaskQuery.comparator(TaskQuery.SORT_SMART, null, repo.kinds());
        late.sort(order);
        someday.sort(order);
        List<PhoneCalendar.Event> events = page.events(from, from + 6);
        days.removeAllViews();
        if (strip != null) strip.removeAllViews();
        if (!late.isEmpty() && !columns()) days.addView(other(a.getString(R.string.overdue_n, late.size()), late, R.color.danger, null), gap());
        for (int i = 0; i < 7; i++) {
            List<Model.Task> l = byDay.get(i);
            // by time, then what matters more
            l.sort((x, y) -> {
                boolean cx = Model.isClosed(repo.kind(x.statusId)), cy = Model.isClosed(repo.kind(y.statusId));
                if (cx != cy) return cx ? 1 : -1;
                int tx = x.dueTime < 0 ? 24 * 60 : x.dueTime, ty = y.dueTime < 0 ? 24 * 60 : y.dueTime;
                return tx != ty ? Integer.compare(tx, ty) : order.compare(x, y);
            });
            long day = from + i;
            List<PhoneCalendar.Event> on = new ArrayList<>();
            for (PhoneCalendar.Event e : events) if (e.on(day)) on.add(e);
            sections[i] = columns() ? column(day, l, on) : section(day, l, on);
            if (columns()) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Kit.MATCH, 1);
                lp.setMargins(Ui.dp(a, 2), 0, Ui.dp(a, 2), Ui.dp(a, 8));
                days.addView(sections[i], lp);
            } else {
                days.addView(sections[i], gap());
                strip.addView(stripDay(i, day, l), Kit.weight(1));
            }
        }
        if (columns()) {
            late.addAll(someday);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Kit.MATCH, 1);
            lp.setMargins(Ui.dp(a, 2), 0, Ui.dp(a, 2), Ui.dp(a, 8));
            days.addView(tall(a.getString(R.string.to_plan), null, late, new ArrayList<>(), Model.NO_DATE, false), lp);
        } else {
            days.addView(other(a.getString(R.string.no_date), someday, R.color.text, id -> drop(id, Model.NO_DATE)), gap());
        }
        // this week opens on today
        if (scroll != null && scrolledTo != from) {
            scrolledTo = from;
            int at = today > from && today < from + 7 && late.isEmpty() ? (int) (today - from) : -1;
            scroll.post(() -> scroll.scrollTo(0, at < 0 ? 0 : sections[at].getTop()));
        }
    }

    private LinearLayout.LayoutParams gap() {
        return Kit.margins(Kit.MATCH, Kit.WRAP, a, 0, 0, 0, 8);
    }

    private void drop(long id, long day) {
        Model.Task t = repo.task(id);
        if (t == null || t.due == day) return;
        Repo.Change ch = repo.setDue(java.util.Collections.singletonList(id), day);
        a.snack(day == Model.NO_DATE ? a.getString(R.string.date_removed, t.title) : a.getString(R.string.moved_to, t.title, Ui.day(a, day)),
                a.getString(R.string.undo), () -> repo.undo(ch));
    }

    private void add(long day) {
        page.select(day);
        QuickAdd.show(a, repo, page.quickAddDefaults());
    }

    /** The day in the row on top: tap to go there, or drop a task from anywhere in the week. */
    private View stripDay(int i, long day, List<Model.Task> tasks) {
        LinearLayout cell = Kit.column(a);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 4));
        cell.setMinimumHeight(Ui.dp(a, 52));
        boolean today = day == Ui.today().toEpochDay();
        LocalDate d = LocalDate.ofEpochDay(day);
        TextView n = Kit.text(a, Ui.weekdayShort(d.getDayOfWeek()), 11, today ? R.color.primary : R.color.text3);
        n.setGravity(Gravity.CENTER);
        cell.addView(n);
        TextView num = Kit.bold(a, String.valueOf(d.getDayOfMonth()), 15, today ? R.color.primary : R.color.text);
        num.setGravity(Gravity.CENTER);
        cell.addView(num);
        int open = 0;
        for (Model.Task t : tasks) if (!Model.isClosed(repo.kind(t.statusId))) open++;
        View dot = Kit.dot(a, open == 0 ? 0 : a.getColor(R.color.primary), 5);
        cell.addView(dot);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.dp(a, 12));
        bg.setColor(a.getColor(today ? R.color.primary_container : R.color.surface));
        cell.setBackground(bg);
        TaskRow.TypedRipple.apply(cell);
        cell.setContentDescription(Ui.longDay(day) + ", " + a.getResources().getQuantityString(R.plurals.n_tasks, tasks.size(), tasks.size()));
        cell.setOnClickListener(v -> {
            page.select(day);
            scroll.smoothScrollTo(0, sections[i].getTop());
        });
        Dragging.target(cell, null, id -> drop(id, day));
        LinearLayout box = Kit.column(a);
        box.setPadding(Ui.dp(a, 2), 0, Ui.dp(a, 2), 0);
        box.addView(cell, Kit.lp(Kit.MATCH, Kit.WRAP));
        return box;
    }

    private void fill(LinearLayout card, List<Model.Task> tasks, List<PhoneCalendar.Event> events, long day, boolean tick) {
        for (PhoneCalendar.Event e : events) card.addView(PlanViews.event(a, e, day), item());
        int n = 0;
        for (Model.Task t : tasks) {
            if (n++ == 60) {
                card.addView(Kit.text(a, "+" + (tasks.size() - 60), 13, R.color.text3));
                break;
            }
            card.addView(PlanViews.task(a, repo, t, tick), item());
        }
    }

    private LinearLayout.LayoutParams item() {
        return Kit.margins(Kit.MATCH, Kit.WRAP, a, 0, 0, 0, 6);
    }

    private LinearLayout card(boolean today) {
        LinearLayout card = Kit.column(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.dp(a, 16));
        bg.setColor(a.getColor(R.color.surface));
        if (today) bg.setStroke(Ui.dp(a, 1.5f), a.getColor(R.color.primary));
        card.setBackground(bg);
        card.setPadding(Ui.dp(a, 10), Ui.dp(a, 2), Ui.dp(a, 10), Ui.dp(a, 4));
        return card;
    }

    private View section(long day, List<Model.Task> tasks, List<PhoneCalendar.Event> events) {
        boolean today = day == Ui.today().toEpochDay();
        LinearLayout card = card(today);
        LinearLayout head = Kit.row(a);
        head.setMinimumHeight(Ui.dp(a, 44));
        LocalDate d = LocalDate.ofEpochDay(day);
        String name = d.format(DateTimeFormatter.ofPattern("EEEE d", Locale.getDefault()));
        TextView t = Kit.single(Kit.bold(a, today ? a.getString(R.string.today) + " · " + name : name, 15, today ? R.color.primary : R.color.text));
        t.setPadding(Ui.dp(a, 4), 0, 0, 0);
        head.addView(t, Kit.weight(1));
        int planned = 0;
        for (Model.Task x : tasks) if (!Model.isClosed(repo.kind(x.statusId))) planned += x.estimate;
        if (planned > 0) head.addView(Kit.text(a, Ui.duration(a, planned * 60L), 12, R.color.text3));
        head.addView(Kit.iconButton(a, R.drawable.ic_add, R.string.add_task, v -> add(day)));
        head.setOnClickListener(v -> page.open(CalendarPage.DAY, day));
        head.setContentDescription(Ui.longDay(day) + ", " + a.getResources().getQuantityString(R.plurals.n_tasks, tasks.size(), tasks.size()));
        card.addView(head);
        fill(card, tasks, events, day, true);
        Dragging.target(card, scroll, id -> drop(id, day));
        return card;
    }

    private View other(String name, List<Model.Task> tasks, int color, Dragging.Drop drop) {
        LinearLayout card = card(false);
        TextView t = Kit.bold(a, name, 15, color);
        t.setPadding(Ui.dp(a, 4), Ui.dp(a, 10), 0, Ui.dp(a, 10));
        card.addView(t);
        if (tasks.isEmpty()) {
            TextView none = Kit.text(a, a.getString(R.string.drop_no_date), 13, R.color.text3);
            none.setPadding(Ui.dp(a, 4), 0, 0, Ui.dp(a, 12));
            card.addView(none);
        }
        fill(card, tasks, new ArrayList<>(), Model.NO_DATE, true);
        if (drop != null) Dragging.target(card, scroll, drop);
        return card;
    }

    private View column(long day, List<Model.Task> tasks, List<PhoneCalendar.Event> events) {
        LocalDate d = LocalDate.ofEpochDay(day);
        return tall(Ui.weekdayShort(d.getDayOfWeek()), String.valueOf(d.getDayOfMonth()), tasks, events, day, day == Ui.today().toEpochDay());
    }

    /** One of the columns side by side. */
    private View tall(String name, String number, List<Model.Task> tasks, List<PhoneCalendar.Event> events, long day, boolean today) {
        LinearLayout col = card(today);
        col.setPadding(Ui.dp(a, 6), Ui.dp(a, 6), Ui.dp(a, 6), 0);
        LinearLayout head = Kit.column(a);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        head.setMinimumHeight(Ui.dp(a, 56));
        TextView n = Kit.single(Kit.text(a, name, 13, today ? R.color.primary : R.color.text2));
        n.setGravity(Gravity.CENTER);
        head.addView(n);
        if (number != null) {
            TextView num = Kit.bold(a, number, 20, today ? R.color.primary : R.color.text);
            num.setGravity(Gravity.CENTER);
            head.addView(num);
            head.setContentDescription(Ui.longDay(day));
            Kit.clickable(head, v -> page.open(CalendarPage.DAY, day));
        }
        col.addView(head, Kit.lp(Kit.MATCH, Kit.WRAP));
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout list = Kit.column(a);
        fill(list, tasks, events, day, false);
        if (number != null) {
            android.widget.ImageButton add = Kit.iconButton(a, R.drawable.ic_add, R.string.add_task, v -> add(day));
            LinearLayout.LayoutParams lp = Kit.lp(Ui.dp(a, 44), Ui.dp(a, 44));
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            list.addView(add, lp);
        }
        sv.addView(list);
        col.addView(sv, new LinearLayout.LayoutParams(Kit.MATCH, 0, 1));
        Dragging.target(col, sv, id -> drop(id, day));
        return col;
    }
}
