# MediCare RN V2 parity baseline

Status: `RN source implementation complete; full local gate passed`
Date: `2026-10-26`
Reference client: `apps/android-legacy`

## Current phase status — 2026-10-26

The RN client and its feature source are implemented; this document's older
RN-0/RN-1 progress notes below are historical snapshots. The current source
gate passed: 35 Jest suites / 146 tests, TypeScript, ESLint, Prettier,
accessibility audit, Metro, Android lint, and debug APK build.
Physical-device role/reconnect,
eKYC, picker, accessibility, and performance acceptance remains open until a
separate final device session. AI/OCR remain disabled/deferred. The deployment
target is real users and health data, but the release decision remains
**NO-GO**; see `PRODUCTION_READINESS_STATUS.md`.

## Scope lock

- RN V2 uses React Native CLI + TypeScript.
- This phase is local-first: Metro connects to the existing Docker backend/AI
  services. No Render, Neon, Upstash or Azure deployment is part of RN-0.
- `apps/android-legacy` remains the visual and behavior reference. It is not
  removed, renamed or modified as part of RN-0.
- No React Native source exists yet. The first source directory may be created
  only after this baseline passes its gate.
- API contracts remain unchanged. RN consumes the existing `/api/v1` contracts
  and prefers the existing paged `/v2` variants.

## Runtime and session behavior to preserve

| State | Current Android behavior | RN parity requirement |
|---|---|---|
| First launch | Start at `Onboarding` | Same start condition and completion persistence |
| Onboarding complete, no token | Start at `Login` | Same |
| Token + incomplete patient profile | Start at `ProfileSetup` | Same; admin/doctor bypass this gate |
| Token + authenticated user | Route by role | Admin → admin shell; patient/doctor → main shell |
| Refresh/session expired | Clear back stack, show login and Vietnamese expiry message | Same back-stack reset and user feedback |
| Logout | Clear session and Google session, return to login | Same; no token remains in storage/logs |
| Invalid health profile id | Show missing-profile message and pop route | Same guard before health-domain screens |
| Android back on non-home tab | Return to Home tab first | Same before popping the root shell |

## Route and screen matrix

The route inventory is taken from `Navigation.kt` and `NavigationKeys.kt`.

| Priority | Route/key | Screen/feature | Role/scope | Main contract family |
|---|---|---|---|---|
| P0 | `Onboarding` | Onboarding | All | Local session state |
| P0 | `Login` | Login + Google Sign-In | All | `/auth/login`, `/auth/google` |
| P0 | `Register` | Registration | Public | `/auth/register` |
| P0 | `ForgotPassword` | Password recovery | Public | `/auth/forgot-password`, `/auth/reset-password` |
| P0 | `ProfileSetup` | Initial health profile setup | Patient | `/health-profiles`, family/profile contracts |
| P0 | `MainDashboard` | Main shell and five tabs | Patient/doctor | Dashboard, family, community, chat, profile |
| P0 | `NotificationsCenter` | Notification list/read/deep link | Authenticated | `/notifications` |
| P0 | `UserMedical` | Medical profile detail | Patient/family member | `/health-profiles/{id}` |
| P0 | `AddMedicine` | Add/edit medicine | Patient/family | Cabinet/medication contracts |
| P0 | `MedicineSchedule` | Medicine schedule/logs | Patient/family | Medication and medication-log contracts |
| P0 | `AddMedicineSchedule` | Add schedule | Patient/family | Medication contracts |
| P1 | `MedicalAppointment` | Appointment list | Patient/family | `/health-profiles/{id}/appointments/v2` |
| P1 | `AddAppointment` | Create appointment | Patient/family | `/appointments` |
| P1 | `VaccinationTracker` | Vaccination history | Patient/family | Vaccination `/v2` contracts |
| P1 | `AddVaccinationSchedule` | Add/edit vaccination dose | Patient/family | Vaccination contracts |
| P1 | `PatientBookingCenter` | Patient booking center | Patient | Booking `/patient/v2` |
| P1 | `DoctorProfile` | Doctor profile and booking entry | Patient | Booking doctor `/v2` |
| P1 | `ConsultationRoom` | Consultation room | Patient/doctor | Consultation messages `/v2`, STOMP/WebSocket |
| P1 | `DoctorWorkspace` | Doctor booking workspace | Doctor | Booking doctor/inbox `/v2` |
| P1 | `ChatRoom` | Community group chat | Authenticated | Community chat + realtime |
| P1 | `FamilyChatRoom` | Family chat | Family member | Family chat + realtime |
| P2 | `Community` tab | Community directory/wiki | Authenticated | Community `/v2` directory contracts |
| P2 | `GroupPostDetail` | Group posts/comments | Authenticated | Community post/comment contracts |
| P2 | `CreateGroupPost` | Create group post | Authorized member | Community post contracts |
| P2 | `CreateGroupRequest` | Create group request | Authorized user | Community request contracts |
| P2 | `GroupGovernance` | Group governance/audit | Group owner/admin | Governance audit `/v2` |
| P2 | `AdminGroupRequests` | Admin group-request moderation | Admin | Admin community contracts |
| P2 | `OcrScanner` | Camera/OCR medicine input | Patient/family | Camera/ML Kit + `/ocr/parse` |
| P2 | `DoctorVerification` | Doctor eKYC/verification | Doctor | `/doctor-verifications` |
| P2 | `AdminMain` | Admin shell | Admin | Admin dashboard/users/audit |
| P2 | Admin child tabs | Dashboard, users, eKYC, moderation | Admin | Admin and moderation contracts |
| P2 | `Policy` | Policy/privacy content | All | Local/static content |

