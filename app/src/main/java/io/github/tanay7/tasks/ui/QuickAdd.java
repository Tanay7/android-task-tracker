package io.github.tanay7.tasks.ui;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.QuickParse;
import io.github.tanay7.tasks.data.Repo;

/**
 * Add a task in one line ("Call Sam tomorrow 5pm !high #phone +Work"). The buttons under it show what
 * was understood and set the same things by tapping; #, + and ! suggest while typing. The keyboard's
 * Done adds and stays for the next task; several lines (a pasted list) make several tasks, or one
 * with a checklist.
 */
final class QuickAdd {

    /** What a new task starts with, from the page it is added on or the app that shared it. */
    static final class Defaults {
        long due = Model.NO_DATE;
        long project;
        long status;
        long tag = -1;
        long goal;
        /** Minute of the day, or -1. */
        int time = -1;
        int priority = -1;
        String text = "";
        String notes = "";
        /** Text from elsewhere (a page's title): words like "today" in it are not a date. */
        boolean plain;
        /** The line of a checklist (Notes page) that becomes this task, or 0. */
        long noteItem;

        void put(Intent i) {
            i.putExtra(TaskActivity.EXTRA_DUE, due);
            i.putExtra(TaskActivity.EXTRA_PROJECT, project);
            i.putExtra(TaskActivity.EXTRA_STATUS, status);
            i.putExtra(TaskActivity.EXTRA_GOAL, goal);
            if (tag > 0) i.putExtra(TaskActivity.EXTRA_TAGS, new long[]{tag});
            i.putExtra(TaskActivity.EXTRA_PRIORITY, priority);
        }

        Bundle save() {
            Bundle b = new Bundle();
            b.putLong("due", due);
            b.putLong("project", project);
            b.putLong("status", status);
            b.putLong("tag", tag);
            b.putLong("goal", goal);
            b.putInt("time", time);
            b.putInt("priority", priority);
            b.putString("text", text);
            b.putString("notes", notes);
            b.putBoolean("plain", plain);
            b.putLong("noteItem", noteItem);
            return b;
        }

        static Defaults from(Bundle b) {
            Defaults d = new Defaults();
            d.due = b.getLong("due", Model.NO_DATE);
            d.project = b.getLong("project");
            d.status = b.getLong("status");
            d.tag = b.getLong("tag", -1);
            d.goal = b.getLong("goal");
            d.time = b.getInt("time", -1);
            d.priority = b.getInt("priority", -1);
            d.text = b.getString("text", "");
            d.notes = b.getString("notes", "");
            d.plain = b.getBoolean("plain");
            d.noteItem = b.getLong("noteItem");
            return d;
        }
    }

    /** The screen it is shown on. */
    interface Host {
        /** After the dialog's Add. */
        void added(List<Long> ids, String message);

        /** Each task as it is added, also with the dialog staying open. */
        default void saved(Model.Task t) {}

        /** The dialog is gone; with {@code details}, the full editor opens with what it had. */
        default void closed(Intent details) {}
    }

    private static final int UNSET = Integer.MIN_VALUE;

    private final BaseActivity a;
    private final Repo repo;
    private final Defaults d;
    private final Host host;

    private EditText field;
    private FlowLayout chips;
    private LinearLayout suggestions;
    private HorizontalScrollView suggestionsBar;
    private TextView info;
    AlertDialog dialog;
    private Intent details;

    /** Set with the buttons; these win over the text and the defaults. */
    private boolean duePicked;
    private long pickedDue;
    private int pickedTime = UNSET, pickedPriority = UNSET;
    private long pickedProject = -1;
    private String pickedRepeat;
    private final Set<Long> pickedTags = new LinkedHashSet<>();
    private boolean checklist;
    private io.github.tanay7.tasks.data.Suggest past;
    private TextView like;
    private int pickedEstimate, rulesDone;
    private String files = "";
    /** What the text said before the last change. */
    private QuickParse.Result last = new QuickParse.Result();

    private QuickAdd(BaseActivity a, Repo repo, Defaults given, Host host) {
        this.a = a;
        this.repo = repo;
        this.d = given != null ? given : new Defaults();
        this.host = host;
    }

