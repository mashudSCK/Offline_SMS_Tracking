# Tasks: Offline SMS Tracking — Find My Phone Android Prototype

**Input**: Design documents from `specs/002-find-my-phone-prototype/` (`spec.md`, `plan.md`, `quickstart.md`)  
**Branch**: `002-find-my-phone-prototype` | **Created**: 2026-12-06  
**Inspected Repository Layout**:
- Gradle module: `:app` (`app/build.gradle.kts`, `settings.gradle.kts`, Gradle 8.13 wrapper `gradlew.bat`)
- Existing SOS source root: `app/src/main/java/com/offlinesmstracking/sos/` (12 Kotlin files, 1 manifest)
- Existing SOS unit test root: `app/src/test/java/com/offlinesmstracking/sos/` (4 JUnit test files, 20 passing tests)
- Prototype flavor source root (new): `app/src/recoveryPrototype/java/com/offlinesmstracking/sos/recovery/`
- Prototype flavor unit test root (new): `app/src/testRecoveryPrototype/java/com/offlinesmstracking/sos/recovery/`

## Skill Availability in Antigravity

| Skill | Status | Role |
|---|---|---|
| **Spec Kit** | Available (`.specify/`, `specify` CLI) | Task structure, dependencies, and acceptance-criteria traceability. |
| **Ponytail** | **Unavailable in Antigravity's loaded skill list** *(read from `~/.codex/skills/ponytail/SKILL.md`)* | Applied by stated purpose: reuse single `:app` module, `LocationFallbackResolver`, `LocationFix`, `ContactValidator`, and Compose UI. |
| **Superpowers — TDD** | Available | Failing unit tests first for protocol, validation, atomic replay, expiry, revocation, rate limiting, and location fallback. |
| **Superpowers — Systematic Debugging** | Available | Isolate incoming SMS, background execution, location access, and reply delivery when phones differ. |
| **Superpowers — Verification Before Completion** | Available | Fresh Gradle output and observed physical phone evidence before checking off tasks. |
| **Security / Privacy Review (`security-audit`)** | Available *(Guidance mode)* | Keystore-backed pairing protection, HMAC-SHA256 verification, atomic replay store, pre-send recheck, and redacted diagnostics. |
| **Caveman** | Available | Concise internal updates; plain-English consent copy and test instructions. |

## Format & Rules

- Format: `- [ ] T### [P?] [Story?] Description — Path | Depends on | Maps to | Completion check`
- **`[P]`** marks tasks touching independent files with no unmet dependencies.
- **TDD Rule**: Write failing tests (`RED`), confirm expected failure, implement minimal code (`GREEN`), and run the full flavor suite.
- **Hardware Gate**: Leave `T021`–`T026` unchecked until physical two-phone results are recorded and all acceptance criteria pass.

---

## Phase 1: Verify the Android Execution Path & Flavor Isolation

**Purpose**: Scope `RECEIVE_SMS`, `SEND_SMS`, and `ACCESS_BACKGROUND_LOCATION` strictly to the private `recoveryPrototype` flavor (leaving the existing `sos` flavor permissions and 20/20 SOS tests untouched), and verify the four Android execution boundaries (incoming SMS, background execution, background location / FGS limits, outgoing SMS).

- [x] T001 Add `mode` product flavor dimension (`sos` default, `recoveryPrototype` with `applicationIdSuffix = ".recovery"` and `recoveryPrototypeImplementation("androidx.work:work-runtime-ktx:2.9.1")`) in `app/build.gradle.kts`, and create `app/src/recoveryPrototype/AndroidManifest.xml` declaring `RECEIVE_SMS`, `SEND_SMS`, `ACCESS_BACKGROUND_LOCATION`, and `RecoverySmsReceiver`
  - **Depends on**: None
  - **Maps to**: Prerequisite A (`RECEIVE_SMS`), Prerequisite B (`SEND_SMS`), Prerequisite C (`ACCESS_BACKGROUND_LOCATION`), `FR-003`
  - **Completion check**: `.\gradlew.bat :app:processSosDebugMainManifest :app:processRecoveryPrototypeDebugMainManifest` exits 0; merged `sos` manifest contains zero `RECEIVE_SMS`/`SEND_SMS`/`ACCESS_BACKGROUND_LOCATION`, while `recoveryPrototype` manifest declares all three.

