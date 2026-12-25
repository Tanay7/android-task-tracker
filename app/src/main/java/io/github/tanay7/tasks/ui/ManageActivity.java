package io.github.tanay7.tasks.ui;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;

/** Statuses, projects, tags, automatic rules and own fields (add, edit, reorder, delete) and the trash (restore, delete for good). */
public class ManageActivity extends BaseActivity implements Repo.Listener {

    public static final String EXTRA_MODE = "mode";
    public static final int STATUSES = 0, PROJECTS = 1, TAGS = 2, TRASH = 3, RULES = 4, FIELDS = 5;

    private int mode;
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        mode = getIntent().getIntExtra(EXTRA_MODE, STATUSES);
        int title = mode == PROJECTS ? R.string.projects : mode == TAGS ? R.string.tags : mode == TRASH ? R.string.trash
                : mode == RULES ? R.string.rules : mode == FIELDS ? R.string.fields : R.string.statuses;
        list = screen(getString(title));
        help(mode == PROJECTS || mode == TAGS ? "organise" : mode == TRASH ? "trash" : mode == RULES ? "rules" : mode == FIELDS ? "fields" : "statuses");
        if (mode == TRASH) {
            action(R.drawable.ic_delete, R.string.empty_trash, this::emptyTrash);
        } else {
            action(R.drawable.ic_add, mode == PROJECTS ? R.string.new_project : mode == TAGS ? R.string.new_tag
                    : mode == RULES ? R.string.new_rule : mode == FIELDS ? R.string.new_field : R.string.new_status,
                    this::add);
        }
        repo.addListener(this);
        fill();
    }

    @Override
    protected void onDestroy() {
        repo.removeListener(this);
        super.onDestroy();
    }

    @Override
    public void onDataChanged() {
        list.post(this::fill);
    }

    private void fill() {
        list.removeAllViews();
        switch (mode) {
            case PROJECTS: projects(); break;
            case TAGS: tags(); break;
            case TRASH: trash(); break;
            case RULES: rules(); break;
            case FIELDS: fields(); break;
            default: statuses(); break;
        }
    }

    private void add() {
        if (mode == PROJECTS) Pickers.editProject(this, repo, null, null);
        else if (mode == TAGS) Pickers.editTag(this, repo, null, null);
        else if (mode == RULES) RuleViews.edit(this, repo, null);
        else if (mode == FIELDS) FieldViews.edit(this, repo, null, null);
        else Pickers.editStatus(this, repo, null, null);
    }

    private LinearLayout card() {
        LinearLayout card = Kit.card(this);
        card.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        list.addView(card, Kit.lp(Kit.MATCH, Kit.WRAP));
        return card;
    }

    private void hint(int text) {
        TextView t = Kit.text(this, getString(text), 13, R.color.text3);
        t.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 10));
        list.addView(t);
    }

    private ImageButton small(int icon, int desc, View.OnClickListener l) {
        ImageButton b = Kit.iconButton(this, icon, desc, l);
        b.setLayoutParams(Kit.lp(Ui.dp(this, 44), Ui.dp(this, 44)));
        return b;
    }

    private void addRow(LinearLayout card, LinearLayout row) {
        if (card.getChildCount() > 0) card.addView(Kit.divider(this));
        card.addView(row);
    }

    // ---------------------------------------------------------------- statuses

    private void statuses() {
        hint(R.string.statuses_hint);
        LinearLayout card = card();
        List<Model.Status> all = repo.statuses();
        for (int i = 0; i < all.size(); i++) {
            final Model.Status s = all.get(i);
            int n = repo.tasksIn(s.id);
            LinearLayout row = Kit.listRow(this, Kit.dot(this, Appearance.ink(s.color), 14), s.name,
                    Ui.kind(this, s.kind) + " · " + getResources().getQuantityString(R.plurals.n_tasks, n, n), null);
            row.setPadding(Ui.dp(this, 4), row.getPaddingTop(), 0, row.getPaddingBottom());
            if (i > 0) {
                ImageButton up = small(R.drawable.ic_expand, R.string.move_up, v -> repo.moveStatus(s.id, -1));
                up.setRotation(180);
                row.addView(up);
            }
            if (i < all.size() - 1) row.addView(small(R.drawable.ic_expand, R.string.move_down, v -> repo.moveStatus(s.id, 1)));
            row.addView(small(R.drawable.ic_delete, R.string.delete, v -> deleteStatus(s)));
            Kit.clickable(row, v -> Pickers.editStatus(this, repo, s, null));
            addRow(card, row);
        }
        list.addView(Kit.button(this, getString(R.string.new_status), 1, v -> add()), addLp());
    }

    private void deleteStatus(Model.Status s) {
        if (!repo.canDeleteStatus(s.id)) {
            Ui.toast(this, getString(R.string.status_needed, Ui.kind(this, s.kind)));
            return;
        }
        List<Model.Status> others = new ArrayList<>();
        for (Model.Status o : repo.statuses()) if (o.id != s.id) others.add(o);
        int n = repo.tasksIn(s.id);
        if (n == 0) {
            Ui.confirm(this, getString(R.string.delete_status_q, s.name), null, getString(R.string.delete),
                    () -> repo.deleteStatus(s.id, others.get(0).id));
            return;
        }
        String[] names = new String[others.size()];
        int pick = 0;
        for (int i = 0; i < names.length; i++) {
            names[i] = others.get(i).name;
            if (others.get(i).kind == s.kind && pick == 0) pick = i;
        }
        final int[] chosen = {pick};
        show(new AlertDialog.Builder(this)
                .setTitle(getResources().getQuantityString(R.plurals.move_n_tasks_to, n, n, s.name))
                .setSingleChoiceItems(names, pick, (d, w) -> chosen[0] = w)
                .setPositiveButton(R.string.delete, (d, w) -> repo.deleteStatus(s.id, others.get(chosen[0]).id))
                .setNegativeButton(android.R.string.cancel, null));
    }

    private LinearLayout.LayoutParams addLp() {
        LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
        lp.topMargin = Ui.dp(this, 14);
        return lp;
    }

    // ---------------------------------------------------------------- projects

    private void projects() {
        hint(R.string.projects_hint);
        List<Model.Project> all = repo.projects();
        if (all.isEmpty()) {
            list.addView(Kit.empty(this, "📁", getString(R.string.no_projects), getString(R.string.no_projects_sub),
                    getString(R.string.new_project), this::add));
            return;
        }
        LinearLayout card = card();
        for (int i = 0; i < all.size(); i++) {
            final Model.Project p = all.get(i);
            int n = repo.tasksInProject(p.id);
            String sub = getResources().getQuantityString(R.plurals.n_tasks, n, n) + (p.archived ? " · " + getString(R.string.archived) : "");
            LinearLayout row = Kit.listRow(this, Kit.emoji(this, p.emoji, Appearance.ink(p.color), 38), p.name, sub, null);
            if (p.archived) row.setAlpha(0.6f);
            if (i > 0) {
                ImageButton up = small(R.drawable.ic_expand, R.string.move_up, v -> repo.moveProject(p.id, -1));
                up.setRotation(180);
                row.addView(up);
            }
            if (i < all.size() - 1) row.addView(small(R.drawable.ic_expand, R.string.move_down, v -> repo.moveProject(p.id, 1)));
            row.addView(small(R.drawable.ic_delete, R.string.delete, v -> Ui.confirm(this, getString(R.string.delete_project_q, p.name),
                    n > 0 ? getResources().getQuantityString(R.plurals.delete_project_msg, n, n) : null, getString(R.string.delete),
                    () -> repo.deleteProject(p.id))));
            Kit.clickable(row, v -> Pickers.editProject(this, repo, p, null));
            addRow(card, row);
        }
        list.addView(Kit.button(this, getString(R.string.new_project), 1, v -> add()), addLp());
    }

    // ---------------------------------------------------------------- tags

    private void tags() {
        hint(R.string.tags_hint);
        List<Model.Tag> all = repo.tags();
        if (all.isEmpty()) {
            list.addView(Kit.empty(this, "🏷️", getString(R.string.no_tags), getString(R.string.no_tags_sub),
                    getString(R.string.new_tag), this::add));
            return;
        }
        LinearLayout card = card();
        for (final Model.Tag t : all) {
            int n = repo.tasksWithTag(t.id);
            LinearLayout row = Kit.listRow(this, Kit.glyph(this, R.drawable.ic_tag, Appearance.ink(t.color), 36), "#" + t.name,
                    getResources().getQuantityString(R.plurals.n_tasks, n, n), null);
            row.addView(small(R.drawable.ic_delete, R.string.delete, v -> Ui.confirm(this, getString(R.string.delete_tag_q, t.name),
                    null, getString(R.string.delete), () -> repo.deleteTag(t.id))));
            Kit.clickable(row, v -> Pickers.editTag(this, repo, t, null));
            addRow(card, row);
        }
        list.addView(Kit.button(this, getString(R.string.new_tag), 1, v -> add()), addLp());
    }

    // ---------------------------------------------------------------- rules and fields

    private void rules() {
        List<io.github.tanay7.tasks.data.Rules.Rule> all = repo.rules().all();
        if (all.isEmpty()) {
            list.addView(Kit.empty(this, "🪄", getString(R.string.rules_empty), getString(R.string.rules_empty_sub),
                    getString(R.string.new_rule), this::add));
            return;
        }
        hint(R.string.rules_hint);
        LinearLayout card = card();
        for (io.github.tanay7.tasks.data.Rules.Rule r : all) {
            LinearLayout row = Kit.listRow(this, null, getString(R.string.rule_when_x, RuleViews.when(this, repo, r)),
                    getString(R.string.rule_then_x, RuleViews.then(this, repo, r)), null);
            row.setPadding(Ui.dp(this, 4), row.getPaddingTop(), 0, row.getPaddingBottom());
            android.widget.Switch on = new android.widget.Switch(this);
            on.setChecked(r.enabled);
            on.setContentDescription(getString(R.string.rule_on));
            on.setMinHeight(Ui.dp(this, 44));
            on.setOnCheckedChangeListener((b, v) -> {
                r.enabled = v;
                repo.rules().save(r);
            });
            row.addView(on);
            row.addView(small(R.drawable.ic_delete, R.string.delete, v -> {
                repo.rules().delete(r.id);
                snack(getString(R.string.rule_deleted), getString(R.string.undo), () -> {
                    r.id = 0;
                    repo.rules().save(r);
                });
            }));
            Kit.clickable(row, v -> RuleViews.edit(this, repo, r));
            addRow(card, row);
        }
        list.addView(Kit.button(this, getString(R.string.new_rule), 1, v -> add()), addLp());
    }

    private void fields() {
        List<Model.Field> all = repo.fields();
        if (all.isEmpty()) {
            list.addView(Kit.empty(this, "🧾", getString(R.string.fields_empty), getString(R.string.fields_empty_sub),
                    getString(R.string.new_field), this::add));
            return;
        }
        hint(R.string.fields_hint);
        LinearLayout card = card();
        for (Model.Field f : all) {
            int used = 0;
            for (Model.Task t : repo.tasks()) if (t.fields.containsKey(f.id)) used++;
            final int n = used;
            LinearLayout row = Kit.listRow(this, Kit.glyph(this, FieldViews.icon(f), getColor(R.color.primary), 36), f.name,
                    getString(FieldViews.KINDS[Math.max(0, Math.min(f.kind, FieldViews.KINDS.length - 1))]) + " · "
                            + getResources().getQuantityString(R.plurals.n_tasks, n, n), null);
            row.addView(small(R.drawable.ic_delete, R.string.delete, v -> Ui.confirm(this, getString(R.string.delete_named_q, f.name),
                    n == 0 ? null : getResources().getQuantityString(R.plurals.delete_field_msg, n, n), getString(R.string.delete),
                    () -> repo.deleteField(f.id))));
            Kit.clickable(row, v -> FieldViews.edit(this, repo, f, null));
            addRow(card, row);
        }
        list.addView(Kit.button(this, getString(R.string.new_field), 1, v -> add()), addLp());
    }

    // ---------------------------------------------------------------- trash

    private void trash() {
        List<Model.Task> all = new ArrayList<>(repo.trash());
        int days = prefs.trashDays();
        hint(days > 0 ? R.string.trash_hint : R.string.trash_hint_never);
        List<Model.Note> notes = repo.notes().trash();
        if (all.isEmpty() && notes.isEmpty()) {
            list.addView(Kit.empty(this, "🗑️", getString(R.string.trash_empty), getString(R.string.trash_empty_sub), null, null));
            return;
        }
        Collections.sort(all, (a, b) -> Long.compare(b.deleted, a.deleted));
        LinearLayout card = card();
        for (final Model.Task t : all) {
            LinearLayout row = Kit.listRow(this, null, t.title, deleted(t.deleted, days), null);
            row.setPadding(Ui.dp(this, 4), row.getPaddingTop(), 0, row.getPaddingBottom());
            row.addView(small(R.drawable.ic_undo, R.string.restore, v -> {
                repo.restore(Collections.singletonList(t.id));
                Ui.toast(this, getString(R.string.restored_task, t.title));
            }));
            row.addView(small(R.drawable.ic_delete, R.string.delete_forever, v -> Ui.confirm(this, getString(R.string.delete_forever_q),
                    t.title, getString(R.string.delete_forever), () -> repo.purge(Collections.singletonList(t.id)))));
            addRow(card, row);
        }
        for (final Model.Note n : notes) {
            String text = n.title.isEmpty() ? io.github.tanay7.tasks.data.Notes.text(n).trim() : n.title;
            String name = text.isEmpty() ? getString(R.string.note) : text.split("\\R")[0];
            LinearLayout row = Kit.listRow(this, Kit.glyph(this, n.kind == io.github.tanay7.tasks.data.Notes.KIND_LIST
                    ? R.drawable.ic_checklist : R.drawable.ic_note, getColor(R.color.text2), 32), name, deleted(n.deleted, days), null);
            row.setPadding(Ui.dp(this, 4), row.getPaddingTop(), 0, row.getPaddingBottom());
            row.addView(small(R.drawable.ic_undo, R.string.restore, v -> {
                repo.notes().bringBack(n.id);
                Ui.toast(this, getString(R.string.restored_task, name));
            }));
            row.addView(small(R.drawable.ic_delete, R.string.delete_forever, v -> Ui.confirm(this, getString(R.string.delete_forever_q),
                    name, getString(R.string.delete_forever), () -> repo.notes().purge(Collections.singletonList(n)))));
            addRow(card, row);
        }
        LinearLayout buttons = Kit.row(this);
        buttons.addView(Kit.button(this, getString(R.string.restore_all), 1, v -> {
            for (Model.Note n : new ArrayList<>(notes)) repo.notes().bringBack(n.id);
            if (all.isEmpty()) return;
            List<Long> ids = new ArrayList<>();
            for (Model.Task t : all) ids.add(t.id);
            repo.restore(ids);
        }), Kit.weight(1));
        buttons.addView(Kit.hspace(this, 10));
        buttons.addView(Kit.button(this, getString(R.string.empty_trash), 2, v -> emptyTrash()), Kit.weight(1));
        list.addView(buttons, addLp());
    }

    private String deleted(long at, int days) {
        String s = getString(R.string.deleted_ago, Ui.ago(at));
        if (days == 0) return s;
        long left = Math.max(0, (at + days * 86_400_000L - System.currentTimeMillis()) / 86_400_000L);
        return s + " · " + getResources().getQuantityString(R.plurals.days_left, (int) left, (int) left);
    }

    private void emptyTrash() {
        if (repo.trash().isEmpty() && repo.notes().trash().isEmpty()) {
            Ui.toast(this, getString(R.string.trash_empty));
            return;
        }
        Ui.confirm(this, getString(R.string.empty_trash_q), getString(R.string.empty_trash_msg), getString(R.string.empty_trash),
                repo::emptyTrash);
    }
}
