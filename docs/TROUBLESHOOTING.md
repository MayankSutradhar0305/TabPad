# TabPad Troubleshooting Guide

---

## MIDI Output & Sound

### Pads light up, but DAW produces no sound
- **Symptom:** Pads respond visually, and TX count increments, but no audio plays.
- **Possible Cause:** TabPad produces **no audio on its own** — it sends MIDI data only. Either the DAW track isn't armed, monitoring is off, or no instrument plugin is loaded.
- **Solution:** Arm the DAW track, enable input monitoring, select your Android MIDI device (Channel `10` or All Channels), and load a drum sampler or synth.

### Stuck or hanging MIDI note
- **Symptom:** A sustained note keeps ringing after releasing a pad/key.
- **Possible Cause:** A Pad/Key is in `LATCH` / `HOLD` mode, or USB cable was disconnected mid-note.
- **Solution:** Tap **PANIC** in the top bar (sends `CC 120` + `CC 123` across all 16 channels).

---

## USB-C MIDI

### USB status stays on "Cable connected — set USB to MIDI" or "No MIDI device"
- **Symptom:** Tablet charges over USB-C, but MIDI port does not appear on PC.
- **Possible Cause:** Android defaults USB connections to Charging or File Transfer (`MTP`), or cable lacks USB data lines.
- **Solution:** Swipe down the notification shade, tap the **USB** notification, and select **MIDI** (or enable *Developer options > Default USB configuration > MIDI*). Also test a different USB-C data cable.

### Windows shows MIDI device as busy / unavailable
- **Symptom:** REAPER cannot open the USB MIDI device or fails on enable.
- **Possible Cause:** Windows WinMM allows only **one application** at a time to open a given USB MIDI port.
- **Solution:** Close any other DAW, standalone synth, or MIDI monitor, then click **Reset all MIDI devices** in REAPER Preferences.

---

## Wi-Fi & Bluetooth MIDI

### Wi-Fi RTP-MIDI fails to connect
- **Symptom:** Connection stays idle after entering IP and port `5004`.
- **Possible Cause:** **rtpMIDI** (Windows) or macOS Network MIDI session isn't running, or Windows Firewall blocks UDP `5004`/`5005`.
- **Solution:** Start **rtpMIDI** on Windows, verify both devices are on the same private Wi-Fi subnet, and allow `rtpMIDI` through Windows Firewall.

### Bluetooth LE MIDI scan finds nothing
- **Symptom:** BLE scan finishes with no listed targets.
- **Possible Cause:** Missing Bluetooth/Location permission on Android 10–11 (`ACCESS_FINE_LOCATION`) or Android 12+ (`BLUETOOTH_SCAN`/`CONNECT`), or Windows does not natively advertise a BLE MIDI peripheral service without a dedicated receiver/adapter.
- **Solution:** Grant permissions when prompted and ensure a compatible BLE MIDI host/bridge is active.

---

## Build Issues

### Release build fails with "Release signing keystore not configured"
- **Symptom:** `./gradlew :app:assembleRelease` aborts during configuration.
- **Possible Cause:** Public repositories intentionally omit release `.jks` keys and passwords.
- **Solution:** Run `./gradlew :app:assembleDebug` for development, or supply `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` environment variables (see [BUILD_GUIDE.md](BUILD_GUIDE.md)).
