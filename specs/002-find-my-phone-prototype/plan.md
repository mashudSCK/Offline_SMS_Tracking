# Implementation Plan: Offline SMS Tracking — Find My Phone Android Prototype

> **For agentic workers:** Do not implement code from this document until `/speckit-tasks` is generated and approved. Code changes belong in `/speckit-implement`.

**Branch**: `002-find-my-phone-prototype` | **Date**: 2026-12-06 | **Spec**: [spec.md](./spec.md) | **Quickstart**: [quickstart.md](./quickstart.md)

---

## Repository Inspection & Skill Availability

### Existing Codebase Findings (Reused via Ponytail)
- Inspected `c:\Hobby\Offline_SMS_Tracking`: single Android `:app` module (`app/build.gradle.kts`, `minSdk = 26`, `targetSdk = 35`, Kotlin `2.0.21`, Jetpack Compose BOM `2024.10.01`, Material 3, `androidx.core:core-ktx:1.15.0`, JUnit 4, `kotlinx-coroutines-test`, Gradle `8.13` wrapper).
- Existing SOS MVP (`app/src/main/AndroidManifest.xml`) declares **only** `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, and `<queries>` for `ACTION_SENDTO` `smsto:` (zero `INTERNET`, zero `SEND_SMS`, zero `RECEIVE_SMS`, zero Play Services).
- Directly reusable existing components:
  - `LocationFix`, `LocationResolution`, `LocationFallbackResolver` (`app/src/main/java/com/offlinesmstracking/sos/domain/LocationFallbackResolver.kt`)
  - `SosMessageFormatter` coordinate/accuracy/timestamp formatting helpers (`app/src/main/java/com/offlinesmstracking/sos/domain/SosMessageFormatter.kt`)
  - `ContactValidator` (`app/src/main/java/com/offlinesmstracking/sos/domain/ContactValidator.kt`)
  - `SosPreferences` (`SosStorage`) for last-known fix persistence (`app/src/main/java/com/offlinesmstracking/sos/platform/SosPreferences.kt`)

### Skill Availability in Antigravity

| Skill | Status | Application in This Plan |
|---|---|---|
| **Spec Kit** | Available (`.specify/`, `specify` CLI) | Maps each implementation step and test to `FMP-1`–`FMP-5` and `FR-001`–`FR-013`. |
| **Ponytail** | **Unavailable in Antigravity's loaded skill list** *(read directly from `~/.codex/skills/ponytail/SKILL.md`)* | Reuses the single `:app` module, Compose UI, `LocationFallbackResolver`, and `LocationFix` model; keeps scope strictly to one owner phone, one paired device, and one reply per accepted request. |
| **Superpowers — TDD** | Available | Red-Green-Refactor unit tests for request parsing, HMAC authentication, expiry, atomic replay protection, revocation, rate limiting, and location fallback. |
| **Superpowers — Systematic Debugging** | Available | Isolates the four failure boundaries (SMS receipt, background execution, location availability, reply delivery) when physical phones behave differently. |
| **Superpowers — Verification Before Completion** | Available | Requires fresh Gradle unit-test/APK output and recorded physical two-phone runs before marking locked-phone recovery as working. |
| **Security / Privacy Review (`security-audit`)** | Available *(Guidance mode)* | Reviewed pairing secret protection (Android Keystore AES-256-GCM), HMAC-SHA256 request & reply verification (`MessageDigest.isEqual`), atomic replay persistence, pre-send revocation/expiry recheck, silent rejection, and redacted diagnostics. |
| **Caveman** | Available | Concise internal updates; plain-English consent copy and device test instructions. |

---

## Architecture & Permission Isolation

### Flavor-Scoped Permissions (Zero Regression to SOS MVP)
To keep `001-android-sos-mvp` completely untouched in permissions and behavior without adding extra Gradle modules, `app/build.gradle.kts` adds one product-flavor dimension (`mode`):

- **`sos` flavor (default)**: Keeps `app/src/main/AndroidManifest.xml` unchanged (`ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `smsto:` `<queries>` only). Zero `RECEIVE_SMS`, zero `SEND_SMS`, zero `ACCESS_BACKGROUND_LOCATION`.
- **`recoveryPrototype` flavor (private test build)**: Merges `app/src/recoveryPrototype/AndroidManifest.xml` adding `RECEIVE_SMS`, `SEND_SMS`, `ACCESS_BACKGROUND_LOCATION`, and `RecoverySmsReceiver` (`android.provider.Telephony.SMS_RECEIVED`), plus `recoveryPrototypeImplementation("androidx.work:work-runtime-ktx:2.9.1")` for bounded background execution. Uses `applicationIdSuffix = ".recovery"` (or same ID — see Open Decisions) so the private prototype is clearly distinguished from SOS.

