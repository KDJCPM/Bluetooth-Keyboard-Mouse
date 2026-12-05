package com.kdjcp.btinput.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.kdjcp.btinput.core.FloatingControl;

/** One draggable floating control drawn directly on the full-screen touchpad. */
public final class FloatingControlView extends View {

    public interface Listener {
        boolean isEditing();
        void onAction(FloatingControl control);
        void onTapWhileEditing(FloatingControl control);
        void onLongPress(FloatingControl control, boolean down);
        void onMoved(FloatingControl control);
    }

    private final FloatingControl control;
    private final Listener listener;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private final int touchSlop;

    private boolean pressed;
    private boolean dragging;
    private boolean editing;
    private boolean longPressed;
    private float downRawX;
    private float downRawY;
    private float startLeft;
    private float startTop;
    private final Runnable longPress = new Runnable() {
        @Override
        public void run() {
            if (!pressed || dragging || editing || longPressed) {
                return;
            }
            longPressed = true;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            listener.onLongPress(control, true);
            invalidate();
        }
    };

    public FloatingControlView(Context context, FloatingControl control, Listener listener) {
        super(context);
        this.control = control;
        this.listener = listener;
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClickable(true);
        setFocusable(true);
        setContentDescription(control.label);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setTextAlign(Paint.Align.CENTER);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Ui.dpf(context, 1.2f));
    }

    public FloatingControl getControl() {
        return control;
    }

    public void setEditing(boolean editing) {
        this.editing = editing;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(Ui.dp(getContext(), control.widthDp),
                Ui.dp(getContext(), control.heightDp));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        bounds.set(1.5f, 1.5f, getWidth() - 1.5f, getHeight() - 1.5f);
        float radius = Math.min(Ui.dpf(getContext(), 13),
                Math.min(bounds.width(), bounds.height()) / 2f);
        int fill;
        if (pressed && !dragging) {
            fill = 0xF26E8BFF;
        } else if (dragging || editing) {
            fill = 0xF22A3854;
        } else {
            fill = 0xE617233A;
        }
        fillPaint.setColor(fill);
        canvas.drawRoundRect(bounds, radius, radius, fillPaint);

        if (editing) {
            borderPaint.setColor(Ui.TEAL);
            borderPaint.setPathEffect(new DashPathEffect(new float[]{
                    Ui.dpf(getContext(), 6), Ui.dpf(getContext(), 4)}, 0));
        } else {
            borderPaint.setColor(0x99AFC2E8);
            borderPaint.setPathEffect(null);
        }
        canvas.drawRoundRect(bounds, radius, radius, borderPaint);

        String label = control.label;
        float textSize = Ui.dpf(getContext(), 12);
        if (label.length() > 5) {
            textSize = Ui.dpf(getContext(), 10.5f);
        }
        textPaint.setTextSize(textSize);
        textPaint.setColor((pressed && !dragging) ? 0xFF081020 : Ui.TEXT);
        float maxWidth = bounds.width() - Ui.dpf(getContext(), 10);
        float measured = textPaint.measureText(label);
        if (measured > maxWidth && measured > 0) {
            textPaint.setTextSize(textSize * (maxWidth / measured));
        }
        float baseline = bounds.centerY()
                - (textPaint.ascent() + textPaint.descent()) / 2f;
        canvas.drawText(label, bounds.centerX(), baseline, textPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                bringToFront();
                pressed = true;
                dragging = false;
                longPressed = false;
                editing = listener.isEditing();
                downRawX = event.getRawX();
                downRawY = event.getRawY();
                startLeft = getLeft();
                startTop = getTop();
                if (!editing) {
                    postDelayed(longPress, 400);
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                float dx = event.getRawX() - downRawX;
                float dy = event.getRawY() - downRawY;
                if (!dragging && Math.hypot(dx, dy) > touchSlop) {
                    if (editing) {
                        removeCallbacks(longPress);
                        dragging = true;
                    } else if (!longPressed) {
                        removeCallbacks(longPress);
                    }
                }
                if (dragging) {
                    moveBy(dx, dy);
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                removeCallbacks(longPress);
                boolean wasDragging = dragging;
                boolean wasLongPressed = longPressed;
                pressed = false;
                dragging = false;
                longPressed = false;
                invalidate();
                if (wasLongPressed) {
                    listener.onLongPress(control, false);
                } else if (wasDragging) {
                    listener.onMoved(control);
                } else if (editing) {
                    listener.onTapWhileEditing(control);
                } else {
                    listener.onAction(control);
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                removeCallbacks(longPress);
                if (longPressed) {
                    longPressed = false;
                    listener.onLongPress(control, false);
                }
                pressed = false;
                dragging = false;
                invalidate();
                return true;
            }
            default:
                return true;
        }
    }

    private void moveBy(float dx, float dy) {
        View parent = (View) getParent();
        if (parent == null) {
            return;
        }
        float maxLeft = Math.max(0, parent.getWidth() - getWidth());
        float maxTop = Math.max(0, parent.getHeight() - getHeight());
        float left = Math.max(0, Math.min(maxLeft, startLeft + dx));
        float top = Math.max(0, Math.min(maxTop, startTop + dy));
        float snap = Ui.dpf(getContext(), 10);
        float centerLeft = maxLeft / 2f;
        float centerTop = maxTop / 2f;
        if (left < snap) {
            left = 0;
        } else if (Math.abs(left - centerLeft) < snap) {
            left = centerLeft;
        } else if (maxLeft - left < snap) {
            left = maxLeft;
        }
        if (top < snap) {
            top = 0;
        } else if (Math.abs(top - centerTop) < snap) {
            top = centerTop;
        } else if (maxTop - top < snap) {
            top = maxTop;
        }
        control.x = maxLeft <= 0 ? 0 : left / maxLeft;
        control.y = maxTop <= 0 ? 0 : top / maxTop;
        parent.requestLayout();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(longPress);
        if (longPressed) {
            longPressed = false;
            listener.onLongPress(control, false);
        }
        super.onDetachedFromWindow();
    }
}
