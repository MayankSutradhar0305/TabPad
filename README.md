# TabPad

![Version](https://img.shields.io/badge/version-v1.0.0-FFB020)
![Platform](https://img.shields.io/badge/platform-Android%2010%2B-1E293B)
![License](https://img.shields.io/badge/license-MIT-22C55E)

![TabPad Banner](assets/banners/banner.png)

**Low-latency Android MIDI performance pad, isomorphic keyboard, 8-track mixer, and XY controller for DAWs.**

TabPad turns any Android 10+ tablet or phone into an expressive MIDI hardware surface over USB-C (`AMidi`), Wi-Fi (`RTP-MIDI`), or Bluetooth LE MIDI. *TabPad generates no internal audio — it controls synthesizers, drum samplers, and DAWs on your computer.*

---

## Feature Highlights

- **4x4 Performance Pads (`PADS`):** 4 banks (`A–D`), Momentary/Latch trigger modes, 6 velocity curves (`FIXED`, `FULL 127`, `POSITION`, `SIZE`, `S PEN`, `16 LEVELS`), and Note Repeat (`1/4`–`1/32` + Triplets + `24 PPQN` clock sync).
- **8x5 Isomorphic Keys (`KEYS`):** 7 scales (`Major`, `Minor`, `Dorian`, `Harmonic Minor`, `Pentatonic`, `Blues`, `Chromatic`), Triad/7th chord modes, Hold, and Pitch/Mod ribbons.
- **8-Track Mixer (`MIX`):** Multi-touch faders (`CC 20–27`, optional 14-bit `MSB/LSB`), Mute/Solo/Arm flags (Ch 2/3/4), DAW transport (`CC 102–106`), and action triggers (`CC 107–110`).
- **Full-Screen `XY` Surface:** Customizable X/Y CCs (`CC 74` / `CC 71` default) with Hold or Spring-to-Center release behavior.
- **Native C++17 `AMidi` Engine:** Lock-free ring buffer (`SpscRingBuffer`), `QUEUED`/`DIRECT` paths, bidirectional LED feedback, and preset/layout JSON export.

---

## Screenshots

| 4x4 Drum Pads (`PADS`) | Isomorphic Scale Keys (`KEYS`) |
| :---: | :---: |
| ![Drum Pads](assets/screenshots/drum-pads.png) | ![Keyboard](assets/screenshots/keyboard.png) |

| 8-Track Mixer (`MIX`) | Full-Screen Expression (`XY`) |
| :---: | :---: |
| ![Mixer](assets/screenshots/mixer.png) | ![XY Pad](assets/screenshots/xy-pad.png) |

---

## Supported Platforms

| Component | Requirement |
| :--- | :--- |
| **Android Device** | Android 10 or newer (`minSdk 29`, `targetSdk 34`) |
| **CPU Architectures** | Universal (`arm64-v8a`, `armeabi-v7a`, `x86_64`) |
| **Computer / DAW** | Windows, macOS, or Linux with any MIDI-capable DAW (tested design target: REAPER) |

---

## Download & Installation

Download the release files from [**GitHub Releases**](https://github.com/MayankSutradhar0305/TabPad/releases):
- `TabPad-v1.0.0-Android.apk` — Universal signed Android APK (`com.tabpad.midi`)
- `TabPad-v1.0.0-Source.zip` — Source code archive
- `SHA256SUMS.txt` — File verification checksums

---

## Quick Start

1. Install **`TabPad-v1.0.0-Android.apk`** on your Android 10+ device.
2. Plug a **USB-C data cable** into your computer, pull down the Android notification shade, tap the **USB** entry, and select **MIDI**.
3. Open your DAW (e.g., **REAPER > Preferences > Audio > MIDI Devices**), enable input from your Android MIDI device, arm a track with a drum kit or synth, and play.

👉 Full USB, `rtpMIDI`, BLE, and REAPER setup: **[docs/SETUP_GUIDE.md](docs/SETUP_GUIDE.md)**
👉 Complete MIDI notes, CCs & channels table: **[docs/MIDI_REFERENCE.md](docs/MIDI_REFERENCE.md)**

---

## Compatibility & External Requirements

- **Wi-Fi RTP-MIDI on Windows:** Requires external **rtpMIDI** software (by Tobias Erichsen) running on your PC. macOS has built-in Network MIDI in **Audio MIDI Setup**.
- **Windows USB MIDI exclusivity:** Windows allows only one application to open a USB MIDI port at a time.

---

## Troubleshooting

- **No audio:** TabPad sends MIDI only — make sure an instrument plugin is loaded on an armed track.
- **Stuck note:** Tap **PANIC** in the top bar (`CC 120` + `CC 123` on channels `1–16`).

👉 Full troubleshooting guide: **[docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md)**

---

## Build from Source

See **[docs/BUILD_GUIDE.md](docs/BUILD_GUIDE.md)** for JDK 17, Android SDK 34, NDK `26.1.10909125`, CMake `3.22.1`, test, and release signing instructions.

---

## Release Checklist & Project Policies

- Release QA checklist: **[RELEASE_CHECKLIST.md](RELEASE_CHECKLIST.md)**
- Version history: **[CHANGELOG.md](CHANGELOG.md)**
- Latency architecture notes: **[docs/LATENCY.md](docs/LATENCY.md)**
- Contributing: **[CONTRIBUTING.md](CONTRIBUTING.md)**
- Security reporting: **[SECURITY.md](SECURITY.md)**
- License: **[LICENSE](LICENSE)** — MIT License
