package io.github.tanay7.tasks.ui;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;

/** Background theme (the 59 from Budget Tracker), accent colour, font, text size and density, with a live preview. */
public class AppearanceActivity extends BaseActivity {

    private LinearLayout list;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        list = screen(getString(R.string.appearance));
        help("look");
        action(R.drawable.ic_undo, R.string.reset_appearance, () -> {
            prefs.theme(Prefs.THEME_SYSTEM);
            prefs.accent(0);
            prefs.font("system");
            prefs.textSize(Prefs.SIZE_DEFAULT);
            prefs.compact(false);
            recreate();
        });
        preview();
        themes();
        accents();
        fonts();
        sizes();
        if (state != null) {
            final int y = state.getInt("scroll", 0);
            scroll.post(() -> scroll.scrollTo(0, y));
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("scroll", scroll.getScrollY());
    }

    /** Applies a change: the whole screen is rebuilt in the new look, at the same place. */
    private void apply() {
        recreate();
    }

    private void addCard(LinearLayout card) {
        list.addView(card, Kit.lp(Kit.MATCH, Kit.WRAP));
    }

    // ---------------------------------------------------------------- preview

    private void preview() {
        list.addView(Kit.label(this, getString(R.string.preview)));
        LinearLayout hero = Kit.hero(this);
        LinearLayout row = Kit.row(this);
        LinearLayout texts = Kit.column(this);
        texts.addView(Kit.white(this, Ui.greeting(this), 14, false, 0.85f));
        texts.addView(Kit.white(this, getString(R.string.preview_hero), 24, true, 1f));
        texts.addView(Kit.white(this, getString(R.string.n_of_m_done, 3, 5), 13, false, 0.85f));
        row.addView(texts, Kit.weight(1));
        RingView ring = new RingView(this, 0x40FFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xCCFFFFFF);
        ring.set(0.6f, "60%", null);
        row.addView(ring, Kit.lp(Ui.dp(this, 72), Ui.dp(this, 72)));
        hero.addView(row);
        LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
        lp.bottomMargin = Ui.dp(this, 10);
        list.addView(hero, lp);

        LinearLayout card = Kit.card(this);
        TaskRow.Host host = new TaskRow.Host() {
            @Override public void open(Model.Task t) { }
            @Override public void toggleDone(Model.Task t, View from) { }
            @Override public void toggleSelected(Model.Task t) { }
            @Override public boolean selecting() { return false; }
            @Override public boolean isSelected(long id) { return false; }
        };
        long today = Ui.today().toEpochDay();
        Model.Task a = sample(getString(R.string.preview_task_1), repo.todoStatus(), Model.P_HIGH, today);
        a.subTotal = 3;
        a.subDone = 1;
        Model.Status active = repo.firstOfKind(Model.KIND_ACTIVE);
        Model.Task b = sample(getString(R.string.preview_task_2), active != null ? active.id : repo.todoStatus(), Model.P_MEDIUM, today + 1);
        Model.Task c = sample(getString(R.string.preview_task_3), repo.doneStatus(), Model.P_NONE, today - 1);
        for (Model.Task t : new Model.Task[]{a, b, c}) {
            View v = TaskRow.build(this, repo, host, t, false, prefs.compact());
            v.setClickable(false);
            card.addView(v);
        }
        LinearLayout chips = Kit.row(this);
        chips.setPadding(0, Ui.dp(this, 10), 0, 0);
        chips.addView(Kit.chip(this, getString(R.string.tab_today), true, null));
        chips.addView(Kit.hspace(this, 8));
        chips.addView(Kit.chip(this, getString(R.string.tab_board), false, null));
        chips.addView(new View(this), Kit.weight(1));
        chips.addView(Kit.button(this, getString(R.string.save), 0, null));
        card.addView(chips);
        addCard(card);
    }

