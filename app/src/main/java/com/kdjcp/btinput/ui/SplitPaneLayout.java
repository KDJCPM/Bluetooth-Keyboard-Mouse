package com.kdjcp.btinput.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import com.kdjcp.btinput.core.Prefs;

/** Splits the work area between the keyboard and the touchpad in four directions. */
public final class SplitPaneLayout extends ViewGroup {

    private final View keyboard;
    private final View touchpad;
    private String side = Prefs.SIDE_TOP;
    private float keyboardScale = 1f;
    private float touchpadScale = 1f;
    private final int gap;

    public SplitPaneLayout(Context context, View keyboard, View touchpad) {
        super(context);
        this.keyboard = keyboard;
        this.touchpad = touchpad;
        this.gap = Ui.dp(context, 8);
        addView(keyboard);
        addView(touchpad);
    }

    public void setConfiguration(String side, float keyboardScale, float touchpadScale) {
        this.side = side == null ? Prefs.SIDE_TOP : side;
        this.keyboardScale = keyboardScale;
        this.touchpadScale = touchpadScale;
        requestLayout();
    }

    private boolean horizontal() {
        return Prefs.SIDE_LEFT.equals(side) || Prefs.SIDE_RIGHT.equals(side);
    }

    private int visibleCount() {
        int count = 0;
        if (keyboard.getVisibility() == VISIBLE) count++;
        if (touchpad.getVisibility() == VISIBLE) count++;
        return count;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        int left = getPaddingLeft();
        int top = getPaddingTop();
        int right = getPaddingRight();
        int bottom = getPaddingBottom();
        int availableW = Math.max(1, width - left - right);
        int availableH = Math.max(1, height - top - bottom);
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
        } else if (horizontal()) {
            int usable = Math.max(1, availableW - gap);
            float wk = 0.58f * keyboardScale;
            float wt = 0.42f * touchpadScale;
            int kw = Math.max(1, Math.round(usable * wk / (wk + wt)));
            int tw = Math.max(1, usable - kw);
            keyboard.measure(MeasureSpec.makeMeasureSpec(kw, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(availableH, MeasureSpec.EXACTLY));
            touchpad.measure(MeasureSpec.makeMeasureSpec(tw, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(availableH, MeasureSpec.EXACTLY));
        } else {
            int usable = Math.max(1, availableH - gap);
            float wk = 0.56f * keyboardScale;
            float wt = 0.44f * touchpadScale;
            int kh = Math.max(1, Math.round(usable * wk / (wk + wt)));
            int th = Math.max(1, usable - kh);
            keyboard.measure(MeasureSpec.makeMeasureSpec(availableW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(kh, MeasureSpec.EXACTLY));
            touchpad.measure(MeasureSpec.makeMeasureSpec(availableW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(th, MeasureSpec.EXACTLY));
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
        if (horizontal()) {
            if (Prefs.SIDE_LEFT.equals(side)) {
                int tw = touchpad.getMeasuredWidth();
                touchpad.layout(left, top, left + tw, bottom);
                keyboard.layout(left + tw + gap, top, right, bottom);
            } else {
                int kw = keyboard.getMeasuredWidth();
                keyboard.layout(left, top, left + kw, bottom);
                touchpad.layout(left + kw + gap, top, right, bottom);
            }
        } else {
            if (Prefs.SIDE_TOP.equals(side)) {
                int th = touchpad.getMeasuredHeight();
                touchpad.layout(left, top, right, top + th);
                keyboard.layout(left, top + th + gap, right, bottom);
            } else {
                int kh = keyboard.getMeasuredHeight();
                keyboard.layout(left, top, right, top + kh);
                touchpad.layout(left, top + kh + gap, right, bottom);
            }
        }
    }
}