- [x] T002 [P] Create recovery domain models (`RecoveryConfig`, `RecoveryRequest`, `RecoveryReply`, `ReplyLocationState`, `ValidationOutcome`, `HistoryStage`, `RecoveryHistoryEntry`, `RequesterWaitState`) in `app/src/recoveryPrototype/java/com/offlinesmstracking/sos/recovery/domain/RecoveryModels.kt`
  - **Depends on**: T001
  - **Maps to**: Key Entities (`US1`–`US5`)
  - **Completion check**: `.\gradlew.bat :app:compileRecoveryPrototypeDebugKotlin` exits 0.

- [x] T003 [P] Implement native `RecoverySmsSender` (`SmsManager` for API 26–35) in `app/src/recoveryPrototype/java/com/offlinesmstracking/sos/recovery/platform/RecoverySmsSender.kt` and `RecoverySmsReceiver` (`BroadcastReceiver` filtering `FMP1|REQ` and `FMP1|RES` and enqueuing expedited `WorkManager` without attempting background `location` FGS start) in `app/src/recoveryPrototype/java/com/offlinesmstracking/sos/recovery/platform/RecoverySmsReceiver.kt`
  - **Depends on**: T001, T002
  - **Maps to**: Prerequisite A, Prerequisite B, Prerequisite C, `FR-009`
  - **Completion check**: `.\gradlew.bat :app:compileRecoveryPrototypeDebugKotlin` exits 0; ordinary non-`FMP1|` SMS are ignored immediately and no `startForegroundService` call exists in the broadcast receiver.

- [ ] T004 **[DEVICE GATE / SPIKE]** Verify incoming SMS, background execution, background location grant, and outgoing SMS separately on the target physical test phones (or record the exact Android/OEM/hardware blocker in `specs/002-find-my-phone-prototype/quickstart.md` before committing to downstream architecture)
  - **Depends on**: T003
  - **Maps to**: Prerequisite A, Prerequisite B, Prerequisite C, `FMP-1`
  - **Completion check**: Target Android versions, installer method (`adb` vs sideload), permission grants, and any FGS/OEM restriction or hardware blocker are recorded in `specs/002-find-my-phone-prototype/quickstart.md`.

---

## Phase 2: Build Owner-Controlled Recovery Setup (`US1`)

**Goal**: Provide explicit plain-English opt-in, pairing for one trusted recovery device stored with Android Keystore-backed protection (separate from SOS), visible enabled status, redacted local request history, and immediate offline revocation.  
**Independent Test**: Enable recovery, pair one device, inspect status and redacted history, revoke offline, and confirm the existing SOS flow still passes all 20 SOS unit tests and retains its original permissions.

- [x] T005 [P] [US1] Implement `RecoveryKeystoreStore` using `AndroidKeyStore` AES-256-GCM to wrap/unwrap the 256-bit pairing secret and persist `RecoveryConfig` (enabled state, paired number/label, pairedAt, revokedAt) separately from `SosPreferences` in `app/src/recoveryPrototype/java/com/offlinesmstracking/sos/recovery/platform/RecoveryKeystoreStore.kt`
  - **Depends on**: T002
  - **Maps to**: `US1`, `FR-001`, `FR-002`, `FR-003`, `FR-005`
  - **Completion check**: `.\gradlew.bat :app:compileRecoveryPrototypeDebugKotlin` exits 0; pairing secret is never written in plaintext and `SosPreferences` is untouched.

- [x] T006 [P] [US1] Implement `RecoveryHistoryStore` persisting redacted `RecoveryHistoryEntry` records (timestamp, `requestId`, decision, stage, reason, `replyDispatched` — strictly excluding full phone numbers, precise coordinates, and pairing secrets) in `app/src/recoveryPrototype/java/com/offlinesmstracking/sos/recovery/platform/RecoveryHistoryStore.kt`
  - **Depends on**: T002
  - **Maps to**: `US1`, `US3`, `US5`, `FR-004`
  - **Completion check**: `.\gradlew.bat :app:compileRecoveryPrototypeDebugKotlin` exits 0; history schema contains no phone-number, coordinate, or secret fields.