### Security & Cryptographic Design (`security-audit` Guidance)
- **Keystore-backed pairing storage (`RecoveryKeystoreStore`)**: Generates a non-exportable AES-256-GCM master key in `AndroidKeyStore` (`KeyGenParameterSpec`, `PURPOSE_ENCRYPT or PURPOSE_DECRYPT`, `BLOCK_MODE_GCM`, `ENCRYPTION_PADDING_NONE`) to encrypt/decrypt the 256-bit shared pairing secret stored in dedicated `SharedPreferences` (`recovery_keystore_prefs`). Zero third-party crypto dependencies.
- **Standard cryptographic message authentication (`RecoveryProtocol`)**:
  - Uses standard `javax.crypto.Mac` (`HmacSHA256`) and constant-time comparison (`java.security.MessageDigest.isEqual`).
  - Compact plain-text GSM-7 SMS wire format (single SMS segment):
    - **Request**: `FMP1|REQ|<reqId>|<epochSec>|<hmac16Hex>` (HMAC over `"REQ|<reqId>|<epochSec>"`)
    - **Reply**: `FMP1|RES|<reqId>|<FRESH|LAST|UNAVAIL>|<payload>|<hmac16Hex>` (HMAC over `"RES|<reqId>|<status>|<payload>"`)
  - Both owner (on request) and requester (on reply) verify the HMAC and `reqId` before accepting or displaying location data.
- **Atomic replay & rate-limit gate (`RecoveryReplayStore`)**:
  - Uses synchronized in-memory lock + synchronous `SharedPreferences.edit().commit()` (not async `apply()`) so concurrent duplicate SMS deliveries or immediate process restarts cannot trigger a second reply.
  - Prunes expired request IDs older than `expiry + clockSkew` on write.
- **Redacted diagnostics (`RecoveryHistoryStore`)**:
  - Records only `timestampMillis`, `requestId` (if parsed), `decision` (`Accepted`/`Rejected`), `stage` (`SmsReceived`, `BgExecuted`, `LocationResolved`, `ReplySent`), `reason`, and `replyDispatched`.
  - **Never** stores full phone numbers, precise coordinates, or pairing secrets in history or logs.

---

## Project Structure (Additions to Existing `:app` Module)

```text
app/
├── build.gradle.kts                                         # Adds flavorDimensions += "mode" (sos, recoveryPrototype)
└── src/
    ├── main/java/com/offlinesmstracking/sos/
    │   └── (existing SOS MVP files — reused unchanged)
    ├── recoveryPrototype/
    │   ├── AndroidManifest.xml                              # RECEIVE_SMS, SEND_SMS, ACCESS_BACKGROUND_LOCATION, RecoverySmsReceiver
    │   └── java/com/offlinesmstracking/sos/recovery/
    │       ├── domain/
    │       │   ├── RecoveryModels.kt                        # RecoveryConfig, RecoveryRequest, RecoveryReply, HistoryEntry, ValidationOutcome
    │       │   ├── RecoveryProtocol.kt                      # Parser, serializer, HmacSHA256 signer/verifier (constant-time)
    │       │   ├── RecoveryRequestValidator.kt              # Validates pairing, HMAC, expiry, atomic replay, rate limit BEFORE location
    │       │   └── RecoveryRequestProcessor.kt              # Bounded location resolve + pre-send expiry/revocation recheck + single reply
    │       ├── platform/
    │       │   ├── RecoveryKeystoreStore.kt                 # AndroidKeyStore AES-256-GCM wrapped pairing secret + config
    │       │   ├── RecoveryReplayStore.kt                   # Synchronized commit()-backed seen-IDs + lastReplyAt store
    │       │   ├── RecoveryHistoryStore.kt                  # Redacted local request history (no numbers/coords/secrets)
    │       │   ├── RecoverySmsSender.kt                     # Native SmsManager wrapper (API 26–35)
    │       │   ├── RecoverySmsReceiver.kt                   # BroadcastReceiver -> filters FMP1|REQ & FMP1|RES -> enqueues expedited WorkManager
    │       │   └── RecoveryReplyWorker.kt                   # CoroutineWorker executing validation -> location -> recheck -> single SMS reply
    │       └── ui/
    │           ├── RecoveryViewModel.kt                     # Owner setup, pairing/revocation, requester send + 90s "No reply yet." wait timer
    │           └── RecoveryScreen.kt                        # Opt-in consent, pairing, enabled status, local history, revoke, requester test card
    └── testRecoveryPrototype/java/com/offlinesmstracking/sos/recovery/
        ├── RecoveryProtocolTest.kt                          # Request/reply parsing, HMAC verification, tampered payload rejection
        ├── RecoveryRequestValidatorTest.kt                  # Unpaired, tampered, expired, clock skew, replay, concurrent duplicates, rate limit, revoked
        └── RecoveryRequestProcessorTest.kt                  # Fresh, LastKnown (original timestamp), Unavailable, background-blocked fallback, pre-send revoke/expiry recheck
```

