package io.github.tanay7.tasks.ui;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Paint;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Notes;

/**
 * Checklists and notes for small things that need no date or status ("buy a pen", "take a xerox").
 * Each checklist has its own field to add the next thing. A card stays the same view while its note
 * changes, so the keyboard stays open and what is typed stays typed.
 */
final class NotesPage extends Page {

    /** Notes from which on a search field shows. */
    static final int SEARCH_FROM = 6;
    private static final int OPEN_SHOWN = 100, DONE_SHOWN = 3, PREVIEW = 600;

    private final Notes notes;
    private Grid grid;
    private EditText search;
    private TextView nothing;
    private final Map<Long, Card> cards = new HashMap<>();
    /** A checklist just made: its field is typed in next. */
    private long focus;

    NotesPage(MainActivity a) {
        super(a);
        notes = repo.notes();
    }

    @Override
    String title() {
        return c.getString(R.string.tab_notes);
    }

    @Override
    int addLabel() {
        return R.string.new_note_or_list;
    }

    @Override
    View create() {
        LinearLayout column = Kit.column(c);
        search = Kit.field(c);
        search.setHint(R.string.search_notes);
        search.setSingleLine(true);
        search.setVisibility(View.GONE);
        search.addTextChangedListener(new Typed(this::refresh));
        LinearLayout.LayoutParams sl = Kit.lp(Kit.MATCH, Kit.WRAP);
        sl.bottomMargin = Ui.dp(c, 12);
        column.addView(search, sl);
        nothing = Kit.text(c, "", 15, R.color.text2);
        nothing.setGravity(Gravity.CENTER);
        nothing.setPadding(0, Ui.dp(c, 32), 0, 0);
        column.addView(nothing, Kit.lp(Kit.MATCH, Kit.WRAP));
        grid = new Grid(c, 340);
        column.addView(grid, Kit.lp(Kit.MATCH, Kit.WRAP));
        return scrolling(column, 1280);
    }

    // ---------------------------------------------------------------- the cards

    @Override
    void refresh() {
        view();
        List<Model.Note> all = notes.all();
        String find = search.getText().toString().trim().toLowerCase(Locale.getDefault());
        search.setVisibility(all.size() >= SEARCH_FROM || !find.isEmpty() ? View.VISIBLE : View.GONE);
        List<Model.Note> shown = new ArrayList<>();
        // there is always a checklist to write in: it is made with the first thing on it
        if (notes.quick() == null && find.isEmpty()) {
            Model.Note first = new Model.Note();
            first.title = c.getString(R.string.quick_list);
            shown.add(first);
        }
        for (Model.Note n : all) if (find.isEmpty() || Notes.text(n).toLowerCase(Locale.getDefault()).contains(find)) shown.add(n);
        nothing.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        nothing.setText(R.string.no_notes_found);

        List<View> want = new ArrayList<>();
        java.util.Set<Long> ids = new java.util.HashSet<>();
        for (Model.Note n : shown) {
            Card card = cards.get(n.id);
            if (card != null && card.kind != n.kind) card = null;
            if (card == null) {
                card = new Card(n.id, n.kind);
                cards.put(n.id, card);
            }
            card.fill(n);
            want.add(card.view);
        }
        for (Model.Note n : all) ids.add(n.id);
        ids.add(0L);
        cards.keySet().retainAll(ids);
        boolean same = want.size() == grid.getChildCount();
        for (int i = 0; same && i < want.size(); i++) same = grid.getChildAt(i) == want.get(i);
        if (!same) {
            View typing = grid.findFocus();
            grid.removeAllViews();
            for (View v : want) grid.addView(v);
            if (typing != null && typing.isAttachedToWindow()) typing.requestFocus();
        }
        Card made = cards.get(focus);
        if (focus != 0 && made != null && made.field != null) {
            focus = 0;
            type(made.field);
        }
    }

    private void type(EditText field) {
        field.requestFocus();
        if (a.getWindow().getInsetsController() != null) a.getWindow().getInsetsController().show(WindowInsets.Type.ime());
        // once it is laid out, above the keyboard
        field.post(() -> field.requestRectangleOnScreen(new android.graphics.Rect(0, 0, field.getWidth(), field.getHeight())));
    }