- [x] T007 [US1] Implement owner recovery state (`RecoveryViewModel`) and Compose `RecoveryScreen` (plain-English opt-in consent, one-device pairing code generation/entry, visible Enabled/Disabled status, paired device display, redacted local history list, and offline Revoke button) in `app/src/recoveryPrototype/java/com/offlinesmstracking/sos/recovery/ui/RecoveryViewModel.kt` and `app/src/recoveryPrototype/java/com/offlinesmstracking/sos/recovery/ui/RecoveryScreen.kt`, and wire a prototype-only navigation entry in `app/src/recoveryPrototype/java/com/offlinesmstracking/sos/MainActivity.kt` (shadowing or extending the SOS host only in the `recoveryPrototype` flavor)
  - **Depends on**: T005, T006
  - **Maps to**: `US1`, `FR-001`, `FR-002`, `FR-003`, `FR-004`, `FR-005`
  - **Completion check**: `.\gradlew.bat :app:compileRecoveryPrototypeDebugKotlin :app:testSosDebugUnitTest` exits 0 with 20/20 existing SOS tests still passing.

---

## Phase 3: Implement Request Validation & Atomic Replay Protection (`US4`)

**Goal**: Authenticate the paired sender and validate request ID, HMAC-SHA256 tag, expiry, atomic persistent replay state, revocation, and rate limit strictly **before** accessing location.  
**Independent Test**: Run `RecoveryProtocolTest` and `RecoveryRequestValidatorTest` proving all unauthorized, tampered, expired, replayed, concurrent-duplicate, rate-limited, and revoked requests are silently rejected with 0 location accesses.

- [x] T008 [P] [US4] Write failing unit tests for `FMP1|REQ` and `FMP1|RES` formatting, parsing, `HmacSHA256` signing/verification, tampered payload rejection, and ordinary SMS ignoring in `app/src/testRecoveryPrototype/java/com/offlinesmstracking/sos/recovery/RecoveryProtocolTest.kt`
  - **Depends on**: T002
  - **Maps to**: `US2`, `US4`, `FR-006`, `FR-007`, `FMP-4`
  - **Completion check**: `.\gradlew.bat :app:testRecoveryPrototypeDebugUnitTest --tests "*RecoveryProtocolTest"` fails for missing implementation (`RED`).

- [x] T009 [US4] Implement `RecoveryProtocol` (`javax.crypto.Mac` `HmacSHA256` + `MessageDigest.isEqual` constant-time check + compact single-SMS wire format) in `app/src/recoveryPrototype/java/com/offlinesmstracking/sos/recovery/domain/RecoveryProtocol.kt`
  - **Depends on**: T008
  - **Maps to**: `US2`, `US4`, `FR-006`, `FR-007`
  - **Completion check**: `.\gradlew.bat :app:testRecoveryPrototypeDebugUnitTest --tests "*RecoveryProtocolTest"` passes with 0 failures (`GREEN`).

- [x] T010 [P] [US4] Implement `ReplayReservationStore` interface and synchronized `SharedPreferences.edit().commit()`-backed `RecoveryReplayStore` (persisting seen `requestId` + expiry pruning + `lastReplyAtMillis` across restarts) in `app/src/recoveryPrototype/java/com/offlinesmstracking/sos/recovery/platform/RecoveryReplayStore.kt`
  - **Depends on**: T002
  - **Maps to**: `US4`, `FR-007`, `FR-008`, `FMP-4`
  - **Completion check**: `.\gradlew.bat :app:compileRecoveryPrototypeDebugKotlin` exits 0; uses synchronous `commit()` inside a lock rather than async `apply()`.

