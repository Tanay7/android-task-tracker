package io.github.tanay7.tasks.ui;

import android.content.Context;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Habits;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Notes;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.data.Review;

/** What goes on paper, collected at once (on the main thread) and laid out later (on any). */
final class Report {

    /** For white paper, whatever the app's theme is: low, medium, high, urgent. */
    private static final int[] PRIORITIES = {Paper.BLUE, 0xFFCA8A04, 0xFFEA580C, Paper.RED};

    final String title;
    private final List<Consumer<Paper>> parts = new ArrayList<>();

    private Report(String title, String sub) {
        this.title = title;
        parts.add(p -> p.title(title, sub));
    }

    private void add(Consumer<Paper> part) {
        parts.add(part);
    }

    /** Lays it out; returns the number of pages. */
    int draw(Paper.Pages out, int width, int height) {
        Paper p = new Paper(out, width, height, title);
        for (Consumer<Paper> part : parts) part.accept(p);
        return p.finish();
    }

    private static String today(Context c) {
        return Ui.longDay(Ui.today().toEpochDay());
    }

    // ---------------------------------------------------------------- tasks

    /**
     * @param ordered as they come, not by project
     * @param details with notes and subtasks
     */
    static Report tasks(Context c, Repo repo, String title, List<Model.Task> tasks, boolean ordered, boolean details) {
        int done = 0, all = 0;
        for (Model.Task t : tasks) {
            int k = repo.kind(t.statusId);
            if (k == Model.KIND_CANCELLED) continue;
            all++;
            if (k == Model.KIND_DONE) done++;
        }
        float part = all == 0 ? 0 : done / (float) all;
        Report r = new Report(title, today(c) + " · " + c.getResources().getQuantityString(R.plurals.n_tasks, tasks.size(), tasks.size())
                + (done > 0 ? " · " + c.getString(R.string.n_of_m, done, all) + " (" + Ui.percent(part) + ")" : ""));
        if (done > 0) r.add(p -> p.bar(part, Paper.GREEN));
        if (tasks.isEmpty()) r.add(p -> p.text(c.getString(R.string.nothing_here)));
        if (ordered) {
            for (Model.Task t : tasks) r.task(c, repo, t, true, details);
            return r;
        }
        Map<Long, List<Model.Task>> groups = new LinkedHashMap<>();
        for (Model.Project p : repo.projects()) groups.put(p.id, new ArrayList<>());
        groups.put(0L, new ArrayList<>());
        for (Model.Task t : tasks) groups.getOrDefault(t.projectId, groups.get(0L)).add(t);
        for (Map.Entry<Long, List<Model.Task>> g : groups.entrySet()) {
            if (g.getValue().isEmpty()) continue;
            Model.Project p = repo.project(g.getKey());
            String name = p == null ? c.getString(R.string.no_project) : (p.emoji + " " + p.name).trim();
            r.add(x -> x.heading(name + " (" + g.getValue().size() + ")"));
            for (Model.Task t : g.getValue()) r.task(c, repo, t, false, details);
        }
        return r;
    }

    private void task(Context c, Repo repo, Model.Task t, boolean withProject, boolean details) {
        List<String> about = new ArrayList<>();
        int kind = repo.kind(t.statusId);
        if (kind != Model.KIND_TODO && kind != Model.KIND_DONE) about.add(repo.status(t.statusId).name);
        if (kind == Model.KIND_DONE && t.completed > 0) about.add(c.getString(R.string.done_on, Ui.longDay(Repo.dateTime(t.completed).toLocalDate().toEpochDay())));
        else if (t.hasDue()) about.add(Ui.longDay(t.due) + (t.dueTime >= 0 ? ", " + Ui.time(c, t.dueTime) : ""));
        if (t.priority > 0) about.add(Ui.priority(c, t.priority));
        Model.Project p = repo.project(t.projectId);
        if (withProject && p != null) about.add(p.name);
        for (Long id : t.tagIds) if (repo.tag(id) != null) about.add("#" + repo.tag(id).name);
        if (t.estimate > 0) about.add("~" + Ui.duration(c, t.estimate * 60L));
        String cost = "";
        for (Map.Entry<Long, String> e : t.fields.entrySet()) {
            Model.Field f = repo.field(e.getKey());
            if (f == null) continue;
            String v = FieldViews.show(c, f, e.getValue());
            if (f.kind == Model.Field.MONEY && cost.isEmpty()) cost = v;
            else about.add(f.name + ": " + v);
        }
        String text = String.join(" · ", about), right = cost;
        boolean done = Model.isClosed(kind);
        int color = t.priority == 0 ? Paper.PALE : PRIORITIES[Math.min(t.priority, PRIORITIES.length) - 1];
        String name = kind == Model.KIND_CANCELLED ? "✕ " + t.title : t.title, notes = details ? t.notes.trim() : "";
        add(x -> x.item(done && kind == Model.KIND_DONE, color, name, notes.isEmpty() ? text : text.isEmpty() ? notes : text + "\n" + notes, right, 0));
        if (!details) return;
        List<Model.Subtask> subs = repo.subtasks(t.id);
        for (Model.Subtask s : subs) add(x -> x.item(s.done, Paper.PALE, s.title, "", "", 1));
        if (!subs.isEmpty()) add(x -> x.space(5));
    }

    // ---------------------------------------------------------------- the week

