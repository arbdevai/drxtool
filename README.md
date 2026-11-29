# DrxTool — Droid Execution Tool

<p>
  <img src="https://img.shields.io/badge/Android-11%E2%80%9316-3DDC84?logo=android&logoColor=white" alt="Android 11–16">
  <img src="https://img.shields.io/badge/Kotlin-2.x-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/No%20Shizuku-Required-C6F135" alt="No Shizuku">
  <img src="https://img.shields.io/badge/No%20PC-Required-C6F135" alt="No PC">
</p>

Debloat and control your Android phone from the phone itself — over **Wireless Debugging**, with **no Shizuku, no PC, and no adb binary**.

DrxTool speaks the ADB protocol directly in Kotlin: it pairs with the phone's own Wireless Debugging (SPAKE2 + TLS 1.3, 6-digit code), connects over TLS, and runs `pm` commands in the on-device shell. Everything happens on the device, over your own Wi-Fi.

> **Current version:** v1.3.2 — tested on Pixel 9 Pro XL (Android 14).

## Features

| Feature | What it does |
| --- | --- |
| **Debloat** | Uninstall (`user 0`), disable, enable, or restore system and user apps. Every package carries a risk badge — *Safe to remove*, *Be careful*, *Do not remove* — from a curated bloat catalog, so you see the consequence before you act. |
| **Terminal** | A real on-device ADB shell (UID 2000). Type `adb`/`fastboot` commands the way you would from a PC — they are translated to their on-device equivalents (`adb shell X` → `X`, `adb reboot` → `reboot`, `adb install` → `pm install`, …). PC-only commands get a plain explanation instead of a raw error. |
| **Device info** | Model, Android version, SDK, ABI, battery, and uptime on the Home screen — one combined shell call, refreshed on demand. |
| **Pair other device** | Pair a second phone on the same Wi-Fi from the Connect screen (IP + pairing port + code, then connect). |
| **History** | Every ADB action is logged (time, package, action, result, output) and can be reviewed or cleared. |
| **Log** | Copyable in-app log with share/export, backed by a log file on the device. |

## How it works

```
Phone (DrxTool) ── SPAKE2 + TLS 1.3, 6-digit pairing code ──► Wireless Debugging
Phone (DrxTool) ── TLS 1.3, mDNS _adb-tls-connect._tcp ──► adbd ──► shell (UID 2000) ──► pm
```

- **Pairing** uses the ephemeral pairing port shown by the *Pair device with pairing code* dialog. **Connecting** uses the separate, stable port shown on the Wireless Debugging main page. DrxTool handles the two ports separately (auto-discovery via mDNS, with manual fields as fallback).
- **No bundled adb binary.** The protocol is implemented in pure Kotlin via [libadb-android 3.1.1](https://github.com/MuntashirAkon/libadb-android) (used under Apache-2.0), plus `conscrypt-android` 2.5.3 for TLS 1.3 and SpongyCastle 1.58.0.0 for the RSA keypair and self-signed X.509 certificate. The ADB key is generated once and stored in the app's private files; it is never sent anywhere.
- **Safety first.** Uninstall is always `pm uninstall -k --user 0` — system APKs stay on the device and can be restored with `cmd package install-existing`. Critical packages (System UI, Phone, Play Services, Settings, …) are blocked from uninstall/disable. Destructive actions always ask for confirmation. Note: uninstalling a *user* app removes its APK permanently — it can only come back from the Play Store.

## Requirements

- Android 11 or newer (API 30+). Wireless Debugging does not exist below Android 11.
- Phone and target device on the same Wi-Fi network.
- Developer options + Wireless Debugging enabled on the target device.

## Quick start

1. On the target phone: **Settings → Developer options → Wireless debugging** → turn it on.
2. In DrxTool, open **Koneksi**. Tap **Pairing**, then on the target phone open **Pair device with pairing code** and enter the 6-digit code shown there into DrxTool.
3. Tap **Auto Connect** (or enter the connect port manually). Once connected, open **Debloat** and start cleaning up.
4. When you are done, turn Wireless Debugging off again. After a reboot, pairing is needed again — the saved ADB key means only a fresh code is required.

## Build from source

```bash
# JDK 17, Gradle 8.13, Android SDK (platform 36, build-tools 36.0.0)
./gradlew assembleDebug
# → app/build/outputs/apk/debug/app-universal-debug.apk
```

Before building, run the syntax check:

```bash
python3 ~/workspace/custom-skills/android-compose-builder/scripts/verify_kotlin_syntax.py .
```

The debug keystore (`keystore/drxtool-debug.keystore`) is committed on purpose — a debug key is not a secret, and pinning it keeps the APK signature identical across builds so updates install over previous versions without an uninstall.

> GitHub Actions CI is not configured yet. Releases are built locally and attached to GitHub Releases manually.

## Tech stack

- **Language:** Kotlin, Jetpack Compose (Material 3), MVVM + StateFlow
- **ADB:** libadb-android 3.1.1, Conscrypt 2.5.3, SpongyCastle 1.58.0.0
- **Storage:** Jetpack DataStore Preferences (ADB key, last port, action history)
- **Design:** True OLED black (`#000000`), neutral surfaces, Volt accent (`#C6F135`), dense layout, no emoji

See [`docs/PRD.md`](docs/PRD.md) for the full product requirements and [`docs/STATE.md`](docs/STATE.md) for the per-version changelog.

## License

No license file has been added yet. Until one is, the code is published for viewing only — reuse requires the author's permission. Third-party libraries keep their own licenses (libadb-android: Apache-2.0 / GPL-3.0, used under Apache-2.0).
