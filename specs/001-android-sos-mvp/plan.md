# Implementation Plan: Android SOS MVP (Offline SMS Tracking)

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` or `superpowers:executing-plans` to implement this plan after review. Do not start implementation until this plan is approved.

**Branch**: `001-android-sos-mvp` | **Date**: 2026-12-04 | **Spec**: [spec.md](./spec.md) | **Quickstart**: [quickstart.md](./quickstart.md)

---

## Repository Inspection & Skill Availability

### Repository State
- Inspected `c:\Hobby\Offline_SMS_Tracking`: this is a **new repository** containing only Spec Kit scaffolding (`.specify/`, `.gemini/`) and feature documentation under `specs/001-android-sos-mvp/`.
- No existing Android Gradle project, Kotlin source files, UI stack, or settings storage exist yet.
- Following **Ponytail**, this plan proposes the smallest viable native Android setup: **Kotlin, Jetpack Compose (Material 3), one `:app` module, and native Android APIs** (`SharedPreferences`, `LocationManagerCompat`, `Intent.ACTION_SENDTO`, `ClipboardManager`) with **zero Google Play Services dependencies** and **no `INTERNET` or `SEND_SMS` permissions**.

### Skill Availability Check
| Requested Skill | Status in Antigravity | How It Is Applied Here |
|---|---|---|
| **Spec Kit** | Available (`.specify/` + `.gemini/commands/speckit.*.toml` + `specify` CLI) | Maps every requirement and acceptance criterion to an automated unit test or physical two-phone test and captures device verification in [quickstart.md](./quickstart.md). |
| **Ponytail** | **Not registered in Antigravity's loaded skill list** *(found outside Antigravity at `~/.codex/skills/ponytail/SKILL.md` and read directly)* | Applied by stated purpose: one `:app` module, Kotlin + Jetpack Compose, native Android APIs, fewest files and abstractions needed for testability. |
| **Superpowers — test-driven development** | Available (`test-driven-development`) | Enforces Red-Green-Refactor: focused JVM unit tests for message formatting, location fallback, contact validation, and countdown cancellation are written and watched fail before production code. |
| **Superpowers — systematic debugging** | Available (`systematic-debugging`) | Required whenever SMS handoff or GPS/location behavior differs across physical phones: reproduce, trace component boundaries, test one hypothesis, and verify on the affected phone. |
| **Superpowers — verification before completion** | Available (`verification-before-completion`) | No passing or completion claims without fresh Gradle test output or recorded physical two-phone evidence. |
| **Caveman** | Available (`caveman`) | Applied to concise internal progress updates; the plan, permission rationale copy, and test instructions are written in clear, complete sentences. |

---

## Summary & Architecture

**Goal:** Build a minimal, offline-first Android SOS MVP that lets a user with mobile data and Wi-Fi turned off save one primary SOS contact, trigger an SOS (by holding or via an accessible confirmation path), acquire a bounded foreground location fix with deterministic fallback, and hand off a prefilled plain-text SMS to Android's default messaging app.

**Architecture:** One Android `:app` module with a clean split between pure-Kotlin logic (tested on the JVM without an emulator) and thin native Android platform wrappers:

- **Pure Kotlin (`domain/`)**: `Models`, `ContactValidator`, `SosMessageFormatter`, `LocationFallbackResolver`, and `SosStateHolder` (hosted inside a single `SosViewModel` so countdown and handoff state survive screen rotation without duplicating drafts).
- **Native Android wrappers (`platform/`)**:
  - `SosPreferences` (`SharedPreferences` for one primary contact and one last-known location fix).
  - `AndroidLocationFetcher` (`LocationManagerCompat.getCurrentLocation` with `GPS_PROVIDER` + `CancellationSignal` wired to coroutine cancellation).
  - `AndroidSmsComposer` (`Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(recipient)}"))` + `putExtra("sms_body", body)`).
