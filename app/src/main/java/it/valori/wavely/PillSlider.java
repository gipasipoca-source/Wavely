package it.valori.wavely;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

/** Il cursore a pillola di Voltly: parte colorata fino al pallino, che è pieno con un anello colorato. Va da 0 a max. */
final class PillSlider extends View {
    interface Listener {
        void onValue(int v);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int accent, track, inner;
    private final float ring;
    private int value, max = 1;
    private boolean dragging;
    private Listener listener;

    PillSlider(Context c, int accent, int track, int inner) {
        super(c);
        this.accent = accent;
        this.track = track;
        this.inner = inner;
        this.ring = 4 * c.getResources().getDisplayMetrics().density;
        setFocusable(true);
    }

    void setOnValue(Listener l) {
        listener = l;
    }

    /** Valore letto dal telefono: non vibra e non avvisa. Mentre il dito trascina comanda il dito. */
    void show(int v, int newMax) {
        if (dragging) return;
        int m = Math.max(1, newMax), n = Math.max(0, Math.min(m, v));
        if (n == value && m == max) return;
        value = n;
        max = m;
        describe();
        invalidate();
    }

    int value() {
        return value;
    }

    int max() {
        return max;
    }

    private void describe() {
        setStateDescription(Math.round(100f * value / max) + "%");
    }

    /** Valore scelto dall'utente. */
    private void choose(int v) {
        int n = Math.max(0, Math.min(max, v));
        if (n == value) return;
        value = n;
        describe();
        invalidate();
        SliderHaptics.perform(this, n, 0, max, false);
        if (listener != null) listener.onValue(n);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight(), r = h / 2f;
        // Il centro del pallino corre da r a w - r.
        float cx = r + (float) value / max * (w - 2 * r);
        paint.setColor(track);
        rect.set(0, 0, w, h);
        canvas.drawRoundRect(rect, r, r, paint);
        paint.setColor(accent);
        rect.set(0, 0, cx + r, h);
        canvas.drawRoundRect(rect, r, r, paint);
        paint.setColor(inner);
        canvas.drawCircle(cx, r, r - ring, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = true;
                getParent().requestDisallowInterceptTouchEvent(true);
                // fall through
            case MotionEvent.ACTION_MOVE:
                float r = getHeight() / 2f;
                choose(Math.round((e.getX() - r) / (getWidth() - 2 * r) * max));
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.SeekBar");
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, 0, max, value));
        if (value < max) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        if (value > 0) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    @Override
    public boolean performAccessibilityAction(int action, Bundle args) {
        int step = Math.max(1, Math.round(max / 15f));
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) choose(value + step);
        else if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) choose(value - step);
        else return super.performAccessibilityAction(action, args);
        return true;
    }
}
