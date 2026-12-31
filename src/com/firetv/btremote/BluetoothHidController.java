package com.firetv.btremote;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Manages BluetoothHidDevice registration, Fire TV pairing/connection,
 * phone-side discovery helpers, and sequential press/release HID input reports.
 */
public final class BluetoothHidController {

    public interface Listener {
        void onStateChanged(int state, String deviceName, boolean appRegistered);
        void onStatusMessage(String message, boolean isError);
    }

    public static final int STATE_OFF = -1;
    public static final int STATE_DISCONNECTED = BluetoothProfile.STATE_DISCONNECTED;
    public static final int STATE_CONNECTING = BluetoothProfile.STATE_CONNECTING;
    public static final int STATE_CONNECTED = BluetoothProfile.STATE_CONNECTED;

    private final Context appContext;
    private final Listener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService reportExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService callbackExecutor = Executors.newSingleThreadExecutor();

    private BluetoothAdapter adapter;
    private BluetoothHidDevice hidDevice;
    private BluetoothDevice connectedDevice;
    private BluetoothDevice pendingBondDevice;
    private boolean appRegistered = false;
    private int connectionState = STATE_DISCONNECTED;
    private boolean proxyRequested = false;

    private static final byte[] EMPTY_KEYBOARD = new byte[8];
    private static final byte[] EMPTY_CONSUMER = new byte[2];

    public BluetoothHidController(Context context, Listener listener) {
        this.appContext = context.getApplicationContext();
        this.listener = listener;
        BluetoothManager mgr = (BluetoothManager) appContext.getSystemService(Context.BLUETOOTH_SERVICE);
        this.adapter = mgr != null ? mgr.getAdapter() : null;
    }

    public BluetoothAdapter getAdapter() {
        return adapter;
    }

    public boolean isBluetoothSupported() {
        return adapter != null;
    }

    public boolean isBluetoothEnabled() {
        return adapter != null && adapter.isEnabled();
    }

    public boolean isConnected() {
        return appRegistered && hidDevice != null && connectedDevice != null
                && connectionState == STATE_CONNECTED;
    }

    public boolean isAppRegistered() {
        return appRegistered;
    }

    public boolean isDiscoverable() {
        if (adapter == null) return false;
        try {
            return adapter.getScanMode() == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE;
        } catch (SecurityException se) {
            return false;
        }
    }

    public String getLocalDeviceName() {
        if (adapter == null) return "Phone";
        try {
            String name = adapter.getName();
            if (name != null && !name.trim().isEmpty()) {
                return name.trim();
            }
        } catch (SecurityException ignored) {
        }
        return "Phone";
    }

    public void start() {
        if (adapter == null) {
            notifyMessage("Is phone me Bluetooth support nahi hai.", true);
            notifyState(STATE_OFF, null);
            return;
        }
        if (!adapter.isEnabled()) {
            notifyMessage("Pehle Bluetooth ON karo.", true);
            notifyState(STATE_OFF, null);
            return;
        }
        if (hidDevice != null) {
            if (!appRegistered) {
                registerHidApp();
            } else {
                notifyState(connectionState, getDeviceName(connectedDevice));
            }
            return;
        }
        if (proxyRequested) {
            return;
        }
        proxyRequested = true;
        try {
            boolean ok = adapter.getProfileProxy(appContext, serviceListener, BluetoothProfile.HID_DEVICE);
            if (!ok) {
                proxyRequested = false;
                notifyMessage("Bluetooth HID profile is phone par available nahi hai.", true);
                notifyState(STATE_OFF, null);
            }
        } catch (SecurityException se) {
            proxyRequested = false;
            notifyMessage("Bluetooth permission allow karo.", true);
        }
    }