    private static Model.Task sample(String title, long status, int priority, long due) {
        Model.Task t = new Model.Task();
        t.id = -1;
        t.title = title;
        t.statusId = status;
        t.priority = priority;
        t.due = due;
        return t;
    }

    // ---------------------------------------------------------------- themes

    private void themes() {
        list.addView(Kit.label(this, getString(R.string.background)));
        LinearLayout card = Kit.card(this);
        for (int g = 0; g < Appearance.THEME_GROUPS.length; g++) {
            TextView group = Kit.bold(this, getString(Appearance.THEME_GROUP_NAMES[g]), 13, R.color.text2);
            group.setPadding(Ui.dp(this, 4), Ui.dp(this, g == 0 ? 2 : 14), 0, Ui.dp(this, 2));
            group.setAccessibilityHeading(true);
            card.addView(group);
            FlowLayout flow = Kit.flow(this);
            flow.gap = Ui.dp(this, 4);
            for (int theme : Appearance.THEME_GROUPS[g]) flow.addView(themeTile(theme));
            card.addView(flow);
        }
        int matching = Appearance.MATCHING_ACCENT[Math.max(0, Math.min(Appearance.MATCHING_ACCENT.length - 1, prefs.theme()))];
        if (matching >= 0) {
            TextView note = Kit.text(this, getString(R.string.theme_matching_accent, Appearance.ACCENT_NAMES[matching]), 13, R.color.text3);
            note.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), 0, 0);
            card.addView(note);
        }
        addCard(card);
    }

    private View themeTile(final int theme) {
        boolean selected = prefs.theme() == theme;
        LinearLayout tile = Kit.column(this);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6));
        FrameLayout box = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.dp(this, 14));
        int[] sw = Appearance.swatch(this, theme);
        if (theme == Prefs.THEME_SYSTEM) {
            int[] dark = Appearance.swatch(this, Prefs.THEME_DARK);
            int[] light = Appearance.swatch(this, Prefs.THEME_LIGHT);
            bg.setOrientation(GradientDrawable.Orientation.TL_BR);
            bg.setColors(new int[]{light[0], light[0], dark[0], dark[0]});
        } else {
            bg.setColor(sw[0]);
        }
        bg.setStroke(Ui.dp(this, selected ? 3 : 1), selected ? getColor(R.color.primary) : 0x33808080);
        box.setBackground(bg);
        View bar = new View(this);
        GradientDrawable barBg = new GradientDrawable();
        barBg.setCornerRadius(Ui.dp(this, 6));
        barBg.setColor(sw[1]);
        bar.setBackground(barBg);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 14));
        blp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        blp.topMargin = Ui.dp(this, 12);
        box.addView(bar, blp);
        View line = new View(this);
        line.setBackgroundColor(Ui.alpha(sw[2], 0x66));
        FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 3));
        llp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        llp.topMargin = Ui.dp(this, 18);
        box.addView(line, llp);
        View dot = new View(this);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(sw[3]);
        dot.setBackground(dotBg);
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(Ui.dp(this, 16), Ui.dp(this, 16));
        dlp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM;
        dlp.bottomMargin = Ui.dp(this, 10);
        box.addView(dot, dlp);
        tile.addView(box, Kit.lp(Ui.dp(this, 84), Ui.dp(this, 64)));
        TextView name = Kit.lines(Kit.text(this, getString(Appearance.THEME_NAMES[theme]), 12,
                selected ? R.color.primary : R.color.text2), 2);
        name.setGravity(Gravity.CENTER);
        if (selected) name.setTypeface(Typo.medium());
        name.setPadding(0, Ui.dp(this, 6), 0, 0);
        tile.addView(name, Kit.lp(Ui.dp(this, 88), Kit.WRAP));
        tile.setContentDescription(getString(Appearance.THEME_NAMES[theme]));
        tile.setSelected(selected);
        Kit.clickable(tile, v -> {
            prefs.theme(theme);
            if (Appearance.MATCHING_ACCENT[theme] >= 0) prefs.accent(Appearance.MATCHING_ACCENT[theme]);
            apply();
        });
        return tile;
    }

    // ---------------------------------------------------------------- accents

    private void accents() {
        list.addView(Kit.label(this, getString(R.string.accent_color)));
        LinearLayout card = Kit.card(this);
        FlowLayout flow = Kit.flow(this);
        flow.gap = Ui.dp(this, 10);
        int current = Math.max(0, Math.min(Appearance.ACCENTS.length - 1, prefs.accent()));
        for (int i = 0; i < Appearance.ACCENTS.length; i++) {
            final int index = i;
            View sw = Pickers.swatch(this, Appearance.ACCENTS[i], i == current, v -> {
                prefs.accent(index);
                apply();
            });
            sw.setContentDescription(Appearance.ACCENT_NAMES[i]);
            flow.addView(sw);
        }
        card.addView(flow);
        TextView name = Kit.text(this, getString(R.string.selected_accent, Appearance.ACCENT_NAMES[current]), 14, R.color.text2);
        name.setPadding(Ui.dp(this, 4), Ui.dp(this, 10), 0, 0);
        card.addView(name);
        addCard(card);
    }

    // ---------------------------------------------------------------- fonts

    private void fonts() {
        list.addView(Kit.label(this, getString(R.string.font)));
        LinearLayout card = Kit.card(this);
        for (int i = 0; i < Typo.KEYS.length; i++) {
            final String key = Typo.KEYS[i];
            Typeface[] faces = Typo.faces(this, key);
            boolean selected = key.equals(prefs.font());
            LinearLayout row = Kit.row(this);
            row.setMinimumHeight(Ui.dp(this, 58));
            row.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6));
            LinearLayout texts = Kit.column(this);
            TextView name = new TextView(this);
            name.setText(getString(Typo.NAMES[i]));
            name.setTextSize(17);
            name.setTextColor(getColor(R.color.text));
            name.setTypeface(faces[1]);
            texts.addView(name);
            TextView sample = new TextView(this);
            sample.setText(R.string.font_sample);
            sample.setTextSize(14);
            sample.setTextColor(getColor(R.color.text2));
            sample.setTypeface(faces[0]);
            texts.addView(sample);
            row.addView(texts, Kit.weight(1));
            if (selected) row.addView(Kit.vector(this, R.drawable.ic_check, getColor(R.color.primary), 24));
            row.setContentDescription(getString(Typo.NAMES[i]));
            row.setSelected(selected);
            Kit.clickable(row, v -> {
                prefs.font(key);
                apply();
            });
            if (i > 0) card.addView(Kit.divider(this));
            card.addView(row);
        }
        TextView note = Kit.text(this, getString(R.string.font_note), 12, R.color.text3);
        note.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), 0, 0);
        card.addView(note);
        addCard(card);
    }

    // ---------------------------------------------------------------- text size, density

    private void sizes() {
        list.addView(Kit.label(this, getString(R.string.text_size)));
        LinearLayout card = Kit.card(this);
        String[] names = new String[Appearance.SCALE_NAMES.length];
        for (int i = 0; i < names.length; i++) names[i] = getString(Appearance.SCALE_NAMES[i]);
        card.addView(Kit.segmented(this, names, prefs.textSize(), i -> {
            prefs.textSize(i);
            apply();
        }));
        TextView sample = Kit.text(this, getString(R.string.size_sample, Math.round(Appearance.scale(prefs.textSize()) * 100)),
                15, R.color.text2);
        sample.setPadding(Ui.dp(this, 4), Ui.dp(this, 10), 0, 0);
        card.addView(sample);
        card.addView(Kit.switchRow(this, getString(R.string.compact_lists), getString(R.string.compact_lists_sub), prefs.compact(), on -> {
            prefs.compact(on);
            apply();
        }));
        addCard(card);
    }
}
