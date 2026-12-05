package com.kdjcp.btinput.ui;

import android.content.Context;
import android.graphics.Color;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.Toast;

import com.kdjcp.btinput.core.HidInput;
import com.kdjcp.btinput.core.HidKeys;

/**
 * Invisible text editor used to summon the phone's system IME in floating
 * mode. Committed ASCII text, Backspace, Enter and arrow keys are translated
 * into HID keyboard reports.
 */
public final class HidImeEditText extends EditText {

    private final HidInput input;
    private boolean warnedNonAscii;

    public HidImeEditText(Context context, HidInput input) {
        super(context);
        this.input = input;
        setAlpha(0.01f);
        setBackgroundColor(Color.TRANSPARENT);
        setTextSize(1);
        setCursorVisible(false);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setSingleLine(false);
        setPadding(0, 0, 0, 0);
        setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        setImeOptions(EditorInfo.IME_ACTION_NONE);
        setShowSoftInputOnFocus(true);
    }

    public void showIme() {
        setFocusable(true);
        setFocusableInTouchMode(true);
        requestFocus();
        InputMethodManager imm = (InputMethodManager) getContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm == null) {
            return;
        }
        postDelayed(() -> {
            boolean shown = imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT);
            if (!shown) {
                imm.toggleSoftInput(InputMethodManager.SHOW_FORCED, 0);
            }
        }, 120);
    }

    @Override
    public boolean onCheckIsTextEditor() {
        return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return true;
    }

    @Override
    public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        outAttrs.imeOptions = EditorInfo.IME_ACTION_NONE;
        InputConnection base = super.onCreateInputConnection(outAttrs);
        if (base == null) {
            return null;
        }
        return new InputConnectionWrapper(base, true) {
            @Override
            public boolean commitText(CharSequence text, int newCursorPosition) {
                sendText(text);
                return true;
            }

            @Override
            public boolean setComposingText(CharSequence text, int newCursorPosition) {
                // Keep the IME composition in its own UI; only committed text
                // is forwarded to the Bluetooth host.
                return true;
            }

            @Override
            public boolean finishComposingText() {
                return true;
            }

            @Override
            public boolean deleteSurroundingText(int beforeLength, int afterLength) {
                for (int i = 0; i < beforeLength; i++) {
                    input.tap(HidKeys.BACKSPACE);
                }
                return true;
            }

            @Override
            public boolean sendKeyEvent(KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    sendKey(event);
                }
                return true;
            }

            @Override
            public boolean performEditorAction(int editorAction) {
                input.tap(HidKeys.ENTER);
                return true;
            }
        };
    }

    private void sendText(CharSequence text) {
        if (text == null) {
            return;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\r') {
                continue;
            }
            if (c == '\n') {
                input.tap(HidKeys.ENTER);
                continue;
            }
            int[] info = HidKeys.charInfo(c);
            if (info == null) {
                if (!warnedNonAscii && c > 0x7F) {
                    warnedNonAscii = true;
                    Toast.makeText(getContext(),
                            "HID 键盘只能发送 ASCII；中文候选请使用主机输入法",
                            Toast.LENGTH_LONG).show();
                }
                continue;
            }
            boolean shift = info[1] == 1;
            if (shift) {
                input.keyDown(HidKeys.MOD_LEFT_SHIFT);
            }
            input.tap(info[0]);
            if (shift) {
                input.keyUp(HidKeys.MOD_LEFT_SHIFT);
            }
        }
    }

    private void sendKey(KeyEvent event) {
        int keyCode = event.getKeyCode();
        switch (keyCode) {
            case KeyEvent.KEYCODE_DEL:
            case KeyEvent.KEYCODE_FORWARD_DEL:
                input.tap(HidKeys.BACKSPACE);
                return;
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                input.tap(HidKeys.ENTER);
                return;
            case KeyEvent.KEYCODE_TAB:
                input.tap(HidKeys.TAB);
                return;
            case KeyEvent.KEYCODE_ESCAPE:
                input.tap(HidKeys.ESC);
                return;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                input.tap(HidKeys.LEFT);
                return;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                input.tap(HidKeys.RIGHT);
                return;
            case KeyEvent.KEYCODE_DPAD_UP:
                input.tap(HidKeys.UP);
                return;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                input.tap(HidKeys.DOWN);
                return;
            case KeyEvent.KEYCODE_SPACE:
                input.tap(HidKeys.SPACE);
                return;
            default:
                int unicode = event.getUnicodeChar();
                if (unicode > 0 && unicode <= 0x7F) {
                    sendText(String.valueOf((char) unicode));
                }
        }
    }
}
