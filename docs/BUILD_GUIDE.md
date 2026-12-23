# Building TabPad from Source

---

## Requirements

- **OS:** Windows, macOS, or Linux
- **JDK:** JDK 17 (`JAVA_HOME`)
- **Android Studio:** Ladybug or newer (optional for CLI builds)
- **Android SDK:** `compileSdk 34`, `build-tools 34.0.0`, `platform-tools`, `minSdk 29`
- **Android NDK & CMake:** NDK `26.1.10909125` + CMake `3.22.1` (for `:midi` C++17 `AMidi` engine)
- **Gradle / Kotlin:** Gradle `8.9` wrapper (`./gradlew`), AGP `8.6.1`, Kotlin `2.0.21`

---

## Run Unit Tests

```bash
./gradlew :core:test :midi:test :app:testDebugUnitTest
```

---

## Build Debug APK

```bash
./gradlew :app:assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`

---

## Build Signed Release APK

Release builds fail explicitly if no release keystore is configured, protecting update signing continuity.

Set environment variables or create `keystore/keystore.properties`:
```powershell
$env:KEYSTORE_FILE = "keystore/tabpad-release.jks"
$env:KEYSTORE_PASSWORD = "<store-password>"
$env:KEY_ALIAS = "tabpad_release"
$env:KEY_PASSWORD = "<key-password>"

.\gradlew.bat :app:assembleRelease
```
Output: `app/build/outputs/apk/release/app-release.apk`

Verify signature:
```powershell
& "$env:LOCALAPPDATA\Android\Sdk\build-tools\34.0.0\apksigner.bat" verify --print-certs app\build\outputs\apk\release\app-release.apk
```
