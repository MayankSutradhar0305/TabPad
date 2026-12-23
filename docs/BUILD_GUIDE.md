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

---

## Windows Setup Helper & 1-Click Installer (`windows/`, `packaging/windows/`)

### Requirements
- **OS:** Windows 10 or Windows 11 (64-bit)
- **Python:** Python 3.12+ (`pip install pillow pyinstaller`)
- **Inno Setup 6:** `ISCC.exe`

### Test, Package, and Build Setup Installer
```powershell
python -m unittest windows/test_windows_assistant.py -v
python windows/generate_icon.py
python -m PyInstaller --noconfirm --clean --onefile --noconsole `
  --name TabPad-v1.0.0-Windows-x64 `
  --icon windows/tabpad.ico `
  --add-data "windows/tabpad.ico;." `
  windows/tabpad_assistant.py
ISCC.exe "/DAppVersion=1.0.0" "/DRepoRoot=$(Get-Location)" `
  "/DExePath=$(Get-Location)\dist\TabPad-v1.0.0-Windows-x64.exe" `
  "/DOutputDir=$(Get-Location)\dist_release" `
  "/DOutputBase=TabPad-v1.0.0-Windows-x64-Setup" `
  packaging\windows\TabPad.iss
```
Outputs: `dist/TabPad-v1.0.0-Windows-x64.exe` and `dist_release/TabPad-v1.0.0-Windows-x64-Setup.exe`