- **UI (`ui/`)**: One Compose screen (`SosScreen`) with contact setup, test text button, hold-to-SOS button, accessible Tap & Confirm dialog, single-use cancellable countdown panel, honest `"Message prepared"` status banner, and a copyable fallback card using native `ClipboardManager` if the SMS composer cannot open.

---

## Technical Context

- **Language / Runtime**: Kotlin 2.0+ / JVM 17
- **Target Platform**: Android (`minSdk = 26` / Android 8.0, `targetSdk = 35`)
- **Project Type**: Single-module Android app (`:app`)
- **UI Stack**: Jetpack Compose + Material 3 (`androidx.compose.material3`), `androidx.activity:activity-compose`, `androidx.lifecycle:lifecycle-viewmodel-compose`
- **Native Android APIs**:
  - `android.content.SharedPreferences` (primary contact + last-known fix)
  - `android.location.LocationManager` via `androidx.core.location.LocationManagerCompat.getCurrentLocation` (foreground GPS fix with `CancellationSignal`)
  - `android.content.Intent` (`ACTION_SENDTO` + `smsto:` URI + `sms_body` extra)
  - `android.content.ClipboardManager` (copyable fallback when composer cannot open)
  - Android TalkBack semantics (`Modifier.semantics`) and system font scaling
- **Manifest Permissions**: `ACCESS_FINE_LOCATION` and `ACCESS_COARSE_LOCATION` only. Explicitly **no `INTERNET`** and **no `SEND_SMS`**. Includes `<queries>` for `ACTION_SENDTO` with `smsto:` scheme for Android 11+ package visibility.
- **Testing**: JUnit 4 + `kotlinx-coroutines-test` for fast JVM unit tests; physical two-phone acceptance tests in [quickstart.md](./quickstart.md) (`PENDING`).

---

## Constitution Check

- `.specify/memory/constitution.md` currently contains the default Spec Kit template with no project-specific constitution ratified yet.
- Applied baseline engineering gates: single `:app` module, zero external network dependencies, TDD for all non-trivial domain logic, honest status reporting, and full verification evidence before claiming completion. No violations.

---

## Acceptance Criteria Traceability Matrix

| Spec Requirement / Acceptance Criterion | Automated Check (JVM Unit Test) | Physical Two-Phone Test ([quickstart.md](./quickstart.md)) |
|---|---|---|
| **US1 / FR-001–FR-003**: Primary contact save/update, validation, clearly labeled `TEST` message reusing SOS handoff | `ContactValidatorTest`, `SosMessageFormatterTest.testMessageClearlyLabeled`, `SosStateHolderTest.prepareTestMessageUsesSameHandoff` | Pre-test setup + Baseline & Accessibility setup |
| **US2 / FR-004, FR-006, FR-007, FR-010, FR-013, FR-014**: Hold gesture, single-use countdown, fresh fix message format, `ACTION_SENDTO` handoff, `"Message prepared"` status | `SosMessageFormatterTest.freshFixWithAndWithoutAccuracy`, `SosStateHolderTest.countdownOpensComposerOnceAndReportsPrepared`, `SosStateHolderTest.repeatedTriggersDoNotDuplicateDraft` | **Test 1 — Baseline & Repeatability** (3 sends A → B, swap, 3 sends B → A) *(PENDING)* |
| **US3 / FR-006**: Cancel during countdown or exit composer without tapping Send → 0 messages | `SosStateHolderTest.cancelDuringCountdownDiscardsHandoffAndCancelsLocation` | **Test 2 — Cancellation** *(PENDING)* |
| **US4 / FR-008–FR-012**: Bounded location wait, original timestamp & accuracy preserved, `"Last known"` fallback, `"Location unavailable."` fallback on denial or no fix | `LocationFallbackResolverTest` (fresh, stale-vs-fresh threshold, timeout → `"Last known"`, location disabled → `"Last known"`, permission denied → `"Location unavailable."`, no saved fix → `"Location unavailable."`), `SosMessageFormatterTest` (original timestamp preserved) | **Test 3 — Location Fallback** *(PENDING)* |
| **US5 / FR-014, FR-015**: Missing composer shows recipient + copyable message; airplane mode keeps app status at `"Message prepared"` | `SosStateHolderTest.missingComposerShowsCopyableFallback` | **Test 4 — No SMS Service** *(PENDING)* |
| **US6 / FR-005, FR-016**: Accessible Tap & Confirm path, TalkBack labels, large text usability, cancel → 0 messages | `SosStateHolderTest.accessibleConfirmStartsCancellableCountdown` | **Test 5 — Accessibility** *(PENDING)* |