---

## Kotlin Implementation Sequence

### Step 1: Prove the Android Execution Path First (Diagnostic Spike Gate)

**Goal:** Before committing to complex background architecture, verify the four distinct Android execution boundaries on the target physical phones using the `recoveryPrototype` debug build:
1. **Incoming SMS (`RECEIVE_SMS`)**: `RecoverySmsReceiver` receives `SMS_RECEIVED_ACTION` while Phone A is locked and backgrounded and logs `SmsReceived` (redacted).
2. **Background execution**: `RecoverySmsReceiver` enqueues an expedited `OneTimeWorkRequest` (`RecoveryReplyWorker`) without attempting to start a `location` Foreground Service from the background. *(Critical Android 14+ constraint: holding `ACCESS_BACKGROUND_LOCATION` does NOT authorize starting a `FOREGROUND_SERVICE_TYPE_LOCATION` FGS from an `SMS_RECEIVED` broadcast; therefore the prototype runs bounded `LocationManagerCompat.getCurrentLocation` inside the expedited worker and falls back cleanly if the OS blocks fresh background GPS.)*
3. **Background location access**: Verify `ACCESS_FINE_LOCATION` + `ACCESS_COARSE_LOCATION` + `ACCESS_BACKGROUND_LOCATION` ("Allow all the time") on the target Android version (`minSdk 26`, `targetSdk 35`).
4. **Outgoing SMS (`SEND_SMS`)**: Verify `SmsManager.sendTextMessage` transmits one correlated SMS while Phone A remains locked.

**How the private test build obtains `RECEIVE_SMS` and `SEND_SMS`:**
- Installing via **`adb install -r`** bypasses Android 13+'s sideloaded "Restricted settings" block so `RECEIVE_SMS` and `SEND_SMS` can be granted via runtime prompt or `adb shell pm grant`.
- If installed manually via file manager/APK sideload on Android 13+, the tester must first open **App Info → ⋮ → Allow restricted settings**, then grant SMS permissions.
- **Google Play policy separation**: Google Play's physical-safety exception lists `SEND_SMS` for emergency alerts; Find My Phone recovery eligibility is evaluated separately before any public Play Store release is ever proposed.
- **Blocker gate**: Record any OS/OEM blocker (e.g., Xiaomi/Samsung background kill, missing FGS exemption, or carrier SMS delay) in `quickstart.md` before expanding beyond the prototype.

---

### Step 2: Owner-Controlled Recovery Setup & Keystore Storage

**Goal:** Add a compact **Recovery** tab/screen inside the `recoveryPrototype` flavor (leaving the existing SOS screen and permissions intact).
- **Explicit opt-in consent copy (plain English)**:
  > *"Find My Phone recovery is off by default. If you turn it on and pair one trusted recovery phone, that paired phone can request a single SMS reply with your location even while this phone is locked. You can revoke recovery access at any time without internet."*
- **Pairing flow (offline, both phones unlocked)**:
  1. Owner enables recovery on Phone A and generates a one-time pairing code (encoding a 256-bit random secret + short checksum, entered/copied out-of-band on Phone B while both phones are together).
  2. Owner enters Phone B's phone number + optional label on Phone A; Phone B enters Phone A's phone number + the pairing code.
  3. Pairing replaces any previous paired device (strictly 1 paired device).
  4. Pairing secret is encrypted with the `AndroidKeyStore` AES-256-GCM key and stored separately from `SosPreferences`'s `PrimarySosContact`.
