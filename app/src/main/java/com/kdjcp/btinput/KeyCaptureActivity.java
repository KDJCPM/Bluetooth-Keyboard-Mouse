package com.kdjcp.btinput;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.kdjcp.btinput.core.FloatingControl;
import com.kdjcp.btinput.core.HidKeys;
import com.kdjcp.btinput.ui.HidKeyboardView;
import com.kdjcp.btinput.ui.Ui;

import java.util.ArrayList;
import java.util.List;

/**
 * Full-screen key capture page used by the floating-control editor.
 *
 * <p>Single mode returns immediately after one keyboard key or one mouse
 * action. Combo mode reserves the top 15% of the screen for removable key
 * chips and puts a mouse panel to the right of the keyboard; the user
 * confirms with the top-right "完成" button.</p>
 */
public final class KeyCaptureActivity extends Activity {

    public static final String EXTRA_MODE = "mode";
    public static final String EXTRA_COMBO = "combo";
    public static final String EXTRA_MOUSE = "mouse";
    public static final String MODE_SINGLE = "single";
    public static final String MODE_COMBO = "combo";
    public static final String RESULT_COMBO = "combo";
    public static final String RESULT_MOUSE = "mouse";

    private boolean comboMode;
    private boolean finished;
    private final List<Integer> combo = new ArrayList<>();
    private int mouseAction = FloatingControl.MOUSE_ACTION_NONE;
    private LinearLayout chipsContainer;
    private final List<TextView> mouseButtons = new ArrayList<>();
    private final List<Integer> mouseActions = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setupWindow();

