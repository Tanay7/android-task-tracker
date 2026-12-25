package io.github.tanay7.tasks.ui;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Recurrence;
import io.github.tanay7.tasks.data.Repo;

/** The choosers used on several screens: status, priority, project, tags, dates, times, reminders, repeats, colours. */
final class Pickers {

    private Pickers() {}

    interface LongCallback { void on(long value); }
    interface TextCallback { void on(String value); }
    interface SetCallback { void on(Set<Long> value); }

    static final class Option {
        final CharSequence label;
        final CharSequence detail;
        final int color;
        final int icon;

        Option(CharSequence label, CharSequence detail, int color, int icon) {
            this.label = label;
            this.detail = detail;
            this.color = color;
            this.icon = icon;
        }
    }

    /** A list to choose one from; the current one is ticked. */
    static AlertDialog choose(Context c, CharSequence title, List<Option> options, int selected, Kit.IntCallback cb) {
        LinearLayout list = Kit.column(c);
        list.setPadding(Ui.dp(c, 12), Ui.dp(c, 4), Ui.dp(c, 12), Ui.dp(c, 8));
        ScrollView scroll = new ScrollView(c);
        scroll.addView(list);
        final AlertDialog[] dialog = new AlertDialog[1];
        for (int i = 0; i < options.size(); i++) {
            final int index = i;
            Option o = options.get(i);
            View lead = null;
            if (o.icon != 0) lead = Kit.glyph(c, o.icon, o.color != 0 ? Appearance.ink(o.color) : c.getColor(R.color.text2), 34);
            else if (o.color != 0) {
                LinearLayout box = Kit.row(c);
                box.setGravity(Gravity.CENTER);
                box.addView(Kit.dot(c, Appearance.ink(o.color), 14));
                lead = box;
                box.setLayoutParams(Kit.lp(Ui.dp(c, 34), Ui.dp(c, 34)));
            }
            LinearLayout row = Kit.listRow(c, lead, o.label, o.detail, null);
            row.setMinimumHeight(Ui.dp(c, 52));
            row.setPadding(Ui.dp(c, 8), Ui.dp(c, 6), Ui.dp(c, 8), Ui.dp(c, 6));
            if (i == selected) row.addView(Kit.vector(c, R.drawable.ic_check, c.getColor(R.color.primary), 22));
            Kit.clickable(row, v -> {
                if (dialog[0] != null) dialog[0].dismiss();
                cb.on(index);
            });
            list.addView(row);
        }
        dialog[0] = BaseActivity.show(new AlertDialog.Builder(c).setTitle(title).setView(scroll)
                .setNegativeButton(android.R.string.cancel, null));
        return dialog[0];
    }

    static void status(Context c, Repo repo, long current, LongCallback cb) {
        List<Option> opts = new ArrayList<>();
        int sel = -1;
        List<Model.Status> all = repo.statuses();
        for (int i = 0; i < all.size(); i++) {
            Model.Status s = all.get(i);
            opts.add(new Option(s.name, Ui.kind(c, s.kind), s.color, 0));
            if (s.id == current) sel = i;
        }
        choose(c, c.getString(R.string.status), opts, sel, i -> cb.on(all.get(i).id));
    }

    static void priority(Context c, int current, Kit.IntCallback cb) {
        List<Option> opts = new ArrayList<>();
        for (int p = Model.P_URGENT; p >= Model.P_NONE; p--) {
            opts.add(new Option(Ui.priority(c, p), null, 0, 0));
        }
        List<Option> colored = new ArrayList<>();
        for (int i = 0; i < opts.size(); i++) {
            int p = Model.P_URGENT - i;
            colored.add(new Option(opts.get(i).label, null, Ui.priorityColor(c, p), R.drawable.ic_flag));
        }
        choose(c, c.getString(R.string.priority), colored, current < 0 ? -1 : Model.P_URGENT - current,
                i -> cb.on(Model.P_URGENT - i));
    }

    static void project(Context c, Repo repo, long current, LongCallback cb) {
        List<Option> opts = new ArrayList<>();
        List<Long> ids = new ArrayList<>();
        opts.add(new Option(c.getString(R.string.no_project), null, 0, R.drawable.ic_folder));
        ids.add(0L);
        int sel = current == 0 ? 0 : -1;
        for (Model.Project p : repo.projects()) {
            if (p.archived && p.id != current) continue;
            opts.add(new Option((p.emoji.isEmpty() ? "" : p.emoji + "  ") + p.name, null, p.color, 0));
            ids.add(p.id);
            if (p.id == current) sel = ids.size() - 1;
        }
        opts.add(new Option(c.getString(R.string.new_project), null, 0, R.drawable.ic_add));
        choose(c, c.getString(R.string.project), opts, sel, i -> {
            if (i < ids.size()) cb.on(ids.get(i));
            else editProject(c, repo, null, () -> {
                List<Model.Project> all = repo.projects();
                if (!all.isEmpty()) cb.on(all.get(all.size() - 1).id);
            });
        });
    }

