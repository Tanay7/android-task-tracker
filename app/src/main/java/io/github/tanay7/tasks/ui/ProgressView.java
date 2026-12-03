package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import io.github.tanay7.tasks.R;

/** A rounded progress bar. */
final class ProgressView extends View {

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private float fraction;
    /** Its own height, whatever layout parameters it is given. */
    private int heightPx;

    ProgressView(Context c, float fraction, int color) {
        super(c);
        track.setColor(c.getColor(R.color.track));
        fill.setColor(color);
        this.fraction = Math.max(0f, Math.min(1f, fraction));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    static ProgressView of(Context c, float fraction, int color, int heightDp) {
        ProgressView p = new ProgressView(c, fraction, color);
        p.heightPx = Ui.dp(c, heightDp);
        p.setLayoutParams(Kit.lp(Kit.MATCH, p.heightPx));
        return p;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int h = heightPx > 0 ? heightPx : getDefaultSize(getSuggestedMinimumHeight(), heightSpec);
        setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), widthSpec), h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float h = getHeight(), w = getWidth(), rad = h / 2f;
        r.set(0, 0, w, h);
        canvas.drawRoundRect(r, rad, rad, track);
        if (fraction <= 0f) return;
        float fw = Math.max(h, w * fraction);
        if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) r.set(w - fw, 0, w, h);
        else r.set(0, 0, fw, h);
        canvas.drawRoundRect(r, rad, rad, fill);
    }
}
