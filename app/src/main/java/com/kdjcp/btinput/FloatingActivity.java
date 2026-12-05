package com.kdjcp.btinput;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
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
import com.kdjcp.btinput.ui.HidImeEditText;
import com.kdjcp.btinput.ui.SheetDialog;
import com.kdjcp.btinput.ui.TouchpadView;
import com.kdjcp.btinput.ui.Ui;

import java.util.ArrayList;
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
    private HidImeEditText imeEdit;
    private FloatingLayer floatingLayer;
    private LinearLayout editBar;
    private TextView statusPill;
    private boolean editing;
    private Dialog openSheet;
    private Dialog controlEditor;
    private boolean preservePendingOnDismiss;
    private boolean preservePendingForBindingFlow;
    private ControlEditState pendingEdit;
    private final Handler holdHandler = new Handler(Looper.getMainLooper());
    private FloatingControl heldControl;
    private int[] heldUsages;
    private int heldMouseMask;
    private int heldScrollTicks;
    private Runnable heldScrollRunnable;

    private static final int REQ_CAPTURE_SINGLE = 601;
    private static final int REQ_CAPTURE_COMBO = 602;

    private static final class ControlEditState {
        final FloatingControl control;
        String name;
        final List<Integer> combo = new ArrayList<>();
        int mouseAction;
        boolean delete;

        ControlEditState(FloatingControl control) {
            this.control = control;
            this.name = control.label;
            this.combo.addAll(control.binding());
            this.mouseAction = control.mouseAction;
        }
    }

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
            Ui.toast(this, "长按控件=持续按键；布局编辑请从“设置”进入");
        }
    }

    private void hideSystemBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);

        touchpad = new TouchpadView(this, input, prefs);
        touchpad.setFullscreen(true);
        root.addView(touchpad, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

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

        imeEdit = new HidImeEditText(this, input);
        FrameLayout.LayoutParams imeLp = new FrameLayout.LayoutParams(
                1, 1, Gravity.BOTTOM | Gravity.END);
        root.addView(imeEdit, imeLp);

        setContentView(root);
        hideSystemBars();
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
        add.setOnClickListener(v -> addBlankControl());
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

    private void updateStatusVisibility() {
        statusPill.setVisibility(editing ? View.GONE : View.VISIBLE);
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
                showSystemKeyboard();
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
            case FloatingControl.TYPE_KEY: {
                List<Integer> binding = control.binding();
                if (binding.isEmpty()
                        && control.mouseAction == FloatingControl.MOUSE_ACTION_NONE) {
                    setEditing(true);
                    showControlEditor(control);
                    break;
                }
                int[] usages = new int[binding.size()];
                for (int i = 0; i < binding.size(); i++) {
                    usages[i] = binding.get(i);
                }
                int mouseMask = HidKeys.mouseActionMask(control.mouseAction);
                if (control.mouseAction == FloatingControl.MOUSE_ACTION_NONE) {
                    if (usages.length == 1) {
                        input.tap(usages[0]);
                    } else {
                        input.combo(usages);
                    }
                } else if (mouseMask != 0) {
                    if (usages.length == 0) {
                        input.click(mouseMask);
                    } else {
                        input.comboWithMouse(usages, mouseMask, 0);
                    }
                } else if (HidKeys.isMouseScrollAction(control.mouseAction)) {
                    int ticks = control.mouseAction
                            == FloatingControl.MOUSE_ACTION_SCROLL_UP ? 3 : -3;
                    if (usages.length == 0) {
                        input.scroll(ticks);
                    } else {
                        input.comboWithMouse(usages, 0, ticks);
                    }
                }
                break;
            }
            default:
                break;
        }
    }

    @Override
    public void onFloatingTapWhileEditing(FloatingControl control) {
        if (control == null) {
            return;
        }
        if (control.isSettings()) {
            showSettings();
        } else if (FloatingControl.TYPE_KEYBOARD.equals(control.type)) {
            showSystemKeyboard();
        } else {
            showControlEditor(control);
        }
    }

    @Override
    public void onFloatingLongPress(FloatingControl control, boolean down) {
        if (down) {
            beginHeldControl(control);
        } else {
            releaseHeldControl();
        }
    }

    private void beginHeldControl(FloatingControl control) {
        releaseHeldControl();
        if (control == null || !control.isKeyControl()) {
            return;
        }
        List<Integer> binding = control.binding();
        int[] usages = new int[binding.size()];
        for (int i = 0; i < binding.size(); i++) {
            usages[i] = binding.get(i);
        }
        int mask = HidKeys.mouseActionMask(control.mouseAction);
        int scrollTicks = 0;
        if (control.mouseAction == FloatingControl.MOUSE_ACTION_SCROLL_UP) {
            scrollTicks = 3;
        } else if (control.mouseAction == FloatingControl.MOUSE_ACTION_SCROLL_DOWN) {
            scrollTicks = -3;
        }
        if (usages.length == 0 && mask == 0 && scrollTicks == 0) {
            return;
        }
        heldControl = control;
        heldUsages = usages;
        heldMouseMask = mask;
        heldScrollTicks = scrollTicks;
        if (usages.length > 0) {
            input.chordDown(usages);
        }
        if (mask != 0) {
            input.mouseButton(mask, true);
        }
        if (scrollTicks != 0) {
            input.scroll(scrollTicks);
            heldScrollRunnable = new Runnable() {
                @Override
                public void run() {
                    if (heldScrollTicks == 0) {
                        return;
                    }
                    input.scroll(heldScrollTicks);
                    holdHandler.postDelayed(this, 85);
                }
            };
            holdHandler.postDelayed(heldScrollRunnable, 85);
        }
    }

    private void releaseHeldControl() {
        if (heldScrollRunnable != null) {
            holdHandler.removeCallbacks(heldScrollRunnable);
            heldScrollRunnable = null;
        }
        if (heldMouseMask != 0) {
            input.mouseButton(heldMouseMask, false);
        }
        if (heldUsages != null && heldUsages.length > 0) {
            input.chordUp(heldUsages);
        }
        heldControl = null;
        heldUsages = null;
        heldMouseMask = 0;
        heldScrollTicks = 0;
    }

    private void showSystemKeyboard() {
        if (imeEdit != null) {
            imeEdit.showIme();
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

        TextView systemKeyboard = Ui.button(this, "调用系统键盘", false);
        systemKeyboard.setOnClickListener(v -> {
            dismissSheet();
            showSystemKeyboard();
        });
        body.addView(systemKeyboard);
        body.addView(Ui.spacer(this, 10));

        LinearLayout editRow = Ui.switchRow(this, "编辑浮动控件",
                "打开后可拖动控件；“设置/键盘”控件保持固定", editing);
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
            addBlankControl();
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
                "· 长按控件 = 持续按住该按键；单击仍为普通点按。\n"
                        + "· 编辑布局时单击控件可改名、绑定单键/组合键或删除。\n"
                        + "· 添加控件会先创建一个未绑定键值的空白控件。\n"
                        + "· “键盘”控件调用系统输入法，“设置”控件打开此面板。",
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
            if (openSheet == dialog) {
                openSheet = null;
            }
        });
    }

    private void addBlankControl() {
        int count = floatingLayer.getControls().size();
        float offset = (count % 6) * 0.014f;
        FloatingControl control = FloatingControl.blank(
                Math.min(0.80f, 0.42f + offset),
                Math.min(0.80f, 0.42f + offset));
        floatingLayer.addControl(control);
        prefs.saveFloatingControls(floatingLayer.getControls());
        setEditing(true);
        showControlEditor(control);
    }

    private void showControlEditor(FloatingControl control) {
        if (control == null || control.isSettings()
                || FloatingControl.TYPE_KEYBOARD.equals(control.type)) {
            return;
        }
        if (controlEditor != null && controlEditor.isShowing()) {
            controlEditor.dismiss();
        }
        if (pendingEdit == null || pendingEdit.control != control) {
            pendingEdit = new ControlEditState(control);
        }
        final ControlEditState state = pendingEdit;

        LinearLayout body = Ui.column(this);
        body.setPadding(0, Ui.dp(this, 2), 0, 0);

        body.addView(Ui.text(this, "命名", 12, Ui.MUTED, true));
        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setInputType(InputType.TYPE_CLASS_TEXT);
        name.setText(state.name);
        name.setHint("控件显示的名称");
        name.setTextSize(14);
        name.setTextColor(Ui.TEXT);
        name.setHintTextColor(Ui.MUTED);
        name.setBackground(Ui.roundedStroke(this, Ui.SURFACE_2,
                Ui.BORDER, 1, 10));
        name.setPadding(Ui.dp(this, 12), Ui.dp(this, 9),
                Ui.dp(this, 12), Ui.dp(this, 9));
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        nameLp.topMargin = Ui.dp(this, 6);
        body.addView(name, nameLp);

        body.addView(Ui.spacer(this, 14));
        if (control.isKeyControl()) {
            LinearLayout bindingRow = Ui.row(this);
            bindingRow.setBackground(Ui.roundedStroke(this, Ui.SURFACE_2,
                    Ui.BORDER, 1, 12));
            bindingRow.setPadding(Ui.dp(this, 12), Ui.dp(this, 10),
                    Ui.dp(this, 12), Ui.dp(this, 10));
            LinearLayout bindingText = Ui.column(this);
            bindingText.addView(Ui.text(this, "当前键值", 11, Ui.MUTED, true));
            String currentBinding = bindingLabel(state.combo, state.mouseAction);
            TextView bindingValue = Ui.text(this, currentBinding,
                    13, currentBinding.equals("未绑定") ? Ui.MUTED : Ui.TEXT, true);
            bindingValue.setPadding(0, Ui.dp(this, 4), 0, 0);
            bindingText.addView(bindingValue);
            bindingRow.addView(bindingText, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1));

            TextView change = Ui.smallButton(this, "更改键值", true);
            change.setOnClickListener(v -> {
                state.name = name.getText().toString().trim();
                preservePendingOnDismiss = true;
                if (controlEditor != null) {
                    controlEditor.dismiss();
                }
                showBindingTypeDialog();
            });
            bindingRow.addView(change);
            body.addView(bindingRow);
        }
        if (control.isSettings()) {
            TextView note = Ui.text(this,
                    "这是设置控件，固定保留、不可删除；可改名，或打开设置面板。",
                    10.5f, Ui.MUTED, false);
            note.setPadding(0, Ui.dp(this, 8), 0, 0);
            body.addView(note);
            TextView open = Ui.smallButton(this, "打开设置面板", false);
            open.setOnClickListener(v -> {
                pendingEdit = null;
                if (controlEditor != null) {
                    controlEditor.dismiss();
                }
                showSettings();
            });
            LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            openLp.topMargin = Ui.dp(this, 10);
            body.addView(open, openLp);
        } else if (!control.isKeyControl()) {
            TextView note = Ui.text(this,
                    "此控件是鼠标/系统控件，只能改名或删除，不能绑定键盘按键。",
                    10.5f, Ui.MUTED, false);
            note.setPadding(0, Ui.dp(this, 8), 0, 0);
            body.addView(note);
        }

        if (!control.isSettings()) {
            body.addView(Ui.spacer(this, 14));
            TextView delete = Ui.text(this,
                    state.delete ? "已标记删除 · 点击撤销" : "删除此控件",
                    12, Ui.DANGER, true);
            delete.setGravity(Gravity.CENTER);
            delete.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            delete.setBackground(Ui.ripple(Ui.roundedStroke(this,
                    state.delete ? 0x22FF6B81 : Ui.SURFACE_2,
                    state.delete ? Ui.DANGER : Ui.BORDER, 1, 10), 0x33FFFFFF));
            TextView deleteHint = Ui.text(this,
                    state.delete ? "点“确定”后永久删除；点“关闭”不生效" : "",
                    10.5f, Ui.DANGER, false);
            deleteHint.setGravity(Gravity.CENTER);
            deleteHint.setPadding(0, Ui.dp(this, 6), 0, 0);
            deleteHint.setVisibility(state.delete ? View.VISIBLE : View.GONE);
            delete.setOnClickListener(v -> {
                state.delete = !state.delete;
                if (state.delete) {
                    delete.setText("已标记删除 · 点击撤销");
                    delete.setBackground(Ui.ripple(Ui.roundedStroke(this,
                            0x22FF6B81, Ui.DANGER, 1, 10), 0x33FFFFFF));
                    deleteHint.setVisibility(View.VISIBLE);
                } else {
                    delete.setText("删除此控件");
                    delete.setBackground(Ui.ripple(Ui.roundedStroke(this,
                            Ui.SURFACE_2, Ui.BORDER, 1, 10), 0x33FFFFFF));
                    deleteHint.setVisibility(View.GONE);
                }
            });
            body.addView(delete);
            body.addView(deleteHint);
        }

        body.addView(Ui.spacer(this, 18));
        LinearLayout footer = Ui.row(this);
        TextView close = Ui.button(this, "关闭", false);
        close.setOnClickListener(v -> {
            pendingEdit = null;
            if (controlEditor != null) {
                controlEditor.dismiss();
            }
        });
        footer.addView(close, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView confirm = Ui.button(this, "确定", true);
        confirm.setOnClickListener(v -> {
            String newName = name.getText().toString().trim();
            state.name = newName;
            if (state.delete && !control.isSettings()) {
                floatingLayer.removeControl(control);
            } else {
                if (control.isKeyControl()) {
                    control.setBinding(state.combo);
                    control.mouseAction = state.mouseAction;
                }
                if (!newName.isEmpty()) {
                    control.label = newName;
                } else if (control.isKeyControl()) {
                    control.label = control.bindingLabel().equals("未绑定")
                            ? "新控件" : control.bindingLabel();
                }
            }
            prefs.saveFloatingControls(floatingLayer.getControls());
            floatingLayer.refreshControls();
            pendingEdit = null;
            if (controlEditor != null) {
                controlEditor.dismiss();
            }
        });
        LinearLayout.LayoutParams confirmLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        confirmLp.leftMargin = Ui.dp(this, 8);
        footer.addView(confirm, confirmLp);
        body.addView(footer);

        controlEditor = SheetDialog.show(this, "编辑控件", body);
        controlEditor.setOnDismissListener(d -> {
            if (controlEditor == d) {
                controlEditor = null;
            }
            if (!preservePendingOnDismiss) {
                pendingEdit = null;
            }
            preservePendingOnDismiss = false;
        });
        if (controlEditor.getWindow() != null) {
            controlEditor.getWindow().setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        }
    }

    private void showBindingTypeDialog() {
        if (pendingEdit == null) {
            return;
        }
        final ControlEditState state = pendingEdit;
        final Dialog[] holder = new Dialog[1];
        LinearLayout body = Ui.column(this);
        body.addView(Ui.text(this, "选择键值类型", 11, Ui.MUTED, true));
        body.addView(Ui.spacer(this, 8));

        TextView single = Ui.button(this, "单键", false);
        single.setOnClickListener(v -> {
            preservePendingForBindingFlow = true;
            if (holder[0] != null) holder[0].dismiss();
            startCapture(KeyCaptureActivity.MODE_SINGLE, state, REQ_CAPTURE_SINGLE);
        });
        body.addView(single, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(Ui.spacer(this, 8));
        TextView combo = Ui.button(this, "组合键", false);
        combo.setOnClickListener(v -> {
            preservePendingForBindingFlow = true;
            if (holder[0] != null) holder[0].dismiss();
            startCapture(KeyCaptureActivity.MODE_COMBO, state, REQ_CAPTURE_COMBO);
        });
        body.addView(combo, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        body.addView(Ui.spacer(this, 18));
        LinearLayout footer = Ui.row(this);
        footer.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        TextView back = Ui.button(this, "返回", false);
        back.setOnClickListener(v -> {
            preservePendingForBindingFlow = true;
            if (holder[0] != null) holder[0].dismiss();
            showControlEditor(state.control);
        });
        footer.addView(back, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(footer);

        holder[0] = SheetDialog.show(this, "更改键值", body);
        holder[0].setOnDismissListener(d -> {
            if (!preservePendingForBindingFlow) {
                pendingEdit = null;
            }
            preservePendingForBindingFlow = false;
        });
    }

    private void startCapture(String mode, ControlEditState state, int requestCode) {
        Intent intent = new Intent(this, KeyCaptureActivity.class);
        intent.putExtra(KeyCaptureActivity.EXTRA_MODE, mode);
        intent.putExtra(KeyCaptureActivity.EXTRA_COMBO, toArray(state.combo));
        intent.putExtra(KeyCaptureActivity.EXTRA_MOUSE, state.mouseAction);
        startActivityForResult(intent, requestCode);
    }

    private static String bindingLabel(List<Integer> combo, int mouseAction) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < combo.size(); i++) {
            if (builder.length() > 0) {
                builder.append(" + ");
            }
            builder.append(HidKeys.labelForUsage(combo.get(i)));
        }
        if (mouseAction != FloatingControl.MOUSE_ACTION_NONE) {
            if (builder.length() > 0) {
                builder.append(" + ");
            }
            builder.append(HidKeys.mouseActionLabel(mouseAction));
        }
        return builder.length() == 0 ? "未绑定" : builder.toString();
    }

    private static int[] toArray(List<Integer> values) {
        int[] array = new int[values.size()];
        for (int i = 0; i < values.size(); i++) {
            array[i] = values.get(i);
        }
        return array;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_CAPTURE_SINGLE && requestCode != REQ_CAPTURE_COMBO) {
            return;
        }
        if (pendingEdit != null) {
            if (resultCode == RESULT_OK && data != null) {
                String oldLabel = bindingLabel(pendingEdit.combo,
                        pendingEdit.mouseAction);
                int[] captured = data.getIntArrayExtra(KeyCaptureActivity.RESULT_COMBO);
                pendingEdit.combo.clear();
                if (captured != null) {
                    for (int usage : captured) {
                        if (usage > 0 && !pendingEdit.combo.contains(usage)) {
                            pendingEdit.combo.add(usage);
                        }
                    }
                }
                pendingEdit.mouseAction = data.getIntExtra(
                        KeyCaptureActivity.RESULT_MOUSE,
                        FloatingControl.MOUSE_ACTION_NONE);
                String newLabel = bindingLabel(pendingEdit.combo,
                        pendingEdit.mouseAction);
                if (pendingEdit.name == null
                        || pendingEdit.name.trim().isEmpty()
                        || pendingEdit.name.equals("新控件")
                        || pendingEdit.name.equals(oldLabel)) {
                    pendingEdit.name = newLabel;
                }
            }
            showControlEditor(pendingEdit.control);
        }
    }

    private void confirmReset() {
        final Dialog[] holder = new Dialog[1];
        LinearLayout body = Ui.column(this);
        body.addView(Ui.text(this,
                "恢复默认的“设置 / 键盘 / 左键 / 右键”布局？",
                12, Ui.TEXT_DIM, false));
        body.addView(Ui.spacer(this, 18));
        LinearLayout footer = Ui.row(this);
        TextView close = Ui.button(this, "关闭", false);
        close.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
        });
        footer.addView(close, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView reset = Ui.button(this, "重置", true);
        reset.setOnClickListener(v -> {
            prefs.resetFloatingControls();
            List<FloatingControl> defaults = FloatingControl.defaults();
            floatingLayer.replaceControls(defaults);
            prefs.saveFloatingControls(defaults);
            setEditing(true);
            if (holder[0] != null) holder[0].dismiss();
        });
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        resetLp.leftMargin = Ui.dp(this, 8);
        footer.addView(reset, resetLp);
        body.addView(footer);

        holder[0] = SheetDialog.show(this, "重置悬浮布局", body);
    }

    private void dismissSheet() {
        if (openSheet != null && openSheet.isShowing()) {
            openSheet.dismiss();
        }
        openSheet = null;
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
        releaseHeldControl();
        dismissSheet();
        super.onStop();
    }

    @Override
    public void onHidStateChanged() {
        updateStatus();
    }

    @Override
    protected void onDestroy() {
        releaseHeldControl();
        if (controlEditor != null) {
            controlEditor.dismiss();
            controlEditor = null;
        }
        pendingEdit = null;
        super.onDestroy();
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
