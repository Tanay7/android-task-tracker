package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** A progress ring with a big number in the middle and a caption under it. */
final class RingView extends View {

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private float fraction;
    private String center = "", caption = "";

    RingView(Context c, int trackColor, int arcColor, int textColor, int captionColor) {
        super(c);
        float sw = Ui.dp(c, 9);
        for (Paint p : new Paint[]{track, arc}) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(sw);
            p.setStrokeCap(Paint.Cap.ROUND);
        }
        track.setColor(trackColor);
        arc.setColor(arcColor);
        big.setColor(textColor);
        big.setTypeface(Typo.medium());
        big.setTextAlign(Paint.Align.CENTER);
        small.setColor(captionColor);
        small.setTypeface(Typo.regular());
        small.setTextAlign(Paint.Align.CENTER);
    }

    void setArcColor(int color) {
        arc.setColor(color);
        invalidate();
    }

    void set(float fraction, String center, String caption) {
        this.fraction = Math.max(0f, Math.min(1f, fraction));
        this.center = center;
        this.caption = caption == null ? "" : caption;
        setContentDescription(center + " " + this.caption);
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        int size = Math.min(MeasureSpec.getSize(w), MeasureSpec.getSize(h));
        if (MeasureSpec.getMode(h) == MeasureSpec.UNSPECIFIED) size = MeasureSpec.getSize(w);
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight());
        float pad = arc.getStrokeWidth() / 2f + 1;
        r.set(pad, pad, s - pad, s - pad);
        c.drawArc(r, 0, 360, false, track);
        if (fraction > 0) c.drawArc(r, -90, 360 * fraction, false, arc);
        big.setTextSize(s * (center.length() > 4 ? 0.2f : 0.24f));
        small.setTextSize(s * 0.105f);
        float cy = s / 2f + big.getTextSize() * (caption.isEmpty() ? 0.35f : 0.2f);
        c.drawText(center, s / 2f, cy, big);
        if (!caption.isEmpty()) c.drawText(caption, s / 2f, cy + small.getTextSize() * 1.45f, small);
    }
}
