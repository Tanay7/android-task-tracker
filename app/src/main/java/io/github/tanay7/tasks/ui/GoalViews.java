package io.github.tanay7.tasks.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;

/** Choosing a goal for a task, a goal's card, and the form to change one. */
final class GoalViews {

    private GoalViews() {}

    static final String[] EMOJIS = {"🎯", "🏆", "🎓", "💼", "🏠", "✈️", "💰", "💪", "🏃", "📖", "🗣️", "🎨", "🎸", "🚗", "❤️", "🌱",
            "🚀", "🧩"};

    /** None, one of the open goals, or a new one. */
    static void choose(Context c, Repo repo, long current, Pickers.LongCallback cb) {
        List<Pickers.Option> opts = new ArrayList<>();
        List<Long> ids = new ArrayList<>();
        opts.add(new Pickers.Option(c.getString(R.string.none), null, 0, R.drawable.ic_target));
        ids.add(0L);
        int sel = current == 0 ? 0 : -1;
        for (Model.Goal g : repo.goals().all()) {
            if (g.doneAt > 0 && g.id != current) continue;
            opts.add(new Pickers.Option((g.emoji + "  " + g.name).trim(), progress(c, g), g.color, 0));
            ids.add(g.id);
            if (g.id == current) sel = ids.size() - 1;
        }
        opts.add(new Pickers.Option(c.getString(R.string.new_goal), null, 0, R.drawable.ic_add));
        Pickers.choose(c, c.getString(R.string.goal), opts, sel, i -> {
            if (i < ids.size()) cb.on(ids.get(i));
            else edit(c, repo, null, cb);
        });
    }

    /** "3 of 8 tasks done · 12 days left". */
    static String progress(Context c, Model.Goal g) {
        String s = g.total == 0 ? c.getString(R.string.no_tasks_yet) : c.getString(R.string.n_of_m_tasks, g.done, g.total);
        if (g.doneAt > 0) {
            return c.getString(R.string.goal_reached_on, Ui.day(c, java.time.Instant.ofEpochMilli(g.doneAt)
                    .atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()));
        }
        if (g.target == Model.NO_DATE) return s;
        int days = (int) (g.target - Ui.today().toEpochDay());
        return s + " · " + (days == 0 ? c.getString(R.string.today) : days < 0
                ? c.getResources().getQuantityString(R.plurals.days_late, -days, -days)
                : c.getResources().getQuantityString(R.plurals.days_left, days, days));
    }

    static LinearLayout card(Context c, Model.Goal g, Runnable open) {
        LinearLayout card = Kit.card(c);
        LinearLayout row = Kit.row(c);
        row.addView(Kit.emoji(c, g.emoji, g.color, 42));
        row.addView(Kit.hspace(c, 12));
        LinearLayout words = Kit.column(c);
        words.addView(Kit.lines(Kit.bold(c, g.name, 16, R.color.text), 2));
        words.addView(Kit.lines(Kit.text(c, progress(c, g), 13, g.doneAt == 0 && g.target != Model.NO_DATE
                && g.target < Ui.today().toEpochDay() ? R.color.danger : R.color.text2), 2));
        row.addView(words, Kit.weight(1));
        row.addView(Kit.bold(c, Ui.percent(g.progress()), 16, R.color.text2));
        card.addView(row);
        LinearLayout.LayoutParams bar = Kit.lp(Kit.MATCH, Ui.dp(c, 8));
        bar.topMargin = Ui.dp(c, 12);
        card.addView(ProgressView.of(c, g.progress(), Appearance.ink(g.color), 8), bar);
        Kit.tappableCard(card, v -> open.run());
        return card;
    }

    static void edit(Context c, Repo repo, Model.Goal existing, Pickers.LongCallback done) {
        Model.Goal g = new Model.Goal();
        if (existing != null) {
            g.id = existing.id;
            g.name = existing.name;
            g.emoji = existing.emoji;
            g.color = existing.color;
            g.target = existing.target;
            g.notes = existing.notes;
            g.doneAt = existing.doneAt;
            g.created = existing.created;
        } else {
            g.emoji = EMOJIS[0];
            g.color = Ui.PALETTE[(repo.goals().all().size() * 4 + 1) % Ui.PALETTE.length];
        }
        LinearLayout box = Kit.column(c);
        box.setPadding(Ui.dp(c, 20), Ui.dp(c, 8), Ui.dp(c, 20), 0);
        EditText name = Kit.field(c);
        name.setHint(R.string.goal_hint);
        name.setSingleLine(true);
        name.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setText(g.name);
        box.addView(name);
        EditText notes = Kit.field(c);
        notes.setHint(R.string.goal_why);
        notes.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        notes.setMaxLines(5);
        notes.setText(g.notes);
        LinearLayout.LayoutParams np = Kit.lp(Kit.MATCH, Kit.WRAP);
        np.topMargin = Ui.dp(c, 10);
        box.addView(notes, np);
        LinearLayout date = Kit.column(c);
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            date.removeAllViews();
            LinearLayout r = Kit.listRow(c, null, c.getString(R.string.target_date), null,
                    g.target == Model.NO_DATE ? c.getString(R.string.none) : Ui.day(c, g.target));
            Kit.clickable(r, v -> Pickers.date(c, g.target, true, d -> {
                g.target = d;
                fill[0].run();
            }));
            date.addView(r);
        };
        fill[0].run();
        box.addView(date);
        box.addView(Kit.label(c, c.getString(R.string.icon)));
        box.addView(HabitViews.emojis(c, EMOJIS, g.emoji, e -> g.emoji = e));
        box.addView(Kit.label(c, c.getString(R.string.color)));
        box.addView(Pickers.palette(c, g.color, col -> g.color = col));
        ScrollView scroll = new ScrollView(c);
        scroll.addView(box);
        BaseActivity.show(new AlertDialog.Builder(c).setTitle(existing == null ? R.string.new_goal : R.string.edit_goal).setView(scroll)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String n = name.getText().toString().trim();
                    if (n.isEmpty()) return;
                    g.name = n;
                    g.notes = notes.getText().toString().trim();
                    long id = repo.goals().save(g);
                    if (done != null) done.on(id);
                })
                .setNegativeButton(android.R.string.cancel, null));
        if (existing == null) name.requestFocus();
    }
}
