package io.github.tanay7.tasks.ui;

import android.content.ClipData;
import android.content.ClipDescription;
import android.view.DragEvent;
import android.view.View;
import android.widget.ScrollView;

/** Tasks held down and dragged to a day or an hour, scrolling along at the edges. */
final class Dragging {

    private Dragging() {}

    private static final String LABEL = "task";

    interface Drop { void on(long task); }

    /** Holding {@code v} drags the task; {@code half}: the finger is in the middle of something with a height that matters. */
    static void source(View v, long task, boolean half) {
        v.setOnLongClickListener(x -> {
            Ui.tick(v);
            ClipData data = new ClipData(new ClipDescription(LABEL, new String[]{ClipDescription.MIMETYPE_TEXT_PLAIN}),
                    new ClipData.Item(String.valueOf(task)));
            v.startDragAndDrop(data, new View.DragShadowBuilder(v), half ? v.getHeight() / 2 : 0, 0);
            return true;
        });
    }

    static boolean ours(DragEvent e) {
        return e.getClipDescription() != null && e.getClipDescription().getLabel() != null
                && LABEL.contentEquals(e.getClipDescription().getLabel());
    }

    /** The dropped task, or 0. */
    static long task(DragEvent e) {
        try {
            return Long.parseLong(e.getClipData().getItemAt(0).getText().toString());
        } catch (RuntimeException x) {
            return 0;
        }
    }

    static int offset(DragEvent e) {
        return e.getLocalState() instanceof Integer ? (Integer) e.getLocalState() : 0;
    }

    /** Lets tasks be dropped on {@code v}, which is lit while one is over it. */
    static void target(View v, ScrollView scroll, Drop drop) {
        Edge edge = scroll == null ? null : new Edge(scroll);
        v.setOnDragListener((x, e) -> {
            switch (e.getAction()) {
                case DragEvent.ACTION_DRAG_STARTED:
                    return ours(e);
                case DragEvent.ACTION_DRAG_ENTERED:
                    v.setActivated(true);
                    v.setAlpha(0.6f);
                    return true;
                case DragEvent.ACTION_DRAG_LOCATION:
                    if (edge != null) edge.at(v, e.getY());
                    return true;
                case DragEvent.ACTION_DROP:
                    long task = task(e);
                    off(v, edge);
                    if (task == 0) return false;
                    drop.on(task);
                    return true;
                case DragEvent.ACTION_DRAG_EXITED:
                case DragEvent.ACTION_DRAG_ENDED:
                    off(v, edge);
                    return true;
                default:
                    return true;
            }
        });
    }

    private static void off(View v, Edge edge) {
        v.setActivated(false);
        v.setAlpha(1);
        if (edge != null) edge.stop();
    }

    /** Keeps scrolling while the finger is near the top or the bottom. */
    static final class Edge implements Runnable {
        private final ScrollView scroll;
        private int step;

        Edge(ScrollView scroll) {
            this.scroll = scroll;
        }

        /** The finger is at {@code y} of {@code v}, a view inside the scroll view. */
        void at(View v, float y) {
            int[] a = new int[2], b = new int[2];
            v.getLocationInWindow(a);
            scroll.getLocationInWindow(b);
            float in = a[1] + y - b[1];
            int zone = Ui.dp(scroll.getContext(), 56), was = step;
            step = in < zone ? -Ui.dp(scroll.getContext(), 8) : in > scroll.getHeight() - zone ? Ui.dp(scroll.getContext(), 8) : 0;
            if (was == 0 && step != 0) scroll.postOnAnimation(this);
        }

        void stop() {
            step = 0;
        }

        @Override
        public void run() {
            if (step == 0) return;
            scroll.scrollBy(0, step);
            scroll.postOnAnimation(this);
        }
    }
}
