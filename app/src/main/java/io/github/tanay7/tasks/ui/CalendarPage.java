package io.github.tanay7.tasks.ui;

import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.TaskQuery;
import io.github.tanay7.tasks.system.PhoneCalendar;

/**
 * Four ways to see the due dates: a month with the chosen day's tasks (beside it on wide screens), a week,
 * a day by the hour, and a timeline. The events of the phone's calendar can be shown with them.
 */
final class CalendarPage extends Page {

    static final int MONTH = 0, WEEK = 1, DAY = 2, TIMELINE = 3;

    /** One of the views but the month. */
    interface Mode {
        View view();

        void refresh();

        ScrollView scroller();
    }

    private final Mode[] modes = {null, new WeekPlan(this), new DayPlan(this), new TimelinePlan(this)};
    private FrameLayout body;
    private LinearLayout switcher;
    private int shown = -1;
    private ScrollView monthScroll;

    private List<PhoneCalendar.Event> events = Collections.emptyList();
    /** The days read, and those asked for. */
    private long eventsFrom = 1, eventsTo = 0, askedFrom = 1, askedTo = 0;

    private YearMonth month = YearMonth.now();
    private long selectedDay = LocalDate.now().toEpochDay();
    private Grid grid;
    private final List<Model.Task> visible = new ArrayList<>();

    CalendarPage(MainActivity a) {
        super(a);
    }

    @Override
    String title() {
        return c.getString(R.string.tab_calendar);
    }

    @Override
    void save(Bundle out) {
        out.putLong("cal_day", selectedDay);
        out.putString("cal_month", month.toString());
    }

    @Override
    void restore(Bundle in) {
        selectedDay = in.getLong("cal_day", selectedDay);
        try {
            month = YearMonth.parse(in.getString("cal_month", month.toString()));
        } catch (RuntimeException ignored) {
            // keep this month
        }
    }

    @Override
    View create() {
        grid = new Grid(c, 380);
        // the place kept from before a rotation is only good for the month
        if (mode() != MONTH) pendingScrollY = 0;
        monthScroll = scrolling(grid, 1280);
        LinearLayout root = Kit.column(c);
        switcher = Kit.segmented(c, new String[]{c.getString(R.string.month), c.getString(R.string.week), c.getString(R.string.day),
                c.getString(R.string.timeline)}, mode(), i -> open(i, selectedDay));
        root.addView(switcher, bar(6));
        body = new FrameLayout(c);
        root.addView(body, new LinearLayout.LayoutParams(Kit.MATCH, 0, 1));
        return root;
    }

    @Override
    void onInsets(int bottom) {
        super.onInsets(bottom);
        if (body != null) body.setPadding(0, 0, 0, bottom);
    }

    /** For something in the middle that isn't stretched over a wide screen. */
    LinearLayout.LayoutParams bar(int below) {
        int room = Ui.widthDp(c) - (Ui.widthDp(c) >= 600 ? 88 : 0) - 32;
        LinearLayout.LayoutParams lp = Kit.lp(room > 728 ? Ui.dp(c, 728) : Kit.MATCH, Kit.WRAP);
        lp.setMargins(Ui.dp(c, 16), Ui.dp(c, 2), Ui.dp(c, 16), Ui.dp(c, below));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        return lp;
    }

    /** A view that isn't stretched over a wide screen but kept in the middle. */
    View middle(View v, int maxDp) {
        int room = Ui.widthDp(c) - (Ui.widthDp(c) >= 600 ? 88 : 0);
        FrameLayout box = new FrameLayout(c);
        box.addView(v, new FrameLayout.LayoutParams(room > maxDp ? Ui.dp(c, maxDp) : Kit.MATCH, Kit.MATCH, Gravity.CENTER_HORIZONTAL));
        return box;
    }

    private int mode() {
        return Math.max(MONTH, Math.min(TIMELINE, a.prefs.calendarView()));
    }

    /** Another view, on a day. */
    void open(int mode, long day) {
        if (mode != MONTH) a.clearSelection();
        a.prefs.calendarView(mode);
        for (int i = 0; i < switcher.getChildCount(); i++) {
            TextView t = (TextView) switcher.getChildAt(i);
            t.setSelected(i == mode);
            t.setTextColor(c.getColor(i == mode ? R.color.text : R.color.text2));
        }
        go(day);
    }

    long day() {
        return selectedDay;
    }

    void select(long day) {
        selectedDay = day;
        month = YearMonth.from(LocalDate.ofEpochDay(day));
    }

    void go(long day) {
        select(day);
        refresh();
    }

