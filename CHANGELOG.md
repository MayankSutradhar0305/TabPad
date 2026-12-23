# Changelog

All notable changes to **TabPad** are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/) and [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [1.0.0] - 2026-12-23

### Added
- 4x4 performance pad matrix (`PADS`) with 4 banks (`A–D`), Momentary/Latch per-pad trigger modes, 6 velocity curves (`FIXED`, `FULL 127`, `POSITION`, `SIZE`, `S PEN`, `16 LEVELS`), and built-in **Sitala Clean 808** preset.
- Synced Note Repeat (`1/4` to `1/32` + Triplets, Hold, Tap Tempo, and `24 PPQN` external MIDI clock sync).
- 8x5 isomorphic keyboard (`KEYS`) with 7 scale modes, `SINGLE`/`TRIAD`/`7TH` chord voicing, Hold, and Pitch/Mod ribbons.
- 8-track multi-touch mixer (`MIX`) with optional 14-bit CCs (`CC 20–27` + `CC 52–59`), Mute/Solo/Arm buttons, and DAW transport/action triggers (`CC 102–110`).
- Full-screen `XY` performance pad (`CC 74` / `CC 71`) with Hold and Spring-to-Center modes.
- C++17 native `AMidi` lock-free sender (`:midi`) with `QUEUED`/`DIRECT` modes, USB-C MIDI, Wi-Fi RTP-MIDI, and Bluetooth LE MIDI transports.
- Preset & layout JSON export/import, 40-tap contact size calibration, left-handed mirrored layout, 4 themes, MIDI Monitor, and Latency tool.
- Windows Setup & Live MIDI Connection Assistant (`TabPad-v1.0.0-Windows-x64.exe`) and 1-click Windows Setup Installer (`TabPad-v1.0.0-Windows-x64-Setup.exe`) with WinMM MIDI port verification, PC IP/rtpMIDI launch, and Windows Firewall rule helper.

### Changed
- Expanded native ABI targets from `arm64-v8a` only to `arm64-v8a`, `armeabi-v7a`, and `x86_64`.
- Added `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES` and Compose `displayCutoutPadding()` for notched/punch-hole Android devices.
- Updated USB MIDI guide text to apply to any Android 10+ device.
- Enforced strict release signing in Gradle so release builds fail rather than silently falling back to debug signing.

### Fixed
- Added missing `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE`, `BLUETOOTH*`, and `ACCESS_FINE_LOCATION` permissions to `AndroidManifest.xml` for Wi-Fi RTP-MIDI and BLE MIDI.
