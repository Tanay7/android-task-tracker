package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.tanay7.tasks.R;

/** Building blocks for the screens (same look as Budget Tracker): cards, rows, chips, buttons. */
final class Kit {

    private Kit() {}

    interface IntCallback { void on(int value); }
    interface BoolCallback { void on(boolean value); }

    static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    static int dp(Context c, float v) {
        return Ui.dp(c, v);
    }

    static int color(Context c, int res) {
        return c.getColor(res);
    }

    static Typeface medium() {
        return Typo.medium();
    }

    static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    static LinearLayout.LayoutParams weight(float weight) {
        return new LinearLayout.LayoutParams(0, WRAP, weight);
    }

    static LinearLayout.LayoutParams margins(int w, int h, Context c, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = lp(w, h);
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    // ================================================================ containers

    static LinearLayout card(Context c) {
        LinearLayout card = column(c);
        card.setBackgroundResource(R.drawable.bg_card);
        int p = dp(c, 16);
        card.setPadding(p, dp(c, 14), p, dp(c, 14));
        return card;
    }

    static LinearLayout hero(Context c) {
        LinearLayout hero = column(c);
        hero.setBackgroundResource(R.drawable.bg_hero);
        int p = dp(c, 20);
        hero.setPadding(p, p, p, p);
        hero.setElevation(dp(c, 2));
        return hero;
    }

    static LinearLayout row(Context c) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    static LinearLayout column(Context c) {
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        return col;
    }

    static View space(Context c, int heightDp) {
        View v = new View(c);
        v.setLayoutParams(lp(MATCH, dp(c, heightDp)));
        return v;
    }

    static View hspace(Context c, int widthDp) {
        View v = new View(c);
        v.setLayoutParams(lp(dp(c, widthDp), 1));
        return v;
    }

    static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(color(c, R.color.outline));
        v.setLayoutParams(lp(MATCH, Math.max(1, dp(c, 0.7f))));
        return v;
    }

    // ================================================================ text

