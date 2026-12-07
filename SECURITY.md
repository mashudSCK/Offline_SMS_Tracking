# Security Policy

## Supported Versions

| Version | Supported |
| :--- | :--- |
| `0.1.0-mvp` (`main`) | Yes |

## Security Model Overview

Offline SMS Tracking handles sensitive capabilities (SMS sending/receiving and device location). Its design relies on the following safeguards:

- **Zero `INTERNET` permission**: The app cannot exfiltrate contacts, PINs, or location data over the network.
- **Secret PIN + Whitelist**: Incoming `LOCATE <PIN>` SMS commands are only honored when **both** the sender matches a configured trusted number and the PIN matches in constant time (`MessageDigest.isEqual`).
- **Keystore-Backed Storage**: The Find My Phone PIN is encrypted at rest using `AndroidKeyStore` (AES-256-GCM).
- **Replay Protection**: Processed locate requests are tracked in `RecoveryReplayStore` to prevent duplicate automated replies.
- **Sideload Signing**: Pre-built APKs published to GitHub Releases are currently signed with the CI debug keystore for convenience during MVP testing. Verify the source and workflow in [`.github/workflows/release-apk.yml`](.github/workflows/release-apk.yml) if you want reproducible/custom-signed builds.

## Reporting a Vulnerability

If you discover a security vulnerability (for example, a PIN bypass, SMS spoofing vector, or permission/privacy leak):

1. **Do not** open a public GitHub issue with exploit details.
2. Use **GitHub Private Vulnerability Reporting** (under the repository's **Security -> Advisories** tab) if enabled, or contact the maintainer directly via GitHub (`@mashudSCK`).
3. Include steps to reproduce, affected Android version/device, and potential impact.

We will acknowledge reports and work on a fix before public disclosure.
