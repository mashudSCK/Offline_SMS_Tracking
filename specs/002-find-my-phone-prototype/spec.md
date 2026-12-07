# Feature Specification: Offline SMS Tracking — Find My Phone Android Prototype

**Feature Branch**: `002-find-my-phone-prototype`  
**Created**: 2026-12-06  
**Status**: Draft (Prototype Specification)  
**Input**: User description: "Define the Offline SMS Tracking — Find My Phone Android prototype. The owner opts in on their own phone and pairs one trusted recovery device in advance. When the owner’s phone is locked and the app is in the background, the paired device can request one location reply by SMS. The prototype must work with Wi-Fi and mobile data off on both phones, provided both have working cellular SMS service. Use two owner-authorized test phones."

---

## Overview & Scope Boundaries

### In Scope (Prototype)

- **Owner opt-in and single-device pairing**: The owner explicitly enables recovery on their unlocked phone and pairs **one** trusted recovery device in advance. Recovery authorization is completely separate from the SOS contact (`001-android-sos-mvp`).
- **Owner visibility and revocation**: The owner's phone clearly shows whether recovery is enabled, which single device is paired, and a local request history, and lets the owner revoke recovery access immediately offline.
- **Authenticated, bounded, single-reply recovery over SMS**: While the owner's phone is locked and the app is in the background (with Wi-Fi and mobile data turned off on both phones, cellular SMS active, RCS inactive), the paired recovery device can send one authenticated, unexpired request with a unique ID and receive **at most one** correlated location reply SMS.
- **Strict silent rejection of unauthorized requests**: Unpaired, tampered, duplicate/replayed, expired, rate-limited, or post-revocation requests are ignored with **zero** location disclosure and **zero** outbound replies.
- **Bounded location acquisition and deterministic fallback**: After accepting a valid request, the owner's phone attempts a fresh fix within a bounded wait and returns one correlated reply (fresh fix with fix time and accuracy when available → permitted saved fix labeled `"Last known"` with original timestamp → `"Location unavailable."`).
- **Requester wait state**: If no correlated reply arrives before the requester's wait window expires, the requester sees `"No reply yet."`

### Out of Scope (Prototype)

- Pairing more than one recovery device simultaneously.
- Continuous live tracking, periodic location beacons, or multi-reply sessions per request.
- Automatic background SOS sending (tracked in a separate specification).
- Internet-dependent relay servers, push notifications, cloud sync, or RCS transport.
- Public Google Play Store release (distribution eligibility for `RECEIVE_SMS` / `SEND_SMS` and background location must be evaluated separately before proposing public release).

---

## Security & Privacy Review Summary (Location Disclosure Boundary)

- **Protected Asset**: The owner's physical geographic location (fresh or last-known coordinates).
- **Untrusted Input Surface**: Any inbound cellular SMS, including spoofed sender numbers, carrier-delayed replays, tampered payloads, or messages from a formerly paired device.
- **Enforced Trust Invariants**:
  1. **Explicit owner opt-in**: Recovery is disabled by default; enabling requires owner action on the unlocked phone with clear, plain-language consent stating what can trigger location disclosure.
  2. **Separation from SOS**: Configuring or changing the primary SOS contact never grants Find My Phone recovery access; revoking recovery access never modifies the SOS contact.
  3. **Authentication beyond caller ID**: Matching the paired phone number alone is insufficient; every request must carry verifiable authentication tied to the active pairing credential and a unique request ID.
  4. **Silent drop (no error oracle)**: Any unpaired, tampered, duplicate/replayed, expired, rate-limited, or revoked request produces **zero** outbound SMS replies so unauthorized senders receive neither coordinates nor status confirmation.
  5. **Immediate offline revocation**: Revoking recovery on the owner's phone immediately invalidates the active pairing locally without requiring connectivity to the paired device.
  6. **Rate limiting**: Valid requests are rate-limited to prevent silent continuous tracking even by a paired device.
  7. **Evidence redaction**: Real phone numbers, precise coordinates, and pairing material must be redacted from all shared test logs and screenshots.

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Opt In, Pair One Recovery Device, View History, and Revoke Access (Priority: P1)