    static QuickAdd show(MainActivity a, Repo repo, Defaults given) {
        QuickAdd q = new QuickAdd(a, repo, given, new Host() {
            @Override
            public void added(List<Long> ids, String message) {
                if (ids.size() == 1) {
                    a.snack(message, a.getString(R.string.open), () ->
                            a.startActivity(new Intent(a, TaskActivity.class).putExtra(TaskActivity.EXTRA_ID, ids.get(0))));
                } else {
                    a.snack(message, a.getString(R.string.undo), () -> repo.purge(ids));
                }
            }

            @Override
            public void saved(Model.Task t) {
                if (given == null || given.noteItem == 0) return;
                repo.notes().remove(given.noteItem);
                given.noteItem = 0;
            }

            @Override
            public void closed(Intent details) {
                if (details != null) a.startActivity(details);
            }
        });
        a.quickAdd = q;
        q.open();
        return q;
    }

    /** As it was before a rotation (from {@link #save}). */
    static void restore(MainActivity a, Repo repo, Bundle b) {
        QuickAdd q = show(a, repo, Defaults.from(b));
        q.duePicked = b.getBoolean("duePicked");
        q.pickedDue = b.getLong("pickedDue");
        q.pickedTime = b.getInt("pickedTime", UNSET);
        q.pickedPriority = b.getInt("pickedPriority", UNSET);
        q.pickedEstimate = b.getInt("pickedEstimate");
        q.pickedProject = b.getLong("pickedProject", -1);
        q.pickedRepeat = b.getString("pickedRepeat");
        q.checklist = b.getBoolean("checklist");
        for (long id : b.getLongArray("pickedTags")) q.pickedTags.add(id);
        q.last = q.parse(lines(q.d.text).isEmpty() ? "" : lines(q.d.text).get(0));
        q.refresh();
    }

    static QuickAdd show(BaseActivity a, Repo repo, Defaults given, Host host) {
        QuickAdd q = new QuickAdd(a, repo, given, host);
        q.open();
        return q;
    }

    boolean showing() {
        return dialog != null && dialog.isShowing();
    }

    /** What is typed, for after a rotation; null when it is closed. */
    Bundle save() {
        if (!showing()) return null;
        d.text = field.getText().toString();
        Bundle b = d.save();
        b.putBoolean("duePicked", duePicked);
        b.putLong("pickedDue", pickedDue);
        b.putInt("pickedTime", pickedTime);
        b.putInt("pickedPriority", pickedPriority);
        b.putInt("pickedEstimate", pickedEstimate);
        b.putLong("pickedProject", pickedProject);
        b.putString("pickedRepeat", pickedRepeat);
        b.putBoolean("checklist", checklist);
        b.putLongArray("pickedTags", ids(pickedTags));
        return b;
    }

    private static long[] ids(Collection<Long> set) {
        long[] out = new long[set.size()];
        int k = 0;
        for (Long id : set) out[k++] = id;
        return out;
    }

    /** What is attached (from Share), shown with the rest. */
    void files(String names) {
        files = names;
        if (showing()) refresh();
    }