- **Visible owner status & revocation**:
  - Always displays: `Recovery: Enabled / Disabled`, paired device label (masked/redacted number in shared logs), and scrollable local request history.
  - One-tap **Revoke Recovery Access** clears the active pairing and secret immediately offline and logs a `Revoked` history entry.

---

### Step 3: Validate Request Before Accessing Location (TDD)

**Goal:** Parse and authenticate every inbound `FMP1|REQ|...` SMS strictly **before** touching location APIs.
- **Validation pipeline (`RecoveryRequestValidator`)**:
  1. Ignore ordinary SMS not starting with `FMP1|REQ|`.
  2. Verify recovery is `Enabled` and an active pairing exists (else silent drop + log `Revoked`/`Disabled`).
  3. Normalize sender and verify it matches the paired number (else silent drop + log `Unpaired`).
  4. Verify `HmacSHA256` tag in constant time (`MessageDigest.isEqual`) over `"REQ|<reqId>|<epochSec>"` (else silent drop + log `Tampered`).
  5. Verify expiry: `nowSec - reqEpochSec <= 300` and `reqEpochSec - nowSec <= 120` (else silent drop + log `Expired`).
  6. **Atomic replay & rate-limit reservation** (`RecoveryReplayStore.tryReserve(reqId, nowMillis, cooldownMillis)`): synchronized + `SharedPreferences.edit().commit()`. If `reqId` already exists → silent drop + log `Replay`. If `nowMillis - lastReplyAt < 300_000L` → silent drop + log `RateLimited`.
- **Pre-send recheck**: Inside `RecoveryRequestProcessor`, immediately before invoking `SmsManager`, recheck that recovery is still `Enabled`, pairing has not been revoked/changed, and the request has not expired while waiting for GPS.

---

### Step 4: Resolve Location, Send One Correlated Reply & Requester Wait UX (TDD)

**Goal:** Resolve location within the remaining request window, send one authenticated correlated reply, and verify replies on the requester phone.
- **Bounded location resolution**:
  - Compute `effectiveWaitMillis = min(20_000L, remainingRequestExpiryMillis)`.
  - Reuse `LocationFallbackResolver` (with `freshnessThresholdMillis = 60_000L`) and `AndroidLocationFetcher`.
  - Outcomes:
    - `Fresh(fix)` → `FMP1|RES|<reqId>|FRESH|<lat>,<lon>,<acc>,<fixEpochSec>|<hmac>`
    - `LastKnown(fix)` (timeout, location disabled, or background GPS blocked when a permitted saved fix exists) → `FMP1|RES|<reqId>|LAST|<lat>,<lon>,<acc>,<origFixEpochSec>|<hmac>` (rendered on requester as `"Last known"` with original fix timestamp)
    - `Unavailable` (no permitted saved fix or location permission denied/revoked) → `FMP1|RES|<reqId>|UNAVAIL||<hmac>` (rendered on requester as `"Location unavailable."`)
- **Requester-side verification & timeout**:
  - When Phone B sends a request, it stores the active `requestId` and starts a **90-second** wait timer.
  - When `RecoverySmsReceiver` sees `FMP1|RES|<reqId>|...`, it verifies the HMAC with Phone B's Keystore-backed pairing secret and matches `reqId`; unauthenticated/tampered replies are ignored.
  - If 90 seconds elapse without a valid correlated reply, Phone B displays **`"No reply yet."`** (plainly noting Phone A may be out of coverage, powered off, or unable to reply). Late valid replies arriving after 90s are still displayed with their original fix timestamp.

---

### Step 5: Automated Checks & Build Commands

**Unit Tests (`app/src/testRecoveryPrototype/...`)**:
- `RecoveryProtocolTest`: round-trip request/reply formatting, valid HMAC verification, tampered request/reply rejection, ordinary SMS ignored.
- `RecoveryRequestValidatorTest`: valid request, unpaired sender, tampered HMAC, expired request, clock-skew boundary, replayed request ID, **concurrent duplicate requests** (verifying atomic lock allows only 1), rate-limited burst, revoked/disabled state.
- `RecoveryRequestProcessorTest`: `Fresh` fix, `LastKnown` fallback preserving original timestamp, `Unavailable` fallback, background-blocked location fallback, and pre-send revocation/expiry recheck producing 0 SMS sends.

