package com.kdjcp.btinput.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseArray;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import com.kdjcp.btinput.core.HidInput;
import com.kdjcp.btinput.core.HidKeys;

import java.util.ArrayList;
import java.util.List;

/**
 * Compact six-row HID keyboard (function row + five main rows). Modifier keys
 * are sticky: one tap arms them for a single chord, a second tap locks them,
 * a third releases them. In capture mode key presses are reported to a
 * listener instead of being sent to the host.
 */
public final class HidKeyboardView extends View {

    private static final int KIND_KEY = 0;
    private static final int KIND_SHIFT = 1;
    private static final int KIND_CAPS = 2;
    private static final int KIND_LAYER = 3;
    private static final int KIND_LANG = 4;
    private static final int KIND_MOD = 5;
    private static final float KEYBOARD_ASPECT = 1.55f;
    private static final float BASE_FIT = 1f;
    public static final int ALIGN_START = 0;
    public static final int ALIGN_CENTER = 1;
    public static final int ALIGN_END = 2;

    private static final class Key {
        int kind = KIND_KEY;
        int usage;
        String label;
        float weight = 1f;
        boolean needsShift;
        boolean repeat;
        boolean down;
        boolean tempShift;
        final RectF bounds = new RectF();
    }

    public interface CaptureListener {
        void onKeyCaptured(int usage, boolean needsShift);
    }

    private static final class Row {
        final List<Key> keys = new ArrayList<>();
        float totalWeight;
        float heightFactor = 1f;
    }

    private final HidInput input;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint keyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subtitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF panel = new RectF();
    private final List<Row> rows = new ArrayList<>();
    private final SparseArray<Key> activePointers = new SparseArray<>();

    private boolean symbolLayer;
    private boolean shiftActive;
    private boolean shiftLocked;
    private boolean capsLocked;
    private boolean ctrlActive;
    private boolean ctrlLocked;
    private boolean altActive;
    private boolean altLocked;
    private boolean winActive;
    private boolean winLocked;

    private Key repeatKey;
    private Runnable repeatRunnable;
    private boolean captureMode;
    private CaptureListener captureListener;
    private float scale = 1f;
    private boolean fixedAspect;
    private int horizontalAlign = ALIGN_CENTER;
    private int verticalAlign = ALIGN_CENTER;

