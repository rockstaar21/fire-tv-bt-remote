package com.firetv.btremote;

/**
 * USB HID 1.11 report descriptor and usage code tables for Amazon Fire TV Stick Lite.
 *
 * Report ID 1: Boot-style Keyboard (8 bytes: modifier, reserved, 6 keycodes)
 * Report ID 2: Consumer Control (2 bytes: 16-bit little-endian usage ID)
 */
public final class HidDescriptors {

    public static final int REPORT_ID_KEYBOARD = 1;
    public static final int REPORT_ID_CONSUMER = 2;

    public static final byte MOD_SHIFT = 0x02;

    // Keyboard Usage Page (0x07)
    public static final byte KEY_ENTER = 0x28;
    public static final byte KEY_ESCAPE = 0x29;
    public static final byte KEY_BACKSPACE = 0x2A;
    public static final byte KEY_SPACE = 0x2C;
    public static final byte KEY_RIGHT = 0x4F;
    public static final byte KEY_LEFT = 0x50;
    public static final byte KEY_DOWN = 0x51;
    public static final byte KEY_UP = 0x52;
    public static final byte KEY_MENU_APP = 0x65;

    // Consumer Control Usage Page (0x0C)
    public static final int CONSUMER_POWER = 0x0030;
    public static final int CONSUMER_MENU = 0x0040;
    public static final int CONSUMER_FAST_FORWARD = 0x00B3;
    public static final int CONSUMER_REWIND = 0x00B4;
    public static final int CONSUMER_PLAY_PAUSE = 0x00CD;
    public static final int CONSUMER_MUTE = 0x00E2;
    public static final int CONSUMER_VOLUME_UP = 0x00E9;
    public static final int CONSUMER_VOLUME_DOWN = 0x00EA;
    public static final int CONSUMER_SEARCH = 0x0221;
    public static final int CONSUMER_HOME = 0x0223;
    public static final int CONSUMER_BACK = 0x0224;

    public static final byte[] DESCRIPTOR = new byte[] {
            // Collection 1: Keyboard (Report ID 1)
            (byte) 0x05, (byte) 0x01, // Usage Page (Generic Desktop)
            (byte) 0x09, (byte) 0x06, // Usage (Keyboard)
            (byte) 0xA1, (byte) 0x01, // Collection (Application)
            (byte) 0x85, (byte) REPORT_ID_KEYBOARD, // Report ID (1)
            (byte) 0x05, (byte) 0x07, // Usage Page (Keyboard/Keypad)
            (byte) 0x19, (byte) 0xE0, // Usage Minimum (Left Control)
            (byte) 0x29, (byte) 0xE7, // Usage Maximum (Right GUI)
            (byte) 0x15, (byte) 0x00, // Logical Minimum (0)
            (byte) 0x25, (byte) 0x01, // Logical Maximum (1)
            (byte) 0x75, (byte) 0x01, // Report Size (1)
            (byte) 0x95, (byte) 0x08, // Report Count (8)
            (byte) 0x81, (byte) 0x02, // Input (Data, Variable, Absolute)
            (byte) 0x95, (byte) 0x01, // Report Count (1)
            (byte) 0x75, (byte) 0x08, // Report Size (8)
            (byte) 0x81, (byte) 0x01, // Input (Constant)
            (byte) 0x95, (byte) 0x06, // Report Count (6)
            (byte) 0x75, (byte) 0x08, // Report Size (8)
            (byte) 0x15, (byte) 0x00, // Logical Minimum (0)
            (byte) 0x25, (byte) 0x73, // Logical Maximum (115)
            (byte) 0x05, (byte) 0x07, // Usage Page (Keyboard/Keypad)
            (byte) 0x19, (byte) 0x00, // Usage Minimum (0)
            (byte) 0x29, (byte) 0x73, // Usage Maximum (115)
            (byte) 0x81, (byte) 0x00, // Input (Data, Array)
            (byte) 0xC0,              // End Collection

            // Collection 2: Consumer Control (Report ID 2)
            (byte) 0x05, (byte) 0x0C, // Usage Page (Consumer)
            (byte) 0x09, (byte) 0x01, // Usage (Consumer Control)
            (byte) 0xA1, (byte) 0x01, // Collection (Application)
            (byte) 0x85, (byte) REPORT_ID_CONSUMER, // Report ID (2)
            (byte) 0x15, (byte) 0x00, // Logical Minimum (0)
            (byte) 0x26, (byte) 0xFF, (byte) 0x03, // Logical Maximum (1023)
            (byte) 0x19, (byte) 0x00, // Usage Minimum (0)
            (byte) 0x2A, (byte) 0xFF, (byte) 0x03, // Usage Maximum (1023)
            (byte) 0x75, (byte) 0x10, // Report Size (16)
            (byte) 0x95, (byte) 0x01, // Report Count (1)
            (byte) 0x81, (byte) 0x00, // Input (Data, Array)
            (byte) 0xC0               // End Collection
    };

