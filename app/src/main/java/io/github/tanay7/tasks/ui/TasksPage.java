package io.github.tanay7.tasks.ui;

import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.data.Search;
import io.github.tanay7.tasks.data.TaskQuery;
import io.github.tanay7.tasks.data.Views;

/** Every task, with search, filters (status, project, tag, priority, due), sort order and grouping. */
final class TasksPage extends Page {

    private TaskQuery q;
    private EditText search;
    private LinearLayout chips;
    private Grid grid;
    private LinearLayout views;
    private HorizontalScrollView viewsBar;
    private Lazy rows;
    /** Rows to have again after a rotation, so the list can go back to where it was. */
    private int rowsBefore;
    private List<Model.Task> shown = new ArrayList<>();

    TasksPage(MainActivity a) {
        super(a);
        q = TaskQuery.decode(a.prefs.tasksQuery());
    }

    @Override
    String title() {
        return c.getString(R.string.tab_tasks);
    }

    @Override
    void save(Bundle out) {
        if (search != null) out.putString("tasks_search", search.getText().toString());
        if (rows != null) out.putInt("tasks_rows", rows.added());
    }

    @Override
    void restore(Bundle in) {
        q.text = in.getString("tasks_search", "");
        rowsBefore = in.getInt("tasks_rows", 0);
    }

