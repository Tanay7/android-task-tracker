package io.github.tanay7.tasks.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.TextWatcher;
import android.text.style.BackgroundColorSpan;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Notes;
import io.github.tanay7.tasks.data.TaskQuery;

/** Everything in one search: tasks (finished ones too), notes and lists, names of files, goals and habits. */
public class SearchActivity extends TaskScreen {

    /** What to look for at once. */
    static final String EXTRA_TEXT = "text";
    private static final int ALL = 0, MOST = 40;

    private EditText field;
    private LinearLayout chips, results;
    private int only = ALL;
    private final Runnable search = this::fill;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout list = screen(getString(R.string.search_all));
        help("everything");
        field = Kit.field(this);
        field.setHint(R.string.search_all_hint);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        list.addView(field, Kit.lp(Kit.MATCH, Kit.WRAP));
        chips = Kit.row(this);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chips);
        hs.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
        list.addView(hs);
        results = Kit.column(this);
        list.addView(results, Kit.lp(Kit.MATCH, Kit.WRAP));
        if (state != null) {
            only = state.getInt("only");
            field.setText(state.getString("text"));
        } else {
            String start = getIntent().getStringExtra(EXTRA_TEXT);
            if (start != null) field.setText(start);
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        field.requestFocus();
        field.setSelection(field.length());
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                // after a short pause: typing stays quick with thousands of tasks
                field.removeCallbacks(search);
                field.postDelayed(search, 120);
            }
        });
        repo.addListener(this);
        fill();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("only", only);
        out.putString("text", field.getText().toString());
    }

    @Override
    protected void onDestroy() {
        repo.removeListener(this);
        super.onDestroy();
    }

    @Override
    public void onDataChanged() {
        results.post(search);
    }

    private static String low(String s) {
        return s.toLowerCase(Locale.getDefault());
    }

    private static boolean has(String text, String[] words) {
        String t = low(text);
        for (String w : words) if (!t.contains(w)) return false;
        return true;
    }

    private void fill() {
        field.removeCallbacks(search);
        chips.removeAllViews();
        results.removeAllViews();
        String text = field.getText().toString().trim();
        if (text.isEmpty()) {
            results.addView(Kit.empty(this, "🔎", getString(R.string.search_all_empty), getString(R.string.search_all_sub), null, null));
            return;
        }
        String[] words = low(text).split("\\s+");
        List<List<View>> found = new ArrayList<>();
        found.add(tasks(text));
        found.add(notes(words));
        found.add(thoughts(words));
        found.add(drawings(words));
        found.add(files(words));
        found.add(others(words));
        int[] names = {R.string.tab_tasks, R.string.tab_notes, R.string.thoughts, R.string.drawings, R.string.files, R.string.goals_and_habits};
        int total = 0;
        for (List<View> f : found) total += f.size();
        chip(getString(R.string.all_n, total), 0);
        for (int i = 0; i < found.size(); i++) if (!found.get(i).isEmpty()) chip(getString(names[i]) + " " + found.get(i).size(), i + 1);
        boolean any = false;
        for (int i = 0; i < found.size(); i++) {
            List<View> f = found.get(i);
            if (f.isEmpty() || only != ALL && only != i + 1) continue;
            any = true;
            results.addView(Kit.label(this, getString(names[i])));
            LinearLayout card = Kit.card(this);
            card.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 4));
            int most = only == ALL ? MOST / 2 : MOST * 5;
            for (View v : f.subList(0, Math.min(most, f.size()))) card.addView(v);
            if (f.size() > most) {
                final int k = i + 1;
                card.addView(Kit.button(this, getString(R.string.show_all_n, f.size()), 2, v -> {
                    only = k;
                    fill();
                }));
            }
            results.addView(card, Kit.lp(Kit.MATCH, Kit.WRAP));
        }
        if (!any) {
            if (total > 0) {
                only = ALL;
                fill();
                return;
            }
            results.addView(Kit.empty(this, "🤷", getString(R.string.nothing_found), getString(R.string.nothing_found_sub), null, null));
        }
    }

    private void chip(String name, int which) {
        LinearLayout.LayoutParams lp = Kit.lp(Kit.WRAP, Kit.WRAP);
        lp.setMarginEnd(Ui.dp(this, 8));
        chips.addView(Kit.chip(this, name, only == which, v -> {
            only = which;
            fill();
        }), lp);
    }

    private List<View> tasks(String text) {
        TaskQuery q = new TaskQuery();
        q.text = text;
        q.showClosed = true;
        Map<Long, Integer> pos = new HashMap<>();
        for (Model.Status s : repo.statuses()) pos.put(s.id, s.position);
        List<Model.Task> found = q.apply(repo.tasks(), repo.kinds(), pos, Ui.today(), TasksPage.lookup(repo));
        List<View> out = new ArrayList<>();
        for (Model.Task t : found) out.add(out.size() < MOST * 5 ? TaskRow.build(this, repo, this, t, true, prefs.compact()) : new View(this));
        return out;
    }

    /** The text with what was searched for lit up, from a little before the first of it. */
    private CharSequence lit(String s, String[] words, boolean cut) {
        String text = s.replaceAll("\\s+", " ").trim();
        int first = -1;
        for (String w : words) {
            int i = low(text).indexOf(w);
            if (i >= 0 && (first < 0 || i < first)) first = i;
        }
        if (cut && first > 40) text = "…" + text.substring(first - 30);
        if (text.length() > 200) text = text.substring(0, 200);
        SpannableString out = new SpannableString(text);
        String l = low(text);
        // some letters change their length in lower case: then it stays plain
        if (l.length() != text.length()) return out;
        for (String w : words) {
            for (int i = l.indexOf(w); i >= 0 && !w.isEmpty(); i = l.indexOf(w, i + w.length())) {
                out.setSpan(new BackgroundColorSpan(getColor(R.color.primary_container)), i, i + w.length(), 0);
            }
        }
        return out;
    }

    private View row(int icon, int color, CharSequence title, CharSequence sub, Runnable open) {
        LinearLayout row = Kit.listRow(this, Kit.glyph(this, icon, color, 36), title, sub, null);
        Kit.clickable(row, v -> open.run());
        return row;
    }

    private List<View> notes(String[] words) {
        List<View> out = new ArrayList<>();
        for (Model.Note n : repo.notes().all()) {
            String all = Notes.text(n);
            if (!has(n.title + " " + n.folder + " " + all, words)) continue;
            String title = n.title.isEmpty() ? all.trim().isEmpty() ? getString(R.string.note) : all.trim().split("\\R")[0] : n.title;
            out.add(row(n.kind == Notes.KIND_LIST ? R.drawable.ic_checklist : R.drawable.ic_note, n.color != 0 ? Appearance.ink(n.color)
                    : getColor(R.color.primary), lit(title, words, false), lit(all, words, true), () -> openNote(n)));
        }
        return out;
    }

    private List<View> thoughts(String[] words) {
        List<View> out = new ArrayList<>();
        for (Model.Note n : repo.notes().thoughts()) {
            if (!has(n.body, words)) continue;
            out.add(row(R.drawable.ic_thought, getColor(R.color.primary), lit(n.body, words, true), Ui.dateTime(this, n.created),
                    () -> Thoughts.open(this, repo, n)));
        }
        return out;
    }

    private List<View> drawings(String[] words) {
        List<View> out = new ArrayList<>();
        for (Model.Note n : repo.notes().drawings()) {
            if (!has(n.title, words)) continue;
            out.add(row(R.drawable.ic_draw, getColor(R.color.primary), lit(n.title, words, false), Ui.dateTime(this, n.created),
                    () -> startActivity(DrawActivity.open(this, n.id))));
        }
        return out;
    }

    private void openNote(Model.Note n) {
        startActivity(new Intent(this, NoteActivity.class).putExtra(NoteActivity.EXTRA_ID, n.id));
    }

    private List<View> files(String[] words) {
        List<View> out = new ArrayList<>();
        for (Model.Attachment f : repo.files()) {
            if (!has(f.name, words)) continue;
            Model.Task t = f.taskId > 0 ? repo.task(f.taskId) : null;
            Model.Note n = f.noteId > 0 ? repo.notes().get(f.noteId) : null;
            // a drawing is found by its own name
            if (n == null ? t == null || t.deleted != 0 : n.kind == Notes.KIND_DRAWING) continue;
            String owner = t != null ? t.title : n.title.isEmpty() ? getString(R.string.note) : n.title;
            out.add(row(f.isImage() ? R.drawable.ic_image : R.drawable.ic_file, getColor(R.color.primary), lit(f.name, words, false),
                    getString(R.string.file_of, owner), () -> {
                        if (t != null) open(t);
                        else openNote(n);
                    }));
        }
        return out;
    }

    private List<View> others(String[] words) {
        List<View> out = new ArrayList<>();
        for (Model.Goal g : repo.goals().all()) {
            if (has(g.name + " " + g.notes, words)) {
                out.add(row(R.drawable.ic_target, g.color == 0 ? getColor(R.color.primary) : Appearance.ink(g.color), lit(g.name, words, false), GoalViews.progress(this, g),
                        () -> startActivity(GoalsActivity.open(this, g.id))));
            }
        }
        for (Model.Habit h : repo.habits().all()) {
            if (has(h.name, words)) {
                out.add(row(R.drawable.ic_flame, h.color == 0 ? getColor(R.color.primary) : Appearance.ink(h.color), lit(h.name, words, false), HabitViews.about(this, h), () -> More.habits(this)));
            }
        }
        return out;
    }
}