    public void reRegisterHid() {
        if (hidDevice == null) {
            start();
            return;
        }
        try {
            if (appRegistered) {
                hidDevice.unregisterApp();
                appRegistered = false;
            }
        } catch (SecurityException ignored) {
        }
        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                registerHidApp();
            }
        }, 350);
    }

    private void registerHidApp() {
        if (hidDevice == null) return;
        try {
            BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings(
                    "Fire TV Remote",
                    "Bluetooth Keyboard Remote for Fire TV",
                    "FireTV BT Remote",
                    BluetoothHidDevice.SUBCLASS1_KEYBOARD,
                    HidDescriptors.DESCRIPTOR
            );
            boolean sent = hidDevice.registerApp(sdp, null, null, callbackExecutor, hidCallback);
            if (!sent) {
                notifyMessage("HID register failed. Bluetooth OFF/ON karke app dobara kholo.", true);
            }
        } catch (SecurityException se) {
            notifyMessage("Bluetooth permission missing hai.", true);
        }
    }

    public boolean startDiscovery() {
        if (adapter == null || !adapter.isEnabled()) return false;
        try {
            if (adapter.isDiscovering()) {
                adapter.cancelDiscovery();
            }
            return adapter.startDiscovery();
        } catch (SecurityException se) {
            notifyMessage("Nearby devices (BLUETOOTH_SCAN) permission allow karo.", true);
            return false;
        }
    }

    public void cancelDiscovery() {
        if (adapter == null) return;
        try {
            if (adapter.isDiscovering()) {
                adapter.cancelDiscovery();
            }
        } catch (SecurityException ignored) {
        }
    }

    public void pairAndConnect(BluetoothDevice device) {
        if (device == null) return;
        cancelDiscovery();
        try {
            int bondState = device.getBondState();
            if (bondState == BluetoothDevice.BOND_BONDED) {
                connectTo(device);
                return;
            }
            pendingBondDevice = device;
            notifyState(STATE_CONNECTING, getDeviceName(device));
            boolean started = device.createBond();
            if (started) {
                notifyMessage("Pairing request bheji: " + getDeviceName(device) + " — TV/Phone par Pair dabao!", false);
            } else {
                pendingBondDevice = null;
                notifyMessage("Pair request start nahi hui. BT Settings se pair karo.", true);
                notifyState(STATE_DISCONNECTED, null);
            }
        } catch (SecurityException se) {
            pendingBondDevice = null;
            notifyMessage("Bluetooth permission allow karo.", true);
        }
    }

    public void handleBondStateChanged(BluetoothDevice device, int bondState) {
        if (device == null) return;
        if (pendingBondDevice == null || !device.getAddress().equals(pendingBondDevice.getAddress())) {
            return;
        }
        if (bondState == BluetoothDevice.BOND_BONDED) {
            pendingBondDevice = null;
            notifyMessage("Paired! Connecting to " + getDeviceName(device) + "...", false);
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    connectTo(device);
                }
            }, 600);
        } else if (bondState == BluetoothDevice.BOND_NONE) {
            pendingBondDevice = null;
            notifyMessage("Pairing fail ya cancel ho gayi.", true);
            notifyState(STATE_DISCONNECTED, null);
        }
    }

    public List<BluetoothDevice> getPairedDevices() {
        List<BluetoothDevice> list = new ArrayList<>();
        if (adapter == null || !adapter.isEnabled()) return list;
        try {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded != null) {
                list.addAll(bonded);
            }
        } catch (SecurityException se) {
            notifyMessage("Bluetooth permission allow karo.", true);
        }
        return list;
    }

    public void connectTo(BluetoothDevice device) {
        if (device == null) return;
        cancelDiscovery();
        if (hidDevice == null || !appRegistered) {
            notifyMessage("HID service ready nahi hai — Bluetooth ON karke retry karo.", true);
            start();
            return;
        }
        try {
            notifyState(STATE_CONNECTING, getDeviceName(device));
            boolean ok = hidDevice.connect(device);
            if (!ok) {
                notifyMessage("Connect request fail hui. TV par Bluetooth check karo.", true);
                notifyState(STATE_DISCONNECTED, null);
            }
        } catch (SecurityException se) {
            notifyMessage("Bluetooth connect permission allow karo.", true);
        }
    }

    public void disconnect() {
        if (hidDevice == null || connectedDevice == null) return;
        try {
            hidDevice.disconnect(connectedDevice);
        } catch (SecurityException ignored) {
        }
    }

    public void sendKeyboardKey(final byte modifier, final byte keycode) {
        if (!isConnected()) {
            notifyMessage("Pehle Fire TV ko Bluetooth se pair / connect karo.", true);
            return;
        }
        final BluetoothDevice target = connectedDevice;
        reportExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    byte[] down = new byte[] { modifier, 0, keycode, 0, 0, 0, 0, 0 };
                    hidDevice.sendReport(target, HidDescriptors.REPORT_ID_KEYBOARD, down);
                    sleepQuiet(26);
                    hidDevice.sendReport(target, HidDescriptors.REPORT_ID_KEYBOARD, EMPTY_KEYBOARD);
                    sleepQuiet(18);
                } catch (SecurityException se) {
                    notifyMessage("Bluetooth permission revoked.", true);
                }
            }
        });
    }

    public void sendConsumerKey(final int usage) {
        if (!isConnected()) {
            notifyMessage("Pehle Fire TV ko Bluetooth se pair / connect karo.", true);
            return;
        }
        final BluetoothDevice target = connectedDevice;
        reportExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    byte[] down = new byte[] {
                            (byte) (usage & 0xFF),
                            (byte) ((usage >> 8) & 0xFF)
                    };
                    hidDevice.sendReport(target, HidDescriptors.REPORT_ID_CONSUMER, down);
                    sleepQuiet(30);
                    hidDevice.sendReport(target, HidDescriptors.REPORT_ID_CONSUMER, EMPTY_CONSUMER);
                    sleepQuiet(20);
                } catch (SecurityException se) {
                    notifyMessage("Bluetooth permission revoked.", true);
                }
            }
        });
    }

    public void sendText(final String text, final boolean pressEnter) {
        if (!isConnected()) {
            notifyMessage("Pehle Fire TV ko Bluetooth se pair / connect karo.", true);
            return;
        }
        if (text == null || text.isEmpty()) return;
        final BluetoothDevice target = connectedDevice;
        reportExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    int limit = Math.min(text.length(), 200);
                    for (int i = 0; i < limit; i++) {
                        byte[] pair = HidDescriptors.charToKeyboardReport(text.charAt(i));
                        if (pair == null) continue;
                        byte[] down = new byte[] { pair[0], 0, pair[1], 0, 0, 0, 0, 0 };
                        hidDevice.sendReport(target, HidDescriptors.REPORT_ID_KEYBOARD, down);
                        sleepQuiet(20);
                        hidDevice.sendReport(target, HidDescriptors.REPORT_ID_KEYBOARD, EMPTY_KEYBOARD);
                        sleepQuiet(16);
                    }
                    if (pressEnter) {
                        byte[] enter = new byte[] { 0, 0, HidDescriptors.KEY_ENTER, 0, 0, 0, 0, 0 };
                        hidDevice.sendReport(target, HidDescriptors.REPORT_ID_KEYBOARD, enter);
                        sleepQuiet(26);
                        hidDevice.sendReport(target, HidDescriptors.REPORT_ID_KEYBOARD, EMPTY_KEYBOARD);
                    }
                } catch (SecurityException se) {
                    notifyMessage("Bluetooth permission revoked.", true);
                }
            }
        });
    }

    public void release() {
        cancelDiscovery();
        try {
            if (hidDevice != null) {
                if (appRegistered) {
                    hidDevice.unregisterApp();
                }
                if (adapter != null) {
                    adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hidDevice);
                }
            }
        } catch (SecurityException ignored) {
        } catch (IllegalArgumentException ignored) {
        }
        hidDevice = null;
        connectedDevice = null;
        pendingBondDevice = null;
        appRegistered = false;
        proxyRequested = false;
        reportExecutor.shutdownNow();
        callbackExecutor.shutdownNow();
    }

    public String getDeviceName(BluetoothDevice device) {
        if (device == null) return null;
        try {
            String name = device.getName();
            if (name != null && !name.trim().isEmpty()) {
                return name.trim();
            }
            return device.getAddress();
        } catch (SecurityException se) {
            return "Fire TV";
        }
    }

    private void sleepQuiet(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    private void notifyState(final int state, final String name) {
        connectionState = state;
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                listener.onStateChanged(state, name, appRegistered);
            }
        });
    }

    private void notifyMessage(final String message, final boolean isError) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                listener.onStatusMessage(message, isError);
            }
        });
    }

    private final BluetoothProfile.ServiceListener serviceListener = new BluetoothProfile.ServiceListener() {
        @Override
        public void onServiceConnected(int profile, BluetoothProfile proxy) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hidDevice = (BluetoothHidDevice) proxy;
                proxyRequested = false;
                registerHidApp();
            }
        }

        @Override
        public void onServiceDisconnected(int profile) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hidDevice = null;
                connectedDevice = null;
                appRegistered = false;
                proxyRequested = false;
                notifyState(STATE_DISCONNECTED, null);
            }
        }
    };

    private final BluetoothHidDevice.Callback hidCallback = new BluetoothHidDevice.Callback() {
        @Override
        public void onAppStatusChanged(BluetoothDevice pluggedDevice, boolean registered) {
            appRegistered = registered;
            if (registered) {
                if (pluggedDevice != null) {
                    connectedDevice = pluggedDevice;
                    notifyState(STATE_CONNECTED, getDeviceName(pluggedDevice));
                    notifyMessage("Connected: " + getDeviceName(pluggedDevice), false);
                } else {
                    notifyState(STATE_DISCONNECTED, null);
                }
            } else {
                connectedDevice = null;
                notifyState(STATE_DISCONNECTED, null);
            }
        }

        @Override
        public void onConnectionStateChanged(BluetoothDevice device, int state) {
            if (state == BluetoothProfile.STATE_CONNECTED) {
                connectedDevice = device;
                notifyState(STATE_CONNECTED, getDeviceName(device));
                notifyMessage("Connected to " + getDeviceName(device), false);
            } else if (state == BluetoothProfile.STATE_CONNECTING) {
                notifyState(STATE_CONNECTING, getDeviceName(device));
            } else {
                if (connectedDevice != null && device != null
                        && connectedDevice.getAddress().equals(device.getAddress())) {
                    connectedDevice = null;
                }
                notifyState(STATE_DISCONNECTED, null);
            }
        }
    };
}