---

## Project Structure

### Documentation (this feature)

```text
specs/001-android-sos-mvp/
├── spec.md                              # Approved feature specification (source of truth)
├── plan.md                              # This Kotlin implementation plan
├── quickstart.md                        # Two-phone SMS test quickstart & evidence log (PENDING)
└── checklists/
    ├── requirements.md                  # Spec quality review checklist
    └── two-phone-acceptance.md          # Detailed two-phone recording checklist (PENDING)
```

### Source Code (proposed single `:app` module)

```text
settings.gradle.kts                      # Includes :app only
build.gradle.kts
gradle.properties
app/
├── build.gradle.kts                     # applicationId placeholder: com.offlinesmstracking.sos
└── src/
    ├── main/
    │   ├── AndroidManifest.xml          # Fine/coarse location + smsto: <queries> only
    │   └── java/com/offlinesmstracking/sos/
    │       ├── MainActivity.kt          # Runtime permission launcher + Compose host
    │       ├── domain/
    │       │   ├── Models.kt            # PrimarySosContact, LocationFix, LocationResolution, SosUiState
    │       │   ├── ContactValidator.kt  # Rejects empty/non-dialable input, trims/normalizes number
    │       │   ├── SosMessageFormatter.kt      # Formats SOS (Fresh / LastKnown / Unavailable) & TEST
    │       │   ├── LocationFallbackResolver.kt # Bounded wait, freshness check, fallback hierarchy
    │       │   └── SosStateHolder.kt    # Single-use countdown, hold/accessible triggers, cancel, handoff
    │       ├── platform/
    │       │   ├── SosPreferences.kt    # SharedPreferences adapter for contact + last-known fix
    │       │   ├── AndroidLocationFetcher.kt   # LocationManagerCompat.getCurrentLocation + CancellationSignal
    │       │   └── AndroidSmsComposer.kt       # ACTION_SENDTO smsto: + sms_body handoff
    │       └── ui/
    │           ├── SosViewModel.kt      # Holds SosStateHolder across configuration changes
    │           ├── SosScreen.kt         # Contact setup, hold button, accessible dialog, countdown, status
    │           └── ComposerFallbackCard.kt     # Recipient + full message + ClipboardManager copy buttons
    └── test/
        └── java/com/offlinesmstracking/sos/
            ├── ContactValidatorTest.kt
            ├── SosMessageFormatterTest.kt
            ├── LocationFallbackResolverTest.kt
            └── SosStateHolderTest.kt
```

*Ponytail note:* No separate `:core` or `:data` Gradle modules, no Room database, no Hilt/Dagger DI framework, and no Google Play Services dependency. Manual wiring in `MainActivity` / `SosViewModel` keeps the build fast and transparent; add DI or Room only if a future spec introduces multi-contact lists or background history logs.

---

## Global Constraints & Review Focus

### Global Constraints
- Offline-only operation: zero network calls, no `INTERNET` permission, no Play Services.
- No automatic SMS sending: all sends go through Android's default SMS composer (`ACTION_SENDTO` `smsto:`).
- Exact user-facing status and fallback strings: `"Message prepared"`, `"Last known"`, and `"Location unavailable."`.
- Clear, complete permission rationale copy when requesting foreground location at SOS initiation:
  > *"Location access lets Offline SMS Tracking include your current coordinates in your SOS text message. If you deny permission, the app will still prepare your SOS message with 'Location unavailable.'"*