        comboMode = MODE_COMBO.equals(getIntent().getStringExtra(EXTRA_MODE));
        int[] initial = savedInstanceState != null
                ? savedInstanceState.getIntArray(EXTRA_COMBO)
                : getIntent().getIntArrayExtra(EXTRA_COMBO);
        if (initial != null) {
            for (int usage : initial) {
                if (usage > 0 && !combo.contains(usage) && combo.size() < 6) {
                    combo.add(usage);
                }
            }
        }
        mouseAction = comboMode
                ? (savedInstanceState != null
                ? savedInstanceState.getInt(EXTRA_MOUSE, FloatingControl.MOUSE_ACTION_NONE)
                : getIntent().getIntExtra(EXTRA_MOUSE, FloatingControl.MOUSE_ACTION_NONE))
                : FloatingControl.MOUSE_ACTION_NONE;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.addView(buildTitleBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));

        if (comboMode) {
            root.addView(buildComboCard(), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Math.round(getResources().getDisplayMetrics().heightPixels * 0.15f)));
        }

        LinearLayout content = Ui.row(this);
        HidKeyboardView keyboard = new HidKeyboardView(this, null);
        keyboard.setCaptureMode(true, this::onKeyCaptured);
        LinearLayout.LayoutParams keyboardLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        keyboardLp.leftMargin = Ui.dp(this, 8);
        keyboardLp.rightMargin = Ui.dp(this, 6);
        keyboardLp.topMargin = Ui.dp(this, 6);
        keyboardLp.bottomMargin = Ui.dp(this, 8);
        content.addView(keyboard, keyboardLp);

        View mousePanel = buildMousePanel();
        LinearLayout.LayoutParams mouseLp = new LinearLayout.LayoutParams(
                Ui.dp(this, 92), ViewGroup.LayoutParams.MATCH_PARENT);
        mouseLp.rightMargin = Ui.dp(this, 8);
        mouseLp.topMargin = Ui.dp(this, 6);
        mouseLp.bottomMargin = Ui.dp(this, 8);
        content.addView(mousePanel, mouseLp);
        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);
        applyInsets(root);
        if (comboMode) {
            renderChips();
        }
        updateMouseButtons();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    this::finish);
        }
    }

    private void setupWindow() {
        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false);
        } else {
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    private void applyInsets(View root) {
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(),
                    insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(),
                    insets.getSystemWindowInsetBottom());
            return insets;
        });
        root.requestApplyInsets();
    }

    private View buildTitleBar() {
        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);

        if (comboMode) {
            bar.addView(closeButton(), new LinearLayout.LayoutParams(
                    Ui.dp(this, 60), ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            View spacer = new View(this);
            bar.addView(spacer, new LinearLayout.LayoutParams(
                    Ui.dp(this, 60), 1));
        }

        TextView title = Ui.text(this,
                comboMode ? "组合键" : "选择单键", 16, Ui.TEXT, true);
        title.setGravity(Gravity.CENTER);
        bar.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1));

        if (comboMode) {
            TextView done = Ui.text(this, "完成", 13, Ui.PRIMARY, true);
            done.setGravity(Gravity.CENTER);
            done.setContentDescription("完成组合键选择");
            done.setBackground(Ui.ripple(Ui.rounded(0x1F6E8BFF, 10, this),
                    0x33FFFFFF));
            done.setOnClickListener(v -> finishCombo());
            bar.addView(done, new LinearLayout.LayoutParams(
                    Ui.dp(this, 60), Ui.dp(this, 38)));
        } else {
            bar.addView(closeButton(), new LinearLayout.LayoutParams(
                    Ui.dp(this, 60), ViewGroup.LayoutParams.MATCH_PARENT));
        }
        return bar;
    }

    private TextView closeButton() {
        TextView close = Ui.text(this, "关闭", 13, Ui.TEXT_DIM, true);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("关闭");
        close.setBackground(Ui.ripple(Ui.rounded(0x00000000, 20, this),
                0x33FFFFFF));
        close.setOnClickListener(v -> finish());
        return close;
    }

    private View buildComboCard() {
        LinearLayout card = Ui.column(this);
        card.setBackground(Ui.roundedStroke(this, Ui.SURFACE,
                Ui.BORDER, 1, 14));
        card.setPadding(Ui.dp(this, 12), Ui.dp(this, 8),
                Ui.dp(this, 12), Ui.dp(this, 8));

        LinearLayout header = Ui.row(this);
        header.addView(Ui.text(this, "组合键", 11, Ui.TEAL, true),
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        header.addView(Ui.text(this, "点键盘或鼠标添加 · 点 × 删除",
                9.5f, Ui.MUTED, false));
        card.addView(header);

        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        chipsContainer = Ui.row(this);
        chipsContainer.setGravity(Gravity.CENTER_VERTICAL);
        chipsContainer.setPadding(0, Ui.dp(this, 5), 0, 0);
        scroll.addView(chipsContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        return card;
    }

    private View buildMousePanel() {
        LinearLayout panel = Ui.column(this);
        panel.setBackground(Ui.roundedStroke(this, Ui.SURFACE,
                Ui.BORDER, 1, 12));
        panel.setPadding(Ui.dp(this, 6), Ui.dp(this, 7),
                Ui.dp(this, 6), Ui.dp(this, 7));
        TextView header = Ui.text(this, "鼠标", 10.5f, Ui.TEAL, true);
        header.setGravity(Gravity.CENTER);
        panel.addView(header);

        int[] actions = comboMode
                ? new int[]{FloatingControl.MOUSE_ACTION_LEFT,
                FloatingControl.MOUSE_ACTION_RIGHT,
                FloatingControl.MOUSE_ACTION_MIDDLE}
                : new int[]{FloatingControl.MOUSE_ACTION_LEFT,
                FloatingControl.MOUSE_ACTION_RIGHT,
                FloatingControl.MOUSE_ACTION_MIDDLE,
                FloatingControl.MOUSE_ACTION_SCROLL_UP,
                FloatingControl.MOUSE_ACTION_SCROLL_DOWN};
        for (int action : actions) {
            TextView button = Ui.text(this, HidKeys.mouseActionLabel(action),
                    11, Ui.TEXT, true);
            button.setGravity(Gravity.CENTER);
            button.setContentDescription("绑定" + HidKeys.mouseActionLabel(action));
            button.setBackground(Ui.ripple(Ui.roundedStroke(this, Ui.SURFACE_2,
                    Ui.BORDER, 1, 9), 0x33FFFFFF));
            button.setOnClickListener(v -> onMouseAction(action));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
            lp.topMargin = Ui.dp(this, 6);
            panel.addView(button, lp);
            mouseButtons.add(button);
            mouseActions.add(action);
        }
        return panel;
    }

    private void onMouseAction(int action) {
        if (finished) {
            return;
        }
        if (!comboMode) {
            finishWith(new ArrayList<Integer>(), action);
            return;
        }
        mouseAction = action;
        renderChips();
        updateMouseButtons();
        performHapticFeedback();
    }

    private void updateMouseButtons() {
        for (int i = 0; i < mouseButtons.size(); i++) {
            boolean selected = mouseActions.get(i) == mouseAction;
            TextView button = mouseButtons.get(i);
            button.setTextColor(selected ? 0xFF081020 : Ui.TEXT);
            button.setBackground(selected
                    ? Ui.ripple(Ui.rounded(Ui.PRIMARY, 9, this), 0x44FFFFFF)
                    : Ui.ripple(Ui.roundedStroke(this, Ui.SURFACE_2,
                    Ui.BORDER, 1, 9), 0x33FFFFFF));
        }
    }

    private void onKeyCaptured(int usage, boolean needsShift) {
        if (finished) {
            return;
        }
        if (!comboMode) {
            List<Integer> result = new ArrayList<>();
            if (needsShift) {
                result.add(HidKeys.MOD_LEFT_SHIFT);
            }
            if (!result.contains(usage)) {
                result.add(usage);
            }
            finishWith(result, FloatingControl.MOUSE_ACTION_NONE);
            return;
        }
        if (combo.contains(usage)) {
            Ui.toast(this, "该键已在组合中");
            return;
        }
        int needed = 1;
        if (needsShift && !combo.contains(HidKeys.MOD_LEFT_SHIFT)) {
            needed++;
        }
        if (combo.size() + needed > 6) {
            Ui.toast(this, "最多绑定 6 个键");
            return;
        }
        if (needsShift && !combo.contains(HidKeys.MOD_LEFT_SHIFT)) {
            combo.add(HidKeys.MOD_LEFT_SHIFT);
        }
        combo.add(usage);
        renderChips();
    }

    private void renderChips() {
        if (chipsContainer == null) {
            return;
        }
        chipsContainer.removeAllViews();
        if (combo.isEmpty() && mouseAction == FloatingControl.MOUSE_ACTION_NONE) {
            chipsContainer.addView(Ui.text(this, "尚未选择按键",
                    11, Ui.MUTED, false));
            return;
        }
        for (int i = 0; i < combo.size(); i++) {
            if (i > 0) {
                addPlus();
            }
            final int index = i;
            chipsContainer.addView(buildChip(HidKeys.labelForUsage(combo.get(i)),
                    () -> {
                        if (index >= 0 && index < combo.size()) {
                            combo.remove(index);
                            renderChips();
                        }
                    }));
        }
        if (mouseAction != FloatingControl.MOUSE_ACTION_NONE) {
            if (!combo.isEmpty()) {
                addPlus();
            }
            final int action = mouseAction;
            chipsContainer.addView(buildChip(HidKeys.mouseActionLabel(action),
                    () -> {
                        if (mouseAction == action) {
                            mouseAction = FloatingControl.MOUSE_ACTION_NONE;
                            renderChips();
                            updateMouseButtons();
                        }
                    }));
        }
    }

    private void addPlus() {
        TextView plus = Ui.text(this, "+", 12, Ui.MUTED, false);
        plus.setGravity(Gravity.CENTER);
        chipsContainer.addView(plus, new LinearLayout.LayoutParams(
                Ui.dp(this, 18), Ui.dp(this, 34)));
    }

    private View buildChip(String label, Runnable onRemove) {
        FrameLayout chip = new FrameLayout(this);
        chip.setBackground(Ui.roundedStroke(this, Ui.SURFACE_2,
                Ui.BORDER, 1, 8));

        TextView text = Ui.text(this, label, 10.5f, Ui.TEXT, true);
        text.setGravity(Gravity.CENTER);
        text.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 10), 0);
        chip.addView(text, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        TextView remove = Ui.text(this, "×", 10, Ui.MUTED, true);
        remove.setGravity(Gravity.TOP | Gravity.END);
        remove.setContentDescription("删除" + label);
        remove.setPadding(0, Ui.dp(this, 2), Ui.dp(this, 4), 0);
        remove.setOnClickListener(v -> onRemove.run());
        FrameLayout.LayoutParams removeLp = new FrameLayout.LayoutParams(
                Ui.dp(this, 18), Ui.dp(this, 18),
                Gravity.TOP | Gravity.END);
        chip.addView(remove, removeLp);

        chip.setLayoutParams(new LinearLayout.LayoutParams(
                Ui.dp(this, 64), Ui.dp(this, 34)));
        return chip;
    }

    private void finishCombo() {
        if (combo.isEmpty() && mouseAction == FloatingControl.MOUSE_ACTION_NONE) {
            Ui.toast(this, "请至少选择一个键或鼠标动作");
            return;
        }
        finishWith(combo, mouseAction);
    }

    private void finishWith(List<Integer> keyboardKeys, int mouse) {
        if (finished) {
            return;
        }
        finished = true;
        int[] values = new int[keyboardKeys.size()];
        for (int i = 0; i < keyboardKeys.size(); i++) {
            values[i] = keyboardKeys.get(i);
        }
        Intent data = new Intent();
        data.putExtra(RESULT_COMBO, values);
        data.putExtra(RESULT_MOUSE, mouse);
        setResult(RESULT_OK, data);
        finish();
    }

    private void performHapticFeedback() {
        getWindow().getDecorView().performHapticFeedback(
                android.view.HapticFeedbackConstants.KEYBOARD_TAP);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        int[] values = new int[combo.size()];
        for (int i = 0; i < combo.size(); i++) {
            values[i] = combo.get(i);
        }
        outState.putIntArray(EXTRA_COMBO, values);
        outState.putInt(EXTRA_MOUSE, mouseAction);
    }

    @Override
    public void onBackPressed() {
        finish();
    }
}
