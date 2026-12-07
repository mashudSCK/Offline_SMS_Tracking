# Verification Report: Offline SMS Tracking — Find My Phone Prototype

**Feature**: `002-find-my-phone-prototype`  
**Spec / Plan / Tasks / Quickstart**: [spec.md](./spec.md) | [plan.md](./plan.md) | [tasks.md](./tasks.md) | [quickstart.md](./quickstart.md)  
**Overall Status**: **Automated Checks PASS (32/32 prototype + 20/20 SOS); Physical Two-Phone Acceptance PENDING (Blocked — 0 physical phones attached)**

---

## 1. Build Under Test

| Field | Value |
|---|---|
| **Date** | `2026-12-06` |
| **Revision** | `untracked-working-tree` (no `.git` repository initialized) |
| **Module / Prototype Variant** | `:app` / `recoveryPrototypeDebug` (`applicationId = com.offlinesmstracking.sos.recovery`, `versionName = 0.1.0-mvp-recovery-proto`, `minSdk = 26`, `targetSdk = 35`) |
| **Prototype APK Path** | `C:\Hobby\Offline_SMS_Tracking\app\build\outputs\apk\recoveryPrototype\debug\app-recoveryPrototype-debug.apk` |
| **Prototype APK Size / SHA-256** | `9,259,313` bytes / `BC4CD214BBF622D4C65DEA1A3130D374F11624A6A218351BC5C76D695D3D9741` |
| **SOS Regression Variant** | `:app` / `sosDebug` (`applicationId = com.offlinesmstracking.sos`) |
| **SOS APK Path / SHA-256** | `C:\Hobby\Offline_SMS_Tracking\app\build\outputs\apk\sos\debug\app-sos-debug.apk` (`8,780,725` bytes) / `403719D7D42250BDD9CABFFEAC9E43D32DC76D066DE6EBDB89C60173B064B29F` |

---

## 2. Automated Checks & Security Review

- **Exact command**:
  ```powershell
  .\gradlew.bat :app:testRecoveryPrototypeDebugUnitTest :app:assembleRecoveryPrototypeDebug :app:testSosDebugUnitTest :app:assembleSosDebug --rerun-tasks --console=plain
  ```
- **Exit status**: `0` (`BUILD SUCCESSFUL` in 3m 4s; 82/82 actionable tasks executed fresh)
- **Test counts**:
  - **`recoveryPrototypeDebug`**: **32 passed, 0 failed, 0 errors, 0 skipped**
  - **`sosDebug` (SOS regression)**: **20 passed, 0 failed, 0 errors, 0 skipped**

| Test Suite | Passed | Failed | Skipped | Verified Coverage |
|---|---:|---:|---:|---|
| `RecoveryProtocolTest` | 4 | 0 | 0 | Valid `FMP1|REQ` & `FMP1|RES` formatting/parsing (≤ 160 chars), `HmacSHA256` signing/verification, tampered request/reply rejection, ordinary SMS ignored. |
| `RecoveryRequestValidatorTest` | 4 | 0 | 0 | Valid paired request, unpaired sender, tampered HMAC, expired (> 5m), revoked/disabled pairing, replay after simulated restart, 5m rate limiting, and **concurrent duplicates** (8 parallel coroutines → strictly 1 accepted). |
| `RecoveryRequestProcessorTest` | 4 | 0 | 0 | Fresh fix correlated reply, `"Last known"` preserving original fix timestamp, `"Location unavailable."`, pre-send revocation recheck → 0 replies, rejected requests skipping location lookup, and requester 90s `"No reply yet."` timeout + authenticated reply correlation. |
| `ContactValidatorTest` | 3 | 0 | 0 | SOS recipient validation (usable with recovery disabled). |
| `SosMessageFormatterTest` | 5 | 0 | 0 | SOS message formatting regression. |
| `LocationFallbackResolverTest` | 6 | 0 | 0 | Shared location fallback resolver regression. |
| `SosStateHolderTest` | 6 | 0 | 0 | SOS hold/accessible/countdown/cancellation regression. |

### Security & Privacy Review Check (`security-audit` Guidance)
- **Permission isolation**: Merged `sosDebug` manifest contains only `ACCESS_FINE_LOCATION` and `ACCESS_COARSE_LOCATION` (zero `RECEIVE_SMS`, `SEND_SMS`, `ACCESS_BACKGROUND_LOCATION`, or `INTERNET`). Merged `recoveryPrototypeDebug` adds `RECEIVE_SMS`, `SEND_SMS`, and `ACCESS_BACKGROUND_LOCATION` only for the private prototype, still with zero `INTERNET` permission.
- **Pairing & disclosure controls**: `RecoveryKeystoreStore` wraps the 256-bit secret with `AndroidKeyStore` AES-256-GCM separately from `SosPreferences`; `RecoveryProtocol` uses constant-time `MessageDigest.isEqual`; `RecoveryReplayStore` uses synchronized `SharedPreferences.commit()`; `RecoveryRequestProcessor` rechecks revocation/expiry before sending; `RecoveryHistoryStore` persists zero full phone numbers, zero precise coordinates, and zero secrets.

### Cases Still Requiring Real-Device Evidence
1. `AndroidKeyStore` AES-256-GCM wrap/unwrap and `SharedPreferences.commit()` across real process death on physical devices.
2. Locked-phone `SMS_RECEIVED_ACTION` broadcast receipt, expedited `WorkManager` execution, background GPS vs Android background location limits, and `SmsManager` reply delivery (`FMP-1`–`FMP-5`).
3. Idle + Battery Saver behavior on physical OEM hardware (`FMP-2`).

