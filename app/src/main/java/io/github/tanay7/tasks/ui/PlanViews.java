package io.github.tanay7.tasks.ui;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.system.PhoneCalendar;

/** Small cards for tasks and phone events on the week and day views. */
final class PlanViews {

    private PlanViews() {}

    static int color(Context c, Repo repo, Model.Task t) {
        if (Model.isClosed(repo.kind(t.statusId))) return c.getColor(R.color.text3);
        if (t.priority > 0) return Ui.priorityColor(c, t.priority);
        Model.Project p = repo.project(t.projectId);
        return p != null ? Appearance.ink(p.color) : c.getColor(R.color.primary);
    }

    static GradientDrawable box(Context c, int color, int radiusDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.dp(c, radiusDp));
        bg.setColor(Ui.mix(c.getColor(R.color.surface), color, 0.16f));
        return bg;
    }

    /** A task to tap (opens), tick, or hold and drag to another day or hour. */
    static View task(MainActivity a, Repo repo, Model.Task t, boolean tick) {
        int color = color(a, repo, t);
        boolean closed = Model.isClosed(repo.kind(t.statusId));
        LinearLayout row = Kit.row(a);
        row.setMinimumHeight(Ui.dp(a, 48));
        row.setBackground(box(a, color, 12));
        TaskRow.TypedRipple.apply(row);
        View bar = new View(a);
        GradientDrawable line = new GradientDrawable();
        line.setCornerRadius(Ui.dp(a, 2));
        line.setColor(color);
        bar.setBackground(line);
        LinearLayout.LayoutParams bp = Kit.lp(Ui.dp(a, 4), Ui.dp(a, 30));
        bp.setMarginStart(Ui.dp(a, 8));
        row.addView(bar, bp);
        LinearLayout words = Kit.column(a);
        words.setPadding(Ui.dp(a, 8), Ui.dp(a, 5), Ui.dp(a, 6), Ui.dp(a, 5));
        TextView title = Kit.lines(Kit.text(a, t.title, 14, closed ? R.color.text3 : R.color.text), 2);
        if (closed) title.setPaintFlags(title.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        words.addView(title);
        String about = about(a, repo, t);
        if (!about.isEmpty()) {
            words.addView(Kit.single(Kit.text(a, about, 12, !closed && t.hasDue() && t.due < Ui.today().toEpochDay()
                    ? R.color.danger : R.color.text2)));
        }
        row.addView(words, Kit.weight(1));
        if (tick) {
            ImageView check = Kit.vector(a, closed ? R.drawable.ic_check : R.drawable.ic_circle, color, 22);
            check.setScaleType(ImageView.ScaleType.CENTER);
            check.setLayoutParams(Kit.lp(Ui.dp(a, 44), Ui.dp(a, 48)));
            check.setContentDescription(a.getString(closed ? R.string.mark_not_done : R.string.mark_done) + ": " + t.title);
            check.setBackgroundResource(R.drawable.bg_drawer_item);
            check.setOnClickListener(v -> a.toggleDone(t, v));
            row.addView(check);
        }
        row.setOnClickListener(v -> a.open(t));
        row.setContentDescription(t.title + (about.isEmpty() ? "" : ", " + about));
        if (!closed) Dragging.source(row, t.id, false);
        reschedule(a, row, t);
        return row;
    }

    /** "5:30 PM · 45 min", "Yesterday" when it is late. */
    private static String about(MainActivity a, Repo repo, Model.Task t) {
        StringBuilder b = new StringBuilder();
        if (t.hasDue() && t.due < Ui.today().toEpochDay() && !Model.isClosed(repo.kind(t.statusId))) b.append(Ui.due(a, t));
        else if (t.dueTime >= 0) b.append(Ui.time(a, t.dueTime));
        if (t.estimate > 0) b.append(b.length() > 0 ? " · " : "").append(Ui.duration(a, t.estimate * 60L));
        return b.toString();
    }

    /** Another day without dragging, for screen readers. */
    static void reschedule(MainActivity a, View v, Model.Task t) {
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View x, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(x, info);
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.id.action_reschedule, a.getString(R.string.reschedule)));
            }

            @Override
            public boolean performAccessibilityAction(View x, int action, android.os.Bundle args) {
                if (action != R.id.action_reschedule) return super.performAccessibilityAction(x, action, args);
                a.reschedule(t);
                return true;
            }
        });
    }

    /** An event of the phone's calendar on a day; opens in the calendar app. */
    static View event(Context c, PhoneCalendar.Event e, long day) {
        LinearLayout row = Kit.row(c);
        row.setMinimumHeight(Ui.dp(c, 44));
        row.setPadding(Ui.dp(c, 8), Ui.dp(c, 4), Ui.dp(c, 8), Ui.dp(c, 4));
        row.setBackground(outline(c, e.color, 12));
        TaskRow.TypedRipple.apply(row);
        row.addView(Kit.vector(c, R.drawable.ic_calendar, Appearance.ink(e.color), 16));
        row.addView(Kit.hspace(c, 8));
        LinearLayout words = Kit.column(c);
        String title = title(c, e);
        words.addView(Kit.lines(Kit.text(c, title, 14, R.color.text), 2));
        words.addView(Kit.single(Kit.text(c, when(c, e, day), 12, R.color.text2)));
        row.addView(words, Kit.weight(1));
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setContentDescription(c.getString(R.string.phone_event_desc, title, when(c, e, day)));
        row.setOnClickListener(v -> open(c, e));
        return row;
    }

    static GradientDrawable outline(Context c, int color, int radiusDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.dp(c, radiusDp));
        bg.setColor(c.getColor(R.color.surface));
        bg.setStroke(Math.max(1, Ui.dp(c, 1.5f)), Appearance.ink(color));
        return bg;
    }

    static String title(Context c, PhoneCalendar.Event e) {
        return e.title.trim().isEmpty() ? c.getString(R.string.untitled_event) : e.title.trim();
    }

    static String when(Context c, PhoneCalendar.Event e, long day) {
        String s = e.allDay || e.start(day) == 0 && e.end(day) == 24 * 60 ? c.getString(R.string.all_day)
                : Ui.time(c, e.start(day)) + " – " + Ui.time(c, e.end(day) % (24 * 60));
        return e.place.isEmpty() ? s : s + " · " + e.place;
    }

    static void open(Context c, PhoneCalendar.Event e) {
        try {
            c.startActivity(PhoneCalendar.open(e));
        } catch (ActivityNotFoundException x) {
            Ui.toast(c, c.getString(R.string.no_app_for_it));
        }
    }
}