## Main shell baseline

The authenticated patient/doctor shell has exactly five bottom-navigation
targets, in this order:

1. Home — dashboard, medicine, appointment, vaccination and notifications.
2. Family — family picker/management, medicine and medical records.
3. Community — community/wiki, groups, posts and doctor profile entry.
4. Chat — family/group chat and consultation entry.
5. Profile — account, medical record, family setup, doctor actions, policy and
   logout.

Tab reselection refreshes the active tab. The bottom bar uses safe-area padding,
white surface, blue selected state, gray unselected state and vector icons.

## Design contract

Source of truth: `Color.kt`, `Type.kt`, `Dimens.kt` and `Theme.kt`.

### Semantic colors

| Token | Value |
|---|---|
| Primary | `#00629D` |
| Primary container | `#42A5F5` |
| Primary fixed | `#CFE5FF` |
| Secondary | `#526069` |
| Tertiary | `#005FAF` |
| Error | `#BA1A1A` |
| Page/background | `#F7FAFE` |
| Surface/card | `#FFFFFF` |
| Surface low | `#F1F4F8` |
| Surface highest/text-field | `#E0E3E7` |
| Primary text | `#181C1F` |
| Secondary text | `#404751` |
| Outline | `#707882` |
| Outline variant | `#BFC7D3` |

RN must expose semantic tokens rather than raw hex values inside screens.

### Typography

- Headings: Manrope, ExtraBold/Bold — 32/38, 28/34, 24/30, 20/24, 18/22,
  16/20.
- Body: Inter — 16/24, 14/21, 12/18.
- Labels: Inter — 16/20, 14/18, 12/16.
- Navigation label: Inter SemiBold 9/12.
- Overline: Inter SemiBold 11/13 with 1.2sp letter spacing.
- RN font loading must be deterministic; do not substitute platform fonts
  silently in parity screenshots.

### Spacing, radius and elevation

- Spacing: `0, 4, 8, 12, 16, 20, 24, 32, 40, 48, 56, 64, 80dp`.
- Radius: `4, 8, 12, 16, 24, full`.
- Elevation: `1, 3, 6dp`.
- Preserve the existing 4/8dp rhythm and do not introduce arbitrary per-screen
  values.

### Assets and icons

