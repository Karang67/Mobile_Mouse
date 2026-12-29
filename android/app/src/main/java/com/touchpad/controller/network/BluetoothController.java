package com.touchpad.controller.network;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothSocket;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import android.os.PowerManager;

import com.google.gson.Gson;
import com.touchpad.controller.model.KeyboardEventPacket;
import com.touchpad.controller.model.MediaEventPacket;
import com.touchpad.controller.model.MouseEventPacket;
import com.touchpad.controller.model.PresentationEventPacket;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

@SuppressLint("MissingPermission")
public class BluetoothController {
    private static final String TAG = "BluetoothController";
    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static BluetoothController instance;

    public interface BluetoothListener {
        void onBluetoothConnected(String deviceName, boolean isHid);
        void onBluetoothDisconnected();
        void onBluetoothStateChanged(String state);
    }

    public interface TypingCallback {
        void onProgress(int current, int total, double cps, long remainingMs);
        void onStatusChanged(String status);
        void onCompleted();
        void onStopped();
        void onError(String message);
    }

    private final Context appContext;
    private final BluetoothAdapter bluetoothAdapter;
    private BluetoothHidDevice hidDevice;
    private BluetoothDevice connectedDevice;
    private BluetoothDevice lastConnectedDevice;
    private BluetoothDevice pendingConnectDevice;
    private BluetoothSocket rfcommSocket;
    private OutputStream rfcommOutputStream;
    private final List<BluetoothListener> listeners = new CopyOnWriteArrayList<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Gson gson = new Gson();
    private Runnable connectRetryRunnable;

    private boolean isHidRegistered = false;
    private boolean isConnected = false;
    private byte currentMouseButtonMask = 0;

    private boolean autoReconnectEnabled = false;
    private boolean keepAliveEnabled = false;
    private PowerManager.WakeLock wakeLock;
    private final Handler keepAliveHandler = new Handler(Looper.getMainLooper());
    private Runnable keepAliveRunnable;

    // Streaming Typer Engine Fields
    private volatile boolean isTypingActive = false;
    private volatile boolean isTypingPaused = false;
    private volatile int typingCurrentIndex = 0;
    private volatile String typingCurrentText = "";
    private volatile int typingTargetCps = 20;
    private volatile boolean typingHumanVariation = false;
    private final Object typingPauseLock = new Object();
    private TypingCallback currentTypingCallback;
    private Thread typingThread;

    // Standard Composite HID Descriptor: Mouse (Report ID 1) + Keyboard (Report ID 2) + Media Consumer Control (Report ID 3)
    private static final byte[] HID_REPORT_DESCRIPTOR = new byte[]{
            // 1. Mouse (Report ID 1)
            (byte) 0x05, (byte) 0x01,       // USAGE_PAGE (Generic Desktop)
            (byte) 0x09, (byte) 0x02,       // USAGE (Mouse)
            (byte) 0xa1, (byte) 0x01,       // COLLECTION (Application)
            (byte) 0x85, (byte) 0x01,       //   REPORT_ID (1)
            (byte) 0x09, (byte) 0x01,       //   USAGE (Pointer)
            (byte) 0xa1, (byte) 0x00,       //   COLLECTION (Physical)
            (byte) 0x05, (byte) 0x09,       //     USAGE_PAGE (Button)
            (byte) 0x19, (byte) 0x01,       //     USAGE_MINIMUM (Button 1)
            (byte) 0x29, (byte) 0x03,       //     USAGE_MAXIMUM (Button 3)
            (byte) 0x15, (byte) 0x00,       //     LOGICAL_MINIMUM (0)
            (byte) 0x25, (byte) 0x01,       //     LOGICAL_MAXIMUM (1)
            (byte) 0x95, (byte) 0x03,       //     REPORT_COUNT (3)
            (byte) 0x75, (byte) 0x01,       //     REPORT_SIZE (1)
            (byte) 0x81, (byte) 0x02,       //     INPUT (Data,Var,Abs)
            (byte) 0x95, (byte) 0x01,       //     REPORT_COUNT (1)
            (byte) 0x75, (byte) 0x05,       //     REPORT_SIZE (5)
            (byte) 0x81, (byte) 0x03,       //     INPUT (Cnst,Var,Abs)
            (byte) 0x05, (byte) 0x01,       //     USAGE_PAGE (Generic Desktop)
            (byte) 0x09, (byte) 0x30,       //     USAGE (X)
            (byte) 0x09, (byte) 0x31,       //     USAGE (Y)
            (byte) 0x09, (byte) 0x38,       //     USAGE (Wheel)
            (byte) 0x15, (byte) 0x81,       //     LOGICAL_MINIMUM (-127)
            (byte) 0x25, (byte) 0x7f,       //     LOGICAL_MAXIMUM (127)
            (byte) 0x75, (byte) 0x08,       //     REPORT_SIZE (8)
            (byte) 0x95, (byte) 0x03,       //     REPORT_COUNT (3)
            (byte) 0x81, (byte) 0x06,       //     INPUT (Data,Var,Rel)
            (byte) 0xc0,                    //   END_COLLECTION
            (byte) 0xc0,                    // END_COLLECTION

            // 2. Keyboard (Report ID 2)
            (byte) 0x05, (byte) 0x01,       // USAGE_PAGE (Generic Desktop)
            (byte) 0x09, (byte) 0x06,       // USAGE (Keyboard)
            (byte) 0xa1, (byte) 0x01,       // COLLECTION (Application)
            (byte) 0x85, (byte) 0x02,       //   REPORT_ID (2)
            (byte) 0x05, (byte) 0x07,       //   USAGE_PAGE (Keyboard)
            (byte) 0x19, (byte) 0xe0,       //   USAGE_MINIMUM (Keyboard LeftControl)
            (byte) 0x29, (byte) 0xe7,       //   USAGE_MAXIMUM (Keyboard Right GUI)
            (byte) 0x15, (byte) 0x00,       //   LOGICAL_MINIMUM (0)
            (byte) 0x25, (byte) 0x01,       //   LOGICAL_MAXIMUM (1)
            (byte) 0x75, (byte) 0x01,       //   REPORT_SIZE (1)
            (byte) 0x95, (byte) 0x08,       //   REPORT_COUNT (8)
            (byte) 0x81, (byte) 0x02,       //   INPUT (Data,Var,Abs)
            (byte) 0x95, (byte) 0x01,       //   REPORT_COUNT (1)
            (byte) 0x75, (byte) 0x08,       //   REPORT_SIZE (8)
            (byte) 0x81, (byte) 0x03,       //   INPUT (Cnst,Var,Abs)
            (byte) 0x95, (byte) 0x06,       //   REPORT_COUNT (6)
            (byte) 0x75, (byte) 0x08,       //   REPORT_SIZE (8)
            (byte) 0x15, (byte) 0x00,       //   LOGICAL_MINIMUM (0)
            (byte) 0x25, (byte) 0x65,       //   LOGICAL_MAXIMUM (101)
            (byte) 0x05, (byte) 0x07,       //   USAGE_PAGE (Keyboard)
            (byte) 0x19, (byte) 0x00,       //   USAGE_MINIMUM (Reserved)
            (byte) 0x29, (byte) 0x65,       //   USAGE_MAXIMUM (Keyboard Application)
            (byte) 0x81, (byte) 0x00,       //   INPUT (Data,Ary,Abs)
            (byte) 0xc0,                    // END_COLLECTION

            // 3. Consumer Control / Media (Report ID 3)
            (byte) 0x05, (byte) 0x0c,       // USAGE_PAGE (Consumer Devices)
            (byte) 0x09, (byte) 0x01,       // USAGE (Consumer Control)
            (byte) 0xa1, (byte) 0x01,       // COLLECTION (Application)
            (byte) 0x85, (byte) 0x03,       //   REPORT_ID (3)
            (byte) 0x15, (byte) 0x00,       //   LOGICAL_MINIMUM (0)
            (byte) 0x26, (byte) 0xff, (byte) 0x03, // LOGICAL_MAXIMUM (1023)
            (byte) 0x19, (byte) 0x00,       //   USAGE_MINIMUM (0)
            (byte) 0x2a, (byte) 0xff, (byte) 0x03, // USAGE_MAXIMUM (1023)
            (byte) 0x75, (byte) 0x10,       //   REPORT_SIZE (16)
            (byte) 0x95, (byte) 0x01,       //   REPORT_COUNT (1)
            (byte) 0x81, (byte) 0x00,       //   INPUT (Data,Ary,Abs)
            (byte) 0xc0                     // END_COLLECTION
    };