    private final class Card {
        long id;
        final int kind;
        final LinearLayout view = Kit.card(c);
        private final TextView title;
        private final TextView count;
        private final View pin;
        private final ImageButton more;
        private final LinearLayout open = Kit.column(c), done = Kit.column(c);
        private TextView text;
        EditText field;
        private boolean allOpen, allDone;
        private String filled;

        Card(long id, int kind) {
            this.id = id;
            this.kind = kind;
            view.setPadding(Ui.dp(c, 14), Ui.dp(c, 6), Ui.dp(c, 8), Ui.dp(c, 12));
            LinearLayout head = Kit.row(c);
            head.setMinimumHeight(Ui.dp(c, 48));
            title = Kit.single(Kit.bold(c, "", 17, R.color.text));
            title.setAccessibilityHeading(true);
            head.addView(title, Kit.weight(1));
            count = Kit.text(c, "", 13, R.color.text2);
            count.setPadding(Ui.dp(c, 8), 0, Ui.dp(c, 4), 0);
            head.addView(count);
            pin = Kit.vector(c, R.drawable.ic_pin, c.getColor(R.color.text3), 16);
            pin.setContentDescription(c.getString(R.string.pinned_on_top));
            head.addView(pin);
            more = Kit.iconButton(c, R.drawable.ic_more, R.string.more_options, v -> menu(this.id));
            head.addView(more);
            view.addView(head);
            if (kind == Notes.KIND_TEXT) {
                text = Kit.lines(Kit.text(c, "", 15, R.color.text2), 8);
                text.setPadding(0, 0, Ui.dp(c, 6), Ui.dp(c, 4));
                view.addView(text);
                Kit.tappableCard(view, v -> edit(this.id));
                return;
            }
            view.addView(open);
            view.addView(adder());
            view.addView(done);
        }

        /** The field for the next thing; the keyboard's Done and the + add it and wait for another one. */
        private View adder() {
            LinearLayout row = Kit.row(c);
            row.setPadding(0, Ui.dp(c, 6), 0, 0);
            field = Kit.field(c);
            field.setTextSize(16);
            field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            field.setSingleLine(true);
            field.setImeOptions(EditorInfo.IME_ACTION_DONE);
            // long lines wrap, and a pasted list keeps its lines
            field.setHorizontallyScrolling(false);
            field.setMaxLines(5);
            field.setTransformationMethod(null);
            field.setText(draft(id));
            field.setOnEditorActionListener((v, action, ev) -> {
                boolean enter = ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER;
                if (action != EditorInfo.IME_ACTION_DONE && !enter) return false;
                if (enter && ev.getAction() != KeyEvent.ACTION_DOWN) return true;
                if (!add()) hideKeyboard();
                return true;
            });
            row.addView(field, Kit.weight(1));
            ImageButton plus = Kit.iconButton(c, R.drawable.ic_add, R.string.add_item, v -> {
                if (!add()) type(field);
            });
            plus.setImageTintList(android.content.res.ColorStateList.valueOf(c.getColor(R.color.primary)));
            row.addView(plus);
            return row;
        }

        private boolean add() {
            List<Model.NoteItem> items = Notes.parse(field.getText().toString());
            if (items.isEmpty()) return false;
            long to = notes.add(id, items);
            if (id == 0) {
                // the first thing written down made the checklist: this card is now its card
                cards.remove(0L);
                id = to;
                cards.put(id, this);
            }
            field.setText("");
            field.post(() -> field.requestRectangleOnScreen(new android.graphics.Rect(0, 0, field.getWidth(), field.getHeight())));
            return true;
        }

