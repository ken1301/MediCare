# RN-V2 device/UAT checklist — one connected session

This checklist is for the local-first đồ án phase. It uses only the synthetic
RN fixture and the debug APK. It does not prove production, cloud, release
signing or real-account behavior.

## Preconditions

Run these from `D:\DoAn1\MediCare` before connecting the phone:

```powershell
.\scripts\Start-MediCareDocker.ps1
.\scripts\Test-RnLocal.ps1
.\scripts\Test-RnLocalFeatures.ps1
.\scripts\Test-RnSource.ps1
```

Then connect and authorize one Android device. Do not use a real patient
account. Keep the local synthetic backend reachable at `127.0.0.1:8080`.

## One-session setup

```powershell
.\scripts\Test-RnDevice.ps1 -Launch
Set-Location D:\DoAn1\MediCare\apps\mobile-rn
$env:Path="D:\DoAn1\tooling\node-v22.22.1-win-x64;$env:Path"
npm start
```

Keep Metro running. In a second terminal, use the capture helper after each
state is visible:

```powershell
Set-Location D:\DoAn1\MediCare
.\scripts\Capture-RnDeviceEvidence.ps1 -Name <state-name>
```

Screenshots and metadata are written to ignored `RN_RUNTIME_EVIDENCE/`. Do not
capture logcat or paste tokens/API bodies into the report.

## Ordered acceptance matrix

| ID / capture name | Action | Expected result | Gate |
| --- | --- | --- | --- |
| `00-splash` | Cold launch | Splash appears during session restore, then onboarding/login | RN-1/RN-2 |
| `01-onboarding` | Advance all slides, then relaunch | Slides keep visual hierarchy; completion reaches Login | RN-2 |
| `02-login-empty` | Submit empty Login form | Inline validation; no token/API body exposed | RN-2 |
| `03-login-user` | Login `patient@rn-local.example.test` | USER enters profile setup or main shell according to fixture state | RN-1/RN-2 |
| `04-home` | Open Home after USER login | Dashboard, family selector, notification and medicine entrypoints render | RN-3 |
| `05-family` | Open Family and select a family | Family summary/member state loads; ownership remains scoped | RN-3 |
| `06-profile-medical` | Open Profile → medical profile | Read/edit/save path works; Growth entrypoint is visible | RN-3/RN-4 |
| `07-notifications` | Open notification center and tap a valid item | Correct scoped destination opens; invalid target is safely consumed | RN-3/RN-5 |
| `08-medication` | Open Medicine and inspect empty/list/form states | Profile guard, list, add/edit and check-in states work | RN-3 |
| `09-health-slices` | Visit vaccination, growth and appointment | Loading/empty/error/retry and bounded form states render | RN-4 |
| `09a-native-date-picker` | Open date/time controls in ProfileSetup, MedicalProfile, medication, vaccination, growth and appointment | Native picker opens; selection updates the field in local calendar order; Cancel leaves it unchanged; manual input remains available; invalid/past/future values are rejected according to each form | RN-4 |
| `10-booking` | Open booking as USER | Doctor list and patient request flow are role-scoped | RN-4 |
| `11-doctor` | Re-login as `doctor@rn-local.example.test` | Doctor queue, approval/rejection and verification entrypoint are visible | RN-2/RN-4/RN-5 |
| `12-admin` | Re-login as `admin@rn-local.example.test` | Admin landing/moderation only; patient shell is inaccessible | RN-2/RN-5 |
| `13-session-expired` | Expire/revoke session, then invoke authenticated request | Vietnamese expiry notice appears and app returns to Login | RN-2 |
| `14-google-cancel` | Start Google Sign-In, cancel provider dialog | Safe cancellation message; no fake success | RN-2 |
| `15-google-success` | Complete Google Sign-In with registered RN package/SHA-1 | Native ID token reaches backend; USER session is established | RN-2 |
| `16-community-chat` | Open Community/group/family chat | History loads; send/reconnect/unmount cleanup behaves | RN-5 |
| `17-ocr-denied` | Deny camera permission | Permission-denied state has recovery path; no crash | RN-5 |
| `18-ocr-cancel` | Open camera/gallery then cancel | Pending request clears; no stale URI/result appears | RN-5 |
| `19-ocr-success` | Scan synthetic medication image and review | Consent, parse, edit, warning and save retry states work | RN-5 |
| `20-ekyc` | USER opens verification and cancels picker; ADMIN reviews a pending application | Picker cancellation is safe; pending verification remains consistent | RN-5 |
| `21-back` | Use hardware Back through overlay/tab/booking/OCR states | Overlay closes before tab/root; app does not exit unexpectedly | RN-2/RN-6 |

