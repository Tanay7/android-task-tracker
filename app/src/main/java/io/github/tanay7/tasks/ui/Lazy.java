package io.github.tanay7.tasks.ui;

import android.widget.ScrollView;

import java.util.ArrayDeque;

/**
 * The rows of a long list, added a few at a time as the list is scrolled near its end: a list of
 * thousands opens as fast as one of forty.
 */
final class Lazy {

    private final ScrollView scroll;
    private final int step;
    private final ArrayDeque<Runnable> waiting = new ArrayDeque<>();
    private int added;

    Lazy(ScrollView scroll, int step) {
        this.scroll = scroll;
        this.step = step;
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> {
            if (y > oy) more();
        });
    }

    /** Starts over. */
    void clear() {
        waiting.clear();
        added = 0;
    }

    /** One more row, added by {@code row} when it is needed. */
    void add(Runnable row) {
        waiting.add(row);
    }

    /** Rows in the list so far. */
    int added() {
        return added;
    }

    /** Fills the first rows, or as many as there were before a refresh ({@code atLeast}). */
    void fill(int atLeast) {
        for (int n = Math.max(step, atLeast); n > 0 && !waiting.isEmpty(); n--) {
            waiting.poll().run();
            added++;
        }
    }

    private void more() {
        if (waiting.isEmpty() || scroll.getChildCount() == 0) return;
        if (scroll.getScrollY() + 3 * scroll.getHeight() >= scroll.getChildAt(0).getHeight()) fill(step);
    }
}