### Review Focus (Edge Cases Pinned by Tests)
1. **Stale cached fix vs. fresh fix**: A fix whose original timestamp is older than the freshness threshold (proposed: **60 seconds**) must never be labeled as fresh; it must be labeled `"Last known"` with its original timestamp.
2. **Permission denied after an earlier fix was saved**: When location permission is denied, `LocationFallbackResolver` must return `Unavailable` (`"Location unavailable."`) rather than exposing a previously cached coordinate without permission.
3. **Screen recreation or repeated taps during countdown**: `SosStateHolder` lives inside `SosViewModel` with a single-use attempt ID; re-triggering during `CountingDown` or `PreparingLocation` is ignored and cannot open a second SMS composer draft.
4. **In-flight location canceled on user cancel**: Canceling during countdown immediately cancels the coroutine and its `CancellationSignal`, discarding any late location callback and invoking the SMS composer zero times.
5. **Missing or invalid accuracy**: If a location fix has no accuracy or accuracy ≤ 0, the formatter omits the accuracy field cleanly instead of printing `null` or `±0m`.

---

## Kotlin Implementation Sequence (TDD)

### Step 1: Project Scaffold, Contact Setup, and Test Text

**Goal:** Establish the single `:app` module, persist one primary SOS number in `SharedPreferences`, validate numbers before opening the composer, and support a clearly labeled test text reusing the same SMS composer handoff.

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`
- Create: `domain/Models.kt`, `domain/ContactValidator.kt`, `platform/SosPreferences.kt`
- Test: `test/.../ContactValidatorTest.kt`

**TDD Sequence:**
- [ ] **1.1 (RED)**: Write `ContactValidatorTest` covering valid formats (`+63 917-123-4567`, `(555) 123-4567`, `09171234567`) and invalid inputs (`""`, `"   "`, `"---"`, `"abc"`).
- [ ] **1.2 (Verify RED)**: Run `./gradlew :app:testDebugUnitTest --tests "*ContactValidatorTest"` and confirm expected failure.
- [ ] **1.3 (GREEN)**: Implement `ContactValidator`, `Models.kt`, and `SosPreferences` (storing one contact phone number, optional label, and one last-known `LocationFix`).
- [ ] **1.4 (Verify GREEN)**: Re-run `./gradlew :app:testDebugUnitTest --tests "*ContactValidatorTest"` and confirm pass.

---

### Step 2: Message Formatter and Native SMS Composer Handoff

**Goal:** Format plain-text SOS and TEST messages deterministically and hand off to Android's default SMS composer via `ACTION_SENDTO` (`smsto:`), falling back to a copyable screen if no composer can open.

**Files:**
- Create: `domain/SosMessageFormatter.kt`, `platform/AndroidSmsComposer.kt`
- Test: `test/.../SosMessageFormatterTest.kt`

**Exact Message Formats:**
- **Fresh fix (with accuracy)**:
  `SOS: I need help. Location: 14.59951, 120.98422 (±12m) at 2026-12-04 21:00 +08:00`
- **Fresh fix (without accuracy)**:
  `SOS: I need help. Location: 14.59951, 120.98422 at 2026-12-04 21:00 +08:00`
- **Last known fallback**:
  `SOS: I need help. Last known location: 14.59951, 120.98422 (±15m) at 2026-12-04 19:30 +08:00`
- **Location unavailable**:
  `SOS: I need help. Location unavailable.`
- **Test message**:
  `TEST: This is a test message from Offline SMS Tracking. No emergency.`

**TDD Sequence:**
- [ ] **2.1 (RED)**: Write `SosMessageFormatterTest` covering all 5 cases above, explicitly asserting that `LastKnown` prints the **original** fix timestamp rather than current wall-clock time, and that missing/zero accuracy is omitted.
- [ ] **2.2 (Verify RED)**: Run `./gradlew :app:testDebugUnitTest --tests "*SosMessageFormatterTest"` and confirm failure.
- [ ] **2.3 (GREEN)**: Implement `SosMessageFormatter` (using `java.time.Instant` + `ZoneId`) and `AndroidSmsComposer` (`Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(recipient)}"))` + `putExtra("sms_body", body)`, returning `false` on `ActivityNotFoundException` or unresolvable target).
- [ ] **2.4 (Verify GREEN)**: Run `./gradlew :app:testDebugUnitTest --tests "*SosMessageFormatterTest"` and confirm pass.