As the phone owner, I want to explicitly enable Find My Phone recovery on my unlocked phone, pair one trusted recovery device separately from my SOS contact, see my current recovery status and local request history, and revoke access at any time so that I stay in full control of who can request my location.

**Why this priority**: Owner consent, clear status visibility, and immediate revocation are non-negotiable privacy prerequisites before any remote location disclosure can exist.

**Independent Test**: Can be tested independently on Phone A (owner) and Phone B (requester) by enabling recovery, pairing Phone B while Phone A is unlocked, verifying the SOS contact remains independent, inspecting the paired status and local history, and revoking access to confirm pairing is immediately cleared.

**Acceptance Scenarios**:

1. **Given** recovery has not been enabled on Phone A, **When** the owner opens the recovery settings screen, **Then** recovery is shown as **Disabled**, no device is paired, and plain-language consent copy explains that enabling recovery allows one paired device to request a single SMS location reply while Phone A is locked.
2. **Given** Phone A is unlocked and has an SOS contact configured, **When** the owner pairs Phone B as the recovery device, **Then** Phone A shows recovery as **Enabled** with Phone B's label/identifier, and the SOS contact configuration remains completely separate and unchanged.
3. **Given** Phone B is paired with Phone A, **When** the owner pairs a different device, **Then** the previous pairing is replaced/revoked so at most one recovery device is paired at a time.
4. **Given** recovery requests (accepted or rejected) have occurred on Phone A, **When** the owner views the local request history, **Then** Phone A displays each recorded attempt with timestamp, request ID (when present), outcome (e.g., replied fresh, replied last known, replied unavailable, or rejected reason), without exposing raw pairing secrets.
5. **Given** Phone B is paired with Phone A, **When** the owner taps **Revoke Recovery Access** on Phone A (even with Wi-Fi and mobile data off), **Then** recovery immediately disables/clears the active pairing locally, logs the revocation in local history, and any future request from Phone B discloses no location.

---

### User Story 2 - Locked-Phone Remote Location Request and Single Correlated Reply (Priority: P1)

As the owner using my paired recovery device (Phone B) while my own phone (Phone A) is locked with the app in the background and both phones have Wi-Fi and mobile data turned off, I want to send one authenticated location request by SMS and receive one correlated SMS reply with Phone A's location so that I can locate my phone offline.

**Why this priority**: This is the core technical hypothesis of the prototype — proving whether an offline, locked Android phone can receive an SMS trigger, acquire location, and send one correlated SMS reply without being unlocked.

**Independent Test**: Can be tested independently on two physical Android phones (Wi-Fi and mobile data off, cellular SMS active, RCS inactive) by locking Phone A with the app in the background, sending a valid request from Phone B outdoors, and verifying Phone B receives exactly one correlated SMS reply within the agreed wait window without anyone unlocking or reopening Phone A.

**Acceptance Scenarios**:

1. **Given** Phone A and Phone B are paired, required SMS and background location prerequisites are granted on Phone A, Wi-Fi and mobile data are off on both phones (RCS inactive), and Phone A's app is in the background with the screen locked, **When** Phone B sends a valid, authenticated, unexpired request with a unique request ID, **Then** Phone A processes the request in the background without being unlocked or reopened and sends **exactly one** SMS reply correlated to that request ID within the agreed wait window.
2. **Given** Phone A is outdoors with location enabled and obtains a fresh fix within its bounded wait, **When** Phone A sends the correlated reply, **Then** the reply includes the matching request ID, plain-text readable coordinates, the location fix timestamp, and accuracy when available.
3. **Given** Phone B has sent a valid request and received a correlated reply, **When** the requester views Phone B, **Then** Phone B matches the reply to the request ID and displays the coordinates, fix timestamp, and accuracy (when available).
4. **Given** Phone A has recently sent an accepted location reply within the rate-limit cooldown window, **When** Phone B sends another valid request before the cooldown elapses, **Then** Phone A ignores the excess request without disclosing a location or sending a reply and records the rate-limited event in local history.

---

### User Story 3 - Deterministic Location Fallback Under Background Restrictions or Unavailable GPS (Priority: P1)

