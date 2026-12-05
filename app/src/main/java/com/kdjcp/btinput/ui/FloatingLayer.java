package com.kdjcp.btinput.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import com.kdjcp.btinput.core.FloatingControl;

import java.util.ArrayList;
import java.util.List;

/** Transparent layer that positions free-floating controls above the touchpad. */
public final class FloatingLayer extends ViewGroup implements FloatingControlView.Listener {

    public interface Host {
        void onFloatingAction(FloatingControl control);
        void onFloatingTapWhileEditing(FloatingControl control);
        void onFloatingLongPress(FloatingControl control, boolean down);
        void onFloatingMoved(FloatingControl control);
    }

    private final List<FloatingControl> controls;
    private final Host host;
    private boolean editing;

    public FloatingLayer(Context context, List<FloatingControl> controls, Host host) {
        super(context);
        this.controls = new ArrayList<>(controls);
        this.host = host;
        setClipChildren(false);
        setClipToPadding(false);
        for (FloatingControl control : this.controls) {
            addControlView(control);
        }
    }

    private void addControlView(FloatingControl control) {
        FloatingControlView view = new FloatingControlView(getContext(), control, this);
        view.setEditing(editing);
        addView(view);
    }

    public List<FloatingControl> getControls() {
        return new ArrayList<>(controls);
    }

    public void addControl(FloatingControl control) {
        controls.add(control);
        addControlView(control);
        requestLayout();
    }

    public void removeControl(FloatingControl control) {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child instanceof FloatingControlView) {
                FloatingControlView fcv = (FloatingControlView) child;
                if (fcv.getControl() == control) {
                    removeViewAt(i);
                    break;
                }
            }
        }
        controls.remove(control);
        requestLayout();
    }

    public void replaceControls(List<FloatingControl> newControls) {
        removeAllViews();
        controls.clear();
        controls.addAll(newControls);
        for (FloatingControl control : controls) {
            addControlView(control);
        }
        requestLayout();
    }

    public void refreshControls() {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child instanceof FloatingControlView) {
                child.invalidate();
            }
        }
    }

    public void setEditing(boolean editing) {
        this.editing = editing;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child instanceof FloatingControlView) {
                ((FloatingControlView) child).setEditing(editing);
            }
        }
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            child.measure(MeasureSpec.makeMeasureSpec(
                            Ui.dp(getContext(), ((FloatingControlView) child)
                                    .getControl().widthDp), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(
                            Ui.dp(getContext(), ((FloatingControlView) child)
                                    .getControl().heightDp), MeasureSpec.EXACTLY));
        }
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int width = getWidth();
        int height = getHeight();
        for (int i = 0; i < getChildCount(); i++) {
            FloatingControlView child = (FloatingControlView) getChildAt(i);
            FloatingControl control = child.getControl();
            int cw = child.getMeasuredWidth();
            int ch = child.getMeasuredHeight();
            int maxLeft = Math.max(0, width - cw);
            int maxTop = Math.max(0, height - ch);
            int left = Math.round(control.x * maxLeft);
            int top = Math.round(control.y * maxTop);
            child.layout(left, top, left + cw, top + ch);
        }
    }

    @Override
    public boolean isEditing() {
        return editing;
    }

    @Override
    public void onAction(FloatingControl control) {
        host.onFloatingAction(control);
    }

    @Override
    public void onTapWhileEditing(FloatingControl control) {
        host.onFloatingTapWhileEditing(control);
    }

    @Override
    public void onLongPress(FloatingControl control, boolean down) {
        host.onFloatingLongPress(control, down);
    }

    @Override
    public void onMoved(FloatingControl control) {
        host.onFloatingMoved(control);
    }
}