    /** Back, what is shown, forward. */
    LinearLayout head(int back, int forward, Kit.IntCallback go) {
        LinearLayout head = Kit.row(c);
        head.addView(Kit.iconButton(c, R.drawable.ic_chevron_left, back, v -> go.on(-1)));
        TextView name = Kit.single(Kit.bold(c, "", 17, R.color.text));
        name.setGravity(Gravity.CENTER);
        name.setMinHeight(Ui.dp(c, 44));
        name.setAccessibilityHeading(true);
        head.addView(name, Kit.weight(1));
        head.addView(Kit.iconButton(c, R.drawable.ic_chevron_right, forward, v -> go.on(1)));
        return head;
    }

    // ---------------------------------------------------------------- the phone's calendar

    /** The events of these days as far as they are read; the rest comes with a refresh. */
    List<PhoneCalendar.Event> events(long from, long to) {
        if (!PhoneCalendar.on(c)) {
            events = Collections.emptyList();
            eventsTo = eventsFrom - 1;
            askedTo = askedFrom - 1;
        } else if (from < eventsFrom || to > eventsTo) load(from - 14, to + 14);
        return events;
    }

    private void load(long from, long to) {
        if (from >= askedFrom && to <= askedTo) return;
        askedFrom = from;
        askedTo = to;
        PhoneCalendar.load(c, from, to, read -> {
            if (askedFrom != from || askedTo != to || a.isDestroyed()) return;
            boolean same = PhoneCalendar.same(read, events) && eventsFrom <= eventsTo;
            events = read;
            eventsFrom = from;
            eventsTo = to;
            if (!same && a.currentPage() == this) refresh();
        });
    }

    @Override
    void onResumed() {
        // something may have been added there meanwhile
        long from = askedFrom, to = askedTo;
        askedFrom = 1;
        askedTo = 0;
        if (from <= to && PhoneCalendar.on(c) && a.currentPage() == this) load(from, to);
        else eventsTo = eventsFrom - 1;
    }

    /** Shows or hides them; the first time, Android asks. */
    static void toggleEvents(MainActivity a) {
        if (PhoneCalendar.on(a)) {
            a.prefs.phoneCalendar(false);
            a.snack(a.getString(R.string.phone_calendar_hidden), null, null);
            a.refreshNow();
            return;
        }
        a.prefs.phoneCalendar(true);
        if (PhoneCalendar.allowed(a)) a.refreshNow();
        else a.requestPermissions(new String[]{android.Manifest.permission.READ_CALENDAR}, MainActivity.REQ_CALENDAR);
    }

    @Override
    List<Model.Task> visibleTasks() {
        return visible;
    }

    @Override
    QuickAdd.Defaults quickAddDefaults() {
        QuickAdd.Defaults d = new QuickAdd.Defaults();
        d.due = selectedDay;
        return d;
    }

    @Override
    void appbarActions(LinearLayout bar) {
        boolean on = PhoneCalendar.on(c);
        ImageButton phone = a.addBarAction(R.drawable.ic_calendar, on ? R.string.phone_calendar_hide : R.string.phone_calendar_show,
                () -> toggleEvents(a));
        if (on) phone.setImageTintList(android.content.res.ColorStateList.valueOf(c.getColor(R.color.primary)));
        a.addBarAction(R.drawable.ic_today, R.string.go_to_today, () -> {
            month = YearMonth.now();
            selectedDay = LocalDate.now().toEpochDay();
            ((TimelinePlan) modes[TIMELINE]).today();
            refresh();
        });
    }