As the owner whose locked phone can receive and reply to an SMS request but cannot acquire a fresh GPS fix (due to indoor cover, disabled location, timeout, or Android background location / foreground-service restrictions), I want Phone A to return a clear fallback reply instead of failing silently or hanging indefinitely.

**Why this priority**: Android strictly limits background location updates and background foreground-service starts; even when SMS receipt and reply work, a fresh fix may be unavailable or blocked by the OS.

**Independent Test**: Can be tested independently by (a) triggering a valid request when a permitted saved fix exists and fresh acquisition is unavailable/blocked to verify `"Last known"` + original fix timestamp, and (b) triggering a valid request with no permitted saved fix to verify `"Location unavailable."`.

**Acceptance Scenarios**:

1. **Given** Phone A accepts a valid request and Android permits SMS processing, **When** a fresh fix cannot be acquired within the bounded wait (including when Android background location or foreground-service start restrictions prevent fresh acquisition) and a permitted saved fix exists, **Then** Phone A sends one correlated reply containing the saved coordinates labeled `"Last known"` along with the fix's **original** fix timestamp (and accuracy if available).
2. **Given** Phone A accepts a valid request, **When** no fresh fix is available and no permitted saved fix exists (or location permission is denied/revoked), **Then** Phone A sends one correlated reply containing the matching request ID and `"Location unavailable."`.
3. **Given** Phone A replies with a fallback (`"Last known"` or `"Location unavailable."`), **When** the owner later inspects Phone A's local history, **Then** the entry records both the fallback outcome and the distinct reason a fresh fix was unavailable (e.g., timeout, location disabled, permission denied, or OS background restriction).

---

### User Story 4 - Reject Unauthorized, Tampered, Replayed, Expired, and Revoked Requests Silently (Priority: P1)

As the phone owner, I want Phone A to silently ignore every request that is not a valid, unexpired, single-use authenticated request from my currently paired recovery device so that nobody can probe or track my location without active authorization.

**Why this priority**: Location disclosure is high-risk; any bypass or error-oracle reply violates owner privacy and safety.

**Independent Test**: Can be tested independently by sending five unauthorized cases to Phone A — (1) unpaired sender, (2) tampered payload, (3) replay of an already-accepted request ID, (4) expired request, and (5) new request after revocation — and confirming Phone A sends **zero** additional location replies.

**Acceptance Scenarios**:

1. **Given** Phone A has recovery enabled, **When** an SMS request arrives from an **unpaired** phone number or without valid authentication for the active pairing, **Then** Phone A discloses no location, sends **zero** replies, and logs the rejected attempt locally.
2. **Given** Phone A receives an SMS request from the paired device whose payload, request ID, timestamp, or authentication proof has been **tampered** with, **Then** Phone A discloses no location and sends **zero** replies.
3. **Given** Phone A already accepted and processed a request with unique ID `REQ-1`, **When** a **duplicate or replayed** SMS carrying `REQ-1` arrives, **Then** Phone A ignores it and sends **zero** additional replies.
4. **Given** a request's expiry timestamp has passed (including a carrier-delayed SMS delivered after Phone A returns to coverage), **When** the **expired** request arrives on Phone A, **Then** Phone A discloses no location and sends **zero** replies.
5. **Given** the owner has **revoked** recovery access on Phone A, **When** the formerly paired Phone B sends a new request, **Then** Phone A discloses no location and sends **zero** replies.

---

### User Story 5 - Out-of-Service, Delayed SMS, and Idle / Battery Saver Visibility (Priority: P2)

As the requester waiting for a reply when the owner's phone is out of coverage, delayed by the carrier, or idle in battery saver mode, I want clear status feedback when my wait window expires and clear diagnostic separation across SMS receipt, background execution, location availability, and reply delivery.

**Why this priority**: Cellular SMS delivery is asynchronous and Android power management (Doze / Battery Saver) can delay or block background execution; honest requester UX and separate diagnostic observations are essential to evaluate prototype viability.

**Independent Test**: Can be tested independently by (a) taking Phone A out of SMS coverage during a request to verify Phone B displays `"No reply yet."` at wait-window expiry and Phone A discloses no location if the delayed request arrives after expiry, and (b) repeating a baseline request while Phone A is idle with Battery Saver enabled and recording the four separate observations.

