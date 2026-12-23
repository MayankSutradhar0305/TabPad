# TabPad Release Checklist

## Verified Checks (Build Host + SM-T835 Android 10 Device)
- [x] `:core` JVM unit tests passed (`23/23` tests across 10 test suites, `0` failures)
- [x] `:midi` JVM unit tests passed (`5/5` tests each in `testDebugUnitTest` and `testReleaseUnitTest`, `0` failures)
- [x] Universal release APK built (`arm64-v8a`, `armeabi-v7a`, `x86_64`) with R8 minification (`TabPad-v1.0.0-Android.apk`, `versionCode 5`, `versionName 1.0.0`)
- [x] Release APK signature verified (`apksigner verify --print-certs`, SHA-256 fingerprint `3be18672601800cf7cea56a4780843f70d2d7f8200db9d7767199fa015cb57e5`)
- [x] Strict release signing enforced (release tasks fail without keystore; never falls back to debug key)
- [x] Source ZIP regenerated with forward-slash (`/`) paths (`TabPad-v1.0.0-Source.zip`) and checksums verified (`SHA256SUMS.txt`)
- [x] Private keystores, passwords, and build caches excluded from repository
- [x] Installed signed `TabPad-v1.0.0-Android.apk` on physical Android 10 hardware (`SM-T835`), verified cold launch (`726ms`), all 4 performance surfaces (`PADS` Bank A/C, `KEYS`, `MIX`, `XY`), Note Repeat & `PANIC` touch controls, active-surface restart persistence after `am force-stop`, and zero runtime crashes
- [x] Captured genuine screenshots (`drum-pads.png`, `keyboard.png`, `mixer.png`, `xy-pad.png`) into `assets/screenshots/` and embedded them in `README.md` and `GITHUB_RELEASE.md`

## Remaining Manual DAW & Repository Checks (Required Before Publishing)
- [ ] Verify USB-C MIDI Note On/Off and CC output in REAPER (or another DAW) with tablet in USB MIDI peripheral mode
- [ ] Verify Wi-Fi RTP-MIDI session with external `rtpMIDI` on Windows or Audio MIDI Setup on macOS
- [ ] Verify Bluetooth LE MIDI scan, connection, and note output
- [ ] Verify sustained Note Repeat clock/multi-touch timing and bidirectional DAW LED feedback against a connected DAW
- [ ] Confirm `MayankSutradhar0305/TabPad` CI and Release workflows pass on GitHub Actions and publish draft release after owner QA sign-off
- [ ] Confirm offline backup of `tabpad-release.jks` and credentials is stored safely