- [x] T011 [P] [US4] Write failing unit tests for `RecoveryRequestValidator` covering valid request, unpaired sender, tampered HMAC, expired request (> 5m), clock-skew boundary (±2m), replayed request ID (including after simulated restart), **concurrent duplicate requests**, rate-limit cooldown (1 per 5m), and disabled/revoked state in `app/src/testRecoveryPrototype/java/com/offlinesmstracking/sos/recovery/RecoveryRequestValidatorTest.kt`
  - **Depends on**: T009, T010
  - **Maps to**: `US4`, `FR-006`, `FR-007`, `FR-008`, `FMP-4`, `FMP-5`
  - **Completion check**: `.\gradlew.bat :app:testRecoveryPrototypeDebugUnitTest --tests "*RecoveryRequestValidatorTest"` fails for missing implementation (`RED`).

- [x] T012 [US4] Implement `RecoveryRequestValidator` enforcing pairing, sender, HMAC, expiry, atomic replay reservation, and rate limit strictly before location access in `app/src/recoveryPrototype/java/com/offlinesmstracking/sos/recovery/domain/RecoveryRequestValidator.kt`
  - **Depends on**: T011
  - **Maps to**: `US4`, `FR-006`, `FR-007`, `FR-008`
  - **Completion check**: `.\gradlew.bat :app:testRecoveryPrototypeDebugUnitTest --tests "*RecoveryRequestValidatorTest"` passes with 0 failures (`GREEN`).

---

## Phase 4: Bounded Location Lookup, Pre-Send Recheck, Correlated Reply & Requester Wait (`US2`, `US3`, `US5`)

**Goal**: Resolve location within the remaining request window (reusing `LocationFallbackResolver`), recheck expiry and revocation immediately before sending, send one correlated authenticated reply (`Fresh` / `"Last known"` + original timestamp / `"Location unavailable."`), verify replies on the requester phone, and show `"No reply yet."` after the 90s wait window.  
**Independent Test**: Run `RecoveryRequestProcessorTest` proving all three location outcomes, original timestamp preservation, background-blocked fallback, pre-send expiry/revocation recheck → 0 sends, and requester 90s `"No reply yet."` timeout + reply HMAC verification.

- [x] T013 [P] [US2] Write failing unit tests for `RecoveryRequestProcessor` and requester wait-window state covering `Fresh` fix, `"Last known"` fallback preserving original timestamp, `"Location unavailable."` fallback, background-location-blocked fallback, pre-send revocation/expiry recheck producing 0 SMS sends, requester HMAC reply verification, and 90s `"No reply yet."` timeout in `app/src/testRecoveryPrototype/java/com/offlinesmstracking/sos/recovery/RecoveryRequestProcessorTest.kt`
  - **Depends on**: T009, T012
  - **Maps to**: `US2`, `US3`, `US5`, `FR-009`–`FR-012`, `FMP-1`, `FMP-3`, `FMP-5`
  - **Completion check**: `.\gradlew.bat :app:testRecoveryPrototypeDebugUnitTest --tests "*RecoveryRequestProcessorTest"` fails for missing implementation (`RED`).

- [x] T014 [US2] Implement `RecoveryRequestProcessor` (clamping fresh wait to `min(20s, remainingExpiry)`, reusing `LocationFallbackResolver`, rechecking expiry and revocation before calling `RecoverySmsSender`, logging redacted stages to `RecoveryHistoryStore`) in `app/src/recoveryPrototype/java/com/offlinesmstracking/sos/recovery/domain/RecoveryRequestProcessor.kt`
  - **Depends on**: T013
  - **Maps to**: `US2`, `US3`, `FR-009`, `FR-010`, `FR-011`
  - **Completion check**: `.\gradlew.bat :app:testRecoveryPrototypeDebugUnitTest --tests "*RecoveryRequestProcessorTest"` passes with 0 failures (`GREEN`).

- [x] T015 [US2] Implement `RecoveryReplyWorker` (`CoroutineWorker` invoked by `RecoverySmsReceiver`) connecting `RecoveryKeystoreStore`, `RecoveryReplayStore`, `RecoveryHistoryStore`, `AndroidLocationFetcher`, `RecoveryRequestProcessor`, and `RecoverySmsSender` in `app/src/recoveryPrototype/java/com/offlinesmstracking/sos/recovery/platform/RecoveryReplyWorker.kt` and update `RecoverySmsReceiver.kt` to dispatch requests and inbound replies
  - **Depends on**: T003, T005, T006, T010, T014
  - **Maps to**: `US2`, `US3`, `US4`, `FR-009`–`FR-011`
  - **Completion check**: `.\gradlew.bat :app:compileRecoveryPrototypeDebugKotlin` exits 0; worker records distinct `SmsReceived`, `BgExecuted`, `LocationResolved`, and `ReplySent` stages in redacted history.