- Brand assets: `medicare_logo_full.png` and `medicare_logo_house.png`.
- Font assets: `inter_regular.ttf` and `manrope_regular.ttf`.
- Structural icons currently come from the Material Icons mapping in
  `core/presentation/components/MediCareIcon.kt`; RN must keep one consistent
  vector icon family and the same semantic names.
- Required icon categories include navigation, account, family, community,
  chat, notification, medication, calendar, vaccine, camera, QR, search,
  visibility, settings and verification.
- Do not substitute emoji or arbitrary platform glyphs for these icons.

## Representative P0 structural measurements from Compose source

These are implementation anchors for the first RN components. They are not a
replacement for device screenshots; rendered measurements must still be
verified after an emulator or physical device is available.

| Screen | Source-level anchors |
|---|---|
| Onboarding | Content column horizontal inset `32dp`, top inset `120dp`; logo container radius `24dp` with `14dp` inner padding; primary pill height `52dp`, full radius; page indicator `8dp` high with active width `24dp`; major vertical gaps `16/32/48dp`. |
| Login | Scaffold content horizontal inset `24dp`; content top `40dp`, bottom `32dp`; auth card radius `24dp`, inner padding `24dp`; text fields height `56dp`, radius `16dp`; primary/outline pill buttons height `52dp`. |
| Main shell | Page background `#F7FAFE`; bottom navigation white surface with top corners `24dp`; navigation-bar safe-area padding; five equal tab items; selected primary-blue indicator and icon/text. |
| Home | Scroll content uses horizontal `20dp` inset and vertical `10dp` baseline around the scaffold padding; sections use `12/16/24dp` rhythm; loading uses centered primary spinner; error state includes title, message and retry button. |
| Family | Flow contains picker/management/medicine modes; selected mode uses a `3dp` indicator and `10/14dp` local vertical spacing; nested medical actions must preserve the current family/profile context. |
| Profile | Settings are grouped in cards with radius `24dp`; rows use `20dp` horizontal and `16–18dp` vertical padding; icon containers use `12dp` radius; logout row uses a red-tinted surface. |
| Notifications | Center is a separate route with back navigation, read/read-all actions and notification-type deep links; preserve loading, empty, error and consumed/unhandled feedback states. |
| Medicine | Header/list screen uses `16dp` list inset; medicine cards radius `16dp`, inner padding `20dp`; empty card has explicit add action; FAB is inset `20dp` from end/bottom; list reserves `90dp` bottom space above the FAB. |

## Parity rules

- Preserve screen hierarchy, copy, color roles, typography, spacing, radius,
  icon family, loading/error/empty states and back behavior.
- Use safe-area insets for status bar, bottom navigation and gesture area.
- Keep touch targets at least 48dp on Android; expand small icon hit areas.
- Use vector icons with accessible labels; no emoji as structural icons.
- Preserve pressed/disabled/loading feedback without layout shifts.
- Preserve light/dark semantic roles and verify contrast independently.
- Preserve reduced-motion and large-system-text behavior without clipped content.
- Use paged `/v2` list contracts and retain ownership/role guards.
- Visual differences are acceptable only when caused by platform rendering and
  documented in the parity review.

## RN-0 evidence and gate result

Completed by source inspection on 2026-09-20:

- Route/key inventory and screen-to-feature grouping.
- Role/start-state/session-expiry behavior inventory.
- Five-tab main-shell inventory.
- Color, typography, spacing, radius and elevation contract.
- Initial P0/P1/P2 priority and API-family mapping.
- No `apps/mobile-rn` directory exists and no application source was changed.

The RN-0 device gate passed on 2026-09-23 using the isolated synthetic
fixture and physical device `ed2066d9` (`23013PC75G`, Android 13 / API 33).
The local archive under `RN_V2_BASELINE/` contains valid rendered captures for
the P0 flow and the reachable authenticated patient/community flows. It does
not contain real patient data or credentials.

Core P0 capture set:

- `01-onboarding-after-reboot.png`, `02-login.png`
- `05-login-after-correct-tap.png` (authenticated Home)
- `06-family.png`, `07-profile.png`, `08-notifications.png`, `09-medicine.png`
- `17-appointments-selected-member.png`, `18-vaccination.png`

Additional reachable reference states/forms are captured in `10`, `12`–`16`
and `19`–`23`: add medicine schedule, community, messages, community groups,
consultation room, profile details, add vaccination, medicine cabinet, add
medicine, group detail and create-post form. `RN_V2_BASELINE/README.md`
contains the inventory and the capture limitations.

Visual/device measurements recorded from the same run:

- Portrait rotation `0`; physical display `1440x3200`, density `560`.
- Debug override rendered at `1080x2400`, density `420`.
- Compose content bounds are `1080x2310`; main-shell bottom navigation is
  `[0,2190][1080,2310]`; top app content begins at `90px`.
- Home content uses the observed `53px` horizontal inset; representative cards
  and navigation bounds were taken from the same UIAutomator hierarchy.

RN-0 gate result: PASS. The RN batch changed no Android/backend source; the
pre-existing OAuth/application changes remain separated. No secret, token,
real account or patient record was placed in the archive. RN-1 may now create
`apps/mobile-rn/` after the explicit toolchain preflight below.

Environment evidence on 2026-09-20: no `adb` executable was available on the
current PATH or checked Android SDK/Android Studio directories, no emulator
binary was found, and no screenshot artifact exists in the repository. This is
an environment gate only; it does not authorize creating RN UI from memory or
claiming visual parity without a rendered reference.

The Android project also has no `@Preview`, Paparazzi, Roborazzi or screenshot
fixture that can replace a device capture. It does have `MainScreenTest.kt` and
the existing unit/UI test suite; those validate behavior/contracts but do not
provide the visual baseline required by RN-0.

After the operator reported that a device was connected, the host was checked
again on 2026-09-20. `adb` was still unavailable on `PATH`, no `adb.exe` was
found in the checked Android SDK, program/tooling or workspace roots, and the
native-app automation surface exposed no Android Studio window. Therefore the
current blocker is missing host tooling visibility, not a conclusion that the
physical device itself is disconnected.

The Android SDK was then found under a protected path and ADB was started with
the device serial `ed2066d9` (`23013PC75G`, `mondrian_global`). The first debug
APK install was rejected by Android with `INSTALL_FAILED_USER_RESTRICTED`, then
the device-side approval was granted and the existing debug APK installed
successfully. The first launch exposed an Android Keystore allocation failure
inside `SecureSessionManager`; no plaintext token fallback was introduced.
After a device reboot, the app launched successfully with no crash log. The
valid device captures are stored locally under `RN_V2_BASELINE/`; an invalid
pre-dialog home-screen capture was removed.

The RN-local Docker backend is healthy and uses only the synthetic fixture. The
APK's `local.properties` points the physical device at `HOST_IP=127.0.0.1`;
`adb reverse tcp:8080 tcp:8080` was active for the capture run. No real account
or patient data was entered.

Device matrix evidence: Xiaomi `23013PC75G` / `mondrian_global`, Android
version `13` (SDK API level must be queried separately), portrait rotation `0`, physical display `1440x3200` at density
`560`, with the debug override rendered at `1080x2400` and density `420`.
The Compose content bounds observed by UIAutomator are `1080x2310`, leaving
the system status/navigation areas outside the app content.

## Next action

RN-1 scaffold/build is in progress: `apps/mobile-rn` is pinned to RN `0.87.1`,
Node `22.22.1` portable and CLI `20.2.0`; lint, TypeScript, Jest (3/3), Android
debug build and physical-device Metro smoke pass. Evidence is
`RN_V2_BASELINE/24-rn-scaffold-smoke.png`; the logcat run had no fatal
exception or bundle-load error. The token layer, typed local health/auth
client and Keystore-backed session store are implemented; TypeScript/lint/
Prettier/Jest (5/5) and native debug build pass; host health is `UP`. The
remaining RN-1 gate is device-to-backend verification and a clean synthetic
auth smoke. The current persistent fixture returns HTTP 401 because its
existing users were seeded with an earlier generated password; no volume reset
was performed. Keep this archive and
`apps/android-legacy` immutable as the parity reference. Do not start cloud
deployment; RN remains local Metro + Docker for the report phase.

