package com.kdjcp.btinput;

import android.Manifest;
import android.app.Dialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import com.kdjcp.btinput.core.HidInput;
import com.kdjcp.btinput.core.HidManager;
import com.kdjcp.btinput.core.Prefs;
import com.kdjcp.btinput.ui.HidKeyboardView;
import com.kdjcp.btinput.ui.MouseButtonBar;
import com.kdjcp.btinput.ui.SheetDialog;
import com.kdjcp.btinput.ui.SplitPaneLayout;
import com.kdjcp.btinput.ui.TouchpadView;
import com.kdjcp.btinput.ui.Ui;

import java.util.List;

/** Main control screen: normal split keyboard + touchpad mode. */
public final class MainActivity extends android.app.Activity implements HidManager.Listener {

    private static final int REQ_PERMISSIONS = 401;
    private static final int REQ_ENABLE_BT = 402;
    private static final int REQ_DISCOVERABLE = 403;

    private HidManager manager;
    private HidInput input;
    private Prefs prefs;

    private FrameLayout root;
    private HidKeyboardView keyboard;
    private TouchpadView touchpad;
    private LinearLayout touchpadPane;
    private MouseButtonBar mouseBar;
    private SplitPaneLayout split;
    private View headerView;
    private View bannerView;
    private View toolbarView;
    private boolean focusMode;

    private TextView statusTitle;
    private TextView statusSub;
    private TextView bannerAction;
    private View statusDot;
    private ToolButton keyboardTool;
    private ToolButton touchpadTool;
    private TextView statusHeaderPill;

    private boolean pendingDiscoverable;
    private boolean permissionAskedThisLaunch;
    private Dialog openSheet;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setupWindow();

