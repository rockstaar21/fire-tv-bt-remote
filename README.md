# Fire TV BT Remote — Native Android Bluetooth HID App

Bina Wi-Fi ke **Bluetooth** se **Amazon Fire TV Stick Lite** ko control karne ke liye native Android APK (**51 KB**, Android 9+).

## Files
- **Installable APK:** `FireTVBtRemote.apk` (compiled, zipaligned & signed)
- **Source Code:** `src/com/firetv/btremote/`
  - `HidDescriptors.java` — USB HID 1.11 dual-collection descriptor (Boot Keyboard + Consumer Control media keys)
  - `BluetoothHidController.java` — `BluetoothHidDevice` registration, paired device connection & sequential HID reports
  - `MainActivity.java` — Dark matte remote UI, Android 12+ Bluetooth permissions, discoverable mode & pairing guide
- **Rebuild:** `./build_apk.sh` (uses `aapt2`, `javac`, `d8`, `zipalign`, `apksigner` — zero external Gradle downloads)

## Features
- **Works over Bluetooth (no Wi-Fi needed after pairing)**
- **D-Pad + OK** (tap aur hold-to-repeat + haptic vibration)
- **Back, Home, Menu, Power, Search** (standard HID Consumer Control usages)
- **Rewind, Play/Pause, Fast Forward**
- **Volume –, Mute, Volume +**
- **Full Bluetooth Keyboard Typing** (`TV par type karo...` + `Send + Enter`)
- **Pair Mode** (120s discoverable) + **Paired Device Reconnect**

## Phone me Install & Pair kaise karein
1. `FireTVBtRemote.apk` ko apne **Android phone (Android 9+)** par install karo (*Install unknown apps* allow karo).
2. App kholo aur Bluetooth permissions **Allow** karo.
3. App me **Pair Mode** dabao — phone 2 minute ke liye **"Fire TV Remote"** naam se discoverable ho jayega.
4. Fire TV par jao:
   **Settings → Controllers & Bluetooth Devices → Other Bluetooth Devices → Add Bluetooth Devices**
5. List me **Fire TV Remote** (ya phone ka naam) select karke **Pair** karo.
   *(Tip: Agar Fire TV ka original remote band hai aur ye menu nahi khol pa rahe, toh 1 baar official **Amazon Fire TV** Wi-Fi app, HDMI-CEC TV remote, ya USB mouse + OTG cable se ye pairing menu khol lo. Ek baar pair hone ke baad bina Wi-Fi ke sirf Bluetooth se chalega!)*

## Troubleshooting
- **Kuch phones par HID Profile disabled hota hai:** Android 9+ ke kuch custom ROMs Bluetooth HID Device profile disable rakhte hain; agar app bole `"Bluetooth HID profile is phone par available nahi hai"`, toh phone ke firmware limitation ki wajah se Bluetooth HID us phone par kaam nahi karega — us case me Wi-Fi **Amazon Fire TV** app best option hai.