---

## 3. Devices and Conditions

- **ADB check**: `adb devices -l` returned only `emulator-5554` (`sdk_gphone64_x86_64`) — **0 physical Android phones with active cellular SMS attached**.
- **Blocker**: Physical two-phone locked-phone testing requires two physical Android phones with active SIMs, Wi-Fi and mobile data turned off, RCS inactive, and manual pairing/testing.

| Role | Phone Model | Android Version | Carrier | Messaging App | Permission Grants (`RECEIVE_SMS`, `SEND_SMS`, `Bg Location`) |
|---|---|---|---|---|---|
| **Phone A** | _Unavailable (Pending)_ | _Pending_ | _Pending_ | _Pending_ | _Pending_ |
| **Phone B** | _Unavailable (Pending)_ | _Pending_ | _Pending_ | _Pending_ | _Pending_ |

---

## 4. Physical Two-Phone Test Results *(All Pending — Redact Phone Numbers, Precise Coordinates & Pairing Material)*

| Run | Sender → Owner | Lock and power state | Expected | Observed | Request-to-reply time or observation window | Fix age | Result |
|---|---|---|---|---|---|---|---|
| Baseline 1 | Phone B → Phone A | Locked, app in background, normal power | 1 authenticated correlated reply within 90s without unlocking A (≥ 1 fresh outdoor fix/role) | Not run — 0 physical phones attached | Pending | Pending | **Pending** |
| Baseline 2 | Phone B → Phone A | Locked, app in background, normal power | 1 authenticated correlated reply within 90s without unlocking A | Not run — 0 physical phones attached | Pending | Pending | **Pending** |
| Baseline 3 | Phone B → Phone A | Locked, app in background, normal power | 1 authenticated correlated reply within 90s without unlocking A | Not run — 0 physical phones attached | Pending | Pending | **Pending** |
| Baseline 4 (Swap) | Phone A → Phone B | Locked, app in background, normal power | 1 authenticated correlated reply within 90s without unlocking B (≥ 1 fresh outdoor fix/role) | Not run — 0 physical phones attached | Pending | Pending | **Pending** |
| Baseline 5 (Swap) | Phone A → Phone B | Locked, app in background, normal power | 1 authenticated correlated reply within 90s without unlocking B | Not run — 0 physical phones attached | Pending | Pending | **Pending** |
| Baseline 6 (Swap) | Phone A → Phone B | Locked, app in background, normal power | 1 authenticated correlated reply within 90s without unlocking B | Not run — 0 physical phones attached | Pending | Pending | **Pending** |
| Idle & Battery Saver | Phone B → Phone A | Locked, idle, Battery Saver ON | Record SMS receipt, bg execution, location access, and reply delivery separately | Not run — 0 physical phones attached | Pending | Pending | **Pending** |
| Fallback — Last known | Phone B → Phone A | Locked; fresh fix prevented, permitted saved fix exists | Correlated reply says `"Last known"` with original fix timestamp | Not run — 0 physical phones attached | Pending | Pending | **Pending** |
| Fallback — Unavailable | Phone B → Phone A | Locked; fresh fix prevented, no permitted saved fix | Correlated reply says `"Location unavailable."` | Not run — 0 physical phones attached | Pending | N/A | **Pending** |
| Rejected — Unpaired | Unpaired → Phone A | Locked | 0 replies; confirm owner history logged rejection (distinguish from undelivered SMS) | Not run — 0 physical phones attached | Pending | N/A | **Pending** |
| Rejected — Tampered | Phone B (tampered) → Phone A | Locked | 0 replies; confirm owner history logged `TAMPERED_AUTH` | Not run — 0 physical phones attached | Pending | N/A | **Pending** |
| Rejected — Replayed | Phone B (replay ID) → Phone A | Locked | 0 replies; confirm owner history logged `REPLAY_DUPLICATE` | Not run — 0 physical phones attached | Pending | N/A | **Pending** |
| Rejected — Expired | Phone B (expired) → Phone A | Locked | 0 replies; confirm owner history logged `EXPIRED` | Not run — 0 physical phones attached | Pending | N/A | **Pending** |
| Rejected — Revoked | Phone B (post-revoke) → Phone A | Locked (after revoke) | 0 replies; confirm owner history logged `DISABLED_OR_REVOKED` | Not run — 0 physical phones attached | Pending | N/A | **Pending** |
| Delayed / Unanswered SMS | Phone B → Phone A | Out of SMS service → restored after 5m expiry | B shows `"No reply yet."` after 90s; 0 replies if delayed SMS arrives after expiry (record if arrived) | Not run — 0 physical phones attached | Pending | N/A | **Pending** |

---

## 5. Final Status & `tasks.md` Alignment

- **Passed (Automated)**:
  - All 32 `recoveryPrototypeDebug` JVM unit tests and all 20 `sosDebug` regression unit tests passed fresh (`--rerun-tasks`).
  - Both debug APKs assembled cleanly with verified manifest permission isolation.
- **Pending (Blocked on Physical Hardware)**:
  - `FMP-1` (Locked baseline), `FMP-2` (Idle & Battery Saver), `FMP-3` (Location fallback on-device), `FMP-4` (Rejected requests on-device), and `FMP-5` (Out of service / delayed SMS) remain **Pending**.
- **`tasks.md` status**:
  - `T001`–`T003` and `T005`–`T018` remain checked `[x]` (verified fresh).
  - `T004` (device execution-path gate) and `T019`–`T024` (physical two-phone acceptance) remain unchecked `[ ]` (`PENDING`) until executed on two physical Android phones and redacted evidence is recorded.