For each row, capture the named screenshot and record `PASS`, `FAIL` or `N/A`
with a short reason in the report. `N/A` is allowed only when the synthetic
fixture cannot reach a state; it does not close the corresponding gate.

## Completion rules

- RN-1 requires device-to-local-backend health/auth evidence.
- RN-2 requires auth, onboarding, expiry, role routing and Google evidence.
- RN-3 requires P0 screenshots compared with `RN_V2_BASELINE/`.
- RN-4 requires ownership and health/booking states.
- RN-5 requires permission, picker, realtime and native cleanup evidence.
- RN-6 remains open until every required row has evidence or an explicit owner
  decision records the slice as deferred.

After the session, keep the evidence directory local unless screenshots have
been reviewed for synthetic-only content and explicitly approved for the
report.

## Recorded local result — 2026-09-27

Evidence is stored only in ignored `RN_RUNTIME_EVIDENCE/`. The Google capture
contains a real test identity and is not release material.

| ID | Result | Evidence summary |
| --- | --- | --- |
| `03-login-user` | PASS | Synthetic USER reached the local backend and restored its Keystore session. |
| `04-home` | PASS | Corrected Home hierarchy captured on the physical device. |
| `05-family` | PASS | Family summary/member state captured with synthetic fixture data. |
| `06-profile-medical` | PASS | Profile plus all four Medical Profile tabs captured; Google first-login profile setup also reached Home. |
| `07-notifications` | PASS (visual) | Corrected notification center captured; full role-target matrix remains grouped with RN-2 role UAT. |
| `08-medication` | PASS (visual) | Corrected schedule/empty state/CTA/FAB captured. |
| `09-health-slices` | PASS (visual) | Vaccination, growth and appointment screens captured; mutation matrix remains source/fixture backed. |
| `13-session-expired` | PASS | Revoked session returned to Login with the expiry state. |
| `14-google-cancel` | PASS | Native provider cancellation returned safely. |
| `15-google-success` | PASS | Registered RN package/SHA returned an ID token; backend session/profile setup reached Home. |
| `17-ocr-denied` | PASS | Denial and retry paths returned safely without a crash. |
| `18-ocr-cancel` | PASS | Camera and gallery cancellation cleared pending state without stale URI/false error. |
| `21-back` | PASS (consultation) | Consultation opened from Messages returned to Messages; broader overlay/root cases remain source-tested. |

Rows `11`, `12`, Google provider-offline handling, `16`, `20` and device
performance measurements remain pending. Row `19` is owner-deferred with AI/OCR
runtime disabled; do not treat it as a failed test. Do not repeat completed rows
unless a relevant source change invalidates their evidence.

## Recorded device session — 2026-10-02

The authorized device `ed2066d9` installed and launched the current debug APK;
Metro was reachable on port 8081. Cold-start measurement passed across three
runs: minimum 411 ms, median 424 ms, maximum 507 ms. Docker Engine was
recovered for this session and the local backend on port 8080 was healthy.

| ID | Result | Evidence summary |
| --- | --- | --- |
| `11-doctor` | PASS (role/logout) | Synthetic DOCTOR entered the main user shell, exposed doctor verification, and returned to Login after logout. `scratch/rn-doctor-logged-in.png`, `scratch/rn-after-doctor-logout.png`. |
| `12-admin` | PASS (role/logout) | Synthetic ADMIN entered the separate `Khu vực quản trị` root, exposed moderation only, and returned to Login after logout. `scratch/rn-admin-logged-in-clean.png`, `scratch/rn-after-admin-logout.png`. |
| `14-google-offline` | INCONCLUSIVE | Wi-Fi and mobile data were disabled before tapping Google. Google Play Services opened the native account chooser from its local accounts, so the app did not receive an offline error. The chooser was canceled and both connections were restored; no real account was selected. `scratch/rn-google-offline-result.png`. |
| `16-community-chat` | PARTIAL / fixture blocked | Messages and a seeded consultation opened. The room reported `Phòng tư vấn chỉ khả dụng cho yêu cầu tư vấn trực tuyến` and had no composer, so STOMP reconnect could not be exercised. Opening → Back → reopening → Back completed without crash; the filtered logcat had no `WebSocket`, `Exception` or `FATAL` match. |
| `20-ekyc` | N/A (fixture) | The seeded DOCTOR verification was already `APPROVED`; the document fields and submit action were disabled. Picker cancellation, pending upload and ADMIN approval therefore require a pending verification fixture and remain open. `scratch/rn-ekyc-open.png`. |
| `device-large-list` | N/A (fixture) | The session had only bounded seeded lists and no large synthetic page, so physical scroll/performance evidence was not claimed. Source-level `FlatList`/pagination review remains accepted. |
| `device-cold-start` | PASS | Three runs: minimum 411 ms, median 424 ms, maximum 507 ms. Metadata: `RN_RUNTIME_EVIDENCE/20261002-020702-cold-start.json`. |