---

### Step 3: Foreground Location Acquisition & Fallback Resolver

**Goal:** Request foreground location permission when the user initiates SOS, run a bounded cancellable GPS fix attempt during the countdown when permission is available, preserve original timestamp and accuracy, and resolve deterministically to `Fresh`, `LastKnown`, or `Unavailable`.

**Proposed Timing & Freshness Thresholds (for review):**
- **Countdown duration**: `5 seconds`
- **Bounded location wait**: `8 seconds` total from countdown start (so up to `3 seconds` after countdown ends if GPS is still acquiring, keeping total wait short and bounded)
- **Freshness threshold**: `60 seconds` (`nowMillis - fix.fixTimeMillis <= 60_000L` → `Fresh`; older saved fix → `LastKnown`)

**Files:**
- Create: `domain/LocationFallbackResolver.kt`, `platform/AndroidLocationFetcher.kt`
- Test: `test/.../LocationFallbackResolverTest.kt`

**TDD Sequence:**
- [ ] **3.1 (RED)**: Write `LocationFallbackResolverTest` with fake `SosStorage`, fake `LocationFetcher`, and injectable `clockMillis`:
  - Permission granted + fresh fix (≤ 60s old) returned within wait → returns `Fresh(fix)` and saves `fix` as last known.
  - Permission granted + fix returned older than 60s → returns `LastKnown(fix)` preserving its original timestamp.
  - Permission granted + timeout (`null`) + saved fix exists → returns `LastKnown(savedFix)` with original timestamp.
  - Permission granted + location services disabled + saved fix exists → immediately returns `LastKnown(savedFix)` without waiting.
  - Permission denied + no saved fix → returns `Unavailable`.
  - Permission denied + saved fix exists → returns `Unavailable`.
  - Permission granted + timeout + no saved fix → returns `Unavailable`.
- [ ] **3.2 (Verify RED)**: Run `./gradlew :app:testDebugUnitTest --tests "*LocationFallbackResolverTest"` and confirm failure.
- [ ] **3.3 (GREEN)**: Implement `LocationFallbackResolver` and `AndroidLocationFetcher` (`LocationManagerCompat.getCurrentLocation` on `GPS_PROVIDER` with `CancellationSignal` wired to `suspendCancellableCoroutine`).
- [ ] **3.4 (Verify GREEN)**: Run `./gradlew :app:testDebugUnitTest --tests "*LocationFallbackResolverTest"` and confirm pass.

---

### Step 4: Screen-Level State Holder, Single-Use Countdown, Cancellation & Compose UI

**Goal:** Wire the hold gesture, accessible Tap & Confirm flow, single-use cancellable countdown, in-flight location cancellation, composer handoff (`"Message prepared"`), and copyable fallback screen inside one `SosViewModel` + Compose UI.

**Files:**
- Create: `domain/SosStateHolder.kt`, `ui/SosViewModel.kt`, `ui/SosScreen.kt`, `ui/ComposerFallbackCard.kt`, `MainActivity.kt`
- Test: `test/.../SosStateHolderTest.kt`

