package io.github.tanay7.tasks.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Habits;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;

/** The pieces of a habit shown on more than one screen: its row, its week, and the form to change it. */
final class HabitViews {

    private HabitViews() {}

    static final String[] EMOJIS = {"⭐", "💧", "🚶", "🏃", "💪", "🧘", "📖", "✍️", "🥗", "🍎", "💊", "😴", "🦷", "🧹", "💰",
            "🎵", "🎨", "🌱", "🙏", "📵"};

    /** The habit's name and streak with a round button for {@code day}. */
    static LinearLayout row(Context c, Repo repo, Model.Habit h, long day, Runnable open) {
        LinearLayout row = Kit.row(c);
        row.setMinimumHeight(Ui.dp(c, 56));
        row.addView(Kit.emoji(c, h.emoji, h.color, 40));
        row.addView(Kit.hspace(c, 12));
        LinearLayout words = Kit.column(c);
        words.addView(Kit.lines(Kit.text(c, h.name, 16, R.color.text), 2));
        words.addView(Kit.single(Kit.text(c, about(c, h), 13, R.color.text3)));
        row.addView(words, Kit.weight(1));
        row.addView(tick(c, repo, h, day));
        if (open != null) Kit.clickable(row, v -> open.run());
        return row;
    }

    /** "🔥 5 days in a row", or the days it is for. */
    static String about(Context c, Model.Habit h) {
        int streak = Habits.streak(h, Ui.today().toEpochDay());
        String s = streak > 1 ? "🔥 " + c.getResources().getQuantityString(R.plurals.days_in_a_row, streak, streak) : days(c, h.days);
        return h.target > 1 ? s + " · " + c.getString(R.string.times_a_day, h.target) : s;
    }

    static String days(Context c, int days) {
        if ((days & 127) == 127) return c.getString(R.string.every_day);
        if (days == 31) return c.getString(R.string.weekdays);
        StringBuilder b = new StringBuilder();
        DayOfWeek first = Ui.weekStart(c);
        for (int i = 0; i < 7; i++) {
            DayOfWeek d = first.plus(i);
            if ((days >> (d.getValue() - 1) & 1) != 0) b.append(b.length() == 0 ? "" : ", ").append(Ui.weekdayShort(d));
        }
        return b.toString();
    }