    private void open() {
        LinearLayout box = Kit.column(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        field = Kit.field(a);
        field.setHint(R.string.quick_add_hint);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setSingleLine(true);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE);
        // Done on the keyboard, but long text wraps and a pasted list keeps its lines
        field.setHorizontallyScrolling(false);
        field.setMaxLines(6);
        field.setTransformationMethod(null);
        box.addView(field, Kit.lp(Kit.MATCH, Kit.WRAP));

        suggestions = Kit.row(a);
        suggestionsBar = new HorizontalScrollView(a);
        suggestionsBar.setHorizontalScrollBarEnabled(false);
        suggestionsBar.addView(suggestions);
        suggestionsBar.setPadding(0, Ui.dp(a, 8), 0, 0);
        suggestionsBar.setVisibility(View.GONE);
        box.addView(suggestionsBar);

        chips = Kit.flow(a);
        chips.setPadding(0, Ui.dp(a, 10), 0, 0);
        box.addView(chips, Kit.lp(Kit.MATCH, Kit.WRAP));
        like = Kit.lines(Kit.text(a, "", 14, R.color.primary), 2);
        like.setGravity(android.view.Gravity.CENTER_VERTICAL);
        like.setMinHeight(Ui.dp(a, 44));
        like.setPadding(Ui.dp(a, 12), Ui.dp(a, 4), Ui.dp(a, 12), Ui.dp(a, 4));
        like.setBackgroundResource(R.drawable.bg_tip);
        like.setVisibility(View.GONE);
        LinearLayout.LayoutParams likeLp = Kit.lp(Kit.MATCH, Kit.WRAP);
        likeLp.topMargin = Ui.dp(a, 10);
        box.addView(like, likeLp);
        info = Kit.text(a, "", 12, R.color.text3);
        info.setPadding(0, Ui.dp(a, 10), 0, 0);
        info.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        box.addView(info);
        ScrollView sv = new ScrollView(a);
        sv.addView(box);

        dialog = BaseActivity.show(new AlertDialog.Builder(a).setTitle(R.string.new_task).setView(sv)
                .setPositiveButton(R.string.add, (dd, w) -> add(true))
                .setNeutralButton(R.string.details, (dd, w) -> details = details())
                .setNegativeButton(android.R.string.cancel, null));
        dialog.setOnDismissListener(x -> host.closed(details));
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                typed();
            }
        });
        field.setOnEditorActionListener((v, actionId, ev) -> {
            boolean enter = ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER;
            if (actionId != EditorInfo.IME_ACTION_DONE && !enter) return false;
            if (enter && ev.getAction() != KeyEvent.ACTION_DOWN) return true;
            if (field.getText().toString().trim().isEmpty()) dialog.dismiss();
            else add(false);
            return true;
        });
        field.setText(d.text);
        field.setSelection(field.length());
        typed();
        field.requestFocus();
        if (dialog.getWindow() != null) dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    // ---------------------------------------------------------------- what the task will be

    /** The tasks typed: one per line, without a list's bullets and numbers. */
    static List<String> lines(String text) {
        List<String> out = new ArrayList<>();
        String[] all = text.split("\\R");
        for (String l : all) {
            String s = l.trim();
            if (all.length > 1) s = s.replaceFirst("^(?:[-*•–·◦▪☐☑✓]|\\d{1,3}[.)])\\s+", "").replaceFirst("^\\[[ xX]?]\\s*", "").trim();
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    private QuickParse.Result parse(String line) {
        if (d.plain) {
            QuickParse.Result r = new QuickParse.Result();
            r.title = line;
            return r;
        }
        // "No date" on a text with a day in it: the word belongs to the title ("Read Today news")
        return QuickParse.parse(line, LocalDate.now(), !(duePicked && pickedDue == Model.NO_DATE));
    }

    /** The first line as it stands; what it says last wins over an older tap, and the other way round. */
    private void typed() {
        List<String> lines = lines(field.getText().toString());
        QuickParse.Result r = parse(lines.isEmpty() ? "" : lines.get(0));
        if (r.due != null && !r.due.equals(last.due)) duePicked = false;
        if (r.time >= 0 && r.time != last.time) pickedTime = UNSET;
        if (r.priority >= 0 && r.priority != last.priority) pickedPriority = UNSET;
        if (r.project != null && !r.project.equals(last.project)) pickedProject = -1;
        if (!r.repeat.isEmpty() && !r.repeat.equals(last.repeat)) pickedRepeat = null;
        last = r;
        suggest();
        refresh();
    }

    /** The task a line describes (not saved); a new project or tag in it is made. */
    private Model.Task build(String line) {
        QuickParse.Result r = parse(line);
        Model.Task t = new Model.Task();
        t.title = r.title;
        t.notes = d.notes;
        t.statusId = d.status > 0 ? d.status : repo.todoStatus();
        t.due = duePicked ? pickedDue : r.due != null ? r.due.toEpochDay() : d.due;
        t.dueTime = t.due == Model.NO_DATE ? Model.NO_TIME : pickedTime != UNSET ? pickedTime : r.time >= 0 ? r.time : d.time;
        t.repeat = t.due == Model.NO_DATE ? "" : pickedRepeat != null ? pickedRepeat : r.repeat;
        t.priority = pickedPriority != UNSET ? pickedPriority : r.priority >= 0 ? r.priority
                : d.priority >= 0 ? d.priority : a.prefs.defaultPriority();
        t.goalId = d.goal;
        t.estimate = pickedEstimate;
        t.projectId = d.project;
        if (pickedProject >= 0) {
            t.projectId = pickedProject;
        } else if (r.project != null) {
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
        for (Long id : pickedTags) if (!t.tagIds.contains(id) && repo.tag(id) != null) t.tagIds.add(id);
        for (String tag : r.tags) {
            long id = repo.tagId(tag, Ui.PALETTE[(repo.tags().size() * 5 + 3) % Ui.PALETTE.length]);
            if (!t.tagIds.contains(id)) t.tagIds.add(id);
        }
        return t;
    }

    // ---------------------------------------------------------------- buttons

    private void refresh() {
        List<String> lines = lines(field.getText().toString());
        QuickParse.Result r = last;
        chips.removeAllViews();
        if (lines.size() > 1) {
            chip(a.getString(R.string.as_checklist), checklist, v -> {
                checklist = !checklist;
                refresh();
            });
        }
        final long due = duePicked ? pickedDue : r.due != null ? r.due.toEpochDay() : d.due;
        final int time = pickedTime != UNSET ? pickedTime : r.time >= 0 ? r.time : d.time;
        chip("📅 " + (due == Model.NO_DATE ? a.getString(R.string.date) : Ui.day(a, due)), due != Model.NO_DATE,
                v -> Pickers.date(a, due, true, day -> {
                    duePicked = true;
                    pickedDue = day;
                    typed();
                }));
        if (due != Model.NO_DATE) {
            chip("⏰ " + (time >= 0 ? Ui.time(a, time) : a.getString(R.string.time)), time >= 0,
                    v -> {
                        if (time >= 0) {
                            pickedTime = Model.NO_TIME;
                            refresh();
                        } else Pickers.time(a, time, m -> {
                            pickedTime = m;
                            refresh();
                        });
                    });
        }
        final int p = pickedPriority != UNSET ? pickedPriority : r.priority >= 0 ? r.priority
                : d.priority >= 0 ? d.priority : a.prefs.defaultPriority();
        TextView flag = chip("⚑ " + (p > 0 ? Ui.priority(a, p) : a.getString(R.string.priority)), p > 0,
                v -> Pickers.priority(a, p, n -> {
                    pickedPriority = n;
                    refresh();
                }));
        if (p > 0) flag.setTextColor(Ui.priorityColor(a, p));
        boolean fresh = pickedProject < 0 && r.project != null && repo.projectByName(r.project) == null;
        Model.Project named = pickedProject < 0 && r.project != null ? repo.projectByName(r.project) : null;
        final long project = pickedProject >= 0 ? pickedProject : named != null ? named.id : fresh ? 0 : d.project;
        Model.Project pr = repo.project(project);
        chip(fresh ? a.getString(R.string.new_project_named, r.project)
                : pr != null ? (pr.emoji + " " + pr.name).trim() : "📁 " + a.getString(R.string.project), fresh || pr != null,
                v -> Pickers.project(a, repo, project, id -> {
                    pickedProject = Math.max(0, id);
                    refresh();
                }));
        StringBuilder tags = new StringBuilder();
        Set<Long> ids = new LinkedHashSet<>(pickedTags);
        if (d.tag > 0) ids.add(d.tag);
        for (Long id : ids) if (repo.tag(id) != null) tags.append(" #").append(repo.tag(id).name);
        for (String t : r.tags) {
            Model.Tag known = null;
            for (Model.Tag x : repo.tags()) if (x.name.equalsIgnoreCase(t)) known = x;
            if (known == null || !ids.contains(known.id)) tags.append(" #").append(t);
        }
        chip(tags.length() > 0 ? tags.substring(1) : "# " + a.getString(R.string.tags), tags.length() > 0,
                v -> Pickers.tags(a, repo, new LinkedHashSet<>(pickedTags), set -> {
                    pickedTags.clear();
                    pickedTags.addAll(set);
                    refresh();
                }));
        final String repeat = due == Model.NO_DATE ? "" : pickedRepeat != null ? pickedRepeat : r.repeat;
        chip("↻ " + (repeat.isEmpty() ? a.getString(R.string.repeat) : Ui.repeat(a, repeat)), !repeat.isEmpty(),
                v -> Pickers.repeat(a, repeat, due == Model.NO_DATE ? LocalDate.now().toEpochDay() : due, rule -> {
                    pickedRepeat = rule;
                    if (!rule.isEmpty() && due == Model.NO_DATE) {
                        duePicked = true;
                        pickedDue = io.github.tanay7.tasks.data.Recurrence.firstOnOrAfter(rule, LocalDate.now()).toEpochDay();
                    }
                    refresh();
                }));
        if (!files.isEmpty()) chips.addView(Kit.lines(Kit.text(a, "📎 " + files, 13, R.color.text2), 3));
        if (!d.notes.isEmpty()) {
            TextView note = Kit.lines(Kit.text(a, "📝 " + d.notes, 13, R.color.text2), 3);
            chips.addView(note);
        }
        before(lines.size() == 1 ? r.title : "", due, time, p, project, fresh, ids, r);
        int n = checklist ? Math.min(1, lines.size()) : lines.size();
        android.widget.Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        ok.setEnabled(n > 0);
        ok.setText(n > 1 ? a.getString(R.string.add_n, n) : a.getString(R.string.add));
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(n < 2);
        if (n > 0 || info.getTag() == null) {
            info.setTag(null);
            info.setTextColor(a.getColor(R.color.text3));
            info.setText(R.string.quick_add_help_sub);
            // the examples are for an empty line; then the room is for the keyboard
            info.setVisibility(n == 0 ? View.VISIBLE : View.GONE);
        }
    }

    /** Offers what similar tasks before it had and this one doesn't have yet. */
    private void before(String title, long due, int time, int priority, long project, boolean newProject, Set<Long> tags, QuickParse.Result r) {
        like.setVisibility(View.GONE);
        if (!a.prefs.suggest() || title.length() < 3 || d.plain) return;
        if (past == null) past = new io.github.tanay7.tasks.data.Suggest(repo.tasks());
        io.github.tanay7.tasks.data.Suggest.Idea idea = past.of(title, LocalDate.now());
        if (idea == null) return;
        List<String> says = new ArrayList<>();
        List<Runnable> does = new ArrayList<>();
        if (due == Model.NO_DATE && !duePicked && idea.due != Model.NO_DATE) {
            says.add(Ui.day(a, idea.due) + (idea.time >= 0 ? ", " + Ui.time(a, idea.time) : ""));
            does.add(() -> {
                duePicked = true;
                pickedDue = idea.due;
                if (idea.time >= 0) pickedTime = idea.time;
            });
        } else if (due != Model.NO_DATE && time < 0 && pickedTime == UNSET && idea.time >= 0) {
            says.add(Ui.time(a, idea.time));
            does.add(() -> pickedTime = idea.time);
        }
        if (pickedPriority == UNSET && r.priority < 0 && idea.priority > priority) {
            says.add(Ui.priority(a, idea.priority));
            does.add(() -> pickedPriority = idea.priority);
        }
        Model.Project p = repo.project(idea.project);
        if (project == 0 && pickedProject < 0 && !newProject && p != null && !p.archived) {
            says.add((p.emoji + " " + p.name).trim());
            does.add(() -> pickedProject = p.id);
        }
        for (Long id : idea.tags) {
            if (tags.contains(id) || repo.tag(id) == null || r.tags.contains(repo.tag(id).name)) continue;
            says.add("#" + repo.tag(id).name);
            does.add(() -> pickedTags.add(id));
        }
        if (idea.estimate > 0 && pickedEstimate == 0) {
            says.add("~" + Ui.duration(a, idea.estimate * 60L));
            does.add(() -> pickedEstimate = idea.estimate);
        }
        if (says.isEmpty()) return;
        like.setText(a.getString(R.string.like_before, String.join(" · ", says)));
        like.setContentDescription(a.getString(R.string.like_before_desc, String.join(", ", says)));
        like.setOnClickListener(v -> {
            for (Runnable x : does) x.run();
            Ui.tick(v);
            refresh();
        });
        like.setVisibility(View.VISIBLE);
    }

    private TextView chip(String text, boolean on, View.OnClickListener l) {
        TextView chip = Kit.chip(a, text, on, l);
        chip.setMaxWidth(Ui.dp(a, 240));
        chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
        chips.addView(chip);
        return chip;
    }

    // ---------------------------------------------------------------- suggestions

    /** The word at the cursor, when it starts with #, +, @ or !: {start, end}; else null. */
    static int[] wordAt(String s, int cursor) {
        int from = Math.max(0, Math.min(cursor, s.length())), to = from;
        while (from > 0 && !Character.isWhitespace(s.charAt(from - 1))) from--;
        while (to < s.length() && !Character.isWhitespace(s.charAt(to))) to++;
        return from < to && "#+@!".indexOf(s.charAt(from)) >= 0 ? new int[]{from, to} : null;
    }

    private void suggest() {
        suggestions.removeAllViews();
        String s = field.getText().toString();
        int[] w = wordAt(s, field.getSelectionEnd());
        if (w != null) {
            String typed = s.substring(w[0] + 1, w[1]).toLowerCase(Locale.ROOT).replace('_', ' ');
            switch (s.charAt(w[0])) {
                case '#':
                    for (Model.Tag t : repo.tags()) {
                        if (matches(t.name, typed)) suggestion("#" + t.name, t.color, w, () -> pickedTags.add(t.id));
                    }
                    break;
                case '!':
                    for (int p = Model.P_URGENT; p >= Model.P_LOW; p--) {
                        final int pr = p;
                        if (matches(Ui.priority(a, p), typed)) {
                            suggestion(Ui.priority(a, p), Ui.priorityColor(a, p), w, () -> pickedPriority = pr);
                        }
                    }
                    break;
                default:
                    for (Model.Project p : repo.activeProjects()) {
                        if (matches(p.name, typed)) {
                            suggestion((p.emoji + " " + p.name).trim(), p.color, w, () -> pickedProject = p.id);
                        }
                    }
                    break;
            }
        }
        suggestionsBar.setVisibility(suggestions.getChildCount() > 0 ? View.VISIBLE : View.GONE);
        suggestionsBar.scrollTo(0, 0);
    }

    private static boolean matches(String name, String typed) {
        return name.toLowerCase(Locale.ROOT).contains(typed);
    }

    private void suggestion(String label, int color, int[] word, Runnable pick) {
        if (suggestions.getChildCount() >= 12) return;
        LinearLayout.LayoutParams lp = Kit.lp(Kit.WRAP, Kit.WRAP);
        lp.setMarginEnd(Ui.dp(a, 8));
        suggestions.addView(Kit.colorChip(a, label, color, false, v -> {
            pick.run();
            // the word did its work: its button shows it now
            Editable text = field.getText();
            int end = Math.min(word[1], text.length());
            if (end < text.length()) end++;
            text.delete(Math.min(word[0], end), end);
        }), lp);
    }

    // ---------------------------------------------------------------- adding

    private void add(boolean close) {
        List<String> lines = lines(field.getText().toString());
        if (lines.isEmpty()) return;
        List<Long> ids = new ArrayList<>();
        String title = "";
        if (checklist && lines.size() > 1) {
            Model.Task t = build(lines.get(0));
            List<Model.Subtask> subs = new ArrayList<>();
            for (String l : lines.subList(1, lines.size())) {
                Model.Subtask s = new Model.Subtask();
                s.title = l;
                s.position = subs.size();
                subs.add(s);
            }
            save(t, subs, ids);
            title = t.title;
        } else {
            for (String l : lines) {
                Model.Task t = build(l);
                save(t, null, ids);
                title = t.title;
            }
        }
        String message = ids.size() == 1 ? a.getString(R.string.added_task, title) : a.getString(R.string.added_n, ids.size());
        if (rulesDone > 0) message += " · " + a.getResources().getQuantityString(R.plurals.rules_applied, rulesDone, rulesDone);
        rulesDone = 0;
        if (close) {
            host.added(ids, message);
            return;
        }
        duePicked = checklist = false;
        pickedTime = pickedPriority = UNSET;
        pickedProject = -1;
        pickedRepeat = null;
        pickedEstimate = 0;
        past = null;
        pickedTags.clear();
        d.notes = "";
        d.plain = false;
        info.setTag("added");
        field.setText("");
        info.setVisibility(View.VISIBLE);
        info.setTextColor(Appearance.ink(a.getColor(R.color.success)));
        info.setText(a.getString(R.string.added_next, message));
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText(R.string.done);
    }

    private void save(Model.Task t, List<Model.Subtask> subs, Collection<Long> ids) {
        rulesDone += repo.save(t, subs).rules.size();
        ids.add(t.id);
        host.saved(t);
    }

    /** The full editor with what is typed. */
    private Intent details() {
        String text = field.getText().toString();
        Model.Task t = build(lines(text).isEmpty() ? "" : lines(text).get(0));
        Intent i = new Intent(a, TaskActivity.class).putExtra(TaskActivity.EXTRA_TITLE, t.title)
                .putExtra(TaskActivity.EXTRA_NOTES, t.notes).putExtra(TaskActivity.EXTRA_DUE, t.due)
                .putExtra(TaskActivity.EXTRA_TIME, t.dueTime).putExtra(TaskActivity.EXTRA_PRIORITY, t.priority)
                .putExtra(TaskActivity.EXTRA_PROJECT, t.projectId).putExtra(TaskActivity.EXTRA_STATUS, t.statusId)
                .putExtra(TaskActivity.EXTRA_REPEAT, t.repeat).putExtra(TaskActivity.EXTRA_GOAL, t.goalId);
        return i.putExtra(TaskActivity.EXTRA_TAGS, ids(t.tagIds));
    }
}