    static TextView text(Context c, CharSequence s, float sp, int colorRes) {
        TextView t = new TextView(c);
        t.setTypeface(Typo.regular());
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color(c, colorRes));
        return t;
    }

    static TextView bold(Context c, CharSequence s, float sp, int colorRes) {
        TextView t = text(c, s, sp, colorRes);
        t.setTypeface(medium());
        return t;
    }

    static TextView white(Context c, CharSequence s, float sp, boolean bold, float alpha) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(((int) (alpha * 255) << 24) | 0xFFFFFF);
        t.setTypeface(bold ? medium() : Typo.regular());
        return t;
    }

    static TextView single(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    static TextView lines(TextView t, int max) {
        t.setMaxLines(max);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    /** Card title with an optional action link on the right ("See all"). */
    static LinearLayout header(Context c, CharSequence title, CharSequence action, final Runnable onAction) {
        LinearLayout row = row(c);
        row.setPadding(0, 0, 0, dp(c, 8));
        row.addView(single(bold(c, title, 16, R.color.text)), weight(1));
        if (action != null) {
            TextView a = bold(c, action, 14, R.color.primary);
            a.setPadding(dp(c, 10), 0, dp(c, 6), 0);
            a.setGravity(Gravity.CENTER);
            a.setMinHeight(dp(c, 40));
            a.setBackgroundResource(R.drawable.bg_drawer_item);
            a.setOnClickListener(v -> onAction.run());
            row.addView(a);
        }
        return row;
    }

    /** Small grey caption above a field or a section. */
    static TextView label(Context c, CharSequence s) {
        TextView t = bold(c, s.toString().toUpperCase(java.util.Locale.getDefault()), 12, R.color.text3);
        t.setLetterSpacing(0.05f);
        t.setPadding(0, dp(c, 14), 0, dp(c, 6));
        return t;
    }

    // ================================================================ icons

    static TextView emoji(Context c, String emoji, int color, int sizeDp) {
        TextView t = new TextView(c);
        t.setText(emoji);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(sizeDp * 0.42f);
        t.setIncludeFontPadding(false);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor((Appearance.ink(color) & 0x00FFFFFF) | 0x33000000);
        t.setBackground(bg);
        t.setLayoutParams(lp(dp(c, sizeDp), dp(c, sizeDp)));
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return t;
    }

    /** Vector icon in a tinted circle. */
    static ImageView glyph(Context c, int drawable, int color, int sizeDp) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(drawable);
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setImageTintList(ColorStateList.valueOf(color));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor((color & 0x00FFFFFF) | 0x26000000);
        iv.setBackground(bg);
        iv.setLayoutParams(lp(dp(c, sizeDp), dp(c, sizeDp)));
        iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return iv;
    }

    static ImageView vector(Context c, int drawable, int color, int sizeDp) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(drawable);
        iv.setImageTintList(ColorStateList.valueOf(color));
        iv.setLayoutParams(lp(dp(c, sizeDp), dp(c, sizeDp)));
        iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return iv;
    }

    /** A 48dp icon button. */
    static ImageButton iconButton(Context c, int drawable, int description, View.OnClickListener l) {
        ImageButton b = new ImageButton(c);
        b.setImageResource(drawable);
        b.setImageTintList(ColorStateList.valueOf(color(c, R.color.text2)));
        b.setBackgroundResource(R.drawable.bg_drawer_item);
        b.setScaleType(ImageView.ScaleType.CENTER);
        b.setContentDescription(c.getString(description));
        b.setLayoutParams(lp(dp(c, 48), dp(c, 48)));
        b.setOnClickListener(l);
        return b;
    }

    /** A filled circle. */
    static View dot(Context c, int color, int sizeDp) {
        View v = new View(c);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        v.setBackground(d);
        v.setLayoutParams(lp(dp(c, sizeDp), dp(c, sizeDp)));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    /** A small rounded label in a colour (status, tag, project). */
    static TextView pill(Context c, CharSequence text, int color) {
        int ink = Appearance.ink(color);
        TextView t = bold(c, text, 12, R.color.text);
        t.setTextColor(ink);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setMaxWidth(dp(c, 160));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(c, 100));
        bg.setColor(Ui.alpha(ink, 0x2A));
        t.setBackground(bg);
        t.setPadding(dp(c, 8), dp(c, 2), dp(c, 8), dp(c, 3));
        return t;
    }

    /** Grey text with a small icon in front ("📅 Today", "⏱ 1h"). */
    static TextView meta(Context c, int icon, CharSequence text, int color) {
        TextView t = text(c, text, 12, R.color.text3);
        t.setTextColor(color);
        t.setSingleLine(true);
        if (icon != 0) {
            android.graphics.drawable.Drawable d = c.getDrawable(icon).mutate();
            int s = dp(c, 14);
            d.setBounds(0, 0, s, s);
            d.setTint(color);
            t.setCompoundDrawablesRelative(d, null, null, null);
            t.setCompoundDrawablePadding(dp(c, 3));
        }
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    // ================================================================ rows

    /** Leading view, title + subtitle, optional value on the right. Returns the row. */
    static LinearLayout listRow(Context c, View leading, CharSequence title, CharSequence subtitle, CharSequence value) {
        LinearLayout row = row(c);
        row.setPadding(0, dp(c, 9), 0, dp(c, 9));
        row.setMinimumHeight(dp(c, 56));
        if (leading != null) {
            row.addView(leading);
            row.addView(hspace(c, 12));
        }
        LinearLayout texts = column(c);
        texts.addView(lines(text(c, title, 16, R.color.text), 2));
        if (subtitle != null && subtitle.length() > 0) texts.addView(lines(text(c, subtitle, 13, R.color.text3), 3));
        row.addView(texts, weight(1));
        if (value != null) {
            TextView v = bold(c, value, 15, R.color.text2);
            v.setPadding(dp(c, 8), 0, 0, 0);
            row.addView(v);
        }
        return row;
    }

    /** A titled card in a list of settings; returns the card to fill with {@link #settingRow}. */
    static LinearLayout section(Context c, LinearLayout list, CharSequence title) {
        list.addView(label(c, title));
        LinearLayout card = card(c);
        card.setPadding(dp(c, 14), dp(c, 4), dp(c, 14), dp(c, 4));
        list.addView(card, lp(MATCH, WRAP));
        return card;
    }

    /** A row of a settings card (with a divider above all but the first). */
    static LinearLayout settingRow(Context c, LinearLayout card, int icon, CharSequence title, CharSequence subtitle,
                                   CharSequence value, Runnable onClick) {
        LinearLayout row = listRow(c, icon == 0 ? null : glyph(c, icon, c.getColor(R.color.primary), 36), title, subtitle, value);
        if (onClick != null) clickable(row, v -> onClick.run());
        if (card.getChildCount() > 0) card.addView(divider(c));
        card.addView(row);
        return row;
    }

    /** An on/off row of a settings card. */
    static LinearLayout settingSwitch(Context c, LinearLayout card, CharSequence title, CharSequence subtitle, boolean on,
                                      BoolCallback cb) {
        if (card.getChildCount() > 0) card.addView(divider(c));
        LinearLayout row = switchRow(c, title.toString(), subtitle == null ? null : subtitle.toString(), on, cb);
        card.addView(row);
        return row;
    }

    static LinearLayout switchRow(Context c, String title, String subtitle, boolean checked, final BoolCallback cb) {
        LinearLayout row = listRow(c, null, title, subtitle, null);
        final android.widget.Switch sw = new android.widget.Switch(c);
        sw.setChecked(checked);
        sw.setContentDescription(title);
        sw.setOnCheckedChangeListener((b, on) -> cb.on(on));
        row.addView(sw);
        clickable(row, v -> sw.toggle());
        return row;
    }

    static void tappableCard(View card, View.OnClickListener l) {
        TypedValue tv = new TypedValue();
        if (card.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
                && tv.resourceId != 0) {
            card.setForeground(card.getContext().getDrawable(tv.resourceId));
        }
        card.setOnClickListener(l);
    }

    static void clickable(View v, View.OnClickListener l) {
        v.setBackgroundResource(R.drawable.bg_drawer_item);
        v.setOnClickListener(l);
    }

    // ================================================================ controls

    static EditText field(Context c) {
        EditText e = new EditText(c);
        e.setBackgroundResource(R.drawable.bg_field);
        e.setTextColor(color(c, R.color.text));
        e.setHintTextColor(color(c, R.color.text3));
        e.setTextSize(17);
        e.setTypeface(Typo.regular());
        e.setMinHeight(dp(c, 52));
        int p = dp(c, 14);
        e.setPadding(p, dp(c, 13), p, dp(c, 13));
        return e;
    }

    static TextView chip(Context c, CharSequence text, boolean selected, View.OnClickListener l) {
        TextView t = text(c, text, 14, selected ? R.color.primary : R.color.text2);
        t.setTypeface(medium());
        t.setBackgroundResource(R.drawable.bg_chip);
        t.setSelected(selected);
        t.setGravity(Gravity.CENTER);
        // in this order: a single line drops a minimum height set before it
        t.setSingleLine(true);
        t.setMinHeight(dp(c, 38));
        t.setMinWidth(dp(c, 44));
        t.setPadding(dp(c, 14), 0, dp(c, 14), 0);
        if (l != null) t.setOnClickListener(l);
        return t;
    }

    /** A chip with a colour dot in front. */
    static TextView colorChip(Context c, CharSequence text, int color, boolean selected, View.OnClickListener l) {
        TextView t = chip(c, text, selected, l);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(Appearance.ink(color));
        int s = dp(c, 10);
        d.setSize(s, s);
        d.setBounds(0, 0, s, s);
        t.setCompoundDrawablesRelative(d, null, null, null);
        t.setCompoundDrawablePadding(dp(c, 6));
        t.setPadding(dp(c, 12), 0, dp(c, 14), 0);
        return t;
    }

    static HorizontalScrollView chipRow(Context c, View... chips) {
        HorizontalScrollView scroll = new HorizontalScrollView(c);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = row(c);
        for (View chip : chips) {
            LinearLayout.LayoutParams lp = lp(WRAP, WRAP);
            lp.rightMargin = dp(c, 8);
            row.addView(chip, lp);
        }
        scroll.addView(row);
        return scroll;
    }

    /** Chips that wrap onto more lines. */
    static FlowLayout flow(Context c) {
        FlowLayout f = new FlowLayout(c);
        f.gap = dp(c, 8);
        return f;
    }

    /** Material 3 style segmented switch. */
    static LinearLayout segmented(Context c, String[] labels, int selected, final IntCallback cb) {
        LinearLayout box = row(c);
        box.setBackgroundResource(R.drawable.bg_segment);
        int p = dp(c, 3);
        box.setPadding(p, p, p, p);
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView t = bold(c, labels[i], 14, i == selected ? R.color.text : R.color.text2);
            t.setGravity(Gravity.CENTER);
            t.setBackgroundResource(R.drawable.bg_segment_item);
            t.setSelected(i == selected);
            t.setSingleLine(true);
            fit(t, 9);
            t.setOnClickListener(v -> {
                for (int j = 0; j < box.getChildCount(); j++) {
                    TextView o = (TextView) box.getChildAt(j);
                    o.setSelected(j == index);
                    o.setTextColor(color(c, j == index ? R.color.text : R.color.text2));
                }
                cb.on(index);
            });
            box.addView(t, new LinearLayout.LayoutParams(0, dp(c, 36), 1));
        }
        return box;
    }

    /** style 0 = filled, 1 = tonal, 2 = text. */
    static TextView button(Context c, CharSequence text, int style, View.OnClickListener l) {
        TextView b = bold(c, text, 15, style == 0 ? R.color.on_primary : R.color.primary);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(c, 46));
        b.setPadding(dp(c, 18), 0, dp(c, 18), 0);
        if (style == 0) b.setBackgroundResource(R.drawable.bg_button);
        else if (style == 1) b.setBackgroundResource(R.drawable.bg_button_tonal);
        else b.setBackgroundResource(R.drawable.bg_drawer_item);
        b.setOnClickListener(l);
        return b;
    }

    static LinearLayout empty(Context c, String emoji, CharSequence title, CharSequence subtitle,
                              CharSequence action, final Runnable onAction) {
        LinearLayout box = column(c);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = dp(c, 24);
        box.setPadding(p, dp(c, 28), p, dp(c, 28));
        TextView e = text(c, emoji, 44, R.color.text);
        e.setGravity(Gravity.CENTER);
        box.addView(e);
        TextView t = bold(c, title, 17, R.color.text);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(c, 10), 0, dp(c, 4));
        box.addView(t);
        if (subtitle != null) {
            TextView s = text(c, subtitle, 14, R.color.text2);
            s.setGravity(Gravity.CENTER);
            box.addView(s);
        }
        if (action != null) {
            TextView b = button(c, action, 1, v -> onAction.run());
            LinearLayout.LayoutParams lp = lp(WRAP, WRAP);
            lp.topMargin = dp(c, 16);
            box.addView(b, lp);
        }
        return box;
    }

    /** Shrinks a one-line text until it fits (not below {@code minSp}) instead of cutting it off. */
    static void fit(final TextView t, final float minSp) {
        t.addOnLayoutChangeListener((v, l, top, r, b, ol, ot, or, ob) -> {
            int avail = r - l - t.getPaddingLeft() - t.getPaddingRight();
            CharSequence text = t.getText();
            if (avail <= 0 || text.length() == 0) return;
            float need = t.getPaint().measureText(text.toString());
            float min = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, minSp, t.getResources().getDisplayMetrics());
            float px = t.getTextSize();
            if (need > avail && px > min + 0.5f) {
                final float next = Math.max(min, px * avail / need * 0.97f);
                t.post(() -> t.setTextSize(TypedValue.COMPLEX_UNIT_PX, next));
            }
        });
    }

    /** A number with a caption under it. */
    static LinearLayout stat(Context c, CharSequence label, CharSequence value, int valueColor) {
        LinearLayout col = column(c);
        TextView v = single(bold(c, value, 20, R.color.text));
        v.setTextColor(valueColor);
        fit(v, 10);
        col.addView(v);
        TextView l = single(text(c, label, 12, R.color.text3));
        fit(l, 8);
        col.addView(l);
        return col;
    }
}
