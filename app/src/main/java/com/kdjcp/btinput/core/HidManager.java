package com.kdjcp.btinput.core;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Owns the Android BluetoothHidDevice profile registration and the active host
 * connection.  The instance is application scoped so switching between the
 * normal and floating activities does not drop the Bluetooth link.
 */
public final class HidManager {

    public enum State {
        UNSUPPORTED,
        PERMISSION,
        BT_OFF,
        STARTING,
        IDLE,
        READY,
        CONNECTING,
        CONNECTED,
        ERROR
    }

    public interface Listener {
        void onHidStateChanged();
    }

    /**
     * Report descriptor: a boot-style 6KRO keyboard (report ID 1) plus a
     * five-button relative mouse with wheel (report ID 2).  Both collections
     * live in one HID interface, which is what SUBCLASS1_COMBO advertises.
     */
    private static final byte[] REPORT_DESCRIPTOR = hexToBytes(
            // Keyboard: boot-style 6KRO, report ID 1
            "05 01 09 06 A1 01 85 01 05 07 19 E0 29 E7 15 00 25 01 "
                    + "75 01 95 08 81 02 95 01 75 08 81 01 95 06 75 08 "
                    + "15 00 25 65 05 07 19 00 29 65 81 00 05 08 19 01 "
                    + "29 05 95 05 75 01 91 02 95 01 75 03 91 01 C0 "
                    // Mouse: five buttons, relative X/Y + wheel, report ID 2
                    + "05 01 09 02 A1 01 85 02 09 01 A1 00 05 09 19 01 "
                    + "29 05 15 00 25 01 95 05 75 01 81 02 95 01 75 03 "
                    + "81 01 05 01 09 30 09 31 09 38 15 81 25 7F 75 08 "
                    + "95 03 81 06 C0 C0");

    private static byte[] hexToBytes(String hex) {
        String[] parts = hex.trim().split("\\s+");
        byte[] result = new byte[parts.length];
        for (int i = 0; i < parts.length; i++) {
            result[i] = (byte) Integer.parseInt(parts[i], 16);
        }
        return result;
    }

    private static HidManager instance;

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

    private BluetoothAdapter adapter;
    private BluetoothHidDevice hidDevice;
    private BluetoothDevice connectedDevice;
    private boolean registered;
    private boolean registrationPending;
    private boolean profileRequestPending;
    private boolean receiverRegistered;
    private State state = State.IDLE;
    private String errorMessage = "";

