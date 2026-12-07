# Two-Phone SMS Test Quickstart: Android SOS MVP

**Feature**: `001-android-sos-mvp` | **Spec**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md)  
**Physical Verification Status**: **PENDING** *(All physical phone test results must remain `PENDING` until executed on two real Android devices and recorded below.)*

---

## 1. Local Build & Automated Test Commands

> **Verified build details:** Module `:app`, `applicationId` = `com.offlinesmstracking.sos`, `versionName` = `0.1.0-mvp`, verified debug APK = `app\build\outputs\apk\debug\app-debug.apk` (8,780,725 bytes, SHA-256 `2E43F5ABE3F20DFF5AE16E5A99F4489565B46255C9F50D2A711ABF314AFEE9AB`). Replace `<PHONE_A_SERIAL>` and `<PHONE_B_SERIAL>` with the actual serials reported by `adb devices -l`.
>
> **Current physical test blocker:** `adb devices -l` reported 0 connected Android phones during automated verification, and physical two-phone manual SMS Send confirmation must be run by a human tester. All physical runs below remain `PENDING`.

### Option A — Command Line (Gradle Wrapper + ADB on Windows PowerShell)

1. **Run all local JVM unit tests** (contact validation, message formatting, location fallback, original timestamp preservation, cancellation with zero composer launches):
   ```powershell
   .\gradlew.bat :app:testDebugUnitTest
   ```
   Expected result: `BUILD SUCCESSFUL` with 0 failed tests.

2. **Build the debug APK** (one identical APK will be installed on both phones so roles can be swapped):
   ```powershell
   .\gradlew.bat :app:assembleDebug
   ```
   Expected output artifact: `app\build\outputs\apk\debug\app-debug.apk`.

3. **Discover connected physical phones**:
   ```powershell
   adb devices -l
   ```
   Note the two device serials as `<PHONE_A_SERIAL>` and `<PHONE_B_SERIAL>`.

4. **Install the exact same debug build on both phones**:
   ```powershell
   adb -s <PHONE_A_SERIAL> install -r app\build\outputs\apk\debug\app-debug.apk
   adb -s <PHONE_B_SERIAL> install -r app\build\outputs\apk\debug\app-debug.apk
   ```

5. **Reset app state cleanly when needed (for Test 3b — clean no-fix / permission-denied test)**:
   ```powershell
   adb -s <PHONE_A_SERIAL> shell pm clear com.offlinesmstracking.sos
   ```

### Option B — Android Studio Run Steps

1. Open `c:\Hobby\Offline_SMS_Tracking` in Android Studio and let Gradle sync finish.
2. Run unit tests: right-click `app/src/test` → **Run 'Tests in ...'** and confirm all tests pass.
3. Build and install on Phone A: select **Phone A** in the device dropdown → click **Run (`app`)**.
4. Install the exact same build on Phone B: select **Phone B** in the device dropdown → click **Run (`app`)** (do not modify code between installs).

---

## 2. Two-Phone Environment Preconditions

Complete and check every precondition before starting Test 1:

- [ ] Two physical Android phones (**Phone A** and **Phone B**) have active SIM cards with cellular SMS service.
- [ ] The identical debug build of **Offline SMS Tracking** is installed on **both** Phone A and Phone B.
- [ ] **Wi-Fi is turned OFF** on both phones.
- [ ] **Mobile data is turned OFF** on both phones.
- [ ] **Airplane mode is OFF** on both phones (except during Test 4).
- [ ] **RCS is inactive** for the test conversation between Phone A and Phone B (confirm the messaging app shows standard **SMS / Text message** transport, not RCS chat).
- [ ] **Ordinary SMS verified both ways**: Send one normal SMS from Phone A → Phone B and one from Phone B → A using the phones' regular messaging apps and confirm both arrive.
- [ ] The receiving phone reads all messages in its **regular default messaging app** (no companion app).

---

