package io.github.tanay7.tasks.ui;

import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.system.PhoneCalendar;

/** One day by the hour: tasks with a time as blocks, those without one above, to drag into the day. */
final class DayPlan implements CalendarPage.Mode {

    private final CalendarPage page;
    private final MainActivity a;
    private final Repo repo;
    private View outer;
    private LinearLayout root, tray, trayBox;
    private TextView title, hint;
    private ScrollView scroll;
    private HoursView hours;
    /** The day scrolled to its hours. */
    private long placed = Long.MIN_VALUE;

    DayPlan(CalendarPage page) {
        this.page = page;
        this.a = page.a;
        this.repo = page.repo;
    }

    @Override
    public View view() {
        if (root != null) return outer;
        root = Kit.column(a);
        LinearLayout head = page.head(R.string.previous_day, R.string.next_day, d -> page.go(page.day() + d));
        title = (TextView) head.getChildAt(1);
        Kit.clickable(title, v -> Pickers.date(a, page.day(), false, page::go));
        root.addView(head);
        trayBox = Kit.column(a);
        trayBox.setBackgroundResource(R.drawable.bg_card);
        trayBox.setPadding(Ui.dp(a, 10), Ui.dp(a, 6), Ui.dp(a, 10), Ui.dp(a, 8));
        hint = Kit.text(a, "", 12, R.color.text2);
        trayBox.addView(hint);
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        tray = Kit.row(a);
        hs.addView(tray);
        trayBox.addView(hs);
        Dragging.target(trayBox, null, id -> drop(id, Model.NO_TIME));
        root.addView(trayBox, Kit.margins(Kit.MATCH, Kit.WRAP, a, 0, 0, 0, 6));
        scroll = new ScrollView(a);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, 0, 0, Ui.dp(a, 80));
        hours = new HoursView(a, scroll, m -> {
            QuickAdd.Defaults d = page.quickAddDefaults();
            d.time = m;
            QuickAdd.show(a, repo, d);
        }, this::drop);
        hours.setContentDescription(a.getString(R.string.hours_desc));
        scroll.addView(hours, new FrameLayout.LayoutParams(Kit.MATCH, Kit.WRAP));
        root.addView(scroll, new LinearLayout.LayoutParams(Kit.MATCH, 0, 1));
        root.setPadding(Ui.dp(a, 16), 0, Ui.dp(a, 16), 0);
        return outer = page.middle(root, 932);
    }

    @Override
    public ScrollView scroller() {
        return scroll;
    }

    private void drop(long id, int minute) {
        Model.Task t = repo.task(id);
        long day = page.day();
        if (t == null || t.due == day && t.dueTime == minute) return;
        Repo.Change ch = repo.setTime(id, day, minute);
        a.snack(a.getString(R.string.moved_to, t.title, minute < 0 ? Ui.day(a, day) : Ui.day(a, day) + ", " + Ui.time(a, minute)),
                a.getString(R.string.undo), () -> repo.undo(ch));
    }

    @Override
    public void refresh() {
        long day = page.day(), today = Ui.today().toEpochDay();
        title.setText(Ui.widthDp(a) >= 600 ? Ui.longDay(day) : Ui.day(a, day));
        List<Object[]> blocks = new ArrayList<>();
        tray.removeAllViews();
        int late = 0;
        List<Model.Task> untimed = new ArrayList<>();
        for (Model.Task t : repo.tasks()) {
            boolean closed = Model.isClosed(repo.kind(t.statusId));
            if (t.due == day && t.dueTime >= 0) {
                blocks.add(new Object[]{t.dueTime, t.dueTime + (t.estimate > 0 ? t.estimate : 30), t});
            } else if (closed || !t.hasDue()) {
                continue;
            } else if (t.due == day) untimed.add(t);
            else if (day == today && t.due < day) {
                untimed.add(t);
                late++;
            }
        }
        untimed.sort(io.github.tanay7.tasks.data.TaskQuery.comparator(io.github.tanay7.tasks.data.TaskQuery.SORT_SMART, null, repo.kinds()));
        for (PhoneCalendar.Event e : page.events(day, day)) {
            if (!e.on(day)) continue;
            if (e.allDay || e.start(day) == 0 && e.end(day) == 24 * 60) {
                tray.addView(PlanViews.event(a, e, day), chip());
            } else blocks.add(new Object[]{e.start(day), e.end(day), e});
        }
        int shown = 0;
        for (Model.Task t : untimed) {
            if (shown++ == 50) break;
            tray.addView(PlanViews.task(a, repo, t, true), chip());
        }
        hint.setText(untimed.isEmpty() ? a.getString(R.string.tap_an_hour)
                : late > 0 ? a.getString(R.string.drag_into_day_late, untimed.size() - late, late) : a.getString(R.string.drag_into_day));
        hint.setPadding(0, 0, 0, tray.getChildCount() == 0 ? 0 : Ui.dp(a, 6));

        Collections.sort(blocks, (x, y) -> Integer.compare((Integer) x[0], (Integer) y[0]));
        List<View> views = new ArrayList<>();
        List<int[]> times = new ArrayList<>();
        int first = -1;
        for (Object[] b : blocks) {
            int from = (Integer) b[0], to = (Integer) b[1];
            if (first < 0) first = from;
            times.add(new int[]{from, to});
            views.add(b[2] instanceof Model.Task ? block((Model.Task) b[2], to - from) : block((PhoneCalendar.Event) b[2], day));
        }
        int now = day == today ? LocalTime.now().getHour() * 60 + LocalTime.now().getMinute() : -1;
        hours.set(views, times, now);
        if (placed != day) {
            placed = day;
            int at = Math.max(0, now >= 0 ? now - 60 : first >= 0 ? Math.min(first, 9 * 60) - 30 : 8 * 60);
            scroll.post(() -> scroll.scrollTo(0, hours.y(at)));
        }
    }

    private LinearLayout.LayoutParams chip() {
        LinearLayout.LayoutParams lp = Kit.lp(Ui.dp(a, 190), Kit.MATCH);
        lp.setMarginEnd(Ui.dp(a, 8));
        return lp;
    }

    private View block(Model.Task t, int minutes) {
        boolean closed = Model.isClosed(repo.kind(t.statusId));
        int color = PlanViews.color(a, repo, t);
        GradientDrawable bg = PlanViews.box(a, color, 8);
        bg.setStroke(Math.max(1, Ui.dp(a, 1)), Ui.alpha(color, 0x99));
        LinearLayout box = words(t.title, Ui.time(a, t.dueTime) + (t.estimate > 0 ? " · " + Ui.duration(a, t.estimate * 60L) : ""),
                minutes, closed);
        box.setBackground(bg);
        TaskRow.TypedRipple.apply(box);
        box.setOnClickListener(v -> a.open(t));
        if (!closed) Dragging.source(box, t.id, true);
        PlanViews.reschedule(a, box, t);
        return box;
    }

    private View block(PhoneCalendar.Event e, long day) {
        String name = PlanViews.title(a, e);
        LinearLayout box = words(name, PlanViews.when(a, e, day), e.end(day) - e.start(day), false);
        box.setBackground(PlanViews.outline(a, e.color, 8));
        TaskRow.TypedRipple.apply(box);
        box.setContentDescription(a.getString(R.string.phone_event_desc, name, PlanViews.when(a, e, day)));
        box.setOnClickListener(v -> PlanViews.open(a, e));
        return box;
    }

    /** The time beside the title in a low block, under it in a high one. */
    private LinearLayout words(String name, String time, int minutes, boolean closed) {
        boolean low = minutes < 45;
        LinearLayout box = low ? Kit.row(a) : Kit.column(a);
        box.setGravity(low ? Gravity.CENTER_VERTICAL : Gravity.TOP);
        box.setPadding(Ui.dp(a, 8), Ui.dp(a, low ? 0 : 4), Ui.dp(a, 6), 0);
        TextView n = Kit.lines(Kit.bold(a, name, 13, closed ? R.color.text3 : R.color.text), low ? 1 : Math.max(1, minutes / 30));
        if (closed) n.setPaintFlags(n.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        if (low) box.addView(n, Kit.weight(1));
        else box.addView(n);
        TextView t = Kit.single(Kit.text(a, time, 11, R.color.text2));
        if (low) t.setPadding(Ui.dp(a, 6), 0, 0, 0);
        box.addView(t);
        box.setContentDescription(name + ", " + time);
        return box;
    }
}