        void fill(Model.Note n) {
            StringBuilder key = new StringBuilder(n.title).append('\n').append(n.pinned).append(allOpen).append(allDone).append(id);
            if (kind == Notes.KIND_TEXT) key.append(n.body);
            for (Model.NoteItem i : n.items) key.append('\n').append(i.id).append(i.done()).append(i.title);
            if (key.toString().equals(filled)) return;
            filled = key.toString();
            title.setText(name(n));
            pin.setVisibility(n.pinned ? View.VISIBLE : View.GONE);
            more.setVisibility(id == 0 ? View.GONE : View.VISIBLE);
            if (kind == Notes.KIND_TEXT) {
                count.setText(Ui.day(c, java.time.Instant.ofEpochMilli(n.updated).atZone(java.time.ZoneId.systemDefault())
                        .toLocalDate().toEpochDay()));
                text.setVisibility(n.body.trim().isEmpty() ? View.GONE : View.VISIBLE);
                text.setText(n.body.length() > PREVIEW ? n.body.substring(0, PREVIEW) : n.body);
                return;
            }
            field.setHint(n.items.isEmpty() && (id == 0 || n.title.equals(c.getString(R.string.quick_list)))
                    ? R.string.first_item_hint : R.string.add_item_hint);
            int ticked = n.done(), left = n.items.size() - ticked;
            count.setText(n.items.isEmpty() ? "" : c.getString(R.string.n_of_n, ticked, n.items.size()));
            open.removeAllViews();
            done.removeAllViews();
            int openShown = allOpen || left <= OPEN_SHOWN ? left : OPEN_SHOWN;
            for (Model.NoteItem i : n.items.subList(0, openShown)) open.addView(row(i));
            if (openShown < left) open.addView(showAll(left, () -> allOpen = true));
            if (ticked == 0) return;
            LinearLayout head = Kit.header(c, c.getString(R.string.ticked_n, ticked), c.getString(R.string.clear), () -> clearDone(id));
            ((TextView) head.getChildAt(0)).setTextSize(13);
            ((TextView) head.getChildAt(0)).setTextColor(c.getColor(R.color.text2));
            head.setPadding(0, Ui.dp(c, 8), Ui.dp(c, 6), 0);
            done.addView(head);
            int doneShown = allDone || ticked <= DONE_SHOWN + 1 ? ticked : DONE_SHOWN;
            for (Model.NoteItem i : n.items.subList(left, left + doneShown)) done.addView(row(i));
            if (doneShown < ticked) done.addView(showAll(ticked, () -> allDone = true));
        }

        private View showAll(int n, Runnable set) {
            TextView t = Kit.bold(c, c.getString(R.string.show_all_n, n), 14, R.color.primary);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setMinHeight(Ui.dp(c, 44));
            t.setPadding(Ui.dp(c, 10), 0, Ui.dp(c, 10), 0);
            t.setBackgroundResource(R.drawable.bg_drawer_item);
            t.setOnClickListener(v -> {
                set.run();
                refresh();
            });
            return t;
        }

        private View row(Model.NoteItem i) {
            LinearLayout row = Kit.row(c);
            row.setMinimumHeight(Ui.dp(c, 46));
            CheckBox box = new CheckBox(c);
            box.setChecked(i.done());
            box.setButtonTintList(android.content.res.ColorStateList.valueOf(c.getColor(i.done() ? R.color.success : R.color.text3)));
            box.setContentDescription(i.title);
            box.setOnCheckedChangeListener((b, on) -> {
                if (on) Ui.tick(b);
                notes.tick(i, on);
            });
            row.addView(box, Kit.lp(Ui.dp(c, 44), Ui.dp(c, 46)));
            TextView t = Kit.lines(Kit.text(c, i.title, 16, i.done() ? R.color.text3 : R.color.text), 6);
            if (i.done()) t.setPaintFlags(t.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setMinHeight(Ui.dp(c, 46));
            t.setPadding(Ui.dp(c, 2), Ui.dp(c, 6), Ui.dp(c, 8), Ui.dp(c, 6));
            t.setBackgroundResource(R.drawable.bg_drawer_item);
            t.setOnClickListener(v -> item(i));
            row.addView(t, Kit.weight(1));
            return row;
        }
    }

    private void hideKeyboard() {
        if (a.getWindow().getInsetsController() != null) a.getWindow().getInsetsController().hide(WindowInsets.Type.ime());
    }

    private String name(Model.Note n) {
        if (!n.title.isEmpty()) return n.title;
        return c.getString(n.kind == Notes.KIND_LIST ? R.string.checklist : R.string.note);
    }