    private final BroadcastReceiver adapterReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!BluetoothAdapter.ACTION_STATE_CHANGED.equals(intent.getAction())) {
                return;
            }
            int adapterState = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE,
                    BluetoothAdapter.ERROR);
            if (adapterState == BluetoothAdapter.STATE_OFF) {
                closeProfileProxy();
                connectedDevice = null;
                registered = false;
                registrationPending = false;
                state = State.BT_OFF;
                notifyListeners();
            } else if (adapterState == BluetoothAdapter.STATE_ON) {
                state = State.IDLE;
                start();
            }
        }
    };

    private final BluetoothProfile.ServiceListener serviceListener =
            new BluetoothProfile.ServiceListener() {
                @Override
                public void onServiceConnected(int profile, BluetoothProfile proxy) {
                    profileRequestPending = false;
                    if (profile != BluetoothProfile.HID_DEVICE) {
                        return;
                    }
                    if (!(proxy instanceof BluetoothHidDevice)) {
                        fail("设备不支持蓝牙 HID Device 配置文件");
                        return;
                    }
                    hidDevice = (BluetoothHidDevice) proxy;
                    registerApp();
                }

                @Override
                public void onServiceDisconnected(int profile) {
                    if (profile != BluetoothProfile.HID_DEVICE) {
                        return;
                    }
                    profileRequestPending = false;
                    hidDevice = null;
                    registered = false;
                    registrationPending = false;
                    connectedDevice = null;
                    if (state != State.BT_OFF) {
                        state = State.IDLE;
                    }
                    notifyListeners();
                }
            };

    private final BluetoothHidDevice.Callback deviceCallback = new BluetoothHidDevice.Callback() {
        @Override
        public void onAppStatusChanged(BluetoothDevice pluggedDevice, boolean isRegistered) {
            registrationPending = false;
            registered = isRegistered;
            if (!isRegistered) {
                connectedDevice = null;
                state = State.IDLE;
            } else if (pluggedDevice != null) {
                connectedDevice = pluggedDevice;
                state = State.CONNECTED;
            } else if (connectedDevice == null) {
                state = State.READY;
            }
            notifyListeners();
        }

        @Override
        public void onConnectionStateChanged(BluetoothDevice device, int newState) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                connectedDevice = device;
                state = State.CONNECTED;
            } else if (newState == BluetoothProfile.STATE_CONNECTING) {
                state = State.CONNECTING;
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                if (connectedDevice == null || connectedDevice.equals(device)) {
                    connectedDevice = null;
                }
                state = State.READY;
            }
            notifyListeners();
        }

        @Override
        public void onGetReport(BluetoothDevice device, byte type, byte id, int bufferSize) {
            if (hidDevice == null) {
                return;
            }
            int reportId = id & 0xFF;
            byte[] report;
            if (reportId == 1) {
                report = new byte[8];
            } else if (reportId == 2) {
                report = new byte[4];
            } else {
                report = new byte[Math.max(1, bufferSize)];
            }
            try {
                hidDevice.replyReport(device, type, id, report);
            } catch (SecurityException | IllegalArgumentException ignored) {
                // Host went away; connection callback will update the UI.
            }
        }

        @Override
        public void onSetReport(BluetoothDevice device, byte type, byte id, byte[] data) {
            if (hidDevice == null) {
                return;
            }
            try {
                hidDevice.replyReport(device, type, id,
                        data == null ? new byte[0] : data);
            } catch (SecurityException | IllegalArgumentException ignored) {
                // Nothing to do.
            }
        }

        @Override
        public void onSetProtocol(BluetoothDevice device, byte protocol) {
            // Boot/report protocol is handled by the report IDs in the descriptor.
        }

        @Override
        public void onInterruptData(BluetoothDevice device, byte reportId, byte[] data) {
            // The host has no output channel other than keyboard LEDs.
        }

        @Override
        public void onVirtualCableUnplug(BluetoothDevice device) {
            if (connectedDevice != null && connectedDevice.equals(device)) {
                connectedDevice = null;
            }
            if (state == State.CONNECTED || state == State.CONNECTING) {
                state = State.READY;
            }
            notifyListeners();
        }
    };

    private HidManager(Context context) {
        appContext = context.getApplicationContext();
    }

    public static synchronized HidManager get(Context context) {
        if (instance == null) {
            instance = new HidManager(context);
        }
        return instance;
    }

    public void addListener(Listener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    private void notifyListeners() {
        mainHandler.post(() -> {
            for (Listener listener : listeners) {
                try {
                    listener.onHidStateChanged();
                } catch (RuntimeException ignored) {
                    // A destroyed activity must not break the profile callbacks.
                }
            }
        });
    }

    public void start() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            state = State.UNSUPPORTED;
            notifyListeners();
            return;
        }
        if (!hasConnectPermission()) {
            state = State.PERMISSION;
            notifyListeners();
            return;
        }
        if (!hasBluetoothFeature()) {
            state = State.UNSUPPORTED;
            notifyListeners();
            return;
        }
        adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            state = State.UNSUPPORTED;
            notifyListeners();
            return;
        }
        registerAdapterReceiver();
        try {
            if (!adapter.isEnabled()) {
                state = State.BT_OFF;
                notifyListeners();
                return;
            }
        } catch (SecurityException e) {
            state = State.PERMISSION;
            notifyListeners();
            return;
        }
        if (hidDevice != null) {
            if (!registered && !registrationPending) {
                registerApp();
            } else {
                notifyListeners();
            }
            return;
        }
        if (profileRequestPending) {
            return;
        }
        state = State.STARTING;
        notifyListeners();
        profileRequestPending = true;
        boolean requested;
        try {
            requested = adapter.getProfileProxy(appContext, serviceListener,
                    BluetoothProfile.HID_DEVICE);
        } catch (SecurityException e) {
            requested = false;
        }
        if (!requested) {
            profileRequestPending = false;
            fail("无法连接 Android 的 HID Device 配置服务");
        }
    }

    private void registerApp() {
        if (hidDevice == null || registrationPending || registered) {
            return;
        }
        state = State.STARTING;
        registrationPending = true;
        notifyListeners();
        BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings(
                "Bluetooth Keyboard & Mouse",
                "Android Bluetooth HID keyboard and relative mouse",
                "KDJCPM",
                BluetoothHidDevice.SUBCLASS1_COMBO,
                REPORT_DESCRIPTOR);
        try {
            boolean ok = hidDevice.registerApp(sdp, null, null,
                    appContext.getMainExecutor(), deviceCallback);
            if (!ok) {
                registrationPending = false;
                fail("HID 设备注册失败，请关闭再打开蓝牙后重试");
            }
        } catch (SecurityException e) {
            registrationPending = false;
            state = State.PERMISSION;
            notifyListeners();
        } catch (RuntimeException e) {
            registrationPending = false;
            fail("HID 设备注册异常：" + e.getClass().getSimpleName());
        }
    }

    private boolean hasBluetoothFeature() {
        return appContext.getPackageManager().hasSystemFeature(
                PackageManager.FEATURE_BLUETOOTH);
    }

    public boolean hasConnectPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true;
        }
        return appContext.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED;
    }

    public boolean hasAdvertisePermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true;
        }
        return appContext.checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void registerAdapterReceiver() {
        if (receiverRegistered) {
            return;
        }
        IntentFilter filter = new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(adapterReceiver, filter,
                        Context.RECEIVER_NOT_EXPORTED);
            } else {
                appContext.registerReceiver(adapterReceiver, filter);
            }
            receiverRegistered = true;
        } catch (RuntimeException ignored) {
            // Registration is best effort; start() still works.
        }
    }

    private void closeProfileProxy() {
        if (adapter != null && hidDevice != null) {
            try {
                adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hidDevice);
            } catch (RuntimeException ignored) {
                // Adapter may already be off.
            }
        }
        hidDevice = null;
        profileRequestPending = false;
    }

    public void shutdown() {
        if (hidDevice != null) {
            try {
                hidDevice.unregisterApp();
            } catch (RuntimeException ignored) {
                // Best effort.
            }
        }
        closeProfileProxy();
        registered = false;
        registrationPending = false;
        connectedDevice = null;
        state = State.IDLE;
        if (receiverRegistered) {
            try {
                appContext.unregisterReceiver(adapterReceiver);
            } catch (RuntimeException ignored) {
                // Already unregistered.
            }
            receiverRegistered = false;
        }
        notifyListeners();
    }

    private void fail(String message) {
        errorMessage = message == null ? "" : message;
        state = State.ERROR;
        notifyListeners();
    }

    public State getState() {
        return state;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public boolean isRegistered() {
        return registered;
    }

    public boolean isConnected() {
        return state == State.CONNECTED && connectedDevice != null;
    }

    public String getConnectedDeviceName() {
        if (connectedDevice == null) {
            return "";
        }
        try {
            String name = connectedDevice.getName();
            if (name != null && !name.trim().isEmpty()) {
                return name;
            }
            return connectedDevice.getAddress();
        } catch (SecurityException e) {
            return "已连接的主机";
        }
    }

    public boolean isConnectedTo(BluetoothDevice device) {
        return connectedDevice != null && connectedDevice.equals(device);
    }

    public List<BluetoothDevice> getBondedDevices() {
        if (!hasConnectPermission()) {
            return Collections.emptyList();
        }
        BluetoothAdapter local = adapter != null ? adapter : BluetoothAdapter.getDefaultAdapter();
        if (local == null) {
            return Collections.emptyList();
        }
        try {
            List<BluetoothDevice> devices = new ArrayList<>(local.getBondedDevices());
            devices.sort(new Comparator<BluetoothDevice>() {
                @Override
                public int compare(BluetoothDevice first, BluetoothDevice second) {
                    return nameOf(first).compareToIgnoreCase(nameOf(second));
                }

                private String nameOf(BluetoothDevice device) {
                    try {
                        String name = device.getName();
                        return name == null ? device.getAddress() : name;
                    } catch (SecurityException e) {
                        return "";
                    }
                }
            });
            return devices;
        } catch (SecurityException e) {
            return Collections.emptyList();
        }
    }

    public boolean connect(BluetoothDevice device) {
        if (hidDevice == null || !registered || device == null) {
            return false;
        }
        try {
            boolean ok = hidDevice.connect(device);
            if (ok) {
                state = State.CONNECTING;
                notifyListeners();
            }
            return ok;
        } catch (SecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    public void disconnect() {
        if (hidDevice == null || connectedDevice == null) {
            return;
        }
        try {
            hidDevice.disconnect(connectedDevice);
        } catch (SecurityException | IllegalArgumentException ignored) {
            // Nothing else to do.
        }
    }

    public boolean sendReport(int reportId, byte[] data) {
        if (!registered || connectedDevice == null || hidDevice == null) {
            return false;
        }
        try {
            return hidDevice.sendReport(connectedDevice, reportId, data);
        } catch (SecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    public BluetoothAdapter getAdapter() {
        if (adapter == null) {
            adapter = BluetoothAdapter.getDefaultAdapter();
        }
        return adapter;
    }
}
