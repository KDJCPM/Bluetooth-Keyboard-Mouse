package com.kdjcp.btinput.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.SparseArray;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.graphics.PointF;

import com.kdjcp.btinput.core.HidInput;
import com.kdjcp.btinput.core.HidKeys;
import com.kdjcp.btinput.core.Prefs;

/**
 * Relative touchpad. One finger moves the pointer, two fingers scroll, a
 * stationary one/two/three-finger tap maps to left/right/middle click.
 */
public final class TouchpadView extends View {

    private final HidInput input;
    private final Prefs prefs;
    private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF panel = new RectF();
    private final SparseArray<PointF> pointers = new SparseArray<>();

    private boolean fullscreen;
    private boolean dragArmed;
    private boolean dragging;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable armDrag = new Runnable() {
        @Override
        public void run() {
            if (pointers.size() == 1 && !gestureMoved && !dragging) {
                dragArmed = true;
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                invalidate();
            }
        }
    };
    private float lastX;
    private float lastY;
    private float downX;
    private float downY;
    private float totalMove;
    private long downTime;
    private int maxPointers;
    private boolean gestureMoved;
    private long rippleStart;
    private float rippleX;
    private float rippleY;

    public TouchpadView(Context context, HidInput input, Prefs prefs) {
        super(context);
        this.input = input;
        this.prefs = prefs;
        setClickable(true);
        setFocusable(true);
        setContentDescription("蓝牙触摸板");
        titlePaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        hintPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Ui.dpf(context, 1));
        ripplePaint.setStyle(Paint.Style.STROKE);
        ripplePaint.setStrokeWidth(Ui.dpf(context, 1.5f));
    }

    public void setFullscreen(boolean fullscreen) {
        this.fullscreen = fullscreen;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float radius = Ui.dpf(getContext(), 18);
        panel.set(1, 1, getWidth() - 1, getHeight() - 1);
        if (fullscreen) {
            backgroundPaint.setShader(new LinearGradient(0, 0,
                    getWidth(), getHeight(), 0xFF0B1324, 0xFF05080F,
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, getWidth(), getHeight(), backgroundPaint);
            backgroundPaint.setShader(null);
            drawDotGrid(canvas);
        } else {
            backgroundPaint.setShader(new LinearGradient(0, 0, 0, getHeight(),
                    0xFF0D1728, 0xFF0A111E, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(panel, radius, radius, backgroundPaint);
            backgroundPaint.setShader(null);
            borderPaint.setColor(0xFF233250);
            canvas.drawRoundRect(panel, radius, radius, borderPaint);
            drawDotGrid(canvas);
        }

        float centerX = getWidth() / 2f;
        float centerY = getHeight() / 2f;
        if (getHeight() > Ui.dpf(getContext(), 150)) {
            titlePaint.setColor(fullscreen ? 0x33F2F6FF : 0xFF8FA0BE);
            titlePaint.setTextSize(Ui.dpf(getContext(), fullscreen ? 12 : 13));
            titlePaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(fullscreen ? "全屏触摸板" : "触摸板",
                    centerX, Ui.dpf(getContext(), fullscreen ? 30 : 30), titlePaint);
        }
        if (getHeight() > Ui.dpf(getContext(), 220)) {
            hintPaint.setColor(fullscreen ? 0x44A7B4CC : 0xFF596A87);
            hintPaint.setTextSize(Ui.dpf(getContext(), 11));
            hintPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("单指移动 · 长按拖动 · 双指滚动 · 双指轻点右键",
                    centerX, centerY + Ui.dpf(getContext(), 4), hintPaint);
        }
        if (dragging || dragArmed) {
            hintPaint.setColor(dragging ? Ui.PRIMARY : Ui.TEAL);
            hintPaint.setTextSize(Ui.dpf(getContext(), 11));
            hintPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(dragging ? "左键拖动中" : "拖动就绪",
                    centerX, Ui.dpf(getContext(), 52), hintPaint);
        }

        long now = SystemClock.uptimeMillis();
        long elapsed = now - rippleStart;
        if (elapsed >= 0 && elapsed < 360) {
            float progress = elapsed / 360f;
            ripplePaint.setColor(withAlpha(Ui.PRIMARY,
                    (int) (130 * (1f - progress))));
            float r = Ui.dpf(getContext(), 18) + progress * Ui.dpf(getContext(), 44);
            canvas.drawCircle(rippleX, rippleY, r, ripplePaint);
            postInvalidateOnAnimation();
        }
    }

    private void drawDotGrid(Canvas canvas) {
        float step = Ui.dpf(getContext(), 30);
        dotPaint.setColor(fullscreen ? 0x12FFFFFF : 0x0DFFFFFF);
        for (float y = step; y < getHeight(); y += step) {
            for (float x = step; x < getWidth(); x += step) {
                canvas.drawCircle(x, y, Ui.dpf(getContext(), 0.8f), dotPaint);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                pointers.clear();
                PointF p = new PointF(event.getX(), event.getY());
                pointers.put(event.getPointerId(0), p);
                lastX = p.x;
                lastY = p.y;
                downX = p.x;
                downY = p.y;
                downTime = SystemClock.uptimeMillis();
                totalMove = 0;
                maxPointers = 1;
                gestureMoved = false;
                dragArmed = false;
                if (dragging) {
                    input.mouseButton(HidKeys.MOUSE_LEFT, false);
                }
                dragging = false;
                handler.removeCallbacks(armDrag);
                handler.postDelayed(armDrag, 300);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_POINTER_DOWN: {
                handler.removeCallbacks(armDrag);
                dragArmed = false;
                if (dragging) {
                    input.mouseButton(HidKeys.MOUSE_LEFT, false);
                    dragging = false;
                }
                int index = event.getActionIndex();
                pointers.put(event.getPointerId(index),
                        new PointF(event.getX(index), event.getY(index)));
                maxPointers = Math.max(maxPointers, pointers.size());
                PointF avg = averagePointer();
                lastX = avg.x;
                lastY = avg.y;
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                for (int i = 0; i < event.getPointerCount(); i++) {
                    PointF p = pointers.get(event.getPointerId(i));
                    if (p == null) {
                        p = new PointF();
                        pointers.put(event.getPointerId(i), p);
                    }
                    p.x = event.getX(i);
                    p.y = event.getY(i);
                }
                if (pointers.size() == 1) {
                    PointF p = pointers.valueAt(0);
                    float dx = p.x - lastX;
                    float dy = p.y - lastY;
                    totalMove += Math.abs(dx) + Math.abs(dy);
                    if (totalMove > Ui.dpf(getContext(), 7)) {
                        gestureMoved = true;
                        if (!dragging && !dragArmed) {
                            handler.removeCallbacks(armDrag);
                        }
                    }
                    if (dragArmed && !dragging) {
                        dragArmed = false;
                        dragging = true;
                        input.mouseButton(HidKeys.MOUSE_LEFT, true);
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        invalidate();
                    }
                    float sensitivity = prefs.sensitivity();
                    input.mouseMove(dx * sensitivity, dy * sensitivity);
                    lastX = p.x;
                    lastY = p.y;
                } else if (pointers.size() >= 2) {
                    PointF avg = averagePointer();
                    float dy = avg.y - lastY;
                    float dx = avg.x - lastX;
                    totalMove += Math.abs(dy) + Math.abs(dx);
                    if (totalMove > Ui.dpf(getContext(), 7)) {
                        gestureMoved = true;
                    }
                    float ticks = -dy / Ui.dpf(getContext(), 26);
                    input.scroll(ticks);
                    lastX = avg.x;
                    lastY = avg.y;
                }
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP: {
                int index = event.getActionIndex();
                pointers.remove(event.getPointerId(index));
                if (pointers.size() > 0) {
                    PointF p = pointers.valueAt(0);
                    lastX = p.x;
                    lastY = p.y;
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                handler.removeCallbacks(armDrag);
                long elapsed = SystemClock.uptimeMillis() - downTime;
                if (dragging) {
                    input.mouseButton(HidKeys.MOUSE_LEFT, false);
                    dragging = false;
                    dragArmed = false;
                    pointers.clear();
                    invalidate();
                    return true;
                }
                boolean tap = !gestureMoved && elapsed < 340
                        && pointers.size() <= 1;
                if (tap) {
                    rippleStart = SystemClock.uptimeMillis();
                    rippleX = downX;
                    rippleY = downY;
                    if (maxPointers >= 3) {
                        input.click(HidKeys.MOUSE_MIDDLE);
                    } else if (maxPointers == 2) {
                        input.click(HidKeys.MOUSE_RIGHT);
                    } else {
                        input.click(HidKeys.MOUSE_LEFT);
                    }
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    invalidate();
                }
                dragArmed = false;
                pointers.clear();
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                handler.removeCallbacks(armDrag);
                if (dragging) {
                    input.mouseButton(HidKeys.MOUSE_LEFT, false);
                    dragging = false;
                }
                dragArmed = false;
                pointers.clear();
                invalidate();
                return true;
            }
            default:
                return true;
        }
    }

    private PointF averagePointer() {
        float x = 0;
        float y = 0;
        int count = Math.min(2, pointers.size());
        for (int i = 0; i < count; i++) {
            PointF p = pointers.valueAt(i);
            x += p.x;
            y += p.y;
        }
        return new PointF(x / count, y / count);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((Math.max(0, Math.min(255, alpha))) << 24);
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(armDrag);
        if (dragging) {
            input.mouseButton(HidKeys.MOUSE_LEFT, false);
            dragging = false;
        }
        dragArmed = false;
        input.releaseAll();
        super.onDetachedFromWindow();
    }
}
