# Offline SMS Tracking

An offline-first Android utility for **Emergency SOS** and **SMS Location Recovery** over plain cellular SMS. Core SOS and location recovery are designed to work with Wi-Fi and mobile data turned off as long as cellular SMS service is available and the relevant permissions are granted, while an optional embedded OpenStreetMap view can load map tiles when internet is available.

## Features

### 1. Emergency SOS
- **Hold-to-SOS + Accessible Confirmation**: Press and hold to trigger a cancellable countdown, or use the accessible confirmation path.
- **Automatic SMS Sending with Fallbacks**: Sends directly via Android `SmsManager` (`SEND_SMS`). If `SEND_SMS` is denied or unavailable, falls back to opening the default SMS composer (`ACTION_SENDTO`) and provides a copyable message card.
- **Bounded Location Resolution**:
  1. Attempts a fresh GPS/network fix within a bounded wait window.
  2. Falls back to the device's `Last known` location with its original timestamp.
  3. Falls back to `Location unavailable.` if no fix is available.
- **Test Message Mode**: Send a clearly labeled test SMS (`TEST: This is a test message from Offline SMS Tracking. No emergency.`) to verify your setup without triggering an alarm.

### 2. SMS Location Recovery (Allowed Contacts)
- **Two Ways to Request Location**:
  - Open an allowed contact in the **Whitelist** tab and tap **Request Location** (sends a `Check` SMS directly via `SmsManager`, or opens the default SMS composer if `SEND_SMS` is unavailable), **or**
  - Send a plain SMS containing `check` (case-insensitive) from any allowed contact's default messaging app.
- **Trusted-Number Whitelist (No Separate PIN)**: Incoming `check` commands are authorized by matching the sender's phone number against your configured **Allowed Contacts** list (normalized digits / last 10 digits). No separate PIN or passphrase is required. A 15-second per-sender cooldown helps prevent rapid duplicate or looped replies.
- **Configurable Reply Formats**: In the **Permissions** tab, choose how your phone replies to an authorized `check` SMS when a fresh or last-known location fix is available:
  - **Raw GPS data** (default): `<lat>, <lng>` (e.g., `6.6196644, 124.5972584`)
  - **Google Maps link**: `https://www.google.com/maps/search/?api=1&query=<lat>,<lng>`
  - If no fix is available within the 8-second wait window (and no cached fix exists), the reply is `Location unavailable.`.
- **History & Optional Map View**: Sent and received location updates are logged in the **History** tab. Tapping a contact in **Whitelist** (or an entry in **History**) displays the latest location on an embedded OpenStreetMap (`osmdroid`) map with an **Open Google Street View** shortcut. Loading uncached map tiles requires internet access, while the SMS request/reply flow itself does not.

### 3. Setup Overview
1. Open the **Permissions** tab and grant **Receive SMS** (which requests both `RECEIVE_SMS` and `SEND_SMS`), **Access Fine Location**, and **Background Location** ("Allow all the time") if you want replies while the app is closed.
2. Open the **Whitelist** tab and tap **+** to add trusted phone numbers to **Allowed Contacts**.
3. Optionally choose your preferred **SMS response format** (**Raw GPS data** or **Google Maps link**) and use **Get Current Location** or the **Debug Console** in the **Permissions** tab to check permissions and location behavior.
4. Open the **SOS** tab to configure your primary emergency contact and test with the built-in test message.

---

## Privacy & Permissions

Core SOS and SMS location recovery are designed to work over cellular SMS with Wi-Fi and mobile data turned off, provided cellular SMS service is available and the relevant permissions are granted. All contacts, location history, and debug logs are stored locally on-device in private app `SharedPreferences`.

[`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) also declares `INTERNET` and `ACCESS_NETWORK_STATE` for the optional embedded OpenStreetMap (`osmdroid`) map view to load uncached tiles. Tapping **Open Google Street View** hands off coordinates to Google Maps or a web browser.

| Permission | Why it is needed |
| :--- | :--- |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Attach coordinates to SOS messages and SMS location replies |
| `ACCESS_BACKGROUND_LOCATION` | Resolve location when replying to an incoming `check` SMS while the phone is locked or the app is in the background |
| `SEND_SMS` | Send SOS alerts, `Check` requests, and location replies directly over cellular SMS |
| `RECEIVE_SMS` | Listen for incoming `check` commands and location replies from allowed contacts |
| `INTERNET` | Load uncached OpenStreetMap tiles in the optional Contact Detail map view |
| `ACCESS_NETWORK_STATE` | Allow `osmdroid` to check network availability before requesting map tiles |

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
    ├── domain/         # `check` command & coordinate/Maps-link protocol, request validation & processing
    ├── platform/       # BroadcastReceiver (goAsync), SharedPreferences whitelist/history & cooldown stores
    └── ui/             # Whitelist, Contact Detail (OSM map), History & Permissions Compose screens & ViewModel
specs/                  # Feature specifications, plans, and acceptance checklists
```

---

## Emergency & Safety Disclaimer

Offline SMS Tracking is an independent open-source utility and **is not a replacement for official emergency services** (such as `911`, `112`, or local equivalents). Cellular coverage, a location fix, and SMS delivery are never guaranteed and depend on network availability, carrier behavior, device battery, GPS reception, and OS permission settings. Always test your configuration with the built-in test message before relying on it.

---

## Contributing & License

Contributions are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) and [SECURITY.md](SECURITY.md) before submitting a pull request.

Licensed under the [MIT License](LICENSE).