    private HidDescriptors() {
    }

    /**
     * Converts a printable ASCII character to {modifier, keycode}, or null if unsupported.
     */
    public static byte[] charToKeyboardReport(char c) {
        if (c >= 'a' && c <= 'z') {
            return new byte[] { 0, (byte) (0x04 + (c - 'a')) };
        }
        if (c >= 'A' && c <= 'Z') {
            return new byte[] { MOD_SHIFT, (byte) (0x04 + (c - 'A')) };
        }
        if (c >= '1' && c <= '9') {
            return new byte[] { 0, (byte) (0x1E + (c - '1')) };
        }
        switch (c) {
            case '0': return new byte[] { 0, 0x27 };
            case ' ': return new byte[] { 0, KEY_SPACE };
            case '\n': return new byte[] { 0, KEY_ENTER };
            case '!': return new byte[] { MOD_SHIFT, 0x1E };
            case '@': return new byte[] { MOD_SHIFT, 0x1F };
            case '#': return new byte[] { MOD_SHIFT, 0x20 };
            case '$': return new byte[] { MOD_SHIFT, 0x21 };
            case '%': return new byte[] { MOD_SHIFT, 0x22 };
            case '^': return new byte[] { MOD_SHIFT, 0x23 };
            case '&': return new byte[] { MOD_SHIFT, 0x24 };
            case '*': return new byte[] { MOD_SHIFT, 0x25 };
            case '(': return new byte[] { MOD_SHIFT, 0x26 };
            case ')': return new byte[] { MOD_SHIFT, 0x27 };
            case '-': return new byte[] { 0, 0x2D };
            case '_': return new byte[] { MOD_SHIFT, 0x2D };
            case '=': return new byte[] { 0, 0x2E };
            case '+': return new byte[] { MOD_SHIFT, 0x2E };
            case '[': return new byte[] { 0, 0x2F };
            case '{': return new byte[] { MOD_SHIFT, 0x2F };
            case ']': return new byte[] { 0, 0x30 };
            case '}': return new byte[] { MOD_SHIFT, 0x30 };
            case '\\': return new byte[] { 0, 0x31 };
            case '|': return new byte[] { MOD_SHIFT, 0x31 };
            case ';': return new byte[] { 0, 0x33 };
            case ':': return new byte[] { MOD_SHIFT, 0x33 };
            case '\'': return new byte[] { 0, 0x34 };
            case '"': return new byte[] { MOD_SHIFT, 0x34 };
            case '`': return new byte[] { 0, 0x35 };
            case '~': return new byte[] { MOD_SHIFT, 0x35 };
            case ',': return new byte[] { 0, 0x36 };
            case '<': return new byte[] { MOD_SHIFT, 0x36 };
            case '.': return new byte[] { 0, 0x37 };
            case '>': return new byte[] { MOD_SHIFT, 0x37 };
            case '/': return new byte[] { 0, 0x38 };
            case '?': return new byte[] { MOD_SHIFT, 0x38 };
            default: return null;
        }
    }
}