**Acceptance Scenarios**:

1. **Given** Phone B sends a valid request while Phone A is out of cellular SMS coverage, **When** Phone B's reply wait window expires with no correlated reply received, **Then** Phone B displays **`"No reply yet."`** (plainly noting the target phone may be out of coverage, off, or unable to reply).
2. **Given** Phone A's cellular service is restored **after** the pending request's expiry window has passed, **When** the carrier delivers the delayed SMS to Phone A, **Then** Phone A recognizes the request as expired, discloses **no** location, and records whether the delayed request arrived.
3. **Given** Phone A has been idle with **Battery Saver** enabled, **When** Phone B sends a valid request, **Then** the test separately observes and records (a) whether Phone A received the SMS, (b) whether background execution ran, (c) whether location was accessible, and (d) whether Phone B received a correlated reply — reported separately from the unlocked/normal-power baseline.

---

### Edge Cases

- **Clock skew between offline phones**: Because both phones have Wi-Fi and mobile data turned off, their system clocks may differ slightly; request expiry validation must account for a small documented clock-skew tolerance without extending replayability indefinitely.
- **Late reply arriving on Phone B after `"No reply yet."`**: If a valid reply was sent before expiry but delayed by the carrier until after Phone B's wait window ended, Phone B still matches and displays the correlated reply with its original fix timestamp.
- **App force-stopped or phone rebooted before request**: Local pairing state, accepted request IDs (for replay protection), rate-limit timestamp, and last-known fix persist across app restarts and device reboots.
- **Unrelated ordinary SMS messages**: Normal texts from friends, carriers, or the paired device that are not formatted as recovery requests are completely ignored by the recovery handler and do not clutter recovery history or trigger replies.
- **Multiple SMS parts or encoding**: Requests and replies stay concise plain-text ASCII/UTF-8 so they fit cleanly in standard cellular SMS without requiring MMS or data.

---

## Requirements *(mandatory)*

*Note: All requirements below describe observable product behavior and constraints, strictly separate from Kotlin/Android implementation choices (deferred to `/speckit-plan`).*

### Functional Requirements

- **FR-001 (Owner Opt-In & Consent)**: Recovery MUST be disabled by default. Enabling it MUST require explicit owner action on the unlocked owner phone alongside plain-language consent stating that one paired device can request a single SMS location reply while the phone is locked.
- **FR-002 (Single Paired Device)**: The system MUST support pairing at most **one** trusted recovery device at a time. Pairing a new device MUST replace and invalidate any prior pairing.
- **FR-003 (Separation from SOS Contact)**: Recovery pairing and revocation MUST be stored and managed independently from the primary SOS contact (`001-android-sos-mvp`).
- **FR-004 (Owner Status & Local History)**: The owner's phone MUST display whether recovery is enabled or disabled, which device is currently paired (if any), and a local request history recording accepted and rejected attempts, timestamps, request IDs (when present), and outcomes (including distinct failure/fallback reasons), without exposing pairing secrets.
- **FR-005 (Immediate Offline Revocation)**: The owner MUST be able to revoke recovery access on the owner's phone at any time with Wi-Fi and mobile data off; revocation MUST immediately invalidate the active pairing locally.
- **FR-006 (Authenticated Request Format)**: Valid recovery requests MUST include a unique request ID, a request timestamp/expiry bound, and verifiable authentication bound to the active pairing (not relying on SMS caller ID alone).
- **FR-007 (Silent Rejection of Unauthorized Requests)**: The owner's phone MUST ignore unpaired, tampered, duplicate/replayed (already-seen request ID), expired, rate-limited, and post-revocation requests without disclosing any location and with **zero** outbound SMS replies.
- **FR-008 (Rate Limiting)**: The owner's phone MUST bound how frequently valid requests can trigger a location reply (default prototype cooldown: 1 reply per 5 minutes).
- **FR-009 (Locked & Background Execution)**: When all required device prerequisites are granted and the owner's phone is locked with the app in the background, accepting a valid request MUST execute automatically without requiring the owner to unlock or reopen the phone.
- **FR-010 (Bounded Fresh Location & Fallback)**: After accepting a valid request, the owner's phone MUST attempt a fresh location fix within a bounded wait. If fresh acquisition succeeds within the freshness threshold, it MUST reply with plain-text coordinates, fix time, and accuracy (when available). If fresh acquisition is unavailable or prevented by Android background limits, it MUST reply with a permitted saved fix labeled `"Last known"` and its original fix timestamp, or `"Location unavailable."` when no permitted fix exists.
- **FR-011 (Single Correlated Reply)**: Each accepted request MUST trigger **at most one** outbound SMS reply correlated to that request's unique ID.
- **FR-012 (Requester Wait Window & Timeout Copy)**: After sending a request, the requester device MUST display a waiting state and, if no correlated reply arrives before the wait window expires, display `"No reply yet."`.
- **FR-013 (Offline Cellular SMS Operation)**: Pairing verification (once paired), sending requests, receiving requests, acquiring GPS location, and sending/receiving replies MUST operate with Wi-Fi and mobile data turned off on both phones, using cellular SMS with RCS inactive.

