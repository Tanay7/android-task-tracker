package io.github.tanay7.tasks.data;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Tables for Excel, Sheets or LibreOffice (UTF-8 with a mark so that Excel reads it right). */
public final class Csv {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT);

    private final StringBuilder b = new StringBuilder("\uFEFF");

    private Csv(String[] header, List<String> more) {
        List<Object> h = new ArrayList<>(Arrays.asList(header));
        h.addAll(more);
        row(h);
    }

    /** One row per task, with a column for each field of one's own. */
    public static void tasks(Repo repo, Collection<Model.Task> tasks, OutputStream out, String[] header, String[] priorityNames) throws IOException {
        List<Model.Field> fields = repo.fields();
        List<String> names = new ArrayList<>();
        for (Model.Field f : fields) names.add(f.name);
        Csv csv = new Csv(header, names);
        for (Model.Task t : tasks) {
            Model.Project p = repo.project(t.projectId);
            Model.Goal g = t.goalId > 0 ? repo.goals().get(t.goalId) : null;
            StringBuilder tags = new StringBuilder();
            for (Long id : t.tagIds) {
                Model.Tag tag = repo.tag(id);
                if (tag != null) tags.append(tags.length() > 0 ? ", " : "").append(tag.name);
            }
            List<Object> row = new ArrayList<>(Arrays.asList(t.title, repo.status(t.statusId).name,
                    priorityNames[Math.max(0, Math.min(priorityNames.length - 1, t.priority))],
                    p == null ? "" : p.name, tags, day(t.due),
                    t.dueTime >= 0 ? String.format(Locale.ROOT, "%02d:%02d", t.dueTime / 60, t.dueTime % 60) : "",
                    time(t.created), time(t.completed),
                    t.estimate > 0 ? t.estimate : "", t.spent > 0 ? Math.round(t.spent / 60.0) : "",
                    t.repeat, t.subTotal > 0 ? t.subDone + "/" + t.subTotal : "", t.notes, day(t.start), g == null ? "" : g.name));
            for (Model.Field f : fields) {
                String v = t.fields.get(f.id);
                double n = v != null && (f.kind == Model.Field.MONEY || f.kind == Model.Field.NUMBER) ? Fields.number(v) : Double.NaN;
                // a number to count with: 1234.5 however it was typed
                row.add(v == null ? "" : Double.isNaN(n) ? v : new Number(n));
            }
            csv.row(row);
        }
        csv.write(out);
    }

    /** One row per line of a checklist, and one per plain note. */
    public static void notes(Collection<Model.Note> notes, OutputStream out, String[] header) throws IOException {
        Csv csv = new Csv(header, new ArrayList<>());
        for (Model.Note n : notes) {
            if (n.kind != Notes.KIND_LIST || n.items.isEmpty()) {
                csv.row(Arrays.asList(n.title, n.folder, n.kind == Notes.KIND_LIST ? "" : n.body, "", "", "", "", time(n.created), time(n.updated)));
                continue;
            }
            for (Model.NoteItem i : n.items) {
                csv.row(Arrays.asList(n.title, n.folder, i.title, time(i.doneAt), new Number(i.qty), i.price == 0 ? "" : new Number(i.price),
                        i.price == 0 ? "" : new Number(i.cost()), time(n.created), time(n.updated)));
            }
        }
        csv.write(out);
    }

    /** One row per thought: when, what, and 1 for a star. */
    public static void thoughts(Collection<Model.Note> thoughts, OutputStream out, String[] header) throws IOException {
        Csv csv = new Csv(header, new ArrayList<>());
        for (Model.Note n : thoughts) csv.row(Arrays.asList(time(n.created), n.body, n.pinned ? 1 : 0));
        csv.write(out);
    }

    /** One row per habit and day it was done on. */
    public static void habits(Collection<Model.Habit> habits, OutputStream out, String[] header) throws IOException {
        Csv csv = new Csv(header, new ArrayList<>());
        for (Model.Habit h : habits) {
            for (Map.Entry<Long, Integer> e : h.log.entrySet()) {
                csv.row(Arrays.asList(h.name, day(e.getKey()), e.getValue(), h.target, e.getValue() >= h.target ? 1 : 0));
            }
        }
        csv.write(out);
    }

    public static void goals(Collection<Model.Goal> goals, OutputStream out, String[] header) throws IOException {
        Csv csv = new Csv(header, new ArrayList<>());
        for (Model.Goal g : goals) {
            csv.row(Arrays.asList(g.name, day(g.target), g.total, g.done, Math.round(g.progress() * 100) + "%", time(g.doneAt), g.notes));
        }
        csv.write(out);
    }

    private static String day(long day) {
        return day == Model.NO_DATE ? "" : LocalDate.ofEpochDay(day).toString();
    }

    private static String time(long at) {
        return at > 0 ? Repo.dateTime(at).format(TIME) : "";
    }

    /** A real number, which may begin with a minus. */
    private static final class Number {
        final String text;

        Number(double n) {
            text = Notes.plain(n);
        }
    }

    private void row(List<?> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) b.append(',');
            Object c = cells.get(i);
            b.append(c instanceof Number ? ((Number) c).text : cell(String.valueOf(c)));
        }
        b.append("\r\n");
    }

    static String cell(String s) {
        // a leading = + - @ (or a tab before one) would make a spreadsheet run it as a formula
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    private void write(OutputStream out) throws IOException {
        out.write(b.toString().getBytes(StandardCharsets.UTF_8));
        out.flush();
    }
}
