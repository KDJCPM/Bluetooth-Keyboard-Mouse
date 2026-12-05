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

import com.kdjcp.btinput.core.HidKeys;
import com.kdjcp.btinput.ui.HidKeyboardView;
import com.kdjcp.btinput.ui.Ui;

import java.util.ArrayList;
import java.util.List;

/**
 * Full-screen key capture page used by the floating-control editor.
 *
 * <p>Single mode returns immediately after one key. Combo mode reserves the
 * top 15% of the screen for removable key chips and lets the keyboard fill the
 * rest; the user confirms with the top-right "完成" button.</p>
 */
public final class KeyCaptureActivity extends Activity {

    public static final String EXTRA_MODE = "mode";
    public static final String EXTRA_COMBO = "combo";
    public static final String MODE_SINGLE = "single";
    public static final String MODE_COMBO = "combo";
    public static final String RESULT_COMBO = "combo";

    private boolean comboMode;
    private boolean finished;
    private final List<Integer> combo = new ArrayList<>();
    private LinearLayout chipsContainer;
    private TextView doneButton;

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

        HidKeyboardView keyboard = new HidKeyboardView(this, null);
        keyboard.setCaptureMode(true, this::onKeyCaptured);
        LinearLayout.LayoutParams keyboardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        keyboardLp.leftMargin = Ui.dp(this, 8);
        keyboardLp.rightMargin = Ui.dp(this, 8);
        keyboardLp.topMargin = Ui.dp(this, 6);
        keyboardLp.bottomMargin = Ui.dp(this, 8);
        root.addView(keyboard, keyboardLp);

        setContentView(root);
        applyInsets(root);
        if (comboMode) {
            renderChips();
        }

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

        TextView left;
        if (comboMode) {
            left = closeButton();
            bar.addView(left, new LinearLayout.LayoutParams(
                    Ui.dp(this, 48), ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            View spacer = new View(this);
            bar.addView(spacer, new LinearLayout.LayoutParams(
                    Ui.dp(this, 48), 1));
        }

        TextView title = Ui.text(this,
                comboMode ? "组合键" : "选择单键", 16, Ui.TEXT, true);
        title.setGravity(Gravity.CENTER);
        bar.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1));

        if (comboMode) {
            doneButton = Ui.text(this, "完成", 13, Ui.PRIMARY, true);
            doneButton.setGravity(Gravity.CENTER);
            doneButton.setContentDescription("完成组合键选择");
            doneButton.setBackground(Ui.ripple(Ui.rounded(0x1F6E8BFF, 10, this),
                    0x33FFFFFF));
            doneButton.setOnClickListener(v -> finishCombo());
            bar.addView(doneButton, new LinearLayout.LayoutParams(
                    Ui.dp(this, 60), Ui.dp(this, 38)));
        } else {
            TextView close = closeButton();
            bar.addView(close, new LinearLayout.LayoutParams(
                    Ui.dp(this, 48), ViewGroup.LayoutParams.MATCH_PARENT));
        }
        return bar;
    }

    private TextView closeButton() {
        TextView close = Ui.text(this, "×", 24, Ui.TEXT_DIM, false);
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
        header.addView(Ui.text(this, "点键盘添加 · 点 × 删除", 9.5f, Ui.MUTED, false));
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
            finishWithCombo(result);
            return;
        }
        if (needsShift && !combo.contains(HidKeys.MOD_LEFT_SHIFT)) {
            if (combo.size() >= 6) {
                Ui.toast(this, "最多绑定 6 个键");
                return;
            }
            combo.add(HidKeys.MOD_LEFT_SHIFT);
        }
        if (combo.contains(usage)) {
            Ui.toast(this, "该键已在组合中");
            renderChips();
            return;
        }
        if (combo.size() >= 6) {
            Ui.toast(this, "最多绑定 6 个键");
            return;
        }
        combo.add(usage);
        renderChips();
    }

    private void renderChips() {
        if (chipsContainer == null) {
            return;
        }
        chipsContainer.removeAllViews();
        if (combo.isEmpty()) {
            TextView placeholder = Ui.text(this, "尚未选择按键",
                    11, Ui.MUTED, false);
            chipsContainer.addView(placeholder);
            return;
        }
        for (int i = 0; i < combo.size(); i++) {
            if (i > 0) {
                TextView plus = Ui.text(this, "+", 12, Ui.MUTED, false);
                plus.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams plusLp = new LinearLayout.LayoutParams(
                        Ui.dp(this, 18), Ui.dp(this, 34));
                chipsContainer.addView(plus, plusLp);
            }
            final int index = i;
            chipsContainer.addView(buildChip(combo.get(i), index));
        }
    }

    private View buildChip(int usage, int index) {
        FrameLayout chip = new FrameLayout(this);
        chip.setBackground(Ui.roundedStroke(this, Ui.SURFACE_2,
                Ui.BORDER, 1, 8));

        String label = "|" + HidKeys.labelForUsage(usage) + "|";
        TextView text = Ui.text(this, label, 10.5f, Ui.TEXT, true);
        text.setGravity(Gravity.CENTER);
        text.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 10), 0);
        chip.addView(text, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        TextView remove = Ui.text(this, "×", 10, Ui.MUTED, true);
        remove.setGravity(Gravity.TOP | Gravity.END);
        remove.setContentDescription("删除组合键中的" + label);
        remove.setPadding(0, Ui.dp(this, 2), Ui.dp(this, 4), 0);
        remove.setOnClickListener(v -> {
            if (index >= 0 && index < combo.size()) {
                combo.remove(index);
                renderChips();
            }
        });
        FrameLayout.LayoutParams removeLp = new FrameLayout.LayoutParams(
                Ui.dp(this, 18), Ui.dp(this, 18),
                Gravity.TOP | Gravity.END);
        chip.addView(remove, removeLp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                Ui.dp(this, 64), Ui.dp(this, 34));
        chip.setLayoutParams(lp);
        return chip;
    }

    private void finishCombo() {
        if (combo.isEmpty()) {
            Ui.toast(this, "请至少选择一个键");
            return;
        }
        finishWithCombo(combo);
    }

    private void finishWithCombo(List<Integer> result) {
        if (finished) {
            return;
        }
        finished = true;
        int[] values = new int[result.size()];
        for (int i = 0; i < result.size(); i++) {
            values[i] = result.get(i);
        }
        Intent data = new Intent();
        data.putExtra(RESULT_COMBO, values);
        setResult(RESULT_OK, data);
        finish();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putIntArray(EXTRA_COMBO, toArray(combo));
    }

    private static int[] toArray(List<Integer> values) {
        int[] array = new int[values.size()];
        for (int i = 0; i < values.size(); i++) {
            array[i] = values.get(i);
        }
        return array;
    }

    @Override
    public void onBackPressed() {
        finish();
    }
}
