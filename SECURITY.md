# Security Policy

## Supported Versions

| Version | Supported |
| :--- | :--- |
| `0.1.0-mvp` (`main`) | Yes |

## Security Model Overview

Offline SMS Tracking handles sensitive capabilities (SMS sending/receiving and device location). Its current design relies on the following behavior and safeguards:

- **Offline-First SMS Core with Optional Map Tile Network Access**: Core SOS and SMS location recovery are designed to work with Wi-Fi and mobile data turned off as long as cellular SMS service is available and the relevant permissions are granted (cellular coverage, a location fix, and SMS delivery are not guaranteed). The app declares `INTERNET` and `ACCESS_NETWORK_STATE` for the optional embedded OpenStreetMap (`osmdroid`) map view to load uncached map tiles. The app does not operate its own backend server, though loading uncached map tiles contacts OpenStreetMap tile servers and tapping **Open Google Street View** hands off coordinates to Google Maps or a web browser.
- **Trusted-Number Whitelist (No Separate PIN)**: Incoming `check` (case-insensitive) SMS commands are authorized solely by matching the sender's phone number against the configured **Allowed Contacts** list (normalized digits / last 10 digits) and re-checking whitelist membership before replying. There is no separate PIN or passphrase check; because SMS caller ID can be spoofed on cellular networks, whitelist matching alone does not defend against caller-ID spoofing.
- **On-Device Storage**: Allowed contacts, SMS response format, cooldown timestamps, location history, and debug console logs are stored locally in private app `SharedPreferences` (`Context.MODE_PRIVATE`). They are not encrypted with `AndroidKeyStore`, and `android:allowBackup="true"` is currently set in [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml).
- **Per-Sender Cooldown (Rate Limiting)**: Processed `check` requests are tracked per sender in `RecoveryReplayStore` with a 15-second cooldown to prevent rapid duplicate or looped automated replies.
- **Sideload Signing**: Pre-built APKs published to GitHub Releases are currently signed with the CI debug keystore for convenience during MVP testing. Verify the source and workflow in [`.github/workflows/release-apk.yml`](.github/workflows/release-apk.yml) if you want reproducible/custom-signed builds.

## Reporting a Vulnerability

If you discover a security vulnerability (for example, a whitelist bypass, SMS spoofing or injection issue, or permission/privacy leak):

1. **Do not** open a public GitHub issue with exploit details.
2. Use **GitHub Private Vulnerability Reporting** (under the repository's **Security -> Advisories** tab) if enabled, or contact the maintainer directly via GitHub (`@mashudSCK`).
3. Include steps to reproduce, affected Android version/device, and potential impact.

We will acknowledge reports and work on a fix before public disclosure.
