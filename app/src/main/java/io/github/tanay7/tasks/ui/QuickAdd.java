package io.github.tanay7.tasks.ui;

import android.app.AlertDialog;
import android.content.Intent;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.QuickParse;
import io.github.tanay7.tasks.data.Repo;

/** Add a task in one line ("Call Sam tomorrow 5pm !high #phone +Work"), with a preview of what was understood. */
final class QuickAdd {

    private QuickAdd() {}

    /** What a new task starts with, from the page it is added on. */
    static final class Defaults {
        long due = Model.NO_DATE;
        long project;
        long status;
        long tag = -1;
        int priority = -1;

        void put(Intent i) {
            i.putExtra(TaskActivity.EXTRA_DUE, due);
            i.putExtra(TaskActivity.EXTRA_PROJECT, project);
            i.putExtra(TaskActivity.EXTRA_STATUS, status);
            if (tag > 0) i.putExtra(TaskActivity.EXTRA_TAGS, new long[]{tag});
            i.putExtra(TaskActivity.EXTRA_PRIORITY, priority);
        }
    }

    static void show(MainActivity a, Repo repo, Defaults given) {
        final Defaults d = given != null ? given : new Defaults();
        LinearLayout box = Kit.column(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        EditText e = Kit.field(a);
        e.setHint(R.string.quick_add_hint);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setSingleLine(true);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        box.addView(e);
        FlowLayout preview = Kit.flow(a);
        preview.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 2));
        box.addView(preview);
        TextView help = Kit.text(a, a.getString(R.string.quick_add_help), 12, R.color.text3);
        help.setPadding(0, Ui.dp(a, 8), 0, 0);
        box.addView(help);
        Runnable update = () -> fillPreview(a, repo, preview, e.getText().toString(), d);
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                update.run();
            }
        });
        update.run();
        AlertDialog dialog = BaseActivity.show(new AlertDialog.Builder(a).setTitle(R.string.new_task).setView(box)
                .setPositiveButton(R.string.add, (dd, w) -> add(a, repo, e.getText().toString(), d))
                .setNeutralButton(R.string.details, (dd, w) -> details(a, repo, e.getText().toString(), d))
                .setNegativeButton(android.R.string.cancel, null));
        e.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                add(a, repo, e.getText().toString(), d);
                dialog.dismiss();
                return true;
            }
            return false;
        });
        e.requestFocus();
        if (dialog.getWindow() != null) dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
    }

    private static void fillPreview(MainActivity a, Repo repo, FlowLayout f, String text, Defaults d) {
        f.removeAllViews();
        QuickParse.Result r = QuickParse.parse(text, LocalDate.now());
        long due = r.due != null ? r.due.toEpochDay() : d.due;
        if (due != Model.NO_DATE) {
            String s = Ui.day(a, due) + (r.time >= 0 ? ", " + Ui.time(a, r.time) : "");
            f.addView(Kit.pill(a, "📅 " + s, a.getColor(R.color.primary)));
        }
        int p = r.priority >= 0 ? r.priority : d.priority;
        if (p > 0) f.addView(Kit.pill(a, "⚑ " + Ui.priority(a, p), Ui.priorityColor(a, p)));
        if (r.project != null) {
            Model.Project existing = repo.projectByName(r.project);
            f.addView(Kit.pill(a, existing != null ? (existing.emoji + " " + existing.name).trim()
                    : a.getString(R.string.new_project_named, r.project), existing != null ? existing.color : 0xFF64748B));
        } else if (d.project > 0 && repo.project(d.project) != null) {
            Model.Project pr = repo.project(d.project);
            f.addView(Kit.pill(a, (pr.emoji + " " + pr.name).trim(), pr.color));
        }
        for (String tag : r.tags) f.addView(Kit.pill(a, "#" + tag, 0xFFDB2777));
        if (!r.repeat.isEmpty()) f.addView(Kit.pill(a, "↻ " + Ui.repeat(a, r.repeat), a.getColor(R.color.info)));
    }

    /** The task the text describes (not saved). */
    static Model.Task build(MainActivity a, Repo repo, String text, Defaults d) {
        QuickParse.Result r = QuickParse.parse(text, LocalDate.now());
        Model.Task t = new Model.Task();
        t.title = r.title;
        t.statusId = d.status > 0 ? d.status : repo.todoStatus();
        t.due = r.due != null ? r.due.toEpochDay() : d.due;
        t.dueTime = r.time;
        t.priority = r.priority >= 0 ? r.priority : d.priority >= 0 ? d.priority : a.prefs.defaultPriority();
        t.projectId = d.project;
        if (r.project != null) {
            Model.Project p = repo.projectByName(r.project);
            if (p == null) {
                p = new Model.Project();
                p.name = r.project;
                p.emoji = "📁";
                p.color = Ui.PALETTE[(repo.projects().size() + 1) % Ui.PALETTE.length];
                repo.saveProject(p);
            }
            t.projectId = p.id;
        }
        if (d.tag > 0) t.tagIds.add(d.tag);
        for (String tag : r.tags) {
            long id = repo.tagId(tag, Ui.PALETTE[(repo.tags().size() * 5 + 3) % Ui.PALETTE.length]);
            if (!t.tagIds.contains(id)) t.tagIds.add(id);
        }
        t.repeat = r.repeat;
        return t;
    }

    private static void add(MainActivity a, Repo repo, String text, Defaults d) {
        if (text.trim().isEmpty()) return;
        Model.Task t = build(a, repo, text, d);
        repo.save(t, null);
        long id = t.id;
        a.snack(a.getString(R.string.added_task, t.title), a.getString(R.string.open), () ->
                a.startActivity(new Intent(a, TaskActivity.class).putExtra(TaskActivity.EXTRA_ID, id)));
    }

    private static void details(MainActivity a, Repo repo, String text, Defaults d) {
        Intent i = new Intent(a, TaskActivity.class);
        d.put(i);
        if (!text.trim().isEmpty()) {
            QuickParse.Result r = QuickParse.parse(text, LocalDate.now());
            i.putExtra(TaskActivity.EXTRA_TITLE, r.title);
            if (r.due != null) i.putExtra(TaskActivity.EXTRA_DUE, r.due.toEpochDay());
            if (r.time >= 0) i.putExtra(TaskActivity.EXTRA_TIME, r.time);
            if (r.priority >= 0) i.putExtra(TaskActivity.EXTRA_PRIORITY, r.priority);
            if (!r.repeat.isEmpty()) i.putExtra(TaskActivity.EXTRA_REPEAT, r.repeat);
            if (r.project != null) {
                Model.Project p = repo.projectByName(r.project);
                if (p != null) i.putExtra(TaskActivity.EXTRA_PROJECT, p.id);
            }
            if (!r.tags.isEmpty()) {
                long[] tags = new long[r.tags.size() + (d.tag > 0 ? 1 : 0)];
                int k = 0;
                if (d.tag > 0) tags[k++] = d.tag;
                for (String tag : r.tags) tags[k++] = repo.tagId(tag, Ui.PALETTE[(repo.tags().size() * 5 + 3) % Ui.PALETTE.length]);
                i.putExtra(TaskActivity.EXTRA_TAGS, tags);
            }
        }
        a.startActivity(i);
    }
}
