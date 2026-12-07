# Tasks: Android SOS MVP (Offline SMS Tracking)

**Input**: Design documents from `specs/001-android-sos-mvp/` (`spec.md`, `plan.md`, `quickstart.md`)  
**Branch**: `001-android-sos-mvp` | **Created**: 2026-12-04  
**Repository Inspection Result**: Greenfield repository — no existing `.kt`, `.kts`, `.gradle`, or `AndroidManifest.xml` files exist yet. All target paths below use the single `:app` module Kotlin + Jetpack Compose structure defined in [plan.md](./plan.md).

## Skill Availability in Antigravity

| Skill | Status | Role in Task Execution |
|---|---|---|
| **Spec Kit** | Available (`.specify/`, `specify` CLI) | Task structure, dependencies, and user-story / acceptance-criterion traceability. |
| **Ponytail** | **Unavailable in Antigravity's loaded skill list** *(found outside Antigravity at `~/.codex/skills/ponytail/SKILL.md` and read directly)* | Applied by stated purpose: single `:app` module, Kotlin + Jetpack Compose, native Android APIs, minimal abstractions. |
| **Superpowers — test-driven development** | Available | Red-Green-Refactor for message formatting, location fallback, contact validation, and countdown cancellation. |
| **Superpowers — systematic debugging** | Available | Root-cause investigation for phone-specific permission, lifecycle, GPS, or SMS handoff failures. |
| **Superpowers — verification before completion** | Available | Fresh Gradle test/build output and recorded physical phone evidence before marking tasks complete. |
| **Caveman** | Available | Concise internal progress updates; plain-English user-facing copy and test instructions. |

## Format & Conventions

- Format: `- [ ] T### [P?] [Story?] Description — Path | Depends on | Maps to | Completion check`
- **`[P]`** marks tasks that touch independent files with no unmet dependencies and can run in parallel.
- **`[US#]`** maps each story task to `spec.md` User Stories (`US1`–`US6`) and Acceptance Criteria (`AC-1`–`AC-6`) / Functional Requirements (`FR-001`–`FR-017`).
- **TDD Rule**: Write unit tests first, watch them fail (`RED`), implement minimal code (`GREEN`), and re-run the full local suite.

---

## Phase 1: Confirm & Scaffold Project Setup

**Purpose**: Establish the single `:app` Android module, Kotlin + Jetpack Compose (Material 3) stack, native `SharedPreferences` / `LocationManagerCompat` / `ACTION_SENDTO` dependencies, and local JVM test runner.

