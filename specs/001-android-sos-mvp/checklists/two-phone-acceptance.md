# Two-Phone Physical Acceptance Checklist: Android SOS MVP

**Purpose**: Record real-world verification results for the Android SOS MVP on two physical Android phones over cellular SMS with Wi-Fi and mobile data turned off.  
**Created**: 2026-12-04  
**Feature**: [spec.md](../spec.md) | [plan.md](../plan.md)  
**Overall Status**: **PENDING** *(Do not mark complete until physical two-phone runs are executed and recorded below.)*

---

## Pre-Test Setup & Device Matrix

Before running any test case, verify and record the following preconditions:

- [ ] **PRE-01**: Two physical Android phones (Phone A and Phone B) have active SIMs with cellular SMS service.
- [ ] **PRE-02**: Wi-Fi is turned **OFF** on both Phone A and Phone B.
- [ ] **PRE-03**: Mobile data is turned **OFF** on both Phone A and Phone B.
- [ ] **PRE-04**: Airplane mode is **OFF** on both phones (except during AC-5).
- [ ] **PRE-05**: Ordinary SMS works in both directions (A → B and B → A) before testing the SOS app.
- [ ] **PRE-06**: Test conversation uses **SMS** transport with **RCS inactive**.
- [ ] **PRE-07**: Phone B receives test messages in its standard messaging app (no companion app).

| Role | Phone Model | Android Version | Carrier | Default Messaging App | RCS Status |
|---|---|---|---|---|---|
| **Phone A** | _TBD_ | _TBD_ | _TBD_ | _TBD_ | _Confirm Inactive_ |
| **Phone B** | _TBD_ | _TBD_ | _TBD_ | _TBD_ | _Confirm Inactive_ |

---

## Acceptance Test Cases *(All PENDING)*

### AC-1: Successful SOS (Outdoors)
- [ ] **PENDING** — On Phone A outdoors, trigger SOS, let countdown finish, and tap Send in the SMS composer.
  - Verify Phone B receives **exactly 1** SMS for that attempt.
  - Verify text contains: SOS label, clear request for help, readable coordinates, location fix time, and accuracy (if available).
  - **Elapsed time (tap Send → receipt on Phone B)**: `_TBD_ seconds`
  - **Result**: `PENDING` | **Notes**: _None yet_

### AC-2: Repeatability (6 Total Runs — 3 Baseline + 3 Swapped)
- [ ] **PENDING** — Complete 3 successful baseline sends (Phone A → Phone B), then swap phone roles and complete 3 more (Phone B → Phone A).

| Run | Direction | Sender Model / OS / Carrier | Receiver Model / OS / Carrier | Elapsed Time (s) | Result | Notes |
|---|---|---|---|---|---|---|
| 1 | A → B | _TBD_ | _TBD_ | _TBD_ | `PENDING` | |
| 2 | A → B | _TBD_ | _TBD_ | _TBD_ | `PENDING` | |
| 3 | A → B | _TBD_ | _TBD_ | _TBD_ | `PENDING` | |
| 4 | B → A | _TBD_ | _TBD_ | _TBD_ | `PENDING` | |
| 5 | B → A | _TBD_ | _TBD_ | _TBD_ | `PENDING` | |
| 6 | B → A | _TBD_ | _TBD_ | _TBD_ | `PENDING` | |

### AC-3: Cancellation (Zero Messages Sent)
- [ ] **PENDING — AC-3a**: Start SOS on Phone A and cancel during the countdown. Verify Phone B receives **0** messages. (`Result: PENDING`)
- [ ] **PENDING — AC-3b**: Start SOS on Phone A, let countdown finish so SMS composer opens, then close the SMS composer before tapping Send. Verify Phone B receives **0** messages. (`Result: PENDING`)

### AC-4: Location Fallback
- [ ] **PENDING — AC-4a (Last known)**: Save a fresh fix via a prior SOS/fix, then disable device Location services and trigger SOS. Verify Phone B receives a text showing `"Last known"` and the **original** fix time. (`Result: PENDING`)
- [ ] **PENDING — AC-4b (Location unavailable)**: Clear saved fix / fresh install and deny location permission, then trigger SOS. Verify Phone B receives a text showing `"Location unavailable."` (`Result: PENDING`)

### AC-5: Unavailable SMS Service
- [ ] **PENDING** — Put Phone A in **airplane mode** with **Wi-Fi off** and run the SOS send flow.
  - Verify the SOS app's status stays at `"Message prepared"` (delivery status unknown).
  - Record messaging app behavior: `[ ] Fails immediately` / `[ ] Queues text` / `[ ] Sends after service returns`
  - **Result**: `PENDING` | **Notes**: _None yet_

### AC-6: Accessible SOS (TalkBack + Large Text)
- [ ] **PENDING** — Enable **TalkBack** and **Large text** on Phone A.
  - Complete primary contact setup.
  - Start SOS through the **accessible confirmation path** (no hold required).
  - Cancel during the countdown.
  - Verify every control has a meaningful spoken label and remains usable without clipping or overlap.
  - **Result**: `PENDING` | **Notes**: _None yet_
