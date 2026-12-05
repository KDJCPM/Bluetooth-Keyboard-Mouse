package com.kdjcp.btinput.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import com.kdjcp.btinput.core.Prefs;

/**
 * Keyboard / touchpad split in four directions.
 *
 * <p>When both panes are visible the keyboard gets a fixed-aspect rectangle
 * whose near edge touches the touchpad and whose far edge touches the outer
 * edge of the work area. The single size slider changes the keyboard size and
 * therefore moves the dividing line.</p>
 */
public final class SplitPaneLayout extends ViewGroup {

    private static final float KEYBOARD_ASPECT = 1.55f;
    private static final float MIN_FRACTION = 0.72f;
    private static final float MAX_FRACTION = 1.0f;

    private final View keyboard;
    private final View touchpad;
    private String side = Prefs.SIDE_TOP;
    private float keyboardScale = 1f;

    public SplitPaneLayout(Context context, View keyboard, View touchpad) {
        super(context);
        this.keyboard = keyboard;
        this.touchpad = touchpad;
        addView(keyboard);
        addView(touchpad);
    }

    public void setConfiguration(String side, float keyboardScale) {
        this.side = side == null ? Prefs.SIDE_TOP : side;
        this.keyboardScale = keyboardScale;
        requestLayout();
    }

    private boolean horizontal() {
        return Prefs.SIDE_LEFT.equals(side) || Prefs.SIDE_RIGHT.equals(side);
    }

    private float keyboardFraction(boolean horizontal) {
        float t = (keyboardScale - 0.6f) / 0.8f;
        t = Math.max(0f, Math.min(1f, t));
        if (horizontal) {
            // A side-by-side keyboard must stay narrow enough to leave a
            // usable touchpad column while keeping its fixed aspect ratio.
            return 0.45f + 0.20f * t;
        }
        return MIN_FRACTION + (MAX_FRACTION - MIN_FRACTION) * t;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        int availableW = Math.max(1, width - getPaddingLeft() - getPaddingRight());
        int availableH = Math.max(1, height - getPaddingTop() - getPaddingBottom());
        boolean kb = keyboard.getVisibility() == VISIBLE;
        boolean tp = touchpad.getVisibility() == VISIBLE;

        if (!kb && !tp) {
            setMeasuredDimension(width, height);
            return;
        }
        if (kb && !tp) {
            keyboard.measure(MeasureSpec.makeMeasureSpec(availableW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(availableH, MeasureSpec.EXACTLY));
        } else if (!kb && tp) {
            touchpad.measure(MeasureSpec.makeMeasureSpec(availableW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(availableH, MeasureSpec.EXACTLY));
        } else {
            boolean horizontal = horizontal();
            float fraction = keyboardFraction(horizontal);
            if (horizontal) {
                int kw = Math.max(1, Math.round(availableW * fraction));
                int kh = Math.max(1, Math.round(kw / KEYBOARD_ASPECT));
                if (kh > availableH) {
                    kh = availableH;
                    kw = Math.max(1, Math.round(kh * KEYBOARD_ASPECT));
                }
                int tw = Math.max(1, availableW - kw);
                keyboard.measure(MeasureSpec.makeMeasureSpec(kw, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(kh, MeasureSpec.EXACTLY));
                touchpad.measure(MeasureSpec.makeMeasureSpec(tw, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(availableH, MeasureSpec.EXACTLY));
            } else {
                int kw = Math.max(1, Math.round(availableW * fraction));
                int kh = Math.max(1, Math.round(kw / KEYBOARD_ASPECT));
                if (kh > availableH) {
                    kh = availableH;
                    kw = Math.max(1, Math.round(kh * KEYBOARD_ASPECT));
                    if (kw > availableW) {
                        kw = availableW;
                        kh = Math.max(1, Math.round(kw / KEYBOARD_ASPECT));
                    }
                }
                int th = Math.max(1, availableH - kh);
                keyboard.measure(MeasureSpec.makeMeasureSpec(kw, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(kh, MeasureSpec.EXACTLY));
                touchpad.measure(MeasureSpec.makeMeasureSpec(availableW, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(th, MeasureSpec.EXACTLY));
            }
        }
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int left = getPaddingLeft();
        int top = getPaddingTop();
        int right = getWidth() - getPaddingRight();
        int bottom = getHeight() - getPaddingBottom();
        boolean kb = keyboard.getVisibility() == VISIBLE;
        boolean tp = touchpad.getVisibility() == VISIBLE;
        if (!kb && !tp) {
            return;
        }
        if (kb && !tp) {
            keyboard.layout(left, top, right, bottom);
            return;
        }
        if (!kb && tp) {
            touchpad.layout(left, top, right, bottom);
            return;
        }

        int kw = keyboard.getMeasuredWidth();
        int kh = keyboard.getMeasuredHeight();
        int aw = right - left;
        int ah = bottom - top;
        if (horizontal()) {
            int ky = top + (ah - kh) / 2;
            if (Prefs.SIDE_LEFT.equals(side)) {
                int tw = touchpad.getMeasuredWidth();
                touchpad.layout(left, top, left + tw, bottom);
                keyboard.layout(left + tw, ky, right, ky + kh);
            } else {
                keyboard.layout(left, ky, left + kw, ky + kh);
                touchpad.layout(left + kw, top, right, bottom);
            }
        } else {
            int kx = left + (aw - kw) / 2;
            if (Prefs.SIDE_TOP.equals(side)) {
                int th = touchpad.getMeasuredHeight();
                touchpad.layout(left, top, right, top + th);
                keyboard.layout(kx, top + th, kx + kw, bottom);
            } else {
                keyboard.layout(kx, top, kx + kw, top + kh);
                touchpad.layout(left, top + kh, right, bottom);
            }
        }
    }
}