- [x] T016 [US5] Wire requester-side request dispatch, 90-second `"No reply yet."` wait timer, and authenticated correlated reply display (showing fresh coordinates, `"Last known"` + original timestamp, or `"Location unavailable."`) in `app/src/recoveryPrototype/java/com/offlinesmstracking/sos/recovery/ui/RecoveryViewModel.kt` and `app/src/recoveryPrototype/java/com/offlinesmstracking/sos/recovery/ui/RecoveryScreen.kt`
  - **Depends on**: T007, T009, T014, T015
  - **Maps to**: `US2`, `US3`, `US5`, `FR-011`, `FR-012`, `FMP-1`, `FMP-3`, `FMP-5`
  - **Completion check**: `.\gradlew.bat :app:testRecoveryPrototypeDebugUnitTest :app:assembleRecoveryPrototypeDebug` exits 0.

---

## Phase 5: Run Kotlin Checks & Prepare Debug APK

**Purpose**: Run full automated verification across both flavors (`verification-before-completion`) and lock verified APK paths, SHA-256, and setup commands into `quickstart.md`.

- [x] T017 Run `.\gradlew.bat :app:testRecoveryPrototypeDebugUnitTest :app:assembleRecoveryPrototypeDebug` AND SOS regression check `.\gradlew.bat :app:testSosDebugUnitTest :app:assembleSosDebug` and capture fresh pass counts and APK paths
  - **Depends on**: T016
  - **Maps to**: Automated checks (`FR-001`–`FR-013`, zero SOS regression)
  - **Completion check**: Both commands exit 0 with 0 failed/skipped tests and produce `app\build\outputs\apk\recoveryPrototype\debug\app-recoveryPrototype-debug.apk` and `app\build\outputs\apk\sos\debug\app-sos-debug.apk`.

- [x] T018 Update `specs/002-find-my-phone-prototype/quickstart.md` with exact verified Gradle commands, APK path, SHA-256, `applicationId`, and `adb install` / `pm grant` steps while keeping all physical runs `PENDING`
  - **Depends on**: T017
  - **Maps to**: Physical test readiness
  - **Completion check**: `quickstart.md` matches the verified build artifacts and retains `PENDING` for all physical runs.

---

## Phase 6: Final Check — Locked-Phone Two-Phone SMS Acceptance Test *(HELD PENDING)*

**Purpose**: Execute and record real-world verification on two owner-authorized physical Android phones with active cellular SMS, Wi-Fi and mobile data OFF, airplane mode OFF for baseline, RCS inactive, and ordinary SMS verified both ways.  
**Gate**: Leave `T019`–`T024` unchecked until physical runs are executed, redacted evidence is recorded in `specs/002-find-my-phone-prototype/quickstart.md`, and all acceptance criteria pass. Use `systematic-debugging` to isolate any device-specific prerequisite failure.

- [ ] T019 **[PENDING]** Install identical `recoveryPrototype` debug APK on Phone A and Phone B, grant `RECEIVE_SMS`, `SEND_SMS`, and `"Allow all the time"` background location, pair while unlocked, verify preconditions (Wi-Fi OFF, mobile data OFF, airplane mode OFF, RCS inactive, ordinary SMS A ↔ B), and fill device/build matrix in `specs/002-find-my-phone-prototype/quickstart.md`
  - **Depends on**: T018
  - **Maps to**: Preconditions (`PRE-01`–`PRE-05`)
  - **Completion check**: All preconditions verified and device/grant matrix recorded in `quickstart.md`.