    private volatile boolean userInitiatedDisconnect = false;
    private Runnable autoReconnectRunnable;
    private boolean receiverRegistered = false;

    private BluetoothController(Context context) {
        this.appContext = context != null ? context.getApplicationContext() : null;
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        initProfileProxy();
        registerBluetoothReceiver();
    }

    public static synchronized BluetoothController getInstance(Context context) {
        if (instance == null) {
            instance = new BluetoothController(context);
        }
        return instance;
    }

    public void addListener(BluetoothListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(BluetoothListener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    public void setListener(BluetoothListener listener) {
        addListener(listener);
    }

    private void notifyConnected(String deviceName, boolean isHid) {
        mainHandler.post(() -> {
            for (BluetoothListener l : listeners) {
                try {
                    l.onBluetoothConnected(deviceName, isHid);
                } catch (Exception e) {
                    Log.e(TAG, "Error in onBluetoothConnected: " + e.getMessage());
                }
            }
        });
    }

    private void notifyDisconnected() {
        mainHandler.post(() -> {
            for (BluetoothListener l : listeners) {
                try {
                    l.onBluetoothDisconnected();
                } catch (Exception e) {
                    Log.e(TAG, "Error in onBluetoothDisconnected: " + e.getMessage());
                }
            }
        });
    }

    private void notifyStateChanged(String state) {
        mainHandler.post(() -> {
            for (BluetoothListener l : listeners) {
                try {
                    l.onBluetoothStateChanged(state);
                } catch (Exception e) {
                    Log.e(TAG, "Error in onBluetoothStateChanged: " + e.getMessage());
                }
            }
        });
    }

    public BluetoothDevice getLastConnectedDevice() {
        return lastConnectedDevice;
    }

    public boolean isBluetoothSupported() {
        return bluetoothAdapter != null;
    }

    public boolean isBluetoothEnabled() {
        return bluetoothAdapter != null && bluetoothAdapter.isEnabled();
    }

    public boolean isConnected() {
        return isConnected;
    }

    public String getConnectedDeviceName() {
        if (connectedDevice != null) {
            String name = connectedDevice.getName();
            return (name != null && !name.trim().isEmpty()) ? name : connectedDevice.getAddress();
        }
        return null;
    }

    public boolean isHidRegistered() {
        return isHidRegistered;
    }

    public boolean isKeepAliveEnabled() {
        return keepAliveEnabled;
    }

    public boolean isAutoReconnectEnabled() {
        return autoReconnectEnabled;
    }

    public void setAutoReconnect(boolean enabled) {
        this.autoReconnectEnabled = enabled;
    }

    public void initProfileProxy() {
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled() || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return;
        if (hidDevice != null) {
            if (!isHidRegistered) {
                registerHidApp();
            }
            return;
        }

        try {
            bluetoothAdapter.getProfileProxy(appContext, new BluetoothProfile.ServiceListener() {
                @Override
                public void onServiceConnected(int profile, BluetoothProfile proxy) {
                    if (profile == BluetoothProfile.HID_DEVICE) {
                        hidDevice = (BluetoothHidDevice) proxy;
                        Log.d(TAG, "HID Device Profile Proxy connected");
                        registerHidApp();
                    }
                }

                @Override
                public void onServiceDisconnected(int profile) {
                    if (profile == BluetoothProfile.HID_DEVICE) {
                        Log.d(TAG, "HID Device Profile Proxy disconnected");
                        hidDevice = null;
                        isHidRegistered = false;
                    }
                }
            }, BluetoothProfile.HID_DEVICE);
        } catch (Exception e) {
            Log.e(TAG, "Error getting profile proxy: " + e.getMessage());
        }
    }

    private void registerBluetoothReceiver() {
        if (appContext == null || receiverRegistered) return;
        try {
            IntentFilter filter = new IntentFilter();
            filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
            filter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
            appContext.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    String action = intent.getAction();
                    if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(action)) {
                        int state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR);
                        if (state == BluetoothAdapter.STATE_ON) {
                            Log.d(TAG, "Bluetooth turned ON: re-initializing profile proxy");
                            initProfileProxy();
                        } else if (state == BluetoothAdapter.STATE_TURNING_OFF || state == BluetoothAdapter.STATE_OFF) {
                            disconnect(false);
                        }
                    } else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(action)) {
                        int bondState = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE);
                        if (bondState == BluetoothDevice.BOND_BONDED) {
                            Log.d(TAG, "Device bonded");
                            notifyStateChanged("New device paired");
                        }
                    }
                }
            }, filter);
            receiverRegistered = true;
        } catch (Exception e) {
            Log.e(TAG, "Failed to register Bluetooth receiver: " + e.getMessage());
        }
    }

    public void forceResetHidRegistration(Runnable onComplete) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || hidDevice == null) {
            if (onComplete != null) onComplete.run();
            return;
        }
        try {
            Log.d(TAG, "forceResetHidRegistration: unregistering App...");
            hidDevice.unregisterApp();
        } catch (Exception ignored) {}
        isHidRegistered = false;

        mainHandler.postDelayed(() -> {
            registerHidApp();
            if (onComplete != null) {
                mainHandler.postDelayed(onComplete, 400);
            }
        }, 350);
    }

    public void reRegisterHidApp() {
        forceResetHidRegistration(null);
    }

    public void makeDiscoverable(Context context, int durationSeconds) {
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled()) return;
        try {
            Intent intent = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
            intent.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, Math.max(30, Math.min(300, durationSeconds)));
            if (!(context instanceof android.app.Activity)) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "makeDiscoverable error: " + e.getMessage());
        }
    }

    public void openBluetoothSettings(Context context) {
        try {
            Intent intent = new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS);
            if (!(context instanceof android.app.Activity)) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "openBluetoothSettings error: " + e.getMessage());
        }
    }

    private void handleAutoReconnect() {
        if (!autoReconnectEnabled || lastConnectedDevice == null || userInitiatedDisconnect) return;
        cancelAutoReconnect();
        autoReconnectRunnable = () -> {
            if (autoReconnectEnabled && !isConnected && !userInitiatedDisconnect && lastConnectedDevice != null) {
                Log.d(TAG, "Attempting auto-reconnect to: " + lastConnectedDevice.getName());
                connectToDevice(lastConnectedDevice);
            }
        };
        mainHandler.postDelayed(autoReconnectRunnable, 3000);
    }

    private void cancelAutoReconnect() {
        if (autoReconnectRunnable != null) {
            mainHandler.removeCallbacks(autoReconnectRunnable);
            autoReconnectRunnable = null;
        }
    }

    public void setKeepConnectionAlive(boolean enabled) {
        this.keepAliveEnabled = enabled;
        if (enabled) {
            if (wakeLock == null && appContext != null) {
                try {
                    PowerManager pm = (PowerManager) appContext.getSystemService(Context.POWER_SERVICE);
                    if (pm != null) {
                        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Touchpad:BluetoothKeepAlive");
                        wakeLock.acquire(12 * 60 * 60 * 1000L);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "WakeLock error: " + e.getMessage());
                }
            }
            startKeepAliveHeartbeat();
        } else {
            stopKeepAliveHeartbeat();
            if (wakeLock != null && wakeLock.isHeld()) {
                try {
                    wakeLock.release();
                } catch (Exception ignored) {}
                wakeLock = null;
            }
        }
    }

    private void startKeepAliveHeartbeat() {
        stopKeepAliveHeartbeat();
        keepAliveRunnable = new Runnable() {
            @Override
            public void run() {
                if (keepAliveEnabled && isConnected) {
                    if (hidDevice != null && connectedDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        try {
                            sendHidKeyboardReport((byte) 0, (byte) 0);
                        } catch (Exception ignored) {}
                    }
                }
                if (keepAliveEnabled) {
                    keepAliveHandler.postDelayed(this, 15000);
                }
            }
        };
        keepAliveHandler.postDelayed(keepAliveRunnable, 15000);
    }

    private void stopKeepAliveHeartbeat() {
        if (keepAliveRunnable != null) {
            keepAliveHandler.removeCallbacks(keepAliveRunnable);
            keepAliveRunnable = null;
        }
    }

    public List<BluetoothDevice> getPairedDevices() {
        List<BluetoothDevice> list = new ArrayList<>();
        if (bluetoothAdapter != null) {
            Set<BluetoothDevice> bonded = bluetoothAdapter.getBondedDevices();
            if (bonded != null) {
                list.addAll(bonded);
            }
        }
        return list;
    }

    private void registerHidApp() {
        if (hidDevice == null || isHidRegistered || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return;

        BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings(
                "Touchpad Remote",
                "Android Bluetooth Mouse & Keyboard",
                "Touchpad Corp",
                BluetoothHidDevice.SUBCLASS1_COMBO,
                HID_REPORT_DESCRIPTOR
        );

        try {
            boolean regSuccess = hidDevice.registerApp(sdp, null, null, Executors.newSingleThreadExecutor(), new BluetoothHidDevice.Callback() {
                @Override
                public void onAppStatusChanged(BluetoothDevice pluggedDevice, boolean registered) {
                    isHidRegistered = registered;
                    Log.d(TAG, "HID App registered: " + registered + ", pluggedDevice: " + pluggedDevice);
                    if (registered) {
                        BluetoothDevice pending = pendingConnectDevice;
                        pendingConnectDevice = null;
                        if (pending != null && !isConnected) {
                            Log.d(TAG, "Registration ready; executing pending connect to " + pending.getName());
                            mainHandler.postDelayed(() -> doConnect(pending, 1), 300);
                        } else if (pluggedDevice != null) {
                            cancelAutoReconnect();
                            cancelConnectRetry();
                            connectedDevice = pluggedDevice;
                            lastConnectedDevice = pluggedDevice;
                            isConnected = true;
                            notifyConnected(pluggedDevice.getName(), true);
                        }
                    }
                }

                @Override
                public void onConnectionStateChanged(BluetoothDevice device, int state) {
                    Log.d(TAG, "onConnectionStateChanged device=" + (device != null ? device.getName() : "null") + " state=" + state);
                    if (state == BluetoothProfile.STATE_CONNECTED) {
                        cancelAutoReconnect();
                        cancelConnectRetry();
                        userInitiatedDisconnect = false;
                        connectedDevice = device;
                        lastConnectedDevice = device;
                        isConnected = true;
                        notifyConnected(device != null ? device.getName() : "Host Device", true);
                    } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                        boolean wasCurrent = (connectedDevice != null && device != null && device.equals(connectedDevice)) || isConnected;
                        if (wasCurrent || connectedDevice == null) {
                            connectedDevice = null;
                            isConnected = false;
                            notifyDisconnected();
                            if (!userInitiatedDisconnect) {
                                handleAutoReconnect();
                            }
                        }
                    } else if (state == BluetoothProfile.STATE_CONNECTING) {
                        notifyStateChanged("Connecting...");
                    } else if (state == BluetoothProfile.STATE_DISCONNECTING) {
                        notifyStateChanged("Disconnecting...");
                    }
                }

                @Override
                public void onGetReport(BluetoothDevice device, byte type, byte id, int bufferSize) {
                    if (hidDevice == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return;
                    byte[] data;
                    if (id == 1) { // Mouse report
                        data = new byte[]{0, 0, 0, 0};
                    } else if (id == 2) { // Keyboard report
                        data = new byte[]{0, 0, 0, 0, 0, 0, 0, 0};
                    } else if (id == 3) { // Media report
                        data = new byte[]{0, 0};
                    } else {
                        hidDevice.reportError(device, BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ);
                        return;
                    }
                    hidDevice.replyReport(device, type, id, data);
                }

                @Override
                public void onSetReport(BluetoothDevice device, byte type, byte id, byte[] data) {
                    if (hidDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        hidDevice.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS);
                    }
                }

                @Override
                public void onSetProtocol(BluetoothDevice device, byte protocol) {
                    if (hidDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        hidDevice.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS);
                    }
                }

                @Override
                public void onVirtualCableUnplug(BluetoothDevice device) {
                    disconnect(false);
                }
            });
            Log.d(TAG, "registerApp call returned: " + regSuccess);
        } catch (Exception e) {
            Log.e(TAG, "registerApp error: " + e.getMessage());
        }
    }

    private void cancelConnectRetry() {
        if (connectRetryRunnable != null) {
            mainHandler.removeCallbacks(connectRetryRunnable);
            connectRetryRunnable = null;
        }
    }

    public void connectToDevice(BluetoothDevice device) {
        if (device == null) return;
        userInitiatedDisconnect = false;
        cancelAutoReconnect();
        cancelConnectRetry();
        lastConnectedDevice = device;

        String name = device.getName();
        notifyStateChanged("Connecting to " + (name != null ? name : "device") + "...");

        // Check if there is an active connection to another device
        boolean hasOtherActive = false;
        if (isConnected && connectedDevice != null && !connectedDevice.equals(device)) {
            hasOtherActive = true;
        }
        if (hidDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                List<BluetoothDevice> connected = hidDevice.getConnectedDevices();
                if (connected != null) {
                    for (BluetoothDevice d : connected) {
                        if (!d.equals(device)) {
                            hasOtherActive = true;
                            try { hidDevice.disconnect(d); } catch (Exception ignored) {}
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        if (hasOtherActive) {
            Log.d(TAG, "Active different device detected. Disconnecting other device cleanly before switching...");
            disconnect(false);
            mainHandler.postDelayed(() -> doConnect(device, 1), 600);
        } else {
            doConnect(device, 1);
        }
    }

    private void doConnect(BluetoothDevice device, int attempt) {
        if (device == null) return;
        cancelConnectRetry();
        lastConnectedDevice = device;

        if (isConnected && connectedDevice != null && connectedDevice.equals(device)) {
            Log.d(TAG, "Already connected to " + device.getName());
            notifyConnected(device.getName(), true);
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (hidDevice == null) {
                Log.d(TAG, "hidDevice is null. Initializing profile proxy and queuing connection...");
                pendingConnectDevice = device;
                initProfileProxy();
                notifyStateChanged("Initializing Bluetooth HID Profile...");
                connectRetryRunnable = () -> {
                    if (!isConnected && attempt <= 3) {
                        doConnect(device, attempt + 1);
                    }
                };
                mainHandler.postDelayed(connectRetryRunnable, 2000);
                return;
            }

            if (!isHidRegistered) {
                Log.d(TAG, "HID app not registered yet. Registering and queuing connection...");
                pendingConnectDevice = device;
                registerHidApp();
                notifyStateChanged("Registering HID Service...");
                connectRetryRunnable = () -> {
                    if (!isConnected && attempt <= 3) {
                        doConnect(device, attempt + 1);
                    }
                };
                mainHandler.postDelayed(connectRetryRunnable, 1500);
                return;
            }

            try {
                Log.d(TAG, "Attempting hidDevice.connect to " + device.getName() + " [attempt " + attempt + "]");
                boolean success = hidDevice.connect(device);
                Log.d(TAG, "hidDevice.connect returned: " + success);

                if (success) {
                    notifyStateChanged("Connecting to " + (device.getName() != null ? device.getName() : "Host") + "...");
                    connectRetryRunnable = () -> {
                        if (!isConnected && attempt < 3) {
                            Log.d(TAG, "Watchdog timeout on attempt " + attempt + ", retrying connection...");
                            doConnect(device, attempt + 1);
                        } else if (!isConnected) {
                            notifyStateChanged("Ready. You can also tap Connect on your PC's Bluetooth.");
                        }
                    };
                    mainHandler.postDelayed(connectRetryRunnable, 4500);
                    return;
                } else {
                    // hidDevice.connect returned false (stack teardown or busy)
                    if (attempt == 1) {
                        notifyStateChanged("Re-opening Bluetooth channel (retrying)...");
                        connectRetryRunnable = () -> doConnect(device, 2);
                        mainHandler.postDelayed(connectRetryRunnable, 800);
                    } else if (attempt == 2) {
                        notifyStateChanged("Resetting Bluetooth HID channel...");
                        forceResetHidRegistration(() -> {
                            connectRetryRunnable = () -> doConnect(device, 3);
                            mainHandler.postDelayed(connectRetryRunnable, 500);
                        });
                    } else {
                        notifyStateChanged("Ready. Tap Connect on your PC or tap device to retry.");
                    }
                    return;
                }
            } catch (Exception e) {
                Log.e(TAG, "hidDevice.connect exception: " + e.getMessage());
            }
            return;
        }

        // RFCOMM socket fallback (Legacy Android < Pie)
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                if (rfcommSocket != null) {
                    try { rfcommSocket.close(); } catch (Exception ignored) {}
                }
                rfcommSocket = device.createRfcommSocketToServiceRecord(SPP_UUID);
                rfcommSocket.connect();
                rfcommOutputStream = rfcommSocket.getOutputStream();
                connectedDevice = device;
                lastConnectedDevice = device;
                isConnected = true;
                notifyConnected(device.getName(), false);
            } catch (Exception e) {
                Log.e(TAG, "RFCOMM connect failed: " + e.getMessage());
                disconnect(false);
                notifyStateChanged("Connection failed");
            }
        });
    }

    public void disconnect() {
        disconnect(true);
    }

    public void disconnect(boolean userInitiated) {
        this.userInitiatedDisconnect = userInitiated;
        cancelAutoReconnect();
        cancelConnectRetry();
        pendingConnectDevice = null;

        if (hidDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                List<BluetoothDevice> connected = hidDevice.getConnectedDevices();
                if (connected != null && !connected.isEmpty()) {
                    for (BluetoothDevice dev : connected) {
                        try {
                            hidDevice.disconnect(dev);
                        } catch (Exception ignored) {}
                    }
                } else if (connectedDevice != null) {
                    hidDevice.disconnect(connectedDevice);
                }
            } catch (Exception e) {
                Log.e(TAG, "hidDevice disconnect error: " + e.getMessage());
            }
        }
        if (rfcommSocket != null) {
            try {
                rfcommSocket.close();
            } catch (Exception ignored) {}
            rfcommSocket = null;
            rfcommOutputStream = null;
        }
        isConnected = false;
        connectedDevice = null;
        notifyDisconnected();
    }

    // Direct Mouse dispatch over Bluetooth HID or RFCOMM
    public void sendMouseEvent(MouseEventPacket packet) {
        if (!isConnected) return;

        if (hidDevice != null && connectedDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            String type = packet.getType();
            byte dx = 0;
            byte dy = 0;
            byte wheel = 0;

            if ("move".equals(type)) {
                dx = (byte) Math.max(-127, Math.min(127, packet.getDx() != null ? packet.getDx() : 0));
                dy = (byte) Math.max(-127, Math.min(127, packet.getDy() != null ? packet.getDy() : 0));
                sendHidMouseReport(currentMouseButtonMask, dx, dy, (byte) 0);
            } else if ("click".equals(type)) {
                byte mask = getButtonMask(packet.getButton());
                sendHidMouseReport(mask, (byte) 0, (byte) 0, (byte) 0);
                mainHandler.postDelayed(() -> sendHidMouseReport((byte) 0, (byte) 0, (byte) 0, (byte) 0), 20);
            } else if ("doubleClick".equals(type)) {
                sendHidMouseReport((byte) 0x01, (byte) 0, (byte) 0, (byte) 0);
                mainHandler.postDelayed(() -> {
                    sendHidMouseReport((byte) 0x00, (byte) 0, (byte) 0, (byte) 0);
                    mainHandler.postDelayed(() -> {
                        sendHidMouseReport((byte) 0x01, (byte) 0, (byte) 0, (byte) 0);
                        mainHandler.postDelayed(() -> sendHidMouseReport((byte) 0x00, (byte) 0, (byte) 0, (byte) 0), 20);
                    }, 40);
                }, 20);
            } else if ("buttonDown".equals(type)) {
                currentMouseButtonMask |= getButtonMask(packet.getButton());
                sendHidMouseReport(currentMouseButtonMask, (byte) 0, (byte) 0, (byte) 0);
            } else if ("buttonUp".equals(type)) {
                currentMouseButtonMask &= ~getButtonMask(packet.getButton());
                sendHidMouseReport(currentMouseButtonMask, (byte) 0, (byte) 0, (byte) 0);
            } else if ("scroll".equals(type)) {
                wheel = (byte) Math.max(-127, Math.min(127, packet.getDy() != null ? packet.getDy() : 0));
                sendHidMouseReport(currentMouseButtonMask, (byte) 0, (byte) 0, wheel);
            }
        } else if (rfcommOutputStream != null) {
            try {
                String json = gson.toJson(packet) + "\n";
                rfcommOutputStream.write(json.getBytes());
            } catch (Exception ignored) {}
        }
    }

    public void sendKeyboardEvent(KeyboardEventPacket packet) {
        if (!isConnected) return;

        if (hidDevice != null && connectedDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            String type = packet.getType();
            if ("keyTap".equals(type)) {
                sendHidKeyTap(packet.getKey());
            } else if ("keyDown".equals(type)) {
                byte[] info = resolveKeyToHid(packet.getKey());
                sendHidKeyboardReport(info[0], info[1]);
            } else if ("keyUp".equals(type)) {
                sendHidKeyboardReport((byte) 0, (byte) 0);
            } else if ("typeText".equals(type)) {
                sendHidTypeText(packet.getText());
            } else if ("shortcut".equals(type)) {
                sendHidShortcut(packet.getKeys());
            }
        } else if (rfcommOutputStream != null) {
            try {
                String json = gson.toJson(packet) + "\n";
                rfcommOutputStream.write(json.getBytes());
            } catch (Exception ignored) {}
        }
    }

    public void sendMediaEvent(MediaEventPacket packet) {
        if (!isConnected) return;

        if (hidDevice != null && connectedDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            int usage = 0;
            String action = packet.getAction();
            if ("volume_up".equals(action)) {
                usage = 0x00E9;
                sendHidKeyTap("up");
            } else if ("volume_down".equals(action)) {
                usage = 0x00EA;
                sendHidKeyTap("down");
            } else if ("mute".equals(action)) {
                usage = 0x00E2;
                sendHidKeyTap("m");
            } else if ("play_pause".equals(action)) {
                usage = 0x00CD;
                sendHidKeyTap("space");
            } else if ("next".equals(action)) {
                usage = 0x00B5;
                sendHidShortcut(new String[]{"shift", "n"});
            } else if ("prev".equals(action)) {
                usage = 0x00B6;
                sendHidShortcut(new String[]{"shift", "p"});
            } else if ("stop".equals(action)) {
                usage = 0x00B7;
                sendHidKeyTap("k");
            }

            if (usage != 0) {
                byte low = (byte) (usage & 0xFF);
                byte high = (byte) ((usage >> 8) & 0xFF);
                boolean sent = sendHidConsumerReport(low, high);
                Log.d(TAG, "sendMediaEvent: " + action + " (0x" + Integer.toHexString(usage) + ") sent=" + sent);
                mainHandler.postDelayed(() -> sendHidConsumerReport((byte) 0, (byte) 0), 50);
            }
        } else if (rfcommOutputStream != null) {
            try {
                String json = gson.toJson(packet) + "\n";
                rfcommOutputStream.write(json.getBytes());
            } catch (Exception ignored) {}
        }
    }

    public void sendPresentationEvent(PresentationEventPacket packet) {
        if (!isConnected) return;

        if (hidDevice != null && connectedDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            String action = packet.getAction();
            if ("next".equals(action)) {
                sendHidKeyTap("right");
            } else if ("prev".equals(action)) {
                sendHidKeyTap("left");
            } else if ("fullscreen".equals(action)) {
                sendHidKeyTap("f5");
            } else if ("exit".equals(action)) {
                sendHidKeyTap("esc");
            } else if ("blank".equals(action)) {
                sendHidKeyTap("b");
            } else if ("white".equals(action)) {
                sendHidKeyTap("w");
            }
        } else if (rfcommOutputStream != null) {
            try {
                String json = gson.toJson(packet) + "\n";
                rfcommOutputStream.write(json.getBytes());
            } catch (Exception ignored) {}
        }
    }

    private void sendHidMouseReport(byte buttons, byte dx, byte dy, byte wheel) {
        if (hidDevice != null && connectedDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            byte[] report = new byte[]{buttons, dx, dy, wheel};
            hidDevice.sendReport(connectedDevice, 1, report);
        }
    }

    private void sendHidKeyboardReport(byte modifier, byte keyCode) {
        if (hidDevice != null && connectedDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            byte[] report = new byte[]{modifier, 0, keyCode, 0, 0, 0, 0, 0};
            hidDevice.sendReport(connectedDevice, 2, report);
        }
    }

    private boolean sendHidConsumerReport(byte low, byte high) {
        if (hidDevice != null && connectedDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            byte[] report = new byte[]{low, high};
            return hidDevice.sendReport(connectedDevice, 3, report);
        }
        return false;
    }

    private void sendHidKeyTap(String key) {
        byte[] info = resolveKeyToHid(key);
        sendHidKeyboardReport(info[0], info[1]);
        mainHandler.postDelayed(() -> sendHidKeyboardReport((byte) 0, (byte) 0), 25);
    }

    private void sendHidShortcut(String[] keys) {
        if (keys == null || keys.length == 0) return;
        byte modifier = 0;
        byte keyCode = 0;

        for (String k : keys) {
            if (k == null) continue;
            String lower = k.toLowerCase().trim();
            if ("ctrl".equals(lower) || "control".equals(lower)) modifier |= 0x01;
            else if ("shift".equals(lower)) modifier |= 0x02;
            else if ("alt".equals(lower)) modifier |= 0x04;
            else if ("win".equals(lower) || "cmd".equals(lower) || "meta".equals(lower)) modifier |= 0x08;
            else {
                byte[] res = resolveKeyToHid(lower);
                modifier |= res[0];
                keyCode = res[1];
            }
        }

        sendHidKeyboardReport(modifier, keyCode);
        mainHandler.postDelayed(() -> sendHidKeyboardReport((byte) 0, (byte) 0), 35);
    }

    private void sendHidTypeText(String text) {
        if (text == null || text.isEmpty()) return;
        Executors.newSingleThreadExecutor().execute(() -> {
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                byte[] hid = charToHid(c);
                if (hid != null) {
                    sendHidKeyboardReport(hid[0], hid[1]);
                    try { Thread.sleep(15); } catch (Exception ignored) {}
                    sendHidKeyboardReport((byte) 0, (byte) 0);
                    try { Thread.sleep(15); } catch (Exception ignored) {}
                }
            }
        });
    }

    public void unlockLaptop(String pin, Runnable onDone) {
        if (!isConnected) return;
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                // 1. Wake screen / dismiss lock screen image
                sendHidKeyTap("space");
                Thread.sleep(500);

                // 2. Type PIN or Password
                if (pin != null && !pin.isEmpty()) {
                    for (int i = 0; i < pin.length(); i++) {
                        char c = pin.charAt(i);
                        byte[] hid = charToHid(c);
                        if (hid != null) {
                            sendHidKeyboardReport(hid[0], hid[1]);
                            Thread.sleep(20);
                            sendHidKeyboardReport((byte) 0, (byte) 0);
                            Thread.sleep(20);
                        }
                    }
                }

                Thread.sleep(200);
                // 3. Press Enter to submit
                sendHidKeyTap("enter");

                if (onDone != null) {
                    mainHandler.post(onDone);
                }
            } catch (Exception e) {
                Log.e(TAG, "unlockLaptop error: " + e.getMessage());
            }
        });
    }

    // --- STREAMING AUTO-TYPER ENGINE ---

    public synchronized void startTypingStream(String text, int cps, boolean humanVariation, TypingCallback callback) {
        if (text == null || text.isEmpty()) {
            if (callback != null) callback.onError("No text provided to type.");
            return;
        }

        stopTypingStream();

        this.typingCurrentText = text;
        this.typingCurrentIndex = 0;
        this.typingTargetCps = Math.max(1, Math.min(100, cps));
        this.typingHumanVariation = humanVariation;
        this.currentTypingCallback = callback;
        this.isTypingActive = true;
        this.isTypingPaused = false;

        if (callback != null) {
            callback.onStatusChanged("TYPING");
        }

        typingThread = new Thread(() -> {
            final int total = typingCurrentText.length();
            while (isTypingActive && typingCurrentIndex < total) {
                synchronized (typingPauseLock) {
                    while (isTypingPaused && isTypingActive) {
                        try {
                            typingPauseLock.wait();
                        } catch (InterruptedException e) {
                            if (!isTypingActive) break;
                        }
                    }
                }

                if (!isTypingActive) break;

                char c = typingCurrentText.charAt(typingCurrentIndex);

                // Send character via Bluetooth HID or fallback to WebSocket
                if (hidDevice != null && connectedDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    byte[] hid = charToHid(c);
                    if (hid != null) {
                        sendHidKeyboardReport(hid[0], hid[1]);
                    }
                } else if (rfcommOutputStream != null) {
                    sendKeyboardEvent(KeyboardEventPacket.typeText(String.valueOf(c)));
                } else {
                    WebSocketManager ws = WebSocketManager.getInstance();
                    if (ws.isConnected()) {
                        ws.sendKeyboardEvent(KeyboardEventPacket.typeText(String.valueOf(c)));
                    }
                }

                double baseDelayMs = 1000.0 / Math.max(1.0, (double) typingTargetCps);
                long delayMs;
                if (typingHumanVariation) {
                    double jitterPercent = ((Math.random() * 20.0) - 10.0) / 100.0;
                    delayMs = Math.max(5, Math.round(baseDelayMs * (1.0 + jitterPercent)));
                } else {
                    delayMs = Math.max(5, Math.round(baseDelayMs));
                }

                long keyPressHoldMs = Math.min(15, Math.max(2, delayMs / 3));
                try {
                    Thread.sleep(keyPressHoldMs);
                } catch (InterruptedException ignored) {}

                if (hidDevice != null && connectedDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    sendHidKeyboardReport((byte) 0, (byte) 0);
                }

                long remainingDelayMs = Math.max(1, delayMs - keyPressHoldMs);
                try {
                    Thread.sleep(remainingDelayMs);
                } catch (InterruptedException ignored) {}

                typingCurrentIndex++;
                final int current = typingCurrentIndex;
                final int remaining = total - current;
                final double speedCps = typingTargetCps;
                final long remainingMs = (long) ((remaining / Math.max(1.0, speedCps)) * 1000.0);

                mainHandler.post(() -> {
                    if (currentTypingCallback != null) {
                        currentTypingCallback.onProgress(current, total, speedCps, remainingMs);
                    }
                });
            }

            boolean wasCompleted = isTypingActive && (typingCurrentIndex >= total);
            isTypingActive = false;
            isTypingPaused = false;

            try {
                sendHidKeyboardReport((byte) 0, (byte) 0);
            } catch (Exception ignored) {}

            mainHandler.post(() -> {
                if (currentTypingCallback != null) {
                    if (wasCompleted) {
                        currentTypingCallback.onStatusChanged("COMPLETED");
                        currentTypingCallback.onCompleted();
                    } else {
                        currentTypingCallback.onStatusChanged("IDLE");
                        currentTypingCallback.onStopped();
                    }
                }
            });
        }, "BluetoothTyperThread");

        typingThread.start();
    }

    public void pauseTypingStream() {
        if (!isTypingActive || isTypingPaused) return;
        isTypingPaused = true;
        try {
            sendHidKeyboardReport((byte) 0, (byte) 0);
        } catch (Exception ignored) {}
        mainHandler.post(() -> {
            if (currentTypingCallback != null) {
                currentTypingCallback.onStatusChanged("PAUSED");
            }
        });
    }

    public void resumeTypingStream() {
        if (!isTypingActive || !isTypingPaused) return;
        isTypingPaused = false;
        synchronized (typingPauseLock) {
            typingPauseLock.notifyAll();
        }
        mainHandler.post(() -> {
            if (currentTypingCallback != null) {
                currentTypingCallback.onStatusChanged("TYPING");
            }
        });
    }

    public void stopTypingStream() {
        isTypingActive = false;
        isTypingPaused = false;
        synchronized (typingPauseLock) {
            typingPauseLock.notifyAll();
        }
        if (typingThread != null) {
            typingThread.interrupt();
            typingThread = null;
        }
        try {
            sendHidKeyboardReport((byte) 0, (byte) 0);
        } catch (Exception ignored) {}
        mainHandler.post(() -> {
            if (currentTypingCallback != null) {
                currentTypingCallback.onStatusChanged("IDLE");
                currentTypingCallback.onStopped();
            }
        });
    }

    public void emergencyStopAll() {
        isTypingActive = false;
        isTypingPaused = false;
        synchronized (typingPauseLock) {
            typingPauseLock.notifyAll();
        }
        if (typingThread != null) {
            typingThread.interrupt();
            typingThread = null;
        }
        try {
            sendHidKeyboardReport((byte) 0, (byte) 0);
            sendHidMouseReport((byte) 0, (byte) 0, (byte) 0, (byte) 0);
            sendHidConsumerReport((byte) 0, (byte) 0);
        } catch (Exception ignored) {}

        try {
            WebSocketManager ws = WebSocketManager.getInstance();
            if (ws.isConnected()) {
                ws.sendKeyboardEvent(KeyboardEventPacket.keyTap("esc"));
            }
        } catch (Exception ignored) {}

        mainHandler.post(() -> {
            if (currentTypingCallback != null) {
                currentTypingCallback.onStatusChanged("IDLE");
                currentTypingCallback.onStopped();
            }
        });
    }

    public void setTypingCps(int cps) {
        this.typingTargetCps = Math.max(1, Math.min(100, cps));
    }

    public void setHumanVariation(boolean variation) {
        this.typingHumanVariation = variation;
    }

    public boolean isTypingActive() {
        return isTypingActive;
    }

    public boolean isTypingPaused() {
        return isTypingPaused;
    }

    public int getTypingCurrentIndex() {
        return typingCurrentIndex;
    }

    private byte[] resolveKeyToHid(String key) {
        if (key == null || key.isEmpty()) return new byte[]{0, 0};
        String k = key.toLowerCase().trim();

        // Modifiers standalone tap
        if ("ctrl".equals(k) || "control".equals(k)) return new byte[]{0x01, 0};
        if ("shift".equals(k)) return new byte[]{0x02, 0};
        if ("alt".equals(k)) return new byte[]{0x04, 0};
        if ("win".equals(k) || "cmd".equals(k) || "meta".equals(k)) return new byte[]{0x08, 0};

        // Navigation & Special keys
        if ("enter".equals(k) || "return".equals(k)) return new byte[]{0, 0x28};
        if ("esc".equals(k) || "escape".equals(k)) return new byte[]{0, 0x29};
        if ("backspace".equals(k)) return new byte[]{0, 0x2a};
        if ("tab".equals(k)) return new byte[]{0, 0x2b};
        if ("space".equals(k)) return new byte[]{0, 0x2c};
        if ("delete".equals(k) || "del".equals(k)) return new byte[]{0, 0x4c};
        if ("right".equals(k)) return new byte[]{0, 0x4f};
        if ("left".equals(k)) return new byte[]{0, 0x50};
        if ("down".equals(k)) return new byte[]{0, 0x51};
        if ("up".equals(k)) return new byte[]{0, 0x52};

        // Function keys
        if ("f1".equals(k)) return new byte[]{0, 0x3a};
        if ("f2".equals(k)) return new byte[]{0, 0x3b};
        if ("f3".equals(k)) return new byte[]{0, 0x3c};
        if ("f4".equals(k)) return new byte[]{0, 0x3d};
        if ("f5".equals(k)) return new byte[]{0, 0x3e};
        if ("f6".equals(k)) return new byte[]{0, 0x3f};
        if ("f7".equals(k)) return new byte[]{0, 0x40};
        if ("f8".equals(k)) return new byte[]{0, 0x41};
        if ("f9".equals(k)) return new byte[]{0, 0x42};
        if ("f10".equals(k)) return new byte[]{0, 0x43};
        if ("f11".equals(k)) return new byte[]{0, 0x44};
        if ("f12".equals(k)) return new byte[]{0, 0x45};

        if (k.length() == 1) {
            return charToHid(k.charAt(0));
        }

        return new byte[]{0, 0};
    }

    private byte[] charToHid(char c) {
        // [0]: Modifier (0x02 = Shift), [1]: HID Usage Code
        if (c >= 'a' && c <= 'z') {
            return new byte[]{0, (byte) (0x04 + (c - 'a'))};
        }
        if (c >= 'A' && c <= 'Z') {
            return new byte[]{0x02, (byte) (0x04 + (c - 'A'))};
        }
        if (c >= '1' && c <= '9') {
            return new byte[]{0, (byte) (0x1e + (c - '1'))};
        }
        if (c == '0') return new byte[]{0, 0x27};
        if (c == '\n' || c == '\r') return new byte[]{0, 0x28};
        if (c == '\t') return new byte[]{0, 0x2b};
        if (c == ' ') return new byte[]{0, 0x2c};
        if (c == '-') return new byte[]{0, 0x2d};
        if (c == '_') return new byte[]{0x02, 0x2d};
        if (c == '=') return new byte[]{0, 0x2e};
        if (c == '+') return new byte[]{0x02, 0x2e};
        if (c == '[') return new byte[]{0, 0x2f};
        if (c == '{') return new byte[]{0x02, 0x2f};
        if (c == ']') return new byte[]{0, 0x30};
        if (c == '}') return new byte[]{0x02, 0x30};
        if (c == '\\') return new byte[]{0, 0x31};
        if (c == '|') return new byte[]{0x02, 0x31};
        if (c == ';') return new byte[]{0, 0x33};
        if (c == ':') return new byte[]{0x02, 0x33};
        if (c == '\'') return new byte[]{0, 0x34};
        if (c == '"') return new byte[]{0x02, 0x34};
        if (c == '`') return new byte[]{0, 0x35};
        if (c == '~') return new byte[]{0x02, 0x35};
        if (c == ',') return new byte[]{0, 0x36};
        if (c == '<') return new byte[]{0x02, 0x36};
        if (c == '.') return new byte[]{0, 0x37};
        if (c == '>') return new byte[]{0x02, 0x37};
        if (c == '/') return new byte[]{0, 0x38};
        if (c == '?') return new byte[]{0x02, 0x38};
        if (c == '!') return new byte[]{0x02, 0x1e};
        if (c == '@') return new byte[]{0x02, 0x1f};
        if (c == '#') return new byte[]{0x02, 0x20};
        if (c == '$') return new byte[]{0x02, 0x21};
        if (c == '%') return new byte[]{0x02, 0x22};
        if (c == '^') return new byte[]{0x02, 0x23};
        if (c == '&') return new byte[]{0x02, 0x24};
        if (c == '*') return new byte[]{0x02, 0x25};
        if (c == '(') return new byte[]{0x02, 0x26};
        if (c == ')') return new byte[]{0x02, 0x27};

        return new byte[]{0, 0};
    }

    private byte getButtonMask(String button) {
        if ("right".equalsIgnoreCase(button)) return 0x02;
        if ("middle".equalsIgnoreCase(button)) return 0x04;
        return 0x01; // Left button
    }
}
