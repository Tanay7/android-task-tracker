package io.github.tanay7.tasks.ui;

import android.app.AlertDialog;
import android.content.Intent;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Notes;
import io.github.tanay7.tasks.data.Repo;

/**
 * The thoughts of the day, a part of the Notes page: a field to write one down, and all of them by
 * day with their time. The rows and dialogs are used on the other screens too.
 */
final class Thoughts {

    private static final int STEP = 100, PREVIEW = 600, TAGS = 12;
    private static final String STAR = "*";

    private final MainActivity a;
    private final Repo repo;
    private final Notes notes;
    final LinearLayout view;
    private final EditText field, search;
    private final View save;
    private final LinearLayout chips, stream;
    private final View chipScroll;
    /** What is shown: null for all, {@link #STAR} for those with a star, or a tag. */
    private String only;
    private int shown = STEP;

    Thoughts(MainActivity a) {
        this.a = a;
        repo = a.repo;
        notes = repo.notes();
        view = Kit.column(a);

        LinearLayout box = Kit.card(a);
        box.setPadding(Ui.dp(a, 12), Ui.dp(a, 12), Ui.dp(a, 12), Ui.dp(a, 12));
        field = field(a);
        field.setMinLines(2);
        field.setMaxLines(10);
        box.addView(field);
        save = Kit.button(a, a.getString(R.string.save), 0, v -> save());
        LinearLayout.LayoutParams bl = Kit.lp(Kit.WRAP, Kit.WRAP);
        bl.gravity = Gravity.END;
        bl.topMargin = Ui.dp(a, 10);
        box.addView(save, bl);
        view.addView(box, Page.cardLp(a));
        field.addTextChangedListener(new NotesPage.Typed(this::typed));

        search = Kit.field(a);
        search.setHint(R.string.search_thoughts);
        search.setSingleLine(true);
        search.addTextChangedListener(new NotesPage.Typed(this::refresh));
        view.addView(search, Page.cardLp(a));
        chips = Kit.row(a);
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chips);
        view.addView(chipScroll = hs);
        stream = Kit.column(a);
        view.addView(stream, Kit.lp(Kit.MATCH, Kit.WRAP));
        typed();
    }

    /** What is typed is kept until it is saved, also when Android closes the app. */
    private void typed() {
        String s = field.getText().toString();
        if (field.hasFocus()) a.prefs.thoughtDraft(s);
        save.setVisibility(s.trim().isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void save() {
        long id = notes.think(field.getText().toString());
        if (id == 0) return;
        a.prefs.thoughtDraft("");
        field.setText("");
        Ui.tick(field);
        // it shows, whatever was looked at before
        only = null;
        if (search.length() > 0) search.setText("");
    }

    /** The floating button: the field, with the keyboard. */
    void write() {
        field.requestFocus();
        if (a.getWindow().getInsetsController() != null) a.getWindow().getInsetsController().show(WindowInsets.Type.ime());
    }

    // ---------------------------------------------------------------- the list

    void refresh() {
        List<Model.Note> all = notes.thoughts();
        // written over another page, or saved there
        if (!field.hasFocus() && !field.getText().toString().equals(a.prefs.thoughtDraft())) {
            field.setText(a.prefs.thoughtDraft());
            field.setSelection(field.length());
        }
        String find = search.getText().toString().trim().toLowerCase(Locale.getDefault());
        search.setVisibility(all.size() >= NotesPage.SEARCH_FROM || !find.isEmpty() ? View.VISIBLE : View.GONE);
        filters(all);
        stream.removeAllViews();
        List<Model.Note> some = new ArrayList<>();
        for (Model.Note n : all) {
            if (STAR.equals(only) ? !n.pinned : only != null && !Notes.tagged(n.body, only)) continue;
            if (find.isEmpty() || n.body.toLowerCase(Locale.getDefault()).contains(find)) some.add(n);
        }
        if (all.isEmpty()) {
            stream.addView(Kit.empty(a, "💭", a.getString(R.string.no_thoughts), a.getString(R.string.no_thoughts_sub), null, null));
            return;
        }
        if (some.isEmpty()) {
            TextView t = Kit.text(a, a.getString(R.string.no_thoughts_found), 15, R.color.text2);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(a, 32), 0, 0);
            stream.addView(t, Kit.lp(Kit.MATCH, Kit.WRAP));
            return;
        }
        if (only == null && find.isEmpty()) lookBack();
        long day = Long.MIN_VALUE;
        LinearLayout card = null;
        int n = Math.min(shown, some.size());
        for (Model.Note t : some.subList(0, n)) {
            long d = day(t);
            if (d != day) {
                day = d;
                TextView label = Kit.label(a, Ui.day(a, d));
                label.setAccessibilityHeading(true);
                stream.addView(label);
                card = Kit.card(a);
                card.setPadding(Ui.dp(a, 6), Ui.dp(a, 4), Ui.dp(a, 6), Ui.dp(a, 4));
                stream.addView(card, Kit.lp(Kit.MATCH, Kit.WRAP));
            } else {
                card.addView(Kit.divider(a));
            }
            card.addView(row(a, repo, t, 10));
        }
        if (n < some.size()) {
            stream.addView(Kit.button(a, a.getString(R.string.older_thoughts, some.size() - n), 2, v -> {
                shown += STEP;
                refresh();
            }));
        }
    }

    private void filters(List<Model.Note> all) {
        int stars = 0;
        for (Model.Note n : all) if (n.pinned) stars++;
        List<String> tags = notes.thoughtTags();
        if (STAR.equals(only) ? stars == 0 : only != null && !tags.contains(only)) only = null;
        chips.removeAllViews();
        chipScroll.setVisibility(stars == 0 && tags.isEmpty() ? View.GONE : View.VISIBLE);
        filter(a.getString(R.string.all_n, all.size()), null);
        if (stars > 0) filter("★ " + stars, STAR);
        for (String t : tags.subList(0, Math.min(TAGS, tags.size()))) filter("#" + t, t);
        if (only != null && !STAR.equals(only) && tags.indexOf(only) >= TAGS) filter("#" + only, only);
    }

    private void filter(String name, String what) {
        LinearLayout.LayoutParams lp = Kit.lp(Kit.WRAP, Kit.WRAP);
        lp.setMarginEnd(Ui.dp(a, 8));
        View chip = Kit.chip(a, name, java.util.Objects.equals(only, what), v -> {
            only = what;
            shown = STEP;
            refresh();
        });
        if (STAR.equals(what)) chip.setContentDescription(a.getString(R.string.with_star));
        chips.addView(chip, lp);
    }

    /** One from this day a week, a month or some years ago. */
    private void lookBack() {
        Model.Note old = notes.lookBack(Ui.today());
        if (old == null) return;
        LinearLayout card = Kit.card(a);
        card.addView(Kit.meta(a, R.drawable.ic_history, a.getString(R.string.looking_back, Ui.day(a, day(old))), a.getColor(R.color.primary)));
        TextView t = Kit.lines(Kit.text(a, words(a, old), 15, R.color.text), 4);
        t.setPadding(0, Ui.dp(a, 6), 0, 0);
        card.addView(t);
        Kit.tappableCard(card, v -> open(a, repo, old));
        LinearLayout.LayoutParams lp = Page.cardLp(a);
        lp.topMargin = Ui.dp(a, 8);
        stream.addView(card, lp);
    }

    // ---------------------------------------------------------------- used on other screens

    static long day(Model.Note n) {
        return Repo.dateTime(n.created).toLocalDate().toEpochDay();
    }

    static String time(android.content.Context c, Model.Note n) {
        java.time.LocalDateTime t = Repo.dateTime(n.created);
        return Ui.time(c, t.getHour() * 60 + t.getMinute());
    }

    /** The text with its #words in colour. */
    private static CharSequence words(BaseActivity a, Model.Note n) {
        String s = n.body.length() > PREVIEW ? n.body.substring(0, PREVIEW) + "…" : n.body;
        SpannableString out = new SpannableString(s);
        for (int[] t : Notes.tags(s)) out.setSpan(new ForegroundColorSpan(a.getColor(R.color.primary)), t[0], t[1], 0);
        return out;
    }

    /** The time it came up and the thought; a tap opens it. */
    static View row(BaseActivity a, Repo repo, Model.Note n, int lines) {
        LinearLayout row = Kit.row(a);
        row.setGravity(Gravity.TOP);
        row.setMinimumHeight(Ui.dp(a, 48));
        row.setPadding(Ui.dp(a, 8), Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12));
        TextView time = Kit.single(Kit.text(a, time(a, n), 13, R.color.text3));
        time.setFontFeatureSettings("tnum");
        // the texts line up, whatever the time
        time.setMinWidth((int) Math.ceil(time.getPaint().measureText(Ui.time(a, 23 * 60 + 58))));
        time.setPadding(0, Ui.dp(a, 2), 0, 0);
        row.addView(time);
        row.addView(Kit.hspace(a, 12));
        LinearLayout texts = Kit.column(a);
        texts.addView(Kit.lines(Kit.text(a, words(a, n), 16, R.color.text), lines));
        if (n.remindAt > System.currentTimeMillis()) {
            TextView bell = Kit.meta(a, R.drawable.ic_bell, Ui.dateTime(a, n.remindAt), a.getColor(R.color.primary));
            bell.setPadding(0, Ui.dp(a, 4), 0, 0);
            texts.addView(bell);
        }
        row.addView(texts, Kit.weight(1));
        if (n.pinned) {
            View star = Kit.vector(a, R.drawable.ic_star, a.getColor(R.color.warning), 18);
            star.setContentDescription(a.getString(R.string.with_star));
            row.addView(star);
        }
        Kit.clickable(row, v -> open(a, repo, n));
        return row;
    }

    private static EditText field(BaseActivity a) {
        EditText e = Kit.field(a);
        e.setHint(R.string.thought_hint);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(Notes.MAX_TEXT)});
        return e;
    }

    /**
     * Writes one down over any screen. Tapped away, the text waits for the next time; Cancel drops it.
     * {@code saved} runs once it is kept.
     */
    static AlertDialog write(BaseActivity a, Repo repo, Runnable saved) {
        LinearLayout box = Kit.column(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        EditText e = field(a);
        e.setMinLines(3);
        e.setMaxLines(10);
        e.setText(a.prefs.thoughtDraft());
        e.setSelection(e.length());
        e.addTextChangedListener(new NotesPage.Typed(() -> a.prefs.thoughtDraft(e.getText().toString())));
        box.addView(e);
        AlertDialog d = BaseActivity.show(new AlertDialog.Builder(a).setTitle(R.string.new_thought).setView(box)
                .setPositiveButton(R.string.save, (dd, w) -> {
                    a.prefs.thoughtDraft("");
                    if (repo.notes().think(e.getText().toString()) != 0) saved.run();
                })
                .setNegativeButton(android.R.string.cancel, (dd, w) -> a.prefs.thoughtDraft("")));
        e.requestFocus();
        if (d.getWindow() != null) d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        return d;
    }

    /** One thought: to change it, and what can become of it. */
    static void open(BaseActivity a, Repo repo, Model.Note shown) {
        final Notes notes = repo.notes();
        final Model.Note n = notes.get(shown.id);
        if (n == null) return;
        LinearLayout box = Kit.column(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        EditText e = field(a);
        e.setMaxLines(12);
        e.setText(n.body);
        e.setSelection(e.length());
        box.addView(e);
        FlowLayout chips = Kit.flow(a);
        chips.setPadding(0, Ui.dp(a, 12), 0, 0);
        box.addView(chips);
        ScrollView sv = new ScrollView(a);
        sv.addView(box);
        // a change is kept whichever button is tapped, but for Cancel
        final Runnable keep = () -> {
            String s = e.getText().toString().trim();
            if (!s.isEmpty() && !s.equals(n.body)) notes.save(n.id, "", s);
        };
        final AlertDialog d = BaseActivity.show(new AlertDialog.Builder(a).setTitle(Ui.dateTime(a, n.created)).setView(sv)
                .setPositiveButton(R.string.save, (dd, w) -> keep.run())
                .setNegativeButton(android.R.string.cancel, null));
        class Chips {
            void add(CharSequence name, Runnable r) {
                chips.addView(Kit.chip(a, name, false, v -> {
                    d.dismiss();
                    r.run();
                }));
            }
        }
        Chips c = new Chips();
        c.add(a.getString(n.pinned ? R.string.remove_star : R.string.add_star), () -> {
            keep.run();
            notes.pin(n.id, !n.pinned);
        });
        c.add(a.getString(R.string.make_task), () -> {
            keep.run();
            task(a, repo, notes.get(n.id));
        });
        c.add(a.getString(R.string.put_on_list), () -> {
            keep.run();
            list(a, notes, notes.get(n.id));
        });
        c.add(a.getString(R.string.to_note), () -> {
            keep.run();
            final Model.Note before = notes.get(n.id);
            notes.keepAsNote(n.id);
            a.snack(a.getString(R.string.now_a_note), a.getString(R.string.undo), () -> notes.restore(before));
        });
        c.add(a.getString(R.string.remind_me), () -> {
            keep.run();
            Pickers.moment(a, a.getString(R.string.remind_me), n.remindAt > System.currentTimeMillis() ? n.remindAt : 0, at -> {
                notes.remind(n.id, at);
                if (at > 0) a.needNotifications();
            });
        });
        c.add(a.getString(R.string.share), () -> {
            keep.run();
            NotesPage.share(a, notes.get(n.id));
        });
        for (String link : Links.in(n.body)) c.add(a.getString(R.string.open_link, Links.host(link)), () -> Links.open(a, link));
        c.add(a.getString(R.string.delete), () -> {
            notes.delete(n.id);
            a.snack(a.getString(R.string.thought_deleted), a.getString(R.string.undo), () -> notes.bringBack(n.id));
        });
        if (d.getWindow() != null) d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    /** Quick add with the first line, and the others as the task's notes. The thought stays. */
    private static void task(BaseActivity a, Repo repo, Model.Note n) {
        String[] parts = n.body.trim().split("\\R", 2);
        QuickAdd.Defaults q = new QuickAdd.Defaults();
        q.text = parts[0].trim();
        if (parts.length > 1) q.notes = parts[1].trim();
        // a link is no date, tag or priority
        q.plain = q.text.contains("://");
        if (a instanceof MainActivity) {
            QuickAdd.show((MainActivity) a, repo, q);
            return;
        }
        QuickAdd.show(a, repo, q, new QuickAdd.Host() {
            @Override
            public void added(List<Long> ids, String message) {
                a.snack(message, a.getString(R.string.undo), () -> repo.purge(ids));
            }

            @Override
            public void closed(Intent details) {
                if (details != null) a.startActivity(details);
            }
        });
    }

    /** Each line becomes an item on a checklist. The thought stays. */
    private static void list(BaseActivity a, Notes notes, Model.Note n) {
        List<Model.Note> lists = new ArrayList<>();
        for (Model.Note l : notes.all()) if (l.kind == Notes.KIND_LIST) lists.add(l);
        if (lists.size() < 2) {
            put(a, notes, n, lists.isEmpty() ? null : lists.get(0));
            return;
        }
        List<Pickers.Option> options = new ArrayList<>();
        for (Model.Note l : lists) options.add(new Pickers.Option(NotesPage.name(a, l), null, l.color, R.drawable.ic_checklist));
        Pickers.choose(a, a.getString(R.string.put_on_list), options, -1, i -> put(a, notes, n, lists.get(i)));
    }

    private static void put(BaseActivity a, Notes notes, Model.Note n, Model.Note to) {
        List<Model.NoteItem> items = Notes.parse(n.body);
        if (to != null && to.prices) for (Model.NoteItem i : items) Notes.readPrice(i);
        final long id = notes.add(to == null ? 0 : to.id, items);
        a.snack(a.getString(R.string.added_to_list, NotesPage.name(a, notes.get(id))), a.getString(R.string.undo), () -> {
            if (to != null) notes.restore(to);
            else notes.purge(Collections.singletonList(notes.get(id)));
        });
    }

    /** For the Today page: a place to write, and the last few of today. */
    static LinearLayout card(MainActivity a, LinearLayout card) {
        String draft = a.prefs.thoughtDraft().trim();
        TextView field = Kit.lines(Kit.text(a, draft.isEmpty() ? a.getString(R.string.thought_hint) : draft, 16,
                draft.isEmpty() ? R.color.text3 : R.color.text), 2);
        field.setBackgroundResource(R.drawable.bg_field);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setMinHeight(Ui.dp(a, 48));
        field.setPadding(Ui.dp(a, 14), Ui.dp(a, 10), Ui.dp(a, 14), Ui.dp(a, 10));
        field.setOnClickListener(v -> write(a, a.repo, () -> Ui.tick(v)));
        LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
        lp.setMargins(Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 6));
        card.addView(field, lp);
        long today = LocalDate.now().toEpochDay();
        List<Model.Note> now = a.repo.notes().thoughts(today, today);
        for (Model.Note n : now.subList(0, Math.min(3, now.size()))) card.addView(row(a, a.repo, n, 2));
        return card;
    }

    /** The Notes page with its thoughts. */
    static void show(android.content.Context c) {
        c.startActivity(new Intent(c, MainActivity.class).putExtra(MainActivity.EXTRA_TAB, io.github.tanay7.tasks.data.Prefs.TAB_NOTES)
                .putExtra(MainActivity.EXTRA_GO, "thoughts").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }
}