The session also exposed a real non-fatal RN warning: duplicate React keys in
`apps/mobile-rn/src/screens/HomeScreen.tsx:156` (`key={member}`) because the
seed contains duplicate member names. This is a follow-up source issue and was
not changed during UAT. Google offline, realtime reconnect, pending eKYC flow
and large-list device evidence remain open; they do not become PASS by this
session.

## Phase-closure capture session — 2026-10-02

While the device remained connected, the capture helper collected the stable
states needed for the next final device pass. Every capture has a matching JSON
metadata file in ignored `RN_RUNTIME_EVIDENCE/`; the helper never records
tokens, API bodies or logcat.

| Scope | Capture names | Purpose |
| --- | --- | --- |
| Auth/provider | `phase2-login-clean`, `phase2-google-provider-chooser`, `phase2-google-cancel-result`, `phase2-google-offline-chooser`, `phase2-final-login-network-restored` | Login baseline, native provider/cancel behavior, offline chooser observation, and clean end state after network restoration. |
| USER shell | `phase2-user-home`, `phase2-notifications`, `phase2-messages-list`, `phase2-chat-room-blocked`, `phase2-chat-after-back` | Home/navigation, notification surface, chat fixture limitation, and unmount/back cleanup. |
| DOCTOR shell | `phase2-doctor-root-clean`, `phase2-doctor-profile`, `phase2-ekyc-approved` | Doctor role routing, verification entrypoint, and explicit approved-fixture limitation. |
| ADMIN shell | `phase2-admin-root`, `phase2-admin-logout-login` | Separate admin root and logout return to Login. |

The device is now logged out, Wi-Fi/mobile data are restored, and no real
Google account was selected. The next connected-device session should not
repeat the role/provider/navigation captures above. It should only run the
remaining closure cases after local preparation: Google offline unavailable
handling, a pending eKYC fixture, an online consultation fixture for STOMP
reconnect, and a large synthetic page. The duplicate-key fix is verified by
the full source gate.

## Local closure preparation — 2026-10-02

The source follow-up after capture is complete and the full RN gate is green:
84/84 Jest tests across 22 suites, Metro, lint, Android lint and debug assemble.
Home
member chips no longer reuse a member name as a React key. Messages mirrors
legacy consultation gating: only `ONLINE_CHAT` with `APPROVED`, `ACTIVE`,
`RESTRICTED` or `COMPLETED` can open a room. The eKYC entrypoint now mirrors
legacy as well: USER submits the certificate and ADMIN approves it; DOCTOR is
already the approved role.

The RN-local Compose override now enables bounded closure fixtures only for the
local QA stack: the patient's newest booking is an ACTIVE online consultation
and Notifications receives 120 synthetic items. These fixtures are not
production defaults and are intended to make the next cable session the final
device closure pass. The final session also repeats Google offline once to
capture the new app-level unavailable message. Use
`family@rn-local.example.test` as the USER applicant
for eKYC so the primary patient fixture remains available for chat/performance
checks.

### Final connected-device order

1. Start Metro and run `scripts/Prepare-RnFinalDevice.ps1 -Serial <adb-serial>
   -WaitSeconds 60`; verify the app opens at Login and capture
   `final-login-clean`.
2. With the device's Wi-Fi/mobile data disabled, tap Google once. Expected
   app result: `Không thể kết nối mạng hoặc máy chủ. Vui lòng thử lại.` and no
   native account chooser. Restore both network toggles before continuing.
3. Log in as `family@rn-local.example.test` using the local synthetic password
   entered by the operator. From Profile open `Xác thực bác sĩ`; fill only
   synthetic values, choose `MediCare-RN-eKYC-fixture.png`, submit, and capture
   the pending state. Do not use a real account or document.
