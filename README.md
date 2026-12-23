# TabPad

[![Download Android App](https://img.shields.io/badge/Download%20Android-TabPad%20APK-FFB020?style=for-the-badge&logo=android)](https://github.com/MayankSutradhar0305/TabPad/releases/latest/download/TabPad-v1.0.0-Android.apk)
[![Download Windows Setup Tool](https://img.shields.io/badge/Download%20Windows-1--Click%20Setup%20Tool-0078D6?style=for-the-badge&logo=windows)](https://github.com/MayankSutradhar0305/TabPad/releases/latest/download/TabPad-v1.0.0-Windows-x64-Setup.exe)

![TabPad Banner](assets/banners/banner.png)

**Turn your Android tablet or phone into a 4x4 drum pad, keyboard, 8-track mixer, and XY controller for your Windows music software (DAW).**

> **Important:** TabPad is a controller — it does not make sound by itself. Open a drum kit or synth inside your DAW (REAPER, Ableton Live, FL Studio, etc.) to hear audio.

---

## Download (1-Click)

Pick your device below — downloads start right away:

| Device | What to Download | How to Use |
| :--- | :--- | :--- |
| **Android** *(10 or newer)* | [**Download TabPad Android App (.apk)**](https://github.com/MayankSutradhar0305/TabPad/releases/latest/download/TabPad-v1.0.0-Android.apk) | Tap to install on your tablet or phone |
| **Windows 10 / 11** *(Recommended)* | [**Download TabPad Windows Setup Tool (Setup.exe)**](https://github.com/MayankSutradhar0305/TabPad/releases/latest/download/TabPad-v1.0.0-Windows-x64-Setup.exe) | Double-click once — installs Desktop setup & live pad tester |
| **Windows** *(No Install / Portable)* | [**Download Portable Windows Setup Helper (.exe)**](https://github.com/MayankSutradhar0305/TabPad/releases/latest/download/TabPad-v1.0.0-Windows-x64.exe) | Double-click to test MIDI ports & set up Wi-Fi right away |

👉 See all files and checksums on [**Releases**](https://github.com/MayankSutradhar0305/TabPad/releases).

---

## Easy Setup (Windows + Android)

### Step 1 — Install on Android (1 Minute)
1. On your Android 10+ tablet or phone, tap **Download TabPad Android App (.apk)** above.
2. Open the downloaded file and tap **Install**.
   *(If prompted, tap **Settings → Allow from this source** once.)*

### Step 2 — Setup on Windows (1 Click)
1. Click **Download TabPad Windows Setup Tool (Setup.exe)** above.
2. Double-click the downloaded file and click **Install → Finish**.
   *(If a blue "Windows protected your PC" box appears, click **More info → Run anyway**.)*
3. **TabPad Setup Helper** opens automatically and checks your Windows MIDI connection.

---

## Step 3 — Connect & Play (2 Minutes)

### Option A — USB Cable (Fastest & Easiest)
1. Plug a **USB-C data cable** between your Android device and Windows PC.
2. On Android, swipe down from the top of the screen, tap the **USB** notification, and pick **MIDI**.
3. Open **TabPad** on Android.
4. *(Optional test)* In **TabPad Setup Helper** on Windows, click **Start Live Pad Test** and tap a pad — you will see your pad hits live!
5. Open your DAW (e.g., **REAPER > Preferences > Audio > MIDI Devices**), enable your Android MIDI input, load a drum plugin on an armed track, and play.

### Option B — Wireless Wi-Fi
1. Make sure both devices are on the **same Wi-Fi**.
2. In **TabPad Setup Helper** on Windows:
   - Click **Download Free rtpMIDI** *(if not already installed)*, install Tobias Erichsen's free **rtpMIDI**, and start a session.
   - Click **Allow Wi-Fi MIDI in Firewall** and **Copy PC IP**.
3. On Android inside TabPad, go to **SETTINGS > Wi-Fi RTP-MIDI**, paste your PC IP + port `5004`, and tap **Connect**.

---

## Screenshots (Captured on Android Tablet)

| 4x4 Drum Pads (`PADS`) | Isomorphic Scale Keys (`KEYS`) |
| :---: | :---: |
| ![Drum Pads](assets/screenshots/drum-pads.png) | ![Keyboard](assets/screenshots/keyboard.png) |

| 8-Track Mixer (`MIX`) | Full-Screen Expression (`XY`) |
| :---: | :---: |
| ![Mixer](assets/screenshots/mixer.png) | ![XY Pad](assets/screenshots/xy-pad.png) |

---

## Quick Help

- **No sound when tapping pads?** Load an instrument/drum plugin on an armed track in your DAW, and make sure Android **USB mode is set to MIDI** (not "File transfer").
- **Stuck note playing forever?** Tap the red **PANIC** button in TabPad's bottom-left corner.
- **DAW cannot open USB MIDI port?** Close **TabPad Live Test** or any other MIDI app first — Windows lets only one program use a USB MIDI port at a time.

---

<details>
<summary><strong>More Documentation &amp; Developer Links</strong></summary>

- Detailed Setup Guide (REAPER / BLE / rtpMIDI): **[docs/SETUP_GUIDE.md](docs/SETUP_GUIDE.md)**
- Complete MIDI Notes & CC Table: **[docs/MIDI_REFERENCE.md](docs/MIDI_REFERENCE.md)**
- Latency Architecture: **[docs/LATENCY.md](docs/LATENCY.md)** | Troubleshooting: **[docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md)**
- Build from Source: **[docs/BUILD_GUIDE.md](docs/BUILD_GUIDE.md)**
- Release QA Checklist: **[RELEASE_CHECKLIST.md](RELEASE_CHECKLIST.md)**
- Changelog: **[CHANGELOG.md](CHANGELOG.md)** | Security: **[SECURITY.md](SECURITY.md)** | License: **[LICENSE](LICENSE)** (MIT)

</details>