### Platform Prerequisites & Policy Constraints *(Explicitly Separated)*

The prototype treats the following three Android capabilities as **distinct prerequisites** to be verified separately on physical test devices:

1. **Prerequisite A — Incoming SMS Receipt (`RECEIVE_SMS`)**: Required for the owner's phone to receive and inspect authenticated recovery requests while locked/backgrounded. Must verify how the intended private test build obtains `RECEIVE_SMS` on actual test devices (including any Android restricted-settings steps for sideloaded builds).
2. **Prerequisite B — Automatic SMS Reply (`SEND_SMS`)**: Required to transmit one correlated location reply automatically without unlocking the owner's phone. Note that Google Play's physical-safety exception lists `SEND_SMS` for emergency alerts; Find My Phone recovery eligibility MUST be evaluated separately before any public Play Store release is proposed.
3. **Prerequisite C — Background Location & Execution Limits**: Foreground-only location permission is insufficient for ordinary background location access, and Android restricts both background location update frequency and starting location foreground services from the background. Receiving an SMS (`Prerequisite A`) and holding a background location grant each cover only part of the execution path.
   - **Required Fallback When A & B Succeed But C Prevents a Fresh Fix**: The owner's phone MUST NOT hang or crash; it MUST fall back deterministically to a permitted saved fix labeled `"Last known"` with its original fix timestamp, or `"Location unavailable."` if no permitted saved fix exists, and record the background-location block in local history.

### Key Entities *(conceptual, implementation-independent)*

- **RecoveryAuthorization**: Owner's opt-in state (`Enabled` / `Disabled`), paired recovery device identifier/phone number, optional label, active pairing credential reference, `pairedAt`, `revokedAt`, and `lastReplyAt` (for rate limiting). Strictly separate from `PrimarySosContact`.
- **RecoveryRequest**: Inbound or outbound SMS recovery message containing `requestId` (unique ID), `createdAt` / `expiresAt`, and `authProof`.
- **RecoveryReply**: Single outbound/inbound SMS correlated to `requestId`, carrying `locationState` (`Fresh`, `LastKnown`, or `Unavailable`), readable coordinates (when available), `originalFixTime`, and optional `accuracyMeters`.
- **RecoveryHistoryEntry**: Local audit record on the owner's phone storing `timestamp`, `requestId` (if parsed), `decision` (`Accepted` / `Rejected`), `reason` (e.g., `FreshFix`, `LastKnownFallback`, `LocationUnavailable`, `BackgroundLocationBlocked`, `Unpaired`, `Tampered`, `Replay`, `Expired`, `RateLimited`, `Revoked`), and `replyDispatched` (boolean). Contains no raw pairing secrets.

---

## Prototype Assumptions (Measurable Defaults for Review)

*The following defaults are proposed for the prototype and should be reviewed before `/speckit-plan`:*