## 3. Build & Device Evidence Header *(Fill Before Recording Runs)*

> **Privacy / Redaction Rule:** Redact all real phone numbers (e.g., use `[REDACTED-PHONE-A]`, `[REDACTED-PHONE-B]`) and redact precise GPS coordinates (e.g., `14.59xxx, 120.98xxx`) before sharing test logs or screenshots.

| Field | Value |
|---|---|
| **App Build / Git Commit** | `0.1.0-mvp` (`:app:assembleDebug` verified 2026-12-04) |
| **APK SHA-256 (optional)** | `2E43F5ABE3F20DFF5AE16E5A99F4489565B46255C9F50D2A711ABF314AFEE9AB` |
| **Test Date** | `<YYYY-MM-DD>` |
| **Tester** | `<TESTER_NAME>` |

| Role | Phone Model | Android Version | Carrier | Default SMS App | RCS Status |
|---|---|---|---|---|---|
| **Phone A** | `<MODEL_A>` | `<ANDROID_A>` | `<CARRIER_A>` | `<SMS_APP_A>` | _Confirm Inactive_ |
| **Phone B** | `<MODEL_B>` | `<ANDROID_B>` | `<CARRIER_B>` | `<SMS_APP_B>` | _Confirm Inactive_ |

---

## 4. Two-Phone Acceptance Tests *(All PENDING)*

### Test 1 — Baseline and Repeatability (6 Runs Total)

**How to run:**
1. On **Phone A**, save Phone B's number as the primary SOS contact. (Optionally send one clearly labeled **Test Message** first to confirm SMS composer handoff.)
2. Go **outdoors** with a clear sky view so GPS can acquire a fresh fix.
3. On Phone A, trigger SOS (hold gesture), allow location permission when prompted, let the countdown finish, and tap **Send** in the default SMS composer.
4. Start a stopwatch when tapping **Send** and stop it when the SMS arrives on Phone B. Confirm the SOS app displays `"Message prepared"` (delivery status unknown).
5. Repeat for **3 total runs** (Phone A → Phone B).
6. **Swap roles**: set Phone A's number as Phone B's primary SOS contact and repeat **3 runs** (Phone B → Phone A).

**Pass condition:** For every run, the recipient receives **exactly 1** ordinary SMS containing the SOS label, a clear request for help, readable coordinates, and the location fix timestamp (plus accuracy if available).

| Run | Sender → Receiver | Fix Type Shown | Elapsed Time (Send → Receipt) | Exact Count Received | Pass / Fail | Notes (Redacted) |
|---|---|---|---|---|---|---|
| 1 | A → B | _TBD_ | `_TBD_ s` | _TBD_ | `PENDING` | |
| 2 | A → B | _TBD_ | `_TBD_ s` | _TBD_ | `PENDING` | |
| 3 | A → B | _TBD_ | `_TBD_ s` | _TBD_ | `PENDING` | |
| 4 | B → A | _TBD_ | `_TBD_ s` | _TBD_ | `PENDING` | |
| 5 | B → A | _TBD_ | `_TBD_ s` | _TBD_ | `PENDING` | |
| 6 | B → A | _TBD_ | `_TBD_ s` | _TBD_ | `PENDING` | |

---

### Test 2 — Cancellation

**How to run:**
1. **2a (Cancel during countdown):** On Phone A, start SOS and tap **Cancel** before the countdown reaches zero.
2. **2b (Exit composer before Send):** In a separate attempt, start SOS, let the countdown finish so the default SMS composer opens, then close or press Back out of the messaging app **without** tapping Send.

**Pass condition:** Phone B receives **0 messages** from both attempts.

| Subcase | Action | Messages Received on Recipient | Pass / Fail | Notes |
|---|---|---|---|---|
| **2a** | Cancelled during countdown | _TBD_ (expect `0`) | `PENDING` | |
| **2b** | Closed SMS composer without tapping Send | _TBD_ (expect `0`) | `PENDING` | |

