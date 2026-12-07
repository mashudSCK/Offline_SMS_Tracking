# Feature Specification: Android SOS MVP (Offline SMS Tracking)

**Feature Branch**: `001-android-sos-mvp`  
**Created**: 2026-12-04  
**Status**: Draft  
**Input**: User description: "Define the Android SOS MVP for Offline SMS Tracking. A user with mobile data and Wi-Fi turned off can prepare an SOS text for one trusted contact and send it using Android’s default messaging app. The recipient reads it as an ordinary SMS on a second phone. Cellular SMS service is required."

---

## Overview & Scope Boundaries

### In Scope (MVP)

- Saving and updating **one primary SOS contact** on the device, plus preparing a clearly labeled **test message** to verify the flow.
- Triggering SOS via a **hold gesture** followed by a **short, cancellable countdown**, plus an **accessible confirmation flow** for users who cannot perform a hold gesture.
- Attempting to acquire a **fresh device location** within a short, bounded wait, with deterministic fallback to a **saved `"Last known"` fix** (with original fix time) or **`"Location unavailable."`** when no fix can be obtained or location permission is denied.
- Handing off the prefilled recipient and plain-text message to **Android's default SMS composer**, where the user taps Send.
- Reporting **`"Message prepared"`** after composer handoff (leaving delivery status explicitly unknown) and providing a **copyable fallback screen** if the SMS composer cannot open.

### Out of Scope (Tracked Separately)