    public HidKeyboardView(Context context, HidInput input) {
        super(context);
        this.input = input;
        setFocusable(true);
        setClickable(true);
        setContentDescription("屏幕键盘");
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setTextAlign(Paint.Align.CENTER);
        subtitlePaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        subtitlePaint.setTextAlign(Paint.Align.CENTER);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Ui.dpf(context, 1));
        buildRows();
    }

    private void buildRows() {
        rows.clear();
        addFunctionRow();
        if (!symbolLayer) {
            addRow(new Key[]{key("1", '1', 1f),
                    key("2", '2', 1f), key("3", '3', 1f), key("4", '4', 1f),
                    key("5", '5', 1f), key("6", '6', 1f), key("7", '7', 1f),
                    key("8", '8', 1f), key("9", '9', 1f), key("0", '0', 1f),
                    key("-", '-', 1f), key("=", '=', 1f),
                    action("⌫", HidKeys.BACKSPACE, 1.5f, KIND_KEY, true)});
            addRow(new Key[]{action("Tab", HidKeys.TAB, 1.3f, KIND_KEY, false),
                    key("q", 'q', 1f), key("w", 'w', 1f), key("e", 'e', 1f),
                    key("r", 'r', 1f), key("t", 't', 1f), key("y", 'y', 1f),
                    key("u", 'u', 1f), key("i", 'i', 1f), key("o", 'o', 1f),
                    key("p", 'p', 1f), key("[", '[', 1f), key("]", ']', 1f)});
            addRow(new Key[]{action("Caps", HidKeys.CAPS_LOCK, 1.25f, KIND_CAPS, false),
                    key("a", 'a', 1f), key("s", 's', 1f), key("d", 'd', 1f),
                    key("f", 'f', 1f), key("g", 'g', 1f), key("h", 'h', 1f),
                    key("j", 'j', 1f), key("k", 'k', 1f), key("l", 'l', 1f),
                    key(";", ';', 1f), key("'", '\'', 1f),
                    action("Enter", HidKeys.ENTER, 1.8f, KIND_KEY, false)});
            addRow(new Key[]{action("Shift", 0, 1.5f, KIND_SHIFT, false),
                    key("z", 'z', 1f), key("x", 'x', 1f), key("c", 'c', 1f),
                    key("v", 'v', 1f), key("b", 'b', 1f), key("n", 'n', 1f),
                    key("m", 'm', 1f), key(",", ',', 1f), key(".", '.', 1f),
                    key("/", '/', 1f),
                    action("Shift", 0, 1.5f, KIND_SHIFT, false)});
            addRow(new Key[]{modifier("Ctrl", HidKeys.MOD_LEFT_CTRL),
                    modifier("Alt", HidKeys.MOD_LEFT_ALT),
                    modifier("Win", HidKeys.MOD_LEFT_GUI),
                    action("中", 0, 0.9f, KIND_LANG, false),
                    action("?123", 0, 1.1f, KIND_LAYER, false),
                    action("空格", HidKeys.SPACE, 2.8f, KIND_KEY, false),
                    action("←", HidKeys.LEFT, 0.9f, KIND_KEY, true),
                    action("↑", HidKeys.UP, 0.9f, KIND_KEY, true),
                    action("↓", HidKeys.DOWN, 0.9f, KIND_KEY, true),
                    action("→", HidKeys.RIGHT, 0.9f, KIND_KEY, true)});
        } else {
            addRow(new Key[]{charKey("!", '!'), charKey("@", '@'),
                    charKey("#", '#'), charKey("$", '$'), charKey("%", '%'),
                    charKey("^", '^'), charKey("&", '&'), charKey("*", '*'),
                    charKey("(", '('), charKey(")", ')'), charKey("_", '_'),
                    charKey("+", '+'),
                    action("⌫", HidKeys.BACKSPACE, 1.5f, KIND_KEY, true)});
            addRow(new Key[]{action("Tab", HidKeys.TAB, 1.3f, KIND_KEY, false),
                    charKey("~", '~'), charKey("{", '{'), charKey("}", '}'),
                    charKey("[", '['), charKey("]", ']'), charKey("|", '|'),
                    charKey(";", ';'), charKey(":", ':'), charKey("'", '\''),
                    charKey("\"", '"'), charKey("\\", '\\'),
                    charKey("/", '/')});
            addRow(new Key[]{action("Caps", HidKeys.CAPS_LOCK, 1.25f, KIND_CAPS, false),
                    charKey("<", '<'), charKey(">", '>'), charKey(",", ','),
                    charKey(".", '.'), charKey("?", '?'), charKey("-", '-'),
                    charKey("=", '='), charKey("`", '`'), charKey("$", '$'),
                    charKey("%", '%'),
                    action("Enter", HidKeys.ENTER, 1.8f, KIND_KEY, false)});
            addRow(new Key[]{action("Shift", 0, 1.5f, KIND_SHIFT, false),
                    charKey("!", '!'), charKey("@", '@'), charKey("#", '#'),
                    charKey("&", '&'), charKey("*", '*'), charKey("(", '('),
                    charKey(")", ')'), charKey("<", '<'), charKey(">", '>'),
                    charKey("?", '?'),
                    action("Shift", 0, 1.5f, KIND_SHIFT, false)});
            addRow(new Key[]{action("ABC", 0, 1.1f, KIND_LAYER, false),
                    modifier("Ctrl", HidKeys.MOD_LEFT_CTRL),
                    modifier("Alt", HidKeys.MOD_LEFT_ALT),
                    modifier("Win", HidKeys.MOD_LEFT_GUI),
                    action("中", 0, 0.9f, KIND_LANG, false),
                    action("空格", HidKeys.SPACE, 2.8f, KIND_KEY, false),
                    action("←", HidKeys.LEFT, 0.9f, KIND_KEY, true),
                    action("↑", HidKeys.UP, 0.9f, KIND_KEY, true),
                    action("↓", HidKeys.DOWN, 0.9f, KIND_KEY, true),
                    action("→", HidKeys.RIGHT, 0.9f, KIND_KEY, true)});
        }
    }

    private Key key(String label, char character, float weight) {
        Key k = new Key();
        k.label = label;
        k.usage = HidKeys.usageForChar(character);
        k.needsShift = HidKeys.shiftForChar(character);
        k.weight = weight;
        k.kind = KIND_KEY;
        return k;
    }

    private Key charKey(String label, char character) {
        return key(label, character, 1f);
    }

    private Key action(String label, int usage, float weight, int kind, boolean repeat) {
        Key k = new Key();
        k.label = label;
        k.usage = usage;
        k.weight = weight;
        k.kind = kind;
        k.repeat = repeat;
        return k;
    }

    private Key modifier(String label, int usage) {
        Key k = new Key();
        k.label = label;
        k.usage = usage;
        k.weight = 0.9f;
        k.kind = KIND_MOD;
        return k;
    }

    private void addFunctionRow() {
        Key[] keys = new Key[13];
        keys[0] = action("Esc", HidKeys.ESC, 1f, KIND_KEY, false);
        for (int i = 0; i < 12; i++) {
            keys[i + 1] = action("F" + (i + 1), 0x3A + i, 1f,
                    KIND_KEY, false);
        }
        addRow(keys, 0.68f);
    }

    private void addRow(Key[] keys) {
        addRow(keys, 1f);
    }

    private void addRow(Key[] keys, float heightFactor) {
        Row row = new Row();
        row.heightFactor = heightFactor;
        for (Key key : keys) {
            row.keys.add(key);
            row.totalWeight += key.weight;
        }
        rows.add(row);
    }

    public void setCaptureMode(boolean capture, CaptureListener listener) {
        captureMode = capture;
        captureListener = listener;
    }

    public void setScale(float scale) {
        this.scale = Math.max(0.4f, Math.min(1.3f, scale));
        layoutKeys(getWidth(), getHeight());
        invalidate();
    }

    public void setFixedAspect(boolean fixedAspect) {
        this.fixedAspect = fixedAspect;
        layoutKeys(getWidth(), getHeight());
        invalidate();
    }

    public void setPanelAlignment(int horizontal, int vertical) {
        horizontalAlign = horizontal;
        verticalAlign = vertical;
        layoutKeys(getWidth(), getHeight());
        invalidate();
    }

    private boolean isSymbolLayer() {
        return symbolLayer;
    }

    private boolean isShiftActive() {
        return shiftActive;
    }

    private boolean isCtrlActive() {
        return ctrlActive;
    }

    private boolean isAltActive() {
        return altActive;
    }

    private boolean isWinActive() {
        return winActive;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layoutKeys(w, h);
    }

    private void layoutKeys(int width, int height) {
        if (rows.isEmpty() || width <= 0 || height <= 0) {
            return;
        }
        int padding = Ui.dp(getContext(), 6);
        float gap = Ui.dpf(getContext(), 4);

        float panelW;
        float panelH;
        float panelLeft;
        float panelTop;
        if (fixedAspect) {
            float maxW = width;
            float maxH = height;
            if (maxW <= 1 || maxH <= 1) {
                return;
            }
            float fitW = maxW;
            float fitH = fitW / KEYBOARD_ASPECT;
            if (fitH > maxH) {
                fitH = maxH;
                fitW = fitH * KEYBOARD_ASPECT;
            }
            panelW = fitW * BASE_FIT * scale;
            panelH = panelW / KEYBOARD_ASPECT;
            if (panelW > maxW || panelH > maxH) {
                float factor = Math.min(maxW / panelW, maxH / panelH);
                panelW *= factor;
                panelH *= factor;
            }
            if (horizontalAlign == ALIGN_START) {
                panelLeft = 0;
            } else if (horizontalAlign == ALIGN_END) {
                panelLeft = width - panelW;
            } else {
                panelLeft = (width - panelW) / 2f;
            }
            if (verticalAlign == ALIGN_START) {
                panelTop = 0;
            } else if (verticalAlign == ALIGN_END) {
                panelTop = height - panelH;
            } else {
                panelTop = (height - panelH) / 2f;
            }
        } else {
            panelW = width;
            panelH = height;
            panelLeft = 0;
            panelTop = 0;
        }
        panel.set(panelLeft, panelTop, panelLeft + panelW, panelTop + panelH);

        float contentHeight = panelH - padding * 2f;
        float gapTotal = gap * Math.max(0, rows.size() - 1);
        float sumFactors = 0f;
        for (Row row : rows) {
            sumFactors += row.heightFactor;
        }
        float unit = (contentHeight - gapTotal) / Math.max(0.01f, sumFactors);
        unit = Math.max(1f, Math.min(unit, Ui.dpf(getContext(), 96)));
        float totalHeight = unit * sumFactors + gapTotal;
        float top = panelTop + padding + Math.max(0, (contentHeight - totalHeight) / 2f);
        float widthAvailable = panelW - padding * 2f;
        float y = top;
        for (Row row : rows) {
            int count = row.keys.size();
            float gaps = gap * Math.max(0, count - 1);
            float usable = Math.max(1f, widthAvailable - gaps);
            float x = panelLeft + padding;
            float rowHeight = unit * row.heightFactor;
            for (Key key : row.keys) {
                float keyWidth = usable * (key.weight / row.totalWeight);
                key.bounds.set(x, y, x + keyWidth, y + rowHeight);
                x += keyWidth + gap;
            }
            y += rowHeight + gap;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (panel.width() <= 0 || panel.height() <= 0) {
            layoutKeys(getWidth(), getHeight());
        }
        if (panel.width() <= 0 || panel.height() <= 0) {
            return;
        }
        float radius = Math.min(Ui.dpf(getContext(), 18),
                Math.min(panel.width(), panel.height()) / 2f);
        backgroundPaint.setShader(new LinearGradient(0, panel.top, 0, panel.bottom,
                0xFF121C31, 0xFF0B1322, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(panel, radius, radius, backgroundPaint);
        backgroundPaint.setShader(null);
        borderPaint.setColor(0xFF273655);
        canvas.drawRoundRect(panel, radius, radius, borderPaint);

        for (Row row : rows) {
            for (Key key : row.keys) {
                drawKey(canvas, key);
            }
        }
    }

    private boolean active(Key key) {
        switch (key.kind) {
            case KIND_SHIFT:
                return key.down || shiftActive;
            case KIND_CAPS:
                return key.down || capsLocked;
            case KIND_LAYER:
                return symbolLayer;
            case KIND_MOD:
                if (key.usage == HidKeys.MOD_LEFT_CTRL) return key.down || ctrlActive;
                if (key.usage == HidKeys.MOD_LEFT_ALT) return key.down || altActive;
                if (key.usage == HidKeys.MOD_LEFT_GUI) return key.down || winActive;
                return key.down;
            default:
                return key.down;
        }
    }

    private boolean locked(Key key) {
        switch (key.kind) {
            case KIND_SHIFT:
                return shiftLocked;
            case KIND_MOD:
                if (key.usage == HidKeys.MOD_LEFT_CTRL) return ctrlLocked;
                if (key.usage == HidKeys.MOD_LEFT_ALT) return altLocked;
                if (key.usage == HidKeys.MOD_LEFT_GUI) return winLocked;
                return false;
            default:
                return false;
        }
    }

    private void drawKey(Canvas canvas, Key key) {
        boolean isActive = active(key);
        boolean isLocked = locked(key);
        int fill;
        int border;
        int labelColor;
        if (isLocked) {
            fill = 0xFF2E6F68;
            border = Ui.TEAL;
            labelColor = 0xFFE8FFFB;
        } else if (isActive) {
            fill = Ui.PRIMARY;
            border = 0xFF9DB0FF;
            labelColor = 0xFF081020;
        } else {
            boolean function = key.kind != KIND_KEY || key.usage == HidKeys.BACKSPACE
                    || key.usage == HidKeys.ENTER || key.usage == HidKeys.TAB
                    || key.usage == HidKeys.SPACE || key.usage == HidKeys.LEFT
                    || key.usage == HidKeys.RIGHT || key.usage == HidKeys.UP
                    || key.usage == HidKeys.DOWN
                    || (key.usage >= 0x3A && key.usage <= 0x45);
            fill = function ? 0xFF17233A : 0xFF1E2B46;
            border = 0xFF2C3C5D;
            labelColor = function ? 0xFFB7C6E2 : Ui.TEXT;
        }
        keyPaint.setColor(fill);
        float radius = Ui.dpf(getContext(), 7);
        canvas.drawRoundRect(key.bounds, radius, radius, keyPaint);
        borderPaint.setColor(border);
        canvas.drawRoundRect(key.bounds, radius, radius, borderPaint);

        String label = key.label;
        if (!symbolLayer && key.kind == KIND_KEY && key.usage >= 0x04 && key.usage <= 0x1D) {
            label = (shiftActive || capsLocked) ? label.toUpperCase() : label.toLowerCase();
        }
        if (!symbolLayer && key.kind == KIND_KEY && key.usage >= 0x1E
                && key.usage <= 0x27) {
            char base = (char) ('1' + (key.usage - 0x1E));
            if (key.usage == 0x27) {
                base = '0';
            }
            if (shiftActive) {
                label = new String(new char[]{shiftedDigit(base)});
            }
        }
        float maxTextWidth = key.bounds.width() - Ui.dpf(getContext(), 6);
        float textSize = Ui.dpf(getContext(), 14.5f);
        if (key.kind != KIND_KEY) {
            textSize = Ui.dpf(getContext(), 10.8f);
        }
        if (key.label.length() > 2) {
            textSize = Math.min(textSize, Ui.dpf(getContext(), 10.2f));
        }
        textPaint.setTextSize(textSize);
        textPaint.setColor(labelColor);
        float measured = textPaint.measureText(label);
        if (measured > maxTextWidth && measured > 0) {
            textPaint.setTextSize(textSize * (maxTextWidth / measured));
        }
        float baseline = key.bounds.centerY()
                - (textPaint.ascent() + textPaint.descent()) / 2f;
        canvas.drawText(label, key.bounds.centerX(), baseline, textPaint);

        if (isLocked) {
            keyPaint.setColor(Ui.TEAL);
            canvas.drawCircle(key.bounds.right - Ui.dpf(getContext(), 7),
                    key.bounds.top + Ui.dpf(getContext(), 7),
                    Ui.dpf(getContext(), 2.2f), keyPaint);
        }
    }

    private char shiftedDigit(char c) {
        switch (c) {
            case '1': return '!';
            case '2': return '@';
            case '3': return '#';
            case '4': return '$';
            case '5': return '%';
            case '6': return '^';
            case '7': return '&';
            case '8': return '*';
            case '9': return '(';
            case '0': return ')';
            default: return c;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int index = event.getActionIndex();
                int id = event.getPointerId(index);
                Key key = findKey(event.getX(index), event.getY(index));
                if (key != null) {
                    activePointers.put(id, key);
                    pressKey(key);
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                for (int i = 0; i < event.getPointerCount(); i++) {
                    int id = event.getPointerId(i);
                    Key old = activePointers.get(id);
                    Key current = findKey(event.getX(i), event.getY(i));
                    if (old != current) {
                        if (old != null) {
                            releaseKey(old);
                            activePointers.remove(id);
                        }
                        if (current != null) {
                            activePointers.put(id, current);
                            pressKey(current);
                        }
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int index = event.getActionIndex();
                int id = event.getPointerId(index);
                Key key = activePointers.get(id);
                if (key != null) {
                    releaseKey(key);
                    activePointers.remove(id);
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                releaseAllPointers();
                return true;
            }
            default:
                return true;
        }
    }

    private Key findKey(float x, float y) {
        for (Row row : rows) {
            for (Key key : row.keys) {
                if (key.bounds.contains(x, y)) {
                    return key;
                }
            }
        }
        return null;
    }

    private void pressKey(Key key) {
        if (key.down) {
            return;
        }
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        if (captureMode) {
            if (key.kind == KIND_LAYER) {
                switchLayer();
            } else {
                captureKey(key);
            }
            return;
        }
        switch (key.kind) {
            case KIND_SHIFT:
                toggleShift();
                key.down = true;
                return;
            case KIND_CAPS:
                capsLocked = !capsLocked;
                input.tap(HidKeys.CAPS_LOCK);
                key.down = true;
                invalidate();
                return;
            case KIND_LAYER:
                switchLayer();
                return;
            case KIND_LANG:
                input.chord(HidKeys.MOD_LEFT_CTRL, HidKeys.SPACE);
                key.down = true;
                invalidate();
                return;
            case KIND_MOD:
                toggleModifier(key.usage);
                key.down = true;
                return;
            default:
                key.down = true;
                if (key.needsShift && !shiftActive) {
                    input.keyDown(HidKeys.MOD_LEFT_SHIFT);
                    key.tempShift = true;
                }
                input.keyDown(key.usage);
                if (key.repeat) {
                    startRepeat(key);
                }
                invalidate();
        }
    }

    private void switchLayer() {
        releaseAllPointers();
        symbolLayer = !symbolLayer;
        buildRows();
        layoutKeys(getWidth(), getHeight());
        requestLayout();
        invalidate();
    }

    private void captureKey(Key key) {
        int usage;
        boolean needsShift = false;
        switch (key.kind) {
            case KIND_SHIFT:
                usage = HidKeys.MOD_LEFT_SHIFT;
                break;
            case KIND_CAPS:
                usage = HidKeys.CAPS_LOCK;
                break;
            case KIND_MOD:
                usage = key.usage;
                break;
            case KIND_KEY:
                usage = key.usage;
                needsShift = key.needsShift;
                break;
            case KIND_LANG:
            default:
                return;
        }
        if (usage <= 0) {
            return;
        }
        key.down = true;
        invalidate();
        if (captureListener != null) {
            captureListener.onKeyCaptured(usage, needsShift);
        }
        final Key pressed = key;
        handler.postDelayed(() -> {
            pressed.down = false;
            invalidate();
        }, 120);
    }

    private void releaseKey(Key key) {
        if (!key.down) {
            return;
        }
        key.down = false;
        if (captureMode) {
            invalidate();
            return;
        }
        switch (key.kind) {
            case KIND_KEY:
                if (key.usage > 0) {
                    input.keyUp(key.usage);
                }
                if (key.tempShift) {
                    key.tempShift = false;
                    input.keyUp(HidKeys.MOD_LEFT_SHIFT);
                }
                if (key.repeat) {
                    stopRepeat();
                }
                releaseOneShotModifiers();
                invalidate();
                break;
            case KIND_SHIFT:
            case KIND_MOD:
                invalidate();
                break;
            default:
                invalidate();
                break;
        }
    }

    private void releaseAllPointers() {
        for (int i = 0; i < activePointers.size(); i++) {
            Key key = activePointers.valueAt(i);
            if (key != null) {
                releaseKey(key);
            }
        }
        activePointers.clear();
    }

    private void toggleShift() {
        if (!shiftActive) {
            shiftActive = true;
            shiftLocked = false;
            input.keyDown(HidKeys.MOD_LEFT_SHIFT);
        } else if (!shiftLocked) {
            shiftLocked = true;
        } else {
            shiftActive = false;
            shiftLocked = false;
            input.keyUp(HidKeys.MOD_LEFT_SHIFT);
        }
        invalidate();
    }

    private void toggleModifier(int usage) {
        boolean active;
        boolean locked;
        if (usage == HidKeys.MOD_LEFT_CTRL) {
            active = ctrlActive;
            locked = ctrlLocked;
        } else if (usage == HidKeys.MOD_LEFT_ALT) {
            active = altActive;
            locked = altLocked;
        } else {
            active = winActive;
            locked = winLocked;
        }
        if (!active) {
            input.keyDown(usage);
            setModifier(usage, true, false);
        } else if (!locked) {
            setModifier(usage, true, true);
        } else {
            input.keyUp(usage);
            setModifier(usage, false, false);
        }
        invalidate();
    }

    private void setModifier(int usage, boolean active, boolean locked) {
        if (usage == HidKeys.MOD_LEFT_CTRL) {
            ctrlActive = active;
            ctrlLocked = locked;
        } else if (usage == HidKeys.MOD_LEFT_ALT) {
            altActive = active;
            altLocked = locked;
        } else {
            winActive = active;
            winLocked = locked;
        }
    }

    private void releaseOneShotModifiers() {
        if (shiftActive && !shiftLocked) {
            shiftActive = false;
            input.keyUp(HidKeys.MOD_LEFT_SHIFT);
        }
        if (ctrlActive && !ctrlLocked) {
            ctrlActive = false;
            input.keyUp(HidKeys.MOD_LEFT_CTRL);
        }
        if (altActive && !altLocked) {
            altActive = false;
            input.keyUp(HidKeys.MOD_LEFT_ALT);
        }
        if (winActive && !winLocked) {
            winActive = false;
            input.keyUp(HidKeys.MOD_LEFT_GUI);
        }
    }

    private void startRepeat(Key key) {
        stopRepeat();
        repeatKey = key;
        repeatRunnable = new Runnable() {
            @Override
            public void run() {
                if (repeatKey == null || !repeatKey.down) {
                    return;
                }
                input.tap(repeatKey.usage);
                handler.postDelayed(this, 55);
            }
        };
        handler.postDelayed(repeatRunnable, 380);
    }

    private void stopRepeat() {
        if (repeatRunnable != null) {
            handler.removeCallbacks(repeatRunnable);
            repeatRunnable = null;
        }
        repeatKey = null;
    }

    @Override
    protected void onDetachedFromWindow() {
        stopRepeat();
        releaseAllPointers();
        if (input != null) {
            input.releaseAll();
        }
        super.onDetachedFromWindow();
    }
}
