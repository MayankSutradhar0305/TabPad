# TabPad Setup Guide

---

## 1. Install on Android

1. Download **`TabPad-v1.0.0-Android.apk`** onto your Android phone or tablet (Android 10 / API 29 or newer).
2. Tap the APK file and allow **"Install unknown apps"** if prompted.

---

## 2. Connection Flows

```
[TabPad (Android 10+)]
   ├──► USB-C Cable (MIDI Mode) ──► Native C++ AMidi ──► PC DAW (REAPER / Ableton)
   ├──► Wi-Fi UDP (Port 5004)  ──► RFC 6295 RTP-MIDI ─► rtpMIDI (Win) / Audio MIDI Setup (macOS) ──► DAW
   └──► Bluetooth LE GATT      ──► Android MidiManager ─► BLE MIDI Receiver / Adapter ──► DAW
```

### Option A: USB-C Cable (Recommended — Lowest Lag)
1. Plug a USB-C data cable directly between your Android device and your computer.
2. Swipe down the Android notification panel, tap the **USB** entry, and select **MIDI**.
   - *Tip: If MIDI is not shown, enable **Settings > Developer options > Default USB configuration > MIDI**.*
3. Open **TabPad** — the status pill changes to **USB MIDI connected**.

### Option B: Wi-Fi RTP-MIDI (Requires External Software on Windows)
TabPad implements AppleMIDI / RFC 6295 RTP-MIDI:
- **Windows:** Install and run **rtpMIDI** (free by Tobias Erichsen). Create an active session (default port `5004`) and allow `rtpMIDI` through Windows Firewall on Private networks.
- **macOS:** Built into macOS — open **Audio MIDI Setup > Window > Show MIDI Studio > Network** and enable a session.

On TabPad:
1. Connect both devices to the **same Wi-Fi network**.
2. Open **SETTINGS > Wi-Fi RTP-MIDI**, enter your computer's local IP address and port (`5004`), and tap **Connect**.

### Option C: Bluetooth LE MIDI
1. Turn on **Bluetooth** on your Android device and grant Bluetooth/Location permission when prompted.
2. On Windows/macOS, make sure your computer or BLE MIDI receiver is advertising/paired for MIDI over BLE.
3. In TabPad, open **SETTINGS > BLE MIDI**, scan, and select your device.

---

## 3. Configure REAPER (or Another DAW)

1. Open **REAPER > Options > Preferences > Audio > MIDI Devices**.
2. Under **MIDI inputs**, right-click your Android MIDI port (`MIDI function` over USB, or your rtpMIDI session) and check **Enable input**.
   - *(Leave "Enable input for control messages" unchecked unless learning faders/CCs via REAPER Actions or ReaLearn.)*
3. *(Optional for clock sync & LED feedback)* Under **MIDI outputs**, right-click the same port and check **Enable output** and **Send clock to this device**.
4. Create a track, arm it for recording, set its input to your MIDI device, and insert a drum kit (e.g., Sitala) or synth plugin.

👉 Complete note, CC, mixer, and chord tables: **[MIDI_REFERENCE.md](MIDI_REFERENCE.md)**