| Parameter | Proposed Prototype Default | Rationale |
|---|---|---|
| **Request expiry** | **5 minutes** (300 seconds) from creation *(with ±2 minute clock-skew tolerance)* | Long enough for normal cellular SMS transit while preventing stale carrier-delayed SMS from disclosing location later. |
| **Requester reply wait window** | **90 seconds** before showing `"No reply yet."` | Covers inbound SMS transit + bounded 20s location wait + outbound SMS transit without leaving the requester guessing indefinitely. |
| **Owner fresh location wait bound** | **20 seconds** | Slightly longer than foreground SOS to give cold/background GPS a fair chance to lock while staying well inside the 90s reply window. |
| **Location freshness threshold** | **60 seconds** (`now - fixTime ≤ 60s` = fresh; older permitted saved fix = `"Last known"`) | Matches `001-android-sos-mvp` so freshness semantics remain consistent across both features. |
| **Valid-request rate limit** | **At most 1 reply per 5 minutes** (300 seconds) | Prevents rapid repeated polling / silent tracking even by a paired device. |

---

## Success Criteria & Continuation Decision Gate *(mandatory)*

### Locked-Phone Two-Phone Acceptance Scenarios *(Status: PENDING physical execution)*

**Preconditions**: Two owner-authorized physical Android phones (**Phone A** = owner, **Phone B** = requester) with active cellular SMS service. Pair while Phone A is unlocked. Turn **Wi-Fi and mobile data OFF** on both phones, leave **airplane mode OFF** for baseline runs, verify ordinary SMS works in both directions, and confirm test traffic uses **SMS** with **RCS inactive**.

Every run must record four distinct observations: **(1) SMS receipt**, **(2) background execution**, **(3) location availability**, and **(4) reply delivery** — plus build, phone models, Android versions, carriers, granted permissions, lock/power states, request-to-reply time, fix age, and Pass/Fail/Pending. Redact phone numbers, precise coordinates, and pairing material in shared evidence.

| Case | Acceptance Criterion | Status |
|---|---|---|
| **FMP-1: Locked Baseline** | Phone A app in background + screen locked. From Phone B, send a valid request. Phone A sends **exactly 1** correlated reply within the agreed wait window without anyone reopening or unlocking A. Outdoors with location enabled and required grants in place, demonstrate **at least 1 fresh fix per phone role**. Run **3 requests** (B → A), swap roles, and run **3 more** (A → B) (6 total). | **PENDING** |
| **FMP-2: Idle & Battery Saver** | Repeat after Phone A has been idle with **Battery Saver** enabled. Separately record whether A received the SMS, accessed location, and sent a reply. Reported separately from `FMP-1` baseline. | **PENDING** |
| **FMP-3: Location Fallback** | Test once with a permitted saved fix (and fresh fix unavailable) → reply says `"Last known"` with original fix time. Test once with no permitted saved fix → reply says `"Location unavailable."`. | **PENDING** |
| **FMP-4: Unauthorized Requests** | Send (a) unpaired request, (b) tampered request, (c) replay of an accepted request, (d) expired request, and (e) new request after revocation. Each rejected request produces **0** additional location replies. | **PENDING** |
| **FMP-5: Out of Service & Delayed SMS** | Take Phone A out of SMS coverage during a request → Phone B shows `"No reply yet."` when its wait window ends. Restore Phone A's service after the request expires → if carrier delivers the delayed request, Phone A discloses **no** location. Record whether the delayed request actually arrived. | **PENDING** |

### Continuation Decision Criteria (Beyond Prototype)

- **Proceed beyond prototype** ONLY when:
  1. `FMP-1` (all 6 locked baseline runs, including ≥ 1 fresh fix per role), `FMP-3`, `FMP-4` (0 replies across all 5 unauthorized cases), and `FMP-5` all pass on two physical Android phones with redacted evidence recorded.
  2. `FMP-2` (Idle & Battery Saver) behavior is measured and its real-world limitations are documented honestly for users.
  3. Distribution and policy eligibility for `RECEIVE_SMS`, `SEND_SMS`, and background location are explicitly evaluated (separating private/sideloaded use from public Google Play release).
- **Hold at prototype stage** if `FMP-1` fails on either device: identify exactly which prerequisite (`RECEIVE_SMS`, `SEND_SMS`, or background location / background execution restriction) blocked it and keep automatic recovery at prototype stage rather than shipping unreliable background behavior.
