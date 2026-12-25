package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Map;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;

/** One task in a list: tick circle, title, and a line of details (status, due, project, subtasks, tags…). */
final class TaskRow {

    private TaskRow() {}

    interface Host {
        void open(Model.Task t);

        void toggleDone(Model.Task t, View from);

        /** Long-press or tap while selecting. */
        void toggleSelected(Model.Task t);

        boolean selecting();

        boolean isSelected(long id);

        /** Rows can be swiped (done, another day). */
        default boolean swipes() {
            return false;
        }

        /** Asks for another day for the task. */
        default void reschedule(Model.Task t) {}
    }

    static View build(Context c, Repo repo, Host host, Model.Task t, boolean showProject, boolean compact) {
        Model.Status st = repo.status(t.statusId);
        boolean closed = Model.isClosed(st.kind);
        boolean done = st.kind == Model.KIND_DONE;
        long today = Ui.today().toEpochDay();
        boolean selected = host.isSelected(t.id);

        LinearLayout row = Kit.row(c);
        row.setGravity(Gravity.TOP);
        row.setMinimumHeight(Ui.dp(c, 56));
        row.setPadding(Ui.dp(c, 4), Ui.dp(c, 10), Ui.dp(c, 8), Ui.dp(c, 10));
        if (selected) {
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(Ui.dp(c, 14));
            bg.setColor(c.getColor(R.color.primary_container));
            row.setBackground(bg);
            TypedRipple.apply(row);
        } else {
            row.setBackgroundResource(R.drawable.bg_drawer_item);
        }

        // ---- tick circle (48dp touch target)
        ImageView check = new ImageView(c);
        check.setScaleType(ImageView.ScaleType.CENTER);
        int size = Ui.dp(c, 24);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setSize(size, size);
        int pColor = Ui.priorityColor(c, t.priority);
        if (host.selecting()) {
            if (selected) {
                circle.setColor(c.getColor(R.color.primary));
                check.setImageResource(R.drawable.ic_check);
                check.setImageTintList(android.content.res.ColorStateList.valueOf(c.getColor(R.color.on_primary)));
            } else {
                circle.setStroke(Ui.dp(c, 2), c.getColor(R.color.text3));
            }
        } else if (done) {
            circle.setColor(c.getColor(R.color.success));
            check.setImageResource(R.drawable.ic_check);
            check.setImageTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF));
        } else if (st.kind == Model.KIND_CANCELLED) {
            circle.setColor(c.getColor(R.color.surface2));
            check.setImageResource(R.drawable.ic_close);
            check.setImageTintList(android.content.res.ColorStateList.valueOf(c.getColor(R.color.text3)));
        } else {
            circle.setStroke(Ui.dp(c, 2), pColor);
            circle.setColor(Ui.alpha(pColor, t.priority > 0 ? 0x22 : 0));
        }
        check.setBackground(circle);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(size, size);
        clp.setMargins(Ui.dp(c, 8), Ui.dp(c, 1), Ui.dp(c, 12), 0);
        LinearLayout checkBox = Kit.column(c);
        checkBox.addView(check, clp);
        checkBox.setContentDescription(c.getString(host.selecting() ? R.string.select_task
                : closed ? R.string.mark_not_done : R.string.mark_done) + ": " + t.title);
        checkBox.setOnClickListener(v -> {
            if (host.selecting()) host.toggleSelected(t);
            else host.toggleDone(t, v);
        });
        checkBox.setMinimumHeight(Ui.dp(c, 40));
        row.addView(checkBox);

        // ---- texts
        LinearLayout texts = Kit.column(c);
        TextView title = Kit.lines(Kit.text(c, t.title, 16, closed ? R.color.text3 : R.color.text), compact ? 1 : 3);
        if (closed) title.setPaintFlags(title.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        if (t.pinned && !closed) {
            android.graphics.drawable.Drawable pin = c.getDrawable(R.drawable.ic_pin).mutate();
            int s = Ui.dp(c, 15);
            pin.setBounds(0, 0, s, s);
            pin.setTint(c.getColor(R.color.primary));
            title.setCompoundDrawablesRelative(null, null, pin, null);
            title.setCompoundDrawablePadding(Ui.dp(c, 4));
        }
        texts.addView(title);
        if (!compact && t.notes != null && !t.notes.trim().isEmpty()) {
            String first = t.notes.trim().split("\n", 2)[0];
            texts.addView(Kit.lines(Kit.text(c, first, 13, R.color.text3), 1));
        }

        FlowLayout meta = Kit.flow(c);
        meta.gap = Ui.dp(c, 8);
        meta.setPadding(0, Ui.dp(c, 4), 0, 0);
        if (st.kind != Model.KIND_TODO || !compact) {
            if (st.kind != Model.KIND_DONE) meta.addView(Kit.pill(c, st.name, st.color));
        }
        if (t.hasDue()) {
            int color;
            if (closed) color = c.getColor(R.color.text3);
            else if (t.due < today) color = c.getColor(R.color.danger);
            else if (t.due == today) color = c.getColor(R.color.primary);
            else color = c.getColor(R.color.text2);
            String due = Ui.due(c, t);
            if (!closed && t.due < today) due = c.getString(R.string.overdue_since, due);
            meta.addView(Kit.meta(c, R.drawable.ic_calendar, due, color));
        }
        if (t.repeats()) meta.addView(Kit.meta(c, R.drawable.ic_repeat, "", c.getColor(R.color.text3)));
        if (t.remindAt > System.currentTimeMillis() && !closed) {
            meta.addView(Kit.meta(c, R.drawable.ic_bell, "", c.getColor(R.color.text3)));
        }
        if (t.subTotal > 0) {
            meta.addView(Kit.meta(c, R.drawable.ic_checklist, t.subDone + "/" + t.subTotal,
                    c.getColor(t.subDone == t.subTotal ? R.color.success : R.color.text3)));
        }
        if (t.blocked && !closed) {
            meta.addView(Kit.meta(c, R.drawable.ic_lock, c.getString(R.string.blocked), c.getColor(R.color.warning)));
        }
        if (t.attachments > 0) {
            TextView clip = Kit.meta(c, R.drawable.ic_attach, String.valueOf(t.attachments), c.getColor(R.color.text3));
            clip.setContentDescription(c.getResources().getQuantityString(R.plurals.n_attachments, t.attachments, t.attachments));
            meta.addView(clip);
        }
        if (t.timerStart > 0) {
            meta.addView(Kit.meta(c, R.drawable.ic_timer, c.getString(R.string.timer_running), c.getColor(R.color.primary)));
        } else if (t.estimate > 0 || t.spent > 0) {
            String time = t.spent > 0 && t.estimate > 0
                    ? Ui.duration(c, t.spent) + " / " + Ui.duration(c, t.estimate * 60L)
                    : t.spent > 0 ? Ui.duration(c, t.spent) : "~" + Ui.duration(c, t.estimate * 60L);
            meta.addView(Kit.meta(c, R.drawable.ic_timer, time, c.getColor(R.color.text3)));
        }
        for (Map.Entry<Long, String> f : t.fields.entrySet()) {
            // costs are worth seeing in a list; the rest is in the task
            Model.Field field = repo.field(f.getKey());
            if (field != null && field.kind == Model.Field.MONEY) {
                meta.addView(Kit.meta(c, 0, FieldViews.show(c, field, f.getValue()), c.getColor(R.color.text2)));
            }
        }
        if (showProject) {
            Model.Project p = repo.project(t.projectId);
            if (p != null) {
                String name = (p.emoji == null || p.emoji.isEmpty() ? "" : p.emoji + " ") + p.name;
                TextView pt = Kit.meta(c, 0, name, Appearance.ink(p.color));
                meta.addView(pt);
            }
        }
        int shown = 0;
        for (Long tagId : t.tagIds) {
            Model.Tag tag = repo.tag(tagId);
            if (tag == null) continue;
            if (shown++ >= 3) break;
            meta.addView(Kit.meta(c, 0, "#" + tag.name, Appearance.ink(tag.color)));
        }
        if (meta.getChildCount() > 0) texts.addView(meta, Kit.lp(Kit.MATCH, Kit.WRAP));
        row.addView(texts, Kit.weight(1));

        if (t.priority >= Model.P_HIGH && !closed) {
            ImageView flag = Kit.vector(c, R.drawable.ic_flag, pColor, 18);
            LinearLayout.LayoutParams fl = (LinearLayout.LayoutParams) flag.getLayoutParams();
            fl.topMargin = Ui.dp(c, 3);
            fl.setMarginStart(Ui.dp(c, 6));
            row.addView(flag);
        }

        row.setOnClickListener(v -> {
            if (host.selecting()) host.toggleSelected(t);
            else host.open(t);
        });
        row.setOnLongClickListener(v -> {
            Ui.tick(v);
            host.toggleSelected(t);
            return true;
        });
        StringBuilder desc = new StringBuilder(t.title).append(", ").append(st.name);
        if (t.hasDue()) desc.append(", ").append(Ui.due(c, t));
        if (t.priority > 0) desc.append(", ").append(Ui.priority(c, t.priority));
        row.setContentDescription(desc);
        if (!host.swipes() || host.selecting()) return row;
        // the same for TalkBack: in its list of actions
        row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View v, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(v, info);
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.id.action_reschedule, c.getString(R.string.reschedule)));
            }

            @Override
            public boolean performAccessibilityAction(View v, int action, android.os.Bundle args) {
                if (action != R.id.action_reschedule) return super.performAccessibilityAction(v, action, args);
                host.reschedule(t);
                return true;
            }
        });
        return new SwipeRow(c, row,
                new SwipeRow.Action(c, closed ? R.drawable.ic_undo : R.drawable.ic_check,
                        c.getString(closed ? R.string.swipe_not_done : R.string.swipe_done),
                        c.getColor(closed ? R.color.warning : R.color.success), true, () -> host.toggleDone(t, row)),
                new SwipeRow.Action(c, R.drawable.ic_calendar, c.getString(R.string.reschedule), c.getColor(R.color.info), false,
                        () -> host.reschedule(t)));
    }

    /** Keeps a ripple on top of a custom background. */
    static final class TypedRipple {
        private TypedRipple() {}

        static void apply(View v) {
            android.util.TypedValue tv = new android.util.TypedValue();
            if (v.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true) && tv.resourceId != 0) {
                v.setForeground(v.getContext().getDrawable(tv.resourceId));
            }
        }
    }
}