    /** Done or not on a day; with several times a day, how many so far. */
    private static View tick(Context c, Repo repo, Model.Habit h, long day) {
        boolean done = Habits.done(h, day);
        int n = Habits.count(h, day), ink = Appearance.ink(h.color);
        FrameLayout box = new FrameLayout(c);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        if (done) circle.setColor(ink);
        else {
            circle.setStroke(Ui.dp(c, 2), ink);
            circle.setColor(Ui.alpha(ink, n > 0 ? 0x33 : 0));
        }
        View face;
        if (done || h.target == 1) {
            ImageView check = Kit.vector(c, R.drawable.ic_check, done ? Ui.onColor(ink) : Ui.alpha(ink, 0x66), 22);
            check.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            face = check;
        } else {
            TextView t = Kit.single(Kit.bold(c, n + "/" + h.target, 13, R.color.text));
            t.setGravity(Gravity.CENTER);
            Kit.fit(t, 8);
            face = t;
        }
        face.setBackground(circle);
        box.addView(face, new FrameLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 40), Gravity.CENTER));
        box.setLayoutParams(Kit.lp(Ui.dp(c, 52), Ui.dp(c, 52)));
        box.setContentDescription(h.name + ", " + (h.target > 1 ? c.getString(R.string.n_of_m, n, h.target)
                : c.getString(done ? R.string.done : R.string.not_done_yet)));
        box.setOnClickListener(v -> {
            repo.habits().tap(h, day);
            Ui.tick(v);
        });
        return box;
    }

    /** The last seven days, to see and to put right. */
    static LinearLayout week(Context c, Repo repo, Model.Habit h) {
        long today = Ui.today().toEpochDay();
        int ink = Appearance.ink(h.color);
        LinearLayout week = Kit.row(c);
        for (long d = today - 6; d <= today; d++) {
            final long day = d;
            LocalDate date = LocalDate.ofEpochDay(d);
            boolean done = Habits.done(h, d), some = Habits.count(h, d) > 0, on = Habits.isFor(h, d);
            LinearLayout cell = Kit.column(c);
            cell.setGravity(Gravity.CENTER);
            cell.setMinimumHeight(Ui.dp(c, 56));
            TextView name = Kit.text(c, Ui.weekdayNarrow(date.getDayOfWeek()), 11, d == today ? R.color.primary : R.color.text3);
            name.setGravity(Gravity.CENTER);
            cell.addView(name);
            TextView n = Kit.text(c, String.valueOf(date.getDayOfMonth()), 13, on || some ? R.color.text : R.color.text3);
            n.setGravity(Gravity.CENTER);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            if (done) {
                bg.setColor(ink);
                n.setTextColor(Ui.onColor(ink));
            } else if (some) bg.setColor(Ui.alpha(ink, 0x44));
            else if (on) bg.setColor(c.getColor(R.color.track));
            n.setBackground(bg);
            LinearLayout.LayoutParams lp = Kit.lp(Ui.dp(c, 32), Ui.dp(c, 32));
            lp.topMargin = Ui.dp(c, 3);
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            cell.addView(n, lp);
            cell.setBackgroundResource(R.drawable.bg_drawer_item);
            cell.setContentDescription(Ui.day(c, d) + ", " + c.getString(done ? R.string.done : R.string.not_done_yet));
            cell.setOnClickListener(v -> {
                repo.habits().tap(h, day);
                Ui.tick(v);
            });
            week.addView(cell, Kit.weight(1));
        }
        return week;
    }

    /** The form for a new habit ({@code existing} with id 0 or null) or to change one. */
    static void edit(BaseActivity a, Repo repo, Model.Habit existing) {
        Model.Habit h = new Model.Habit();
        boolean fresh = existing == null || existing.id == 0;
        if (existing != null) copy(existing, h);
        if (h.color == 0) h.color = Ui.PALETTE[(repo.habits().all().size() * 3 + 1) % Ui.PALETTE.length];
        if (h.emoji.isEmpty()) h.emoji = EMOJIS[0];

        LinearLayout box = Kit.column(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        EditText name = Kit.field(a);
        name.setHint(R.string.habit_hint);
        name.setSingleLine(true);
        name.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setText(h.name);
        box.addView(name);

        box.addView(Kit.label(a, a.getString(R.string.on_days)));
        LinearLayout days = Kit.row(a);
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            days.removeAllViews();
            DayOfWeek first = Ui.weekStart(a);
            for (int i = 0; i < 7; i++) {
                DayOfWeek d = first.plus(i);
                int bit = 1 << (d.getValue() - 1);
                TextView chip = Kit.chip(a, Ui.weekdayNarrow(d), (h.days & bit) != 0, v -> {
                    // at least one day
                    if ((h.days ^ bit) != 0) h.days ^= bit;
                    fill[0].run();
                });
                chip.setPadding(0, 0, 0, 0);
                chip.setMinWidth(0);
                chip.setContentDescription(d.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()));
                LinearLayout.LayoutParams lp = Kit.weight(1);
                lp.setMargins(Ui.dp(a, 2), 0, Ui.dp(a, 2), 0);
                days.addView(chip, lp);
            }
        };
        fill[0].run();
        box.addView(days);

        LinearLayout times = Kit.row(a);
        times.setMinimumHeight(Ui.dp(a, 56));
        TextView many = Kit.text(a, "", 16, R.color.text);
        Runnable say = () -> many.setText(h.target == 1 ? a.getString(R.string.once_a_day) : a.getString(R.string.times_a_day, h.target));
        say.run();
        times.addView(many, Kit.weight(1));
        times.addView(Kit.iconButton(a, R.drawable.ic_minus, R.string.fewer, v -> {
            h.target = Math.max(1, h.target - 1);
            say.run();
        }));
        times.addView(Kit.iconButton(a, R.drawable.ic_add, R.string.more_times, v -> {
            h.target = Math.min(50, h.target + 1);
            say.run();
        }));
        LinearLayout.LayoutParams tp = Kit.lp(Kit.MATCH, Kit.WRAP);
        tp.topMargin = Ui.dp(a, 8);
        box.addView(times, tp);

        LinearLayout remind = Kit.column(a);
        Runnable[] reminder = new Runnable[1];
        reminder[0] = () -> {
            remind.removeAllViews();
            LinearLayout r = Kit.listRow(a, null, a.getString(R.string.reminder), null,
                    h.remind >= 0 ? Ui.time(a, h.remind) : a.getString(R.string.off));
            Kit.clickable(r, v -> Pickers.time(a, h.remind >= 0 ? h.remind : 20 * 60, m -> {
                h.remind = m;
                reminder[0].run();
            }));
            if (h.remind >= 0) {
                r.addView(Kit.iconButton(a, R.drawable.ic_close, R.string.no_reminder, v -> {
                    h.remind = -1;
                    reminder[0].run();
                }));
            }
            remind.addView(r);
        };
        reminder[0].run();
        box.addView(remind);

        box.addView(Kit.label(a, a.getString(R.string.icon)));
        box.addView(emojis(a, EMOJIS, h.emoji, e -> h.emoji = e));
        box.addView(Kit.label(a, a.getString(R.string.color)));
        box.addView(Pickers.palette(a, h.color, col -> h.color = col));
        if (!fresh) {
            box.addView(Kit.switchRow(a, a.getString(R.string.archived), a.getString(R.string.habit_archived_sub), h.archived,
                    on -> h.archived = on));
        }
        ScrollView scroll = new ScrollView(a);
        scroll.addView(box);
        BaseActivity.show(new AlertDialog.Builder(a).setTitle(fresh ? R.string.new_habit : R.string.edit_habit).setView(scroll)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String n = name.getText().toString().trim();
                    if (n.isEmpty()) return;
                    h.name = n;
                    repo.habits().save(h);
                    if (h.remind >= 0) a.needNotifications();
                })
                .setNegativeButton(android.R.string.cancel, null));
        if (fresh && h.name.isEmpty()) name.requestFocus();
    }

    private static void copy(Model.Habit from, Model.Habit to) {
        to.id = from.id;
        to.name = from.name;
        to.emoji = from.emoji;
        to.color = from.color;
        to.days = from.days;
        to.target = from.target;
        to.remind = from.remind;
        to.archived = from.archived;
        to.created = from.created;
    }

    /** One of these to choose, in a form. */
    static FlowLayout emojis(Context c, String[] all, String current, Pickers.TextCallback cb) {
        FlowLayout f = Kit.flow(c);
        String[] chosen = {current};
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            f.removeAllViews();
            for (String e : all) {
                TextView t = Kit.chip(c, e, e.equals(chosen[0]), v -> {
                    chosen[0] = e;
                    cb.on(e);
                    fill[0].run();
                });
                t.setTextSize(18);
                t.setPadding(Ui.dp(c, 10), 0, Ui.dp(c, 10), 0);
                f.addView(t);
            }
        };
        fill[0].run();
        return f;
    }

    /** Everything about one habit: how it goes, its last months, and what can be done with it. */
    static void details(BaseActivity a, Repo repo, Model.Habit h) {
        long today = Ui.today().toEpochDay();
        LinearLayout box = Kit.column(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 12), Ui.dp(a, 20), 0);
        box.addView(Kit.text(a, days(a, h.days) + (h.target > 1 ? " · " + a.getString(R.string.times_a_day, h.target) : "")
                + (h.remind >= 0 ? " · " + Ui.time(a, h.remind) : ""), 14, R.color.text2));
        LinearLayout stats = Kit.row(a);
        stats.setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 14));
        int[] rate = Habits.rate(h, today - 29, today);
        int total = 0;
        for (long d : h.log.keySet()) if (Habits.done(h, d)) total++;
        int text = a.getColor(R.color.text);
        stats.addView(Kit.stat(a, a.getString(R.string.streak_now), String.valueOf(Habits.streak(h, today)), text), Kit.weight(1));
        stats.addView(Kit.stat(a, a.getString(R.string.best_streak), String.valueOf(Habits.best(h, today)), text), Kit.weight(1));
        stats.addView(Kit.stat(a, a.getString(R.string.last_30_days), rate[1] == 0 ? "–" : Ui.percent(rate[0] / (float) rate[1]), text),
                Kit.weight(1));
        stats.addView(Kit.stat(a, a.getString(R.string.days_done), String.valueOf(total), text), Kit.weight(1));
        box.addView(stats);
        HeatmapView map = new HeatmapView(a);
        map.color(Appearance.ink(h.color));
        map.set(h.log, Ui.today(), Ui.weekStart(a));
        map.setContentDescription(a.getString(R.string.last_30_days) + ": " + a.getString(R.string.n_of_m, rate[0], rate[1]));
        box.addView(map, Kit.lp(Kit.MATCH, Kit.WRAP));
        ScrollView scroll = new ScrollView(a);
        scroll.addView(box);
        BaseActivity.show(new AlertDialog.Builder(a).setTitle((h.emoji + " " + h.name).trim()).setView(scroll)
                .setPositiveButton(R.string.edit, (d, w) -> edit(a, repo, h))
                .setNeutralButton(R.string.delete, (d, w) -> {
                    repo.habits().delete(h.id);
                    a.snack(a.getString(R.string.deleted_named, h.name), a.getString(R.string.undo), () -> repo.habits().restore(h));
                })
                .setNegativeButton(R.string.close, null));
    }

    /** Ideas to start with, already filled in. */
    static void ideas(BaseActivity a, Repo repo, FlowLayout into) {
        String[] names = a.getResources().getStringArray(R.array.habit_ideas);
        String[] emojis = {"💧", "🚶", "📖", "🧘", "💊", "😴"};
        int[] targets = {8, 1, 1, 1, 1, 1};
        List<Model.Habit> have = repo.habits().all();
        for (int i = 0; i < names.length; i++) {
            final int k = i;
            boolean used = false;
            for (Model.Habit h : have) used |= h.name.equalsIgnoreCase(names[i]);
            if (used) continue;
            into.addView(Kit.chip(a, emojis[i] + " " + names[i], false, v -> {
                Model.Habit h = new Model.Habit();
                h.name = names[k];
                h.emoji = emojis[k];
                h.target = targets[k];
                edit(a, repo, h);
            }));
        }
    }
}
