package io.github.tanay7.tasks.ui;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.tanay7.tasks.R;

/** A snackbar: a short message at the bottom of a screen with an optional action, gone after a few seconds. */
final class Snack {

    private Snack() {}

    private static final Object TAG = new Object();

    /** Extra space to keep free at the bottom (navigation bar, bottom navigation). */
    static int bottomInset;

    static void show(FrameLayout frame, CharSequence text, CharSequence actionText, final Runnable action) {
        if (frame == null) return;
        for (int i = frame.getChildCount() - 1; i >= 0; i--) {
            if (frame.getChildAt(i).getTag() == TAG) frame.removeViewAt(i);
        }
        android.content.Context c = frame.getContext();
        final LinearLayout bar = Kit.row(c);
        bar.setTag(TAG);
        bar.setBackgroundResource(R.drawable.bg_snackbar);
        bar.setElevation(Ui.dp(c, 6));
        bar.setPadding(Ui.dp(c, 16), Ui.dp(c, 4), Ui.dp(c, 6), Ui.dp(c, 4));
        bar.setMinimumHeight(Ui.dp(c, 52));
        TextView t = Kit.text(c, text, 15, R.color.snackbar_text);
        t.setMaxLines(3);
        bar.addView(t, Kit.weight(1));
        if (actionText != null && action != null) {
            TextView a = Kit.bold(c, actionText, 15, R.color.primary);
            a.setTextColor(Appearance.ink(c.getColor(R.color.primary)));
            a.setPadding(Ui.dp(c, 12), Ui.dp(c, 12), Ui.dp(c, 12), Ui.dp(c, 12));
            a.setBackgroundResource(R.drawable.bg_drawer_item);
            a.setOnClickListener(v -> {
                action.run();
                remove(bar);
            });
            bar.addView(a);
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Math.min(Ui.dp(c, 560),
                frame.getWidth() > 0 ? frame.getWidth() - Ui.dp(c, 24) : ViewGroup.LayoutParams.MATCH_PARENT),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.setMargins(Ui.dp(c, 12), 0, Ui.dp(c, 12), Ui.dp(c, 12) + bottomInset);
        frame.addView(bar, lp);
        bar.setAlpha(0f);
        bar.setTranslationY(Ui.dp(c, 24));
        bar.animate().alpha(1f).translationY(0).setDuration(180).start();
        bar.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        bar.postDelayed(() -> remove(bar), action != null ? 5000 : 3000);
    }

    private static void remove(View bar) {
        if (bar.getParent() == null) return;
        bar.animate().alpha(0f).setDuration(150).withEndAction(() -> {
            if (bar.getParent() instanceof ViewGroup) ((ViewGroup) bar.getParent()).removeView(bar);
        }).start();
    }
}
