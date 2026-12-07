# Locked-Phone Two-Phone SMS Test Quickstart: Find My Phone Prototype

**Feature**: `002-find-my-phone-prototype` | **Spec**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md)  
**Physical Verification Status**: **PENDING** *(Keep pending until both phone roles have been tested and recorded on two physical Android phones.)*

> **Privacy / Redaction Rule:** Redact all phone numbers (e.g., `[REDACTED-A]`, `[REDACTED-B]`), precise GPS coordinates (e.g., `14.59xxx, 120.98xxx`), and pairing secrets/codes before sharing any logs, screenshots, or tables from this quickstart.

---

## 1. Local Build, Unit Tests & Device Install Steps

### Build & Automated Tests (Windows PowerShell)

1. **Run Find My Phone prototype unit tests and build the private prototype debug APK**:
   ```powershell
   .\gradlew.bat :app:testRecoveryPrototypeDebugUnitTest :app:assembleRecoveryPrototypeDebug
   ```
   Verified APK path: `app\build\outputs\apk\recoveryPrototype\debug\app-recoveryPrototype-debug.apk` (`9,259,313` bytes, SHA-256 `BC4CD214BBF622D4C65DEA1A3130D374F11624A6A218351BC5C76D695D3D9741`, `applicationId = com.offlinesmstracking.sos.recovery`).
   > **Current physical-device blocker:** `adb devices -l` showed only `emulator-5554` (0 physical Android phones with active cellular SMS attached). Tasks `T004` and `T019`–`T024` remain `PENDING` until two physical phones are connected and tested.

2. **Regression-check the existing SOS MVP flavor (unchanged permissions & tests)**:
   ```powershell
   .\gradlew.bat :app:testSosDebugUnitTest :app:assembleSosDebug
   ```

### Install Identical Prototype APK on Both Physical Phones

1. **Discover connected phones**:
   ```powershell
   adb devices -l
   ```
   Record serials as `<PHONE_A_SERIAL>` (owner) and `<PHONE_B_SERIAL>` (requester).

