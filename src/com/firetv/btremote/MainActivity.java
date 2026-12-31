package com.firetv.btremote;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity implements BluetoothHidController.Listener {

    private static final int REQ_BT_PERMS = 1001;
    private static final int REQ_ENABLE_BT = 1002;
    private static final int REQ_DISCOVERABLE = 1003;

    private BluetoothHidController bt;
    private final Handler repeatHandler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm:ss", Locale.US);

    private View statusDot;
    private TextView statusText;
    private TextView activityLabel;
    private TextView activityTime;
    private LinearLayout keyboardDrawer;
    private EditText textInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusDot = findViewById(R.id.status_dot);
        statusText = findViewById(R.id.status_text);
        activityLabel = findViewById(R.id.activity_label);
        activityTime = findViewById(R.id.activity_time);
        keyboardDrawer = findViewById(R.id.keyboard_drawer);
        textInput = findViewById(R.id.text_input);

        bt = new BluetoothHidController(this, this);

        wireButtons();
        ensurePermissionsAndStart();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hasBtPermissions() && bt.isBluetoothEnabled()) {
            bt.start();
        }
    }

    @Override
    protected void onDestroy() {
        repeatHandler.removeCallbacksAndMessages(null);
        if (bt != null) {
            bt.release();
        }
        super.onDestroy();
    }

    private boolean hasBtPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private void ensurePermissionsAndStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasBtPermissions()) {
            requestPermissions(new String[] {
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_ADVERTISE
            }, REQ_BT_PERMS);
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
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == REQ_BT_PERMS) {
            if (hasBtPermissions()) {
                ensurePermissionsAndStart();
            } else {
                toast("Bluetooth permission zaroori hai.");
                setActivity("PERMISSION NEEDED");
            }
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
                toast("Fire TV par '" + myName + "' ya 'Fire TV Remote' select karo!");
            } else {
                setActivity("PAIR MODE CANCELLED");
                toast("Allow dabao taaki Fire TV ko phone dikh sake.");
            }
        }
    }

    private void wireButtons() {
        findViewById(R.id.btn_status_pill).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                haptic(v);
                showConnectionDialog();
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
        if (!hasBtPermissions()) {
            ensurePermissionsAndStart();
            return;
        }
        bt.start();
        try {
            Intent discoverIntent = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
            discoverIntent.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120);
            startActivityForResult(discoverIntent, REQ_DISCOVERABLE);
        } catch (SecurityException se) {
            toast("Bluetooth permission allow karo.");
        }
    }

    private void showConnectionDialog() {
        if (!hasBtPermissions() || !bt.isBluetoothEnabled()) {
            ensurePermissionsAndStart();
            return;
        }
        bt.start();

        final List<BluetoothDevice> paired = bt.getPairedDevices();
        List<String> items = new ArrayList<>();
        items.add("Pair New Fire TV (Make Discoverable)");
        for (BluetoothDevice dev : paired) {
            String name;
            try {
                name = dev.getName();
                if (name == null || name.isEmpty()) name = dev.getAddress();
            } catch (SecurityException se) {
                name = "Paired Device";
            }
            items.add("Connect: " + name);
        }
        if (bt.isConnected()) {
            items.add("Disconnect Current Device");
        }
        items.add("Pairing Guide (Kaise Pair Karein)");

        String diagTitle = "BT: " + bt.getLocalDeviceName()
                + " | HID: " + (bt.isAppRegistered() ? "ON" : "NO")
                + " | Vis: " + (bt.isDiscoverable() ? "YES" : "NO");

        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(diagTitle)
                .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            requestDiscoverable();
                            return;
                        }
                        int pairedEnd = paired.size();
                        if (which <= pairedEnd) {
                            bt.connectTo(paired.get(which - 1));
                            return;
                        }
                        int next = pairedEnd + 1;
                        if (bt.isConnected() && which == next) {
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
                "1. Phone par 'Pair Mode' dabao aur Allow karo.\n" +
                "   (Phone 2 min ke liye 'Fire TV Remote' naam se visible hoga)\n\n" +
                "2. Fire TV par jao:\n" +
                "   Settings -> Controllers & Bluetooth Devices ->\n" +
                "   Other Bluetooth Devices -> Add Bluetooth Devices\n\n" +
                "3. List me 'Fire TV Remote' (ya phone ka naam) select karke Pair karo.\n\n" +
                "Tip: Agar pehle se Fire TV remote band hai, toh ek baar official Amazon Fire TV Wi-Fi app, HDMI-CEC TV remote, ya USB mouse se ye menu khol lo. Ek baar pair hone ke baad bina Wi-Fi ke Bluetooth se chalega!";

        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Fire TV Bluetooth Setup")
                .setMessage(msg)
                .setPositiveButton("Pair Mode ON", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        requestDiscoverable();
                    }
                })
                .setNegativeButton("OK", null)
                .show();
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
            setActivity("READY · PAIR FIRE TV");
        } else {
            setDotColor(R.color.status_off);
            statusText.setText("Pair / Connect");
            statusText.setTextColor(getColor(R.color.text_secondary));
        }
    }

    @Override
    public void onStatusMessage(String message, boolean isError) {
        toast(message);
        if (isError) {
            setActivity("NOT CONNECTED");
        }
    }
}