---

### Test 3 — Location Fallback

**How to run:**
1. **3a (`"Last known"` with original timestamp):** After capturing a fresh fix in Test 1, turn **OFF** Location services in Phone A's Android Settings. Wait at least 2 minutes so the original fix timestamp is clearly distinct, then run SOS and tap **Send** in the SMS composer.
2. **3b (`"Location unavailable."`):** Clear app data on Phone A (via Android Settings → App Info → Clear storage, or `adb -s <PHONE_A_SERIAL> shell pm clear <APPLICATION_ID>`). Re-enter Phone B's number, start SOS, **deny** the location permission prompt, let the countdown finish, and tap **Send**.

**Pass condition:**
- **3a**: Phone B receives an SMS showing `"Last known"` and the **original** fix timestamp from the earlier fix.
- **3b**: Phone B receives an SMS showing `"Location unavailable."`.
- Both drafts open in the SMS composer and can be sent.

| Subcase | Expected Location Label | Original Timestamp Preserved? | Sendable Draft? | Pass / Fail | Notes (Redacted) |
|---|---|---|---|---|---|
| **3a** | `"Last known"` | _TBD_ | _TBD_ | `PENDING` | |
| **3b** | `"Location unavailable."` | N/A | _TBD_ | `PENDING` | |

---

### Test 4 — No SMS Service (Airplane Mode)

**How to run:**
1. On Phone A, enable **Airplane mode** and confirm **Wi-Fi stays OFF**.
2. Trigger SOS, let the countdown finish, and attempt to tap **Send** in the default messaging app.
3. Return to the SOS app and inspect its status message.
4. Turn Airplane mode **OFF** (keeping Wi-Fi and mobile data OFF) to restore cellular service, then check both Phone A's messaging app and Phone B.

**Pass condition:** The SOS app reports `"Message prepared"` only (delivery status unknown; never claims `"Sent"` or `"Delivered"`). Record what the default messaging app actually did.

| Check | Observed Result | Pass / Fail |
|---|---|---|
| SOS app status after handoff | _TBD_ (expect `"Message prepared"`) | `PENDING` |
| Messaging app behavior in airplane mode | `[ ] Failed immediately` / `[ ] Queued` / `[ ] Sent after service returned` | `PENDING` |
| Behavior on Phone B after cellular restored | _TBD_ | `PENDING` |

---

### Test 5 — Accessibility (TalkBack + Large Text)

**How to run:**
1. On Phone A, enable **TalkBack** and increase system **Font size / Display size** to large text.
2. Navigate and complete primary SOS contact setup.
3. Start SOS using the **accessible confirmation alternative** (Tap & Confirm, without using the hold gesture).
4. Cancel during the countdown.

**Pass condition:** Every interactive control has a meaningful spoken TalkBack label, controls remain readable and usable without clipping or overlap under large text, the accessible flow completes and cancels cleanly, and Phone B receives **0 messages**.

| Check | Observed Result | Pass / Fail |
|---|---|---|
| Setup usable with TalkBack + large text | _TBD_ | `PENDING` |
| Accessible alternative to holding works | _TBD_ | `PENDING` |
| Meaningful labels & no clipped/unusable controls | _TBD_ | `PENDING` |
| Cancelled cleanly; recipient received 0 messages | _TBD_ | `PENDING` |

---

## 5. Cross-Device Debugging Protocol

If SMS handoff or location behavior differs between Phone A and Phone B (for example, OEM messaging app ignoring `sms_body` or GPS timing out indoors):
1. Follow `systematic-debugging`: record the exact phone model, Android version, default SMS app, and observed symptom before changing code.
2. Inspect the exact boundary (`Intent.ACTION_SENDTO` URI/extras or `LocationManagerCompat` provider/callback).
3. Add a reproducing unit test where applicable, apply one minimal fix, and re-verify on the affected physical phone (`verification-before-completion`).
