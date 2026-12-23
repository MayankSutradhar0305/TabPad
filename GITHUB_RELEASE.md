# TabPad v1.0.0

Low-latency Android MIDI drum pad, isomorphic scale keyboard, 8-track mixer, and XY controller for DAWs.

![TabPad Drum Pads Preview](https://raw.githubusercontent.com/MayankSutradhar0305/TabPad/main/assets/screenshots/drum-pads.png)

> **Release Status Notice:** JVM unit tests (`:core` 23/23, `:midi` 5/5), NDK C++17 compilation across 3 ABIs, R8 release packaging, APK certificate verification, and physical `SM-T835` Android 10 launch/UI/screenshot/Note-Repeat-UI/`PANIC`-UI/restart-persistence checks passed. Live external DAW (`REAPER` / `rtpMIDI` / BLE MIDI) note reception and audio feedback verification remain pending in [RELEASE_CHECKLIST.md](https://github.com/MayankSutradhar0305/TabPad/blob/main/RELEASE_CHECKLIST.md).

## Highlights

- **4x4 Drum Pads + Note Repeat:** Four banks (`A–D`), Momentary/Latch per-pad modes, 6 velocity curves, `24 PPQN` external clock sync, and a built-in `Sitala Clean 808` preset.
- **Isomorphic Keys, 8-Track Mixer & XY Pad:** Scale-locked chord keyboard, 14-bit multi-touch faders (`CC 20–27` / `CC 52–59`), transport controls (`CC 102–110`), and XY expression surface (`CC 74` / `CC 71`).
- **Three MIDI Transports:** USB-C `AMidi` peripheral MIDI, Wi-Fi RFC 6295 RTP-MIDI, and Bluetooth LE MIDI.

## What's New

- Added `PADS`, `KEYS`, `MIX`, `XY`, and `SETTINGS` performance views backed by C++17 `AMidi` lock-free queuing (`:midi`) and pure Kotlin MIDI math (`:core`).
- Added `40`-tap contact-size velocity calibration, `S Pen` pressure support, Poly/Channel Aftertouch, and bidirectional REAPER pad/transport LED feedback.
- Added preset and layout bundle JSON import/export, 4 dark themes (`Obsidian`, `Ember`, `Cobalt`, `High-Contrast`), and left-handed mirrored layout.

## Improvements

- Added `armeabi-v7a` and `x86_64` alongside `arm64-v8a` for broader Android device compatibility.
- Added `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES` and Compose `displayCutoutPadding()` for punch-hole/notched screens.
- Packaged as an R8-shrunk signed release APK (`TabPad-v1.0.0-Android.apk`).

## Bug Fixes

- Added missing Wi-Fi (`INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE`) and BLE (`BLUETOOTH*`, `ACCESS_FINE_LOCATION`) permissions to `AndroidManifest.xml`.
- Generalized in-app USB MIDI guide copy for all Android 10+ devices.

## Installation

1. **Android:** Tap and install **`TabPad-v1.0.0-Android.apk`** on Android 10+.
2. **Windows (1-Click Setup & Live Pad Tester):** Double-click **`TabPad-v1.0.0-Windows-x64-Setup.exe`** (or run portable **`TabPad-v1.0.0-Windows-x64.exe`**) to verify your USB MIDI port, test pad hits live, copy your PC IP, and open Firewall / `rtpMIDI`.
3. Follow [README.md](https://github.com/MayankSutradhar0305/TabPad/blob/main/README.md) or [docs/SETUP_GUIDE.md](https://github.com/MayankSutradhar0305/TabPad/blob/main/docs/SETUP_GUIDE.md) to enable Android MIDI inside your DAW.

## System Requirements

- **OS:** Android 10 or newer (`minSdk 29`, `targetSdk 34`)
- **Architectures:** Universal (`arm64-v8a`, `armeabi-v7a`, `x86_64`)

## Compatibility

- **DAWs:** Any MIDI-capable DAW on Windows, macOS, or Linux (mappings documented in [docs/MIDI_REFERENCE.md](https://github.com/MayankSutradhar0305/TabPad/blob/main/docs/MIDI_REFERENCE.md)).
- **Wi-Fi RTP-MIDI on Windows:** Requires external **rtpMIDI** software (Tobias Erichsen).
- **Windows USB MIDI:** Only one application can access a USB MIDI port at a time.

## Downloads

- `TabPad-v1.0.0-Android.apk` — Signed universal Android APK (`com.tabpad.midi`, `versionCode 5`)
- `TabPad-v1.0.0-Windows-x64-Setup.exe` — **1-Click Windows Setup & Live Pad Tester Installer**
- `TabPad-v1.0.0-Windows-x64.exe` — Portable standalone Windows Setup Helper (no install needed)
- `TabPad-v1.0.0-Source.zip` — Clean repository source archive
- `SHA256SUMS.txt` — SHA-256 checksums for all release files

## Checksums

Verify downloads against `SHA256SUMS.txt` (Android APK signing certificate SHA-256 fingerprint: `3be18672601800cf7cea56a4780843f70d2d7f8200db9d7767199fa015cb57e5`).

```powershell
Get-FileHash TabPad-v1.0.0-Android.apk, TabPad-v1.0.0-Source.zip -Algorithm SHA256
```

## Known Issues

- End-to-end external DAW MIDI verification (`REAPER`, Windows `rtpMIDI`, Bluetooth LE MIDI audio trigger & bidirectional LED feedback) remains pending manual QA in [RELEASE_CHECKLIST.md](https://github.com/MayankSutradhar0305/TabPad/blob/main/RELEASE_CHECKLIST.md).
- Requires Android 10 (`API 29`) or newer due to native NDK `AMidi` bindings.

## Documentation

- [README](https://github.com/MayankSutradhar0305/TabPad/blob/main/README.md)
- [Setup Guide](https://github.com/MayankSutradhar0305/TabPad/blob/main/docs/SETUP_GUIDE.md)
- [MIDI Reference](https://github.com/MayankSutradhar0305/TabPad/blob/main/docs/MIDI_REFERENCE.md)
- [Build Guide](https://github.com/MayankSutradhar0305/TabPad/blob/main/docs/BUILD_GUIDE.md)
- [Troubleshooting](https://github.com/MayankSutradhar0305/TabPad/blob/main/docs/TROUBLESHOOTING.md)

## Full Changelog

Initial public release: `v1.0.0` — [Release v1.0.0](https://github.com/MayankSutradhar0305/TabPad/releases/tag/v1.0.0).