    @Override
    void refresh() {
        view();
        int mode = mode();
        if (shown != mode) {
            shown = mode;
            body.removeAllViews();
            body.addView(mode == MONTH ? monthScroll : modes[mode].view(), new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
            scroll = mode == MONTH ? monthScroll : modes[mode].scroller();
        }
        visible.clear();
        if (mode != MONTH) {
            modes[mode].refresh();
            return;
        }
        grid.removeAllViews();
        long from = month.atDay(1).toEpochDay() - 7, to = month.atEndOfMonth().toEpochDay() + 14;
        // the chosen day too, when another month was turned to
        if (Math.abs(selectedDay - from) < 366) events(Math.min(from, selectedDay), Math.max(to, selectedDay));
        else events(from, to);
        Map<Long, List<Model.Task>> byDay = new HashMap<>();
        for (Model.Task t : repo.tasks()) {
            if (!t.hasDue()) continue;
            List<Model.Task> l = byDay.get(t.due);
            if (l == null) byDay.put(t.due, l = new ArrayList<>());
            l.add(t);
        }
        Map<Long, Integer> kinds = repo.kinds();
        grid.addView(monthCard(byDay, kinds));
        grid.addView(dayCard(byDay, kinds));
    }

    private int cellWidthDp() {
        int w = Ui.widthDp(c) - (Ui.widthDp(c) >= 600 ? 88 : 0) - 32;
        if (w >= 2 * 380 + 12) w = (w - 12) / 2;
        return Math.max(36, (w - 24) / 7);
    }

    private View monthCard(Map<Long, List<Model.Task>> byDay, Map<Long, Integer> kinds) {
        LinearLayout card = Kit.card(c);
        card.setPadding(Ui.dp(c, 12), Ui.dp(c, 8), Ui.dp(c, 12), Ui.dp(c, 12));
        LinearLayout head = Kit.row(c);
        ImageButton prev = Kit.iconButton(c, R.drawable.ic_chevron_left, R.string.previous_month, v -> {
            month = month.minusMonths(1);
            refresh();
        });
        head.addView(prev);
        TextView name = Kit.bold(c, Ui.monthYear(month.atDay(1)), 18, R.color.text);
        name.setGravity(Gravity.CENTER);
        name.setAccessibilityHeading(true);
        head.addView(name, Kit.weight(1));
        ImageButton next = Kit.iconButton(c, R.drawable.ic_chevron_right, R.string.next_month, v -> {
            month = month.plusMonths(1);
            refresh();
        });
        head.addView(next);
        card.addView(head);

        DayOfWeek first = Ui.weekStart(c);
        LinearLayout names = Kit.row(c);
        names.setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, 4));
        for (int i = 0; i < 7; i++) {
            TextView d = Kit.bold(c, Ui.weekdayShort(first.plus(i)), 12, R.color.text3);
            d.setGravity(Gravity.CENTER);
            names.addView(d, Kit.weight(1));
        }
        card.addView(names);