    /** Several tags; a new one can be typed at the top. */
    static void tags(Context c, Repo repo, Set<Long> current, SetCallback cb) {
        final Set<Long> chosen = new LinkedHashSet<>(current);
        LinearLayout box = Kit.column(c);
        box.setPadding(Ui.dp(c, 20), Ui.dp(c, 8), Ui.dp(c, 20), 0);
        LinearLayout addRow = Kit.row(c);
        EditText name = Kit.field(c);
        name.setHint(R.string.new_tag_hint);
        name.setSingleLine(true);
        addRow.addView(name, Kit.weight(1));
        LinearLayout list = Kit.column(c);
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            list.removeAllViews();
            for (Model.Tag t : repo.tags()) {
                CheckBox cbx = new CheckBox(c);
                cbx.setText("#" + t.name);
                cbx.setTextSize(16);
                cbx.setTextColor(c.getColor(R.color.text));
                cbx.setButtonTintList(android.content.res.ColorStateList.valueOf(Appearance.ink(t.color)));
                cbx.setChecked(chosen.contains(t.id));
                cbx.setMinHeight(Ui.dp(c, 48));
                cbx.setOnCheckedChangeListener((b, on) -> {
                    if (on) chosen.add(t.id);
                    else chosen.remove(t.id);
                });
                list.addView(cbx);
            }
            if (repo.tags().isEmpty()) {
                TextView none = Kit.text(c, c.getString(R.string.no_tags_yet), 14, R.color.text3);
                none.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 12));
                list.addView(none);
            }
        };
        TextView add = Kit.button(c, c.getString(R.string.add), 1, v -> {
            String n = name.getText().toString().trim().replaceAll("^#+", "");
            if (n.isEmpty()) return;
            chosen.add(repo.tagId(n, Ui.PALETTE[repo.tags().size() % Ui.PALETTE.length]));
            name.setText("");
            fill[0].run();
        });
        LinearLayout.LayoutParams al = Kit.lp(Kit.WRAP, Kit.WRAP);
        al.setMarginStart(Ui.dp(c, 8));
        addRow.addView(add, al);
        box.addView(addRow);
        box.addView(list);
        fill[0].run();
        ScrollView scroll = new ScrollView(c);
        scroll.addView(box);
        BaseActivity.show(new AlertDialog.Builder(c).setTitle(R.string.tags).setView(scroll)
                .setPositiveButton(R.string.done, (d, w) -> {
                    String pending = name.getText().toString().trim().replaceAll("^#+", "");
                    if (!pending.isEmpty()) chosen.add(repo.tagId(pending, Ui.PALETTE[repo.tags().size() % Ui.PALETTE.length]));
                    cb.on(chosen);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    /** The tasks a task waits on: open tasks to tick, with a search box. Tasks that wait on it aren't offered. */
    static void dependencies(Context c, Repo repo, long self, Set<Long> current, SetCallback cb) {
        final Set<Long> chosen = new LinkedHashSet<>(current);
        java.util.Map<Long, Integer> kinds = repo.kinds();
        final List<Model.Task> offered = new ArrayList<>();
        List<Model.Task> rest = new ArrayList<>();
        for (Model.Task t : repo.tasks()) {
            if (t.id == self || (self > 0 && repo.waitsOn(t.id, self))) continue;
            Integer k = kinds.get(t.statusId);
            if (k != null && Model.isClosed(k) && !chosen.contains(t.id)) continue;
            (chosen.contains(t.id) ? offered : rest).add(t);
        }
        offered.addAll(rest);
        LinearLayout box = Kit.column(c);
        box.setPadding(Ui.dp(c, 20), Ui.dp(c, 8), Ui.dp(c, 20), 0);
        EditText find = Kit.field(c);
        find.setHint(R.string.find_task);
        find.setSingleLine(true);
        box.addView(find, Kit.lp(Kit.MATCH, Kit.WRAP));
        LinearLayout list = Kit.column(c);
        box.addView(list);
        Runnable fill = () -> {
            list.removeAllViews();
            String needle = find.getText().toString().trim().toLowerCase(java.util.Locale.getDefault());
            int shown = 0;
            for (Model.Task t : offered) {
                if (!needle.isEmpty() && !t.title.toLowerCase(java.util.Locale.getDefault()).contains(needle)) continue;
                if (++shown > 150) break;
                CheckBox cbx = new CheckBox(c);
                cbx.setText(t.hasDue() ? t.title + "  ·  " + Ui.day(c, t.due) : t.title);
                cbx.setTextSize(16);
                cbx.setTextColor(c.getColor(R.color.text));
                cbx.setButtonTintList(android.content.res.ColorStateList.valueOf(c.getColor(R.color.primary)));
                cbx.setChecked(chosen.contains(t.id));
                cbx.setMinHeight(Ui.dp(c, 48));
                cbx.setOnCheckedChangeListener((b, on) -> {
                    if (on) chosen.add(t.id);
                    else chosen.remove(t.id);
                });
                list.addView(cbx);
            }
            if (shown == 0) {
                TextView none = Kit.text(c, c.getString(R.string.no_open_tasks), 14, R.color.text3);
                none.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 12));
                list.addView(none);
            }
        };
        find.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void afterTextChanged(android.text.Editable e) { fill.run(); }
        });
        fill.run();
        ScrollView scroll = new ScrollView(c);
        scroll.addView(box);
        BaseActivity.show(new AlertDialog.Builder(c).setTitle(R.string.waiting_on).setView(scroll)
                .setPositiveButton(R.string.done, (d, w) -> cb.on(chosen))
                .setNegativeButton(android.R.string.cancel, null));
    }

    // ---------------------------------------------------------------- dates and times

    /** Today, Tomorrow, This weekend, Next week, a date from the calendar, or No date. */
    static void date(Context c, long current, boolean allowNone, LongCallback cb) {
        LocalDate today = Ui.today();
        LocalDate weekend = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));
        LocalDate nextWeek = today.with(TemporalAdjusters.next(Ui.weekStart(c)));
        List<Option> opts = new ArrayList<>();
        final List<Long> days = new ArrayList<>();
        opts.add(new Option(c.getString(R.string.today), Ui.weekdayShort(today.getDayOfWeek()), 0, R.drawable.ic_today));
        days.add(today.toEpochDay());
        opts.add(new Option(c.getString(R.string.tomorrow), Ui.weekdayShort(today.plusDays(1).getDayOfWeek()), 0, R.drawable.ic_chevron_right));
        days.add(today.plusDays(1).toEpochDay());
        opts.add(new Option(c.getString(R.string.this_weekend), Ui.day(c, weekend.toEpochDay()), 0, R.drawable.ic_home));
        days.add(weekend.toEpochDay());
        opts.add(new Option(c.getString(R.string.next_week), Ui.day(c, nextWeek.toEpochDay()), 0, R.drawable.ic_forward));
        days.add(nextWeek.toEpochDay());
        opts.add(new Option(c.getString(R.string.pick_date), null, 0, R.drawable.ic_calendar));
        days.add(Long.MIN_VALUE);
        if (allowNone) {
            opts.add(new Option(c.getString(R.string.no_date), null, 0, R.drawable.ic_close));
            days.add(Model.NO_DATE);
        }
        int sel = current == Model.NO_DATE ? -1 : days.indexOf(current);
        choose(c, c.getString(R.string.due_date), opts, sel, i -> {
            long d = days.get(i);
            if (d == Long.MIN_VALUE) calendar(c, current == Model.NO_DATE ? today.toEpochDay() : current, cb);
            else cb.on(d);
        });
    }

    static void calendar(Context c, long day, LongCallback cb) {
        LocalDate d = LocalDate.ofEpochDay(day);
        DatePickerDialog dlg = new DatePickerDialog(c, (v, y, m, dd) -> cb.on(LocalDate.of(y, m + 1, dd).toEpochDay()),
                d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth());
        dlg.getDatePicker().setFirstDayOfWeek(Ui.weekStart(c) == DayOfWeek.SUNDAY ? java.util.Calendar.SUNDAY : java.util.Calendar.MONDAY);
        dlg.show();
    }

    static void time(Context c, int minute, Kit.IntCallback cb) {
        int m = minute >= 0 ? minute : 9 * 60;
        new TimePickerDialog(c, (v, h, mm) -> cb.on(h * 60 + mm), m / 60, m % 60, DateFormat.is24HourFormat(c)).show();
    }

    /** The reminder choices: offsets before the due time, or a set date and time. */
    static final int[] OFFSETS = {0, 10, 30, 60, 24 * 60};
    static final int[] OFFSET_NAMES = {R.string.remind_at_due, R.string.remind_10m, R.string.remind_30m, R.string.remind_1h,
            R.string.remind_1d};

    interface ReminderCallback {
        /** offset >= 0: minutes before due; offset -1: absolute time at (0 = none). */
        void on(int offset, long at);
    }

    static void reminder(Context c, Model.Task t, ReminderCallback cb) {
        List<Option> opts = new ArrayList<>();
        opts.add(new Option(c.getString(R.string.remind_none), null, 0, R.drawable.ic_close));
        for (int name : OFFSET_NAMES) {
            opts.add(new Option(c.getString(name), t.hasDue() ? null : c.getString(R.string.remind_needs_due), 0, R.drawable.ic_bell));
        }
        opts.add(new Option(c.getString(R.string.remind_custom), null, 0, R.drawable.ic_calendar));
        int sel = t.remindOffset >= 0 ? indexOf(OFFSETS, t.remindOffset) + 1 : t.remindAt > 0 ? opts.size() - 1 : 0;
        choose(c, c.getString(R.string.reminder), opts, sel, i -> {
            if (i == 0) cb.on(Model.REMIND_ABSOLUTE, 0);
            else if (i <= OFFSETS.length) {
                if (!t.hasDue()) {
                    Ui.toast(c, c.getString(R.string.remind_needs_due));
                    return;
                }
                cb.on(OFFSETS[i - 1], 0);
            } else {
                LocalDate start = t.remindAt > 0 ? Repo.dateTime(t.remindAt).toLocalDate()
                        : t.hasDue() ? LocalDate.ofEpochDay(t.due) : Ui.today();
                int minute = t.remindAt > 0 ? Repo.dateTime(t.remindAt).getHour() * 60 + Repo.dateTime(t.remindAt).getMinute()
                        : t.dueTime >= 0 ? t.dueTime : 9 * 60;
                calendar(c, start.toEpochDay(), day -> time(c, minute, m ->
                        cb.on(Model.REMIND_ABSOLUTE, Repo.millis(LocalDate.ofEpochDay(day), m))));
            }
        });
    }

    interface MinutesCallback { void on(List<Integer> minutes); }

    private static final int[] BEFORE = {0, 5, 10, 15, 30, 60, 2 * 60, 24 * 60, 2 * 24 * 60, 7 * 24 * 60};

    /** "1 day before", "At the due time". */
    static String before(Context c, int minutes) {
        return minutes == 0 ? c.getString(R.string.remind_at_due) : c.getString(R.string.x_before, span(c, minutes));
    }

    private static String span(Context c, int minutes) {
        int days = minutes / (24 * 60);
        return minutes >= 24 * 60 && minutes % (24 * 60) == 0 ? c.getResources().getQuantityString(R.plurals.n_days, days, days)
                : Ui.duration(c, minutes * 60L);
    }

    /** Several reminders before the due time. */
    static void moreReminders(Context c, List<Integer> current, MinutesCallback cb) {
        java.util.TreeSet<Integer> all = new java.util.TreeSet<>(current);
        for (int m : BEFORE) all.add(m);
        List<Integer> list = new ArrayList<>(all);
        String[] names = new String[list.size()];
        boolean[] on = new boolean[names.length];
        for (int i = 0; i < names.length; i++) {
            names[i] = before(c, list.get(i));
            on[i] = current.contains(list.get(i));
        }
        BaseActivity.show(new AlertDialog.Builder(c).setTitle(R.string.more_reminders)
                .setMultiChoiceItems(names, on, (d, i, checked) -> on[i] = checked)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    List<Integer> out = new ArrayList<>();
                    for (int i = 0; i < on.length; i++) if (on[i]) out.add(list.get(i));
                    cb.on(out);
                })
                .setNeutralButton(R.string.other_time, (d, w) -> minutes(c, c.getString(R.string.time_before_due), 0, m -> {
                    List<Integer> out = new ArrayList<>();
                    for (int i = 0; i < on.length; i++) if (on[i]) out.add(list.get(i));
                    if (m > 0 && !out.contains(m)) out.add(m);
                    cb.on(out);
                }))
                .setNegativeButton(android.R.string.cancel, null));
    }

    private static final int[] NAGS = {0, 5, 10, 15, 30, 60, 120};

    /** How often to remind again until it is done. */
    static void nag(Context c, int current, Kit.IntCallback cb) {
        List<Option> opts = new ArrayList<>();
        for (int m : NAGS) {
            opts.add(new Option(m == 0 ? c.getString(R.string.nag_off) : c.getString(R.string.nag_every, Ui.duration(c, m * 60L)), null, 0,
                    m == 0 ? R.drawable.ic_close : R.drawable.ic_history));
        }
        choose(c, c.getString(R.string.nag), opts, indexOf(NAGS, current), i -> cb.on(NAGS[i]));
    }

    /** A time to be reminded at: soon, this evening, tomorrow morning, or any date and time. 0 for none. */
    static void moment(Context c, CharSequence title, long current, LongCallback cb) {
        LocalDateTime now = LocalDateTime.now();
        List<Option> opts = new ArrayList<>();
        List<LocalDateTime> at = new ArrayList<>();
        at.add(now.plusHours(1));
        opts.add(new Option(c.getString(R.string.in_one_hour), null, 0, R.drawable.ic_timer));
        for (int h : new int[]{17, 20}) {
            LocalDateTime t = now.toLocalDate().atTime(h, 0);
            if (t.isAfter(now.plusMinutes(30))) {
                at.add(t);
                opts.add(new Option(c.getString(R.string.today_at), null, 0, R.drawable.ic_today));
            }
        }
        at.add(now.toLocalDate().plusDays(1).atTime(9, 0));
        opts.add(new Option(c.getString(R.string.tomorrow_morning), null, 0, R.drawable.ic_bell));
        for (int i = 0; i < opts.size(); i++) {
            opts.set(i, new Option(opts.get(i).label, Ui.time(c, at.get(i).getHour() * 60 + at.get(i).getMinute()), 0, opts.get(i).icon));
        }
        final int pick = opts.size();
        opts.add(new Option(c.getString(R.string.remind_custom), current > 0 ? Ui.dateTime(c, current) : null, 0, R.drawable.ic_calendar));
        if (current > 0) opts.add(new Option(c.getString(R.string.no_reminder), null, 0, R.drawable.ic_close));
        choose(c, title, opts, -1, i -> {
            if (i < pick) {
                cb.on(Repo.millis(at.get(i).toLocalDate(), at.get(i).getHour() * 60 + at.get(i).getMinute()));
            } else if (i > pick) {
                cb.on(0);
            } else {
                LocalDateTime start = current > System.currentTimeMillis() ? Repo.dateTime(current) : now.plusHours(1);
                calendar(c, start.toLocalDate().toEpochDay(), day -> time(c, start.getHour() * 60 + start.getMinute(), m -> {
                    long millis = Repo.millis(LocalDate.ofEpochDay(day), m);
                    if (millis <= System.currentTimeMillis()) Ui.toast(c, c.getString(R.string.time_is_past));
                    else cb.on(millis);
                }));
            }
        });
    }

    /** One of the app's colours, or none (0). */
    static void color(Context c, CharSequence title, int current, Kit.IntCallback cb) {
        LinearLayout box = Kit.column(c);
        box.setPadding(Ui.dp(c, 20), Ui.dp(c, 12), Ui.dp(c, 20), 0);
        final AlertDialog[] d = new AlertDialog[1];
        box.addView(palette(c, current, color -> {
            d[0].dismiss();
            cb.on(color);
        }));
        d[0] = BaseActivity.show(new AlertDialog.Builder(c).setTitle(title).setView(box)
                .setNeutralButton(R.string.no_color, (x, w) -> cb.on(0))
                .setNegativeButton(android.R.string.cancel, null));
    }

    /** One of the names in use, a new one, or none (""). */
    static void name(Context c, CharSequence title, List<String> names, String current, int newLabel, int noneLabel, int icon,
                     TextCallback cb) {
        List<Option> opts = new ArrayList<>();
        for (String n : names) opts.add(new Option(n, null, 0, icon));
        opts.add(new Option(c.getString(newLabel), null, 0, R.drawable.ic_add));
        if (!current.isEmpty()) opts.add(new Option(c.getString(noneLabel), null, 0, R.drawable.ic_close));
        choose(c, title, opts, names.indexOf(current), i -> {
            if (i < names.size()) cb.on(names.get(i));
            else if (i > names.size()) cb.on("");
            else text(c, c.getString(newLabel), "", R.string.name, false, s -> {
                if (!s.isEmpty()) cb.on(s);
            });
        });
    }

    private static int indexOf(int[] a, int v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return -1;
    }

    // ---------------------------------------------------------------- repeat

    static void repeat(Context c, String current, long due, TextCallback cb) {
        LocalDate base = due == Model.NO_DATE ? Ui.today() : LocalDate.ofEpochDay(due);
        int dowBit = 1 << (base.getDayOfWeek().getValue() - 1);
        String[] presets = {"", Recurrence.daily(1), Recurrence.weekly(1, Recurrence.WEEKDAYS), Recurrence.weekly(1, dowBit),
                Recurrence.weekly(2, dowBit), Recurrence.monthly(1, base.getDayOfMonth()), Recurrence.yearly(1)};
        List<Option> opts = new ArrayList<>();
        int sel = -1;
        for (int i = 0; i < presets.length; i++) {
            opts.add(new Option(Ui.repeat(c, presets[i]), null, 0, i == 0 ? R.drawable.ic_close : R.drawable.ic_repeat));
            if (presets[i].equals(current == null ? "" : current)) sel = i;
        }
        opts.add(new Option(c.getString(R.string.repeat_custom), sel < 0 && current != null && !current.isEmpty()
                ? Ui.repeat(c, current) : null, 0, R.drawable.ic_settings));
        if (sel < 0 && current != null && !current.isEmpty()) sel = opts.size() - 1;
        choose(c, c.getString(R.string.repeat), opts, sel, i -> {
            if (i < presets.length) cb.on(presets[i]);
            else customRepeat(c, current, base, cb);
        });
    }

    private static void customRepeat(Context c, String current, LocalDate base, TextCallback cb) {
        Recurrence.Rule r = Recurrence.parse(current);
        if (r == null) r = new Recurrence.Rule(Recurrence.WEEKLY, 1, 1 << (base.getDayOfWeek().getValue() - 1), false);
        final Recurrence.Rule rule = r;
        LinearLayout box = Kit.column(c);
        box.setPadding(Ui.dp(c, 20), Ui.dp(c, 8), Ui.dp(c, 20), 0);
        box.addView(Kit.label(c, c.getString(R.string.repeat_every)));
        EditText n = Kit.field(c);
        n.setInputType(InputType.TYPE_CLASS_NUMBER);
        n.setText(String.valueOf(rule.interval));
        n.setSelectAllOnFocus(true);
        box.addView(n);
        box.addView(Kit.space(c, 10));
        char[] units = {Recurrence.DAILY, Recurrence.WEEKLY, Recurrence.MONTHLY, Recurrence.YEARLY};
        String[] unitNames = {c.getString(R.string.unit_days), c.getString(R.string.unit_weeks), c.getString(R.string.unit_months),
                c.getString(R.string.unit_years)};
        int unitIndex = 0;
        for (int i = 0; i < units.length; i++) if (units[i] == rule.unit) unitIndex = i;
        final int[] mask = {rule.unit == Recurrence.WEEKLY ? rule.extra : 1 << (base.getDayOfWeek().getValue() - 1)};
        LinearLayout days = Kit.row(c);
        DayOfWeek first = Ui.weekStart(c);
        for (int k = 0; k < 7; k++) {
            DayOfWeek d = first.plus(k);
            int bit = 1 << (d.getValue() - 1);
            TextView t = Kit.bold(c, Ui.weekdayNarrow(d), 14, R.color.text2);
            t.setGravity(Gravity.CENTER);
            t.setBackgroundResource(R.drawable.bg_toggle);
            t.setContentDescription(d.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()));
            Runnable paint = () -> {
                boolean on = (mask[0] & bit) != 0;
                t.setSelected(on);
                t.setTextColor(c.getColor(on ? R.color.on_primary : R.color.text2));
            };
            paint.run();
            t.setOnClickListener(v -> {
                mask[0] ^= bit;
                paint.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(c, 40), 1);
            lp.setMargins(Ui.dp(c, 2), 0, Ui.dp(c, 2), 0);
            days.addView(t, lp);
        }
        final char[] unit = {rule.unit};
        days.setVisibility(rule.unit == Recurrence.WEEKLY ? View.VISIBLE : View.GONE);
        box.addView(Kit.segmented(c, unitNames, unitIndex, i -> {
            unit[0] = units[i];
            days.setVisibility(unit[0] == Recurrence.WEEKLY ? View.VISIBLE : View.GONE);
        }));
        box.addView(Kit.space(c, 12));
        box.addView(days);
        final boolean[] after = {rule.after};
        box.addView(Kit.switchRow(c, c.getString(R.string.repeat_after_title), c.getString(R.string.repeat_after_sub),
                rule.after, on -> after[0] = on));
        BaseActivity.show(new AlertDialog.Builder(c).setTitle(R.string.repeat_custom).setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    int interval;
                    try {
                        interval = Math.max(1, Math.min(999, Integer.parseInt(n.getText().toString().trim())));
                    } catch (NumberFormatException e) {
                        interval = 1;
                    }
                    int extra = unit[0] == Recurrence.WEEKLY ? mask[0] : unit[0] == Recurrence.MONTHLY ? base.getDayOfMonth() : 0;
                    cb.on(new Recurrence.Rule(unit[0], interval, extra, after[0]).toString());
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    // ---------------------------------------------------------------- text, numbers, colours

    static AlertDialog text(Context c, CharSequence title, String initial, int hint, boolean multiline, TextCallback cb) {
        LinearLayout box = Kit.column(c);
        box.setPadding(Ui.dp(c, 20), Ui.dp(c, 8), Ui.dp(c, 20), 0);
        EditText e = Kit.field(c);
        if (hint != 0) e.setHint(hint);
        e.setText(initial);
        if (multiline) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setMinLines(3);
            e.setGravity(Gravity.TOP | Gravity.START);
        } else {
            e.setSingleLine(true);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        }
        e.setSelection(e.getText().length());
        box.addView(e);
        AlertDialog d = BaseActivity.show(new AlertDialog.Builder(c).setTitle(title).setView(box)
                .setPositiveButton(android.R.string.ok, (dd, w) -> cb.on(e.getText().toString().trim()))
                .setNegativeButton(android.R.string.cancel, null));
        e.requestFocus();
        if (d.getWindow() != null) {
            d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        return d;
    }

    /** Minutes: chips for common lengths, or typed hours and minutes. */
    static void minutes(Context c, CharSequence title, int current, Kit.IntCallback cb) {
        LinearLayout box = Kit.column(c);
        box.setPadding(Ui.dp(c, 20), Ui.dp(c, 8), Ui.dp(c, 20), 0);
        LinearLayout fields = Kit.row(c);
        EditText h = Kit.field(c), m = Kit.field(c);
        h.setInputType(InputType.TYPE_CLASS_NUMBER);
        m.setInputType(InputType.TYPE_CLASS_NUMBER);
        h.setHint(R.string.hours);
        m.setHint(R.string.minutes);
        if (current > 0) {
            h.setText(String.valueOf(current / 60));
            m.setText(String.valueOf(current % 60));
        }
        fields.addView(h, Kit.weight(1));
        fields.addView(Kit.hspace(c, 10));
        fields.addView(m, Kit.weight(1));
        box.addView(fields);
        FlowLayout chips = Kit.flow(c);
        chips.setPadding(0, Ui.dp(c, 12), 0, 0);
        int[] presets = {15, 30, 45, 60, 90, 120, 180, 240, 480};
        for (int p : presets) {
            chips.addView(Kit.chip(c, Ui.duration(c, p * 60L), p == current, v -> {
                h.setText(String.valueOf(p / 60));
                m.setText(String.valueOf(p % 60));
            }));
        }
        box.addView(chips);
        BaseActivity.show(new AlertDialog.Builder(c).setTitle(title).setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> cb.on(Math.max(0, num(h) * 60 + num(m))))
                .setNeutralButton(R.string.clear, (d, w) -> cb.on(0))
                .setNegativeButton(android.R.string.cancel, null));
    }

    private static int num(EditText e) {
        try {
            return Math.min(100000, Integer.parseInt(e.getText().toString().trim()));
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    static View swatch(Context c, int color, boolean selected, View.OnClickListener l) {
        View v = new View(c);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(Appearance.ink(color));
        if (selected) d.setStroke(Ui.dp(c, 3), c.getColor(R.color.text));
        v.setBackground(d);
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 36), Ui.dp(c, 36)));
        v.setOnClickListener(l);
        v.setContentDescription(c.getString(R.string.color_n, Integer.toHexString(color & 0xFFFFFF).toUpperCase(java.util.Locale.ROOT)));
        return v;
    }

    /** A palette to choose a colour from (in a form). */
    static FlowLayout palette(Context c, int current, Kit.IntCallback cb) {
        FlowLayout f = Kit.flow(c);
        f.gap = Ui.dp(c, 10);
        final int[] chosen = {current};
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            f.removeAllViews();
            for (int col : Ui.PALETTE) {
                f.addView(swatch(c, col, col == chosen[0], v -> {
                    chosen[0] = col;
                    cb.on(col);
                    fill[0].run();
                }));
            }
        };
        fill[0].run();
        return f;
    }

    // ---------------------------------------------------------------- forms for statuses, projects, tags

    static void editStatus(Context c, Repo repo, Model.Status existing, Runnable done) {
        Model.Status s = existing != null ? existing : new Model.Status(0, "", Ui.PALETTE[repo.statuses().size() % Ui.PALETTE.length],
                Model.KIND_ACTIVE, 0);
        LinearLayout box = Kit.column(c);
        box.setPadding(Ui.dp(c, 20), Ui.dp(c, 8), Ui.dp(c, 20), 0);
        EditText name = Kit.field(c);
        name.setHint(R.string.name);
        name.setSingleLine(true);
        name.setText(s.name);
        box.addView(name);
        box.addView(Kit.label(c, c.getString(R.string.counts_as)));
        final int[] kind = {s.kind};
        String[] kinds = new String[Model.KIND_COUNT];
        for (int i = 0; i < kinds.length; i++) kinds[i] = Ui.kind(c, i);
        Spinnerish.add(c, box, kinds, s.kind, i -> kind[0] = i);
        TextView hint = Kit.text(c, c.getString(R.string.counts_as_hint), 13, R.color.text3);
        hint.setPadding(0, Ui.dp(c, 6), 0, 0);
        box.addView(hint);
        box.addView(Kit.label(c, c.getString(R.string.color)));
        final int[] color = {s.color};
        box.addView(palette(c, s.color, col -> color[0] = col));
        ScrollView scroll = new ScrollView(c);
        scroll.addView(box);
        BaseActivity.show(new AlertDialog.Builder(c).setTitle(existing == null ? R.string.new_status : R.string.edit_status)
                .setView(scroll)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String n = name.getText().toString().trim();
                    if (n.isEmpty()) return;
                    if (existing != null && s.kind != kind[0] && !repo.canDeleteStatus(s.id)) {
                        // the last To do or Done status must keep its meaning
                        Ui.toast(c, c.getString(R.string.status_kind_locked));
                        kind[0] = s.kind;
                    }
                    s.name = n;
                    s.kind = kind[0];
                    s.color = color[0];
                    repo.saveStatus(s);
                    if (done != null) done.run();
                })
                .setNegativeButton(android.R.string.cancel, null));
        name.requestFocus();
    }

    static final String[] EMOJIS = {"📁", "🏠", "💼", "📚", "🛒", "💪", "🎯", "💡", "🧪", "✈️", "🎨", "💰", "❤️", "🌱",
            "🎓", "🔧", "📝", "🎵", "⚽", "🧘"};

    static void editProject(Context c, Repo repo, Model.Project existing, Runnable done) {
        Model.Project p = existing;
        if (p == null) {
            p = new Model.Project();
            p.color = Ui.PALETTE[(repo.projects().size() + 1) % Ui.PALETTE.length];
            p.emoji = "📁";
        }
        final Model.Project proj = p;
        LinearLayout box = Kit.column(c);
        box.setPadding(Ui.dp(c, 20), Ui.dp(c, 8), Ui.dp(c, 20), 0);
        EditText name = Kit.field(c);
        name.setHint(R.string.name);
        name.setSingleLine(true);
        name.setText(proj.name);
        box.addView(name);
        box.addView(Kit.label(c, c.getString(R.string.icon)));
        FlowLayout emojis = Kit.flow(c);
        final String[] emoji = {proj.emoji};
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            emojis.removeAllViews();
            for (String e : EMOJIS) {
                TextView t = Kit.chip(c, e, e.equals(emoji[0]), v -> {
                    emoji[0] = e;
                    fill[0].run();
                });
                t.setTextSize(18);
                t.setPadding(Ui.dp(c, 10), 0, Ui.dp(c, 10), 0);
                emojis.addView(t);
            }
        };
        fill[0].run();
        box.addView(emojis);
        box.addView(Kit.label(c, c.getString(R.string.color)));
        final int[] color = {proj.color};
        box.addView(palette(c, proj.color, col -> color[0] = col));
        final boolean[] archived = {proj.archived};
        if (existing != null) {
            box.addView(Kit.switchRow(c, c.getString(R.string.archived), c.getString(R.string.archived_sub), proj.archived,
                    on -> archived[0] = on));
        }
        ScrollView scroll = new ScrollView(c);
        scroll.addView(box);
        BaseActivity.show(new AlertDialog.Builder(c).setTitle(existing == null ? R.string.new_project : R.string.edit_project)
                .setView(scroll)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String n = name.getText().toString().trim();
                    if (n.isEmpty()) return;
                    proj.name = n;
                    proj.emoji = emoji[0];
                    proj.color = color[0];
                    proj.archived = archived[0];
                    repo.saveProject(proj);
                    if (done != null) done.run();
                })
                .setNegativeButton(android.R.string.cancel, null));
        name.requestFocus();
    }

    static void editTag(Context c, Repo repo, Model.Tag existing, Runnable done) {
        Model.Tag t = existing;
        if (t == null) {
            t = new Model.Tag();
            t.color = Ui.PALETTE[repo.tags().size() % Ui.PALETTE.length];
        }
        final Model.Tag tag = t;
        LinearLayout box = Kit.column(c);
        box.setPadding(Ui.dp(c, 20), Ui.dp(c, 8), Ui.dp(c, 20), 0);
        EditText name = Kit.field(c);
        name.setHint(R.string.name);
        name.setSingleLine(true);
        name.setText(tag.name);
        box.addView(name);
        box.addView(Kit.label(c, c.getString(R.string.color)));
        final int[] color = {tag.color};
        box.addView(palette(c, tag.color, col -> color[0] = col));
        BaseActivity.show(new AlertDialog.Builder(c).setTitle(existing == null ? R.string.new_tag : R.string.edit_tag)
                .setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String n = name.getText().toString().trim().replaceAll("^#+", "");
                    if (n.isEmpty()) return;
                    tag.name = n;
                    tag.color = color[0];
                    repo.saveTag(tag);
                    if (done != null) done.run();
                })
                .setNegativeButton(android.R.string.cancel, null));
        name.requestFocus();
    }

    /** A column of toggle rows for a short list of choices (in forms, where a dialog on a dialog would be clumsy). */
    static final class Spinnerish {
        private Spinnerish() {}

        static void add(Context c, LinearLayout parent, String[] labels, int selected, Kit.IntCallback cb) {
            FlowLayout f = Kit.flow(c);
            final int[] sel = {selected};
            Runnable[] fill = new Runnable[1];
            fill[0] = () -> {
                f.removeAllViews();
                for (int i = 0; i < labels.length; i++) {
                    final int idx = i;
                    f.addView(Kit.chip(c, labels[i], i == sel[0], v -> {
                        sel[0] = idx;
                        cb.on(idx);
                        fill[0].run();
                    }));
                }
            };
            fill[0].run();
            parent.addView(f);
        }
    }
}