    @Override
    View create() {
        LinearLayout col = Kit.column(c);
        LinearLayout top = Kit.column(c);
        top.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), Ui.dp(c, 8));
        Ui.limitWidth(top, 1280);
        search = Kit.field(c);
        search.setHint(R.string.search_tasks);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        search.setText(q.text);
        android.graphics.drawable.Drawable icon = c.getDrawable(R.drawable.ic_search).mutate();
        int s = Ui.dp(c, 20);
        icon.setBounds(0, 0, s, s);
        icon.setTint(c.getColor(R.color.text3));
        search.setCompoundDrawablesRelative(icon, null, null, null);
        search.setCompoundDrawablePadding(Ui.dp(c, 10));
        search.setMinHeight(Ui.dp(c, 48));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int st, int cn, int af) {}
            @Override public void onTextChanged(CharSequence x, int st, int b, int cn) {}
            @Override public void afterTextChanged(Editable e) {
                q.text = e.toString();
                fillList(false);
                fillViews();
                a.updateBar();
            }
        });
        LinearLayout bar = Kit.row(c);
        bar.addView(search, Kit.weight(1));
        bar.addView(Kit.iconButton(c, R.drawable.ic_help, R.string.search_tips, v -> BaseActivity.show(
                new android.app.AlertDialog.Builder(c).setTitle(R.string.search_tips).setMessage(R.string.search_tips_text)
                        .setPositiveButton(android.R.string.ok, null)
                        .setNeutralButton(R.string.guide_examples, (d, w) -> a.startActivity(GuideActivity.open(a, "search"))))));
        top.addView(bar, Kit.lp(Kit.MATCH, Kit.WRAP));
        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        viewsBar = new HorizontalScrollView(c);
        viewsBar.setHorizontalScrollBarEnabled(false);
        views = Kit.row(c);
        views.setPadding(0, Ui.dp(c, 10), 0, 0);
        viewsBar.addView(views);
        top.addView(viewsBar);
        chips = Kit.row(c);
        chips.setPadding(0, Ui.dp(c, 10), 0, 0);
        hs.addView(chips);
        top.addView(hs);
        col.addView(top);
        grid = new Grid(c, 420);
        col.addView(scrolling(grid, 1280), new LinearLayout.LayoutParams(Kit.MATCH, 0, 1));
        rows = new Lazy(scroll, 40);
        return col;
    }

    @Override
    boolean handlesBack() {
        return search != null && search.getText().length() > 0;
    }

    @Override
    void appbarActions(LinearLayout bar) {
        a.addBarAction(R.drawable.ic_print, R.string.export_print, () -> a.startActivity(ExportActivity.tasks(a, heading(), shown)));
    }

    /** What the list is of, for its export: the project or tag it is narrowed to. */
    private String heading() {
        Model.Project p = repo.project(q.project);
        if (p != null) return p.name;
        Model.Tag t = repo.tag(q.tag);
        return t != null ? "#" + t.name : "";
    }

    @Override
    void onBack() {
        search.setText("");
    }

    @Override
    List<Model.Task> visibleTasks() {
        return shown;
    }

    @Override
    QuickAdd.Defaults quickAddDefaults() {
        QuickAdd.Defaults d = new QuickAdd.Defaults();
        if (q.project > 0) d.project = q.project;
        if (q.tag > 0) d.tag = q.tag;
        if (q.statuses.size() == 1) d.status = q.statuses.iterator().next();
        if (q.priorities.size() == 1) d.priority = q.priorities.iterator().next();
        if (q.due == TaskQuery.DUE_TODAY) d.due = LocalDate.now().toEpochDay();
        return d;
    }

    void reloadQuery() {
        q = TaskQuery.decode(a.prefs.tasksQuery());
        if (search != null && search.getText().length() > 0) search.setText("");
    }

    /** Looks for this in all tasks, without the filters that were on. */
    void find(String text) {
        view();
        q.clearFilters();
        q.text = text;
        search.setText(text);
        search.setSelection(text.length());
        saveQuery();
    }

    private void saveQuery() {
        a.prefs.tasksQuery(q.encode());
        fillChips();
        fillList(false);
        a.updateBar();
    }

    @Override
    void refresh() {
        view();
        fillChips();
        fillList(true);
    }

    // ---------------------------------------------------------------- filter chips

    /** The saved views in a row (none saved: no row), and Save when the page shows something else. */
    private void fillViews() {
        views.removeAllViews();
        List<Views.View> all = Views.list(a.prefs);
        boolean saved = false;
        TaskQuery plain = new TaskQuery();
        if (!all.isEmpty()) {
            addView(c.getString(R.string.all), plain.encode().equals(q.encode()) && q.text.trim().isEmpty(), v -> show(plain));
        }
        for (Views.View x : all) {
            boolean on = x.shows(q);
            saved |= on;
            addView(x.name, on, v -> show(x.open())).setOnLongClickListener(v -> {
                viewMenu(x);
                return true;
            });
        }
        boolean something = !q.encode().equals(plain.encode()) || !q.text.trim().isEmpty();
        if (something && !saved) {
            TextView save = addView(c.getString(R.string.save_view), false, v -> Pickers.text(c, c.getString(R.string.save_view),
                    describe(), R.string.view_name_hint, false, name -> {
                        if (name.isEmpty()) return;
                        boolean ok = Views.save(a.prefs, name, q);
                        fillViews();
                        a.snack(ok ? c.getString(R.string.view_saved, name) : c.getString(R.string.views_full, Views.MAX), null, null);
                    }));
            android.graphics.drawable.Drawable i = c.getDrawable(R.drawable.ic_bookmark).mutate();
            i.setBounds(0, 0, Ui.dp(c, 16), Ui.dp(c, 16));
            i.setTint(c.getColor(R.color.primary));
            save.setCompoundDrawablesRelative(i, null, null, null);
            save.setCompoundDrawablePadding(Ui.dp(c, 6));
        }
        viewsBar.setVisibility(views.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    private TextView addView(String label, boolean on, View.OnClickListener l) {
        TextView chip = Kit.chip(c, label, on, l);
        LinearLayout.LayoutParams lp = Kit.lp(Kit.WRAP, Kit.WRAP);
        lp.setMarginEnd(Ui.dp(c, 8));
        views.addView(chip, lp);
        return chip;
    }

    /** Shows a saved view (or everything). */
    private void show(TaskQuery to) {
        q = to;
        prune();
        if (!search.getText().toString().equals(q.text)) {
            search.setText(q.text);
            search.setSelection(search.length());
        }
        saveQuery();
    }

    private void viewMenu(Views.View x) {
        String[] items = {c.getString(R.string.rename), c.getString(R.string.view_update), c.getString(R.string.view_first),
                c.getString(R.string.delete)};
        BaseActivity.show(new android.app.AlertDialog.Builder(c).setTitle(x.name).setItems(items, (d, i) -> {
            if (i == 0) {
                Pickers.text(c, c.getString(R.string.rename), x.name, R.string.view_name_hint, false, name -> {
                    if (!name.isEmpty() && !Views.rename(a.prefs, x.name, name)) {
                        a.snack(c.getString(R.string.view_name_taken, name), null, null);
                    }
                    fillViews();
                });
            } else if (i == 1) {
                Views.save(a.prefs, x.name, q);
                a.snack(c.getString(R.string.view_saved, x.name), null, null);
            } else if (i == 2) {
                Views.first(a.prefs, x.name);
            } else {
                Views.delete(a.prefs, x.name);
                a.snack(c.getString(R.string.view_deleted, x.name), c.getString(R.string.undo), () -> {
                    Views.save(a.prefs, x.name, x.open());
                    fillViews();
                });
            }
            fillViews();
        }));
    }

    /** A name for what the page shows: "Work · High · Overdue". */
    private String describe() {
        List<String> w = new ArrayList<>();
        if (q.project > 0 && repo.project(q.project) != null) w.add(repo.project(q.project).name);
        if (q.tag > 0 && repo.tag(q.tag) != null) w.add("#" + repo.tag(q.tag).name);
        if (q.statuses.size() == 1) w.add(repo.status(q.statuses.iterator().next()).name);
        if (q.priorities.size() == 1) w.add(Ui.priority(c, q.priorities.iterator().next()));
        if (q.due > 0 && q.due < DUE_NAMES.length) w.add(c.getString(DUE_NAMES[q.due]));
        if (!q.text.trim().isEmpty()) w.add(q.text.trim());
        String s = String.join(" · ", w);
        return s.length() > 40 ? s.substring(0, 40) : s;
    }

    private static final int[] DUE_NAMES = {R.string.due_any, R.string.due_overdue, R.string.due_today, R.string.due_week,
            R.string.due_none, R.string.due_scheduled};

    /** Drops filters on a status, project or tag that was deleted since: they would show nothing. */
    private void prune() {
        java.util.Set<Long> known = repo.kinds().keySet();
        q.statuses.retainAll(known);
        if (q.project > 0 && repo.project(q.project) == null) q.project = -1;
        if (q.tag > 0 && repo.tag(q.tag) == null) q.tag = -1;
        q.due = Math.max(0, Math.min(DUE_NAMES.length - 1, q.due));
    }

    private void fillChips() {
        prune();
        fillViews();
        chips.removeAllViews();
        // status
        String statusLabel;
        if (q.statuses.size() == 1) statusLabel = repo.status(q.statuses.iterator().next()).name;
        else statusLabel = c.getString(q.showClosed ? R.string.filter_everything : R.string.filter_open);
        addChip(statusLabel + " ▾", !q.statuses.isEmpty() || q.showClosed, v -> {
            List<Pickers.Option> o = new ArrayList<>();
            o.add(new Pickers.Option(c.getString(R.string.filter_open), c.getString(R.string.filter_open_sub), 0, R.drawable.ic_list));
            o.add(new Pickers.Option(c.getString(R.string.filter_everything), c.getString(R.string.filter_everything_sub), 0, R.drawable.ic_checklist));
            List<Model.Status> st = repo.statuses();
            for (Model.Status s : st) o.add(new Pickers.Option(s.name, Ui.kind(c, s.kind), s.color, 0));
            int sel = q.statuses.isEmpty() ? (q.showClosed ? 1 : 0) : -1;
            if (q.statuses.size() == 1) {
                long id = q.statuses.iterator().next();
                for (int i = 0; i < st.size(); i++) if (st.get(i).id == id) sel = i + 2;
            }
            Pickers.choose(c, c.getString(R.string.status), o, sel, i -> {
                q.statuses.clear();
                if (i == 0) q.showClosed = false;
                else if (i == 1) q.showClosed = true;
                else q.statuses.add(st.get(i - 2).id);
                saveQuery();
            });
        });
        // project
        Model.Project p = q.project > 0 ? repo.project(q.project) : null;
        addChip((q.project == 0 ? c.getString(R.string.no_project) : p != null ? p.name : c.getString(R.string.project)) + " ▾",
                q.project != -1, v -> {
                    List<Pickers.Option> o = new ArrayList<>();
                    List<Long> ids = new ArrayList<>();
                    o.add(new Pickers.Option(c.getString(R.string.any_project), null, 0, R.drawable.ic_folder));
                    ids.add(-1L);
                    o.add(new Pickers.Option(c.getString(R.string.no_project), null, 0, R.drawable.ic_close));
                    ids.add(0L);
                    for (Model.Project pr : repo.projects()) {
                        o.add(new Pickers.Option((pr.emoji + "  " + pr.name).trim(), pr.archived ? c.getString(R.string.archived) : null, pr.color, 0));
                        ids.add(pr.id);
                    }
                    Pickers.choose(c, c.getString(R.string.project), o, ids.indexOf(q.project), i -> {
                        q.project = ids.get(i);
                        saveQuery();
                    });
                });
        // tag
        if (!repo.tags().isEmpty() || q.tag != -1) {
            Model.Tag tg = q.tag > 0 ? repo.tag(q.tag) : null;
            addChip((tg != null ? "#" + tg.name : c.getString(R.string.tag)) + " ▾", tg != null, v -> {
                List<Pickers.Option> o = new ArrayList<>();
                List<Long> ids = new ArrayList<>();
                o.add(new Pickers.Option(c.getString(R.string.any_tag), null, 0, R.drawable.ic_tag));
                ids.add(-1L);
                for (Model.Tag t : repo.tags()) {
                    o.add(new Pickers.Option("#" + t.name, null, t.color, 0));
                    ids.add(t.id);
                }
                Pickers.choose(c, c.getString(R.string.tag), o, ids.indexOf(q.tag), i -> {
                    q.tag = ids.get(i);
                    saveQuery();
                });
            });
        }
        // priority
        String prLabel = q.priorities.size() == 1 ? Ui.priority(c, q.priorities.iterator().next()) : c.getString(R.string.priority);
        addChip(prLabel + " ▾", !q.priorities.isEmpty(), v -> {
            List<Pickers.Option> o = new ArrayList<>();
            o.add(new Pickers.Option(c.getString(R.string.any_priority), null, 0, R.drawable.ic_flag));
            for (int pr = Model.P_URGENT; pr >= Model.P_NONE; pr--) {
                o.add(new Pickers.Option(Ui.priority(c, pr), null, Ui.priorityColor(c, pr), R.drawable.ic_flag));
            }
            int sel = q.priorities.size() == 1 ? Model.P_URGENT - q.priorities.iterator().next() + 1 : q.priorities.isEmpty() ? 0 : -1;
            Pickers.choose(c, c.getString(R.string.priority), o, sel, i -> {
                q.priorities.clear();
                if (i > 0) q.priorities.add(Model.P_URGENT - (i - 1));
                saveQuery();
            });
        });
        // due
        int[] dueNames = DUE_NAMES;
        addChip((q.due == TaskQuery.DUE_ANY ? c.getString(R.string.due_date) : c.getString(dueNames[q.due])) + " ▾",
                q.due != TaskQuery.DUE_ANY, v -> {
                    List<Pickers.Option> o = new ArrayList<>();
                    for (int n : dueNames) o.add(new Pickers.Option(c.getString(n), null, 0, R.drawable.ic_calendar));
                    Pickers.choose(c, c.getString(R.string.due_date), o, q.due, i -> {
                        q.due = i;
                        saveQuery();
                    });
                });
        // sort
        int[] sortNames = {R.string.sort_smart, R.string.sort_due, R.string.sort_priority, R.string.sort_created,
                R.string.sort_updated, R.string.sort_title, R.string.sort_status};
        addChip(c.getString(R.string.sort_by, c.getString(sortNames[Math.min(q.sort, sortNames.length - 1)])) + (q.reverse ? " ↑" : " ▾"),
                false, v -> {
                    List<Pickers.Option> o = new ArrayList<>();
                    for (int n : sortNames) o.add(new Pickers.Option(c.getString(n), null, 0, R.drawable.ic_sort));
                    o.add(new Pickers.Option(c.getString(R.string.reverse_order), c.getString(q.reverse ? R.string.on : R.string.off), 0, R.drawable.ic_repeat));
                    Pickers.choose(c, c.getString(R.string.sort), o, q.sort, i -> {
                        if (i == sortNames.length) q.reverse = !q.reverse;
                        else q.sort = i;
                        saveQuery();
                    });
                });
        // group
        int[] groupNames = {R.string.group_none, R.string.group_status, R.string.group_project, R.string.group_due,
                R.string.group_priority};
        addChip(c.getString(R.string.group_by, c.getString(groupNames[Math.min(q.group, groupNames.length - 1)])) + " ▾",
                q.group != TaskQuery.GROUP_NONE, v -> {
                    List<Pickers.Option> o = new ArrayList<>();
                    for (int n : groupNames) o.add(new Pickers.Option(c.getString(n), null, 0, R.drawable.ic_category));
                    Pickers.choose(c, c.getString(R.string.group), o, q.group, i -> {
                        q.group = i;
                        saveQuery();
                    });
                });
        if (q.isFiltered() && (q.statuses.size() + q.priorities.size() > 0 || q.project != -1 || q.tag != -1 || q.due != 0)) {
            addChip(c.getString(R.string.clear_filters), false, v -> {
                String text = q.text;
                q.clearFilters();
                q.text = text;
                saveQuery();
            });
        }
    }

    private void addChip(String label, boolean on, View.OnClickListener l) {
        LinearLayout.LayoutParams lp = Kit.lp(Kit.WRAP, Kit.WRAP);
        lp.setMarginEnd(Ui.dp(c, 8));
        chips.addView(Kit.chip(c, label, on, l), lp);
    }

    // ---------------------------------------------------------------- the list

    /** Names for searching by #tag, +project and status:, and for plain words. */
    static Search.Lookup lookup(final Repo repo) {
        return new Search.Lookup() {
            @Override
            public String project(long id) {
                Model.Project p = repo.project(id);
                return p != null ? p.name : null;
            }

            @Override
            public String tag(long id) {
                Model.Tag t = repo.tag(id);
                return t != null ? t.name : null;
            }

            @Override
            public String status(long id) {
                Model.Status s = repo.status(id);
                return s != null ? s.name : null;
            }

            @Override
            public boolean blocked(Model.Task t) {
                return t.blocked;
            }

            @Override
            public boolean hasDependencies(Model.Task t) {
                return !t.dependsOn.isEmpty();
            }

            @Override
            public String extra(Model.Task t) {
                StringBuilder b = new StringBuilder();
                String p = project(t.projectId);
                if (p != null) b.append(p).append(' ');
                for (Long id : t.tagIds) {
                    String tag = tag(id);
                    if (tag != null) b.append('#').append(tag).append(' ');
                }
                for (String v : t.fields.values()) b.append(' ').append(v);
                return b.toString();
            }
        };
    }

    /** @param same the list as it was (after a change), so with as many rows; else from the top */
    private void fillList(boolean same) {
        int before = same ? Math.max(rows.added(), rowsBefore) : 0;
        rowsBefore = 0;
        rows.clear();
        grid.removeAllViews();
        if (!same) scroll.scrollTo(0, 0);
        Map<Long, Integer> kinds = repo.kinds();
        Map<Long, Integer> pos = new HashMap<>();
        for (Model.Status s : repo.statuses()) pos.put(s.id, s.position);
        LocalDate today = LocalDate.now();
        Search.Lookup names = lookup(repo);
        shown = q.apply(repo.tasks(), kinds, pos, today, names);

        // completion of everything this view covers (finished ones included)
        TaskQuery all = TaskQuery.decode(q.encode());
        all.text = q.text;
        if (all.statuses.isEmpty()) all.showClosed = true;
        int total = 0, done = 0;
        for (Model.Task t : all.apply(repo.tasks(), kinds, pos, today, names)) {
            int k = kinds.containsKey(t.statusId) ? kinds.get(t.statusId) : Model.KIND_TODO;
            if (k == Model.KIND_CANCELLED) continue;
            total++;
            if (k == Model.KIND_DONE) done++;
        }
        LinearLayout summary = Kit.row(c);
        Grid.wide(summary);
        summary.setPadding(Ui.dp(c, 4), 0, Ui.dp(c, 4), 0);
        TextView count = Kit.bold(c, c.getResources().getQuantityString(R.plurals.n_tasks, shown.size(), shown.size()), 14, R.color.text2);
        summary.addView(count, Kit.weight(1));
        if (total > 0) {
            TextView pct = Kit.text(c, c.getString(R.string.view_completion, done, total, Ui.percent(done / (float) total)), 13, R.color.text3);
            summary.addView(pct);
        }
        grid.addView(summary);
        if (total > 0) {
            ProgressView bar = ProgressView.of(c, done / (float) total, c.getColor(R.color.success), 6);
            Grid.wide(bar);
            grid.addView(bar);
        }

        if (shown.isEmpty()) {
            LinearLayout card = Kit.card(c);
            Grid.wide(card);
            boolean filtered = q.isFiltered();
            card.addView(Kit.empty(c, filtered ? "🔍" : "📝", c.getString(filtered ? R.string.no_matches : R.string.no_tasks),
                    c.getString(filtered ? R.string.no_matches_sub : R.string.no_tasks_sub),
                    c.getString(filtered ? R.string.clear_filters : R.string.add_task), () -> {
                        if (filtered) {
                            q.clearFilters();
                            search.setText("");
                            saveQuery();
                        } else {
                            QuickAdd.show(a, repo, quickAddDefaults());
                        }
                    }));
            grid.addView(card);
            return;
        }

        boolean compact = a.prefs.compact();
        for (Map.Entry<String, List<Model.Task>> g : group(shown, kinds, today.toEpochDay()).entrySet()) {
            String head = g.getKey().substring(g.getKey().indexOf('\u0001') + 1);
            final LinearLayout[] card = new LinearLayout[1];
            for (Model.Task t : g.getValue()) {
                rows.add(() -> {
                    if (card[0] == null) {
                        card[0] = taskCard(head + "  ·  " + g.getValue().size(), null, null);
                        if (q.group == TaskQuery.GROUP_NONE) Grid.wide(card[0]);
                        grid.addView(card[0]);
                    }
                    card[0].addView(TaskRow.build(c, repo, a, t, q.group != TaskQuery.GROUP_PROJECT, compact));
                });
            }
        }
        rows.fill(before);
    }

    /** Groups in display order; keys are "sort\u0001Title". */
    private LinkedHashMap<String, List<Model.Task>> group(List<Model.Task> tasks, Map<Long, Integer> kinds, long today) {
        if (q.group == TaskQuery.GROUP_NONE) {
            LinkedHashMap<String, List<Model.Task>> one = new LinkedHashMap<>();
            one.put("0\u0001" + c.getString(R.string.all_tasks), tasks);
            return one;
        }
        java.util.TreeMap<String, List<Model.Task>> sorted = new java.util.TreeMap<>();
        for (Model.Task t : tasks) {
            String key;
            switch (q.group) {
                case TaskQuery.GROUP_STATUS: {
                    Model.Status s = repo.status(t.statusId);
                    key = String.format(java.util.Locale.ROOT, "%05d", s.position) + "\u0001" + s.name;
                    break;
                }
                case TaskQuery.GROUP_PROJECT: {
                    Model.Project p = repo.project(t.projectId);
                    key = p == null ? "99999\u0001" + c.getString(R.string.no_project)
                            : String.format(java.util.Locale.ROOT, "%05d", p.position) + "\u0001" + (p.emoji + " " + p.name).trim();
                    break;
                }
                case TaskQuery.GROUP_DUE: {
                    int k = kinds.containsKey(t.statusId) ? kinds.get(t.statusId) : 0;
                    int bucket;
                    int name;
                    if (!t.hasDue()) { bucket = 6; name = R.string.no_date; }
                    else if (t.due < today && !Model.isClosed(k)) { bucket = 0; name = R.string.due_overdue; }
                    else if (t.due < today) { bucket = 1; name = R.string.earlier; }
                    else if (t.due == today) { bucket = 2; name = R.string.today; }
                    else if (t.due == today + 1) { bucket = 3; name = R.string.tomorrow; }
                    else if (t.due <= today + 7) { bucket = 4; name = R.string.next_7_days; }
                    else { bucket = 5; name = R.string.later; }
                    key = bucket + "\u0001" + c.getString(name);
                    break;
                }
                case TaskQuery.GROUP_PRIORITY:
                    key = (9 - t.priority) + "\u0001" + Ui.priority(c, t.priority);
                    break;
                default:
                    key = "0\u0001" + c.getString(R.string.all_tasks);
                    break;
            }
            List<Model.Task> l = sorted.get(key);
            if (l == null) sorted.put(key, l = new ArrayList<>());
            l.add(t);
        }
        return new LinkedHashMap<>(sorted);
    }
}