        prefs = new Prefs(this);
        manager = HidManager.get(this);
        input = new HidInput(manager);
        buildUi();
        manager.start();
        ensurePermissions();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    this::handleBack);
        }
    }

    private void setupWindow() {
        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false);
        } else {
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        root.addView(new BackdropView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        root.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        headerView = buildHeader();
        content.addView(headerView);

        bannerView = buildStatusBanner();
        LinearLayout.LayoutParams bannerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        bannerLp.leftMargin = Ui.dp(this, 14);
        bannerLp.rightMargin = Ui.dp(this, 14);
        bannerLp.topMargin = Ui.dp(this, 2);
        bannerLp.bottomMargin = Ui.dp(this, 6);
        content.addView(bannerView, bannerLp);

        keyboard = new HidKeyboardView(this, input);
        touchpad = new TouchpadView(this, input, prefs);
        touchpad.setFullscreen(false);
        touchpadPane = Ui.column(this);
        touchpadPane.addView(touchpad, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        mouseBar = new MouseButtonBar(this, input);
        LinearLayout.LayoutParams mouseBarLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 58));
        mouseBarLp.topMargin = Ui.dp(this, 6);
        touchpadPane.addView(mouseBar, mouseBarLp);
        split = new SplitPaneLayout(this, keyboard, touchpadPane);
        LinearLayout.LayoutParams splitLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        splitLp.leftMargin = Ui.dp(this, 12);
        splitLp.rightMargin = Ui.dp(this, 12);
        splitLp.topMargin = Ui.dp(this, 2);
        splitLp.bottomMargin = Ui.dp(this, 6);
        content.addView(split, splitLp);

        toolbarView = buildToolbar();
        content.addView(toolbarView);

        keyboard.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN
                    && !focusMode) {
                enterFocusMode(true);
            }
            return false;
        });
        touchpad.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN
                    && !focusMode) {
                enterFocusMode(false);
            }
            return false;
        });
        mouseBar.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN
                    && !focusMode) {
                enterFocusMode(false);
            }
            return false;
        });

        setContentView(root);
        applyInsets(root);
        applyVisibility();
        updateStatus();
    }

    private View buildHeader() {
        LinearLayout header = Ui.row(this);
        header.setPadding(Ui.dp(this, 18), Ui.dp(this, 14),
                Ui.dp(this, 16), Ui.dp(this, 10));

        LinearLayout titles = Ui.column(this);
        TextView title = Ui.title(this, "蓝牙键盘鼠标", 22);
        titles.addView(title);
        TextView subtitle = Ui.text(this,
                "Android HID · 电脑 / 平板 / TV 免安装客户端", 11, Ui.MUTED, false);
        subtitle.setPadding(0, Ui.dp(this, 5), 0, 0);
        titles.addView(subtitle);
        header.addView(titles, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        statusHeaderPill = Ui.text(this, "未连接", 10.5f, Ui.MUTED, true);
        statusHeaderPill.setGravity(Gravity.CENTER);
        statusHeaderPill.setPadding(Ui.dp(this, 10), Ui.dp(this, 6),
                Ui.dp(this, 10), Ui.dp(this, 6));
        statusHeaderPill.setBackground(Ui.rounded(0x1FFFFFFF, 20, this));
        statusHeaderPill.setOnClickListener(v -> openConnectionSheet());
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        header.addView(statusHeaderPill, pillLp);

        TextView floating = Ui.smallButton(this, "悬浮 ↗", true);
        floating.setContentDescription("进入悬浮模式");
        floating.setOnClickListener(v -> startActivity(
                new Intent(this, FloatingActivity.class)));
        LinearLayout.LayoutParams floatingLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        floatingLp.leftMargin = Ui.dp(this, 8);
        header.addView(floating, floatingLp);
        return header;
    }

    private LinearLayout buildStatusBanner() {
        LinearLayout banner = Ui.row(this);
        banner.setBackground(Ui.roundedStroke(this,
                Ui.SURFACE, Ui.BORDER, 1, 16));
        banner.setPadding(Ui.dp(this, 13), Ui.dp(this, 10),
                Ui.dp(this, 9), Ui.dp(this, 10));
        banner.setClickable(true);
        banner.setOnClickListener(v -> openConnectionSheet());

        statusDot = Ui.dot(this, Ui.MUTED, 9);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(
                Ui.dp(this, 9), Ui.dp(this, 9));
        dotLp.rightMargin = Ui.dp(this, 10);
        dotLp.leftMargin = Ui.dp(this, 2);
        banner.addView(statusDot, dotLp);

        LinearLayout labels = Ui.column(this);
        statusTitle = Ui.text(this, "正在初始化…", 13, Ui.TEXT, true);
        statusSub = Ui.text(this, "请稍候", 10.5f, Ui.MUTED, false);
        statusSub.setPadding(0, Ui.dp(this, 4), 0, 0);
        labels.addView(statusTitle);
        labels.addView(statusSub);
        banner.addView(labels, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        bannerAction = Ui.smallButton(this, "连接", true);
        bannerAction.setOnClickListener(v -> onBannerAction());
        banner.addView(bannerAction, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return banner;
    }

    private View buildToolbar() {
        LinearLayout toolbar = Ui.row(this);
        toolbar.setPadding(Ui.dp(this, 8), Ui.dp(this, 4),
                Ui.dp(this, 8), Ui.dp(this, 8));

        keyboardTool = new ToolButton(this, "⌨", "键盘");
        keyboardTool.setOnClickListener(v -> toggleKeyboard());
        toolbar.addView(keyboardTool, toolLp());

        touchpadTool = new ToolButton(this, "◉", "触摸板");
        touchpadTool.setOnClickListener(v -> toggleTouchpad());
        toolbar.addView(touchpadTool, toolLp());

        ToolButton layout = new ToolButton(this, "▦", "布局");
        layout.setOnClickListener(v -> openLayoutSheet());
        toolbar.addView(layout, toolLp());

        ToolButton connect = new ToolButton(this, "⌁", "连接");
        connect.setOnClickListener(v -> openConnectionSheet());
        toolbar.addView(connect, toolLp());

        ToolButton more = new ToolButton(this, "⋯", "更多");
        more.setOnClickListener(v -> openMoreSheet());
        toolbar.addView(more, toolLp());
        return toolbar;
    }

    private LinearLayout.LayoutParams toolLp() {
        return new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
    }

    private void applyInsets(View root) {
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int left = insets.getSystemWindowInsetLeft();
            int top = insets.getSystemWindowInsetTop();
            int right = insets.getSystemWindowInsetRight();
            int bottom = insets.getSystemWindowInsetBottom();
            v.setPadding(left, top, right, bottom);
            return insets;
        });
        root.requestApplyInsets();
    }

    private void ensurePermissions() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return;
        }
        if (!manager.hasConnectPermission() || !manager.hasAdvertisePermission()) {
            if (permissionAskedThisLaunch) {
                return;
            }
            permissionAskedThisLaunch = true;
            requestBtPermissions();
        }
    }

    private void requestBtPermissions() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return;
        }
        java.util.ArrayList<String> permissions = new java.util.ArrayList<>();
        if (!manager.hasConnectPermission()) {
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        if (!manager.hasAdvertisePermission()) {
            permissions.add(Manifest.permission.BLUETOOTH_ADVERTISE);
        }
        if (permissions.isEmpty()) {
            manager.start();
            return;
        }
        requestPermissions(permissions.toArray(new String[0]), REQ_PERMISSIONS);
    }

    private void onBannerAction() {
        HidManager.State state = manager.getState();
        switch (state) {
            case CONNECTED:
            case CONNECTING:
                manager.disconnect();
                Ui.toast(this, "已请求断开连接");
                break;
            case PERMISSION:
                requestBtPermissions();
                break;
            case BT_OFF:
                enableBluetooth();
                break;
            case UNSUPPORTED:
                showHelp();
                break;
            case READY:
            case IDLE:
            case STARTING:
            case ERROR:
            default:
                openConnectionSheet();
                manager.start();
                break;
        }
    }

    private void enterFocusMode(boolean keyboardFocus) {
        if (focusMode) {
            return;
        }
        focusMode = true;
        headerView.setVisibility(View.GONE);
        bannerView.setVisibility(View.GONE);
        toolbarView.setVisibility(View.GONE);
        keyboard.setVisibility(keyboardFocus ? View.VISIBLE : View.GONE);
        touchpadPane.setVisibility(keyboardFocus ? View.GONE : View.VISIBLE);
        touchpad.setVisibility(keyboardFocus ? View.GONE : View.VISIBLE);
        touchpad.setFullscreen(!keyboardFocus);
        setSplitMargins(0, 0, 0, 0);
    }

    private void exitFocusMode() {
        if (!focusMode) {
            return;
        }
        focusMode = false;
        headerView.setVisibility(View.VISIBLE);
        bannerView.setVisibility(View.VISIBLE);
        toolbarView.setVisibility(View.VISIBLE);
        touchpad.setFullscreen(false);
        setSplitMargins(12, 2, 12, 6);
        applyVisibility();
    }

    private void setSplitMargins(int left, int top, int right, int bottom) {
        ViewGroup.LayoutParams params = split.getLayoutParams();
        if (params instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) params;
            lp.setMargins(Ui.dp(this, left), Ui.dp(this, top),
                    Ui.dp(this, right), Ui.dp(this, bottom));
            split.setLayoutParams(lp);
        }
    }

    private void handleBack() {
        if (focusMode) {
            exitFocusMode();
            return;
        }
        if (openSheet != null && openSheet.isShowing()) {
            openSheet.dismiss();
        } else {
            finish();
        }
    }

    @Override
    public void onBackPressed() {
        handleBack();
    }

    @Override
    protected void onStart() {
        super.onStart();
        manager.addListener(this);
        manager.start();
        updateStatus();
    }

    @Override
    protected void onStop() {
        manager.removeListener(this);
        if (openSheet != null && openSheet.isShowing()) {
            openSheet.dismiss();
        }
        openSheet = null;
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (isFinishing() && !isChangingConfigurations()) {
            manager.shutdown();
        }
        super.onDestroy();
    }

    @Override
    public void onHidStateChanged() {
        updateStatus();
    }

    private void updateStatus() {
        if (statusTitle == null) {
            return;
        }
        HidManager.State state = manager.getState();
        String title;
        String sub;
        String action;
        int dotColor;
        switch (state) {
            case CONNECTED:
                title = "已连接 · " + manager.getConnectedDeviceName();
                sub = "主机现在可以使用键盘和触摸板";
                action = "断开";
                dotColor = Ui.SUCCESS;
                break;
            case CONNECTING:
                title = "正在连接主机…";
                sub = "请保持手机与主机在蓝牙范围内";
                action = "断开";
                dotColor = Ui.PRIMARY;
                break;
            case READY:
                title = "等待主机连接";
                sub = "在电脑 / 平板 / TV 的蓝牙设置中配对并连接此手机";
                action = "选择设备";
                dotColor = Ui.TEAL;
                break;
            case STARTING:
                title = "正在注册蓝牙 HID 设备…";
                sub = "系统正在准备键盘 + 相对鼠标报告描述符";
                action = "连接设置";
                dotColor = Ui.PRIMARY;
                break;
            case BT_OFF:
                title = "蓝牙已关闭";
                sub = "开启蓝牙后才能被主机发现";
                action = "开启蓝牙";
                dotColor = Ui.DANGER;
                break;
            case PERMISSION:
                title = "需要蓝牙权限";
                sub = "允许“附近的设备”权限才能注册 HID 配置文件";
                action = "授权";
                dotColor = Ui.DANGER;
                break;
            case UNSUPPORTED:
                title = "此设备不支持 HID Device";
                sub = "需要 Android 9+ 且厂商保留 BluetoothHidDevice 配置文件";
                action = "查看帮助";
                dotColor = Ui.DANGER;
                break;
            case ERROR:
                title = "HID 初始化失败";
                sub = manager.getErrorMessage();
                action = "重试";
                dotColor = Ui.DANGER;
                break;
            case IDLE:
            default:
                title = "HID 设备未注册";
                sub = "点“连接设置”重新初始化";
                action = "重试";
                dotColor = Ui.MUTED;
                break;
        }
        statusTitle.setText(title);
        statusSub.setText(sub);
        bannerAction.setText(action);
        statusDot.setBackground(Ui.rounded(dotColor, 5, this));
        statusHeaderPill.setText(state == HidManager.State.CONNECTED
                ? "已连接" : state == HidManager.State.READY
                ? "等待连接" : state == HidManager.State.CONNECTING
                ? "连接中" : "未连接");
        statusHeaderPill.setTextColor(state == HidManager.State.CONNECTED
                ? Ui.SUCCESS : Ui.MUTED);
        updateToolStates();
    }

    private void updateToolStates() {
        if (keyboardTool == null) {
            return;
        }
        keyboardTool.setActive(prefs.showKeyboard());
        touchpadTool.setActive(prefs.showTouchpad());
    }

    private void toggleKeyboard() {
        boolean next = !prefs.showKeyboard();
        if (!next && !prefs.showTouchpad()) {
            Ui.toast(this, "键盘和触摸板至少保留一个");
            return;
        }
        prefs.setShowKeyboard(next);
        applyVisibility();
    }

    private void toggleTouchpad() {
        boolean next = !prefs.showTouchpad();
        if (!next && !prefs.showKeyboard()) {
            Ui.toast(this, "键盘和触摸板至少保留一个");
            return;
        }
        prefs.setShowTouchpad(next);
        applyVisibility();
    }

    private boolean setKeyboardVisible(boolean visible) {
        if (!visible && !prefs.showTouchpad()) {
            Ui.toast(this, "键盘和触摸板至少保留一个");
            return false;
        }
        prefs.setShowKeyboard(visible);
        applyVisibility();
        return true;
    }

    private boolean setTouchpadVisible(boolean visible) {
        if (!visible && !prefs.showKeyboard()) {
            Ui.toast(this, "键盘和触摸板至少保留一个");
            return false;
        }
        prefs.setShowTouchpad(visible);
        applyVisibility();
        return true;
    }

    private void applyVisibility() {
        boolean kb = prefs.showKeyboard();
        boolean tp = prefs.showTouchpad();
        if (!kb && !tp) {
            kb = true;
            prefs.setShowKeyboard(true);
        }
        keyboard.setVisibility(kb ? View.VISIBLE : View.GONE);
        touchpad.setVisibility(tp ? View.VISIBLE : View.GONE);
        touchpadPane.setVisibility(tp ? View.VISIBLE : View.GONE);
        split.setConfiguration(prefs.touchpadSide(), prefs.keyboardScale(),
                prefs.touchpadScale());
        updateToolStates();
    }

    private void openLayoutSheet() {
        if (openSheet != null && openSheet.isShowing()) {
            openSheet.dismiss();
        }
        LinearLayout body = Ui.column(this);

        LinearLayout keyboardRow = Ui.switchRow(this, "显示键盘",
                "六排 HID 键盘，含 Esc/F1–F12 行", prefs.showKeyboard());
        Switch keyboardSwitch = Ui.switchInRow(keyboardRow);
        if (keyboardSwitch != null) {
            keyboardSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
                if (!setKeyboardVisible(checked)) {
                    buttonView.setChecked(true);
                }
            });
        }
        body.addView(keyboardRow);

        LinearLayout touchpadRow = Ui.switchRow(this, "显示触摸板",
                "单指移动，双指滚动，轻点为鼠标按键", prefs.showTouchpad());
        Switch touchpadSwitch = Ui.switchInRow(touchpadRow);
        if (touchpadSwitch != null) {
            touchpadSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
                if (!setTouchpadVisible(checked)) {
                    buttonView.setChecked(true);
                }
            });
        }
        body.addView(touchpadRow);

        body.addView(Ui.divider(this));

        TextView sideLabel = Ui.text(this, "触摸板位于键盘", 13, Ui.TEXT, true);
        body.addView(sideLabel);
        body.addView(Ui.spacer(this, 8));

        String[] sides = new String[]{
                Prefs.SIDE_TOP, Prefs.SIDE_BOTTOM, Prefs.SIDE_LEFT, Prefs.SIDE_RIGHT
        };
        String[] labels = new String[]{"上方", "下方", "左侧", "右侧"};
        TextView[] sideButtons = new TextView[4];
        LinearLayout sideRow = Ui.row(this);
        Runnable refreshSides = () -> {
            String current = prefs.touchpadSide();
            for (int i = 0; i < sideButtons.length; i++) {
                boolean selected = sides[i].equals(current);
                TextView button = sideButtons[i];
                button.setTextColor(selected ? 0xFF0A1020 : Ui.TEXT_DIM);
                button.setBackground(selected
                        ? Ui.ripple(Ui.rounded(Ui.PRIMARY, 10, this), 0x44FFFFFF)
                        : Ui.ripple(Ui.roundedStroke(this, Ui.SURFACE_2,
                        Ui.BORDER, 1, 10), 0x22FFFFFF));
            }
        };
        for (int i = 0; i < sides.length; i++) {
            final String value = sides[i];
            TextView button = Ui.text(this, labels[i], 12, Ui.TEXT_DIM, true);
            button.setGravity(Gravity.CENTER);
            button.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            button.setClickable(true);
            button.setOnClickListener(v -> {
                prefs.setTouchpadSide(value);
                applyVisibility();
                refreshSides.run();
            });
            sideButtons[i] = button;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i > 0) {
                lp.leftMargin = Ui.dp(this, 6);
            }
            sideRow.addView(button, lp);
        }
        body.addView(sideRow);
        refreshSides.run();

        body.addView(Ui.divider(this));

        LinearLayout keyboardSize = Ui.seekRow(this, "键盘大小", 60, 140,
                Math.round(prefs.keyboardScale() * 100), "%");
        SeekBar keyboardBar = Ui.seekBarInRow(keyboardSize);
        TextView keyboardValue = Ui.seekValueInRow(keyboardSize);
        if (keyboardBar != null) {
            keyboardBar.setOnSeekBarChangeListener(simpleSeek(keyboardSize,
                    keyboardValue, percent -> {
                        prefs.setKeyboardScale(percent / 100f);
                        applyVisibility();
                    }));
        }
        body.addView(keyboardSize);

        LinearLayout touchpadSize = Ui.seekRow(this, "触摸板大小", 60, 140,
                Math.round(prefs.touchpadScale() * 100), "%");
        SeekBar touchpadBar = Ui.seekBarInRow(touchpadSize);
        TextView touchpadValue = Ui.seekValueInRow(touchpadSize);
        if (touchpadBar != null) {
            touchpadBar.setOnSeekBarChangeListener(simpleSeek(touchpadSize,
                    touchpadValue, percent -> {
                        prefs.setTouchpadScale(percent / 100f);
                        applyVisibility();
                    }));
        }
        body.addView(touchpadSize);

        LinearLayout sensitivity = Ui.seekRow(this, "触摸板灵敏度", 40, 250,
                Math.round(prefs.sensitivity() * 100), "%");
        SeekBar sensitivityBar = Ui.seekBarInRow(sensitivity);
        TextView sensitivityValue = Ui.seekValueInRow(sensitivity);
        if (sensitivityBar != null) {
            sensitivityBar.setOnSeekBarChangeListener(simpleSeek(sensitivity,
                    sensitivityValue, percent -> prefs.setSensitivity(percent / 100f)));
        }
        body.addView(sensitivity);

        body.addView(Ui.spacer(this, 10));
        TextView help = Ui.text(this,
                "提示：横屏时把触摸板放在左侧/右侧更适合双手握持。",
                11, Ui.MUTED, false);
        body.addView(help);

        body.addView(Ui.spacer(this, 18));
        LinearLayout footer = Ui.row(this);
        TextView reset = Ui.button(this, "恢复默认布局", false);
        reset.setOnClickListener(v -> {
            prefs.setShowKeyboard(true);
            prefs.setShowTouchpad(true);
            prefs.setTouchpadSide(Prefs.SIDE_TOP);
            prefs.setKeyboardScale(1f);
            prefs.setTouchpadScale(1f);
            prefs.setSensitivity(1f);
            applyVisibility();
            refreshSides.run();
            if (keyboardBar != null) keyboardBar.setProgress(100 - 60);
            if (touchpadBar != null) touchpadBar.setProgress(100 - 60);
            if (sensitivityBar != null) sensitivityBar.setProgress(100 - 40);
            if (keyboardSwitch != null) keyboardSwitch.setChecked(true);
            if (touchpadSwitch != null) touchpadSwitch.setChecked(true);
        });
        footer.addView(reset, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView done = Ui.button(this, "完成", true);
        done.setOnClickListener(v -> {
            if (openSheet != null) openSheet.dismiss();
        });
        LinearLayout.LayoutParams doneLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        doneLp.leftMargin = Ui.dp(this, 8);
        footer.addView(done, doneLp);
        body.addView(footer);

        openSheet = SheetDialog.show(this, "布局与手势", body);
        openSheet.setOnDismissListener(d -> {
            if (openSheet == d) {
                openSheet = null;
            }
        });
    }

    private SeekBar.OnSeekBarChangeListener simpleSeek(LinearLayout row,
                                                       TextView valueView,
                                                       IntConsumer consumer) {
        return new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int percent = Ui.seekMinInRow(row) + progress;
                if (valueView != null) {
                    valueView.setText(percent + Ui.seekSuffixInRow(row));
                }
                if (fromUser) {
                    consumer.accept(percent);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        };
    }

    private void openConnectionSheet() {
        if (openSheet != null && openSheet.isShowing()) {
            openSheet.dismiss();
        }
        LinearLayout body = Ui.column(this);
        final Dialog[] holder = new Dialog[1];

        HidManager.State state = manager.getState();
        LinearLayout stateCard = Ui.column(this);
        stateCard.setBackground(Ui.roundedStroke(this, Ui.SURFACE_2,
                Ui.BORDER, 1, 14));
        stateCard.setPadding(Ui.dp(this, 14), Ui.dp(this, 12),
                Ui.dp(this, 14), Ui.dp(this, 12));
        stateCard.addView(Ui.text(this, stateTitle(state), 15, Ui.TEXT, true));
        TextView detail = Ui.text(this, stateDetail(state), 11, Ui.MUTED, false);
        detail.setPadding(0, Ui.dp(this, 6), 0, 0);
        detail.setLineSpacing(Ui.dpf(this, 2), 1f);
        stateCard.addView(detail);
        body.addView(stateCard);
        body.addView(Ui.spacer(this, 14));

        LinearLayout actions = Ui.row(this);
        TextView discover = Ui.button(this, "允许被发现", true);
        discover.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            makeDiscoverable();
        });
        actions.addView(discover, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView systemSettings = Ui.button(this, "系统蓝牙", false);
        systemSettings.setOnClickListener(v -> openBluetoothSettings());
        LinearLayout.LayoutParams sysLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        sysLp.leftMargin = Ui.dp(this, 8);
        actions.addView(systemSettings, sysLp);
        body.addView(actions);

        if (state == HidManager.State.BT_OFF) {
            TextView enable = Ui.button(this, "开启蓝牙", true);
            enable.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                enableBluetooth();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 8);
            body.addView(enable, lp);
        }
        if (state == HidManager.State.PERMISSION) {
            TextView grant = Ui.button(this, "授予蓝牙权限", true);
            grant.setOnClickListener(v -> requestBtPermissions());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 8);
            body.addView(grant, lp);
        }

        body.addView(Ui.divider(this));
        LinearLayout listHeader = Ui.row(this);
        listHeader.addView(Ui.text(this, "已配对设备", 14, Ui.TEXT, true),
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView refresh = Ui.smallButton(this, "刷新", false);
        refresh.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            openConnectionSheet();
        });
        listHeader.addView(refresh);
        body.addView(listHeader);
        body.addView(Ui.spacer(this, 8));

        List<BluetoothDevice> devices = manager.getBondedDevices();
        if (devices.isEmpty()) {
            TextView empty = Ui.text(this,
                    manager.hasConnectPermission()
                            ? "还没有已配对设备。请点击“允许被发现”，然后在主机蓝牙设置中搜索此手机。"
                            : "需要蓝牙权限才能读取已配对设备。",
                    11, Ui.MUTED, false);
            empty.setLineSpacing(Ui.dpf(this, 2), 1f);
            body.addView(empty);
        } else {
            for (BluetoothDevice device : devices) {
                body.addView(buildDeviceRow(device, holder));
            }
        }

        body.addView(Ui.divider(this));
        TextView steps = Ui.text(this,
                "首次使用\n"
                        + "1. 保持本页打开，点“允许被发现”。\n"
                        + "2. 在电脑 / 平板 / Android TV 的蓝牙设置中搜索手机名称。\n"
                        + "3. 按系统提示完成配对，再点“选择设备”或从主机端发起连接。\n"
                        + "4. 连接成功后，返回主界面即可使用键盘和触摸板。\n\n"
                        + "提示：部分电视需要先用遥控器进入“蓝牙配件/添加设备”。",
                11, Ui.MUTED, false);
        steps.setLineSpacing(Ui.dpf(this, 3), 1f);
        body.addView(steps);

        body.addView(Ui.spacer(this, 16));
        TextView close = Ui.button(this, "关闭", false);
        close.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
        });
        body.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        holder[0] = SheetDialog.show(this, "蓝牙连接", body);
        openSheet = holder[0];
        openSheet.setOnDismissListener(d -> {
            if (openSheet == d) {
                openSheet = null;
            }
        });
    }

    private View buildDeviceRow(BluetoothDevice device, Dialog[] holder) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        LinearLayout labels = Ui.column(this);
        String name;
        String address;
        try {
            name = device.getName();
            address = device.getAddress();
        } catch (SecurityException e) {
            name = null;
            address = "";
        }
        if (name == null || name.trim().isEmpty()) {
            name = "未知设备";
        }
        final String displayName = name;
        labels.addView(Ui.text(this, displayName, 13, Ui.TEXT, true));
        TextView mac = Ui.text(this, address, 10.5f, Ui.MUTED, false);
        mac.setPadding(0, Ui.dp(this, 3), 0, 0);
        labels.addView(mac);
        row.addView(labels, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        boolean connected = manager.isConnectedTo(device);
        TextView action = Ui.smallButton(this, connected ? "断开" : "连接",
                !connected);
        action.setOnClickListener(v -> {
            if (manager.isConnectedTo(device)) {
                manager.disconnect();
                Ui.toast(this, "已请求断开");
            } else {
                boolean ok = manager.connect(device);
                if (ok) {
                    Ui.toast(this, "正在连接 " + displayName + "…");
                    if (holder[0] != null) holder[0].dismiss();
                } else {
                    Ui.toast(this, "HID 尚未就绪，请稍后重试");
                }
            }
        });
        row.addView(action);
        return row;
    }

    private String stateTitle(HidManager.State state) {
        switch (state) {
            case CONNECTED: return "已连接 · " + manager.getConnectedDeviceName();
            case CONNECTING: return "正在连接主机";
            case READY: return "HID 已注册，等待连接";
            case STARTING: return "正在注册 HID";
            case BT_OFF: return "蓝牙已关闭";
            case PERMISSION: return "缺少蓝牙权限";
            case UNSUPPORTED: return "不支持 BluetoothHidDevice";
            case ERROR: return "HID 初始化失败";
            case IDLE:
            default: return "HID 尚未注册";
        }
    }

    private String stateDetail(HidManager.State state) {
        switch (state) {
            case CONNECTED:
                return "主机已连接。键盘和鼠标报告会发送到当前主机。";
            case CONNECTING:
                return "请保持手机与主机在蓝牙范围内。";
            case READY:
                return "手机已作为“键盘 + 鼠标”注册。请从已配对设备中选择主机，或在主机端点击连接。";
            case BT_OFF:
                return "开启蓝牙后，应用会自动注册 HID 配置文件。";
            case PERMISSION:
                return "Android 12+ 需要“附近的设备”权限。授权后会自动重新注册。";
            case UNSUPPORTED:
                return "需要 Android 9（API 28）或更高版本，且系统保留 BluetoothHidDevice 配置文件。";
            case ERROR:
                return manager.getErrorMessage();
            case STARTING:
                return "系统正在准备 HID 报告描述符。";
            case IDLE:
            default:
                return "点下方“刷新”或重新打开应用以初始化 HID 设备。";
        }
    }

    private void openMoreSheet() {
        if (openSheet != null && openSheet.isShowing()) {
            openSheet.dismiss();
        }
        LinearLayout body = Ui.column(this);

        LinearLayout floatingRow = Ui.row(this);
        floatingRow.setBackground(Ui.roundedStroke(this, Ui.SURFACE_2,
                Ui.BORDER, 1, 14));
        floatingRow.setPadding(Ui.dp(this, 14), Ui.dp(this, 12),
                Ui.dp(this, 10), Ui.dp(this, 12));
        LinearLayout floatingLabels = Ui.column(this);
        floatingLabels.addView(Ui.text(this, "悬浮模式", 14, Ui.TEXT, true));
        TextView floatingSub = Ui.text(this,
                "全屏触摸板 + 可任意摆放的浮动控件", 11, Ui.MUTED, false);
        floatingSub.setPadding(0, Ui.dp(this, 5), 0, 0);
        floatingLabels.addView(floatingSub);
        floatingRow.addView(floatingLabels, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView floatingGo = Ui.smallButton(this, "打开", true);
        floatingGo.setOnClickListener(v -> startActivity(
                new Intent(this, FloatingActivity.class)));
        floatingRow.addView(floatingGo);
        body.addView(floatingRow);

        body.addView(Ui.spacer(this, 14));
        TextView help = Ui.button(this, "配对与使用说明", false);
        help.setOnClickListener(v -> showHelp());
        body.addView(help, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(Ui.spacer(this, 8));
        TextView about = Ui.button(this, "关于 / 技术信息", false);
        about.setOnClickListener(v -> showAbout());
        body.addView(about, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        body.addView(Ui.divider(this));
        TextView note = Ui.text(this,
                "· 应用完全离线，不申请网络权限。\n"
                        + "· 屏幕会保持常亮，避免正在操作时自动锁屏。\n"
                        + "· 返回键或“断开并退出”会注销 HID 设备并断开主机。",
                11, Ui.MUTED, false);
        note.setLineSpacing(Ui.dpf(this, 3), 1f);
        body.addView(note);

        body.addView(Ui.spacer(this, 18));
        TextView disconnect = Ui.button(this, "断开并退出", false);
        disconnect.setTextColor(Ui.DANGER);
        disconnect.setOnClickListener(v -> {
            if (openSheet != null) {
                openSheet.dismiss();
            }
            buildExitSheet();
        });
        body.addView(disconnect, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        body.addView(Ui.spacer(this, 12));
        TextView version = Ui.text(this, "蓝牙键盘鼠标 v1.3.2 · GitHub Actions 构建",
                10.5f, Ui.MUTED, false);
        version.setGravity(Gravity.CENTER);
        body.addView(version);

        openSheet = SheetDialog.show(this, "更多设置", body);
        openSheet.setOnDismissListener(d -> {
            if (openSheet == d) {
                openSheet = null;
            }
        });
    }

    private Dialog buildExitSheet() {
        final Dialog[] holder = new Dialog[1];
        LinearLayout body = Ui.column(this);
        TextView message = Ui.text(this,
                "主机将立即失去键盘/鼠标输入，应用会注销 HID 设备。",
                12, Ui.TEXT_DIM, false);
        message.setLineSpacing(Ui.dpf(this, 3), 1f);
        body.addView(message);
        body.addView(Ui.spacer(this, 18));
        LinearLayout footer = Ui.row(this);
        TextView cancel = Ui.button(this, "取消", false);
        cancel.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
        });
        footer.addView(cancel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView exit = Ui.button(this, "退出", true);
        exit.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            manager.shutdown();
            finish();
        });
        LinearLayout.LayoutParams exitLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        exitLp.leftMargin = Ui.dp(this, 8);
        footer.addView(exit, exitLp);
        body.addView(footer);

        holder[0] = SheetDialog.show(this, "断开并退出？", body);
        return holder[0];
    }

    private void showHelp() {
        if (openSheet != null && openSheet.isShowing()) {
            openSheet.dismiss();
        }
        LinearLayout body = Ui.column(this);
        TextView text = Ui.text(this,
                "这台手机变成标准蓝牙 HID 设备\n\n"
                        + "1. 打开应用并允许“附近的设备”权限。\n"
                        + "2. 点状态卡或工具栏“连接”，点“允许被发现”。\n"
                        + "3. 在电脑、平板或 Android TV 的系统蓝牙设置中搜索手机，完成配对。\n"
                        + "4. 连接后，主机不需要安装任何软件，键盘和相对鼠标直接可用。\n\n"
                        + "普通模式\n"
                        + "· 轻触键盘/触摸板进入全屏焦点模式，按返回键恢复标题、状态卡和工具栏。\n"
                        + "· 工具栏可开关键盘/触摸板，布局里可把触摸板放到键盘的上/下/左/右。\n"
                        + "· 两个大小滑块分别调整键盘和触摸板比例。\n"
                        + "· 触摸板：单指移动；长按 300ms 后移动为按住左键拖动；双指滚动；双指轻点右键；三指轻点中键。\n"
                        + "· 触摸板下方有左键/中键/右键；中键上滑动进入滚动，滑出按钮也不会中断。\n\n"
                        + "悬浮模式\n"
                        + "· 触控板铺满全屏，浮动控件始终在触摸板上层。\n"
                        + "· 长按控件 = 持续按住该按键；“⚙ 设置”和“⌨ 键盘”控件固定不可删。\n"
                        + "· 在设置里打开“编辑浮动控件”后可拖动；单击控件可命名、改键或删除。\n"
                        + "· “键盘”控件调用系统输入法（ASCII）；“设置”控件直接打开设置面板。\n"
                        + "· 添加控件会先创建一个未绑定键值的空白控件；更改键值时可选单键或组合键。\n"
                        + "· 单键/组合键页使用全屏键盘，键盘右侧有“鼠标”区；组合键页上方 15% 显示可删除的按键卡片。\n\n"
                        + "键盘修饰键\n"
                        + "· 点一次 Shift/Ctrl/Alt/Win 为一次性锁定，点两次持续锁定，点三次释放。\n"
                        + "· “中”键发送 Ctrl+Space，用于切换部分系统输入法。",
                12, Ui.TEXT_DIM, false);
        text.setLineSpacing(Ui.dpf(this, 4), 1f);
        body.addView(text);
        body.addView(Ui.spacer(this, 18));
        TextView close = Ui.button(this, "知道了", true);
        close.setOnClickListener(v -> {
            if (openSheet != null) openSheet.dismiss();
        });
        body.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        openSheet = SheetDialog.show(this, "使用说明", body);
        openSheet.setOnDismissListener(d -> {
            if (openSheet == d) {
                openSheet = null;
            }
        });
    }

    private void showAbout() {
        if (openSheet != null && openSheet.isShowing()) {
            openSheet.dismiss();
        }
        LinearLayout body = Ui.column(this);
        TextView text = Ui.text(this,
                "蓝牙键盘鼠标 v1.3.2\n\n"
                        + "使用 Android BluetoothHidDevice 注册标准 HID 设备，"
                        + "同时提供键盘（Report ID 1，6KRO）和相对鼠标（Report ID 2，5 键 + 滚轮）。\n\n"
                        + "主机端无需安装任何客户端，只需系统蓝牙配对。\n\n"
                        + "设计说明\n"
                        + "· 普通模式参考 io.appground.blek 的分区思路，支持四向布局和比例调整。\n"
                        + "· 悬浮模式的自由摆放交互参考 anland 的 HUD 浮动控件（归一化坐标、编辑模式、单击编辑），针对 HID 场景重写。\n"
                        + "· 项目由 GitHub Actions 自动编译，不包含联网权限。\n\n"
                        + "项目主页：github.com/KDJCPM/Bluetooth-Keyboard-Mouse",
                12, Ui.TEXT_DIM, false);
        text.setLineSpacing(Ui.dpf(this, 4), 1f);
        body.addView(text);
        body.addView(Ui.spacer(this, 18));
        TextView close = Ui.button(this, "关闭", true);
        close.setOnClickListener(v -> {
            if (openSheet != null) openSheet.dismiss();
        });
        body.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        openSheet = SheetDialog.show(this, "关于", body);
        openSheet.setOnDismissListener(d -> {
            if (openSheet == d) {
                openSheet = null;
            }
        });
    }

    private void makeDiscoverable() {
        if (!manager.hasAdvertisePermission()) {
            pendingDiscoverable = true;
            requestBtPermissions();
            Ui.toast(this, "授权“附近的设备”后会自动继续");
            return;
        }
        BluetoothAdapter adapter = manager.getAdapter();
        if (adapter == null) {
            Ui.toast(this, "此设备没有蓝牙适配器");
            return;
        }
        try {
            Intent intent = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
            intent.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300);
            startActivityForResult(intent, REQ_DISCOVERABLE);
        } catch (RuntimeException e) {
            Ui.toast(this, "无法打开可发现模式，请从系统蓝牙设置手动设置");
        }
    }

    private void enableBluetooth() {
        if (!manager.hasConnectPermission()) {
            requestBtPermissions();
            return;
        }
        try {
            startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),
                    REQ_ENABLE_BT);
        } catch (RuntimeException e) {
            openBluetoothSettings();
        }
    }

    private void openBluetoothSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        } catch (RuntimeException e) {
            Ui.toast(this, "无法打开系统蓝牙设置");
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_PERMISSIONS) {
            return;
        }
        manager.start();
        updateStatus();
        if (pendingDiscoverable && manager.hasAdvertisePermission()) {
            pendingDiscoverable = false;
            makeDiscoverable();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_DISCOVERABLE) {
            if (resultCode > 0) {
                Ui.toast(this, "手机将在 " + resultCode + " 秒内可被发现");
            } else {
                Ui.toast(this, "未开启可发现模式");
            }
            manager.start();
        } else if (requestCode == REQ_ENABLE_BT) {
            if (resultCode == RESULT_OK) {
                manager.start();
            }
            updateStatus();
        }
    }

    private interface IntConsumer {
        void accept(int value);
    }

    private static final class ToolButton extends LinearLayout {
        private final TextView icon;
        private final TextView label;

        ToolButton(android.content.Context context, String iconText, String labelText) {
            super(context);
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER);
            setPadding(Ui.dp(context, 4), Ui.dp(context, 5),
                    Ui.dp(context, 4), Ui.dp(context, 5));
            setClickable(true);
            setFocusable(true);
            icon = Ui.text(context, iconText, 18, Ui.MUTED, false);
            icon.setGravity(Gravity.CENTER);
            addView(icon);
            label = Ui.text(context, labelText, 10, Ui.MUTED, true);
            label.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            labelLp.topMargin = Ui.dp(context, 2);
            addView(label, labelLp);
            setActive(false);
        }

        void setActive(boolean active) {
            icon.setTextColor(active ? Ui.PRIMARY : Ui.MUTED);
            label.setTextColor(active ? Ui.PRIMARY : Ui.MUTED);
            setBackground(active
                    ? Ui.ripple(Ui.roundedStroke(getContext(), 0x1F6E8BFF,
                    Ui.PRIMARY, 1, 13), 0x22FFFFFF)
                    : Ui.ripple(Ui.rounded(0x00000000, 13, getContext()),
                    0x18FFFFFF));
        }
    }

    private static final class BackdropView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        BackdropView(android.content.Context context) {
            super(context);
            setLayerType(LAYER_TYPE_HARDWARE, null);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            paint.setShader(new LinearGradient(0, 0, 0, h,
                    0xFF0C1528, 0xFF070B14, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);

            paint.setShader(new RadialGradient(w * 0.88f, h * 0.04f,
                    Math.max(w, h) * 0.64f, 0x2E6E8BFF, 0x006E8BFF,
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(w * 0.88f, h * 0.04f, Math.max(w, h) * 0.64f, paint);

            paint.setShader(new RadialGradient(w * 0.08f, h * 0.9f,
                    Math.max(w, h) * 0.52f, 0x1843D9C5, 0x0043D9C5,
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(w * 0.08f, h * 0.9f, Math.max(w, h) * 0.52f, paint);
            paint.setShader(null);
        }
    }
}