2. **Install the exact same prototype APK on both phones via ADB** *(ADB install bypasses Android 13+'s sideloaded restricted-settings block for `RECEIVE_SMS` and `SEND_SMS`)*:
   ```powershell
   adb -s <PHONE_A_SERIAL> install -r app\build\outputs\apk\recoveryPrototype\debug\app-recoveryPrototype-debug.apk
   adb -s <PHONE_B_SERIAL> install -r app\build\outputs\apk\recoveryPrototype\debug\app-recoveryPrototype-debug.apk
   ```
   *If installing manually via APK file manager instead of `adb` on Android 13+: open **Settings → Apps → Offline SMS SOS (Recovery) → ⋮ → Allow restricted settings** before granting SMS permissions.*

3. **Grant required prototype permissions on both phones** (so roles can be swapped):
   - SMS permissions (`RECEIVE_SMS`, `SEND_SMS`): grant when prompted, or via ADB:
     ```powershell
     adb -s <PHONE_A_SERIAL> shell pm grant com.offlinesmstracking.sos.recovery android.permission.RECEIVE_SMS
     adb -s <PHONE_A_SERIAL> shell pm grant com.offlinesmstracking.sos.recovery android.permission.SEND_SMS
     adb -s <PHONE_A_SERIAL> shell pm grant com.offlinesmstracking.sos.recovery android.permission.ACCESS_FINE_LOCATION
     adb -s <PHONE_A_SERIAL> shell pm grant com.offlinesmstracking.sos.recovery android.permission.ACCESS_COARSE_LOCATION
     adb -s <PHONE_A_SERIAL> shell pm grant com.offlinesmstracking.sos.recovery android.permission.ACCESS_BACKGROUND_LOCATION
     ```
     *(Repeat for `<PHONE_B_SERIAL>`. On Android 11+, verify in **Settings → Apps → Permissions → Location** that **Allow all the time** is selected.)*

---

## 2. Two-Phone Environment Preconditions

- [ ] Two owner-authorized physical Android phones (**Phone A** and **Phone B**) with active SIMs and working cellular SMS service.
- [ ] Identical `recoveryPrototype` debug APK installed on both phones.
- [ ] Phone A and Phone B **paired while both are unlocked**.
- [ ] **Wi-Fi OFF** and **mobile data OFF** on both phones.
- [ ] **Airplane mode OFF** on both phones for baseline tests.
- [ ] **RCS inactive** for the test conversation between Phone A and Phone B.
- [ ] Ordinary plain-text SMS verified working in both directions (A ↔ B) before starting Case 1.

---

## 3. Build & Device Matrix *(Fill Before Running)*

| Field | Value |
|---|---|
| **Build / Commit** | `0.1.0-mvp-recovery-proto` (`:app:assembleRecoveryPrototypeDebug` verified 2026-12-06) |
| **Prototype APK SHA-256** | `BC4CD214BBF622D4C65DEA1A3130D374F11624A6A218351BC5C76D695D3D9741` |
| **Test Date** | `<YYYY-MM-DD>` |

| Role | Phone Model | Android Version | Carrier | Installer (`adb` / sideload) | Grants (`RECEIVE_SMS`, `SEND_SMS`, `Bg Location`) |
|---|---|---|---|---|---|
| **Phone A** | `<MODEL_A>` | `<ANDROID_A>` | `<CARRIER_A>` | `<INSTALLER_A>` | `<GRANTS_A>` |
| **Phone B** | `<MODEL_B>` | `<ANDROID_B>` | `<CARRIER_B>` | `<INSTALLER_B>` | `<GRANTS_B>` |

---

## 4. Locked-Phone Two-Phone Test Cases *(All PENDING)*

### Case 1 — Locked Baseline (6 Runs: 3 B → A, Swap Roles, 3 A → B)
- **Procedure**: Go outdoors. Put owner phone's app in the background and **lock the screen**. From the requester phone, send a valid recovery request. Do **not** unlock or reopen the owner phone. Repeat **3 times** (B → A), then swap roles and repeat **3 times** (A → B).
- **Pass condition**: Each request produces **exactly 1** correlated reply within the agreed wait window (90s) while the owner phone stays locked, with **at least 1 fresh outdoor fix per phone role**.

### Case 2 — Idle and Battery Saver *(Reported Separately from Baseline)*
- **Procedure**: Enable **Battery Saver** on the owner phone, lock it, and let it sit idle (e.g., 10–15 minutes). Send a valid request from the requester phone.
- **Record separately**: (1) Did owner receive the SMS? (2) Did background execution run? (3) Was location available? (4) Did a correlated reply reach the requester?

### Case 3 — Location Fallback
- **Procedure**: Make a fresh fix unavailable (e.g., disable Location or go indoors where GPS times out).
  - **3a**: With a permitted saved fix present → reply must say `"Last known"` with the **original** fix timestamp.
  - **3b**: With no permitted saved fix (clean state / location permission denied) → reply must say `"Location unavailable."`.

### Case 4 — Rejected Requests (5 Subcases)
- **Procedure**: Send (4a) **unpaired** request, (4b) **tampered** request, (4c) **replay** of an already-accepted request ID, (4d) **expired** request, and (4e) new request **after revocation** on the owner phone.
- **Pass condition**: Each produces **0** additional location replies. Record the observation window (e.g., 120s) AND check the owner phone's local request history afterwards to **distinguish a confirmed rejection from an undelivered SMS**.

### Case 5 — Loss of SMS Service & Delayed SMS
- **Procedure**: Put the owner phone out of SMS coverage (e.g., airplane mode with Wi-Fi off) and send a valid request from the requester phone. Wait past the 90s reply wait window and confirm requester displays **`"No reply yet."`**. Keep owner out of service until after the **5-minute** request expiry passes, then restore cellular service.
- **Pass condition**: If the carrier delivers the delayed SMS after expiry, the owner phone discloses **0** location replies. Record whether the delayed SMS actually arrived in local history.

---

## 5. Physical Test Results Log *(All PENDING)*

| Run | Requester → Owner | Lock & Power State | SMS Received? | Bg Execution? | Location Available? (Fix Age) | Reply Delivered? (Req→Reply Time / Obs Window) | Result |
|---|---|---|---|---|---|---|---|
| **Baseline 1** | B → A | Locked, bg, normal | _TBD_ | _TBD_ | _TBD_ | _TBD_ | **Pending** |
| **Baseline 2** | B → A | Locked, bg, normal | _TBD_ | _TBD_ | _TBD_ | _TBD_ | **Pending** |
| **Baseline 3** | B → A | Locked, bg, normal | _TBD_ | _TBD_ | _TBD_ | _TBD_ | **Pending** |
| **Baseline 4 (Swap)** | A → B | Locked, bg, normal | _TBD_ | _TBD_ | _TBD_ | _TBD_ | **Pending** |
| **Baseline 5 (Swap)** | A → B | Locked, bg, normal | _TBD_ | _TBD_ | _TBD_ | _TBD_ | **Pending** |
| **Baseline 6 (Swap)** | A → B | Locked, bg, normal | _TBD_ | _TBD_ | _TBD_ | _TBD_ | **Pending** |
| **Idle + Battery Saver** | B → A | Locked, idle, Battery Saver ON | _TBD_ | _TBD_ | _TBD_ | _TBD_ | **Pending** |
| **Fallback 3a (Last known)** | B → A | Locked; fresh fix unavailable, saved fix exists | _TBD_ | _TBD_ | _TBD_ (`"Last known"` + orig time) | _TBD_ | **Pending** |
| **Fallback 3b (Unavailable)** | B → A | Locked; no permitted saved fix | _TBD_ | _TBD_ | _TBD_ (`"Location unavailable."`) | _TBD_ | **Pending** |
| **Reject 4a (Unpaired)** | Unpaired → A | Locked | _TBD_ (confirm in history) | _TBD_ | N/A | 0 replies (_obs window_) | **Pending** |
| **Reject 4b (Tampered)** | B → A | Locked | _TBD_ (confirm in history) | _TBD_ | N/A | 0 replies (_obs window_) | **Pending** |
| **Reject 4c (Replay)** | B → A | Locked | _TBD_ (confirm in history) | _TBD_ | N/A | 0 replies (_obs window_) | **Pending** |
| **Reject 4d (Expired)** | B → A | Locked | _TBD_ (confirm in history) | _TBD_ | N/A | 0 replies (_obs window_) | **Pending** |
| **Reject 4e (Revoked)** | B → A | Locked (post-revoke) | _TBD_ (confirm in history) | _TBD_ | N/A | 0 replies (_obs window_) | **Pending** |
| **Out of Service / Delayed** | B → A | Airplane OFF after expiry | _TBD_ (record if arrived) | _TBD_ | N/A | B shows `"No reply yet."`; 0 replies | **Pending** |

## 6. Prerequisite Failure & Continuation Gate

- If **Case 1 (Locked Baseline)** fails on either phone, record which prerequisite blocked it (`RECEIVE_SMS`, background execution / OEM kill, background location / FGS restriction, or `SEND_SMS`), apply `systematic-debugging`, and keep automatic recovery at prototype stage.