- [x] T001 Confirm greenfield Android layout and create Gradle project configuration (`settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `app/build.gradle.kts`, and Gradle wrapper `gradlew.bat` / `gradlew`) targeting `minSdk = 26`, `targetSdk = 35`, Kotlin 2.x, Jetpack Compose + Material 3, `androidx.core:core-ktx`, JUnit 4, and `kotlinx-coroutines-test` (zero Play Services)
  - **Depends on**: None
  - **Maps to**: Foundational setup (`FR-017`)
  - **Completion check**: `.\gradlew.bat :app:tasks` exits 0 and lists `:app:testDebugUnitTest` and `:app:assembleDebug`.

- [x] T002 [P] Create `app/src/main/AndroidManifest.xml` declaring only `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `<queries>` for `Intent.ACTION_SENDTO` with `smsto:` scheme, and `MainActivity` (explicitly omitting `INTERNET` and `SEND_SMS`)
  - **Depends on**: T001
  - **Maps to**: `FR-013`, `FR-017`
  - **Completion check**: Manifest contains zero `INTERNET` or `SEND_SMS` permissions and passes `.\gradlew.bat :app:processDebugMainManifest`.

- [x] T003 [P] Create shared domain models (`PrimarySosContact`, `LocationFix`, `LocationResolution`, `MessageKind`, `PreparedSosMessage`, `SosUiState`) in `app/src/main/java/com/offlinesmstracking/sos/domain/Models.kt`
  - **Depends on**: T001
  - **Maps to**: Key Entities (`US1`–`US6`)
  - **Completion check**: `.\gradlew.bat :app:compileDebugKotlin` exits 0 with all entity fields matching `spec.md` and `plan.md`.

**Checkpoint**: Single `:app` module compiles and unit test runner is verified.

---

## Phase 2: Save Primary SOS Contact (`US1`)

**Goal**: Allow the user to save and update one primary SOS number locally, reject invalid input before any composer draft can open, and persist the number across app restarts.  
**Independent Test**: Save a valid number, verify persistence across restart, update the number, and confirm empty/non-dialable inputs are rejected without opening a draft.

- [x] T004 [P] [US1] Write failing unit tests for valid and invalid phone numbers (`+63 917-123-4567`, `(555) 123-4567`, `09171234567`, `""`, `"   "`, `"---"`, `"abc"`) in `app/src/test/java/com/offlinesmstracking/sos/ContactValidatorTest.kt`
  - **Depends on**: T003
  - **Maps to**: `US1`, `FR-001`, `FR-002`
  - **Completion check**: `.\gradlew.bat :app:testDebugUnitTest --tests "*ContactValidatorTest"` fails for missing implementation (`RED`).

- [x] T005 [US1] Implement `ContactValidator` in `app/src/main/java/com/offlinesmstracking/sos/domain/ContactValidator.kt`
  - **Depends on**: T004
  - **Maps to**: `US1`, `FR-002`
  - **Completion check**: `.\gradlew.bat :app:testDebugUnitTest --tests "*ContactValidatorTest"` passes with 0 failures (`GREEN`).

- [x] T006 [US1] Implement `SosStorage` interface and native `SharedPreferences`-backed `SosPreferences` (persisting one primary contact and one last-known `LocationFix` with original timestamp and optional accuracy) in `app/src/main/java/com/offlinesmstracking/sos/platform/SosPreferences.kt`
  - **Depends on**: T003
  - **Maps to**: `US1`, `US4`, `FR-001`, `FR-009`
  - **Completion check**: `.\gradlew.bat :app:compileDebugKotlin` succeeds; contact and saved fix round-trip cleanly across `SharedPreferences` instances.

**Checkpoint**: Primary contact validation and local persistence are ready.

---

## Phase 3: Native SMS Handoff & Test Text (`US1`, `US5`)

**Goal**: Format plain-text SOS and clearly labeled `TEST` messages, open Android's default SMS composer via `ACTION_SENDTO` (`smsto:`), report `"Message prepared"` after handoff, and show a copyable fallback if the composer cannot open.  
**Independent Test**: Run `SosMessageFormatterTest` for all 5 message formats and verify `AndroidSmsComposer` builds an `ACTION_SENDTO` `smsto:` intent with `sms_body` and returns `false` cleanly when no handler exists.

- [x] T007 [P] [US1] Write failing unit tests covering fresh fix (with and without accuracy), `"Last known"` fallback preserving the original fix timestamp, `"Location unavailable."` fallback, and clearly labeled `TEST` message in `app/src/test/java/com/offlinesmstracking/sos/SosMessageFormatterTest.kt`
  - **Depends on**: T003
  - **Maps to**: `US1`, `US2`, `US4`, `FR-003`, `FR-010`, `FR-011`, `FR-012`, `AC-1`, `AC-4`
  - **Completion check**: `.\gradlew.bat :app:testDebugUnitTest --tests "*SosMessageFormatterTest"` fails for missing implementation (`RED`).

- [x] T008 [US1] Implement `SosMessageFormatter` in `app/src/main/java/com/offlinesmstracking/sos/domain/SosMessageFormatter.kt`
  - **Depends on**: T007
  - **Maps to**: `US1`, `US2`, `US4`, `FR-003`, `FR-010`, `FR-011`, `FR-012`
  - **Completion check**: `.\gradlew.bat :app:testDebugUnitTest --tests "*SosMessageFormatterTest"` passes with 0 failures (`GREEN`).

- [x] T009 [P] [US5] Implement `SmsComposerHandoff` interface and native `AndroidSmsComposer` using `Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(recipient)}"))` with `sms_body` extra (returning `false` on `ActivityNotFoundException` or unresolved target) in `app/src/main/java/com/offlinesmstracking/sos/platform/AndroidSmsComposer.kt`
  - **Depends on**: T002, T003
  - **Maps to**: `US1`, `US2`, `US5`, `FR-003`, `FR-013`, `FR-015`
  - **Completion check**: `.\gradlew.bat :app:compileDebugKotlin` succeeds; no `SEND_SMS` API is used and `ActivityNotFoundException` is caught safely.

- [x] T010 [P] [US5] Implement `ComposerFallbackCard` displaying recipient number, full prepared message, and native `ClipboardManager` "Copy Message" and "Copy Number" actions with TalkBack labels in `app/src/main/java/com/offlinesmstracking/sos/ui/ComposerFallbackCard.kt`
  - **Depends on**: T003
  - **Maps to**: `US5`, `US6`, `FR-015`, `FR-016`
  - **Completion check**: `.\gradlew.bat :app:compileDebugKotlin` succeeds; fallback UI exposes both recipient and message with copy controls and ≥ 48dp touch targets.

**Checkpoint**: Message formatting, native SMS composer handoff, and copyable fallback are implemented and unit-tested.

---

## Phase 4: Foreground Location Acquisition & Fallback (`US4`)

**Goal**: Request foreground location permission when SOS starts, attempt a bounded cancellable GPS fix during the countdown, preserve original timestamp and accuracy, and fall back deterministically to `"Last known"` or `"Location unavailable."` without blocking a sendable draft.  
**Independent Test**: Run `LocationFallbackResolverTest` proving all three outcomes (`Fresh`, `LastKnown`, `Unavailable`), original timestamp preservation, and permission-denied/timeout non-blocking behavior.

- [x] T011 [P] [US4] Write failing unit tests for `LocationFallbackResolver` covering fresh fix (≤ 60s old, persisted to storage), stale fix (> 60s old → `"Last known"`), bounded timeout with saved fix → `"Last known"` (original timestamp), location disabled with saved fix → `"Last known"`, permission denied (with and without saved fix) → `"Location unavailable."`, and timeout with no saved fix → `"Location unavailable."` in `app/src/test/java/com/offlinesmstracking/sos/LocationFallbackResolverTest.kt`
  - **Depends on**: T003, T006
  - **Maps to**: `US4`, `FR-008`, `FR-009`, `FR-011`, `FR-012`, `AC-4`
  - **Completion check**: `.\gradlew.bat :app:testDebugUnitTest --tests "*LocationFallbackResolverTest"` fails for missing implementation (`RED`).

- [x] T012 [US4] Implement `LocationFetcher` interface and `LocationFallbackResolver` (8s bounded wait, 60s freshness threshold, original timestamp & accuracy preservation) in `app/src/main/java/com/offlinesmstracking/sos/domain/LocationFallbackResolver.kt`
  - **Depends on**: T011
  - **Maps to**: `US4`, `FR-008`, `FR-009`, `FR-011`, `FR-012`
  - **Completion check**: `.\gradlew.bat :app:testDebugUnitTest --tests "*LocationFallbackResolverTest"` passes with 0 failures (`GREEN`).

- [x] T013 [P] [US4] Implement native `AndroidLocationFetcher` using `LocationManagerCompat.getCurrentLocation` (`GPS_PROVIDER` primary) with `CancellationSignal` wired to coroutine cancellation in `app/src/main/java/com/offlinesmstracking/sos/platform/AndroidLocationFetcher.kt`
  - **Depends on**: T002, T012
  - **Maps to**: `US4`, `FR-008`, `FR-017`
  - **Completion check**: `.\gradlew.bat :app:compileDebugKotlin` succeeds; coroutine cancellation invokes `CancellationSignal.cancel()`.

**Checkpoint**: Bounded foreground location and all three fallback paths are implemented and unit-tested.

---

## Phase 5: Wire End-to-End SOS Interaction (`US2`, `US3`, `US5`, `US6`)

**Goal**: Implement the single-use countdown, hold-to-start gesture, accessible Tap & Confirm path, cancellation (canceling pending location work with 0 composer launches), screen-recreation safety, honest `"Message prepared"` status, and TalkBack/large-text accessible Compose UI.  
**Independent Test**: Run `SosStateHolderTest` proving single-use countdown, repeated-input deduplication, cancellation with 0 composer launches, accessible confirmation path, test-text handoff, and missing-composer fallback.

- [x] T014 [P] [US2] Write failing unit tests for `SosStateHolder` covering contact save/validation, `prepareTestMessage()` reusing `SmsComposerHandoff`, single-use 5s countdown opening composer exactly once and reporting `"Message prepared"`, repeated trigger deduplication, `cancelSos()` canceling in-flight location with 0 composer launches, `openAccessibleConfirm()` → `confirmAccessibleSos()`, and `ComposerUnavailable` fallback in `app/src/test/java/com/offlinesmstracking/sos/SosStateHolderTest.kt`
  - **Depends on**: T005, T008, T009, T012
  - **Maps to**: `US1`, `US2`, `US3`, `US5`, `US6`, `FR-003`–`FR-007`, `FR-013`–`FR-015`, `AC-1`–`AC-3`, `AC-5`, `AC-6`
  - **Completion check**: `.\gradlew.bat :app:testDebugUnitTest --tests "*SosStateHolderTest"` fails for missing implementation (`RED`).

- [x] T015 [US2] Implement `SosStateHolder` (single-use attempt ID, bounded location job started during countdown and canceled on `cancelSos()`, honest `"Message prepared"` status) in `app/src/main/java/com/offlinesmstracking/sos/domain/SosStateHolder.kt`
  - **Depends on**: T014
  - **Maps to**: `US1`, `US2`, `US3`, `US5`, `US6`, `FR-003`–`FR-008`, `FR-013`–`FR-015`
  - **Completion check**: `.\gradlew.bat :app:testDebugUnitTest --tests "*SosStateHolderTest"` passes with 0 failures (`GREEN`).

- [x] T016 [US2] Implement `SosViewModel` hosting `SosStateHolder` across configuration changes (preventing duplicate drafts on rotation) in `app/src/main/java/com/offlinesmstracking/sos/ui/SosViewModel.kt`
  - **Depends on**: T006, T009, T013, T015
  - **Maps to**: `US2`, `US3`, `FR-007`
  - **Completion check**: `.\gradlew.bat :app:compileDebugKotlin` succeeds; `SosStateHolder` scope is tied to `viewModelScope`.

- [x] T017 [US6] Implement `SosScreen` (contact setup & edit, "Prepare Test Message", 2s hold-to-SOS button, accessible Tap & Confirm dialog, cancellable 5s countdown with large Cancel button, `"Message prepared"` status banner, `ComposerFallbackCard`, TalkBack semantics, `verticalScroll` for large text) and wire foreground location permission request on SOS initiation in `app/src/main/java/com/offlinesmstracking/sos/ui/SosScreen.kt` and `app/src/main/java/com/offlinesmstracking/sos/MainActivity.kt`
  - **Depends on**: T010, T016
  - **Maps to**: `US1`–`US6`, `FR-001`–`FR-017`, `AC-1`–`AC-6`
  - **Completion check**: `.\gradlew.bat :app:assembleDebug` succeeds; all interactive controls have meaningful `contentDescription` / labels and ≥ 48dp touch targets.

**Checkpoint**: Complete Android SOS MVP app compiles and passes all local unit tests.

---

## Phase 6: Verify Build & Prepare Two-Phone Test

**Purpose**: Run full local verification gates (`verification-before-completion`) and lock actual build/install commands into the quickstart before physical testing.

- [x] T018 Run full local unit test suite (`.\gradlew.bat :app:testDebugUnitTest`) and debug APK build (`.\gradlew.bat :app:assembleDebug`) and record fresh pass output
  - **Depends on**: T017
  - **Maps to**: `SC-001`, `SC-002`, `SC-003`
  - **Completion check**: Both commands exit 0 with 0 test failures and produce `app\build\outputs\apk\debug\app-debug.apk`.

- [x] T019 Update `specs/001-android-sos-mvp/quickstart.md` with the verified Gradle commands, exact APK output path, `applicationId`, and `adb` install/clear commands while keeping all physical test results `PENDING`
  - **Depends on**: T018
  - **Maps to**: Quickstart verification readiness
  - **Completion check**: `quickstart.md` reflects verified build paths/commands with zero stale placeholders except live device serials/evidence fields, and all physical cases remain `PENDING`.

---

## Phase 7: Final Check — Two-Phone Physical SMS Acceptance Test *(HELD PENDING)*

**Purpose**: Execute and record real-world verification on two physical Android phones with active cellular SMS, Wi-Fi and mobile data turned off, RCS inactive, and ordinary SMS verified both ways.  
**Gate**: Mark `T020`–`T025` complete **only** after physical runs are executed, evidence is recorded in [quickstart.md](./quickstart.md) (with phone numbers and precise coordinates redacted), and all acceptance criteria pass. Use `systematic-debugging` if behavior differs across phones.

- [ ] T020 **[PENDING]** Install identical debug APK (`app\build\outputs\apk\debug\app-debug.apk`) on Phone A and Phone B, verify preconditions (Wi-Fi OFF, mobile data OFF, airplane mode OFF, RCS inactive, ordinary SMS verified A ↔ B, standard messaging app on receiver), and record build/device/carrier header in `specs/001-android-sos-mvp/quickstart.md`
  - **Depends on**: T019
  - **Maps to**: Pre-test setup (`PRE-01`–`PRE-07`)
  - **Completion check**: All 7 preconditions checked and device matrix recorded in `quickstart.md`.

- [ ] T021 **[PENDING]** [US2] Run Baseline & Repeatability: 3 outdoor SOS sends Phone A → Phone B, swap roles, 3 sends Phone B → Phone A; record Send-to-receipt elapsed time and redacted evidence in `specs/001-android-sos-mvp/quickstart.md`
  - **Depends on**: T020
  - **Maps to**: `US2`, `AC-1`, `AC-2`
  - **Completion check**: All 6 runs pass; receiver gets exactly 1 SMS per attempt with SOS label, request for help, readable coordinates, and fix timestamp; timings recorded.

- [ ] T022 **[PENDING]** [US3] Run Cancellation test: cancel once during countdown and once by exiting the SMS composer before tapping Send; record results in `specs/001-android-sos-mvp/quickstart.md`
  - **Depends on**: T020
  - **Maps to**: `US3`, `AC-3`
  - **Completion check**: Receiving phone gets 0 texts from both attempts.

- [ ] T023 **[PENDING]** [US4] Run Location Fallback test: (a) disable location after saving a fix → verify `"Last known"` with original fix time; (b) clean app state + re-enter contact + deny location permission → verify `"Location unavailable."`; record redacted results in `specs/001-android-sos-mvp/quickstart.md`
  - **Depends on**: T021
  - **Maps to**: `US4`, `AC-4`
  - **Completion check**: Both texts are sendable and received with exact fallback labels and preserved original timestamp for (a).

- [ ] T024 **[PENDING]** [US5] Run No SMS Service test: enable airplane mode with Wi-Fi off on sender, attempt send flow, restore cellular service, check both phones, and record results in `specs/001-android-sos-mvp/quickstart.md`
  - **Depends on**: T020
  - **Maps to**: `US5`, `AC-5`
  - **Completion check**: SOS app reports `"Message prepared"` only; messaging app behavior (failed / queued / sent after service returned) recorded.

- [ ] T025 **[PENDING]** [US6] Run Accessibility test with TalkBack and large text enabled (setup, start SOS via accessible confirmation path, cancel), finalize redacted evidence in `specs/001-android-sos-mvp/quickstart.md`, and mirror summary in `specs/001-android-sos-mvp/checklists/two-phone-acceptance.md`
  - **Depends on**: T020
  - **Maps to**: `US6`, `AC-6`
  - **Completion check**: Every control has a meaningful label and remains usable under TalkBack + large text, receiver gets 0 texts, and all physical acceptance criteria (`AC-1`–`AC-6`) are recorded as `PASS`.

---

## Dependencies & Parallel Execution

### Dependency Graph
```text
T001 (Gradle scaffold)
 ├── T002 [P] (Manifest) ──────────────────────┬── T009 [P] (AndroidSmsComposer)
 └── T003 [P] (Models)                         └── T013 [P] (AndroidLocationFetcher)
      ├── T004 [P] (ContactValidatorTest) → T005 (ContactValidator)
      ├── T006 (SosPreferences) ──→ T011 [P] (LocationFallbackResolverTest) → T012 (LocationFallbackResolver)
      ├── T007 [P] (SosMessageFormatterTest) → T008 (SosMessageFormatter)
      └── T010 [P] (ComposerFallbackCard)

(T005, T008, T009, T012) → T014 [P] (SosStateHolderTest) → T015 (SosStateHolder)
(T006, T009, T013, T015) → T016 (SosViewModel) → T017 (SosScreen + MainActivity)
T017 → T018 (Unit tests + Debug APK) → T019 (Quickstart update) → T020 → (T021 → T023), T022, T024, T025
```

### Parallel Opportunities
- After `T001`: `T002` and `T003` can run in parallel.
- After `T003`: `T004`, `T006`, `T007`, `T009` (once `T002` finishes), and `T010` touch independent files and can run in parallel.
- After `T020` (both phones installed and preconditions verified): physical tests `T021`, `T022`, `T024`, and `T025` are independent (run `T023` after `T021` so a fresh fix is already saved for 3a).
