package com.firetv.btremote;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity implements BluetoothHidController.Listener {

    private static final int REQ_BT_PERMS = 1001;
    private static final int REQ_ENABLE_BT = 1002;
    private static final int REQ_DISCOVERABLE = 1003;

    private BluetoothHidController bt;
    private final Handler repeatHandler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm:ss", Locale.US);

    private View statusDot;
    private TextView statusText;
    private TextView liveDiag;
    private TextView activityLabel;
    private TextView activityTime;
    private LinearLayout keyboardDrawer;
    private EditText textInput;

    // Live scan state
    private final List<BluetoothDevice> foundDevices = new ArrayList<>();
    private final Set<String> foundAddresses = new HashSet<>();
    private ArrayAdapter<String> scanAdapter;
    private AlertDialog scanDialog;
    private boolean receiverRegistered = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_main);

        statusDot = findViewById(R.id.status_dot);
        statusText = findViewById(R.id.status_text);
        liveDiag = findViewById(R.id.live_diag);
        activityLabel = findViewById(R.id.activity_label);
        activityTime = findViewById(R.id.activity_time);
        keyboardDrawer = findViewById(R.id.keyboard_drawer);
        textInput = findViewById(R.id.text_input);

        bt = new BluetoothHidController(this, this);

        registerBtReceiver();
        wireButtons();
        ensurePermissionsAndStart();
        updateLiveDiag();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hasBtPermissions() && bt.isBluetoothEnabled()) {
            bt.start();
        }
        updateLiveDiag();
    }

    @Override
    protected void onDestroy() {
        repeatHandler.removeCallbacksAndMessages(null);
        dismissScanDialog();
        if (receiverRegistered) {
            try {
                unregisterReceiver(btReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            receiverRegistered = false;
        }
        if (bt != null) {
            bt.release();
        }
        super.onDestroy();
    }

    private void registerBtReceiver() {
        if (receiverRegistered) return;
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothDevice.ACTION_FOUND);
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        filter.addAction(BluetoothAdapter.ACTION_SCAN_MODE_CHANGED);
        filter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(btReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(btReceiver, filter);
        }
        receiverRegistered = true;
    }

    private boolean hasBtPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED;
        }
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void ensurePermissionsAndStart() {
        if (!hasBtPermissions()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                requestPermissions(new String[] {
                        Manifest.permission.BLUETOOTH_CONNECT,
                        Manifest.permission.BLUETOOTH_ADVERTISE,
                        Manifest.permission.BLUETOOTH_SCAN
                }, REQ_BT_PERMS);
            } else {
                requestPermissions(new String[] {
                        Manifest.permission.ACCESS_FINE_LOCATION
                }, REQ_BT_PERMS);
            }
            return;
        }
        if (!bt.isBluetoothSupported()) {
            setActivity("NO BLUETOOTH HARDWARE");
            return;
        }
        if (!bt.isBluetoothEnabled()) {
            try {
                startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), REQ_ENABLE_BT);
            } catch (SecurityException se) {
                toast("Bluetooth settings se ON karo.");
            }
            return;
        }
        bt.start();
        updateLiveDiag();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == REQ_BT_PERMS) {
            if (hasBtPermissions()) {
                ensurePermissionsAndStart();
            } else {
                toast("Nearby Devices / Bluetooth permission Allow karo.");
                setActivity("PERMISSION NEEDED");
            }
            updateLiveDiag();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_ENABLE_BT) {
            if (resultCode == RESULT_OK) {
                bt.start();
            } else {
                toast("Bluetooth ON karo remote chalane ke liye.");
                setActivity("BLUETOOTH OFF");
            }
        } else if (requestCode == REQ_DISCOVERABLE) {
            if (resultCode > 0) {
                String myName = bt.getLocalDeviceName();
                setActivity("VISIBLE: " + myName + " (" + resultCode + "s)");
                toast("Fire TV par '" + myName + "' ya 'Fire TV Remote' dekho!");
            } else {
                setActivity("VISIBILITY CANCELLED");
                toast("Allow dabao taaki phone visible ho.");
            }
        }
        updateLiveDiag();
    }

    private void wireButtons() {
        findViewById(R.id.btn_status_pill).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                haptic(v);
                showConnectionDialog();
            }
        });

        findViewById(R.id.btn_scan).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                haptic(v);
                startScanDialog();
            }
        });

        findViewById(R.id.btn_discover).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                haptic(v);
                requestDiscoverable();
            }
        });

        findViewById(R.id.btn_keyboard).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                haptic(v);
                boolean show = keyboardDrawer.getVisibility() != View.VISIBLE;
                keyboardDrawer.setVisibility(show ? View.VISIBLE : View.GONE);
                if (show) {
                    textInput.requestFocus();
                }
            }
        });

        bindRepeatKeyboardKey(R.id.btn_up, HidDescriptors.KEY_UP, "UP");
        bindRepeatKeyboardKey(R.id.btn_down, HidDescriptors.KEY_DOWN, "DOWN");
        bindRepeatKeyboardKey(R.id.btn_left, HidDescriptors.KEY_LEFT, "LEFT");
        bindRepeatKeyboardKey(R.id.btn_right, HidDescriptors.KEY_RIGHT, "RIGHT");

        bindKeyboardKey(R.id.btn_ok, HidDescriptors.KEY_ENTER, "OK");
        bindKeyboardKey(R.id.btn_backspace, HidDescriptors.KEY_BACKSPACE, "BACKSPACE");
        bindKeyboardKey(R.id.btn_space, HidDescriptors.KEY_SPACE, "SPACE");
        bindKeyboardKey(R.id.btn_enter, HidDescriptors.KEY_ENTER, "ENTER");

        bindConsumerKey(R.id.btn_power, HidDescriptors.CONSUMER_POWER, "POWER");
        bindConsumerKey(R.id.btn_search, HidDescriptors.CONSUMER_SEARCH, "SEARCH");
        bindConsumerKey(R.id.btn_back, HidDescriptors.CONSUMER_BACK, "BACK");
        bindConsumerKey(R.id.btn_home, HidDescriptors.CONSUMER_HOME, "HOME");
        bindConsumerKey(R.id.btn_menu, HidDescriptors.CONSUMER_MENU, "MENU");
        bindConsumerKey(R.id.btn_rewind, HidDescriptors.CONSUMER_REWIND, "REWIND");
        bindConsumerKey(R.id.btn_play, HidDescriptors.CONSUMER_PLAY_PAUSE, "PLAY / PAUSE");
        bindConsumerKey(R.id.btn_ff, HidDescriptors.CONSUMER_FAST_FORWARD, "FAST FWD");
        bindConsumerKey(R.id.btn_mute, HidDescriptors.CONSUMER_MUTE, "MUTE");

        bindRepeatConsumerKey(R.id.btn_vol_down, HidDescriptors.CONSUMER_VOLUME_DOWN, "VOL -");
        bindRepeatConsumerKey(R.id.btn_vol_up, HidDescriptors.CONSUMER_VOLUME_UP, "VOL +");

        Button btnSend = findViewById(R.id.btn_send_text);
        btnSend.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                haptic(v);
                sendTypedText(false);
            }
        });

        Button btnSendEnter = findViewById(R.id.btn_send_enter);
        btnSendEnter.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                haptic(v);
                sendTypedText(true);
            }
        });

        textInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    sendTypedText(true);
                    return true;
                }
                return false;
            }
        });
    }

    private void sendTypedText(boolean pressEnter) {
        String txt = textInput.getText().toString();
        if (txt.isEmpty()) {
            toast("Pehle kuch type karo.");
            return;
        }
        bt.sendText(txt, pressEnter);
        if (bt.isConnected()) {
            String preview = txt.length() > 18 ? txt.substring(0, 18) + "..." : txt;
            setActivity("TYPED: " + preview.toUpperCase(Locale.US));
            textInput.setText("");
        }
    }

    private void bindKeyboardKey(int id, final byte keycode, final String label) {
        View v = findViewById(id);
        v.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                haptic(view);
                bt.sendKeyboardKey((byte) 0, keycode);
                if (bt.isConnected()) setActivity(label);
            }
        });
    }

    private void bindConsumerKey(int id, final int usage, final String label) {
        View v = findViewById(id);
        v.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                haptic(view);
                bt.sendConsumerKey(usage);
                if (bt.isConnected()) setActivity(label);
            }
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    private void bindRepeatKeyboardKey(int id, final byte keycode, final String label) {
        bindRepeatAction(id, new Runnable() {
            @Override
            public void run() {
                bt.sendKeyboardKey((byte) 0, keycode);
                if (bt.isConnected()) setActivity(label);
            }
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    private void bindRepeatConsumerKey(int id, final int usage, final String label) {
        bindRepeatAction(id, new Runnable() {
            @Override
            public void run() {
                bt.sendConsumerKey(usage);
                if (bt.isConnected()) setActivity(label);
            }
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    private void bindRepeatAction(int id, final Runnable action) {
        final View view = findViewById(id);
        final Runnable repeater = new Runnable() {
            @Override
            public void run() {
                action.run();
                repeatHandler.postDelayed(this, 145);
            }
        };
        view.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.setPressed(true);
                        haptic(v);
                        action.run();
                        repeatHandler.removeCallbacks(repeater);
                        repeatHandler.postDelayed(repeater, 420);
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.setPressed(false);
                        repeatHandler.removeCallbacks(repeater);
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    private void requestDiscoverable() {
        if (!hasBtPermissions() || !bt.isBluetoothEnabled()) {
            ensurePermissionsAndStart();
            return;
        }
        bt.start();
        try {
            Intent discoverIntent = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
            discoverIntent.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300);
            startActivityForResult(discoverIntent, REQ_DISCOVERABLE);
        } catch (SecurityException se) {
            toast("Bluetooth permission allow karo.");
        }
    }

    private void openBluetoothSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        } catch (Exception e) {
            toast("Settings -> Bluetooth kholo.");
        }
    }

    private String formatDeviceRow(BluetoothDevice dev, boolean paired) {
        String name = bt.getDeviceName(dev);
        String addr = dev.getAddress();
        String suffix = paired ? " [Paired]" : "";
        if (name == null || name.equals(addr)) {
            return addr + suffix;
        }
        return name + suffix + "\n" + addr;
    }

    private void addDeviceToScanList(BluetoothDevice dev, boolean paired) {
        if (dev == null) return;
        String addr = dev.getAddress();
        if (addr == null || foundAddresses.contains(addr)) return;
        foundAddresses.add(addr);

        String name = bt.getDeviceName(dev);
        String upper = name != null ? name.toUpperCase(Locale.US) : "";
        boolean looksLikeFireTv = upper.contains("FIRE") || upper.contains("AFT")
                || upper.contains("AMAZON") || upper.contains("TV");

        String row = formatDeviceRow(dev, paired);
        if (looksLikeFireTv) {
            foundDevices.add(0, dev);
            if (scanAdapter != null) scanAdapter.insert(row, 0);
        } else {
            foundDevices.add(dev);
            if (scanAdapter != null) scanAdapter.add(row);
        }
    }

    private void startScanDialog() {
        if (!hasBtPermissions() || !bt.isBluetoothEnabled()) {
            ensurePermissionsAndStart();
            return;
        }
        bt.start();

        foundDevices.clear();
        foundAddresses.clear();
        scanAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1);

        // Pre-populate already paired devices at the top.
        for (BluetoothDevice d : bt.getPairedDevices()) {
            addDeviceToScanList(d, true);
        }

        dismissScanDialog();
        scanDialog = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Scanning nearby Bluetooth...")
                .setAdapter(scanAdapter, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which >= 0 && which < foundDevices.size()) {
                            bt.pairAndConnect(foundDevices.get(which));
                        }
                    }
                })
                .setPositiveButton("Rescan", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        startScanDialog();
                    }
                })
                .setNeutralButton("BT Settings", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        openBluetoothSettings();
                    }
                })
                .setNegativeButton("Close", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        bt.cancelDiscovery();
                    }
                })
                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                    @Override
                    public void onCancel(DialogInterface dialog) {
                        bt.cancelDiscovery();
                    }
                })
                .show();

        boolean started = bt.startDiscovery();
        if (!started) {
            scanDialog.setTitle("Scan failed — check permissions");
        } else {
            setActivity("SCANNING NEARBY BT...");
        }
    }

    private void dismissScanDialog() {
        if (scanDialog != null && scanDialog.isShowing()) {
            scanDialog.dismiss();
        }
        scanDialog = null;
    }

    private void showConnectionDialog() {
        if (!hasBtPermissions() || !bt.isBluetoothEnabled()) {
            ensurePermissionsAndStart();
            return;
        }
        bt.start();

        final List<BluetoothDevice> paired = bt.getPairedDevices();
        List<String> items = new ArrayList<>();
        items.add("Scan Nearby Fire TV (Phone se Pair)");
        items.add("Make Phone Visible (5 min)");
        items.add("Open Phone Bluetooth Settings");
        items.add("Refresh HID Service");
        for (BluetoothDevice dev : paired) {
            items.add("Connect: " + bt.getDeviceName(dev));
        }
        if (bt.isConnected()) {
            items.add("Disconnect Current Device");
        }
        items.add("Pairing Guide");

        String diagTitle = "BT: " + bt.getLocalDeviceName()
                + " | HID: " + (bt.isAppRegistered() ? "ON" : "NO")
                + " | Vis: " + (bt.isDiscoverable() ? "YES" : "NO");

        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(diagTitle)
                .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            startScanDialog();
                            return;
                        }
                        if (which == 1) {
                            requestDiscoverable();
                            return;
                        }
                        if (which == 2) {
                            openBluetoothSettings();
                            return;
                        }
                        if (which == 3) {
                            bt.reRegisterHid();
                            toast("HID refresh ho raha hai...");
                            return;
                        }
                        int base = 4;
                        int pairedEnd = base + paired.size();
                        if (which < pairedEnd) {
                            bt.connectTo(paired.get(which - base));
                            return;
                        }
                        if (bt.isConnected() && which == pairedEnd) {
                            bt.disconnect();
                            return;
                        }
                        showPairingGuide();
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void showPairingGuide() {
        String msg =
                "1. Option A (Phone se Scan):\n" +
                "   'Scan TV' dabao -> apna Fire TV / AFT / Amazon device select karke Pair karo.\n\n" +
                "2. Option B (TV se Search):\n" +
                "   'Pair' dabao -> Allow -> phone 5 min visible rahega. Fire TV par Settings -> Controllers & Bluetooth Devices -> Other Bluetooth Devices -> Add Bluetooth Devices me '" + bt.getLocalDeviceName() + "' select karo.\n\n" +
                "3. Agar phir bhi Vis: NO rahe:\n" +
                "   'Open Phone Bluetooth Settings' khol kar 1 min wahin rakho.";

        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Fire TV Bluetooth Setup (v1.2)")
                .setMessage(msg)
                .setPositiveButton("Scan TV", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        startScanDialog();
                    }
                })
                .setNegativeButton("OK", null)
                .show();
    }

    private final BroadcastReceiver btReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (BluetoothDevice.ACTION_FOUND.equals(action)) {
                BluetoothDevice device = getDeviceExtra(intent);
                if (device != null && scanDialog != null && scanDialog.isShowing()) {
                    boolean isPaired = false;
                    try {
                        isPaired = device.getBondState() == BluetoothDevice.BOND_BONDED;
                    } catch (SecurityException ignored) {
                    }
                    addDeviceToScanList(device, isPaired);
                }
            } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)) {
                if (scanDialog != null && scanDialog.isShowing()) {
                    int count = foundDevices.size();
                    scanDialog.setTitle("Devices found: " + count);
                }
                setActivity("SCAN DONE (" + foundDevices.size() + ")");
            } else if (BluetoothAdapter.ACTION_SCAN_MODE_CHANGED.equals(action)) {
                updateLiveDiag();
            } else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(action)) {
                BluetoothDevice device = getDeviceExtra(intent);
                int bondState = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR);
                bt.handleBondStateChanged(device, bondState);
            }
        }
    };

    @SuppressWarnings("deprecation")
    private BluetoothDevice getDeviceExtra(Intent intent) {
        if (Build.VERSION.SDK_INT >= 33) {
            return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
        }
        return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
    }

    private void updateLiveDiag() {
        String hid = bt.isAppRegistered() ? "ON" : "NO";
        String vis = bt.isDiscoverable() ? "YES" : "NO";
        String line = "HID: " + hid + " · Vis: " + vis + " · " + bt.getLocalDeviceName();
        liveDiag.setText(line);
        if (bt.isConnected()) {
            liveDiag.setTextColor(getColor(R.color.status_ok));
        } else if (bt.isAppRegistered() && bt.isDiscoverable()) {
            liveDiag.setTextColor(getColor(R.color.accent_amber));
        } else {
            liveDiag.setTextColor(getColor(R.color.text_muted));
        }
    }

    private void setDotColor(int colorRes) {
        if (statusDot.getBackground() instanceof GradientDrawable) {
            ((GradientDrawable) statusDot.getBackground().mutate()).setColor(getColor(colorRes));
        }
    }

    private void setActivity(String text) {
        activityLabel.setText(text);
        activityTime.setText(timeFmt.format(new Date()));
    }

    private void haptic(View v) {
        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onStateChanged(int state, String deviceName, boolean appRegistered) {
        if (state == BluetoothHidController.STATE_CONNECTED) {
            setDotColor(R.color.status_ok);
            statusText.setText(deviceName != null ? deviceName : "Connected");
            statusText.setTextColor(getColor(R.color.text_primary));
            setActivity("CONNECTED");
        } else if (state == BluetoothHidController.STATE_CONNECTING) {
            setDotColor(R.color.status_warn);
            statusText.setText("Connecting...");
            statusText.setTextColor(getColor(R.color.text_primary));
            setActivity("CONNECTING...");
        } else if (state == BluetoothHidController.STATE_OFF) {
            setDotColor(R.color.status_off);
            statusText.setText("BT Off");
            statusText.setTextColor(getColor(R.color.text_secondary));
        } else if (appRegistered) {
            setDotColor(R.color.accent_amber);
            statusText.setText("Pair / Connect");
            statusText.setTextColor(getColor(R.color.text_primary));
            setActivity("READY · TAP SCAN TV");
        } else {
            setDotColor(R.color.status_off);
            statusText.setText("Pair / Connect");
            statusText.setTextColor(getColor(R.color.text_secondary));
        }
        updateLiveDiag();
    }

    @Override
    public void onStatusMessage(String message, boolean isError) {
        toast(message);
        if (isError) {
            setActivity("NOT CONNECTED");
        }
        updateLiveDiag();
    }
}
