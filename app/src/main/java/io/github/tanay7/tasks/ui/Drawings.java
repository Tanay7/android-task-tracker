package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Notes;
import io.github.tanay7.tasks.data.Repo;

/** The drawings, a part of the Notes page: all of them as pictures. A tap goes on with one. */
final class Drawings {

    private final MainActivity a;
    private final Notes notes;
    final LinearLayout view;
    private final Grid grid;
    private String filled;

    Drawings(MainActivity a) {
        this.a = a;
        notes = a.repo.notes();
        view = Kit.column(a);
        grid = new Grid(a, 130, 6);
        view.addView(grid, Kit.lp(Kit.MATCH, Kit.WRAP));
    }

    void refresh() {
        List<Model.Note> all = notes.drawings();
        StringBuilder key = new StringBuilder();
        for (Model.Note n : all) key.append(n.id).append(n.title).append(n.pinned).append(n.picture() == null ? "" : n.picture().file).append('\n');
        if (all.size() > 0 && key.toString().equals(filled)) return;
        filled = key.toString();
        grid.removeAllViews();
        if (all.isEmpty()) {
            View none = Kit.empty(a, "✏️", a.getString(R.string.no_drawings), a.getString(R.string.no_drawings_sub),
                    a.getString(R.string.new_drawing), () -> add(a));
            Grid.wide(none);
            grid.addView(none);
            return;
        }
        for (Model.Note n : all) grid.addView(card(n));
    }

    private View card(Model.Note n) {
        LinearLayout card = Kit.card(a);
        card.setPadding(Ui.dp(a, 6), Ui.dp(a, 6), Ui.dp(a, 6), 0);
        FrameLayout sheet = new Sheet(a);
        android.graphics.drawable.GradientDrawable white = new android.graphics.drawable.GradientDrawable();
        white.setColor(Color.WHITE);
        white.setCornerRadius(Ui.dp(a, 12));
        white.setStroke(Ui.dp(a, 1), a.getColor(R.color.outline));
        sheet.setBackground(white);
        sheet.setClipToOutline(true);
        ImageView picture = new ImageView(a);
        picture.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        sheet.addView(picture, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
        if (n.picture() != null) AttachmentBox.loadThumb(picture, n.picture(), Ui.dp(a, 200));
        card.addView(sheet, Kit.lp(Kit.MATCH, Kit.WRAP));
        LinearLayout row = Kit.row(a);
        row.setPadding(Ui.dp(a, 6), 0, 0, 0);
        TextView name = Kit.single(Kit.text(a, name(a, n), 14, n.title.isEmpty() ? R.color.text2 : R.color.text));
        row.addView(name, Kit.weight(1));
        if (n.pinned) {
            View pin = Kit.vector(a, R.drawable.ic_pin, a.getColor(R.color.text3), 16);
            pin.setContentDescription(a.getString(R.string.pinned_on_top));
            row.addView(pin);
        }
        row.addView(Kit.iconButton(a, R.drawable.ic_more, R.string.more_options, v -> menu(n.id)), Kit.lp(Ui.dp(a, 40), Ui.dp(a, 44)));
        card.addView(row);
        Kit.tappableCard(card, v -> a.startActivity(DrawActivity.open(a, n.id)));
        card.setOnLongClickListener(v -> {
            menu(n.id);
            return true;
        });
        card.setContentDescription(a.getString(R.string.drawing) + ", " + name(a, n));
        return card;
    }

    /** Its name, or the day it was made. */
    static String name(Context c, Model.Note n) {
        return n.title.isEmpty() ? Ui.dateTime(c, n.created) : n.title;
    }

    private void menu(long id) {
        final Model.Note n = notes.get(id);
        if (n == null) return;
        List<Pickers.Option> options = new ArrayList<>();
        List<Runnable> runs = new ArrayList<>();
        options.add(new Pickers.Option(a.getString(R.string.rename), null, 0, R.drawable.ic_edit));
        runs.add(() -> rename(a, a.repo, id, () -> { }));
        options.add(new Pickers.Option(a.getString(n.pinned ? R.string.unpin_top : R.string.pin_top), null, 0, R.drawable.ic_pin));
        runs.add(() -> notes.pin(id, !n.pinned));
        options.add(new Pickers.Option(a.getString(R.string.share), null, 0, R.drawable.ic_share));
        runs.add(() -> share(a, n));
        options.add(new Pickers.Option(a.getString(R.string.copy_drawing), a.getString(R.string.copy_drawing_sub), 0, R.drawable.ic_copy));
        runs.add(() -> copy(id));
        options.add(new Pickers.Option(a.getString(R.string.delete), null, 0, R.drawable.ic_delete));
        runs.add(() -> {
            notes.delete(id);
            a.snack(a.getString(R.string.moved_to_trash, name(a, n)), a.getString(R.string.undo), () -> notes.bringBack(id));
        });
        Pickers.choose(a, name(a, n), options, -1, i -> runs.get(i).run());
    }

    private void copy(long id) {
        long copy = 0;
        try {
            copy = notes.copyDrawing(id);
        } catch (IOException | RuntimeException e) {
            // said below
        }
        if (copy == 0) Ui.toast(a, a.getString(R.string.attachment_failed, a.getString(R.string.drawing)));
    }

    static void rename(BaseActivity a, Repo repo, long id, Runnable done) {
        Model.Note n = repo.notes().get(id);
        if (n == null) return;
        Pickers.text(a, a.getString(R.string.rename), n.title, R.string.drawing_name_hint, false, s -> {
            repo.notes().rename(id, s);
            done.run();
        });
    }

    /** As a picture, to any app. */
    static void share(BaseActivity a, Model.Note n) {
        if (n != null && n.picture() != null) AttachmentBox.share(a, n.picture());
    }

    static void add(BaseActivity a) {
        a.startActivity(DrawActivity.open(a, 0));
    }

    /** The Notes page with the drawings. */
    static void show(Context c) {
        c.startActivity(NotesPage.open(c, "drawings"));
    }

    /** A little higher than wide: the pictures line up, whatever way their sheets lie. */
    private static final class Sheet extends FrameLayout {
        Sheet(Context c) {
            super(c);
        }

        @Override
        protected void onMeasure(int w, int h) {
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(w) * 6 / 5, MeasureSpec.EXACTLY));
        }
    }
}