4. Log out, log in as `admin@rn-local.example.test`, open moderation/eKYC and
   approve the pending applicant. Capture the pending list and approval result.
5. Log out, log in as `patient@rn-local.example.test`, open Messages and tap
   the newest `ACTIVE` online consultation. Confirm `Đã kết nối`, then remove
   and restore the adb reverse 8080 tunnel once; confirm reconnect and that the
   composer remains usable. Capture the connected/reconnected room and one
   post-back screen.
6. Open Notifications, scroll through the 120-item synthetic page, capture
   the large-list state, then run the cold-start helper and capture final
   metadata. The role/provider/navigation matrix already captured in phase 2
   must not be repeated.

### Final run progress — 2026-10-04

- Google offline passed on the device: the app displayed `Không thể kết nối
  mạng hoặc máy chủ. Vui lòng thử lại.` without opening the native account
  chooser. Evidence: `20261002-071046-final-login-clean.png` and
  `20261002-071132-final-google-offline-unavailable.png` in ignored
  `RN_RUNTIME_EVIDENCE/`.
- USER eKYC picker selected the synthetic
  `MediCare-RN-eKYC-fixture.png`. The first submit exposed an Android RedBox:
  `Invalid accessibility role value: status` while displaying upload progress.
  `DoctorVerificationScreen.tsx` now uses a polite live region for progress;
  the accessibility audit validates literal roles against the installed RN
  Android enum. The full source gate passed again: 84/84 Jest, Metro,
  TypeScript, ESLint, Android lint and debug build.
- On the reconnected device, the synthetic form submitted successfully and
  displayed `Hồ sơ đang chờ duyệt`; read-only Postgres query confirmed
  `PENDING` for `family@rn-local.example.test`. Evidence:
  `20261004-034445-final-ekyc-user-form.png` and
  `20261004-034524-final-ekyc-user-pending.png` with matching JSON metadata.
- ADMIN approved the pending synthetic application, the app showed the
  verified result, then ADMIN revoked that same synthetic account. Read-only
  database checks observed `APPROVED/DOCTOR` then `REJECTED/USER`; other
  accounts were not changed. Captures: `20261004-041332-final-ekyc-admin-approved-success.png`,
  `20261004-041459-final-ekyc-admin-revoked-synthetic.png`.
- ADMIN moderation-only role isolation and logout passed; DOCTOR entered the
  ordinary user shell without the ADMIN surface and logout passed. Captures:
  `20261004-041530-final-admin-role-isolation.png`,
  `20261004-041555-final-admin-logout-login.png`,
  `20261004-041721-final-doctor-role-home.png`.
- Patient online consultation reached `Đã kết nối`. Stopping only the local
  backend caused `Chưa kết nối`/`Mất kết nối`; starting it again restored
  `Đã kết nối`. Hardware Back returned to Messages. Captures:
  `20261004-050026-final-patient-chat-connected.png`,
  `20261004-050632-final-patient-chat-reconnected.png`,
  `20261004-050634-final-patient-chat-after-back.png`.
- Family Chat also reached `Đã kết nối`; Back then reopening connected again.
  Capture: `20261004-112933-final-family-chat-connected.png`.
- The local backend image was rebuilt from current source without resetting
  DB/Redis. Read-only SQL confirmed 120 `RN_CLOSURE_LARGE_LIST` rows for the
  patient fixture. On device, the list paged from notification 120 through
  notification 1; captures:
  `20261004-051458-final-notifications-page1.png`,
  `20261004-051544-final-notifications-large-list-middle.png`,
  `20261004-051603-final-notifications-page6-bottom.png`.
- The cold-start helper now checks live Metro, prepares `adb reverse`, polls
  until accessible RN content renders, and fails on a RedBox. Valid run
  `20261004-113340-cold-start.json`: Activity min/median/max 428/435/440 ms;
  RN-ready min/median/max 4,147/4,200/5,426 ms. The older
  `20261004-051606-cold-start.json` is invalid and excluded: Metro had exited
  and the APK showed `Unable to load script` afterward.
- The full RN gate passed at 89/89 tests across 25 suites, plus Prettier,
  TypeScript, ESLint, accessibility, route inventory, Metro, Android lint and
  debug assemble. Patient/doctor/admin local feature smoke passed.
- Remaining: device execution of the GroupChat notification route lacks a
  seeded `GROUP_CHAT` notification; small/landscape and large-text visual
  review still needs recording. The phone is at Login after cold-start
  measurement. No password was entered by Codex.