- **Automatic or background SMS sending** without user confirmation in the default messaging app (tracked in a separate specification).
- **Find My Phone** / remote inbound-SMS location queries (tracked in a separate specification).
- **Multiple SOS contacts** or broadcast lists.
- **Internet-dependent features** (cloud sync, map tiles, RCS-only transport, or a companion app on the recipient's phone).

---

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Configure Primary SOS Contact and Prepare Test Message (Priority: P1)

As a user setting up Offline SMS Tracking on my Android phone, I want to save or update one trusted SOS contact number and prepare a clearly labeled test message so that I can verify my contact receives ordinary offline SMS messages before an emergency occurs.

**Why this priority**: Every SOS flow depends on having a valid primary contact configured on-device, and a non-alarming test message lets the user validate end-to-end SMS reachability safely.

**Independent Test**: Can be tested independently by entering a phone number, saving it, restarting the app to verify persistence, updating the number, and triggering the test message preparation to verify the default SMS composer opens with the saved contact and a clearly labeled test text.

**Acceptance Scenarios**:

1. **Given** no primary SOS contact is saved, **When** the user opens the app, **Then** the app prompts the user to enter a primary SOS contact number and prevents starting an SOS until a valid number is saved.
2. **Given** the user enters a valid phone number (with optional display label) and saves it, **When** the user closes and reopens the app, **Then** the saved primary SOS contact remains stored on the device and is displayed as the active SOS recipient.
3. **Given** a primary SOS contact is already saved, **When** the user edits and saves a new phone number, **Then** subsequent test and SOS messages target the updated number.
4. **Given** a primary SOS contact is saved, **When** the user selects "Prepare Test Message", **Then** the default SMS composer opens prefilled with the primary contact number and a plain-text message clearly labeled as a non-emergency test (e.g., starting with `TEST`), and the SOS app reports `"Message prepared"`.
5. **Given** the user enters an empty or invalid phone number (e.g., containing no dialable digits), **When** the user attempts to save, **Then** the app rejects the input with a clear, accessible validation message and retains any previously saved valid contact.

---

### User Story 2 - Trigger Offline SOS and Hand Off to Default SMS Composer (Priority: P1)

As a user in an emergency with mobile data and Wi-Fi turned off, I want to start an SOS via a deliberate hold gesture and short countdown so that my phone prepares a clear help text with my fresh location and opens the default SMS composer ready for me to tap Send.

**Why this priority**: This is the core value proposition of the MVP — preparing and handing off an actionable, plain-text offline SOS message with coordinates to a trusted contact.

**Independent Test**: Can be tested independently on a phone with Wi-Fi and mobile data off (and cellular SMS active) by holding the SOS control, letting the countdown complete outdoors, tapping Send in the default SMS composer, and verifying Phone B receives one plain-text SMS with the SOS label, help request, readable coordinates, fix time, and accuracy (when available).

**Acceptance Scenarios**:

1. **Given** a primary SOS contact is saved and location permission is granted, **When** the user holds the SOS control for the required hold duration, **Then** a short, cancellable countdown begins with clear visual and spoken/accessible status feedback.
2. **Given** the countdown finishes without cancellation and a fresh location fix is acquired within the bounded wait, **When** the SOS message is prepared, **Then** the app opens Android's default SMS composer prefilled with the primary contact and a plain-text message containing:
   - an explicit SOS label,
   - a clear request for help,
   - readable plain-text coordinates (latitude and longitude),
   - the location fix timestamp, and
   - accuracy when available.
3. **Given** the default SMS composer has opened with the prefilled SOS message, **When** the user returns to or views the SOS app, **Then** the SOS app displays `"Message prepared"` and explicitly indicates that delivery status is unknown (never claiming `"Sent"` or `"Delivered"`).
4. **Given** the user releases the SOS hold control before the hold threshold is met, **When** the gesture ends early, **Then** no countdown starts and no SMS composer is opened.
5. **Given** the user completes one SOS attempt and taps Send in the SMS composer, **When** Phone B receives the message over cellular SMS (with Wi-Fi, mobile data, and RCS inactive), **Then** Phone B receives exactly one ordinary plain-text SMS for that attempt.

---

### User Story 3 - Cancel SOS Before Sending (Priority: P1)

As a user who accidentally triggered SOS or no longer needs help, I want to cancel during the countdown or back out of the SMS composer without sending so that my trusted contact is never falsely alarmed.

**Why this priority**: Preventing false alarms is essential for trust and safety in any emergency trigger flow.

**Independent Test**: Can be tested independently by (a) starting SOS and cancelling during the countdown, and (b) letting the countdown finish and closing the SMS composer without tapping Send, then confirming Phone B receives zero messages.

**Acceptance Scenarios**:

1. **Given** an SOS countdown is active, **When** the user activates the Cancel control, **Then** the countdown stops immediately, location acquisition for that attempt is cancelled, the SMS composer is not opened, the app returns to its ready state with a clear "SOS cancelled" status, and Phone B receives zero messages.
2. **Given** the countdown has finished and the default SMS composer has opened with the prefilled message, **When** the user closes or navigates back from the SMS composer without tapping Send, **Then** Phone B receives zero messages.

---

### User Story 4 - Deterministic Location Fallback When Offline or Denied (Priority: P1)

As a user whose phone cannot obtain a fresh GPS fix in time, has location services disabled, or has denied location permission, I want the SOS message to still be prepared quickly with clear location status so that an emergency message is never blocked by GPS failure.

**Why this priority**: In real emergencies (indoors, under cover, low battery, denied permission), GPS fixes often fail or time out. The user must still be able to send an SOS within a bounded wait.

**Independent Test**: Can be tested independently via automated fallback tests and on a physical device by (a) acquiring/saving a fix then disabling location services and triggering SOS to verify `"Last known"` + original timestamp, and (b) clearing saved fixes and denying location permission then triggering SOS to verify `"Location unavailable."`.

**Acceptance Scenarios**:

1. **Given** a fresh location fix was previously acquired and saved on the device, **When** location services are disabled or a fresh fix cannot be acquired within the bounded wait during a new SOS attempt, **Then** the app stops waiting when the bound expires and prepares the SOS message using the saved fix labeled `"Last known"` along with its original fix timestamp (and accuracy if recorded).
2. **Given** no saved fix exists on the device and location permission is denied (or location cannot be obtained within the bounded wait), **When** the user completes the SOS trigger, **Then** the app prepares the SOS message containing `"Location unavailable."` without crashing or blocking the handoff.
3. **Given** a fresh location fix IS acquired during an SOS attempt, **When** the message is prepared, **Then** that fresh fix (coordinates, original timestamp, and accuracy if available) is saved on-device as the latest known fix for future fallback use.

---

### User Story 5 - Composer Unavailable & Unavailable SMS Service Handling (Priority: P2)

As a user attempting to send an SOS when no SMS app can be launched or when cellular service is unavailable, I want honest status reporting and a manual copy fallback so that I am never misled about delivery and can still copy my SOS details.

**Why this priority**: Users must know the exact boundary of what the app did (`"Message prepared"`) and still have access to the formatted text if the OS cannot launch an SMS composer.

**Independent Test**: Can be tested independently by (a) simulating no SMS handler on the device to verify the copy fallback screen displays recipient + message + copy actions, and (b) enabling airplane mode (with Wi-Fi off) on Phone A and running the SOS flow to confirm the SOS app stays at `"Message prepared"` and does not fabricate delivery status.

**Acceptance Scenarios**:

1. **Given** the device cannot open an SMS composer for the handoff, **When** the SOS message is prepared, **Then** the SOS app displays the primary contact number and full prepared message text on screen along with a working copy action (and clear notice that the messaging app could not be opened).
2. **Given** Phone A is in airplane mode with Wi-Fi off, **When** the user completes the SOS trigger and attempts to send in the default messaging app, **Then** the SOS app status remains at `"Message prepared"` (delivery status unknown), and the messaging app's own offline behavior (fail, queue, or send on service return) is left to the messaging app and observed honestly.

---

### User Story 6 - Accessible SOS Setup, Trigger, and Cancellation (Priority: P1)

As a user who relies on TalkBack, large text, or cannot perform a press-and-hold gesture, I want an accessible confirmation path and properly labeled, scalable controls so that I can set up my contact, start SOS, and cancel independently.

**Why this priority**: Emergency tools must be usable by people with motor or visual disabilities; a hold-only trigger excludes users who cannot sustain a press gesture.

**Independent Test**: Can be tested independently with TalkBack and large text enabled by configuring the primary contact, initiating SOS through the accessible confirmation path, and cancelling during the countdown while verifying every control has a meaningful spoken label and remains readable and usable.

**Acceptance Scenarios**:

1. **Given** TalkBack and large text are enabled, **When** the user navigates the setup screen, **Then** the contact input field, save action, test message action, and validation messages each have meaningful accessible labels, remain visible without text clipping or overlap, and can be operated without requiring gestures incompatible with TalkBack.
2. **Given** a primary SOS contact is saved and the user cannot or chooses not to use the hold gesture, **When** the user activates the accessible SOS confirmation path, **Then** the app presents an explicit confirmation step before starting the cancellable countdown (preventing accidental single-tap triggers while avoiding any hold requirement).
3. **Given** the countdown was started via the accessible confirmation path with TalkBack enabled, **When** the user activates Cancel, **Then** the countdown is cancelled immediately, TalkBack announces the cancellation status, and zero messages are sent.

---

### Edge Cases

- **No contact saved when SOS attempted**: SOS trigger controls are disabled or redirect clearly to contact setup; no composer launches with an empty recipient.
- **Invalid or formatting-heavy phone numbers**: Numbers entered with spaces, dashes, parentheses, or leading `+` country codes are accepted if they contain valid dialable digits; strings with no dialable digits are rejected.
- **Rapid repeated triggers / double taps**: Starting an SOS while a countdown or location wait is already active does not spawn duplicate countdowns or open multiple SMS composers.
- **App backgrounded or rotated during countdown**: Countdown state and active preparation survive configuration changes (rotation, font scale change) cleanly without losing the ability to cancel or duplicating handoffs.
- **Fresh fix without accuracy metadata**: If a location provider returns coordinates and a timestamp without an accuracy value, the message omits the accuracy field cleanly rather than printing `null`, `0m`, or `NaN`.
- **Stale saved fix**: When falling back to a saved fix, the message always includes the `"Last known"` label and the fix's original timestamp (not the current time) so the recipient knows how old the coordinates are.
- **Special characters or long text in SMS**: The prepared message stays concise, plain ASCII/UTF-8 text without requiring internet links or MMS attachments, so it transmits cleanly as a standard cellular SMS.

---

## Requirements *(mandatory)*

*Note: All requirements below describe observable product behavior and are strictly separate from implementation choices.*

### Functional Requirements

- **FR-001 (Primary Contact Storage)**: The system MUST allow the user to enter, save, view, and update exactly one primary SOS contact phone number (with an optional human-readable label) stored locally on the device.
- **FR-002 (Contact Validation)**: The system MUST validate that a saved phone number contains dialable digits and reject empty or non-dialable inputs with a clear error message.
- **FR-003 (Test Message Preparation)**: The system MUST allow the user to prepare a clearly labeled test message addressed to the saved primary contact using the same SMS composer handoff flow, visually and textually distinct from a real SOS (explicitly marked as a test).
- **FR-004 (Hold-to-Start SOS)**: The system MUST provide a primary SOS trigger activated by a deliberate press-and-hold gesture to reduce accidental activation.
- **FR-005 (Accessible Confirmation Flow)**: The system MUST provide an alternative accessible confirmation flow (no hold gesture required) that requires explicit confirmation before starting the SOS countdown.
- **FR-006 (Cancellable Countdown)**: After either trigger path is confirmed, the system MUST run a short, visible, and accessible countdown (default: 5 seconds) during which the user can cancel with a single prominent action before any SMS composer handoff occurs.
- **FR-007 (Single-Attempt Guarantee)**: Each completed SOS trigger MUST result in at most one SMS composer handoff for that attempt.
- **FR-008 (Bounded Fresh Location Acquisition)**: When SOS is triggered, the system MUST attempt to obtain a fresh device location fix within a short, bounded wait (default: 8 seconds, running concurrently with or immediately following the countdown so total wait stays bounded) without requiring mobile data or Wi-Fi.
- **FR-009 (Fresh Fix Persistence)**: Whenever a fresh location fix is successfully obtained, the system MUST persist it locally on the device along with its original fix timestamp and accuracy (when available) as the latest saved fix.
- **FR-010 (SOS Message Content — Fresh Fix)**: When a fresh fix is available, the prepared plain-text SOS message MUST include: an SOS label, a clear request for help, readable plain-text latitude/longitude coordinates, the location fix timestamp, and the accuracy value when available.
- **FR-011 (SOS Message Content — Last Known Fallback)**: When a fresh fix is unavailable within the bounded wait (including when location services are disabled) and a previously saved fix exists, the prepared SOS message MUST use the saved fix, explicitly label it `"Last known"`, and include its original fix timestamp (and accuracy when available).
- **FR-012 (SOS Message Content — Location Unavailable Fallback)**: When location permission is denied, OR when no fresh fix can be obtained and no saved fix exists, the prepared SOS message MUST include `"Location unavailable."` and MUST still proceed to SMS preparation without blocking.
- **FR-013 (Default SMS Composer Handoff)**: The system MUST hand off the recipient number and prepared message body to the device's default SMS messaging app composer so that the user taps Send inside the messaging app. The system MUST NOT send SMS messages automatically in the background in this MVP.
- **FR-014 (Honest Preparation Status)**: Immediately after handing off to the SMS composer, the system MUST report `"Message prepared"` and indicate that delivery status is unknown (never reporting `"Sent"` or `"Delivered"`).
- **FR-015 (Composer Unavailable Fallback)**: If the default SMS composer cannot be opened, the system MUST display the recipient phone number and the full prepared message text on screen with a copy action so the user can manually paste and send it.
- **FR-016 (Accessibility & Large Text)**: All interactive controls, status announcements, and error messages MUST have meaningful accessibility labels, support TalkBack navigation and activation without hold-only barriers, and remain readable and usable with large system text enabled.
- **FR-017 (Offline Operation)**: All app functionality (contact setup, SOS trigger, countdown, GPS location acquisition, message formatting, and SMS composer handoff) MUST operate with mobile data and Wi-Fi turned off.

### Key Entities *(conceptual, implementation-independent)*

- **PrimarySosContact**: The single trusted recipient configured on the device. Attributes: `phoneNumber` (required, normalized/trimmed string with dialable digits), `displayName` (optional label), `updatedAt` (timestamp).
- **LocationFix**: A geographic position reading captured from the device. Attributes: `latitude` (decimal degrees), `longitude` (decimal degrees), `fixTime` (epoch/timestamp of when the fix was recorded), `accuracyMeters` (optional positive numeric value), `sourceStatus` (`Fresh` or `LastKnown`).
- **PreparedSosMessage**: The formatted plain-text payload ready for SMS handoff. Attributes: `recipientNumber`, `kind` (`SOS` or `TEST`), `body` (plain-text string), `locationState` (`Fresh`, `LastKnown`, or `Unavailable`), `preparedAt` (timestamp).
- **SosSessionState**: Current UI/workflow state of an SOS interaction. States: `NeedsContact`, `Ready`, `ConfirmingAccessible`, `CountingDown(secondsRemaining)`, `AcquiringLocation`, `MessagePrepared(deliveryStatus = Unknown)`, `ComposerUnavailable(recipient, body)`, `Cancelled`.

---

## Success Criteria *(mandatory)*

### Automated & Functional Outcomes

- **SC-001**: 100% of message formatting unit tests pass across all 4 variants: fresh fix (with and without accuracy), `"Last known"` fallback (preserving original timestamp), `"Location unavailable."` fallback, and clearly labeled `TEST` message.
- **SC-002**: 100% of location fallback unit tests pass: fresh fix within timeout, timeout falling back to saved fix, location disabled falling back to saved fix, permission denied with no saved fix producing `"Location unavailable."`, and fresh fix updating the persisted last-known fix.
- **SC-003**: 100% of SOS trigger and cancellation state tests pass: hold completion, early release, accessible confirmation flow, countdown cancellation, and composer-unavailable copy fallback.

### Two-Phone Physical Acceptance Criteria *(Status: PENDING physical device execution)*

**Test Environment Preconditions**:
- Two physical Android phones (Phone A and Phone B) with active cellular SMS service.
- Wi-Fi and mobile data turned **OFF** on both phones; airplane mode **OFF** on both phones (except Case 5).
- Ordinary SMS verified working in both directions before testing.
- Test conversation confirmed using **SMS** transport with **RCS inactive**.
- Phone B receives messages in its standard messaging app.

| Case | Scenario | Required Evidence & Pass Condition | Status |
|---|---|---|---|
| **AC-1** | **Successful SOS** | Outdoors on Phone A, trigger SOS, let countdown finish, tap Send in SMS composer. Phone B receives **exactly 1** text with SOS label, clear request for help, readable coordinates, and location fix time. Record elapsed time from tapping Send to receipt. | **PENDING** |
| **AC-2** | **Repeatability** | Complete 3 successful baseline sends (A → B), swap roles (B → A), complete 3 more (6 total). Record phone models, Android versions, carriers, and Pass/Fail per run. | **PENDING** |
| **AC-3** | **Cancellation** | Cancel once during countdown and once by closing SMS composer before tapping Send. Phone B receives **0** messages from both attempts. | **PENDING** |
| **AC-4** | **Location Fallback** | (a) Disable location after saving a fix → Phone B receives text showing `"Last known"` and original fix time. (b) No saved fix + location permission denied → Phone B receives text showing `"Location unavailable."` | **PENDING** |
| **AC-5** | **Unavailable SMS Service** | Put Phone A in airplane mode with Wi-Fi off and attempt send flow. SOS app status stays at `"Message prepared"`. Record whether messaging app fails, queues, or sends after service returns. | **PENDING** |
| **AC-6** | **Accessible SOS** | With TalkBack and large text enabled, complete setup, start SOS via accessible confirmation path, and cancel. Every control has a meaningful label and remains usable. | **PENDING** |

*Detailed recording tables for AC-1 through AC-6 are maintained in `specs/001-android-sos-mvp/checklists/two-phone-acceptance.md` and remain `PENDING` until physically executed and recorded.*

---

## Assumptions

- **Cellular SMS Service**: The user's device has an active SIM/cellular plan capable of sending standard SMS; the app cannot send messages without cellular SMS service.
- **Default Messaging App**: Android provides a default SMS messaging app capable of handling standard SMS compose handoffs; when unavailable, the copy fallback screen covers the gap.
- **Default Timing Constants**: Hold duration defaults to 2 seconds, cancellable countdown defaults to 5 seconds, and fresh location wait bound defaults to 8 seconds (adjustable in implementation if physical testing shows better ergonomics).
- **Timestamp Format**: Fix timestamps are formatted in a human-readable local time string (e.g., `YYYY-MM-DD HH:mm` with timezone offset or short zone label) so the recipient on an ordinary SMS phone can read them immediately without parsing epoch seconds.
- **Single-Language MVP**: Initial MVP copy is in clear, plain English.
