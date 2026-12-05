package com.kdjcp.btinput.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.kdjcp.btinput.core.HidInput;
import com.kdjcp.btinput.core.HidKeys;

/**
 * Left / middle / right mouse buttons below the normal-mode touchpad.  The
 * middle button becomes a scroll surface once the finger moves, and keeps
 * receiving scroll deltas even after leaving the button or the bar.
 */
public final class MouseButtonBar extends View {

    private static final int NONE = -1;
    private static final int LEFT = 0;
    private static final int MIDDLE = 1;
    private static final int RIGHT = 2;

    private final HidInput input;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF leftBounds = new RectF();
    private final RectF middleBounds = new RectF();
    private final RectF rightBounds = new RectF();
    private final int touchSlop;

    private int active = NONE;
    private boolean middleScrolling;
    private float lastX;
    private float lastY;
    private float totalMove;

    public MouseButtonBar(Context context, HidInput input) {
        super(context);
        this.input = input;
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClickable(true);
        setFocusable(true);
        setContentDescription("鼠标按键：左键、中键/滚动、右键");
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setTextAlign(Paint.Align.CENTER);
        subTextPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        subTextPaint.setTextAlign(Paint.Align.CENTER);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Ui.dpf(context, 1));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        if (height <= 0) {
            height = Ui.dp(getContext(), 56);
        }
        setMeasuredDimension(width, height);
    }

    private void layoutButtons() {
        float pad = Ui.dpf(getContext(), 4);
        float gap = Ui.dpf(getContext(), 6);
        float h = getHeight() - pad * 2;
        float w = getWidth();
        int count = 3;
        float bw = (w - pad * 2 - gap * (count - 1)) / count;
        leftBounds.set(pad, pad, pad + bw, pad + h);
        middleBounds.set(leftBounds.right + gap, pad,
                leftBounds.right + gap + bw, pad + h);
        rightBounds.set(middleBounds.right + gap, pad,
                middleBounds.right + gap + bw, pad + h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        layoutButtons();
        drawButton(canvas, leftBounds, "左键", null, active == LEFT);
        drawButton(canvas, middleBounds, "中键",
                middleScrolling ? "滚动中" : "滑动滚动",
                active == MIDDLE);
        drawButton(canvas, rightBounds, "右键", null, active == RIGHT);
    }

    private void drawButton(Canvas canvas, RectF bounds, String label,
                            String subLabel, boolean pressed) {
        float radius = Ui.dpf(getContext(), 10);
        fillPaint.setColor(pressed ? Ui.PRIMARY : 0xFF17233A);
        canvas.drawRoundRect(bounds, radius, radius, fillPaint);
        borderPaint.setColor(pressed ? 0xFF9DB0FF : Ui.BORDER);
        canvas.drawRoundRect(bounds, radius, radius, borderPaint);

        textPaint.setColor(pressed ? 0xFF081020 : Ui.TEXT);
        textPaint.setTextSize(Ui.dpf(getContext(), 12));
        float centerY = bounds.centerY();
        if (subLabel == null) {
            float baseline = centerY - (textPaint.ascent() + textPaint.descent()) / 2f;
            canvas.drawText(label, bounds.centerX(), baseline, textPaint);
        } else {
            float labelY = centerY - Ui.dpf(getContext(), 6);
            float baseline = labelY - (textPaint.ascent() + textPaint.descent()) / 2f;
            canvas.drawText(label, bounds.centerX(), baseline, textPaint);
            subTextPaint.setColor(pressed ? 0xCC081020 : Ui.MUTED);
            subTextPaint.setTextSize(Ui.dpf(getContext(), 8.5f));
            float subBaseline = centerY + Ui.dpf(getContext(), 8);
            canvas.drawText(subLabel, bounds.centerX(), subBaseline, subTextPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                float x = event.getX();
                float y = event.getY();
                if (leftBounds.contains(x, y)) {
                    active = LEFT;
                    input.mouseButton(HidKeys.MOUSE_LEFT, true);
                } else if (middleBounds.contains(x, y)) {
                    active = MIDDLE;
                    middleScrolling = false;
                    totalMove = 0;
                    lastX = x;
                    lastY = y;
                } else if (rightBounds.contains(x, y)) {
                    active = RIGHT;
                    input.mouseButton(HidKeys.MOUSE_RIGHT, true);
                } else {
                    active = NONE;
                }
                if (active != NONE) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                }
                invalidate();
                return active != NONE;
            }
            case MotionEvent.ACTION_MOVE: {
                if (active == MIDDLE) {
                    float x = event.getX();
                    float y = event.getY();
                    float dx = x - lastX;
                    float dy = y - lastY;
                    totalMove += (float) Math.hypot(dx, dy);
                    if (!middleScrolling
                            && totalMove > touchSlop) {
                        middleScrolling = true;
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                        invalidate();
                    }
                    if (middleScrolling) {
                        float ticks = -dy / Ui.dpf(getContext(), 26);
                        if (Math.abs(ticks) > 0.0001f) {
                            input.scroll(ticks);
                        }
                    }
                    lastX = x;
                    lastY = y;
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (active == LEFT) {
                    input.mouseButton(HidKeys.MOUSE_LEFT, false);
                } else if (active == RIGHT) {
                    input.mouseButton(HidKeys.MOUSE_RIGHT, false);
                } else if (active == MIDDLE && !middleScrolling) {
                    input.click(HidKeys.MOUSE_MIDDLE);
                }
                active = NONE;
                middleScrolling = false;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                if (active == LEFT) {
                    input.mouseButton(HidKeys.MOUSE_LEFT, false);
                } else if (active == RIGHT) {
                    input.mouseButton(HidKeys.MOUSE_RIGHT, false);
                }
                active = NONE;
                middleScrolling = false;
                invalidate();
                return true;
            }
            default:
                return true;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (active == LEFT) {
            input.mouseButton(HidKeys.MOUSE_LEFT, false);
        } else if (active == RIGHT) {
            input.mouseButton(HidKeys.MOUSE_RIGHT, false);
        }
        active = NONE;
        middleScrolling = false;
        super.onDetachedFromWindow();
    }
}
