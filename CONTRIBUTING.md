# Contributing to TabPad

Contributions are welcome!

## Development Setup

- JDK 17 (`JAVA_HOME`)
- Android SDK (`compileSdk 34`, `build-tools 34.0.0`, `platform-tools`)
- Android NDK `26.1.10909125` + CMake `3.22.1`

See [docs/BUILD_GUIDE.md](docs/BUILD_GUIDE.md) for full build details.

## Workflow

1. Fork the repository and create a branch from `main`.
2. Keep existing MIDI note/CC mappings backwards-compatible unless intentionally documented in [docs/MIDI_REFERENCE.md](docs/MIDI_REFERENCE.md).
3. Never commit private keystores (`*.jks`), `keystore.properties`, or `local.properties`.

## Testing Before Opening a Pull Request

```bash
./gradlew :core:test :midi:test :app:testDebugUnitTest :app:assembleDebug
```

Include your Android device model, Android OS version, MIDI transport (USB / RTP-MIDI / BLE), and DAW name when submitting a PR or bug report.