**TDD Sequence:**
- [ ] **4.1 (RED)**: Write `SosStateHolderTest` (using `StandardTestDispatcher` / `advanceTimeBy`):
  - Saving a valid contact transitions `NeedsContact` → `Ready`; invalid contact sets validation error and preserves previous contact.
  - `prepareTestMessage()` validates contact, reuses `SmsComposerHandoff` with `TEST:` body, and reports `MessagePrepared` (delivery status unknown).
  - `startSos()` starts location acquisition during the 5s countdown, calls `openComposer` **exactly once** when countdown finishes and location resolves, and reports `MessagePrepared`.
  - Repeated `startSos()` calls while `CountingDown` or `Finalizing` are ignored (single-use attempt token; still **1** composer launch).
  - `cancelSos()` during countdown cancels both countdown and in-flight location job, calls `openComposer` **zero** times, and transitions to `Cancelled`.
  - `openAccessibleConfirm()` → `confirmAccessibleSos()` starts the same cancellable countdown without requiring a hold gesture.
  - When `openComposer` returns `false`, state transitions to `ComposerUnavailable(recipient, body)`.
- [ ] **4.2 (Verify RED)**: Run `./gradlew :app:testDebugUnitTest --tests "*SosStateHolderTest"` and confirm failure.
- [ ] **4.3 (GREEN)**: Implement `SosStateHolder`, `SosViewModel`, `SosScreen`, `ComposerFallbackCard`, and `MainActivity` (requesting location permission on SOS initiation via `ActivityResultContracts.RequestMultiplePermissions`, proceeding to countdown whether granted or denied).
- [ ] **4.4 (Verify GREEN)**: Run the full local test suite and debug build:
  - `./gradlew :app:testDebugUnitTest`
  - `./gradlew :app:assembleDebug`

---

### Step 5: Build, Verify, and Physical Two-Phone Testing

**Goal:** Confirm all local JVM tests pass with zero failures, install the identical debug APK on two physical Android phones, and execute the physical acceptance protocol in [quickstart.md](./quickstart.md).

- [ ] **5.1**: Run full local verification (`./gradlew :app:testDebugUnitTest :app:assembleDebug`) and capture fresh output before claiming local readiness (`verification-before-completion`).
- [ ] **5.2**: Install the same debug APK on Phone A and Phone B following [quickstart.md](./quickstart.md).
- [ ] **5.3 (PENDING)**: Execute and record all 5 two-phone test groups (Baseline & Repeatability, Cancellation, Location Fallback, No SMS Service, Accessibility) with phone numbers and precise coordinates redacted in shared evidence.
- [ ] **5.4 (If device discrepancies appear)**: Apply `systematic-debugging` — capture the exact device model, Android version, default SMS app, and observed symptom; trace the intent or `LocationManager` boundary; add a reproducing test where possible; and re-verify on the affected device.

---

## Assumptions & Open Decisions for Review

1. **Timing & freshness defaults**: Proposed **2s** hold duration, **5s** cancellable countdown, **8s** bounded location wait (started when countdown begins, adding at most 3s after countdown ends), and **60s** freshness threshold. Confirm if you want different values before implementation.
2. **Permission denied with a previously saved fix**: This plan treats denied location permission as `"Location unavailable."` even if an earlier fix was cached, so revoked permission is strictly respected. Confirm if you prefer that behavior.
3. **Application ID & Gradle wrapper**: Proposed `applicationId = "com.offlinesmstracking.sos"` and single `:app` module, with `minSdk = 26` (Android 8.0) and `targetSdk = 35`. If either physical test phone runs Android < 8.0, lower `minSdk` before scaffolding.
4. **GPS-only vs. GPS + Network provider**: Since Wi-Fi and mobile data are off during baseline tests, `AndroidLocationFetcher` prioritizes `GPS_PROVIDER` (falling back to `NETWORK_PROVIDER` only if available and enabled).
5. **Physical device identifiers**: Phone A/B ADB serials, models, Android versions, carriers, and default SMS apps are placeholders in [quickstart.md](./quickstart.md) until the phones are connected and tested.
