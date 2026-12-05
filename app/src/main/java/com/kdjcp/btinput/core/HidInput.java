package com.kdjcp.btinput.core;

import android.os.Handler;
import android.os.Looper;

/** Builds HID reports and pushes them through {@link HidManager}. */
public final class HidInput {

    private static final int KEYBOARD_REPORT_ID = 1;
    private static final int MOUSE_REPORT_ID = 2;

    private final HidManager manager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final int[] keys = new int[6];
    private int modifiers;
    private int mouseButtons;
    private float moveAccX;
    private float moveAccY;
    private float wheelAcc;

    public HidInput(HidManager manager) {
        this.manager = manager;
    }

    public HidManager getManager() {
        return manager;
    }

    public synchronized void keyDown(int usage) {
        if (usage <= 0) {
            return;
        }
        if (HidKeys.isModifier(usage)) {
            modifiers |= HidKeys.modifierBit(usage);
            sendKeyboard();
            return;
        }
        for (int key : keys) {
            if (key == usage) {
                return;
            }
        }
        for (int i = 0; i < keys.length; i++) {
            if (keys[i] == 0) {
                keys[i] = usage;
                sendKeyboard();
                return;
            }
        }
    }

    public synchronized void keyUp(int usage) {
        if (usage <= 0) {
            return;
        }
        if (HidKeys.isModifier(usage)) {
            modifiers &= ~HidKeys.modifierBit(usage);
            sendKeyboard();
            return;
        }
        for (int i = 0; i < keys.length; i++) {
            if (keys[i] == usage) {
                keys[i] = 0;
                sendKeyboard();
                return;
            }
        }
    }

    public synchronized void tap(int usage) {
        keyDown(usage);
        keyUp(usage);
    }

    /**
     * Press modifiers first, then the other keys, and release in reverse
     * order. This makes an arbitrary key order in the combo editor behave
     * like a normal chord (Ctrl + C, Shift + 1, ...).
     */
    public synchronized void combo(int[] usages) {
        pressChord(usages);
        releaseChord(usages);
    }

    /**
     * Sends a keyboard chord (if any) and a mouse action together.  The
     * keyboard keys stay down while the mouse report is emitted.
     */
    public synchronized void comboWithMouse(int[] usages, int mouseMask,
                                            int scrollTicks) {
        pressChord(usages);
        try {
            if (mouseMask != 0) {
                mouseButton(mouseMask, true);
                mouseButton(mouseMask, false);
            }
            if (scrollTicks != 0) {
                scroll(scrollTicks);
            }
        } finally {
            releaseChord(usages);
        }
    }

    public synchronized void chordDown(int[] usages) {
        pressChord(usages);
    }

    public synchronized void chordUp(int[] usages) {
        releaseChord(usages);
    }

    private void pressChord(int[] usages) {
        if (usages == null || usages.length == 0) {
            return;
        }
        for (int usage : usages) {
            if (HidKeys.isModifier(usage)) {
                keyDown(usage);
            }
        }
        for (int usage : usages) {
            if (usage > 0 && !HidKeys.isModifier(usage)) {
                keyDown(usage);
            }
        }
    }

    private void releaseChord(int[] usages) {
        if (usages == null || usages.length == 0) {
            return;
        }
        for (int i = usages.length - 1; i >= 0; i--) {
            if (usages[i] > 0 && !HidKeys.isModifier(usages[i])) {
                keyUp(usages[i]);
            }
        }
        for (int i = usages.length - 1; i >= 0; i--) {
            if (HidKeys.isModifier(usages[i])) {
                keyUp(usages[i]);
            }
        }
    }

    public synchronized boolean isModifierDown(int usage) {
        return HidKeys.isModifier(usage)
                && (modifiers & HidKeys.modifierBit(usage)) != 0;
    }

    public synchronized void chord(int modifierUsage, int usage) {
        boolean alreadyDown = isModifierDown(modifierUsage);
        if (!alreadyDown) {
            keyDown(modifierUsage);
        }
        tap(usage);
        if (!alreadyDown) {
            keyUp(modifierUsage);
        }
    }

    public synchronized void releaseAll() {
        modifiers = 0;
        for (int i = 0; i < keys.length; i++) {
            keys[i] = 0;
        }
        mouseButtons = 0;
        sendKeyboard();
        sendMouse(0, 0, 0);
    }

    private void sendKeyboard() {
        byte[] report = new byte[8];
        report[0] = (byte) (modifiers & 0xFF);
        report[1] = 0;
        for (int i = 0; i < keys.length; i++) {
            report[2 + i] = (byte) (keys[i] & 0xFF);
        }
        manager.sendReport(KEYBOARD_REPORT_ID, report);
    }

    public synchronized void mouseMove(float dx, float dy) {
        moveAccX += dx;
        moveAccY += dy;
        int steps = 0;
        while (Math.abs(moveAccX) >= 1f || Math.abs(moveAccY) >= 1f) {
            int ix = clamp127((int) moveAccX);
            int iy = clamp127((int) moveAccY);
            moveAccX -= ix;
            moveAccY -= iy;
            if (!sendMouse(ix, iy, 0)) {
                break;
            }
            if (++steps >= 16) {
                break;
            }
        }
    }

    public synchronized void scroll(float ticks) {
        wheelAcc += ticks;
        while (Math.abs(wheelAcc) >= 1f) {
            int amount = clamp127((int) wheelAcc);
            wheelAcc -= amount;
            if (!sendMouse(0, 0, amount)) {
                break;
            }
        }
    }

    public synchronized void mouseButton(int mask, boolean down) {
        if (down) {
            mouseButtons |= mask;
        } else {
            mouseButtons &= ~mask;
        }
        sendMouse(0, 0, 0);
    }

    public void click(int mask) {
        mouseButton(mask, true);
        handler.postDelayed(() -> mouseButton(mask, false), 32);
    }

    private boolean sendMouse(int dx, int dy, int wheel) {
        byte[] report = new byte[]{
                (byte) (mouseButtons & 0x1F),
                (byte) clamp127(dx),
                (byte) clamp127(dy),
                (byte) clamp127(wheel)
        };
        return manager.sendReport(MOUSE_REPORT_ID, report);
    }

    private static int clamp127(int value) {
        if (value > 127) {
            return 127;
        }
        if (value < -127) {
            return -127;
        }
        return value;
    }
}