RN-2 has begun in source only: onboarding content/skip persistence, Login,
Register, two-step Forgot Password, Keystore session persistence and
single-flight refresh coordination and patient profile setup are implemented.
ADMIN is routed to a separate landing state, USER/DOCTOR retain the main
shell, and the Profile tab has a real profile summary plus logout path. Metro
production bundling and the RN unit suite pass. The RN-2 gate is not claimed;
Google flow, complete role guards, session-expiry UI and physical-device auth
evidence remain pending.

RN-3 source work has begun after the auth foundation: Family summary/detail,
notification list/read actions, medication list/today/check-in and Medical
Profile load/edit/save screens are wired to the backend contracts. A bounded
medication add/edit form now covers the create/update contract. The P0 gate is
still open for family actions/notification deep-link runtime evidence,
screenshot parity and physical-device verification. The authenticated request
layer now retries one 401 through the single-flight refresh coordinator and
returns to Login when refresh is rejected. Home's greeting, family members,
metrics and task list now come from authenticated dashboard/family contracts.
RN-4 source work now includes paginated vaccination history, create-plan and
administer-dose flows plus a bounded growth-record slice. Growth has typed
records/chart contracts, an add-record form, loading/error/empty states, and a
Profile-to-Growth entrypoint with notification deep-link routing. Appointment,
list/create/cancel/complete is now also wired from the Home quick card with
loading/error/empty states. Growth renders a bounded six-point trend view from
the chart contract. Doctor/booking list/create and role-scoped actions are now
wired from Profile. Consultation now has HTTP history/thread provisioning and a
native WebSocket/STOMP room with bounded reconnect and cleanup. Fixture-backed
ownership evidence and device runtime evidence remain open. The Community tab
no longer renders a placeholder: it now has joined/discover group lists, join,
group post loading, create-post, like and paged post-comment actions through
the existing v2/scoped contracts. Messages now has a joined-group chat slice
with paged history, REST fallback send, native STOMP subscription, bounded
reconnect and cleanup. Group chat runtime, moderation and device runtime
evidence remain open. Family detail now exposes a Family Chat room with paged
history, native STOMP send/receive, bounded reconnect and cleanup. Family chat
runtime evidence remains open. Community post/comment and group-message report
actions now call the existing moderation contracts with native reason selection;
admin moderation, fixture/UAT and device runtime evidence remain open.
OCR now has an RN source slice reachable from Medication: camera/gallery images
are passed through an Android-native FileProvider + ML Kit bridge into editable
raw text, then consented text is sent to `/ocr/parse` with idempotency
protection. Results are editable before save and each medication save exposes
retry state. Physical-device camera/gallery, permission-denied, lifecycle,
fixture/UAT and end-to-end runtime evidence remain open.
The RN ADMIN shell now exposes a pending moderation report list with dismiss and
type-aware removal actions for posts, group comments and group messages. The
source gate is green: Jest 18/18, lintDebug with 0 errors, and assembleDebug
pass; remaining lint warnings are existing AGP/RN/dependency deprecations.
Admin fixture/UAT and device runtime evidence remain open.
Notification routing now has a typed role-aware resolver covering the legacy
booking, consultation, family, medication, group-chat and group-post decisions;
scoped group IDs are forwarded to the matching RN tab and invalid IDs are
consumed safely. The RN routing tests are included; the source suite is now
24/24 after the navigation guard batch. Device
runtime and optional eKYC upload evidence remain open.
Root navigation guard tests now cover anonymous onboarding/login, incomplete
patient profile setup, ADMIN isolation and USER/DOCTOR main-shell access. The
current RN source suite is 24/24; physical-device evidence remains open.
