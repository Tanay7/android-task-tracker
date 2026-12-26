package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;

/**
 * "How to use": the list of topics with a search, or one topic with its steps and examples. An example for quick add or
 * for the search can be tapped to try it. The texts are in {@link Guide}.
 */
public class GuideActivity extends BaseActivity {

    /** The topic to show; none: the list. */
    static final String EXTRA_TOPIC = "topic";
    /** Words to scroll to in the topic. */
    static final String EXTRA_FIND = "find";

    private Guide.Topic topic;
    private EditText field;
    private LinearLayout list;

    static Intent open(Context c, String topic) {
        return new Intent(c, GuideActivity.class).putExtra(EXTRA_TOPIC, topic);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String id = getIntent().getStringExtra(EXTRA_TOPIC);
        topic = id == null ? null : Guide.topic(this, id);
        if (topic != null) {
            list = screen(topic.area);
            action(R.drawable.ic_list, R.string.guide_all, () -> startActivity(open(this, null).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)));
            one();
            return;
        }
        LinearLayout all = screen(getString(R.string.how_to_use));
        // the keyboard comes when the field is tapped: most people look through the list first
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        field = Kit.field(this);
        field.setHint(R.string.guide_search);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        all.addView(field, Kit.lp(Kit.MATCH, Kit.WRAP));
        list = Kit.column(this);
        all.addView(list, Kit.lp(Kit.MATCH, Kit.WRAP));
        if (state != null) field.setText(state.getString("text"));
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { topics(); }
        });
        topics();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (field != null) out.putString("text", field.getText().toString());
    }

    // ---------------------------------------------------------------- all topics

    private void topics() {
        list.removeAllViews();
        String text = Guide.low(field.getText().toString().trim());
        if (!text.isEmpty()) {
            found(text);
            return;
        }
        TextView about = Kit.text(this, getString(R.string.guide_about, Guide.topics(this).size()), 14, R.color.text2);
        about.setPadding(Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4), 0);
        list.addView(about);
        LinearLayout card = null;
        String area = "";
        for (Guide.Topic t : Guide.topics(this)) {
            if (card == null || !t.area.equals(area)) card = Kit.section(this, list, t.area);
            area = t.area;
            row(card, t, t.summary, null);
        }
    }

    private void row(LinearLayout card, Guide.Topic t, CharSequence about, String find) {
        Kit.settingRow(this, card, Guide.icon(this, t.icon), t.title, about, null, () -> startActivity(open(this, t.id).putExtra(EXTRA_FIND, find)));
    }

    /** The best fitting topics first, each with the line that has the words. */
    private void found(String text) {
        String[] words = text.split("\\s+");
        LinearLayout card = null;
        for (int fit = 3; fit > 0; fit--) {
            for (Guide.Topic t : Guide.topics(this)) {
                if (t.fits(words) != fit) continue;
                if (card == null) {
                    card = Kit.card(this);
                    card.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 4));
                    LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
                    lp.topMargin = Ui.dp(this, 12);
                    list.addView(card, lp);
                }
                int line = fit == 1 ? t.line(words) : -1;
                Guide.Block b = line < 0 ? null : t.blocks.get(line);
                row(card, t, b == null ? t.summary : Guide.plain(b.text + (b.more.isEmpty() ? "" : ": " + b.more)), text);
            }
        }
        if (card == null) {
            list.addView(Kit.empty(this, "🤷", getString(R.string.nothing_found), getString(R.string.nothing_found_sub),
                    getString(R.string.guide_all), () -> field.setText("")));
        }
    }

    // ---------------------------------------------------------------- one topic

    private void one() {
        LinearLayout head = Kit.row(this);
        head.addView(Kit.glyph(this, Guide.icon(this, topic.icon), getColor(R.color.primary), 48));
        head.addView(Kit.hspace(this, 14));
        TextView title = Kit.bold(this, topic.title, 23, R.color.text);
        title.setAccessibilityHeading(true);
        head.addView(title, Kit.weight(1));
        head.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 10));
        list.addView(head, Kit.lp(Kit.MATCH, Kit.WRAP));
        list.addView(words(topic.summary, 16, R.color.text2));
        if (!topic.open.isEmpty()) {
            FlowLayout buttons = Kit.flow(this);
            buttons.setPadding(0, Ui.dp(this, 14), 0, 0);
            for (int i = 0; i < topic.open.size(); i++) {
                String[] o = topic.open.get(i);
                buttons.addView(Kit.button(this, o[1], i == 0 ? 0 : 1, v -> go(o[0])));
            }
            list.addView(buttons);
        }
        List<View> views = new ArrayList<>();
        LinearLayout example = null, table = null;
        for (int i = 0; i < topic.blocks.size(); i++) {
            Guide.Block b = topic.blocks.get(i);
            if (!b.inside) example = null;
            if (b.kind != Guide.WORD) table = null;
            LinearLayout into = example != null ? example : list;
            View v;
            switch (b.kind) {
                case Guide.HEADING: {
                    TextView t = Kit.bold(this, Guide.plain(b.text), 18, R.color.text);
                    t.setAccessibilityHeading(true);
                    t.setPadding(0, Ui.dp(this, 24), 0, Ui.dp(this, 2));
                    into.addView(v = t);
                    break;
                }
                case Guide.STEP:
                    into.addView(v = line(number(b.number), b.text));
                    break;
                case Guide.POINT: {
                    TextView dot = Kit.bold(this, "•", 16, R.color.primary);
                    dot.setGravity(Gravity.CENTER_HORIZONTAL);
                    dot.setLayoutParams(Kit.lp(Ui.dp(this, 26), Kit.WRAP));
                    into.addView(v = line(dot, b.text));
                    break;
                }
                case Guide.TIP: {
                    LinearLayout box = box(R.color.warning);
                    box.setOrientation(LinearLayout.HORIZONTAL);
                    box.addView(Kit.text(this, "💡", 16, R.color.text));
                    box.addView(Kit.hspace(this, 10));
                    box.addView(words(b.text, 15, R.color.text), Kit.weight(1));
                    into.addView(v = box);
                    break;
                }
                case Guide.EXAMPLE: {
                    example = box(R.color.primary);
                    TextView name = Kit.bold(this, getString(R.string.guide_example), 12, R.color.primary);
                    example.addView(name);
                    TextView t = Kit.bold(this, Guide.plain(b.text), 16, R.color.text);
                    t.setPadding(0, Ui.dp(this, 2), 0, 0);
                    example.addView(t);
                    into.addView(v = example);
                    break;
                }
                case Guide.ADD:
                case Guide.FIND:
                    into.addView(v = attempt(b));
                    break;
                case Guide.WORD: {
                    if (table == null) {
                        table = Kit.card(this);
                        table.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 4));
                        LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
                        lp.topMargin = Ui.dp(this, 10);
                        into.addView(table, lp);
                    } else table.addView(Kit.divider(this));
                    LinearLayout row = Kit.row(this);
                    row.setGravity(Gravity.TOP);
                    row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
                    TextView what = Kit.bold(this, Guide.whole(Guide.plain(b.text)), 15, R.color.text);
                    what.setPadding(0, 0, Ui.dp(this, 12), 0);
                    row.addView(what, Kit.weight(2));
                    row.addView(words(b.more, 15, R.color.text2), Kit.weight(3));
                    table.addView(v = row);
                    break;
                }
                default: {
                    TextView t = words(b.text, 16, R.color.text2);
                    t.setPadding(0, Ui.dp(this, 8), 0, 0);
                    into.addView(v = t);
                }
            }
            views.add(v);
        }
        next();
        String find = getIntent().getStringExtra(EXTRA_FIND);
        int at = find == null ? -1 : topic.line(find.split("\\s+"));
        if (at >= 0) views.get(at).post(() -> show(views.get(at)));
    }

    /** Scrolls to the line that was searched for, unless it can be seen already, and lights it up for a moment. */
    private void show(View v) {
        int[] at = new int[2], top = new int[2];
        v.getLocationInWindow(at);
        scroll.getLocationInWindow(top);
        int y = at[1] - top[1];
        if (y + v.getHeight() > scroll.getHeight()) scroll.scrollBy(0, y - Ui.dp(this, 80));
        GradientDrawable light = new GradientDrawable();
        light.setCornerRadius(Ui.dp(this, 10));
        light.setColor(Ui.alpha(getColor(R.color.primary), 0x33));
        v.setForeground(light);
        android.animation.ObjectAnimator fade = android.animation.ObjectAnimator.ofInt(light, "alpha", 0x33, 0);
        fade.setStartDelay(900);
        fade.setDuration(700);
        fade.start();
    }

    private void next() {
        List<Guide.Topic> all = Guide.topics(this);
        LinearLayout card = Kit.section(this, list, getString(R.string.guide_more));
        for (String id : topic.next) {
            Guide.Topic t = Guide.topic(this, id);
            if (t != null) row(card, t, t.summary, null);
        }
        int at = all.indexOf(topic);
        if (at + 1 >= all.size()) return;
        Guide.Topic after = all.get(at + 1);
        TextView on = Kit.button(this, getString(R.string.guide_next, after.title), 1, v -> {
            // reading on: back leads to where it started
            startActivity(open(this, after.id));
            finish();
        });
        LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
        lp.topMargin = Ui.dp(this, 16);
        list.addView(on, lp);
    }

    private TextView words(String s, float size, int color) {
        TextView t = Kit.text(this, Guide.styled(this, s), size, color);
        t.setLineSpacing(Ui.dp(this, 3), 1f);
        return t;
    }

    private LinearLayout line(View lead, String text) {
        LinearLayout row = Kit.row(this);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, Ui.dp(this, 10), 0, 0);
        row.addView(lead);
        row.addView(Kit.hspace(this, 12));
        TextView t = words(text, 16, R.color.text2);
        t.setPadding(0, Ui.dp(this, 1), 0, 0);
        row.addView(t, Kit.weight(1));
        return row;
    }

    private View number(int n) {
        TextView t = Kit.bold(this, String.valueOf(n), 13, R.color.primary);
        t.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Ui.alpha(getColor(R.color.primary), 0x26));
        t.setBackground(bg);
        t.setLayoutParams(Kit.lp(Ui.dp(this, 26), Ui.dp(this, 26)));
        return t;
    }

    /** A tinted box over the full width. */
    private LinearLayout box(int color) {
        LinearLayout box = Kit.column(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.dp(this, 16));
        bg.setColor(Ui.alpha(getColor(color), 0x14));
        box.setBackground(bg);
        int p = Ui.dp(this, 14);
        box.setPadding(p, Ui.dp(this, 12), p, p);
        LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
        lp.topMargin = Ui.dp(this, 14);
        box.setLayoutParams(lp);
        return box;
    }

    /** What to type and what comes of it. A tap tries it. */
    private View attempt(Guide.Block b) {
        LinearLayout card = Kit.card(this);
        card.setPadding(0, 0, 0, 0);
        LinearLayout row = Kit.row(this);
        row.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10));
        row.setMinimumHeight(Ui.dp(this, 56));
        LinearLayout texts = Kit.column(this);
        texts.addView(Kit.bold(this, Guide.whole(b.text), 16, R.color.text));
        texts.addView(words(b.more, 14, R.color.text2));
        row.addView(texts, Kit.weight(1));
        TextView test = Kit.bold(this, getString(R.string.guide_try), 14, R.color.primary);
        test.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 8), 0);
        row.addView(test);
        Kit.clickable(row, v -> {
            if (b.kind == Guide.FIND) go("find:" + b.text);
            else add(b.text);
        });
        card.addView(row);
        LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
        lp.topMargin = Ui.dp(this, 8);
        card.setLayoutParams(lp);
        return card;
    }

    // ---------------------------------------------------------------- to the app

    private void add(String text) {
        QuickAdd.Defaults d = new QuickAdd.Defaults();
        d.text = text;
        QuickAdd.show(this, repo, d, new QuickAdd.Host() {
            @Override
            public void added(List<Long> ids, String message) {
                snack(message, getString(R.string.undo), () -> repo.purge(ids));
            }

            @Override
            public void closed(Intent details) {
                if (details != null) startActivity(details);
            }
        });
    }

    /** Opens what the button is about. */
    private void go(String what) {
        Intent i = target(this, what, topic == null ? null : topic.id);
        if (i != null) {
            startActivity(i);
            return;
        }
        switch (what) {
            case "quickadd": add(""); break;
            case "tile": Tips.addTile(this, false); break;
            case "thought_tile": Tips.addTile(this, true); break;
            case "widget": Tips.addWidget(this); break;
            default: break;
        }
    }

    /** The screen behind a name in the guide; null: it is no screen of its own, or unknown. */
    static Intent target(Context c, String what, String topic) {
        switch (what) {
            case "today": return page(c, Prefs.TAB_TODAY, what, topic);
            case "tasks": return page(c, Prefs.TAB_TASKS, what, topic);
            case "notes": case "thoughts": case "drawings": return page(c, Prefs.TAB_NOTES, what, topic);
            case "board": case "matrix": return page(c, Prefs.TAB_BOARD, what, topic);
            case "calendar": case "month": case "week": case "day": case "timeline": return page(c, Prefs.TAB_CALENDAR, what, topic);
            case "stats": return page(c, Prefs.TAB_STATS, what, topic);
            case "newdrawing": return DrawActivity.open(c, 0);
            case "newtask": return new Intent(c, TaskActivity.class);
            case "habits": return new Intent(c, HabitsActivity.class);
            case "goals": return new Intent(c, GoalsActivity.class);
            case "review": return new Intent(c, ReviewActivity.class);
            case "search": return new Intent(c, SearchActivity.class);
            case "focus": return FocusActivity.open(c, 0);
            case "export": return ExportActivity.open(c, ExportActivity.TASKS, 0, false);
            case "export_csv": return ExportActivity.open(c, ExportActivity.TASKS, 0, true);
            case "settings": return new Intent(c, SettingsActivity.class);
            case "look": return new Intent(c, AppearanceActivity.class);
            case "backup": return new Intent(c, BackupActivity.class);
            case "restore": return new Intent(c, RestoreActivity.class);
            case "statuses": return manage(c, ManageActivity.STATUSES);
            case "projects": return manage(c, ManageActivity.PROJECTS);
            case "tags": return manage(c, ManageActivity.TAGS);
            case "trash": return manage(c, ManageActivity.TRASH);
            case "rules": return manage(c, ManageActivity.RULES);
            case "fields": return manage(c, ManageActivity.FIELDS);
            default: return what.startsWith("find:") ? page(c, Prefs.TAB_TASKS, what, topic) : null;
        }
    }

    private static Intent manage(Context c, int mode) {
        return new Intent(c, ManageActivity.class).putExtra(ManageActivity.EXTRA_MODE, mode);
    }

    /** One of the main pages. The guide closes with that; a button there leads back to the topic. */
    private static Intent page(Context c, int tab, String what, String topic) {
        return new Intent(c, MainActivity.class).putExtra(MainActivity.EXTRA_TAB, tab).putExtra(MainActivity.EXTRA_GO, what)
                .putExtra(MainActivity.EXTRA_GUIDE, topic);
    }
}
