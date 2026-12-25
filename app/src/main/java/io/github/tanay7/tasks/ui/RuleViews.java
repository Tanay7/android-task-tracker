package io.github.tanay7.tasks.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.data.Rules;

/** Automatic rules in words, and the form to put one together. */
final class RuleViews {

    private RuleViews() {}

    private static long number(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String gone(Context c) {
        return c.getString(R.string.rule_gone);
    }

    /** "has the tag #urgent" */
    static String when(Context c, Repo repo, Rules.Rule r) {
        long n = number(r.condValue);
        switch (r.cond) {
            case Rules.IF_TAG:
                return c.getString(R.string.if_tag, repo.tag(n) == null ? gone(c) : "#" + repo.tag(n).name);
            case Rules.IF_PROJECT:
                return c.getString(R.string.if_project, repo.project(n) == null ? gone(c) : repo.project(n).name);
            case Rules.IF_PRIORITY:
                return c.getString(n >= Model.P_URGENT ? R.string.if_priority_is : R.string.if_priority, Ui.priority(c, (int) Math.max(0, Math.min(n, Model.P_URGENT))));
            case Rules.IF_TITLE:
                return c.getString(R.string.if_title, r.condValue);
            default:
                return c.getString(R.string.if_status, status(c, repo, n));
        }
    }

    private static String status(Context c, Repo repo, long id) {
        for (Model.Status s : repo.statuses()) if (s.id == id) return s.name;
        return gone(c);
    }

    /** "set the priority to High" */
    static String then(Context c, Repo repo, Rules.Rule r) {
        long n = number(r.actValue);
        switch (r.act) {
            case Rules.THEN_PRIORITY:
                return c.getString(R.string.then_priority, Ui.priority(c, (int) Math.max(0, Math.min(n, Model.P_URGENT))));
            case Rules.THEN_TAG:
                return c.getString(R.string.then_tag, repo.tag(n) == null ? gone(c) : "#" + repo.tag(n).name);
            case Rules.THEN_PROJECT:
                return c.getString(R.string.then_project, repo.project(n) == null ? gone(c) : repo.project(n).name);
            case Rules.THEN_DUE:
                return n <= 1 ? c.getString(R.string.then_due, c.getString(n == 1 ? R.string.tomorrow : R.string.today))
                        : c.getResources().getQuantityString(R.plurals.then_due_in, (int) n, (int) n);
            case Rules.THEN_PIN:
                return c.getString(R.string.then_pin);
            case Rules.THEN_REMIND:
                return n <= 0 ? c.getString(R.string.then_remind) : c.getString(R.string.then_remind_before, Pickers.before(c, (int) n));
            case Rules.THEN_ALARM:
                return c.getString(R.string.then_alarm);
            default:
                return c.getString(R.string.then_status, status(c, repo, n));
        }
    }

    static void edit(BaseActivity a, Repo repo, Rules.Rule existing) {
        Rules.Rule r = new Rules.Rule();
        boolean[] set = {existing != null, existing != null};
        if (existing != null) {
            r.id = existing.id;
            r.cond = existing.cond;
            r.condValue = existing.condValue;
            r.act = existing.act;
            r.actValue = existing.actValue;
            r.enabled = existing.enabled;
        }
        LinearLayout box = Kit.column(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        AlertDialog[] dialog = new AlertDialog[1];
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            box.removeAllViews();
            box.addView(Kit.label(a, a.getString(R.string.rule_when)));
            box.addView(part(a, set[0] ? when(a, repo, r) : a.getString(R.string.rule_choose), set[0], () -> condition(a, repo, r, () -> {
                set[0] = true;
                fill[0].run();
            })));
            box.addView(Kit.label(a, a.getString(R.string.rule_then)));
            box.addView(part(a, set[1] ? then(a, repo, r) : a.getString(R.string.rule_choose), set[1], () -> action(a, repo, r, () -> {
                set[1] = true;
                fill[0].run();
            })));
            if (dialog[0] != null) dialog[0].getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(set[0] && set[1]);
        };
        fill[0].run();
        dialog[0] = BaseActivity.show(new AlertDialog.Builder(a).setTitle(existing == null ? R.string.new_rule : R.string.edit_rule).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    if (set[0] && set[1]) repo.rules().save(r);
                })
                .setNegativeButton(android.R.string.cancel, null));
        dialog[0].getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(set[0] && set[1]);
    }

    private static LinearLayout part(Context c, String text, boolean set, Runnable choose) {
        LinearLayout row = Kit.row(c);
        row.setMinimumHeight(Ui.dp(c, 52));
        row.setPadding(Ui.dp(c, 14), Ui.dp(c, 8), Ui.dp(c, 10), Ui.dp(c, 8));
        row.addView(Kit.text(c, text, 16, set ? R.color.text : R.color.text3), Kit.weight(1));
        row.addView(Kit.vector(c, R.drawable.ic_expand, c.getColor(R.color.text3), 20));
        Kit.clickable(row, v -> choose.run());
        row.setBackgroundResource(R.drawable.bg_field);
        return row;
    }

    private static void list(Context c, int title, int[] names, int[] icons, Kit.IntCallback cb) {
        List<Pickers.Option> opts = new ArrayList<>();
        for (int i = 0; i < names.length; i++) opts.add(new Pickers.Option(c.getString(names[i]), null, c.getColor(R.color.primary), icons[i]));
        Pickers.choose(c, c.getString(title), opts, -1, cb);
    }

    private static void condition(BaseActivity a, Repo repo, Rules.Rule r, Runnable done) {
        list(a, R.string.rule_when, new int[]{R.string.has_a_tag, R.string.is_in_project, R.string.has_priority, R.string.title_has, R.string.gets_status},
                new int[]{R.drawable.ic_tag, R.drawable.ic_folder, R.drawable.ic_flag, R.drawable.ic_font, R.drawable.ic_board}, i -> {
                    Pickers.TextCallback value = v -> {
                        if (v.isEmpty()) return;
                        r.cond = i;
                        r.condValue = v;
                        done.run();
                    };
                    switch (i) {
                        case Rules.IF_TAG: tag(a, repo, value); break;
                        case Rules.IF_PROJECT: project(a, repo, value); break;
                        case Rules.IF_PRIORITY: Pickers.priority(a, -1, p -> value.on(p > 0 ? String.valueOf(p) : "")); break;
                        case Rules.IF_TITLE: Pickers.text(a, a.getString(R.string.title_has), r.cond == i ? r.condValue : "", R.string.title_has_hint, false, value); break;
                        default: Pickers.status(a, repo, 0, id -> value.on(String.valueOf(id))); break;
                    }
                });
    }

    private static void action(BaseActivity a, Repo repo, Rules.Rule r, Runnable done) {
        list(a, R.string.rule_then, new int[]{R.string.set_priority, R.string.add_a_tag, R.string.put_in_project, R.string.set_due, R.string.pin_it,
                        R.string.remind_me, R.string.alarm_style, R.string.set_status},
                new int[]{R.drawable.ic_flag, R.drawable.ic_tag, R.drawable.ic_folder, R.drawable.ic_calendar, R.drawable.ic_pin, R.drawable.ic_bell,
                        R.drawable.ic_alarm, R.drawable.ic_board}, i -> {
                    Pickers.TextCallback value = v -> {
                        if (v.isEmpty()) return;
                        r.act = i;
                        r.actValue = v;
                        done.run();
                    };
                    switch (i) {
                        case Rules.THEN_PRIORITY: Pickers.priority(a, -1, p -> value.on(p > 0 ? String.valueOf(p) : "")); break;
                        case Rules.THEN_TAG: tag(a, repo, value); break;
                        case Rules.THEN_PROJECT: project(a, repo, value); break;
                        case Rules.THEN_DUE: number(a, R.string.set_due, new int[]{0, 1, 2, 3, 7, 14, 30}, n -> n == 0 ? a.getString(R.string.today)
                                : n == 1 ? a.getString(R.string.tomorrow) : a.getResources().getQuantityString(R.plurals.in_n_days, n, n), value); break;
                        case Rules.THEN_REMIND: number(a, R.string.remind_me, new int[]{0, 10, 30, 60, 24 * 60}, n -> n == 0
                                ? a.getString(R.string.remind_at_due) : Pickers.before(a, n), value); break;
                        case Rules.THEN_STATUS: Pickers.status(a, repo, 0, id -> value.on(String.valueOf(id))); break;
                        default: value.on("1"); break;
                    }
                });
    }

    private interface Name { String of(int n); }

    private static void number(Context c, int title, int[] numbers, Name name, Pickers.TextCallback cb) {
        List<Pickers.Option> opts = new ArrayList<>();
        for (int n : numbers) opts.add(new Pickers.Option(name.of(n), null, 0, 0));
        Pickers.choose(c, c.getString(title), opts, -1, i -> cb.on(String.valueOf(numbers[i])));
    }

    private static void tag(BaseActivity a, Repo repo, Pickers.TextCallback cb) {
        List<Pickers.Option> opts = new ArrayList<>();
        List<Model.Tag> tags = repo.tags();
        for (Model.Tag t : tags) opts.add(new Pickers.Option("#" + t.name, null, t.color, 0));
        opts.add(new Pickers.Option(a.getString(R.string.new_tag), null, 0, R.drawable.ic_add));
        Pickers.choose(a, a.getString(R.string.tag), opts, -1, i -> {
            if (i < tags.size()) cb.on(String.valueOf(tags.get(i).id));
            else Pickers.text(a, a.getString(R.string.new_tag), "", R.string.name, false, n -> {
                String name = n.replace("#", "").trim();
                if (!name.isEmpty()) cb.on(String.valueOf(repo.tagId(name, Ui.PALETTE[(tags.size() * 5 + 3) % Ui.PALETTE.length])));
            });
        });
    }

    private static void project(BaseActivity a, Repo repo, Pickers.TextCallback cb) {
        Pickers.project(a, repo, -1, id -> {
            if (id > 0) cb.on(String.valueOf(id));
        });
    }
}
