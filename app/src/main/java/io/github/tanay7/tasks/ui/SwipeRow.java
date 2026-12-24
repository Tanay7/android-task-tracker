package io.github.tanay7.tasks.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

/**
 * A row that can be swiped to either side for its two actions. What lets go will do shows in the
 * space the row leaves, in full colour once it is far enough. Up and down still scrolls the list.
 */
final class SwipeRow extends FrameLayout {

    /** One side's action. {@code leaves}: the row slides away first (it is done), instead of back. */
    static final class Action {
        final Drawable icon;
        final String label;
        final int color;
        /** What is readable on it: the dark themes have light greens. */
        final int ink;
        final boolean leaves;
        final Runnable run;

        Action(Context c, int icon, String label, int color, boolean leaves, Runnable run) {
            this.icon = c.getDrawable(icon).mutate();
            ink = Color.luminance(color) > 0.35f ? 0xFF111827 : 0xFFFFFFFF;
            this.icon.setTint(ink);
            this.label = label;
            this.color = color;
            this.leaves = leaves;
            this.run = run;
        }
    }

    private final View row;
    /** Swiping towards the end of the line (right, where text runs left to right), and back. */
    private final Action forward, back;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int slop, far, fling;
    private float downX, downY, x;
    private boolean dragging, armed;
    private VelocityTracker speed;

    SwipeRow(Context c, View row, Action forward, Action back) {
        super(c);
        this.row = row;
        this.forward = forward;
        this.back = back;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        far = Ui.dp(c, 96);
        fling = Ui.dp(c, 700);
        text.setTypeface(Typo.medium());
        text.setTextSize(Ui.dp(c, 14) * Math.min(1.3f, c.getResources().getConfiguration().fontScale));
        setWillNotDraw(false);
        addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    private Action action() {
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        return x == 0 ? null : (x > 0) != rtl ? forward : back;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                dragging = armed = false;
                break;
            case MotionEvent.ACTION_MOVE: {
                float dx = Math.abs(e.getX() - downX), dy = Math.abs(e.getY() - downY);
                if (!dragging && dx > slop * 1.5f && dx > 2 * dy) {
                    dragging = true;
                    downX = e.getX();
                    speed = VelocityTracker.obtain();
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                break;
            }
            default:
                break;
        }
        return dragging;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!dragging) return super.onTouchEvent(e);
        if (speed != null) speed.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_MOVE: {
                move(e.getX() - downX);
                boolean now = Math.abs(x) >= threshold();
                if (now && !armed) Ui.tick(this);
                armed = now;
                return true;
            }
            case MotionEvent.ACTION_UP: {
                speed.computeCurrentVelocity(1000);
                float v = speed.getXVelocity();
                boolean flung = Math.abs(v) > fling && Math.signum(v) == Math.signum(x) && Math.abs(x) > far / 3f;
                release((armed || flung) ? action() : null);
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                release(null);
                return true;
            default:
                return true;
        }
    }

    private float threshold() {
        return Math.min(far, getWidth() * 0.35f);
    }

    private void move(float to) {
        x = to;
        row.setTranslationX(to);
        invalidate();
    }

    private void release(Action done) {
        dragging = false;
        if (speed != null) speed.recycle();
        speed = null;
        float to = done != null && done.leaves ? Math.signum(x) * getWidth() : 0;
        ValueAnimator a = ValueAnimator.ofFloat(x, to);
        a.setDuration(160);
        a.setInterpolator(new DecelerateInterpolator());
        a.addUpdateListener(v -> move((Float) v.getAnimatedValue()));
        a.start();
        // not at the animation's end: the row may be gone by then (a refresh, another page)
        if (done == null) return;
        postDelayed(done.run, done.leaves ? 140 : 0);
        // still here (the list keeps finished tasks as they are): back in place
        if (done.leaves) postDelayed(() -> move(0), 600);
    }

    @Override
    protected void onDraw(Canvas c) {
        Action a = action();
        if (a == null) return;
        int w = getWidth(), h = getHeight(), gap = Ui.dp(getContext(), 16), size = Ui.dp(getContext(), 22);
        boolean left = x > 0;
        c.save();
        if (left) c.clipRect(0, 0, x, h);
        else c.clipRect(w + x, 0, w, h);
        float r = Ui.dp(getContext(), 14);
        fill.setColor(a.color);
        fill.setAlpha(Math.abs(x) >= threshold() ? 255 : 150);
        c.drawRoundRect(0, 0, w, h, r, r, fill);
        int top = (h - size) / 2;
        int ix = left ? gap : w - gap - size;
        a.icon.setBounds(ix, top, ix + size, top + size);
        a.icon.draw(c);
        text.setColor(a.ink);
        text.setTextAlign(left ? Paint.Align.LEFT : Paint.Align.RIGHT);
        float base = h / 2f - (text.ascent() + text.descent()) / 2f;
        c.drawText(a.label, left ? gap + size + gap / 2f : w - gap - size - gap / 2f, base, text);
        c.restore();
    }
}