    // ---------------------------------------------------------------- one line of a checklist

    private void item(Model.NoteItem i) {
        LinearLayout box = Kit.column(c);
        box.setPadding(Ui.dp(c, 20), Ui.dp(c, 8), Ui.dp(c, 20), 0);
        EditText e = Kit.field(c);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        e.setMaxLines(6);
        e.setText(i.title);
        e.setSelection(e.length());
        box.addView(e);
        FlowLayout chips = Kit.flow(c);
        chips.setPadding(0, Ui.dp(c, 12), 0, 0);
        box.addView(chips);
        ScrollView sv = new ScrollView(c);
        sv.addView(box);
        final Model.Note before = notes.get(i.noteId);
        if (before == null) return;
        final AlertDialog d = BaseActivity.show(new AlertDialog.Builder(c).setTitle(R.string.edit_item).setView(sv)
                .setPositiveButton(R.string.save, (dd, w) -> {
                    String s = e.getText().toString().trim();
                    if (!s.isEmpty() && !s.equals(i.title)) notes.edit(i, s);
                })
                .setNegativeButton(android.R.string.cancel, null));
        if (!i.done()) {
            chips.addView(chip(R.string.make_task, d, () -> {
                QuickAdd.Defaults q = new QuickAdd.Defaults();
                q.text = e.getText().toString().trim().isEmpty() ? i.title : e.getText().toString().trim();
                // a link is no date, tag or priority
                q.plain = q.text.contains("://");
                q.noteItem = i.id;
                QuickAdd.show(a, repo, q);
            }));
            if (before.items.get(0).id != i.id) chips.addView(chip(R.string.to_top, d, () -> notes.toTop(i)));
        }
        List<Model.Note> others = new ArrayList<>();
        for (Model.Note n : notes.all()) if (n.kind == Notes.KIND_LIST && n.id != i.noteId) others.add(n);
        if (!others.isEmpty()) chips.addView(chip(R.string.to_other_list, d, () -> move(i, before, others)));
        for (String link : Links.in(i.title)) {
            chips.addView(Kit.chip(c, c.getString(R.string.open_link, Links.host(link)), false, v -> Links.open(a, link)));
        }
        chips.addView(chip(R.string.delete, d, () -> {
            notes.remove(i.id);
            a.snack(c.getString(R.string.item_deleted, shorter(i.title)), c.getString(R.string.undo), () -> notes.restore(before));
        }));
        if (d.getWindow() != null) d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    private TextView chip(int text, AlertDialog d, Runnable r) {
        return Kit.chip(c, c.getString(text), false, v -> {
            d.dismiss();
            r.run();
        });
    }

    private static String shorter(String s) {
        return s.length() <= 40 ? s : s.substring(0, 40).trim() + "…";
    }

    private void move(Model.NoteItem i, Model.Note before, List<Model.Note> others) {
        List<Pickers.Option> options = new ArrayList<>();
        for (Model.Note n : others) options.add(new Pickers.Option(name(n), null, 0, R.drawable.ic_checklist));
        Pickers.choose(c, c.getString(R.string.to_other_list), options, -1, k -> {
            final Model.Note to = others.get(k);
            notes.move(i, to.id);
            a.snack(c.getString(R.string.moved_to, shorter(i.title), name(to)), c.getString(R.string.undo), () -> {
                notes.restore(to);
                notes.restore(before);
            });
        });
    }

    // ---------------------------------------------------------------- a whole note

    @Override
    void add() {
        List<Pickers.Option> options = new ArrayList<>();
        options.add(new Pickers.Option(c.getString(R.string.checklist), c.getString(R.string.checklist_sub), 0, R.drawable.ic_checklist));
        options.add(new Pickers.Option(c.getString(R.string.note), c.getString(R.string.note_sub), 0, R.drawable.ic_note));
        Pickers.choose(c, c.getString(R.string.new_note_or_list), options, -1, k -> {
            if (k == 1) edit(0);
            else Pickers.text(c, c.getString(R.string.new_checklist), "", R.string.checklist_name_hint, false, name -> {
                search.setText("");
                focus = notes.create(Notes.KIND_LIST, name, "");
            });
        });
    }

    @Override
    void addInFull() {
        edit(0);
    }

    private void edit(long id) {
        a.startActivity(new Intent(a, NoteActivity.class).putExtra(NoteActivity.EXTRA_ID, id));
    }

    private void clearDone(long id) {
        final Model.Note before = notes.get(id);
        if (before == null) return;
        notes.clearDone(id);
        a.snack(c.getString(R.string.ticked_cleared), c.getString(R.string.undo), () -> notes.restore(before));
    }

    private void menu(long id) {
        final Model.Note n = notes.get(id);
        if (n == null) return;
        boolean list = n.kind == Notes.KIND_LIST;
        List<Pickers.Option> options = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        option(options, actions, R.string.rename, R.drawable.ic_edit, () -> Pickers.text(c, c.getString(R.string.rename), n.title,
                R.string.checklist_name_hint, false, s -> notes.rename(id, s)));
        option(options, actions, n.pinned ? R.string.unpin_top : R.string.pin_top, R.drawable.ic_pin, () -> notes.pin(id, !n.pinned));
        option(options, actions, R.string.share, R.drawable.ic_share, () -> share(a, n));
        if (n.done() > 0) option(options, actions, R.string.untick_all, R.drawable.ic_undo, () -> {
            notes.untickAll(id);
            a.snack(c.getString(R.string.all_unticked), c.getString(R.string.undo), () -> notes.restore(n));
        });
        option(options, actions, list ? R.string.to_note : R.string.to_checklist, list ? R.drawable.ic_note : R.drawable.ic_checklist, () -> {
            keepDraft(id);
            final Model.Note before = notes.get(id);
            notes.convert(id);
            a.snack(c.getString(R.string.converted), c.getString(R.string.undo), () -> notes.restore(before));
        });
        option(options, actions, R.string.delete, R.drawable.ic_delete, () -> {
            Runnable go = () -> {
                notes.delete(id);
                a.snack(c.getString(R.string.note_deleted, name(n)), c.getString(R.string.undo), () -> notes.restore(n));
            };
            // there is no trash for notes: ask, unless there is nothing in it
            if (n.items.isEmpty() && n.body.isEmpty()) go.run();
            else Ui.confirm(c, c.getString(R.string.delete_note_q, name(n)), c.getString(R.string.delete_note_msg), c.getString(R.string.delete), go);
        });
        Pickers.choose(c, name(n), options, -1, k -> actions.get(k).run());
    }

    private void option(List<Pickers.Option> options, List<Runnable> actions, int label, int icon, Runnable r) {
        options.add(new Pickers.Option(c.getString(label), null, 0, icon));
        actions.add(r);
    }

    static void share(BaseActivity a, Model.Note n) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Notes.text(n));
        if (!n.title.isEmpty()) send.putExtra(Intent.EXTRA_SUBJECT, n.title);
        a.startActivity(Intent.createChooser(send, a.getString(R.string.share)));
    }

    // ---------------------------------------------------------------- what is typed and not added yet

    /** Kept on leaving (also when Android closes the app), and put back in its field. */
    @Override
    void onPaused() {
        if (grid == null) return;
        JSONObject all = new JSONObject();
        for (Card card : cards.values()) {
            if (card.field == null || card.field.getText().toString().trim().isEmpty()) continue;
            try {
                all.put(String.valueOf(card.id), card.field.getText().toString());
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
        }
        a.prefs.noteDrafts(all.length() == 0 ? "" : all.toString());
    }

    private String draft(long id) {
        String all = a.prefs.noteDrafts();
        if (all.isEmpty()) return "";
        try {
            return new JSONObject(all).optString(String.valueOf(id));
        } catch (JSONException e) {
            return "";
        }
    }

    /** What is typed in a checklist's field goes on it, before the field goes. */
    private void keepDraft(long id) {
        Card card = cards.get(id);
        if (card != null && card.field != null) card.add();
    }

    /** Runs something after each change of a text. */
    static final class Typed implements TextWatcher {
        private final Runnable r;

        Typed(Runnable r) {
            this.r = r;
        }

        @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
        @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
        @Override public void afterTextChanged(Editable s) {
            r.run();
        }
    }
}