    static Report review(Context c, Repo repo, LocalDate from) {
        Review w = Review.of(repo.tasks(), repo.kinds(), from, Ui.today(), ZoneId.systemDefault());
        Report r = new Report(c.getString(R.string.weekly_review), WeekPlan.range(from));
        long time = repo.tracked(Repo.millis(from, 0), Repo.millis(from.plusWeeks(1), 0));
        r.add(p -> p.figures(String.valueOf(w.done.size()), c.getString(R.string.stat_finished), String.valueOf(w.created), c.getString(R.string.stat_created),
                String.valueOf(w.slipped.size()), c.getString(R.string.slipped),
                w.best < 0 ? "–" : Ui.weekdayShort(from.plusDays(w.best).getDayOfWeek()), c.getString(R.string.best_day),
                time < 60 ? "–" : Ui.duration(c, time), c.getString(R.string.time_tracked)));
        r.list(c, repo, c.getString(R.string.finished_n, w.done.size()), w.done);
        r.list(c, repo, c.getString(R.string.slipped_n, w.slipped.size()), w.slipped);
        long first = from.toEpochDay(), last = Math.min(first + 6, Ui.today().toEpochDay());
        boolean head = false;
        for (Model.Habit h : repo.habits().all()) {
            int[] rate = Habits.rate(h, first, last);
            if (h.archived || rate[1] == 0) continue;
            if (!head) r.add(p -> p.heading(c.getString(R.string.habits)));
            head = true;
            r.add(p -> p.measure((h.emoji + " " + h.name).trim(), c.getString(R.string.n_of_m, rate[0], rate[1]), rate[0] / (float) rate[1], color(h.color)));
        }
        r.goalList(c, repo, true);
        r.list(c, repo, c.getString(R.string.week_after_n, w.next.size()), w.next);
        return r;
    }

    private void list(Context c, Repo repo, String heading, List<Model.Task> tasks) {
        if (tasks.isEmpty()) return;
        add(p -> p.heading(heading));
        for (Model.Task t : tasks) task(c, repo, t, true, false);
    }

    private static int color(int color) {
        return color == 0 ? Paper.BLUE : color | 0xFF000000;
    }

    // ---------------------------------------------------------------- notes, habits, goals

    static String name(Context c, Model.Note n) {
        return NotesPage.name(c, n);
    }

    static Report notes(Context c, String title, Collection<Model.Note> notes) {
        boolean one = notes.size() == 1;
        Report r = one ? new Report(name(c, notes.iterator().next()), today(c)) : new Report(title, today(c));
        if (notes.isEmpty()) r.add(p -> p.text(c.getString(R.string.nothing_here)));
        for (Model.Note n : notes) {
            if (!one) r.add(p -> p.heading(name(c, n) + (n.folder.isEmpty() ? "" : " · " + n.folder)));
            if (n.kind != Notes.KIND_LIST) {
                r.add(p -> p.text(n.body));
                continue;
            }
            for (Model.NoteItem i : n.items) {
                String s = n.prices && i.qty != 1 ? Notes.plain(i.qty) + " × " + i.title : i.title, right = n.prices && i.price != 0 ? Ui.money(c, i.cost()) : "";
                boolean done = i.done();
                r.add(p -> p.item(done, Paper.PALE, s, "", right, 0));
            }
            if (n.prices && Notes.total(n)[0] > 0) {
                String total = c.getString(R.string.total_x, Ui.money(c, Notes.total(n)[0]));
                r.add(p -> p.text(total));
            }
        }
        return r;
    }

    /** Day by day, the latest first. */
    static Report thoughts(Context c, Collection<Model.Note> thoughts) {
        Report r = new Report(c.getString(R.string.thoughts), today(c));
        if (thoughts.isEmpty()) r.add(p -> p.text(c.getString(R.string.nothing_here)));
        long day = Long.MIN_VALUE;
        for (Model.Note n : thoughts) {
            long d = Thoughts.day(n);
            if (d != day) r.add(p -> p.heading(Ui.longDay(d)));
            day = d;
            r.add(p -> {
                p.small(Thoughts.time(c, n) + (n.pinned ? " · ★" : ""));
                p.text(n.body);
                p.space(4);
            });
        }
        return r;
    }

    static Report habits(Context c, Repo repo) {
        Report r = new Report(c.getString(R.string.habits), today(c) + " · " + c.getString(R.string.last_30_days));
        long now = Ui.today().toEpochDay();
        boolean any = false;
        for (Model.Habit h : repo.habits().all()) {
            if (h.archived) continue;
            any = true;
            int[] rate = Habits.rate(h, now - 29, now);
            String about = c.getString(R.string.streak_and_best, Habits.streak(h, now), Habits.best(h, now));
            float part = rate[1] == 0 ? 0 : rate[0] / (float) rate[1];
            r.add(p -> {
                p.measure((h.emoji + " " + h.name).trim(), c.getString(R.string.n_of_m, rate[0], rate[1]) + " · " + Ui.percent(part), part, color(h.color));
                p.small(about);
                p.space(6);
            });
        }
        if (!any) r.add(p -> p.text(c.getString(R.string.nothing_here)));
        return r;
    }

    static Report goals(Context c, Repo repo) {
        Report r = new Report(c.getString(R.string.goals), today(c));
        if (repo.goals().all().isEmpty()) r.add(p -> p.text(c.getString(R.string.nothing_here)));
        r.goalList(c, repo, false);
        return r;
    }

    private void goalList(Context c, Repo repo, boolean open) {
        boolean head = !open;
        for (Model.Goal g : repo.goals().all()) {
            if (open && g.doneAt > 0) continue;
            if (!head) add(p -> p.heading(c.getString(R.string.goals)));
            head = true;
            String about = GoalViews.progress(c, g), notes = open ? "" : g.notes.trim();
            float part = g.progress();
            int color = color(g.color);
            add(p -> {
                p.measure((g.emoji + " " + g.name).trim(), Ui.percent(part), part, color);
                p.small(notes.isEmpty() ? about : about + "\n" + notes);
                p.space(6);
            });
        }
    }
}