- [ ] T020 **[PENDING]** [US2] Run **Locked Baseline**: background owner app and lock Phone A; send 3 valid requests B → A, swap roles, send 3 A → B; demonstrate ≥ 1 fresh outdoor fix per role; record request-to-reply time, fix age, and all 4 distinct observations in `specs/002-find-my-phone-prototype/quickstart.md`
  - **Depends on**: T019
  - **Maps to**: `US2`, `FMP-1`
  - **Completion check**: All 6 runs pass with exactly 1 correlated reply within 90s while owner phone stays locked and ≥ 1 fresh outdoor fix per role; if failed, record the exact blocking prerequisite and hold at prototype stage.

- [ ] T021 **[PENDING]** [US5] Run **Idle & Battery Saver**: repeat after owner phone has been idle with Battery Saver enabled; record SMS receipt, background execution, location access, and reply delivery separately in `specs/002-find-my-phone-prototype/quickstart.md`
  - **Depends on**: T019
  - **Maps to**: `US5`, `FMP-2`
  - **Completion check**: All 4 observations recorded separately from `FMP-1` baseline.

- [ ] T022 **[PENDING]** [US3] Run **Location Fallback**: make fresh fix unavailable and test (a) with permitted saved fix → `"Last known"` + original timestamp, and (b) with no permitted fix → `"Location unavailable."`; record redacted evidence in `specs/002-find-my-phone-prototype/quickstart.md`
  - **Depends on**: T020
  - **Maps to**: `US3`, `FMP-3`
  - **Completion check**: Both fallback replies match expected labels and preserve original timestamp for (a).

- [ ] T023 **[PENDING]** [US4] Run **Rejected Requests**: send unpaired, tampered, replayed, expired, and post-revocation requests; record observation window and owner local history confirmation (distinguishing confirmed rejection from undelivered SMS) in `specs/002-find-my-phone-prototype/quickstart.md`
  - **Depends on**: T019
  - **Maps to**: `US4`, `FMP-4`
  - **Completion check**: All 5 cases produce 0 additional location replies and confirmed rejections are distinguished from undelivered SMS.

- [ ] T024 **[PENDING]** [US5] Run **Delayed / Unanswered Request**: take owner phone out of SMS service, send request, verify `"No reply yet."` on requester after 90s, restore service after 5m expiry, verify 0 location replies if delayed SMS arrives (recording whether it arrived), finalize redacted evidence in `specs/002-find-my-phone-prototype/quickstart.md`, and mirror summary in `specs/002-find-my-phone-prototype/checklists/locked-phone-acceptance.md`
  - **Depends on**: T019
  - **Maps to**: `US5`, `FMP-5`, Continuation Decision Gate
  - **Completion check**: `"No reply yet."` observed, 0 replies after expiry, all private data redacted, and all acceptance criteria (`FMP-1`–`FMP-5`) pass before marking complete.

---

## Dependency Graph & Parallel Opportunities

```text
T001 (mode flavors + prototype manifest)
 ├── T002 [P] (RecoveryModels)
 │    ├── T003 [P] (RecoverySmsSender + RecoverySmsReceiver) → T004 (Device execution-path gate)
 │    ├── T005 [P] (RecoveryKeystoreStore) ──┐
 │    ├── T006 [P] (RecoveryHistoryStore) ───┼── T007 (RecoveryViewModel + RecoveryScreen + host)
 │    ├── T008 [P] (RecoveryProtocolTest) → T009 (RecoveryProtocol) ──┐
 │    └── T010 [P] (RecoveryReplayStore) ─────────────────────────────┼── T011 [P] (RecoveryRequestValidatorTest) → T012 (RecoveryRequestValidator)
 │
(T009, T012) → T013 [P] (RecoveryRequestProcessorTest) → T014 (RecoveryRequestProcessor)
(T003, T005, T006, T010, T014) → T015 (RecoveryReplyWorker) → T016 (Requester wait + reply UI)
T016 → T017 (Unit tests + APK builds for both flavors) → T018 (Quickstart update) → T019 → (T020 → T022), T021, T023, T024
```

- **Parallelizable after `T002`**: `T003`, `T005`, `T006`, `T008`, and `T010` touch separate files and can run in parallel.
- **Parallelizable during Phase 6 (after `T019`)**: `T020`, `T021`, `T023`, and `T024` are independent physical runs (`T022` follows `T020` so a fresh fix is already saved for 3a).
