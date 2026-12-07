# Locked-Phone Two-Phone Acceptance Checklist: Find My Phone Prototype

**Purpose**: Record physical two-phone verification results for `002-find-my-phone-prototype`, separating SMS receipt, background execution, location availability, and reply delivery.  
**Created**: 2026-12-06  
**Feature**: [spec.md](../spec.md)  
**Overall Status**: **PENDING** *(Keep pending until observed on two owner-authorized physical Android phones.)*

> **Privacy / Redaction Rule:** Redact all phone numbers, precise GPS coordinates, and pairing material before sharing this checklist or any attached logs/screenshots.

---

## Preconditions & Device Matrix

- [ ] **PRE-01**: Two owner-authorized physical Android phones (**Phone A** = owner, **Phone B** = requester) have active cellular SMS service.
- [ ] **PRE-02**: Phone A and Phone B are paired while Phone A is unlocked.
- [ ] **PRE-03**: Wi-Fi is **OFF** and mobile data is **OFF** on both phones.
- [ ] **PRE-04**: Airplane mode is **OFF** on both phones for baseline tests.
- [ ] **PRE-05**: Ordinary SMS works in both directions (A ↔ B) and test traffic uses **SMS** with **RCS inactive**.

| Role | Phone Model | Android Version | Carrier | Build / Commit | Grants (`RECEIVE_SMS`, `SEND_SMS`, Bg Location) |
|---|---|---|---|---|---|
| **Phone A** | _TBD_ | _TBD_ | _TBD_ | _TBD_ | _TBD_ |
| **Phone B** | _TBD_ | _TBD_ | _TBD_ | _TBD_ | _TBD_ |

---

## Acceptance Test Runs *(All PENDING)*

| Case / Run | Role (Requester → Owner) | Lock & Power State | SMS Received? | Bg Execution? | Location Available? (Fix Age) | Reply Delivered? (Elapsed) | Result |
|---|---|---|---|---|---|---|---|
| **FMP-1 Run 1** | B → A | Locked, app in background, normal power | _TBD_ | _TBD_ | _TBD_ | _TBD_ | **Pending** |
| **FMP-1 Run 2** | B → A | Locked, app in background, normal power | _TBD_ | _TBD_ | _TBD_ | _TBD_ | **Pending** |
| **FMP-1 Run 3** | B → A | Locked, app in background, normal power | _TBD_ | _TBD_ | _TBD_ | _TBD_ | **Pending** |
| **FMP-1 Run 4 (Swap)** | A → B | Locked, app in background, normal power | _TBD_ | _TBD_ | _TBD_ | _TBD_ | **Pending** |
| **FMP-1 Run 5 (Swap)** | A → B | Locked, app in background, normal power | _TBD_ | _TBD_ | _TBD_ | _TBD_ | **Pending** |
| **FMP-1 Run 6 (Swap)** | A → B | Locked, app in background, normal power | _TBD_ | _TBD_ | _TBD_ | _TBD_ | **Pending** |
| **FMP-2 Idle + Battery Saver** | B → A | Locked, idle, Battery Saver ON | _TBD_ | _TBD_ | _TBD_ | _TBD_ | **Pending** |
| **FMP-3a Last Known** | B → A | Locked; saved fix present, fresh fix unavailable | _TBD_ | _TBD_ | _TBD_ (`"Last known"` + orig time) | _TBD_ | **Pending** |
| **FMP-3b Unavailable** | B → A | Locked; no permitted saved fix | _TBD_ | _TBD_ | _TBD_ (`"Location unavailable."`) | _TBD_ | **Pending** |
| **FMP-4a Unpaired** | Unpaired → A | Locked | _TBD_ | _TBD_ | N/A (0 disclosed) | _TBD_ (expect 0) | **Pending** |
| **FMP-4b Tampered** | B (tampered) → A | Locked | _TBD_ | _TBD_ | N/A (0 disclosed) | _TBD_ (expect 0) | **Pending** |
| **FMP-4c Replay** | B (replay ID) → A | Locked | _TBD_ | _TBD_ | N/A (0 disclosed) | _TBD_ (expect 0) | **Pending** |
| **FMP-4d Expired** | B (expired) → A | Locked | _TBD_ | _TBD_ | N/A (0 disclosed) | _TBD_ (expect 0) | **Pending** |
| **FMP-4e Post-Revocation** | B (after revoke) → A | Locked | _TBD_ | _TBD_ | N/A (0 disclosed) | _TBD_ (expect 0) | **Pending** |
| **FMP-5 Out of Service & Delayed** | B → A | Out of coverage → restored after expiry | _TBD_ (record if delayed SMS arrived) | _TBD_ | N/A (0 disclosed) | B shows `"No reply yet."`; 0 replies after expiry | **Pending** |

## Prerequisite Blocker Summary *(Fill if FMP-1 Fails)*

- Blocking prerequisite identified: `[ ] None` / `[ ] RECEIVE_SMS` / `[ ] SEND_SMS` / `[ ] Background location / FGS restriction`
- Continuation decision: `[ ] Pending` / `[ ] Proceed beyond prototype` / `[ ] Hold at prototype stage`
