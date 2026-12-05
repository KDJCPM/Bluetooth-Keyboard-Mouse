package com.kdjcp.btinput;

import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import com.kdjcp.btinput.core.FloatingControl;
import com.kdjcp.btinput.core.HidInput;
import com.kdjcp.btinput.core.HidKeys;
import com.kdjcp.btinput.core.HidManager;
import com.kdjcp.btinput.core.Prefs;
import com.kdjcp.btinput.ui.FloatingLayer;
import com.kdjcp.btinput.ui.HidKeyboardView;
import com.kdjcp.btinput.ui.SheetDialog;
import com.kdjcp.btinput.ui.TouchpadView;
import com.kdjcp.btinput.ui.Ui;

import java.util.List;

/**
 * Immersive floating-control mode: the touchpad fills the whole window and
 * every HUD widget is an independent, freely draggable view above it.
 */
public final class FloatingActivity extends android.app.Activity
        implements HidManager.Listener, FloatingLayer.Host {

    private HidManager manager;
    private HidInput input;
    private Prefs prefs;
    private FrameLayout root;
    private TouchpadView touchpad;
    private HidKeyboardView keyboard;
    private FloatingLayer floatingLayer;
    private LinearLayout editBar;
    private TextView statusPill;
    private boolean editing;
    private Dialog openSheet;
    private Switch keyboardSwitch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams attributes = getWindow().getAttributes();
            attributes.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(attributes);
        }
        hideSystemBars();

        prefs = new Prefs(this);
        manager = HidManager.get(this);
        manager.start();
        input = new HidInput(manager);
        buildUi();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    this::handleBack);
        }

        if (!prefs.sawFloatingHint()) {
            prefs.markFloatingHintSeen();
            Ui.toast(this, "长按浮动控件可拖动；双指轻点触摸板为右键");
        }
    }

    private void hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.systemBars());
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);

        touchpad = new TouchpadView(this, input, prefs);
        touchpad.setFullscreen(true);
        root.addView(touchpad, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        keyboard = new HidKeyboardView(this, input);
        FrameLayout.LayoutParams keyboardLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 270));
        keyboardLp.gravity = Gravity.BOTTOM;
        keyboardLp.leftMargin = Ui.dp(this, 6);
        keyboardLp.rightMargin = Ui.dp(this, 6);
        keyboardLp.bottomMargin = Ui.dp(this, 6);
        keyboard.setLayoutParams(keyboardLp);
        keyboard.setVisibility(prefs.floatingKeyboard() ? View.VISIBLE : View.GONE);
        root.addView(keyboard);

        List<FloatingControl> controls = prefs.floatingControls();
        boolean hasSettings = false;
        for (FloatingControl c : controls) {
            if (c.isSettings()) {
                hasSettings = true;
                break;
            }
        }
        if (!hasSettings) {
            controls.add(0, FloatingControl.defaults().get(0));
        }
        floatingLayer = new FloatingLayer(this, controls, this);
        root.addView(floatingLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        statusPill = Ui.text(this, "", 11, Ui.TEXT_DIM, true);
        statusPill.setGravity(Gravity.CENTER);
        statusPill.setPadding(Ui.dp(this, 12), Ui.dp(this, 7),
                Ui.dp(this, 12), Ui.dp(this, 7));
        statusPill.setBackground(Ui.rounded(0xB3101827, 20, this));
        statusPill.setOnClickListener(v -> showSettings());
        statusPill.setVisibility(prefs.floatingKeyboard() ? View.GONE : View.VISIBLE);
        FrameLayout.LayoutParams statusLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        statusLp.bottomMargin = Ui.dp(this, 20);
        root.addView(statusPill, statusLp);

        editBar = buildEditBar();
        FrameLayout.LayoutParams editLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        editLp.gravity = Gravity.TOP;
        editLp.leftMargin = Ui.dp(this, 10);
        editLp.rightMargin = Ui.dp(this, 10);
        editLp.topMargin = Ui.dp(this, 10);
        editBar.setVisibility(View.GONE);
        root.addView(editBar, editLp);

        setContentView(root);
        hideSystemBars();
        root.addOnLayoutChangeListener((v, left, top, right, bottom,
                                        oldLeft, oldTop, oldRight, oldBottom) -> {
            int height = bottom - top;
            if (height <= 0) {
                return;
            }
            int desired = Math.min(Ui.dp(this, 300),
                    Math.max(Ui.dp(this, 190), Math.round(height * 0.47f)));
            ViewGroup.LayoutParams lp = keyboard.getLayoutParams();
            if (lp.height != desired) {
                lp.height = desired;
                keyboard.setLayoutParams(lp);
            }
        });
        updateStatus();
    }

    private LinearLayout buildEditBar() {
        LinearLayout bar = Ui.row(this);
        GradientDrawable background = Ui.roundedStroke(this,
                0xF2101827, 0xAA43D9C5, 1, 16);
        bar.setBackground(background);
        bar.setPadding(Ui.dp(this, 14), Ui.dp(this, 9),
                Ui.dp(this, 8), Ui.dp(this, 9));
        TextView label = Ui.text(this, "编辑布局", 12, Ui.TEAL, true);
        bar.addView(label, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView add = Ui.smallButton(this, "添加", false);
        add.setOnClickListener(v -> {
            dismissSheet();
            showAddControlDialog();
        });
        bar.addView(add, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams addLp = (LinearLayout.LayoutParams) add.getLayoutParams();
        addLp.rightMargin = Ui.dp(this, 6);
        add.setLayoutParams(addLp);

        TextView reset = Ui.smallButton(this, "重置", false);
        reset.setOnClickListener(v -> confirmReset());
        bar.addView(reset, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams resetLp = (LinearLayout.LayoutParams) reset.getLayoutParams();
        resetLp.rightMargin = Ui.dp(this, 6);
        reset.setLayoutParams(resetLp);

        TextView done = Ui.smallButton(this, "完成", true);
        done.setOnClickListener(v -> setEditing(false));
        bar.addView(done, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return bar;
    }

    private void updateStatus() {
        if (statusPill == null) {
            return;
        }
        HidManager.State state = manager.getState();
        String text;
        int color;
        if (state == HidManager.State.CONNECTED) {
            text = "● 已连接 · " + manager.getConnectedDeviceName();
            color = Ui.SUCCESS;
        } else if (state == HidManager.State.READY) {
            text = "● 等待主机连接";
            color = Ui.TEAL;
        } else if (state == HidManager.State.CONNECTING) {
            text = "● 正在连接";
            color = Ui.PRIMARY;
        } else {
            text = "● 未连接 · 点此设置";
            color = Ui.MUTED;
        }
        statusPill.setText(text);
        statusPill.setTextColor(color);
    }

    private void toggleKeyboard() {
        boolean show = keyboard.getVisibility() != View.VISIBLE;
        keyboard.setVisibility(show ? View.VISIBLE : View.GONE);
        prefs.setFloatingKeyboard(show);
        if (keyboardSwitch != null) {
            keyboardSwitch.setChecked(show);
        }
        if (show) {
            keyboard.bringToFront();
            floatingLayer.bringToFront();
            editBar.bringToFront();
        }
        updateStatusVisibility();
    }

    private void setKeyboardVisible(boolean visible) {
        keyboard.setVisibility(visible ? View.VISIBLE : View.GONE);
        prefs.setFloatingKeyboard(visible);
        if (keyboardSwitch != null) {
            keyboardSwitch.setChecked(visible);
        }
        updateStatusVisibility();
    }

    private void updateStatusVisibility() {
        boolean keyboardVisible = keyboard != null && keyboard.getVisibility() == View.VISIBLE;
        statusPill.setVisibility(editing || keyboardVisible ? View.GONE : View.VISIBLE);
    }

    private void setEditing(boolean value) {
        editing = value;
        floatingLayer.setEditing(value);
        editBar.setVisibility(value ? View.VISIBLE : View.GONE);
        updateStatusVisibility();
        if (value) {
            editBar.bringToFront();
            Ui.toast(this, "拖动控件调整位置，点“完成”退出");
        } else {
            prefs.saveFloatingControls(floatingLayer.getControls());
        }
    }

    @Override
    public void onFloatingAction(FloatingControl control) {
        if (control == null) {
            return;
        }
        switch (control.type) {
            case FloatingControl.TYPE_SETTINGS:
                showSettings();
                break;
            case FloatingControl.TYPE_KEYBOARD:
                toggleKeyboard();
                break;
            case FloatingControl.TYPE_LEFT:
                input.click(HidKeys.MOUSE_LEFT);
                break;
            case FloatingControl.TYPE_RIGHT:
                input.click(HidKeys.MOUSE_RIGHT);
                break;
            case FloatingControl.TYPE_MIDDLE:
                input.click(HidKeys.MOUSE_MIDDLE);
                break;
            case FloatingControl.TYPE_SCROLL_UP:
                input.scroll(3);
                break;
            case FloatingControl.TYPE_SCROLL_DOWN:
                input.scroll(-3);
                break;
            case FloatingControl.TYPE_KEY:
                if (control.usage > 0) {
                    input.tap(control.usage);
                }
                break;
            default:
                break;
        }
    }

    @Override
    public void onFloatingTapWhileEditing(FloatingControl control) {
        if (control.isSettings()) {
            showSettings();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("删除控件")
                .setMessage("从悬浮布局中移除“" + control.label + "”？")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (dialog, which) -> {
                    floatingLayer.removeControl(control);
                    prefs.saveFloatingControls(floatingLayer.getControls());
                })
                .show();
    }

    @Override
    public void onFloatingEditRequested(FloatingControl control) {
        if (!editing) {
            setEditing(true);
        }
    }

    @Override
    public void onFloatingMoved(FloatingControl control) {
        prefs.saveFloatingControls(floatingLayer.getControls());
    }

    private void showSettings() {
        dismissSheet();
        LinearLayout body = Ui.column(this);

        LinearLayout stateCard = Ui.column(this);
        stateCard.setBackground(Ui.roundedStroke(this, Ui.SURFACE_2,
                Ui.BORDER, 1, 12));
        stateCard.setPadding(Ui.dp(this, 12), Ui.dp(this, 10),
                Ui.dp(this, 12), Ui.dp(this, 10));
        HidManager.State state = manager.getState();
        stateCard.addView(Ui.text(this,
                state == HidManager.State.CONNECTED
                        ? "已连接 · " + manager.getConnectedDeviceName()
                        : state == HidManager.State.READY
                        ? "HID 已注册，等待主机连接" : "未连接",
                12, state == HidManager.State.CONNECTED ? Ui.SUCCESS : Ui.TEXT_DIM, true));
        body.addView(stateCard);
        body.addView(Ui.spacer(this, 12));

        keyboardSwitch = Ui.switchView(this, keyboard.getVisibility() == View.VISIBLE);
        LinearLayout keyboardRow = Ui.switchRow(this, "显示屏幕键盘",
                "键盘会浮在触摸板上方，浮动控件仍在最上层", keyboardSwitch.isChecked());
        Switch kb = Ui.switchInRow(keyboardRow);
        if (kb != null) {
            kb.setChecked(keyboardSwitch.isChecked());
            kb.setOnCheckedChangeListener((buttonView, isChecked) -> {
                keyboardSwitch = (Switch) buttonView;
                setKeyboardVisible(isChecked);
            });
        }
        body.addView(keyboardRow);

        LinearLayout editRow = Ui.switchRow(this, "编辑浮动控件",
                "也可以长按任意控件直接拖动", editing);
        Switch editSwitch = Ui.switchInRow(editRow);
        if (editSwitch != null) {
            editSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
                setEditing(isChecked);
                if (isChecked) {
                    buttonView.postDelayed(this::dismissSheet, 140);
                }
            });
        }
        body.addView(editRow);

        body.addView(Ui.divider(this));

        LinearLayout buttons = Ui.row(this);
        TextView add = Ui.button(this, "添加控件", false);
        add.setOnClickListener(v -> {
            dismissSheet();
            showAddControlDialog();
        });
        buttons.addView(add, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView reset = Ui.button(this, "重置布局", false);
        reset.setOnClickListener(v -> confirmReset());
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        resetLp.leftMargin = Ui.dp(this, 8);
        buttons.addView(reset, resetLp);
        body.addView(buttons);

        body.addView(Ui.spacer(this, 16));
        LinearLayout sensitivity = Ui.seekRow(this, "触摸板灵敏度", 40, 250,
                Math.round(prefs.sensitivity() * 100), "%");
        SeekBar bar = Ui.seekBarInRow(sensitivity);
        TextView value = Ui.seekValueInRow(sensitivity);
        if (bar != null) {
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    int percent = Ui.seekMinInRow(sensitivity) + progress;
                    if (value != null) {
                        value.setText(percent + Ui.seekSuffixInRow(sensitivity));
                    }
                    if (fromUser) {
                        prefs.setSensitivity(percent / 100f);
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                }
            });
        }
        body.addView(sensitivity);

        body.addView(Ui.spacer(this, 10));
        TextView hint = Ui.text(this,
                "· 拖动控件可任意摆放，位置会随屏幕旋转保持比例。\n"
                        + "· 触摸板铺满全屏，所有浮动控件始终位于它的上层。\n"
                        + "· 双指轻点触摸板 = 鼠标右键；双指滑动 = 滚轮。",
                11.5f, Ui.MUTED, false);
        hint.setLineSpacing(Ui.dpf(this, 3), 1f);
        body.addView(hint);

        body.addView(Ui.spacer(this, 18));
        LinearLayout footer = Ui.row(this);
        TextView normal = Ui.button(this, "返回普通模式", false);
        normal.setOnClickListener(v -> {
            dismissSheet();
            finish();
        });
        footer.addView(normal, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView close = Ui.button(this, "关闭", true);
        close.setOnClickListener(v -> dismissSheet());
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        closeLp.leftMargin = Ui.dp(this, 8);
        footer.addView(close, closeLp);
        body.addView(footer);

        openSheet = SheetDialog.show(this, "悬浮模式设置", body);
        openSheet.setOnDismissListener(dialog -> {
            openSheet = null;
            keyboardSwitch = null;
        });
    }

    private void showAddControlDialog() {
        final String[] labels = new String[]{
                "Enter", "Esc", "Tab", "空格", "退格", "Delete",
                "← 左方向键", "→ 右方向键", "↑ 上方向键", "↓ 下方向键",
                "F5", "鼠标左键", "鼠标右键", "鼠标中键", "向上滚动", "向下滚动"
        };
        new AlertDialog.Builder(this)
                .setTitle("添加浮动控件")
                .setItems(labels, (dialog, which) -> {
                    FloatingControl c;
                    int xOffset = (floatingLayer.getControls().size() % 5) * 14;
                    float x = 0.42f;
                    float y = 0.42f;
                    switch (which) {
                        case 0: c = keyControl("Enter", HidKeys.ENTER); break;
                        case 1: c = keyControl("Esc", HidKeys.ESC); break;
                        case 2: c = keyControl("Tab", HidKeys.TAB); break;
                        case 3: c = keyControl("空格", HidKeys.SPACE); break;
                        case 4: c = keyControl("退格", HidKeys.BACKSPACE); break;
                        case 5: c = keyControl("Delete", HidKeys.DELETE); break;
                        case 6: c = keyControl("←", HidKeys.LEFT); break;
                        case 7: c = keyControl("→", HidKeys.RIGHT); break;
                        case 8: c = keyControl("↑", HidKeys.UP); break;
                        case 9: c = keyControl("↓", HidKeys.DOWN); break;
                        case 10: c = keyControl("F5", 0x3E); break;
                        case 11:
                            c = new FloatingControl(FloatingControl.TYPE_LEFT,
                                    "左键", 58, 42, 0, 0);
                            break;
                        case 12:
                            c = new FloatingControl(FloatingControl.TYPE_RIGHT,
                                    "右键", 58, 42, 0, 0);
                            break;
                        case 13:
                            c = new FloatingControl(FloatingControl.TYPE_MIDDLE,
                                    "中键", 58, 42, 0, 0);
                            break;
                        case 14:
                            c = new FloatingControl(FloatingControl.TYPE_SCROLL_UP,
                                    "滚↑", 58, 42, 0, 0);
                            break;
                        default:
                            c = new FloatingControl(FloatingControl.TYPE_SCROLL_DOWN,
                                    "滚↓", 58, 42, 0, 0);
                            break;
                    }
                    c.x = Math.min(0.82f, x + xOffset / 1000f);
                    c.y = Math.min(0.82f, y + xOffset / 1000f);
                    floatingLayer.addControl(c);
                    prefs.saveFloatingControls(floatingLayer.getControls());
                    setEditing(true);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private FloatingControl keyControl(String label, int usage) {
        FloatingControl c = new FloatingControl(FloatingControl.TYPE_KEY,
                label, 62, 42, 0, 0);
        c.usage = usage;
        return c;
    }

    private void confirmReset() {
        new AlertDialog.Builder(this)
                .setTitle("重置悬浮布局")
                .setMessage("恢复默认的“设置 / 键盘 / 左键 / 右键”布局？")
                .setNegativeButton("取消", null)
                .setPositiveButton("重置", (dialog, which) -> {
                    prefs.resetFloatingControls();
                    List<FloatingControl> defaults = FloatingControl.defaults();
                    floatingLayer.replaceControls(defaults);
                    prefs.saveFloatingControls(defaults);
                    setEditing(true);
                })
                .show();
    }

    private void dismissSheet() {
        if (openSheet != null && openSheet.isShowing()) {
            openSheet.dismiss();
        }
        openSheet = null;
        keyboardSwitch = null;
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemBars();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        manager.addListener(this);
        updateStatus();
    }

    @Override
    protected void onStop() {
        manager.removeListener(this);
        dismissSheet();
        super.onStop();
    }

    @Override
    public void onHidStateChanged() {
        updateStatus();
    }

    @Override
    public void onBackPressed() {
        handleBack();
    }

    private void handleBack() {
        if (editing) {
            setEditing(false);
        } else {
            finish();
        }
    }
}
