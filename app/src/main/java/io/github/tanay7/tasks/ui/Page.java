package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.Collections;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;

/** One page of the main screen. Its view is built once; {@link #refresh()} fills it from the data. */
abstract class Page {

    final MainActivity a;
    final Repo repo;
    final Context c;
    private View view;

    Page(MainActivity a) {
        this.a = a;
        this.repo = a.repo;
        this.c = a;
    }

    View view() {
        if (view == null) view = create();
        return view;
    }

    abstract View create();

    abstract void refresh();

    abstract String title();

    void appbarActions(LinearLayout bar) {}

    boolean showFab() {
        return true;
    }

    QuickAdd.Defaults quickAddDefaults() {
        return new QuickAdd.Defaults();
    }

    /** What the floating button says and does. */
    int addLabel() {
        return R.string.add_task;
    }

    void add() {
        QuickAdd.show(a, repo, quickAddDefaults());
    }

    /** The floating button held down. */
    void addInFull() {
        a.openNew(quickAddDefaults());
    }

    /** The tasks shown, for "Select all". */
    List<Model.Task> visibleTasks() {
        return Collections.emptyList();
    }

    void scrollToTop() {
        if (scroll != null) scroll.smoothScrollTo(0, 0);
    }

    boolean handlesBack() {
        return false;
    }

    void onBack() {}

    void save(Bundle out) {}

    void restore(Bundle in) {}

    void onResumed() {}

    void onPaused() {}

    // ---------------------------------------------------------------- a scrolling page of cards

    ScrollView scroll;
    View padded;
    /** Where the page was scrolled to before a rotation, fold or resize. */
    int pendingScrollY;

    /** Wraps {@code inner} in a scroll view with room for the floating button at the bottom. */
    ScrollView scrolling(View inner, int maxWidthDp) {
        scroll = new ScrollView(c);
        if (pendingScrollY > 0) {
            final int y = pendingScrollY;
            pendingScrollY = 0;
            scroll.post(() -> scroll.scrollTo(0, y));
        }
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);
        int p = Ui.dp(c, 16);
        inner.setPadding(p, Ui.dp(c, 4), p, Ui.dp(c, 100));
        if (maxWidthDp > 0) Ui.limitWidth(inner, maxWidthDp);
        padded = inner;
        scroll.addView(inner, new FrameLayout.LayoutParams(Kit.MATCH, Kit.WRAP));
        onInsets(a.pageBottomInset);
        return scroll;
    }

    void onInsets(int bottom) {
        if (padded != null) {
            padded.setPadding(padded.getPaddingLeft(), padded.getPaddingTop(), padded.getPaddingRight(),
                    Ui.dp(c, 100) + bottom);
        }
    }

    /** A card with a title row, for tasks. */
    LinearLayout taskCard(CharSequence title, CharSequence action, Runnable onAction) {
        LinearLayout card = Kit.card(c);
        card.setPadding(Ui.dp(c, 12), Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 8));
        LinearLayout header = Kit.header(c, title, action, onAction);
        header.setPadding(Ui.dp(c, 4), 0, 0, Ui.dp(c, 4));
        card.addView(header);
        return card;
    }

    static LinearLayout.LayoutParams cardLp(Context c) {
        LinearLayout.LayoutParams lp = Kit.lp(Kit.MATCH, Kit.WRAP);
        lp.bottomMargin = Ui.dp(c, 12);
        return lp;
    }
}