        int cellDp = cellWidthDp();
        boolean titles = cellDp >= 84;
        LocalDate start = month.atDay(1).with(TemporalAdjusters.previousOrSame(first));
        long today = LocalDate.now().toEpochDay();
        for (int w = 0; w < 6; w++) {
            LinearLayout week = Kit.row(c);
            week.setGravity(Gravity.TOP);
            boolean any = false;
            for (int d = 0; d < 7; d++) {
                LocalDate day = start.plusDays(w * 7L + d);
                if (day.getMonth() == month.getMonth()) any = true;
                week.addView(cell(day, byDay.get(day.toEpochDay()), kinds, today, titles),
                        new LinearLayout.LayoutParams(0, Ui.dp(c, titles ? 84 : 50), 1));
            }
            if (w == 5 && !any) break;
            card.addView(week);
        }
        return card;
    }

    private View cell(LocalDate day, List<Model.Task> tasks, Map<Long, Integer> kinds, long today, boolean titles) {
        long key = day.toEpochDay();
        boolean inMonth = day.getMonth() == month.getMonth();
        boolean sel = key == selectedDay;
        LinearLayout cell = Kit.column(c);
        cell.setGravity(titles ? Gravity.TOP | Gravity.CENTER_HORIZONTAL : Gravity.CENTER_HORIZONTAL);
        cell.setPadding(Ui.dp(c, 2), Ui.dp(c, 4), Ui.dp(c, 2), Ui.dp(c, 2));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.dp(c, 12));
        if (sel) bg.setColor(c.getColor(R.color.primary_container));
        else bg.setColor(0);
        if (key == today) bg.setStroke(Ui.dp(c, 2), c.getColor(R.color.primary));
        cell.setBackground(bg);
        TypedRippleHelper.apply(cell);
        TextView num = Kit.bold(c, String.valueOf(day.getDayOfMonth()), 14, inMonth ? R.color.text : R.color.text3);
        if (!inMonth) num.setAlpha(0.6f);
        if (key == today) num.setTextColor(c.getColor(R.color.primary));
        num.setGravity(Gravity.CENTER);
        cell.addView(num);
        int open = 0, done = 0;
        if (tasks != null) {
            List<Model.Task> sorted = new ArrayList<>(tasks);
            Collections.sort(sorted, TaskQuery.comparator(TaskQuery.SORT_SMART, null, kinds));
            if (titles) {
                int shown = 0;
                for (Model.Task t : sorted) {
                    int k = kinds.containsKey(t.statusId) ? kinds.get(t.statusId) : 0;
                    if (Model.isClosed(k)) done++;
                    else open++;
                    if (shown >= 2) continue;
                    TextView tt = Kit.single(Kit.text(c, t.title, 10, Model.isClosed(k) ? R.color.text3 : R.color.text2));
                    GradientDrawable pill = new GradientDrawable();
                    pill.setCornerRadius(Ui.dp(c, 4));
                    pill.setColor(Ui.alpha(Model.isClosed(k) ? c.getColor(R.color.text3) : Ui.priorityColor(c, t.priority), 0x30));
                    tt.setBackground(pill);
                    tt.setPadding(Ui.dp(c, 3), 0, Ui.dp(c, 3), 0);
                    LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
                    lp.topMargin = Ui.dp(c, 2);
                    cell.addView(tt, lp);
                    shown++;
                }
                if (sorted.size() > 2) cell.addView(Kit.text(c, "+" + (sorted.size() - 2), 10, R.color.text3));
            } else {
                LinearLayout dots = Kit.row(c);
                dots.setGravity(Gravity.CENTER);
                dots.setPadding(0, Ui.dp(c, 3), 0, 0);
                int shown = 0;
                for (Model.Task t : sorted) {
                    int k = kinds.containsKey(t.statusId) ? kinds.get(t.statusId) : 0;
                    if (Model.isClosed(k)) done++;
                    else open++;
                    if (shown++ >= 3) continue;
                    int color = Model.isClosed(k) ? c.getColor(R.color.success)
                            : key < today ? c.getColor(R.color.danger) : t.priority > 0 ? Ui.priorityColor(c, t.priority) : c.getColor(R.color.primary);
                    View dot = Kit.dot(c, color, 6);
                    LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) dot.getLayoutParams();
                    lp.setMargins(Ui.dp(c, 1), 0, Ui.dp(c, 1), 0);
                    dots.addView(dot);
                }
                cell.addView(dots);
            }
        }
        boolean busy = false;
        for (PhoneCalendar.Event e : events) busy |= e.on(key);
        if (busy) {
            View line = new View(c);
            line.setBackgroundColor(Ui.alpha(c.getColor(R.color.info), 0xAA));
            LinearLayout.LayoutParams lp = Kit.lp(Ui.dp(c, 18), Ui.dp(c, 2));
            lp.topMargin = Ui.dp(c, 3);
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            cell.addView(line, lp);
        }
        cell.setContentDescription(Ui.longDay(key) + (open + done > 0 ? ", " + c.getString(R.string.cal_cell_desc, open, done) : ""));
        cell.setOnClickListener(v -> {
            selectedDay = key;
            if (!inMonth) month = YearMonth.from(day);
            refresh();
        });
        return cell;
    }

    private View dayCard(Map<Long, List<Model.Task>> byDay, Map<Long, Integer> kinds) {
        List<Model.Task> list = byDay.containsKey(selectedDay) ? new ArrayList<>(byDay.get(selectedDay)) : new ArrayList<>();
        Collections.sort(list, TaskQuery.comparator(TaskQuery.SORT_SMART, null, kinds));
        visible.addAll(list);
        int done = 0;
        for (Model.Task t : list) if (kinds.containsKey(t.statusId) && kinds.get(t.statusId) == Model.KIND_DONE) done++;
        String title = Ui.day(c, selectedDay);
        LinearLayout card = taskCard(title, c.getString(R.string.add), () -> QuickAdd.show(a, repo, quickAddDefaults()));
        for (Model.Task t : list) card.addView(TaskRow.build(c, repo, a, t, true, a.prefs.compact()));
        int on = 0;
        for (PhoneCalendar.Event e : events) {
            if (e.on(selectedDay)) card.addView(PlanViews.event(c, e, selectedDay), 1 + on++, Kit.margins(Kit.MATCH, Kit.WRAP, c, 0, 0, 0, 6));
        }
        if (!list.isEmpty()) {
            TextView sub = Kit.text(c, c.getString(R.string.n_of_m_done, done, list.size()), 13, R.color.text3);
            sub.setPadding(Ui.dp(c, 4), 0, 0, Ui.dp(c, 4));
            card.addView(sub, 1);
            ProgressView bar = ProgressView.of(c, done / (float) list.size(), c.getColor(R.color.success), 5);
            LinearLayout.LayoutParams bl = (LinearLayout.LayoutParams) bar.getLayoutParams();
            bl.setMargins(Ui.dp(c, 4), 0, Ui.dp(c, 4), Ui.dp(c, 6));
            card.addView(bar, 2);
        } else if (on == 0) {
            card.addView(Kit.empty(c, "🗓️", c.getString(R.string.nothing_on_day), null, null, null));
        }
        return card;
    }

    /** Ripple over a custom background. */
    static final class TypedRippleHelper {
        private TypedRippleHelper() {}

        static void apply(View v) {
            TaskRow.TypedRipple.apply(v);
        }
    }
}