**Actual Repository Gradle Commands (Windows PowerShell)**:
- Run prototype unit tests and assemble private prototype debug APK:
  ```powershell
  .\gradlew.bat :app:testRecoveryPrototypeDebugUnitTest :app:assembleRecoveryPrototypeDebug
  ```
- Regression check existing SOS MVP (confirming unchanged permissions and 20/20 SOS unit tests):
  ```powershell
  .\gradlew.bat :app:testSosDebugUnitTest :app:assembleSosDebug
  ```

---

## Acceptance Criteria Traceability Matrix

| Spec Criterion | Automated Check (JVM Unit Test) | Physical Two-Phone Test ([quickstart.md](./quickstart.md)) |
|---|---|---|
| **FMP-1 (Locked baseline, 3 + 3 swapped, ≥ 1 fresh fix/role)** | `RecoveryProtocolTest`, `RecoveryRequestProcessorTest.freshFixSendsOneCorrelatedReply` | **Case 1 — Locked Baseline** *(PENDING)* |
| **FMP-2 (Idle & Battery Saver)** | N/A (OS power-management behavior) | **Case 2 — Idle & Battery Saver** *(PENDING, separate from baseline)* |
| **FMP-3 (Location fallback: `"Last known"` + orig time, `"Location unavailable."`)** | `RecoveryRequestProcessorTest.lastKnownPreservesOriginalTimestamp`, `RecoveryRequestProcessorTest.unavailableWhenNoPermittedFix`, `RecoveryRequestProcessorTest.backgroundBlockedFallsBackCleanly` | **Case 3 — Location Fallback** *(PENDING)* |
| **FMP-4 (Rejected requests: unpaired, tampered, replay, expired, revoked)** | `RecoveryRequestValidatorTest` (all 5 cases + concurrent duplicate test), `RecoveryRequestProcessorTest.preSendRevokeOrExpirySendsZeroReplies` | **Case 4 — Rejected Requests** *(PENDING; distinguishes confirmed rejection from undelivered SMS via owner local history)* |
| **FMP-5 (Out of service → `"No reply yet."`; delayed expired SMS → 0 replies)** | `RecoveryRequestValidatorTest.rejectsExpiredRequest`, requester wait-window timer unit test | **Case 5 — Loss of SMS Service** *(PENDING)* |

---

## Proposed Prototype Defaults & Unresolved Decisions

### Proposed Measurable Defaults (Carried from Spec for Confirmation)
- **Request expiry**: **5 minutes** (`300s`) from creation, with **±2 minutes** (`120s`) offline clock-skew tolerance.
- **Requester reply wait window**: **90 seconds** before displaying `"No reply yet."`.
- **Owner fresh location wait bound**: **20 seconds** (clamped to remaining request expiry window).
- **Location freshness threshold**: **60 seconds** (`now - fixTime <= 60s` = fresh; older permitted saved fix = `"Last known"`).
- **Rate limit**: **At most 1 reply per 5 minutes** (`300s`).

### Unresolved Decisions (Confirm Before `/speckit-tasks` / `/speckit-implement`)
1. **Prototype `applicationId`**: Should `recoveryPrototype` use `applicationIdSuffix = ".recovery"` (`com.offlinesmstracking.sos.recovery`) so both the SOS MVP APK and Find My Phone prototype APK can be installed side-by-side on the same test phones, or share `com.offlinesmstracking.sos`? *(Recommended: `.recovery` suffix for safe side-by-side testing.)*
2. **Pairing exchange UX**: For the offline prototype, is copying/typing a short base32 pairing code (e.g., 24–32 chars formatted in 4-char groups) sufficient, or do you want a QR code scanner/generator added? *(Recommended per Ponytail: plain copy/type pairing code first to avoid adding camera/ZXing dependencies in the prototype.)*
3. **Target Android versions of the two physical test phones**: Confirm Android versions and OEMs (e.g., Pixel, Samsung, Xiaomi) once connected, as Android 13+ restricted settings and OEM battery-saver rules directly affect `FMP-1` and `FMP-2`.
4. **Google Play distribution decision**: Remains deferred until `FMP-1`–`FMP-5` pass on physical hardware and Google Play's SMS / background-location policy eligibility is evaluated separately.
