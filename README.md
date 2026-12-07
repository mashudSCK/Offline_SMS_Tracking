# Offline SMS Tracking

An offline-first Android utility for **Emergency SOS** and **Find My Phone** over plain cellular SMS — built with **zero `INTERNET` permission** so it works when mobile data and Wi-Fi are turned off.

## Features

### 1. Emergency SOS
- **Hold-to-SOS + Accessible Confirmation**: Press and hold to trigger a cancellable countdown, or use the accessible confirmation path.
- **Automatic SMS Sending with Fallbacks**: Sends directly via Android `SmsManager` (`SEND_SMS`). If `SEND_SMS` is denied or unavailable, falls back to opening the default SMS composer (`ACTION_SENDTO`) and provides a copyable message card.
- **Bounded Location Resolution**:
  1. Attempts a fresh GPS/network fix within a bounded wait window.
  2. Falls back to the device's `Last known` location with its original timestamp.
  3. Falls back to `Location unavailable.` if no fix is available.
- **Test Message Mode**: Send a clearly labeled test SMS (`TEST: This is a test message from Offline SMS Tracking. No emergency.`) to verify your setup without triggering an alarm.

### 2. Find My Phone (Whitelisted SMS Recovery)
- **Two Ways to Locate**:
  - Trigger a locate request from the **Find My Phone** tab on another phone running this app, **or**
  - Send a plain SMS command (`LOCATE <PIN>`) from any whitelisted phone's default messaging app.
- **Whitelist + Secret PIN**: Only numbers in your configured whitelist **and** requests matching your secret PIN/passphrase are answered, preventing caller-ID spoofing alone from disclosing location.
- **Hardware-Backed PIN Storage**: The secret PIN is encrypted at rest using `AndroidKeyStore` (AES-256-GCM).
- **Automatic Reply Format**: Responds with a human-readable `FINDMYPHONE:` SMS containing coordinates, accuracy, and fix timestamp (or `Last known` / `Location unavailable.`).

---

## Privacy & Permissions

Offline SMS Tracking declares **no `INTERNET` permission** in [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml). All contacts, PINs, and recovery logs stay on-device.

| Permission | Why it is needed |
| :--- | :--- |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Attach coordinates and accuracy to SOS and Find My Phone messages |
| `ACCESS_BACKGROUND_LOCATION` | Resolve location when replying to an incoming `LOCATE <PIN>` SMS while the phone is locked or in the background |
| `SEND_SMS` | Send SOS alerts and Find My Phone replies directly over cellular SMS |
| `RECEIVE_SMS` | Listen for incoming `LOCATE <PIN>` commands from whitelisted numbers |

---

## Installation (Pre-built APK)

1. Download the latest `app-release.apk` from [GitHub Releases](https://github.com/mashudSCK/Offline_SMS_Tracking/releases/latest).
2. Install the APK on your Android device (Android 8.0 / API 26 or higher).
3. **Android 13+ Sideload Note**: If SMS permissions appear greyed out in App Settings, open **App Info -> ⋮ (top right) -> Allow restricted settings**, then grant **SMS** and **Location ("Allow all the time")**.

---

## Building from Source

### Prerequisites
- **JDK 17**
- **Android SDK** (Compile/Target SDK 35, Min SDK 26)
- Android Studio or Gradle CLI

### Commands

```bash
# Run unit tests
./gradlew :app:testDebugUnitTest

# Build release APK
./gradlew :app:assembleRelease
```

On Windows PowerShell:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease
```

> **Note on Release Signing**: `app/build.gradle.kts` currently signs `release` builds with the local `debug` signing config to support direct sideloading and automated CI builds. If you distribute a fork or publish to an app store, configure your own release keystore.

---

## Project Structure

```text
app/src/main/java/com/offlinesmstracking/sos/
├── domain/             # SOS models, contact validation, location fallback, message formatting
├── platform/           # Android LocationManagerCompat, SmsManager, composer fallback, SharedPreferences
├── ui/                 # Jetpack Compose SOS screen, ViewModel, fallback card
└── recovery/
    ├── domain/         # LOCATE/FINDMYPHONE protocol, request validation & processing
    ├── platform/       # BroadcastReceiver, WorkManager reply worker, AndroidKeyStore & replay stores
    └── ui/             # Find My Phone Compose screen & ViewModel
specs/                  # Feature specifications, plans, and acceptance checklists
```

---

## Emergency & Safety Disclaimer

Offline SMS Tracking is an independent open-source utility and **is not a replacement for official emergency services** (such as `911`, `112`, or local equivalents). SMS delivery depends on cellular network coverage, carrier availability, device battery, and OS permission settings. Always test your configuration with the built-in test message before relying on it.

---

## Contributing & License

Contributions are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) and [SECURITY.md](SECURITY.md) before submitting a pull request.

Licensed under the [MIT License](LICENSE).
