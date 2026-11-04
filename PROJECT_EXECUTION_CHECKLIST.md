# MediCare Project Execution Checklist

## Current phase checkpoint — 2026-10-28

- RN-only V1 and the production target remain as recorded below. PR #3 and
  documentation PRs #4 and #5 are merged; documentation PR #6's content was
  fast-forwarded to `main` at `778a395958f8446c3a6f2f77228ee48536fcd611`
  by owner direction.
  Post-merge evidence is recorded below and in `PRODUCTION_READINESS_STATUS.md`.
  Production remains **NO-GO** pending the gates in
  `PRODUCTION_READINESS_STATUS.md`.
- PR #2 (OCR phase closeout), PR #3, and documentation PRs #4 and #5 are
  merged to `main`.
- Backend focused regression on this checkout: **51 tests passed, 0 failed**
  across WebSocket delivery, consultation authorization, doctor verification,
  expiry policy, and migration contract tests.
- Full backend Maven suite passed: **1,033 tests, 0 failures, 0 errors,
  3 skipped**. The final run used H2/local fixtures; it does not exercise the
  PostgreSQL migration SQL.
- Current V42–V44 were rehearsed on disposable PostgreSQL 16.15 on 2026-10-26.
  The clean V41-to-V44 replay passed after expected V42 null-profile and V43
  open-booking guard failures were resolved in synthetic fixtures. V44 unique
  indexes and append-only audit behavior passed synthetic SQL checks. See
  `PRODUCTION_READINESS_STATUS.md` for the remaining production-like
  reconciliation and recovery gate.
- A separate synthetic V44 backup/restore replay passed on PostgreSQL 16.15:
  2 users, 1 profile, 1 thread, and 1 booking restored with matching counts;
  all 42 Flyway history/checksum entries matched, and the migration runner
  validated 44 files with no migration pending. This is local archive/restore
  evidence; actual target history, off-host backup and forward-fix remain open.
- Latest RN gate passed: Prettier, TypeScript, ESLint, accessibility audit
  (134 Pressable / 28 TextInput), 23-route inventory, Jest **35 suites / 146
  tests**, Metro Android bundle, Android `lintDebug`, and `assembleDebug`.
  This is source/build evidence, not device UAT.
- AI service tests passed **55/55** and release-contract Python tests passed
  **16/16** with Python's built-in `unittest` runner.
- Hosted CI [run 40321590561](https://github.com/ken1301/MediCare/actions/runs/40321590561)
  passed all eight jobs on the current source commit, including Android
  `lintDebug` and `assembleDebug`.
- Documentation PR #4 CI [run 40331402961](https://github.com/ken1301/MediCare/actions/runs/40331402961)
  passed all eight jobs.
- Documentation PR #5 CI [run 40364302638](https://github.com/ken1301/MediCare/actions/runs/40364302638)
  passed all eight jobs; PR #5 merged on 2026-10-27.
- GitHub Actions was paused by owner direction on 2026-10-28 for the local
  demo phase; the current workflow is preserved as
  `.github/workflows/ci.yml.disabled`. Historical green runs above do not
  represent a CI run for later commits.
- The post-merge disposable migration rehearsal used tmpfs and no volume.
  Temporary test resources were removed; the 50-volume and four-container
  inventories match their pre-test baseline. No shared/staging/production DB
  or live data was accessed.
- The later restore rehearsal used a fresh 51-volume baseline; the existing
  `codex-agent-ci-20261026` volume was already present and left untouched. All
  51 volume names, four containers, and networks matched after cleanup.

## Current release-readiness objective — real-user production (owner decision 2026-10-16)

- The owner now targets real users and real health data. Users enter health
  profiles; doctor booking and clinical chat are in the first release, and
  independent partner doctors may provide clinical advice, diagnosis, or
  treatment through chat. V1 excludes facility partners, facility tenants, and
  facility-staff accounts. Doctors self-submit eKYC; MediCare ADMIN must verify
  credentials and permitted scope before enabling booking/chat. AI/OCR remain
  disabled and deferred.
- The owner confirmed RN-only V1. The legacy Android app is reference-only and
  must not be treated as a supported rollback client after the doctor-review
  API contract change.
- The current objective is to close repository, security, privacy, clinical,
  partner, operations, and release-evidence gates before any deployment. This
  is **not** approval to provision cloud resources, connect production data,
  or launch publicly. The current NO-GO and open gates are tracked in
  `PRODUCTION_READINESS_STATUS.md`.
- Production app startup now hard-forces Flyway/baseline off, Hibernate
  `ddl-auto=validate`, and AI chat/OCR off even if environment variables attempt
  to change them; the one-shot migration mode is separate and requires its own
  explicit confirmation and distinct migration identity.
- AI/OCR default-off behavior is covered in the backend and Python AI service;
  AI tests passed 55/55, and the then-active workflow ran that suite with
  pinned GitHub Actions dependencies. That workflow also compiled both Azure templates with a
  checksum-verified Bicep CLI. Hosted CI run 40321590561 passed all eight jobs.
- Owner decisions P-01–P-08 and deferred production items are recorded in
  `PRODUCTION_DECISION_REGISTER.md`. Production runtime, recurring budget,
  reliability targets, legal/data governance, and clinical operations must be
  revisited before staging or production; no legal/clinical sign-off is implied.
- The owner selected ADMIN review of **uploaded documents only**, with no
  external registry lookup. Source now records the reviewer, decision time,
  evidence reviewed, credential/scope assessment, notes, and validity in an
  append-only audit, with detailed audit metadata ADMIN-only. This internal
  document review is not independent proof of authenticity or legal/clinical
  sufficiency. A disposable PostgreSQL rehearsal on 2026-10-23 covered earlier
  V42/V43 migration contents only; at that time it did not cover the later
  V42/V43 hardening or V44. A separate 2026-10-26 replay covers current
  V42–V44. Reconciliation
  against the eventual production-like schema and qualified Vietnamese
  legal/clinical review remain open. Qualified owners must
  approve the evidence set and review criteria, and define expiry/recheck,
  suspension, and doctor-platform terms. Counsel must also determine whether
  the actual service requires a practice-location/facility arrangement despite
  facility accounts being out of V1 product scope.
- Existing Azure/Neon/Upstash/Blob manifests and local Docker environments are
  preparation/test assets only. Keep project configuration isolated and
  synthetic; no cloud deployment or real-data migration is authorized by this
  checklist.
- Local verification on 2026-10-23: last complete backend suite **1,027 tests /
  0 failures / 0 errors / 3 skipped** (before the final migration-only
  readiness override); after that override, the focused runner suite passed
  **4/4**. A clean-container whole-suite replay stalled while Maven read remote
  dependency metadata and yielded no test result; its exact container/image
  were removed. RN source/build gate **35 Jest suites / 146 tests**,
  static accessibility (134 Pressable / 28 TextInput), 23 routes, Metro,
  Android `lintDebug` and `assembleDebug`; AI **55/55**; release-contract
  Python **16/16**; backend Docker image build passed. `apps/backend/.dockerignore`
  now excludes local `pgdata/`. The 2026-10-23 isolated PostgreSQL 16.15
  rehearsal used the then-current V42/V43 migration contents and a separate
  migration identity. Current V42–V44 rehearsal passed on 2026-10-26; device
  UAT, signed Android release key/artifact, production-like target
  reconciliation and recovery rehearsal, and production approval remain open.
  Hosted CI was green for the source head at that checkpoint. GitHub Actions
  has since been paused for the local-demo phase by owner direction.

### Independent-doctor onboarding — V1 release gate

- [x] Product owner chose doctor self-submission and ADMIN review of uploaded
      documents only; no external registry lookup.
- [x] Replace one-click approval with explicit scope/notes and persist an
      append-only decision record (reviewer, server time, evidence reference,
      decision, optional validity date shown on the document); record REVOKED
      separately, block self-resubmission after revocation pending a defined
      reinstatement process, and expose detailed audit metadata to ADMIN only.
- [x] Owner selected the credential date boundary: a printed expiry date is
      valid through that day, with expiry starting the next day in
      `Asia/Ho_Chi_Minh`; reject approval when the date is already past.
- [x] Owner selected the no-expiry evidence rule: ADMIN must explicitly attest
      that the uploaded document has no expiry and record a reason. An empty
      date field is not an implicit no-expiry approval.
- [x] Owner selected expiry handling: automatically disable provider booking
      and clinical chat, cancel future open bookings/appointments, notify
      affected patients, and preserve records/history.
- [x] Owner selected rollout handling: pre-V43 approved doctors without an
      audit are locked until ADMIN completes a new review and records the
      credential validity decision. Never fabricate historical audit data.
- [x] Product owner selected RN-only V1; legacy Android remains reference-only
      and is not a compatible rollback client for the new approval API.
- [x] RN ADMIN approval form enforces either a selected expiry date or an
      explicit no-expiry checkbox plus a required reason, and sends both
      audit fields through the API contract. Source gate passed 35 Jest suites
      / 146 tests, TypeScript, ESLint, Prettier, accessibility static audit
      (134 Pressable / 28 TextInput), 23-route inventory, Metro bundle, Android
      `lintDebug`, and `assembleDebug` on 2026-10-23.
- [ ] Verify this form on small-phone/landscape and large text with TalkBack;
      current static checks do not replace device accessibility review.
- [x] Implement the credential decision/access contract in RN and backend
      source: validity date or explicit no-expiry attestation/reason, audit and
      evidence matching, expiry-aware provider gates, patient history retention,
      WebSocket send/delivery filtering, and future-care cancellation plus
      notifications; gate doctor article publishing/media on current eligibility,
      preserve patient access to historical consultation inbox items, and permit
      replacement upload for a legacy pending record with missing evidence.
      Final local backend regression now passes; this is not production runtime
      proof.
- [x] Add the locked-until-re-reviewed V43 rollout for old approvals without a
      matching audit, without fabricating reviewer identity/evidence/validity;
      allow replacement upload when a legacy pending row has missing/purged
      evidence. The replacement path is covered by local regression tests. The
      2026-10-23 PostgreSQL rehearsal covered earlier V42/V43 migration
      contents, not the current migration files. Actual target-history
      reconciliation and backup/recovery remain open.
- [x] Execute focused backend approval/rejection/revocation, expiry, booking,
      appointment and REST/WebSocket access tests. Focused booking, concurrency,
      eligibility and access regression passed 26/26; the last complete backend
      suite passed 1,027 tests (0 failures/errors, 3 skipped) before the final
      migration-only readiness override. The updated focused migration-runner
      suite passed 4/4; a subsequent full-suite replay stalled resolving remote
      Maven metadata and produced no result. AI service passed 55/55 and
      release-contract Python tests passed 16/16 on 2026-10-23.
- [x] Implement a guarded migration-only entrypoint in the backend artifact:
      requires `--run-database-migrations --confirm-migration-run`, separate
      PostgreSQL `MIGRATION_DATASOURCE_URL/USERNAME/PASSWORD`, and an explicit
      `SPRING_DATASOURCE_USERNAME` distinct from the migration identity; forces
      validation, disables
      baseline/clean, and starts without HTTP/JPA/Redis. JUnit covers its
      confirmation and credential guards. The runner was invoked successfully
      against a disposable synthetic PostgreSQL database in the completed
      rehearsal below.
- [x] Rehearse the current V42–V44 migration files on disposable PostgreSQL
      16.15 with synthetic fixtures and a distinct migration identity. On
      2026-10-26, V42's null-profile guard and V43's open-booking guard failed
      safely and rolled back; after resolving the synthetic fixtures, V42–V44
      applied. V44 uniqueness and append-only audit checks passed. Target-history
      reconciliation, backup, restore, and forward-fix rehearsal remain
      separate release gates.
- [ ] Legal and clinical owners approve whether this document-only evidence
      set and criteria are sufficient for the actual clinical service, and set
      expiry/recheck, appeal, suspension/revocation, doctor agreement, and any
      practice-location requirements before a production GO decision.

### Release safety and owner proposals

- [x] Force Flyway/baseline off and Hibernate `ddl-auto=validate` for production
      app replicas, even when environment overrides attempt a schema mutation.
      Static contract tests pass.
- [x] Compile both Azure Bicep templates with CLI 0.48.1 after checking the
      official release package SHA-256; remove the temporary compiler afterward.
      Both `main.bicep` and `backend.bicep` compiled successfully. No `what-if`
      or resource-group creation was performed because topology and deployment
      approval remain pending.
- [x] Obtain a green hosted run of the active CI workflow, including backend,
      AI service, Bicep compilation, RN source, Android debug, migration-history,
      and secret-scan jobs. PR #5 CI run 40364302638 passed all eight jobs.
- [ ] Re-enable hosted CI or record an approved equivalent release gate before
      any staging/production release. Automatic GitHub Actions runs are paused
      for the current local-demo phase.
- [x] Rehearse the guarded migration-only entrypoint against disposable
      PostgreSQL 16.15 with synthetic data and a distinct migration identity.
      V42 backfill passed; ambiguous ownership failed and rolled back without
      partial schema/history changes; V43 locked a pre-V43 approved doctor as
      `PENDING/USER` without fabricated audit rows. The focused runner tests
      passed 4/4. The test container, its anonymous DB volume, network, and
      uniquely tagged temporary images were removed; shared BuildKit cache was
      left intact. This is not shared/staging/production validation.
- [ ] Wire the guarded migration-only entrypoint as a one-shot job only after
      the hosting topology is approved; reconcile actual target migration
      history and rehearse backup/recovery/forward-fix using reviewed synthetic
      data. Never give app replicas migration-owner credentials.
- [ ] Resolve proposals P-01 through P-08 in
      `PRODUCTION_DECISION_REGISTER.md`; proposal text is not approval or
      deployment authorization. Keep the current Azure/Neon/Upstash templates
      synthetic-only until data location, recurring budget, clinical/legal
      controls, and recovery targets are approved.
- [x] Refresh Azure MCP quota/pricing evidence and limitations in
      `PRODUCTION_DECISION_REGISTER.md` and `infra/azure/README.md` (read-only,
      2026-10-28). Student credit and current project resource-group state were
      unavailable/not rechecked.
- [ ] Recheck quota, current project resource groups, costs and Azure for
      Students balance immediately before any separately approved provisioning.

## Historical scope — local-first đồ án (operator decision 2026-09-18; superseded for release target on 2026-10-16)

The following records the original RN migration phase boundary. Its local-first
test guidance remains applicable, but it no longer defines the project's final
release target.

- Mục tiêu hiện tại là hoàn thiện, kiểm thử và nghiệm thu đồ án ở môi trường
  local bằng Docker Desktop; không triển khai production ngay trong giai đoạn
  này.
- Azure VM + Neon + Upstash + Azure Blob vẫn là kiến trúc mục tiêu cho giai
  đoạn production sau báo cáo. Các manifest, preflight, backup/rollback
  contract chỉ cần được chuẩn bị và kiểm chứng bằng fixture local; không dùng
  chúng để tuyên bố đã deploy cloud.
- Thứ tự ưu tiên hiện tại: (1) Docker/local runtime ổn định, (2) backend/AI/
  Android tests và UAT local, (3) dữ liệu/fixture và tài liệu báo cáo, (4)
  release-contract offline. Các gate cần provider thật, domain, managed
  identity, secret manager hoặc thiết bị thật được hoãn đến khi có quyết định
  triển khai production.
- Không yêu cầu người vận hành cung cấp secret cloud ở giai đoạn local. Mọi
  giá trị dùng để test phải là synthetic/local-only và không được ghi vào
  handoff hoặc commit.

## Goal RN-V2 — React Native migration with UI parity (local-first)

Current visual scope was superseded by the owner-approved RN redesign: preserve
behavior, API contracts and permissions, but improve typography/layout and
semantic care-domain identity while retaining MediCare blue. See
`RN_UI_REDESIGN_MASTER_PLAN.md` for the active screen checklist and 2026-10-05
source/device evidence. Historical parity checkpoints below remain as evidence,
not as an instruction to revert the approved visual redesign.

### Goal statement

- Hoàn thành kế hoạch chuyển đổi MediCare sang React Native V2 bằng
  TypeScript, giữ nguyên giao diện, navigation, role routing và hành vi của
  Android hiện tại.
- Không triển khai cloud trong phase này. React Native chạy bằng Metro, còn
  Backend/AI/database chạy bằng Docker local.
- Không xóa hoặc thay thế `apps/android-legacy`; module này là baseline,
  nguồn đối chiếu UI và phương án rollback cho đến khi RN đạt parity.
- Không thay đổi source code trong giai đoạn inventory/parity baseline. Chỉ
  sau khi các gate nền bên dưới đạt mới bắt đầu tạo source tại
  `apps/mobile-rn/`.
- Antigravity CLI 3.7 và sub-agent GPT-5.6 Luna high được phép dùng cho các
  batch bounded trong goal này. Codex phải review diff, kiểm tra secret và
  xác nhận kết quả trước khi chấp nhận bất kỳ output nào.
- Việc gửi mã nguồn cho agent bên ngoài chỉ được thực hiện trong phạm vi
  batch đã allowlist; không gửi `.env`, `.secrets`, private key, access token,
  refresh token, client secret, dữ liệu bệnh nhân hoặc log chứa thông tin
  nhạy cảm.

## Current RN closure update — 2026-10-04

- [x] Fixed Android STOMP frame truncation by sending UTF-8 binary frames with
      the required NUL terminator for consultation, group and family chat.
      Local device evidence confirms consultation reconnect after backend
      restart and Family Chat connection plus Back/reopen cleanup.
- [x] Added server-paged notification loading to the existing `FlatList`.
      Initial and subsequent pages remain 20 items; duplicate IDs are ignored
      and duplicate end-reached requests are guarded. The physical PATIENT run
      reached item 1 of the 120-item local fixture.
- [x] Rebuilt only the local backend image from source, kept DB/Redis volumes,
      and verified the seeder produced 120 synthetic notifications for
      `patient@rn-local.example.test`.
- [x] Completed device closure cases: offline Google, USER eKYC submission,
      ADMIN approve/revoke, ADMIN/DOCTOR role isolation and logout, online
      consultation reconnect, Family Chat reconnect/cleanup, 120-item scroll,
      and cold launch rendering. Evidence is in ignored
      `RN_RUNTIME_EVIDENCE/`; see `RN_DEVICE_UAT_CHECKLIST.md`.
- [x] Full RN gate passed: 89/89 Jest across 25 suites, Prettier, TypeScript,
      ESLint, accessibility audit, 23-route inventory, Metro bundle, Android
      `lintDebug` and `assembleDebug`. `Test-RnLocalFeatures.ps1` passed the
      patient, doctor and admin read-only smoke.
- [x] Reworked `Measure-RnDeviceColdStart.ps1` to require live Metro, restore
      ADB reverse ports, wait for accessible RN content and fail on a RedBox.
      The valid three-run result is Activity median 435 ms and RN-ready median
      4,200 ms (range 4,147–5,426 ms); metadata is
      `20261004-113340-cold-start.json`. The earlier `20261004-051606` result
      is invalid because Metro had stopped and is not acceptance evidence.
- [x] RN-6 local-demo device gates closed on 2026-11-04: Login reviewed at
      320dp/150% font in portrait and landscape, plus tablet portrait/landscape;
      synthetic `GROUP_CHAT` notification opened the selected group and reached
      `Đã kết nối`. Details and evidence are in `RN_DEVICE_UAT_CHECKLIST.md`.
      AI/OCR remain explicitly owner-deferred; production remains separate.

At the 2026-10-04 cold-launch checkpoint, the phone was left at Login. In the
latest 2026-11-04 session it is left in MediCare RN Group Chat; Docker, Metro
and ADB reverse 8080/8081 are available. Synthetic-only access was authorized
by the owner; no password is recorded. No commit/push was made.

### Phase RN-0 — Freeze baseline; no source-code changes

- [x] Xác nhận working tree và tách các thay đổi Google OAuth hiện có khỏi
      batch RN.
- [x] Kiểm kê toàn bộ màn hình, route, deep link và role từ
      `apps/android-legacy`.
- [x] Lập screen matrix: route, actor, API, loading, empty, error, offline,
      session-expired và navigation result.
- [x] Chụp baseline cho các màn hình P0 trên cùng fixture local; không dùng
      dữ liệu bệnh nhân thật.
- [x] Trích xuất design contract từ `Color.kt`, `Type.kt`, `Theme.kt`:
      màu, font, cỡ chữ, spacing, radius, elevation, icon và safe area.
- [x] Xác nhận parity rules: khác biệt nào được phép do platform rendering,
      khác biệt nào là lỗi cần sửa.
- [x] Chốt P0/P1/P2 và tiêu chí nghiệm thu của từng vertical slice.
- [x] Ghi nhận source-level structural anchors cho 7 màn hình P0 để RN không
      phải suy đoán layout trước khi có screenshot.
- [x] Gate RN-0: tài liệu baseline hoàn chỉnh, không có file source bị sửa,
      không có secret trong artifact hoặc prompt.

RN-0 source-inspection and device evidence are recorded in
`RN_V2_PARITY_BASELINE.md`; the complete local archive is under
`RN_V2_BASELINE/` with its inventory in `RN_V2_BASELINE/README.md`. The gate
passed on 2026-09-23 using device `ed2066d9` (`23013PC75G`, Android 13/API 33)
and the isolated synthetic fixture. Onboarding, Login, authenticated Home,
Family, Profile, Notifications, Medicine, appointments and vaccination were
captured, plus reachable community, messaging and unsubmitted form states.
No RN source was created in RN-0 and no real account/patient data was used.

On 2026-09-21/22 Docker Engine was recovered with the guarded IPC-directory
quarantine script; hello-world passed. The existing logon repair task was fixed
and its latest healthy-engine run returned 0. Direct cold recovery after the
race-hardening patch returned `Docker Engine ready`; the RN-local stack and
auth smoke passed afterward. A separate synthetic RN fixture is running with
the RN-local Compose override. The capture run used
`adb reverse tcp:8080 tcp:8080`: `HOST_IP=127.0.0.1` is valid with this tunnel
and does not require changing the legacy client.

### Phase RN-1 — Project foundation

- [x] Tạo `apps/mobile-rn/` bằng React Native CLI + TypeScript.
- [x] Pin phiên bản RN/toolchain và xác minh native-library compatibility
      trước bootstrap. Theo release table chính thức kiểm tra ngày 2026-09-22,
      nhánh RN `0.87.x` đang active; chọn patch cụ thể tại thời điểm bootstrap,
      không dùng `latest` trôi nổi. Windows setup yêu cầu Node `22.11.0+` và
      khuyến nghị LTS, JDK 17; New Architecture là nền bắt buộc ở nhánh mới và
      Hermes phải được kiểm chứng trong debug build. Host preflight 2026-09-22:
      `java` trên PATH đang là JDK 8; JDK 17 hợp lệ hiện có tại
      `C:\Users\Hi\.jdks\jbr-17.0.14`, nên bootstrap phải pin `JAVA_HOME` rõ
      ràng. RN-1 đã pin Node portable `22.22.1` LTS, RN `0.87.1` và CLI
      `20.2.0`; Node hệ thống `25.6.1` không được dùng cho build.
- [x] Cấu hình Metro, Android debug build, TypeScript, lint và format.
- [x] Tạo theme/token layer bám đúng Android baseline.
- [x] Tạo API client, error envelope, request correlation và redacted logger.
- [x] Tạo cấu hình local qua `.env.example`; không commit secret.
- [x] Kết nối RN tới Backend local trong Docker từ máy thật qua
      `adb reverse tcp:8080 tcp:8080`; emulator không còn là điều kiện bắt
      buộc vì physical-device path đã được xác minh.
- [x] Gate RN-1: app mở được, gọi health/API local thành công, build debug
      thành công, không làm thay đổi `android-legacy` hoặc backend.

RN-1 bootstrap evidence (2026-09-23): Node `22.22.1` portable + JDK
`17.0.14`; React Native `0.87.1`; CLI `20.2.0`; npm install completed;
lint PASS; Jest PASS 3/3; `tsc --noEmit` PASS; `android/gradlew.bat
assembleDebug` PASS. The RN debug APK installed on `ed2066d9`, Metro reverse
`8081` worked, the Activity rendered the Hermes/Fabric scaffold and logcat had
no fatal exception or bundle-load error. The token layer and typed local API
client are now in `apps/mobile-rn/src/theme` and `apps/mobile-rn/src/api`; API
unit tests cover the backend envelope and redacted non-2xx errors. Secure
session persistence uses Android Keystore through `react-native-keychain`, and
the build-time endpoint override is documented in
`apps/mobile-rn/.env.example`; no secret is committed. A host-side health
probe is `UP`. RN-1 đóng ngày 2026-09-26 sau khi APK RN mở trên máy thật,
reverse 8080/8081 hoạt động, synthetic login gọi Backend Docker local thành
công, session Keystore khôi phục sau khi mở lại app, và source/debug-build
gate đều đạt. Các thay đổi legacy/backend đang có trong working tree thuộc
batch OAuth/fixture trước đó, không phát sinh từ batch parity RN.

The RN-local fixture is now reproducible without volume reset. The QA seeder
has an explicit opt-in that synchronizes passwords only for synthetic
`@rn-local.example.test` accounts; the base default remains disabled. The RN
override enables it, the backend image was rebuilt, and the latest
`scripts/Test-RnLocal.ps1` passed health, anonymous denial and USER/DOCTOR/ADMIN
login/me/rotation/replay-wide revocation/fresh login/logout revocation. No
volume or source reset was performed, and no password was copied into a
commit or handoff.

The reproducible `scripts/Test-RnLocalFeatures.ps1` read-only smoke also passes
patient dashboard/family/notifications/profile-owned medication, vaccination,
growth and appointment paths, community and patient booking, plus doctor
booking and admin moderation list access. It prints no response bodies, does
not create or mutate records, and does not replace device/UAT evidence.

RN-2 implementation has started without claiming the full gate: onboarding, Login,
Register and the two-step Forgot Password flow now call the real backend
contracts; sessions persist in Keystore; and the refresh coordinator shares
one in-flight rotation request. The native Google Sign-In bridge now obtains
an ID token and calls `/auth/google`; the RN debug package/SHA-1 mapping is
documented in `RN_LOCAL_RUNBOOK.md`. The Android OAuth client is registered and
provider cancel plus online success passed on the physical device. The RN unit
suite proves secure-session round-trip
and concurrent refresh de-duplication. ADMIN is now routed to a
separate admin landing state, USER/DOCTOR use the main shell, the patient
profile-setup contract is wired, and the Profile tab has a real local/API
logout path. Session restore validates `/auth/me`, refreshes only after a 401
and preserves local state during a temporary backend outage. Google first-login
profile setup updates the profile stub returned by the backend. Flyway V41
allows passwordless provider users while retaining a database check that LOCAL
users require a password. Pure root
and protected-route guards are covered by tests; the current RN unit suite is
81/81 across 22 Jest suites,
with lint, TypeScript, formatting, Metro bundle and debug APK build clean.
In-session expiry UI is now implemented, component-tested and device-verified;
the P0 component
state batch now covers Home, Family, Notifications, Medication and Profile;
the App root regression batch also covers onboarding, login, profile setup,
admin isolation and the authenticated main shell. Google online/cancel,
first-login profile setup and session expiry have device evidence; full role
isolation and Google provider-offline behavior remain open.

### Phase RN-2 — Authentication and navigation parity

- [x] Splash và onboarding source flow. Splash renders during session restore.
- [x] Login, register, forgot password và profile setup source flow; synthetic
      login and Google first-login profile setup passed against the local backend.
- [x] Google Sign-In, dùng đúng Google project hiện tại và package Android
      đã đăng ký; không đưa client secret vào app.
- [x] Chốt package/signing RN để cùng tồn tại với legacy: RN dùng
      `com.example.medicare.rn` và có debug SHA-1 riêng; OAuth console
      registration và online device smoke đã pass.
- [ ] Google cần mạng tới provider dù backend chạy local: kiểm thử đăng nhập
      online và lỗi/cancel khi offline; online success/cancel đã pass, provider-
      offline failure còn thiếu; không giả lập thành công thay bằng chứng.
- [x] Secure token storage, refresh rotation, logout và session expiry source
      flow; device evidence remains pending.
- [x] Refresh single-flight: backend trả 400 khi replay token cũ và thu hồi
      toàn bộ refresh session; RN không được refresh đồng thời/retry token cũ.
- [x] Role routing cho patient, doctor và admin source guards.
- [x] Deep link và notification route source resolver.
- [ ] Gate RN-2: auth flow local end-to-end, session expired quay về login,
      role không thể truy cập màn hình trái phép, không log token.

### Phase RN-3 — P0 vertical slice

- [x] Main shell và bottom navigation source flow.
- [x] Home/dashboard source slice wired to local API contracts.
- [x] Profile và medical profile source slices.
- [x] Family selector và family summary source slice.
- [x] Notifications source slice.
- [x] Medicine cabinet/schedule source slice.
- [x] Screenshot parity và regression cho từng màn hình P0.
- [ ] Gate RN-3: onboarding → login/Google → role routing → home → profile/
      family → logout chạy ổn định với Backend Docker local.
- [x] P0 phải đạt visual/behavior regression trước khi mở batch RN-4/RN-5.

RN-3 source work has now started without claiming the gate. The RN shell/Home
and Profile source exist; Family uses `/families/my-list` plus detail loading,
Notifications uses paged `/notifications` with read/read-all actions, and
Medication uses profile list/today-log contracts with check-in. Medical Profile
now loads and edits the current profile through the real health-profile contract.
Medication also has typed create/update calls and a bounded add/edit form using
the backend frequency, date and time-slot contract. Family now supports create,
join-by-code and received-invitation accept/reject actions. Notification taps
route to the relevant Family, Medication or Medical Profile surface. Authenticated
401 responses use the single-flight refresh coordinator and return to Login when
refresh is rejected. Home's bell and medicine card open the corresponding
screens. Home now consumes `/dashboard/today` and family detail data instead of
hardcoded demo greeting, member list, metrics or tasks. P0 screenshot parity is
now accepted from the physical-device capture set. RN-3's end-to-end gate stays
open for the remaining role/logout acceptance path.

RN-3 source parity checkpoint (2026-09-26): five main tabs were realigned to
the legacy light hierarchy and ten synthetic device screenshots were captured
for Home, Family, Community, Messages, Profile and reachable secondary states.
The subsequent device-free batch realigned `Trung tâm thông báo`, the empty
`Lịch uống thuốc` card/CTA/FAB, and restored the four-tab medical-profile
hierarchy (`Thông tin`, `Tăng trưởng`, `Khẩn cấp`, `Lịch trình`). Medical
profile saves now use the backend's existing `/health-profiles/{id}/full`
contract, including blood type, allergies, chronic disease and emergency
contact fields. Structural parity regression tests cover these surfaces. The
corrected Notifications, Medicine and all four Medical Profile tabs were then
captured on the physical device; the local screenshot-parity item is closed.

RN-4 source work has started with a vaccination vertical slice: paginated
vaccination history, create-plan and administer-dose contracts are typed and
the Home vaccination card opens a loading/error/empty list with a bounded add
form and pending-dose action. The next bounded slice now adds typed paginated
growth records/chart contracts, an add-record form, loading/error/empty states,
and a Profile-to-Growth entrypoint with notification deep-link routing. A
follow-up appointment slice now wires the Home quick card, paginated list,
create form, cancel/complete actions and appointment notification routing. The
source/build gates are clean. Growth now renders a bounded six-point trend view
from the chart contract. Doctor/booking source now exposes paginated doctor and
patient/doctor booking contracts, a Profile entrypoint, request creation and
role-scoped approve/reject/cancel actions. Consultation now has HTTP history,
thread provisioning and a native WebSocket/STOMP room with bounded reconnect
and cleanup on unmount. Device runtime evidence and ownership fixture
acceptance remain open. RN-5 source work has also started: the Community tab
now loads joined/discover groups through v2, supports join, group posts, create
post, like and paged post comments, with loading/error/empty states. Group chat
source now replaces the Messages placeholder with joined-group history, REST
fallback send, native STOMP subscription, bounded reconnect and cleanup. Group
chat runtime evidence remains open. Family Chat source now opens from the
Family detail card, loads paged history from `/families/{familyId}/messages`,
uses `/topic/family/{familyId}` and `/app/chat.sendMessage`, and cleans up the
socket with bounded reconnect. Family runtime evidence, moderation and native
permission evidence remain open; OCR runtime is owner-deferred and disabled.
Community and group-chat report actions
now call the existing post/comment/message moderation routes with native reason
selection; admin moderation UI, fixture/UAT and native permission evidence remain
open.

Doctor verification source is now implemented for the RN DOCTOR role: the
Profile entrypoint and `DOCTOR_VERIFICATION` notification route open a status
and submission form, the Android native picker returns a bounded image URI, and
the existing media/verification contracts are used for multipart upload and
submission. Native compile, API boundary tests and the release Metro bundle
pass; physical picker/upload and admin approval UAT remain open.

OCR camera/gallery source is now implemented but runtime is currently disabled:
the RN Medication screen can open `OcrScreen`, requests camera permission on
demand, uses an Android-native FileProvider bridge and ML Kit to produce
on-device raw text, submits consented text to `/ocr/parse` with an idempotency
key, lets the user edit parsed medication rows, shows frequency-review warnings,
and saves confirmed rows to the profile schedule with item-level retry state.
The typed client/header, manifest/native package and API coverage are included.
The native boundary now removes temporary camera files on completion,
cancellation, launch failure and bridge invalidation, closes the ML Kit
recognizer on every terminal path, and selects gallery/document URIs only for
the matching picker request code. OCR provider/device runtime is owner-deferred
to the separate AI/OCR track. `lintDebug`, `assembleDebug`, Jest, TypeScript,
ESLint and Metro pass after this fix.

Admin moderation source is now implemented for the RN ADMIN role: a pending
report list uses `/admin/reports/v2`, with dismiss and type-aware removal
actions for posts, group comments and group messages through existing admin
routes. The ADMIN landing screen exposes the entrypoint. API coverage,
TypeScript, Jest 63/63, Metro, `lintDebug` with 0 errors and `assembleDebug`
all pass; remaining lint warnings are existing AGP/RN/dependency deprecations.
Admin fixture/UAT and device runtime evidence remain open. The OCR
native-boundary tests cover camera permission denial/grant and gallery
invocation without claiming hardware runtime parity; the RN OCR entrypoint is
disabled for the current phase.

The RN structural icon layer now uses the pinned `react-native-svg` vector
dependency through the shared `src/ui/Glyph.tsx` semantic-name boundary;
Unicode/platform glyphs are no longer used for navigation or action icons.
Android `lintDebug`, `assembleDebug` and the Metro release bundle passed after
this change. Login and onboarding input/slide symbols also use the same vector
boundary; only password placeholder dots remain as text content.

The baseline Inter/Manrope font assets are now bundled from the legacy source
into RN Android assets and referenced by the shared typography tokens. APK
inspection confirmed both `assets/fonts/inter_regular.ttf` and
`assets/fonts/manrope_regular.ttf`; `assembleDebug` and the Metro bundle pass
after the typography change. Runtime screenshot verification is still a
device gate.

A source-level token audit removed remaining raw color literals from RN screen
styles; screen colors now resolve through semantic theme or static UI tokens.
Jest 63/63, TypeScript, ESLint and a fresh Metro bundle passed afterward.

The P0 accessibility pass added explicit labels to Home retry, Family actions,
Medication frequency radios and medication save/cancel controls while keeping
the existing interaction and visual hierarchy. The P0 component suite remains
8/8; full Jest remains 63/63, with TypeScript, ESLint, formatting and Metro
clean.

The follow-up interaction pass added explicit labels for appointment and booking
actions, community tabs/group/post actions, group chat selection, growth and
vaccination forms, medical-profile gender controls, OCR consent, registration
consent and password-recovery actions. Full Jest 63/63, TypeScript, ESLint,
Prettier and Metro remain clean.

The P1 screen regression batch adds coverage for vaccination profile guards and
pending-dose actions, growth profile guards and bounded trend rendering, plus
appointment ownership filtering. The accessibility audit also labels the family
selector and community comment submit control. `scripts/Test-RnAccessibility.ps1`
now checks all 110 Pressable and 23 TextInput controls across screens,
components and ui as part of the source
gate. Full Jest remains 63/63 across 19 suites;
device-backed P1 acceptance remains open.

`scripts/Test-RnSource.ps1` is now the repeatable local source gate. Its
`-SkipAndroid` and full host runs passed Prettier, TypeScript, ESLint, Jest
63/63, Metro, `lintDebug` and `assembleDebug`; it remains explicitly separate
from device/provider-backed evidence. It also enforces the 23-screen App route
inventory and rejects placeholder screen regressions.

RN release hygiene now ignores nested Gradle/npm/Bundle caches and the local
debug keystore; `git check-ignore` confirms those generated/private artifacts
are outside the commit surface. The runbook documents deriving the local
machine's SHA-1 without copying the keystore.

The repeatable device entrypoint `scripts/Test-RnDevice.ps1` now validates one
authorized ADB target, installs the local RN debug APK, configures reverse
ports 8080/8081 and optionally launches the RN package without printing
credentials or API bodies. Device execution remains pending until ADB reports
an authorized target.

`scripts/Capture-RnDeviceEvidence.ps1` now supports one-session evidence
collection: after manually preparing a named UI state, it saves only a PNG and
non-sensitive device metadata under ignored `RN_RUNTIME_EVIDENCE/`; it does not
capture logcat, credentials, tokens or API bodies.

Android back navigation is now centralized in the pure
`src/navigation/backNavigation.ts` resolver and wired to the hardware back
handler. Consultation-to-booking, OCR-to-medication, overlay closing before
tab changes, and non-main-root OS handling are covered by four regression
tests; physical back-button evidence remains a device gate.

The notification parity batch now uses a typed, role-aware resolver for booking,
consultation, family, medication, group-chat and group-post references. Group
targets are passed to the corresponding RN tab; invalid scoped IDs are consumed
without opening an unrelated resource. The RN suite was 21/21 before the guard
batch and is now 63/63 across 19 Jest suites. Device/UAT evidence remains open.

Navigation root decisions are centralized in a pure guard for onboarding,
login, profile setup, admin and authenticated roots. Wrong-role denial cases
are covered by the RN tests; the latest suite is 63/63. Device/UAT evidence
remains open. When refresh recovery is rejected during an active session, the
RN Login surface now exposes an accessible Vietnamese session-expired notice;
the component regression test covers this state. The root resolver now invokes
the same role guard at runtime and fails closed to Login for an unsupported
role; this path is covered by the guard regression suite.

### Phase RN-4 — Health and booking features

- [x] Vaccination và growth records source slices.
- [x] Appointment list/create/history source slice.
- [x] Doctor profile và booking source slice.
- [x] Consultation room source slice with bounded reconnect/cleanup.
- [x] Tất cả danh sách dùng pagination `/v2` hiện có; không tạo lại các route
      legacy unbounded.
- [x] Gate RN-4: ownership, pagination, loading/error/empty và retry được
      kiểm chứng bằng fixture synthetic.

RN-4 closed locally on 2026-09-26. The isolated fixture smoke passed patient
profile-owned health routes, doctor booking and admin moderation with bounded
`/v2` page requests. Component regressions cover ownership filtering, pending
loading, empty/data states and an actionable retry after a recoverable error.
The shared retry banner is wired to vaccination, growth, appointment and
booking screens. The PowerShell 5 smoke false-negative was fixed by enabling
`Invoke-WebRequest -UseBasicParsing`; no response body, credential or token is
printed. This closes the local synthetic gate, not device performance/UAT.

### Phase RN-5 — Realtime, community and native features

- [x] Chat/group chat với cleanup WebSocket/STOMP khi rời màn hình.
- [x] Community, post detail, request và moderation theo scope đồ án.
- [x] OCR camera/ML Kit source/native boundary; runtime owner-deferred while
      the separate AI/OCR subsystem is developed.
- [x] Doctor eKYC/verification source flow.
- [x] Admin dashboard/moderation source flow.
- [x] Gate RN-5 cho local demo: realtime reconnect/cleanup, permission denied,
      picker cancellation và eKYC upload/admin approval có evidence trong
      `RN_DEVICE_UAT_CHECKLIST.md`. OCR-success vẫn owner-deferred.

Historical RN-5 device checkpoint (2026-09-27): camera permission denial/retry,
camera cancel, gallery cancel and consultation hardware-Back origin behavior
passed without a stale URI or false OCR error. AI/OCR runtime remains explicitly
owner-deferred and disabled while the subsystem is developed separately.
Realtime reconnect/cleanup and eKYC picker/upload/admin-approval were later
closed in the final local device run on 2026-10-04.

### Phase RN-6 — Quality and cutover readiness

- [x] Unit test cho token parser, auth/session, navigation guards và API hooks.
- [x] Component test cho form, list, error/empty/loading states ở representative
      P0 surfaces (Home, Family, Notifications, Medication và Profile).
- [x] E2E cho các luồng P0/local demo bằng emulator; kết quả ở
      `RN_DEVICE_UAT_CHECKLIST.md`.
- [x] Visual review theo baseline; kiểm tra bổ sung viewport hẹp, font lớn,
      tablet và landscape ngày 2026-11-04; thay đổi responsive được ghi nhận.
- [x] Performance review được ghi trong `RN_PERFORMANCE_REVIEW.md`; large-list,
      bounded pagination, socket cleanup và cold-start contracts đã được rà
      soát trên source và local device. Có ba lượt cold-start local hợp lệ,
      không đại diện production SLO.
- [x] Build APK debug reproducible từ local; RN `assembleDebug` đã pass với
      Node portable `22.22.1`, JDK `17.0.14` và Android SDK/NDK đã pin.
      Lượt chốt 2026-11-04 cũng pass Android lint + assembleDebug; APK đã được
      cài lại và mở trên emulator.
- [x] Re-run Android legacy tests/build để xác nhận không hồi quy.
- [x] Gate RN-6 cho local demo: các luồng trong scope đã có source/device
      evidence; AI/OCR được chủ đồ án hoãn và tắt. Production/release vẫn hoãn.

### Priority and batch policy

- P0: auth, onboarding, home, profile, family, notification, medicine.
- P1: vaccination, growth, appointment, doctor, consultation, chat.
- P2: community nâng cao, OCR, eKYC, admin và các cải tiến AI.
- Mỗi batch agent phải có allowlist file, mục tiêu, lệnh kiểm chứng và
  acceptance criteria. Agent không được tự mở rộng scope.
- Codex không chấp nhận patch nếu không có diff review, secret scan và test
  evidence tương ứng.

### Current next action for RN-V2

- [x] Hoàn tất RN-0 source inventory/parity contract trước khi tạo bất kỳ
      source RN nào.
- [x] Khi có emulator/máy thật, chụp P0 baseline: Onboarding, Login, Home,
      Family, Profile, Notifications và Medicine.
- [x] Đo visual parity, xác nhận device/orientation matrix và đóng RN-0 gate.
- [x] Tạo `apps/mobile-rn/`, chốt RN `0.87.1`/CLI `20.2.0`, token layer,
      typed API client, Keychain session store và RN-1 local build gates.
- [x] Đóng RN-1 bằng APK/device-to-Docker smoke, synthetic login và session
      restoration qua Android Keystore.
- [x] Hoàn tất batch source-only P0 parity ngày 2026-09-26: main tabs,
      Notifications, Medicine và Medical Profile; source gate đạt.
- [x] Đóng gate RN-2 local demo: profile setup, session expiry, Google
      online/cancel/offline, package/SHA, DOCTOR/ADMIN role isolation và logout
      có source/device evidence trong `RN_DEVICE_UAT_CHECKLIST.md`.
- [x] Đóng gate RN-3 local demo: Profile/medical profile, Home/dashboard,
      Family, Notifications, Medicine và role/logout có device evidence.
- [x] Không deploy Render/Neon/Upstash/Azure trong goal local demo này.

Latest local regression checkpoint (2026-09-27): RN Prettier, TypeScript,
ESLint, static accessibility audit (122 Pressable/23 TextInput), 23-screen
route inventory, Jest 81/81 across 22 suites, Metro Android bundle, Android
`lintDebug` and `assembleDebug` all pass. This is the complete device-free
source/build gate. Full backend regression passes 979 tests with zero failures/
errors and 3 skips. Google online/cancel, session expiry, P0 corrected overlays,
camera/gallery cancel and hardware Back have device evidence. Remaining gates
are the bounded UAT items listed above; no cloud deployment is required.

Previous full-stack regression checkpoint (2026-09-23): backend `mvnw.cmd test
-DskipITs` passed 977 tests with zero failures/errors and 3 existing skips;
Android legacy `testDebugUnitTest` passed 358/358 with zero failures, errors
or skips, and `assembleDebug` passed using an isolated generated build
directory so the locked historical output directory was not touched. RN
TypeScript, ESLint and Jest passed; the RN suite is 63/63 across 19 suites,
including the session-restore Splash test. The synthetic
RN-local auth smoke passed USER, DOCTOR and ADMIN login/me, refresh rotation,
replay-wide revocation, fresh login and logout revocation without resetting
Docker volumes. The read-only `scripts/Test-RnLocalFeatures.ps1` smoke passed
patient, doctor and admin feature-list access. Device runtime, Google
console/device smoke and visual parity evidence remain open.

### Local scope exit matrix — 2026-09-18

- `PLAN-S1-02`: local verification complete. Backend, Redis recovery,
  authenticated disposable HTTP flows, Android client rollout, and regression
  gates have current evidence. Device/UAT and release promotion are separate
  gates.
- `PLAN-S1-03`: local evidence complete for the current đồ án scope: bounded
  pagination, representative synthetic query-count checks, disposable
  PostgreSQL/Redis HTTP latency samples, active Android v2 rollout, and legacy
  declaration cleanup. The orphaned `SocialApi` contract is retained for
  source compatibility and deprecated by commit `b96029ae`; the plan remains
  open only for production/staging SLO approval and any future replacement or
  removal decision.
- `PLAN-S2`/`PLAN-S4`: intentionally deferred until the production phase or
  until an Android device/emulator and real signing custody are available.

- Local PLAN-S1-03 legacy-client compatibility audit 2026-09-18: the
  orphaned Android `feature.social` module still declares `/api/v1/groups`
  and `/api/v1/posts` in `SocialApi`, while the active navigation and
  dependency wiring use the paged `feature.community` flow under
  `/api/v1/communities` (including its `/v2` directory contracts). A
  repository-wide source search found no active app wiring for
  `SocialApi`, `SocialRepositoryImpl`, `SocialFeedScreen`, or
  `PostDetailScreen`; therefore no route rewrite or silent compatibility cap
  was applied. The owner must still choose retain/deprecate/replace for that
  orphan contract before any legacy route rollout decision is made.

- Local Docker recovery/runtime checkpoint 2026-09-18: after a Windows
  restart, Docker Desktop 4.90.0 still failed because the protected runtime
  directories contained undeletable AF_UNIX reparse points. With explicit
  Administrator scope, only `Docker\\run` and `docker-secrets-engine` were
  taken over for the current user, rotated to timestamped `.stale-20260918-1724`
  backups, and recreated empty. Docker Engine 29.7.2 then passed a disposable
  Alpine create/run/remove smoke. A disposable MediCare PostgreSQL 16 / Redis
  7 / AI / Backend topology reached healthy; actuator health returned 200,
  Redis returned PONG, and Flyway reported V40. Exact disposable containers,
  volumes, network, image tags, and synthetic files were removed; primary
  `medicare_*_data` volumes were preserved. A fresh backend image build was
  attempted but stalled in Maven `dependency:go-offline`; the runtime check
  therefore reused the already cached backend image and does not claim a new
  reproducible image-build pass.

- Local Docker logon-repair checkpoint 2026-09-18: the owner approved replacing
  the old Docker Desktop Run entry with the `MediCare Docker Runtime Repair`
  Scheduled Task for the current user. The task runs at logon with highest
  available local privilege, checks `docker info` before acting, rotates only
  stale socket runtime directories when the engine is unhealthy, then launches
  Docker Desktop. Manual invocation returned task result 0 and confirmed that
  a healthy engine is left untouched. The repair script is outside the
  repository and does not touch MediCare volumes or database data.

- Local backend regression recheck 2026-09-18: `apps/backend/mvnw.cmd test
  -DskipITs` passed `976` tests with zero failures/errors and `3` existing
  skips in about one minute. The rerun used local H2/in-memory fixtures only;
  no cloud provider, secret, or patient data was accessed.

- Local AI service contract recheck 2026-09-18: the complete
  `apps/ai/tests` unittest suite passed `53/53` with the pinned
  `apps/ai/requirements.txt` dependencies installed into a temporary target
  outside the repository. The target was removed afterward; no provider
  credential or outbound provider call was used.

- Local release/backup contract recheck 2026-09-18: `infra/release` passed
  `15/15` tests and `infra/backup` passed `12/12` tests with the bundled
  Python runtime. All shell scripts under `scripts/`, `infra/backup/`, and
  `infra/release/` passed `bash -n`. These are source contracts only; no
  provider endpoint, backup destination, secret, or destructive restore was
  used.

- Local monitoring-secret contract recheck 2026-09-18: the validator accepted
  three synthetic files and a loopback HTTPS webhook URL; no real secret file
  was read and the temporary fixture directory was removed afterward.

- Local distributed Compose preflight recheck 2026-09-18: with synthetic
  values and the user's Docker-enabled Windows context,
  `verify-distributed-dependencies.sh --config-only` and
  `verify-distributed-release.sh --config-only` both passed. The preflight
  started no service, pulled no image, ran no migration, contacted no provider,
  and printed no synthetic secret value. Temporary fixture material was
  removed afterward.

- Local PLAN-S1-03 active-client legacy declaration cleanup 2026-09-18:
  repository audit confirmed the active Android booking/community repositories
  already fetch every page through `/v2`; only unused Retrofit declarations for
  the unbounded booking/community list routes remained in `BookingApi` and
  `CommunityApi`. Those declarations and their test-double overrides were
  removed in commit `9371a8a0`. The orphaned `feature.social` `/groups` and
  `/posts` contract was intentionally left unchanged pending its separate
  owner decision. Android unit tests passed `358/358`, lint reported 0 errors,
  and `assembleDebug` passed after the cleanup.

- Local PLAN-S1-03 paged-comment declaration cleanup 2026-09-18: the active
  community repository already fetched all group-post comments through the
  `page/size` method, but `CommunityApi` still exposed a same-route helper
  without pagination parameters. That helper and its fake implementation were
  removed in commit `7229e5f1`; the paged method remains the only active
  declaration. Android unit tests passed `358/358`, lint reported 0 errors,
  and `assembleDebug` passed after the cleanup.

- Local PLAN-S1-03 growth/health legacy declaration cleanup 2026-09-18: the
  active Growth, vaccination, and appointment repositories already consume
  paged v2 contracts, so the unused unbounded Retrofit declarations and
  corresponding test-double overrides were removed in commit `a4b7b845`.
  The follow-up admin eKYC, admin audit/report, and family list/invitation
  declarations were removed in commit `1e17f83f`; domain repository methods
  were preserved because they still provide the list-shaped UI contract over
  paged v2 calls. The orphaned `feature.social` `/groups` and `/posts`
  declarations remain pending owner decision. Full Android
  `testDebugUnitTest` passed `358/358` with zero failures/errors/skips,
  `lintDebug` passed with 0 errors, and `assembleDebug` passed.

- Local acceptance recheck 2026-09-18: Docker Engine 29.7.2 responded through
  the elevated local Docker context and a disposable `alpine:3.20` container
  returned `docker-smoke-ok`. No MediCare container, project volume, image,
  or database data was changed by this recheck. The current Android source
  remains green at `358/358` unit tests, `lintDebug` with 0 errors, and
  `assembleDebug`; the remaining local gates are manual device/UAT and report
  capture. Cloud/provider gates remain intentionally deferred.

- Local current-HEAD regression/artifact recheck 2026-09-18: backend
  `mvnw.cmd test -DskipITs` passed `976` tests with zero failures/errors and 3
  existing skips. Android `testDebugUnitTest` passed `358/358`, `lintDebug`
  passed with 0 errors, `assembleDebug` passed, and `assembleRelease` passed
  after injecting only a synthetic one-day keystore outside the repository.
  The generated release APK was local-only and the signing fixture was removed;
  real signing custody and device/UAT remain release gates.

- Local release/backup contract recheck 2026-09-18: `infra/release` passed
  `15/15`, `infra/backup` passed `12/12`, and all 9 scripts under
  `scripts/`, `infra/backup/`, and `infra/release/` passed `bash -n` using
  the installed Git Bash executable. The Windows `bash` alias initially
  resolved to a missing WSL `/bin/bash`; this was an environment resolution
  issue and not a script failure. No provider, backup destination, or restore
  was contacted.

- Local UAT environment check 2026-09-18: the Android SDK `adb` binary was
  available and the elevated daemon started successfully, but `adb devices`
  returned no attached device and no emulator executable was present in the
  checked SDK path. Manual device/UAT is consequently pending an emulator or
  physical device; this does not indicate a source/test failure.

- UAT environment follow-up 2026-09-18: Android Studio is installed, but the
  checked SDK still has no `emulator.exe` and no command-line `sdkmanager`.
  Installing an emulator/system image is therefore an explicit environment
  setup action, not an unresolved source defect.

- Local PLAN-S1-03 SocialApi compatibility decision 2026-09-18: the orphaned
  `feature.social` module remains compiled for source compatibility, while
  `SocialApi` is marked deprecated with guidance to use `feature.community`.
  No route, screen, DI, or runtime behavior changed. Commit `b96029ae` records
  this bounded decision; Android `testDebugUnitTest` passed `358/358`,
  `lintDebug` passed with 0 errors, and `assembleDebug` passed afterward.

- Local release artifact recheck after `b96029ae`: `assembleRelease` passed on
  the current HEAD using only a synthetic one-day keystore outside the
  repository. The generated APK remained local-only and the signing fixture
  was removed after the build; real signing custody and promotion remain
  deferred.

- Local SocialApi warning cleanup after `f1ef67b1`: the three internal legacy
  paging/repository consumers explicitly suppress the intentional deprecated
  API warning; no external caller or runtime behavior changed. Android
  `testDebugUnitTest` passed `358/358`, `lintDebug` passed with 0 errors, and
  `assembleDebug` passed.

- Local Android rerun note 2026-09-18: the Codex sandbox terminal was denied
  execution access before Gradle started (`Access is denied`), so this is an
  environment-permission blocker rather than an Android test failure. The
  latest valid local Android evidence remains `testDebugUnitTest` `358/358`,
  `lintDebug` with `0` errors, and `assembleDebug` passing. Re-run from the
  user's Android/Developer PowerShell when final APK evidence is needed.

- Local Android release-adjacent gate recheck 2026-09-18: the same source was
  executed from the user's elevated Android/Developer context with
  `testDebugUnitTest --rerun-tasks`; the XML reports aggregate to `358` tests,
  `0` failures, `0` errors, and `0` skips. The subsequent `lintDebug` and
  `assembleDebug` gate had already passed for this source; lint retained only
  the known non-blocking warnings. Temporary elevated runner logs were removed.

- Local distributed dependency verifier hardening 2026-09-18: commit
  `4c76e266` now captures the complete disposable Redis client response and
  requires it to equal exactly `PONG`; an authentication error containing a
  stray `PONG` can no longer pass through a grep pipeline. A positive
  PostgreSQL/Redis disposable smoke passed, a wrong synthetic Redis password
  was rejected with exit 1. Commit `7044bc8b` locks that exact comparison in
  the Compose security contract; the suite passed `12/12` and all 9 shell
  scripts passed Git Bash `bash -n`. Synthetic containers and the token file
  were removed afterward.

- Local Alertmanager delivery recheck 2026-09-18: after Docker runtime
  recovery, `scripts/verify-alertmanager-delivery.sh` delivered the synthetic
  alert to its loopback webhook receiver successfully. The exact
  Alertmanager container, receiver process, and temporary files were removed
  by the harness; no real destination or secret was used.

- Local distributed topology smoke checkpoint 2026-09-18: commit `a12cc626`
  corrects the proxy overlay's Caddyfile bind path relative to the
  `infra/compose` Compose file and adds a regression assertion. A clean
  disposable PostgreSQL 16 / Redis 7 / Backend / AI / Caddy topology was then
  rebuilt locally: Backend/AI/Caddy reached healthy, direct and edge
  `GET /api/v1/actuator/health` both returned HTTP 200, Flyway reached schema
  version 40, Redis returned `PONG`, and Backend remained published only on
  `127.0.0.1:18082`. The first rerun also caught and fixed a local-only Caddy
  listener fixture mismatch (`:80` inside the container versus host port
  `18080`); production domain configuration is unchanged. Exact disposable
  containers, network, volumes, images, and synthetic token/env files were
  removed after verification. This is local topology evidence only; Neon,
  Upstash, real-domain HTTPS, signed artifacts, backup/restore, and UAT gates
  remain external.

- Local distributed release recheck 2026-09-18: after `a12cc626`, all 9 shell
  scripts under `infra/` and `scripts/` passed Git Bash `bash -n`, and
  `scripts/verify-distributed-release.sh --config-only` passed a full merge of
  the distributed Backend/AI, Caddy proxy, and immutable release overlays with
  synthetic values. The preflight did not start, pull, migrate, or contact a
  provider; signed artifact custody, real secret-manager references, and cloud
  rollout remain external gates.

- Local distributed dependency recheck 2026-09-18: the safe
  `scripts/verify-distributed-dependencies.sh --config-only` path passed with
  synthetic PostgreSQL/Redis references and a synthetic metrics-token file.
  It performed no provider connection or disposable-client smoke; the real
  Neon/Upstash connectivity and latency gate remains external.

- Local monitoring-secret contract recheck 2026-09-18: structural and semantic
  runs of `scripts/validate-monitoring-secrets.sh` passed with synthetic metrics,
  Grafana, and Alertmanager files. The check rejected no input and printed no
  secret value; real secret rotation, destination ownership, retention, and
  long-window sanitized-log evidence remain PLAN-S2-04 external gates.

- Local tracked-secret filename audit 2026-09-18: the repository contains 917
  tracked files; only the safe `.env.example` template and the monitoring-secret
  validator match the narrow secret-risk filename patterns. Local `.env`,
  `.env.prod`, and `.secrets` remain untracked/local-only. This is a filename
  hygiene check only; it does not replace secret rotation, dependency/image
  scanning, or sanitized runtime-log evidence under PLAN-S2-04.

- Local Alertmanager delivery recheck 2026-09-18: the existing
  `scripts/verify-alertmanager-delivery.sh` passed with a synthetic alert,
  bundled Python runtime, and disposable Alertmanager `v0.27.0` container.
  The webhook receiver observed the expected synthetic alert payload and the
  script removed its exact container/temp files. This proves local delivery
  wiring only; real destination ownership, secret rotation, retention, and
  long-window alert-delivery evidence remain PLAN-S2-04 external gates.

- Local PLAN-S1-03 consultation-message query-budget recheck 2026-09-18:
  new `ConsultationMessagePagePerformanceIntegrationTest` populated 205
  synthetic messages and exercised the authenticated v2 page service with a
  page size of 200. H2 returned 200 rows, total 205, totalPages 2, and exactly
  four SQL statements for user lookup, thread authorization, message content,
  and count; no per-row sender queries occurred. Focused coverage passed `1/1`
  and the full backend regression passed `972` tests with zero failures/errors
  and 3 skips. PostgreSQL/staging latency, concurrency, approved SLO, and
  legacy-route rollout evidence remain open.

- Local PLAN-S1-03 patient-booking query-budget recheck 2026-09-18: new
  `PatientBookingPagePerformanceIntegrationTest` populated 205 synthetic
  patient bookings and exercised the authenticated `/bookings/patient/v2`
  service with page size 200. H2 returned 200 rows, total 205, totalPages 2,
  and exactly four SQL statements for user lookup, booking content/count, and
  one batched doctor-verification lookup; response mapping preserved the
  health-profile name without per-row queries. Focused coverage passed `1/1`
  and the full backend regression passed `973` tests with zero failures/errors
  and 3 skips. PostgreSQL/staging latency, concurrency, approved SLO, and
  legacy-route rollout evidence remain open.

- Local PLAN-S1-03 consultation-inbox query-budget recheck 2026-09-18: new
  `ConsultationInboxPagePerformanceIntegrationTest` populated 205 synthetic
  consultation threads and active/completed bookings, then exercised the
  authenticated `/bookings/consultation-inbox/v2` service at page size 200.
  H2 returned 200 rows, total 205, totalPages 2, and exactly four SQL
  statements for user lookup, thread content/count, and batched latest-booking
  lookup; no per-thread mapping queries occurred. Focused coverage passed
  `1/1` and the full backend regression passed `974` tests with zero
  failures/errors and 3 skips. PostgreSQL/staging latency, concurrency,
  approved SLO, and legacy-route rollout evidence remain open.

- Local PLAN-S1-03 available-doctor query-budget recheck 2026-09-18: new
  `AvailableDoctorPagePerformanceIntegrationTest` populated 205 synthetic
  approved active doctors and exercised the available-doctors page service at
  page size 200. H2 returned 200 rows, total 205, totalPages 2, and exactly
  two SQL statements for the entity-graph content query and count; response
  mapping preserved specialty without per-row user queries. Focused coverage
  passed `1/1` and the full backend regression passed `975` tests with zero
  failures/errors and 3 skips. PostgreSQL/staging latency, concurrency,
  approved SLO, and legacy-route rollout evidence remain open.

- Local PLAN-S1-03 doctor-booking query-budget recheck 2026-09-18: new
  `DoctorBookingPagePerformanceIntegrationTest` populated 205 synthetic
  completed bookings for an approved doctor and exercised the authenticated
  `/bookings/doctor/v2` service at page size 200. H2 returned 200 rows, total
  205, totalPages 2, and at most five SQL statements for user lookup, approval
  guard, booking content/count, and the batched doctor-verification lookup;
  response mapping preserved specialty and health-profile name without
  per-row queries. Focused coverage passed `1/1` and the full backend
  regression passed `976` tests with zero failures/errors and 3 skips.
  PostgreSQL/staging latency, concurrency, approved SLO, and legacy-route
  rollout evidence remain open.

- Local Android release-adjacent recheck 2026-09-18: from the current source,
  `testDebugUnitTest` passed `358/358` with zero failures/errors/skips,
  `lintDebug` reported zero errors and 54 warnings, and `assembleDebug`
  completed successfully. No Android source change was made by this recheck;
  device/UAT, signed release custody, and runtime staging evidence remain
  external gates.

- Local AI service contract recheck 2026-09-18: the complete unittest suite
  passed `53/53` using the pinned `apps/ai/requirements.txt` dependencies in
  an exact temporary target outside the repository. No provider credential or
  secret was used; the temporary target was removed afterward. Live provider,
  container-runtime, and deployment evidence remain external release gates.

- Local PLAN-S1-03 query-budget recheck 2026-09-18: focused H2 integration
  performance tests for community post pages, post-comment pages, governance
  audit pagination, and family-profile pagination passed `4/4` with zero
  failures/errors/skips. This revalidates bounded content/count query behavior
  on synthetic data; PostgreSQL/staging latency, approved SLO, and legacy-route
  rollout evidence remain open.

- Local PLAN-S1-03 PostgreSQL query-budget recheck 2026-09-18: the same four
  focused integration tests passed `4/4` against disposable PostgreSQL 16.15
  with 205-row synthetic fixtures, zero failures/errors/skips, and the exact
  disposable container/volume removed afterward. The first attempt exposed a
  host-only `Asia/Saigon` JDBC timezone incompatibility; rerun with process-only
  JVM timezone `UTC` passed without source changes. This strengthens local
  PostgreSQL query-count evidence but does not close staging/Neon latency,
  concurrency, approved SLO, or legacy-route rollout gates.

- Local PLAN-S1-03 portability/order fix 2026-09-18: `pom.xml` now fixes
  Surefire fork timezone to UTC so PostgreSQL tests do not depend on host
  timezone aliases, and the governance recent-window query now orders by
  `createdAt DESC, id DESC` to make equal-timestamp results deterministic.
  Focused governance coverage passed `1/1`, full backend regression passed
  `971` tests with zero failures/errors and 3 skips, and the PostgreSQL
  performance batch passed `4/4` after both changes. Staging/Neon latency,
  concurrency, approved SLO, and legacy-route rollout remain external gates.

- Local backup/release contract recheck 2026-09-18: with the bundled Python
  runtime, seven focused suites passed `27/27`: Azure Blob backup/fetch (2/2
  each), metrics exporter (2/2), restore (3/3), systemd backup (3/3), Compose
  security (12/12), and distributed rollback (3/3). This validates source
  contracts only; off-host upload, scheduled execution, representative restore,
  signed artifact custody, and live rollback remain external gates.

- Full backend regression recheck 2026-09-18: current HEAD `a12cc626`
  passed `apps/backend/.\mvnw.cmd test -DskipITs` with 971 tests, zero
  failures/errors, and 3 existing skips. This revalidates stabilization source
  after the distributed rollback/backup release batches; it does not close
  cloud topology, signed-artifact, owner-decision, or device/UAT gates.

- Local distributed rollback checkpoint 2026-09-18: commit `e8c828ae` extends
  `infra/release/rollback-distributed.sh` to require and validate an immutable
  `ROLLBACK_PROXY_IMAGE`, merge the Caddy proxy/release overlays, and replace
  Backend, AI, and proxy together with `--no-build --pull never --wait`. The
  proxy digest is exported before Compose config validation; a review found
  and fixed that ordering issue before acceptance. Rollback contract passed
  3/3 and a disposable PostgreSQL Flyway V40 preflight passed. No application
  service or image was started/pulled; signed artifact selection and real
  rollback approval remain external gates.

- Local backup off-host adapter checkpoint 2026-09-18: commit `2e4a11a5`
  extends `infra/backup/backup.sh` to upload already-encrypted PostgreSQL and
  media archives to an Azure Blob container through AzCopy managed identity,
  using a file-backed HTTPS container URL with SAS/query strings rejected.
  `fetch-azure-blob-backup.sh` explicitly fetches one timestamped encrypted
  backup, verifies `SHA256SUMS`, and leaves decryption/destructive restore to
  `restore.sh`. The systemd unit now requires the Blob secondary target for
  the approved Azure topology; `.env.example` contains placeholders only.
  Blob backup/fetch contracts passed 2/2 each, systemd 3/3, restore 3/3,
  metrics 2/2, release contracts 12/12 plus rollback 3/3, and all backup
  shell syntax checks passed. No Azure endpoint was contacted; managed
  identity role assignment, Blob lifecycle/retention, upload, and restore
  evidence remain external gates.

- Local distributed-release preflight checkpoint 2026-09-18: commit
  `1672a972` adds `scripts/verify-distributed-release.sh`, a config-only
  validator that merges the distributed Backend/AI Compose files, the Caddy
  proxy overlay, and both immutable release overrides. It requires external
  state references, TLS/domain inputs, file-backed metrics-token presence, and
  immutable Backend/AI/proxy image digests without printing their values. The
  contract suite passed 12/12, Bash syntax passed, and a synthetic full-merge
  run returned `Distributed release config preflight passed`. It never starts,
  stops, pulls, or migrates a service; provider connectivity and cloud rollout
  remain separate gates.

- Local distributed-edge checkpoint 2026-09-18: commit `f79f5be5` adds the
  Caddy edge overlay at `infra/compose/docker-compose.proxy.yml`, a release
  override requiring an immutable proxy image digest, and a variable-only
  `infra/proxy/Caddyfile`. The overlay publishes only the proxy on host ports
  80/443, keeps Backend loopback-only, waits for backend health, and stores
  Caddy state in named volumes. Compose security coverage passed 11/11,
  merged distributed/release config passed with synthetic values, Caddy
  validation passed, and an HTTP smoke routed a synthetic upstream response
  through Caddy. Exact containers, network, temporary token, and Caddy image
  were removed. DNS, certificate issuance, firewall rules, and real-domain
  HTTPS evidence remain cloud gates.

- Local application-image build checkpoint 2026-09-18: the production
  `apps/backend/Dockerfile` and `apps/ai/Dockerfile` both built successfully
  with disposable tags after the earlier Maven dependency-resolution stall.
  The backend metadata confirmed the distroless Java 17 runtime and numeric
  non-root user `65532:65532`; the AI image confirmed the non-root `medicare`
  user. The exact tags were removed after inspection. This closes only the
  local reproducible build gate; registry push, signing/provenance, immutable
  digest custody, and promotion remain external release gates.

- Local rollback-preflight checkpoint 2026-09-18: commit `ce00c26a` adds
  `infra/release/rollback-distributed.sh` for the approved external-state
  topology. It validates immutable Backend/AI digests, explicit rollback
  confirmation, external PostgreSQL JDBC configuration, merged distributed
  Compose config, and current Flyway version before any application change.
  The read-only `--preflight-only` mode passed the rollback contract suite
  3/3 and a real disposable PostgreSQL V40 fixture. No image was pulled or
  application service started; cloud rollback and artifact custody remain
  open.

- Local runtime checkpoint 2026-09-18 - PostgreSQL TEXT mapping audit:
  commit `076ca85e` removes the OID-oriented `@Lob` mapping from the remaining
  9 TEXT-backed fields across 6 entities (`ArticleComment`, `GroupPost`,
  `GroupPostComment`, `GroupCreationRequest`, `GroupCreationAuditLog`, and
  `DoctorVerification`) and adds `PostgresTextMappingContractTest`.
  Focused mapping/article/community coverage passed 22/22; the latest full
  backend regression passed 966/966 with zero failures/errors and 3 existing
  skips. Rebuilt disposable PostgreSQL representative load returned 205
  articles across 7 pages, with 50/50 v2 HTTP 200 responses at p95 74.02 ms
  and 10/10 legacy HTTP 200 responses at p95 139.34 ms. Exact disposable
  resources and synthetic token material were removed. This is local evidence
  only; a full backend source inventory now finds no remaining `@Lob` mapping;
  staging/production SLO and release-owner sign-off remain open.

- Architecture decision checkpoint 2026-09-18 - cost-constrained distributed
  staging: operator approved Azure VM in Southeast Asia for Backend, AI, HTTPS
  reverse proxy, and persistent media; Neon for PostgreSQL; Upstash for Redis;
  and Azure Blob Storage for encrypted off-host backups. Local Docker Compose
  remains the first development and contract-verification environment. Cloud
  deployment is required only for real-topology latency, external backup/
  restore, immutable-image rollback, and device/UAT evidence. No provider
  credential or secret value is recorded here.

- Local deployment-contract checkpoint 2026-09-18 - distributed external state:
  commit `45c4ea9d` adds `infra/compose/docker-compose.distributed.yml` for
  Backend/AI only, requiring external PostgreSQL and Redis references, Redis
  username/TLS settings, loopback-only backend binding, and no public
  PostgreSQL/Redis ports. The release override validated with synthetic
  immutable image digests; the compose security contract passed 8/8 and the
  full backend regression passed 966/966 with zero failures/errors and 3
  skips. No cloud resource or real credential was used. Provider connection,
  migration, backup, rollback, and UAT evidence remain cloud gates.

- Local dependency-preflight checkpoint 2026-09-18: commit `67c93b42` adds
  `scripts/verify-distributed-dependencies.sh` with a safe `--config-only`
  mode and a dependency-smoke mode that runs one PostgreSQL `SELECT 1` and
  one Redis `PING` through disposable official client containers. The contract
  suite passed 10/10; the real local disposable PostgreSQL/Redis smoke passed.
  Synthetic credentials and containers were removed. No cloud provider was
  contacted; Neon/Upstash migration and latency evidence remain pending.

- Local distributed migration checkpoint 2026-09-18: the current distributed
  Compose application tier booted against disposable PostgreSQL 16 and Redis 7
  dependencies and reached backend health `healthy`; Flyway reported schema
  version `40`. An initial attempt failed closed on the intended JWT minimum
  key-size rule because its synthetic value was only 232 bits; the corrected
  rerun passed with a synthetic key at least 256 bits. Exact containers,
  network, volume, images, and synthetic token file were removed. This proves
  local migration/config compatibility only, not Neon/Upstash or cloud SLO.

- Local deployment-template checkpoint 2026-09-18: commit `2a683e50` adds
  `infra/compose/distributed.env.example` with external PostgreSQL/Redis and
  secret-manager placeholders only; no populated credentials are present.
  The compose security contract passed 9/9 after the template addition. Cloud
  provider compatibility, backup, rollback, and UAT evidence remain pending.

- Local recheck checkpoint 2026-09-18 - Docker runtime availability:
  the non-elevated shell's `docker version` reported client `29.7.2` but no
  server and could not connect to `npipe:////./pipe/docker_engine`; an
  elevated read-only recheck later reported server `29.7.2`, so this records
  the original shell-context limitation only. No gate was marked passed from
  the original check.

- Local runtime checkpoint 2026-09-18 - PostgreSQL Article TEXT mapping and
  representative load: the first 205-row disposable article benchmark found
  HTTP 500 from `/articles/v2` because `Article.content` used `@Lob` against
  the existing PostgreSQL `TEXT` column; the driver reported `Bad value for
  type long` for synthetic content. Commit `64e69798` removes the OID-oriented
  mapping, keeps explicit `TEXT`, and adds a contract regression. After rebuild,
  the same fixture returned `totalElements=205`, `totalPages=7`, 30 rows on
  page zero, 25 rows on the final page with `last=true`, and 50/50 v2 HTTP 200
  responses at p95 74.02 ms. Ten legacy `/articles` samples returned 200 at
  p95 139.34 ms. Focused backend coverage passed 21/21 and the latest full
  backend regression passed 965/965 with zero failures/errors and 3 existing
  skips. Exact synthetic resources, images, and token material were removed
  afterward. This is local representative-data evidence only; staging/production
  SLO sign-off remains open.

- Local runtime checkpoint 2026-09-18 - disposable Docker auth/route smoke:
  after the elevated Docker check succeeded, a project- and volume-isolated
  stack was built from current source and reached healthy PostgreSQL, Redis,
  AI, and backend status. Synthetic register/login/me/refresh/logout/replay
  checks returned the expected `201/200/200/200/200/400` sequence; protected
  v2 returned `401` without auth, governance v2 returned `401` without auth,
  and authenticated legacy `/groups` returned `404` while unauthenticated
  `/groups` returned `401`. Disposable image IDs were backend
  `sha256:ed735cfa50109fb57e96c4489f4033d1de3ff7c9918c28037ec4d4ed7757a656`
  and AI `sha256:a680a8f4423fbe163b61c2796b6e5a2c2042ee9144f14b4de3f7bf0fd049bd9e`.
  Exact containers, network, volumes, disposable images, and synthetic token
  material were removed after the run. This is bounded local runtime evidence
  only; approved staging load/SLO and owner compatibility gates remain open.

- Local recheck checkpoint 2026-09-18 - release infrastructure contracts:
  the five repository contract suites were rerun with the bundled Python
  runtime and passed 16/16: Compose security 6/6, rollback 2/2, systemd
  backup 3/3, restore 3/3, and metrics exporter 2/2. This recheck is static
  contract evidence only; Docker runtime, off-host backup/scheduling, signed
  artifact custody, and staging operation remain open.

- Local recheck checkpoint 2026-09-18 - AI service contracts:
  the pinned `apps/ai/requirements.txt` was installed into an exact temporary
  target outside the repository and the complete AI unittest suite passed
  `53/53`. The temporary dependency target was removed afterward; no provider
  credential or secret was used. Live provider/vendor smoke and deployment
  evidence remain external release gates.

- Local audit checkpoint 2026-09-18 - active Android v2 rollout inventory:
  source review confirms the active Android community, booking/consultation,
  health-history, family, and admin read flows use their available paged v2
  contracts, including group governance audit logs. The old `SocialApi`
  `/groups` and `/posts` declarations are compiled but not wired into active
  navigation/DI. No silent cap or unapproved compatibility change was
  introduced. The next action is owner decision plus representative
  staging/runtime evidence under PLAN-S1-03.

- Local checkpoint 2026-09-18 - community governance audit-log pagination:
  backend commit `24ea6da4` adds the additive
  `/communities/{id}/governance-audit-logs/v2` contract with deterministic
  `createdAt DESC, id DESC` ordering, an explicit count query, and the existing
  host/admin authorization guard. The Android community repository now consumes
  all pages through a bounded adapter while preserving the existing list
  contract; the legacy route remains declared for compatibility. Focused
  backend community coverage passed 20/20 and the latest full backend
  regression passed 964/964 with zero failures/errors and 3 pre-existing
  skips; focused Android coverage passed 24/24; full Android
  `testDebugUnitTest` passed `358/358` with zero failures/errors/skips,
  `lintDebug` reported 0 errors and 54 non-blocking warnings, and
  `assembleDebug` passed. Representative staging/runtime,
  device/UAT, and legacy compatibility/deprecation decisions remain open under
  PLAN-S1-03.

- Local checkpoint 2026-09-18 - Android doctor-verification pagination:
  the active admin eKYC flow now consumes all pages from
  `/admin/doctor-verifications/pending/v2` and
  `/admin/doctor-verifications/doctors/v2` through a bounded repository
  adapter, preserving the existing list and mutation contracts. Focused
  eKYC/admin coverage verified multi-page pending ordering; full Android
  `testDebugUnitTest` passed `358/358` with zero failures/errors/skips,
  `lintDebug` reported 0 errors and 54 non-blocking warnings, and
  `assembleDebug` passed. Commit `988b5a3d` contains this bounded batch.
  Active Android v2 read rollouts are complete for this scope; representative
  staging evidence and external owner gates remain open under PLAN-S1-03.

- Local checkpoint 2026-09-18 - Android admin audit-log pagination:
  the active admin user-management audit-log flow now consumes all pages from
  `/admin/user-audit-logs/v2` through a bounded repository adapter while
  preserving the existing `List<AdminUserAuditLogItem>` UI contract. Focused
  admin coverage verified multi-page ordering; full Android
  `testDebugUnitTest` passed `357/357` with zero failures/errors/skips,
  `lintDebug` reported 0 errors and 54 non-blocking warnings, and
  `assembleDebug` passed. Commit `1ec782fa` contains this bounded batch.
  Active Android v2 read rollouts are complete for this scope; representative
  staging evidence and external owner gates remain open under PLAN-S1-03.

- Local checkpoint 2026-09-18 - Android admin moderation-report pagination:
  the active admin report `PagingSource` now consumes `/admin/reports/v2`
  metadata, preserves report-list behavior, and uses `last=true` for page
  termination. Focused admin suites passed; full Android
  `testDebugUnitTest` passed `356/356` with zero failures/errors/skips,
  `lintDebug` reported 0 errors and 54 non-blocking warnings, and
  `assembleDebug` passed. Commit `6f08ce6c` contains this bounded batch.
  Active Android v2 read rollouts are complete for this scope; representative
  staging evidence and external owner gates remain open under PLAN-S1-03.

- Local checkpoint 2026-09-18 - Android growth records/chart pagination:
  `UserMedicalViewModel` now consumes all pages for growth records and the
  `/growth-chart/v2` contract before updating the existing profile UI state.
  Record/chart ordering, stale-request handling, and safe error mapping remain
  intact. Focused profile/growth coverage passed; full Android
  `testDebugUnitTest` passed `356/356` with zero failures/errors/skips,
  `lintDebug` reported 0 errors and 54 non-blocking warnings, and
  `assembleDebug` passed. Commit `8729657b` contains this bounded batch.
  Remaining client v2 rollouts and representative staging evidence remain
  open under PLAN-S1-03.

- Local checkpoint 2026-09-18 - Android multi-family selector pagination:
  `FamilyRepository.getMyFamilyList` now consumes `/families/my-list/v2` until
  `last=true`, preserves family ID validation and the existing list contract,
  and shares the bounded page guard with invitation reads. Focused family,
  dashboard, and concrete repository regressions passed; full Android
  `testDebugUnitTest` passed `355/355` with zero failures/errors/skips,
  `lintDebug` reported 0 errors and 54 non-blocking warnings, and
  `assembleDebug` passed. Commit `fdffb42b` contains this bounded batch.
  Remaining client v2 rollouts and representative staging evidence remain
  open under PLAN-S1-03.

- Local checkpoint 2026-09-18 - Android family-invitation pagination:
  `FamilyRepository` now consumes `/invitations/received/v2` and
  `/invitations/sent/v2` through every page until `last=true`, preserving the
  existing `Result<List<FamilyInvitationItem>>` contract. Concrete repository
  pagination coverage and family/dashboard regressions passed; full Android
  `testDebugUnitTest` passed `355/355` with zero failures/errors/skips,
  `lintDebug` reported 0 errors and 54 non-blocking warnings, and
  `assembleDebug` passed. Commit `7db13469` contains this bounded batch.
  Remaining client v2 rollouts and representative staging evidence remain
  open under PLAN-S1-03.

- Local checkpoint 2026-09-18 - Android cabinet-medicine pagination:
  the active cabinet loader now reads `/cabinets/{id}/medicines/v2` with the
  `all` status and consumes every page until `last=true`, preserving the
  existing `CabinetState` and UI filter/mutation contract. Focused medical
  coverage passed; full Android `testDebugUnitTest` passed `354/354` with zero
  failures/errors/skips, `lintDebug` reported 0 errors and 54 non-blocking
  warnings, and `assembleDebug` passed. Commit `de29dfc5` contains this
  bounded batch. Remaining client v2 rollouts and representative staging
  evidence remain open under PLAN-S1-03.

- Local checkpoint 2026-09-18 - Android appointment-history pagination:
  the active appointment flow now consumes `/health-profiles/{id}/appointments/v2`
  until `last=true` before splitting records into upcoming/history, preserving
  the existing UI ordering and filtering contract. Focused appointment coverage
  passed; full Android `testDebugUnitTest` passed `353/353` with zero
  failures/errors/skips, `lintDebug` reported 0 errors and 54 non-blocking
  warnings, and `assembleDebug` passed. Commit `be0ececd` contains this
  bounded batch. Remaining client v2 rollouts and representative staging
  evidence remain open under PLAN-S1-03.

- Local checkpoint 2026-09-18 - Android vaccination-history pagination:
  `VaccinationViewModel` now consumes `/health-profiles/{id}/vaccinations/v2`
  pages until `last=true`, preserves stable record order, stops stale profile
  loads, and fails closed on malformed page metadata. Focused vaccination
  coverage passed 15/15, including 51-record multi-page and malformed-response
  cases; full Android `testDebugUnitTest` passed `352/352` with zero
  failures/errors/skips, `lintDebug` reported 0 errors and 54 non-blocking
  warnings, and `assembleDebug` passed. Commit `67fea3e3` contains this
  bounded batch. Further client migrations and representative staging evidence
  remain open under PLAN-S1-03.

- Local checkpoint 2026-09-18 - Android community content pagination:
  active group post, article, article-comment, group-post-comment, and group
  member wrappers now consume their paged contracts until `last=true`, while
  preserving the existing list/result contracts. Focused community pagination
  tests passed; full Android `testDebugUnitTest` passed `350/350` with zero
  failures/errors/skips, `lintDebug` reported 0 errors and 54 non-blocking
  warnings, and `assembleDebug` passed. Commit `beec7928` contains this
  bounded batch. Governance audit logs remain unpaged because no v2 contract
  exists; the owner decision and representative staging evidence remain open
  under PLAN-S1-03.

- Local checkpoint 2026-09-18 - Android group-request pagination:
  active doctor/admin group-request wrappers now use
  `/group-requests/v2/mine` and `/admin/group-requests/v2`, consume every page
  until `last=true`, and preserve the existing `List`/UI contract. Legacy
  Retrofit declarations remain only for compatibility; active Android
  repository calls no longer use the unbounded group-request methods. Focused
  admin/community regression tests passed, and full Android
  `testDebugUnitTest` passed `347/347` with zero failures/errors/skips,
  `lintDebug` reported 0 errors and 54 non-blocking warnings, and
  `assembleDebug` passed. Commit `ddfcf61b` contains this bounded batch.

- Local checkpoint 2026-09-18 - Android community repository pagination:
  active admin group discovery and compatibility wrappers now use the existing
  paged `/communities/v2/discover` and `/communities/v2/my` contracts, consume
  every page until `last=true`, and fail closed on malformed pagination. Legacy
  Retrofit declarations remain for compatibility only; no active repository
  call uses the unbounded group-list methods. Community repository pagination
  and admin regression tests passed; the latest full Android
  `testDebugUnitTest` passed `347/347` with zero failures/errors/skips,
  `lintDebug` reported 0 errors and 54 non-blocking warnings, and
  `assembleDebug` passed. Commit `a1648e7` contains this bounded batch.

- Local checkpoint 2026-09-18 - Android booking/consultation pagination rollout:
  active booking repository paths now use `/bookings/doctors/v2`,
  `/bookings/doctor/v2`, and `/bookings/patient/v2`; the list-returning ports
  consume every page until `last=true` with an invalid-response/page-count
  guard. Consultation messages now consume all `/messages/v2` pages in stable
  order. The consultation inbox exposes page state and loads the next page at
  the end of the grouped list, de-duplicating thread IDs. Legacy Retrofit
  declarations remain only for compatibility and no active repository call
  reaches them. Focused pagination tests passed `5/5` for the repository and
  `1/1` for the inbox; full Android `testDebugUnitTest` passed `346/346` with
  zero failures/errors/skips, `lintDebug` reported 0 errors and 54
  non-blocking warnings, and `assembleDebug` passed. Commit `831f92fc`
  contains this bounded batch. Backend legacy contracts and owner-approved
  compatibility/deprecation decisions remain open under PLAN-S1-03.

- Local checkpoint 2026-09-18 - Android group-directory pagination rollout:
  the active `feature.community` group directory now reads
  `/communities/v2/my` and `/communities/v2/discover`, requests 30 records per
  page, appends pages as the list nears its end, and de-duplicates by group ID.
  Refresh/search resets pagination; legacy API declarations remain for
  compatibility but are no longer used by this active directory. Focused
  directory tests passed `3/3`; full Android `testDebugUnitTest` passed `340/340`
  with zero failures/errors/skips, `lintDebug` reported 0 errors and 54
  non-blocking warnings, and `assembleDebug` passed. Commit `48552066` contains
  only this Android source/test batch. Backend legacy list contracts and the
  owner-approved compatibility/deprecation decision remain open under
  PLAN-S1-03; no silent top-N cap was introduced.

- Local audit checkpoint 2026-09-18 - legacy list cost boundary:
  independent source review confirmed that legacy community group lists,
  booking histories/doctor lists, consultation inbox, and consultation-message
  list reads materialize full authorized lists, while their `/v2` counterparts
  already use bounded `Pageable` queries. No silent top-N cap was added because
  the current compatibility contract must not hide authorized records. Closing
  this costly-operation gate requires an owner-approved deprecation/rollout or
  an explicitly versioned failure/limit contract, plus representative staging
  evidence; this remains open under PLAN-S1-03.

- Operator decision packet refinement 2026-09-18 - S1-03 legacy inventory:
  affected reads are `GET /communities`, `/communities/my`,
  `/communities/discover`, `/bookings/doctors`, `/bookings/doctor`,
  `/bookings/patient`, `/bookings/consultation-inbox`, and
  `/consultations/threads/{threadId}/messages`; the orphan Android `SocialApi`
  additionally declares `/groups` and `/posts` feed routes. The owner must
  choose an approved cost budget, a staged `/v2` client rollout, or an
  explicitly versioned limit/failure contract before behavior changes. Silent
  truncation remains prohibited.

- Local checkpoint 2026-09-18 - backend auth response invariant:
  `AuthServiceImpl.buildAuthResponse` now fails closed when either generated
  access or refresh token is null/blank, before profile lookup or response
  construction. Focused auth/security tests passed `58/58`; full backend
  regression passed `969` tests with zero failures/errors and `3` skipped. The
  batch contains only the backend guard and its tests; no token values were
  logged or included in evidence.

- Local checkpoint 2026-09-18 - Android auth token persistence guard:
  login, Google login, and register now reject an `AuthResponse` whose access
  or refresh token is blank before clearing or writing the local session. The
  shared `hasUsableTokens()` invariant has focused coverage; full Android
  `testDebugUnitTest` passed `339/339`, `lintDebug` and `assembleDebug` passed,
  and commit `5d18a251` contains only the auth source/test batch. No token
  values were logged or included in the evidence.

- Local checkpoint 2026-09-18 - PLAN-S1-03 legacy social reachability audit:
  active Android navigation and DI use `feature.community` and the
  `/communities` contract. The older `feature.social` module remains compiled
  and tested but has no active navigation/wiring; its only declared
  `SocialApi` still references unmapped `/groups` and `/posts` routes. Backend
  probes for those legacy feed routes remain safe 404s. No alias or migration
  was added; owner decision is still required to retain, deprecate, or replace
  that contract. This is local compatibility evidence, not a release sign-off.

- Local checkpoint 2026-09-18 - Android auth header boundary hardening:
  `AuthInterceptor` now matches excluded routes by complete path segment
  rather than raw prefix, preventing near-miss paths such as `/authentic` or
  `/families/my-listing` from being treated as public. Four boundary cases
  were added to `AuthInterceptorTest`; Android `testDebugUnitTest` passed
  `338/338`, `lintDebug` and `assembleDebug` passed, and commit `ccb9bf2b`
  contains only the source/test batch. Existing route exclusions and active
  family-scoped behavior remain unchanged.

- Local checkpoint 2026-09-18 - Android auth/session regression:
  `apps/android-legacy/gradlew.bat testDebugUnitTest` completed successfully
  with `337` tests, zero failures/errors/skips. This revalidates the current
  `SecureSessionManager`, `TokenRefreshCoordinator`, and `AuthInterceptor`
  client contracts after the auth review; device/UAT evidence remains external.

- Local checkpoint 2026-09-18 - full backend regression on current HEAD:
  `apps/backend/.\mvnw.cmd test -DskipITs` passed `967` tests with zero
  failures/errors and `3` skipped. This confirms the stabilization source
  remains regression-clean after the release-harness commits; it does not
  substitute for staging, production, device, or UAT evidence.

- Local checkpoint 2026-09-18 - external operator input contract:
  `PROJECT_HANDOFF.md` now defines the bounded handoff needed for the remaining
  staging/load, off-host backup, rollback, secret-rotation/alert, and device/UAT
  gates. It requests only topology, artifact/schema digests, secret-manager
  references, device/fixture metadata, owner decisions, and bounded results;
  secret values, private keys, access tokens, production credentials, and
  patient data remain forbidden. No gate is marked complete by this packet.

- Local checkpoint 2026-09-18 - backup RPO/cadence decision gap:
  independent review confirmed that the pre-remediation timer scheduled one
  daily run with `RandomizedDelaySec=15m`, while `restore.sh` defaults to
  `MAX_RPO_SECONDS=900`; a normal scheduled archive could exceed the RPO.
  This was remediated locally by scheduling every 15 minutes with no jitter and
  one-second accuracy. Operator approval of capacity/retention and scheduled
  execution remains required; PITR/two-tier or a larger-RPO alternative may be
  selected explicitly, but no RPO default is silently changed.

- Local checkpoint 2026-09-18 - backup cadence remediation:
  `infra/backup/medicare-backup.timer` now uses a 15-minute `OnCalendar`,
  `AccuracySec=1s`, and no randomized delay to align scheduled execution with
  the existing 900-second restore RPO contract. The focused Compose security,
  rollback, systemd-backup, restore, and metrics-exporter suite passed 16/16;
  all backup/release/monitoring shell scripts passed `bash -n`, and
  `git diff --check` passed. Commit `f8307993` contains only the timer and its
  contract test. Production capacity, scheduled-run evidence, off-host copies,
  and representative restore remain external gates.

- Local checkpoint 2026-09-18 - Alertmanager synthetic delivery:
  `scripts/verify-alertmanager-delivery.sh` passed with Alertmanager
  `v0.27.0`, a disposable bridge-network container, and a loopback-only
  synthetic webhook receiver; the delivered payload contained the expected
  synthetic alert name. The exact container and temporary files were removed.
  The harness now accepts `PYTHON_BIN` and handles Git Bash/Docker Desktop
  path and host routing without exposing an endpoint externally. This closes
  only local delivery wiring; current-secret rotation, approved destination,
  retention, production delivery/recovery, and owner sign-off remain open.
  Commit `0b69eb10` contains the portability change; follow-up commit
  `49826090` adds fail-fast readiness diagnostics. The current revalidation
  passed all 16 infra contract tests and all five release/backup/monitoring
  scripts passed `bash -n`.

- Local checkpoint 2026-09-18 - release-gate contract rerun:
  after the bounded infra audit, the focused Compose security, rollback,
  systemd-backup, restore, and metrics-exporter suite passed 16/16 with the
  correct `infra/backup` module path. This confirms the existing contracts but
  does not replace scheduled-run, external-topology, or secret-manager gates;
  the RPO/cadence mismatch itself is addressed by the later `f8307993`
  remediation checkpoint above.

- Local checkpoint 2026-09-18 - PLAN-S1-03 representative community/booking
  load batch: a disposable PostgreSQL 16/Redis 7/backend fixture contained
  208 community rows and 211 patient-booking rows, including 205 synthetic
  rows per domain. At throttle 10, 50/50 requests returned HTTP 200 for each
  v2 endpoint; p95 was 68.37 ms for `/communities/v2` and 61.34 ms for
  `/bookings/patient/v2`. The same fixture measured legacy `/communities` at
  88.27 ms p95 and `/bookings/patient` at 76.74 ms p95, also 50/50 HTTP 200.
  The exact containers/network and harness were removed afterward. This is
  local-topology evidence, not approved staging/production soak or SLO signoff.

- Local checkpoint 2026-09-18 - monitoring secret preflight:
  `scripts/validate-monitoring-secrets.sh` passed with three disposable
  synthetic files, including a valid HTTPS webhook URL. File contents were not
  printed and the synthetic directory was removed afterward. This verifies the
  local placeholder/format preflight only; production secret rotation and
  delivery remain external gates. This checklist remains local-only.

- Local checkpoint 2026-09-18 - AUDIT-OBS-001 runtime log-sink verification:
  a disposable backend exercised health, anonymous/authenticated metrics and a
  protected unmapped route; statuses were `200`, `401`, `200`, and authenticated
  `404`. The resulting container log scan found zero raw secret,
  authorization/token/password, health/chat-content, stack-trace or `caused by`
  pattern lines. No log content was printed; the synthetic fixture was removed.
  This verifies the bounded runtime sanitization gate; centralized retention,
  alert delivery and longer production traffic review remain separate.

- Local checkpoint 2026-09-18 - AI boundary regression refresh:
  `apps/ai` tests ran with the exact pinned requirements (`fastapi` 0.141.1,
  `uvicorn` 0.52.1, `pydantic` 2.13.4) in a disposable dependency target and
  passed 53/53. Auth, chat/OCR/voice contracts, provider request handling and
  input limits were covered without provider credentials; the dependency target
  was removed afterward. This checklist remains local-only.

- Local checkpoint 2026-09-18 - release contract regression refresh:
  bundled Python reran Compose security (6/6), rollback (2/2), systemd backup
  (3/3), restore (3/3), and metrics exporter (2/2) contracts: 16/16 passed.
  No secret contents were read or printed; this remains contract evidence and
  does not close approved staging/production operations. This checklist remains
  local-only.

- Local checkpoint 2026-09-18 - clean PostgreSQL/Flyway deployment:
  the current backend image applied the disposable PostgreSQL 16 schema through
  Flyway version `40`; all `38` recorded migrations succeeded and the backend
  actuator health endpoint returned HTTP 200. The PostgreSQL/Redis/backend
  fixture used synthetic settings only and was fully removed. This closes the
  local live-Flyway application evidence for the referenced schema gates; it
  does not replace approved staging rollback or production data replay.

- Local checkpoint 2026-09-18 - AUDIT-GROUP-003 slow-mode runtime:
  two disposable backend nodes sharing one Redis instance returned 201 for the
  first member post and 429 for the next post through the other node. After a
  Redis restart within the five-second slow-mode TTL, the next post remained
  429. Synthetic accounts/group/posts and all exact disposable resources were
  removed. The bounded multi-node/restart gate is verified; production topology
  and device/UAT remain separate. This checklist remains local-only.

- Local checkpoint 2026-09-18 - legacy contract decision audit: the current
  decision log requires preserving existing APIs unless a versioned change is
  explicitly approved. Because `feature.social` is not on an active navigation
  path and its `/groups`/`/posts` contract is unmapped, no compatibility alias
  or speculative migration is authorized by the repository state. Owner choice
  is required before changing this contract; this checklist remains local-only.

- Local checkpoint 2026-09-18 - remaining external gate availability:
  no `.env.staging` file or rollback image/schema inputs are present in the
  workspace, `BACKUP_SECONDARY_ROOT` is unset, and no online Android device
  or emulator AVD is available. The Android SDK contains `adb.exe`, but
  `emulator.exe` is absent and `adb devices` reports zero online devices.
  The metrics secret file was detected by filename only and was not read.
  Therefore staging soak/rollback, approved off-host backup scheduling/restore,
  and Android device/UAT cannot be executed from the current host without
  operator-provided external state; no secret value was inspected. This
  checklist remains local-only.

- Local checkpoint 2026-09-18 - TASK-023C bounded abuse-control regression:
  focused backend tests for auth rate limits, Redis atomic counters, AI chat/OCR
  quotas, media-upload limits, community cooldowns, and 429 error mapping passed
  139 tests with 0 failures, 0 errors, and 2 pre-existing skipped media cases.
  A disposable PostgreSQL/Redis/backend HTTP fixture then verified source-level
  register limiting as `201,201,201,201,201,429` and same-subject login limiting
  as `401,401,401,401,401,429`. The fixture used synthetic payloads only and
  was fully removed. This checklist remains local-only.

- Local checkpoint 2026-09-18 - realtime and observability contract regression:
  focused backend tests for JWT STOMP authorization/destination guards,
  consultation/family/group chat failure contracts, actuator health/metrics
  authentication, request correlation, and notification service passed 38/38
  with zero failures, errors, or skips. Device reconnect, network recovery,
  alert delivery, and UAT evidence remain separate external gates. This
  checklist remains local-only.

- Local checkpoint 2026-09-18 - Android auth header path-matrix coverage:
  `AuthInterceptor` policy is now exposed as a small internal pure function
  without changing behavior. `AuthInterceptorTest` covers excluded auth,
  media, article/community/social, admin, and family-join/list routes plus
  representative family-scoped health, appointment, and dashboard routes.
  Full `testDebugUnitTest` passed 337/337 with zero failures/errors/skips;
  `lintDebug` and `assembleDebug` passed. Commit `7d1f6368` contains only the
  bounded source/test batch. Device/UAT and SecureSessionManager persistence
  evidence remain open. This checklist remains local-only.

- Local checkpoint 2026-09-18 - Android signing configuration-cache hardening:
  `apps/android-legacy/gradle.properties` now disables configuration cache by
  default because signing credentials are supplied during configuration.
  With a synthetic keystore outside the repository and explicit
  `--no-configuration-cache`, `assembleRelease` passed 54/54 tasks and
  `apksigner` verified APK v2 with one signer. A rerun of
  `testDebugUnitTest` passed 335/335 with zero failures/errors/skips;
  `lintDebug` and `assembleDebug` also passed. The synthetic keystore/APK were
  removed and no configuration-cache directory remains. Real signing custody,
  certificate approval, and artifact promotion remain open.

- Local checkpoint 2026-09-18 - PLAN-S1-03 auth and legacy-route runtime
  batch: on disposable PostgreSQL 16/Redis/backend containers, synthetic
  register/me/login returned 201/200/200 with the standard success envelope;
  refresh rotation returned a new refresh token, logout consumed it, logout
  replay was rejected with 400, and replay of the pre-rotation token was
  rejected with 400. Legacy `/articles`, `/communities`, and
  `/bookings/patient` returned 200 with success envelopes. Unmapped legacy
  social `/groups` and `/posts/**` probes returned safe 404s. The first failed
  probe was harness ordering only (replay revokes all sessions); the corrected
  rerun passed every check. Exact containers, volumes, network, and harness
  were removed; no production source changed. This checklist remains
  local-only.

- Local checkpoint 2026-09-18 - bounded auth batch handoff:
  Antigravity CLI was attempted with a read-only auth/session packet but could
  not proceed because its local OAuth session is not authenticated; no source,
  token, credential, or secret was sent. The GPT-5.6 Luna medium fallback
  completed CP0/CP1 read-only. Codex accepted the JWT, refresh-rotation,
  replay-revocation, Redis fail-closed, and Android concurrent-401 facts;
  family/profile enforcement, SecureSessionManager CAS, end-to-end concurrent
  refresh, and Android interceptor path-matrix coverage remain UNKNOWN or
  DEFERRED because their implementation/tests were outside the packet.
  Local backend auth/security focused tests passed 80/80. This checklist
  remains local-only.

- Local checkpoint 2026-09-18 - release signing cache risk:
  the Gradle configuration-cache report records the four release signing env
  inputs during configuration. No secret value was printed or retained by the
  test batch. Until the signing credential strategy is hardened and approved,
  any real release build must use `--no-configuration-cache`; production
  signing custody and certificate/promotion gates remain open.

- Local checkpoint 2026-09-18 - Android release-signing guard:
  commit `b9b7b0b1` makes `apps/android-legacy/app/build.gradle.kts` require a keystore path,
  alias, and passwords through process-only environment variables for every
  Release task, and fails closed when the keystore is absent. With a synthetic
  JKS outside the repository and `--rerun-tasks`, `testDebugUnitTest` passed
  335/335 with zero failures/errors/skips, `lintDebug` passed, and
  `assembleRelease` completed successfully; `apksigner` verified APK v2 with
  one signer. The synthetic keystore and signed APK are test artifacts only;
  production signing custody, approved certificate verification, and artifact
  promotion remain open. This checklist remains local-only.

- Local checkpoint 2026-09-18 - legacy social reachability audit:
  `feature.social` still compiles and has unit coverage, but the production
  `MainScreen` and `Navigation` paths reference `feature.community` only.
  `SocialApi` still targets the unmapped `/groups` and `/posts` contract,
  while active community calls use `/communities`; no active navigation path
  was found for the legacy module. Retrofit wiring registers 15 of 16 declared
  API interfaces; `SocialApi` is the only unregistered one. No alias or
  migration patch was made.
  Compatibility/deprecation remains a product decision gate under S1-03;
  this checklist remains local-only.

- Local checkpoint 2026-09-18 - PLAN-S1-02 health-domain HTTP transition
  batch: on a disposable PostgreSQL 16/Redis/backend fixture, authenticated
  vaccination flow passed create-pending (201), paged read (200), schedule
  update (200), administer (200), and completed-dose replay rejection (400).
  Growth passed two same-day writes (201/201), paged read (200), and retained
  exactly one record. Appointment passed create/update/cancel and idempotent
  cancel replay (201/200/200/200), with cancelled records excluded from the
  upcoming page. A second synthetic user received 403 when reading the first
  user's profile. Backend health and registration returned 200/201. All exact
  containers, volumes, and network were removed; no production source changed.
  This closes the bounded vaccination/growth/appointment HTTP subgate while
  broader cross-domain, realtime, client and approved-topology evidence remain
  open. This checklist remains local-only.

- Local checkpoint 2026-09-18 - PLAN-S2-01 disposable backup/restore drill:
  using the production `backup.sh` and `restore.sh` with the official age
  binary, an isolated PostgreSQL 16 container and disposable media volume
  produced encrypted primary and secondary archives. After synthetic DB/media
  mutation, restore recovered both markers and emitted
  `RESTORE_DRILL_METRICS status=SUCCESS rpo_age_sec=2 max_rpo_sec=900
  rto_elapsed_sec=3 max_rto_sec=14400`. The required separate-device guard
  also failed closed when both roots were on the same Windows filesystem.
  This closes only the disposable script/format/restore subgate; off-host
  different-device copy, scheduled execution, and production representative
  restore remain open. All exact temporary resources and key material were
  removed; this checklist remains local-only.

- Local checkpoint 2026-09-18 - release infrastructure contracts:
  Compose base rendered successfully with `.env.example`; the release
  override failed closed as designed when immutable rollback image digests
  were absent. Explicit infra contract scripts passed 16/16 using the bundled
  Python runtime: Compose security (6), rollback (2), systemd backup (3),
  restore (3), and metrics exporter (2). No secret contents were read or
  printed. Backup/restore execution against approved external storage,
  signed immutable artifact custody, and production-like staging remain open.
  This checklist remains local-only.

- Local checkpoint 2026-09-18 - Android release artifact:
  `assembleRelease` completed successfully with the HTTPS release backend URL
  supplied only in process memory; R8/minification and release lint-vital
  tasks completed, producing `app-release-unsigned.apk`. No project config or
  secret file changed. Signing, emulator/device startup, and final UAT remain
  separate gates. This checklist remains local-only.

- Local checkpoint 2026-09-18 - PLAN-S1-03 representative article-load
  batch: a fresh disposable PostgreSQL 16/Redis fixture was seeded through
  the real HTTP API with 205 synthetic articles. `/articles/v2?page=0&size=30`
  reported `totalElements=205`, `totalPages=7`, and the final page contained
  25 records with `last=true`. Ten sequential samples and 50 concurrent
  samples at throttle 10 all returned HTTP 200. v2 latency was average
  32.42 ms/p95 33.35 ms sequential and average 80.54 ms/p95 121.44 ms under
  concurrency; the legacy list was average 72.34 ms/p95 78.63 ms sequential
  and average 156.25 ms/p95 165.06 ms under concurrency. This is the first
  representative-data HTTP benchmark for the article feed and remains local
  topology evidence, not production/staging soak proof. All exact disposable
  containers, volumes, and network were removed afterward. This checklist
  remains local-only.

- Local checkpoint 2026-09-18 - Android release-adjacent gates:
  `apps/android-legacy` `testDebugUnitTest` passed 335/335, `lintDebug`
  completed with 0 errors and 54 non-blocking warnings, and `assembleDebug`
  completed successfully. A debug APK was produced. `adb` is unavailable in
  the current shell, so emulator/device, process-death, realtime network
  recovery, accessibility-device, and UAT evidence remain open. This
  checklist remains local-only.

- Local checkpoint 2026-09-18 - final backend regression after S1-03 route
  hardening: current source passed the full Docker JDK 17 backend suite
  `929/929` with zero failures, errors, or skips. This includes the new
  `NoResourceFoundException` 404 mapping and unsupported-media 400 mapping.
  Temporary Docker test file/image were removed; this checklist remains
  local-only.

- Local checkpoint 2026-09-18 - PLAN-S1-03 HTTP latency and legacy-route
  smoke:
  on a disposable PostgreSQL 16/Redis fixture using the current backend image,
  `articles-v2`, `communities-v2`, and `bookings-patient-v2` returned 50/50
  HTTP 200 under a bounded throttle of 10; local concurrent p95 was 38.24,
  44.37, and 33.63 ms respectively. Ten sequential legacy list samples for
  articles, communities, and patient bookings also returned 200 with p95
  10.09, 16.61, and 17.82 ms. The fixture used the small QA seed and is
  topology smoke evidence only, not representative staging/production load
  evidence. Legacy social URLs (`/groups` and `/posts/**`) were confirmed
  unmapped; the backend now maps Spring `NoResourceFoundException` to a safe
  404 instead of the generic 500, covered by `GlobalExceptionHandlerTest`.
  The Android legacy unit gate passed 335/335 with zero failures, errors, or
  skips. The Antigravity auth audit's `/api/v1/auth` mismatch finding was
  rejected after independently confirming the backend context path is
  `/api/v1`; no auth source change was made. Legacy social route migration or
  deprecation policy and representative staging load/soak evidence remain
  open. This checklist remains local-only.

- Local checkpoint 2026-09-18 - PLAN-S1-02 domain transition and clean
  regression:
  against a disposable PostgreSQL 16/Redis fixture, community/group
  moderation passed authenticated list/member reads, post create/approve/
  visibility, member comment, report creation, admin report read, post
  deletion, and report cleanup. Booking/consultation passed doctor directory,
  create plus duplicate replay (201/409), correct-doctor approval,
  future-schedule confirmation, consultation-thread provisioning plus replay,
  and paged consultation inbox. An initial 500 on a no-body cancel probe was
  traced to the PowerShell harness sending
  `application/x-www-form-urlencoded`; JSON-empty remains 200/idempotent and
  the backend now maps unsupported media type to the existing 400 client
  payload contract, covered by `GlobalExceptionHandlerTest`. The fixture was
  cleaned by removing only its exact containers, volumes, network, and
  diagnostic image. Current-source Docker JDK 17 full regression passed
  928/928 with zero failures, errors, or skips; the temporary diagnostic
  exception logging was reverted before the final build. PLAN-S1-02 remains
  open only for any remaining release-gate evidence, while PLAN-S1-03
  latency-under-load and legacy-client compatibility are next. This checklist
  remains local-only.

- Local checkpoint 2026-09-17 - PLAN-S1-02 medication/cabinet HTTP batch:
  against a disposable PostgreSQL 16/Redis runtime, the authenticated flow
  passed register (201), family/cabinet creation (201), inventory create and
  same-key replay (201/201), medication create (201), today's-log read (200),
  check-in and retry (200/200), and cabinet list/pagination (200/200). The
  first production-image probe exposed a real `@RequestParam` binding defect:
  cabinet `status` had no explicit name and failed when the image was compiled
  without `-parameters`; commit `8ce5c920` names the parameter on both cabinet
  list endpoints and adds a regression test. After rebuilding, v2 returned
  page metadata `content=1,total=1,page=0,last=true`. Focused cabinet coverage
  passed 30/30 and the full backend `mvn test -DskipITs` regression passed
  927/927 with 0 failures and 0 errors in the Docker JDK 17 test context.
  The regression run briefly included a diagnostic-only exception logging
  line used to identify the original 500; that line was reverted immediately
  and is not part of commit `8ce5c920`, so a clean rerun of the current source
  remains pending Docker availability.
  Account deletion returned 200 for an account without a family; the 400 for
  the fixture owner was the intended ownership-transfer policy. All disposable
  containers, volumes, networks, and test images were removed. Community/group,
  booking/consultation, broader retry/idempotency, and release-runtime gates
  remain open. This checklist remains local-only.

- Local checkpoint 2026-09-17 - isolated full-stack authenticated lifecycle:
  the current backend image ran with ephemeral DB/Redis credentials on unique
  ports and volumes. HTTP status-only probe passed health 200, register 201,
  authenticated `/auth/me`, family list, notification unread/read-all, and
  refresh rotation 200; replay of the consumed refresh token and the rotated
  token after replay-triggered revoke-all both returned 400; account cleanup
  returned 200. Containers, volumes, and network were removed afterward.
  This closes only the auth/session plus notification runtime subgate; the
  medication/cabinet, community/group fixture, booking/consultation, and
  broader client lifecycle gates remain open. No response body, token, or
  synthetic email was printed. This checklist remains local-only.

- Local checkpoint 2026-09-17 - PostgreSQL S1-02 concurrency batch:
  `MedicationCheckInConcurrencyIntegrationTest`,
  `AppointmentTransitionConcurrencyIntegrationTest`,
  `BookingScheduleConcurrencyIntegrationTest`, and
  `GrowthRecordConcurrencyIntegrationTest` passed 4/4 against an isolated
  PostgreSQL 16.13 fixture with zero failures, errors, or skips. The batch
  revalidated one-time medication stock deduction, terminal appointment
  transition serialization, doctor-slot booking serialization, and same-day
  growth upsert uniqueness. The disposable container was removed afterward;
  no persistent volume was used or changed. Broader HTTP lifecycle,
  retry/idempotency, realtime and release-runtime evidence remain open. This
  checklist remains local-only.

- Local checkpoint 2026-09-17 - backend regression after S1-02 batches:
  `mvn test -DskipITs` passed 964/964 with zero failures or errors and 3
  skipped tests. This confirms the auth/session test expansion and does not
  close the explicitly skipped device/external-dependency gates. This
  checklist remains local-only.

- Local checkpoint 2026-09-17 - PostgreSQL S1-03 pagination/query-budget batch:
  `ArticlePaginationIntegrationTest`, `CommunityGroupPaginationIntegrationTest`,
  `CommunityGroupMemberPaginationIntegrationTest`,
  `GroupCreationRequestPaginationIntegrationTest`,
  `CommunityGroupPostPagePerformanceIntegrationTest`,
  `CommunityGroupPostCommentPagePerformanceIntegrationTest`,
  `GroupGovernanceAuditLogPerformanceIntegrationTest`, and
  `HealthProfilePaginationPerformanceIntegrationTest` passed 9/9 against an
  isolated PostgreSQL 16.13 fixture with zero failures, errors, or skips.
  This revalidates deterministic pagination, visibility/count contracts and
  bounded page query counts on current source. Representative latency under
  load, broader endpoint coverage, and legacy-client rollout remain open. The
  disposable container was removed afterward; this checklist remains
  local-only.

- Local checkpoint 2026-09-17 - auth/session transition matrix expansion:
  the focused auth suite passed 51/51 with zero failures, errors, or skips.
  Added coverage for a valid JWT refresh replay through MockMvc with
  revoke-all verification, login refresh-session issue dependency failure with
  error metric/rethrow assertions, and reset-password refresh-session
  revocation failure propagation for the transactional rollback boundary.
  Existing real Redis rotation/replay and outage/recovery checkpoints remain
  valid; broader authenticated lifecycle and disabled-account HTTP evidence
  remain open. No production source change was needed. This checklist remains
  local-only.

- Local checkpoint 2026-09-17 - PLAN-S1-01 PostgreSQL closure:
  `FamilyProfileAuthorizationIntegrationTest` passed 9/9 against an isolated
  PostgreSQL 16.13 fixture with the real PostgreSQL driver and dialect. The
  run covered multi-family grant/revocation and switching-family boundaries,
  owner/admin/member/outsider dependent access, account-deletion isolation,
  paged profile deduplication, and concurrent membership removal. The
  disposable container was removed afterward; no persistent volume was used
  or changed. This checklist remains local-only.

- Local checkpoint 2026-09-17 - ADMIN dependent-profile HTTP boundary:
  `dependentWriteAuthorizationIsEnforcedAtHttpBoundary` now covers the
  authorized ADMIN path in addition to owner, regular member, and
  cross-family member denial. No production code or API contract changed.
  Focused `FamilyProfileAuthorizationIntegrationTest` passed 9/9 on H2; the
  full backend regression passed 961/961 with 0 failures and 3 skipped.
  PostgreSQL staging rerun remains pending because the local Docker engine is
  unavailable. This checklist remains local-only.

- Local checkpoint 2026-09-16 - runtime gate recheck: Docker Linux engine
  remains unavailable at `dockerDesktopLinuxEngine`. Compose also fails closed
  before startup because required secret references are unset, including JWT,
  AI, Redis, database, and metrics-token-file inputs. No secret values were
  created, printed, or changed. PostgreSQL/Redis HTTP, migration, backup,
  rollback, and runtime UAT gates remain open pending operator-provided local
  secrets and a healthy Docker engine. This checklist remains local-only.

- Local checkpoint 2026-09-16 - group request draft restoration: Android
  `CreateGroupRequestScreen` now preserves group name, descriptions, purpose,
  category, and group type through configuration/process recreation. Loading,
  error, pending-request status, and permissions remain ViewModel/server-owned.
  Compile and `testDebugUnitTest` passed; the report remains 327 tests with 0
  failures, errors, or skips. Device process-death and community UAT evidence
  remain open. This checklist remains local-only.

- Local checkpoint 2026-09-16 - profile setup restoration: Android onboarding
  now preserves selected date of birth and gender through configuration/process
  recreation using `rememberSaveable`, without persisting loading/error state or
  changing the profile API contract. Compile and `testDebugUnitTest` passed;
  the report remains 327 tests with 0 failures, errors, or skips. Device
  process-death and onboarding UAT evidence remain open. This checklist remains
  local-only.

- Local checkpoint 2026-09-16 - appointment profile guard cleanup: the Android
  appointment form now represents the active profile ID as nullable until the
  positive-ID guard succeeds; submit code is only reachable from the guarded
  branch. This removes a misleading non-null Elvis path without changing the
  API contract. Android compile, `testDebugUnitTest` (327 tests, 0 failures,
  errors, or skips), and `lintDebug` passed. Device/UAT evidence remains open.
This checklist remains local-only.

### Local checkpoint 2026-09-17 - bounded legacy article comments

- Scope: legacy article-comments read route used by older clients.
- Finding: the compatibility route loaded every comment into memory even though
  the `v2` route already supports pagination.
- Patch: the legacy repository read now returns at most the first 100 comments
  in the existing chronological order; the public response shape and `v2`
  pagination contract are unchanged. A service regression test locks the
  bounded repository call.
- Evidence: focused `CommunityKnowledgeServiceImplTest` passed 76/76; full
  backend regression passed 961/961 with 0 failures and 3 skipped. Runtime
  query-budget and broader legacy-list rollout evidence remain open. This
  checklist remains local-only.

### Local checkpoint 2026-09-17 - source security and repository hygiene scan

- Scope: application log templates, tracked documentation, and repository
  secret-pattern scan.
- Evidence: backend/Android application logs contain only fixed outcomes,
  bounded exception class names, counters, and correlation context; no raw
  exception messages, tokens, emails, health data, chat content, or user IDs
  were found in the reviewed templates. The repository scan found no common
  API-key/private-key token patterns, and tracked Markdown is limited to the
  public `README.md`, `SECURITY.md`, and module README files. Internal audit
  and execution documents remain untracked/local-only.
- Remaining gate: runtime log-sink verification, secret rotation rehearsal,
  deployment evidence, and off-host environment checks are still open.

- Local checkpoint 2026-09-16 - appointment draft restoration: Android
  `AddAppointmentScreen` now preserves facility, doctor, address, notes, and
  selected appointment time per profile through configuration/process
  recreation using a bounded ISO `LocalDateTime` saver. The future-schedule
  check is recalculated against the current clock after restore. Android
  `testDebugUnitTest` passed 327 tests with 0 failures, errors, or skips and
  `lintDebug` passed. Device process-death and appointment UAT evidence remain
  open. This checklist remains local-only.

- Local checkpoint 2026-09-16 - booking request draft restoration: Android
  `BookingRequestSheet` now preserves request type, note, and preferred-time
  draft per doctor through configuration/process recreation, while loading
  state and server data remain transient. Android `testDebugUnitTest` passed
  327 tests with 0 failures, errors, or skips. Device process-death and
  booking UAT evidence remain open. This checklist remains local-only.

- Local checkpoint 2026-09-16 - medicine form restoration: Android
  `AddMedicineScreen` and `AddMedicineScheduleScreen` now preserve draft text,
  dates, selections, and safe enum/unit state through configuration/process
  recreation. Derived dates and selected IDs still reconcile against the
  current loaded list, so restoration cannot authorize a stale family/profile
  or medicine. Android `testDebugUnitTest` passed 327 tests with 0 failures,
  errors, or skips. Device process-death and OCR partial-save UAT evidence
  remain open. This checklist remains local-only.

- Local checkpoint 2026-09-16 - vaccination draft restoration: Android
  `AddVaccinationScheduleScreen` now persists vaccine name, dose/status, date,
  clinic, notes, and edit-prefill state through configuration/process state
  restoration using `rememberSaveable` and a bounded `Date` saver. Android
  `testDebugUnitTest` passed 327 tests with 0 failures, errors, or skips. This
  closes only the source-level draft-restoration subgate; process-death/device
  replay and UAT evidence remain open. This checklist remains local-only.

- Local checkpoint 2026-09-16 - vaccination schedule validation: `UpdateScheduledDoseRequest` now rejects past dates at the HTTP Bean Validation boundary with `@FutureOrPresent`, while the service-level Asia/Ho_Chi_Minh guard remains in place. Focused vaccination service/DTO tests passed; the full Maven suite passed 948 tests with 0 failures, 0 errors, and 3 skipped. This closes only the request-validation subgate; device, runtime, PostgreSQL deployment, and broader validation matrices remain open. This checklist remains local-only.

- Fresh Android regression checkpoint (2026-09-13): apps/android-legacy
  testDebugUnitTest passed with 323 tests, 0 failures, 0 errors, and 0
  skipped. This is unit/build evidence only; device, accessibility, offline,
  process-death, realtime, and UAT gates remain explicitly open.

- Fresh backend regression checkpoint (2026-09-13): current HEAD d2ae88d5
  passed the full Maven suite with 887 tests, 0 failures, 0 errors, and 3
  skipped. Surefire XML was used for the count; the skipped cases remain
  explicitly tracked and are not treated as passing evidence for device,
  realtime, or external-dependency gates.

- Fresh backend regression checkpoint (2026-09-13, after community boundary
  batch): current HEAD `a7bee063` passed the full Maven suite with 893 tests,
  0 failures, 0 errors, and 3 skipped. The skipped cases remain explicitly
  tracked and do not count as device, realtime, or external-dependency proof.

- Query-budget regression checkpoint (2026-09-13): the bounded performance
  batch for group-member pagination, group posts, group-post comments,
  governance audit logs, and family-profile pagination passed 6/6 on synthetic
  H2 data with zero failures, errors, or skips. PostgreSQL latency/concurrency,
  representative staging topology, and legacy-route rollout remain open.

- Android client regression checkpoint (2026-09-13): `testDebugUnitTest` and
  `lintDebug` completed successfully from `apps/android-legacy` using the
  current source and configuration cache. This revalidates the client build
  and static-analysis gate; no device, offline, process-death, realtime,
  accessibility-device, or UAT evidence is inferred from it.

- Controller and tracked-tree audit checkpoint (2026-09-13): the current
  backend controller inventory found 31 controllers in the authenticated
  security chain; all mutation endpoints carrying a request body have
  `@Valid`, while bodyless transition endpoints rely on their service/domain
  authorization contracts. No confirmed validation or authorization omission
  was found, so no speculative source patch was made. The tracked-tree scan
  found zero internal audit/workflow/checklist Markdown files and zero matches
  for the bounded private-key/API-token patterns. Runtime secret rotation and
  deployment verification remain open.

- Docker runtime diagnostic checkpoint (2026-09-13): `wsl -l -v` initially
  showed the `docker-desktop` distro and `com.docker.service` stopped. A
  read-only `wsl -d docker-desktop -u root -- echo ...` probe brought the WSL
  distro to `Running`, but the Docker Linux API pipe is still unavailable and
  the Windows service remains stopped. No reset, shutdown, volume mutation,
  container restart, or diagnostic upload was performed. Runtime gates remain
  blocked on host Docker availability, not on a confirmed application defect.

- Security regression checkpoint (2026-09-13):
  `ActuatorHealthSecurityIntegrationTest` and
  `AuthRouteSecurityIntegrationTest` passed 17/17 with zero failures, errors,
  or skips. This reconfirms public health boundaries, protected metrics and
  sensitive actuator endpoints, plus unauthenticated denial across the sampled
  auth/domain routes. Production-like runtime and PostgreSQL evidence remain
  separate release gates.

- Release-contract checkpoint (2026-09-13): the independent Compose security
  and rollback contract suite passed 7/7, covering required external secrets,
  file-backed metrics protection, non-local volume defaults, build exclusion,
  immutable rollback artifacts and explicit rollback confirmation. The AI
  service also passed Python bytecode compilation. Live Docker execution,
  artifact promotion and host-level rollback remain open.

- Production-profile guard checkpoint (2026-09-13): added a contract test for
  the production profile's required JWT secret, schema validation mode,
  empty-by-default CORS allowlist, and disabled-by-default API documentation.
  The release contract suite passed 8/8. Code/test commit `443c0527` is pushed
  to `medicare/main`; no internal checklist or secret was included.

- Cabinet HTTP validation checkpoint (2026-09-13): added three boundary tests
  proving malformed cabinet create/add/update payloads are rejected with the
  existing HTTP 422 contract before the service is invoked. Focused coverage
  passed 3/3; the full backend regression passed 890 tests with 0 failures,
  0 errors, and 3 skipped. Test-only commit `0490ade7` is pushed to
  `medicare/main`; cabinet authenticated runtime and PostgreSQL evidence remain
  open.

- Community HTTP validation checkpoint (2026-09-13): added three boundary
  tests proving malformed group post update/create and comment payloads return
  the existing HTTP 422 contract before community service invocation. Focused
  coverage passed 3/3; the full backend regression passed 893 tests with
  0 failures, 0 errors, and 3 skipped. Test-only commit `a7bee063` is pushed
  to `medicare/main`; authenticated group/post runtime and PostgreSQL evidence
  remain open.

- Runtime artifact freshness checkpoint (2026-09-13): the running local
  `medicare-backend` image was created on 2026-09-11, while source HEAD is
  `d2ae88d5`. Its authenticated group/post probe passed register, discover,
  join, post listing/create/delete/leave and account cleanup, but the paged
  group-members route returned HTTP 500. The current source's
  `CommunityGroupMemberPaginationIntegrationTest` passed on disposable
  PostgreSQL, and a fresh source image built successfully. A disposable
  current-source container could not start because the repository `.env`
  password does not match the existing `medicare-db` volume; it was removed
  without touching the running stack. This is an environment/artifact
  freshness release blocker, not yet proven as a source defect; the current
  repository `.env` also lacks `AI_SERVICE_TOKEN` and
  `METRICS_SCRAPE_TOKEN_FILE`, while its database password does not match the
  existing `medicare-db` volume. Reconcile local secrets/config without
  exposing values, then rerun the HTTP probe before closing group runtime.

- Group-member HTTP contract checkpoint (2026-09-13):
  `CommunityGroupMemberPaginationIntegrationTest` now covers the paged route,
  role ordering, page metadata, member email privacy, and outsider denial.
  The focused suite passed 2/2 on H2 and 2/2 on disposable PostgreSQL 16 with
  zero failures, errors, or skips. This proves the current source/controller
  contract; the stale running image and local DB credential mismatch still
  require a fresh authenticated runtime rerun before the HTTP gate closes.

- Group-post comment query-budget checkpoint (2026-09-13):
  `CommunityGroupPostCommentPagePerformanceIntegrationTest` populated 205
  comments and exercised the real service page path with page size 200. H2
  and disposable PostgreSQL 16 returned 200 rows, total 205, totalPages 2,
  with fetched authors and no more than five Hibernate query executions for
  post lookup, membership authorization, comment content, and count. Focused
  test passed 1/1 on each database; representative latency, concurrent load,
  and legacy-route rollout evidence remain open.

This is a local-only execution checklist. It must not be committed or pushed.
Every task is bounded, evidence-driven, and closed only after its checkpoint
passes.

### Local checkpoint 2026-09-16 - database doctor schedule invariant

- Scope: active booking/appointment schedule integrity.
- Evidence: appointment rescheduling now checks linked-booking conflicts before
  persistence. Migration V40 repairs duplicate active doctor slots
  deterministically without deleting appointment or booking rows, then adds a
  PostgreSQL partial unique index for doctor plus scheduled slot. Focused
  appointment/booking/migration coverage passed 71/71; full backend passed
  953 tests with 0 failures, 0 errors and 3 skipped. PostgreSQL migration
  application and live deployment evidence remain release gates. This checklist
  remains local-only.

### Local checkpoint 2026-09-16 - Android contract recheck

- Scope: current Android client after backend schedule-invariant hardening.
- Evidence: apps/android-legacy testDebugUnitTest completed successfully;
  report XML counted 327 tests with 0 failures, 0 errors and 0 skipped.
  Device, process-death, realtime, accessibility and UAT evidence remain open.
  This checklist remains local-only.

## Active Roadmap Review - 2026-09-08

This section defines the current execution order and supplements all historical
records below. Preserve completed checkboxes and evidence. Implementation is
active; advance only with a bounded patch and passing checkpoint.

- Tracked-release hygiene checkpoint (2026-09-11): the tracked file list
  contained zero internal audit/workflow/checklist documents and the bounded
  source scan found zero tracked files matching common private-key/API-token
  patterns. `git diff --check` passed and the working tree remained clean.
  This does not replace secret rotation or deployment-environment verification.

- Authenticated medication HTTP E2E checkpoint (2026-09-11): against the
  healthy local Docker stack, a synthetic account registered, read its
  auto-created health profile, created an `ONCE_DAILY` medication with a future
  local-time slot, observed the generated today's log, checked it in as
  `TAKEN`, and read the persisted status back through the API. Account deletion
  returned HTTP 200 in cleanup. No token, email, or response body was printed.
  This closes the narrow medication HTTP lifecycle slice; retry/rollback,
  inventory edge cases, broader domain E2E, client and UAT evidence remain open.

- Authenticated appointment HTTP E2E checkpoint (2026-09-11): a separate
  synthetic account registered, read its default profile, created a future
  appointment, found it through the paged profile endpoint, cancelled it, and
  read the persisted `CANCELLED` terminal state back through HTTP. Account
  deletion returned HTTP 200 in cleanup. No token, email, or response body was
  printed. Retry/idempotency, doctor/booking/consultation, broader domain E2E,
  client and UAT evidence remain open.

- Authenticated growth/vaccination HTTP E2E checkpoint (2026-09-11): a
  synthetic profile was completed with a valid date of birth, then the real
  HTTP boundary created and read a growth record through both pagination and
  chart-v2, created a pending vaccination dose, administered it, and verified
  the persisted `COMPLETED` state. Account deletion returned HTTP 200 in
  cleanup. No token, email, or response body was printed. Doctor/booking/
  consultation, retry/idempotency, broader domain E2E, client and UAT evidence
  remain open.

- Authenticated booking HTTP E2E checkpoint (2026-09-11): a synthetic patient
  obtained an approved doctor from the paged directory, created an
  `ONLINE_CHAT` booking, and cancelled it through a raw HTTP POST with no
  request body. The endpoint returned HTTP 200 and the synthetic account was
  deleted through the API. The PowerShell `Invoke-WebRequest` no-body harness
  was rejected as unreliable after raw `curl.exe` passed; no production code
  change was retained. Doctor approval/triage, consultation thread/message,
  retry/idempotency and client/UAT evidence remain open.

- Doctor triage and consultation provisioning HTTP E2E checkpoint
  (2026-09-11): a synthetic patient created an `ONLINE_CHAT` booking, a
  verified doctor fixture read it from the doctor queue, approved it, confirmed
  a future schedule, and the patient provisioned the consultation thread
  through the authorized endpoint. The synthetic patient account was deleted
  through the API. No token, password, email, or response body was printed.
  Realtime message delivery/reconnect, retry/idempotency, client and UAT
  evidence remain open.

- Booking duplicate/idempotency HTTP checkpoint (2026-09-11): the same
  synthetic patient submitted the same active `ONLINE_CHAT` booking twice for
  one doctor/profile. The first request returned HTTP 201 and the duplicate
  returned the bounded HTTP 409 duplicate-consultation contract; the account
  was deleted through the API afterward. No token, email, or response body was
  printed. Other domain retry/rollback matrices remain open.

- Medication retry/idempotency HTTP checkpoint (2026-09-11): a synthetic
  account created a medication with a future slot, observed its generated
  log, and submitted the same `TAKEN` check-in twice. Both requests returned
  HTTP 200 and the account was deleted through the API. No token, email, or
  response body was printed. Inventory rollback and broader retry matrices
  remain open.

- Appointment retry/idempotency HTTP checkpoint (2026-09-11): a synthetic
  account created a future appointment, cancelled it, then repeated the same
  cancel request. Both requests returned HTTP 200 and the persisted status
  remained `CANCELLED`; the account was deleted through the API. No token,
  email, or response body was printed. Cross-domain retry and client/UAT
  evidence remain open.

- Medication check-in race checkpoint (2026-09-11):
  `MedicationCheckInConcurrencyIntegrationTest` ran two concurrent `TAKEN`
  check-ins for the same medication log through the real service transaction
  path. The pessimistic log/stock locks and existing idempotency contract
  produced one final `TAKEN` log, one stock snapshot, and one dose deducted
  from quantity 2 to quantity 1. The focused test passed on H2 and disposable
  PostgreSQL 16. Broader medication retry/rollback, authenticated HTTP, and
  device/UAT evidence remain open.

- Appointment transition race checkpoint (2026-09-11):
  `AppointmentTransitionConcurrencyIntegrationTest` ran concurrent
  `complete` and `cancel` operations for the same scheduled appointment with
  an attached booking. The appointment pessimistic lock allowed exactly one
  terminal transition, rejected the competing transition, and left the
  booking status aligned with the winning appointment state. The focused test
  passed on H2 and disposable PostgreSQL 16. Broader appointment HTTP,
  retry/idempotency, client, and UAT evidence remain open.

- Community report race checkpoint (2026-09-11):
  `CommunityReportConcurrencyIntegrationTest` ran two simultaneous reports by
  the same group member for one approved post and one approved comment. The
  post/comment locks serialized the pending-report checks, producing exactly
  one pending ticket and one bounded duplicate-report rejection for each
  target. The focused tests passed on H2 and disposable PostgreSQL 16.
  Moderation HTTP and broader community UAT evidence remain open.

- Community group-post query-budget checkpoint (2026-09-11):
  `CommunityGroupPostPagePerformanceIntegrationTest` populated 205 approved
  posts and exercised the real service page path with page size 200. Both H2
  and disposable PostgreSQL 16 returned 200 rows, total 205, totalPages 2,
  with no more than seven Hibernate query executions for authorization,
  content/count, and batched like/comment metadata. This closes the bounded
  group-post page subgate; comment-page, representative latency, legacy-route
  rollout, and costly-operation evidence remain open.

- Medication/appointment HTTP validation checkpoint (2026-09-11):
  `MedicationControllerValidationTest` and
  `AppointmentControllerValidationTest` now prove malformed required fields
  and invalid time-slot payloads return the existing HTTP 422 validation
  contract without invoking the service layer. Focused controller coverage
  passed 4/4; the full backend regression passed 876 tests with 0 failures,
  0 errors, and 3 skipped. Authenticated lifecycle, retry, and device/UAT
  evidence remain open.

- Cross-domain unauthenticated-route checkpoint (2026-09-11):
  `AuthRouteSecurityIntegrationTest` now covers appointment creation,
  medication creation, community pagination, post reporting, and admin
  moderation routes in addition to auth routes. Each unauthenticated request
  returns the existing HTTP 401 contract before domain logic; focused and full
  backend coverage passed, with the full suite at 878 tests, 0 failures,
  0 errors, and 3 skipped. Authenticated HTTP/E2E and client rollout evidence
  remain open.

- Android client build checkpoint (2026-09-11): the legacy Android client passed
  `testDebugUnitTest` with 323/323 tests, 0 failures, 0 errors, and 0 skipped;
  `assembleDebug` also completed successfully. This confirms the current Compose
  client compiles after the backend boundary fixes, but it does not close the
  runtime device, PostgreSQL, or release-signing gates. Build outputs remain
  ignored and were not included in git status.

- Android release-build checkpoint (2026-09-11): `assembleRelease` passed with
  `RELEASE_BACKEND_URL=https://api.medicare.invalid`, including R8 shrinking,
  resource optimization, lintVital, Compose mapping, and APK packaging. The
  release build emitted one non-blocking Kotlin warning in
  `ChatWebSocketClient.kt` for a redundant Elvis operator; no release failure
  was observed. This is build-only evidence and does not replace device, live
  endpoint, signing-key, or runtime WebSocket verification.

- Android WebSocket warning cleanup checkpoint (2026-09-11): removed the
  redundant null Elvis expression from the lifecycle error event in
  `ChatWebSocketClient`; behavior remains the same fixed Vietnamese disconnect
  message. Re-running `testDebugUnitTest` and `assembleRelease` passed; the
  previous compiler warning no longer appeared. This is a code-quality patch,
  not evidence of live WebSocket reconnect behavior. Code-only commit
  `7a2c8d33` is pushed to `medicare/main`.

- Android avatar privacy checkpoint (2026-09-11): removed all DiceBear fallback
  requests that placed doctor/patient/sender names in a third-party URL from
  booking and consultation screens. Added a local initials fallback that also
  handles avatar load errors, while preserving backend-provided avatar URLs.
  Android unit tests passed 323/323 and `assembleRelease` passed with the HTTPS
  release URL validation. No DiceBear reference remains in source; live device
  and network-policy verification remain open. Code-only commit `c8f3f166` is
  pushed to `medicare/main`.

- AI chat service boundary checkpoint (2026-09-10): direct service calls now reject
  null/blank chat messages after consent validation and before authentication, quota,
  session lookup, persistence, or gateway execution. Controller validation remains
  unchanged; this closes the service-level invariant that persisted and provider-bound
  user messages must contain content. ProviderAiChatServiceImplTest passed 16/16;
  full backend regression passed 849 tests with 0 failures, 0 errors, and 3 skipped.
  Community group/post/comment local audit found no additional confirmed defect; the
  report/moderation/status/permission invariants remain covered by existing tests.
 Source patch is pushed; next action is continue S1 transition/race evidence
 rather than expand features. Commit `f0ecfd9e` is pushed to `medicare/main`.

- Health-profile creation boundary checkpoint (2026-09-11): direct
  `createHealthProfile` calls now reject a null payload before user lookup or
  any family/profile repository access, returning the bounded bad-request
  contract instead of leaking a null-pointer failure. The focused
  `HealthProfileServiceImplTest` passed 33/33; full backend regression passed
  851 tests with 0 failures, 0 errors, and 3 skipped. Media/private-file audit
  found no additional confirmed authorization or path-traversal defect in the
  reviewed upload, bind, and authorized-read paths. Commit `a58fd996` is
  pushed to `medicare/main`.

- OCR service boundary checkpoint (2026-09-11): direct OCR service calls now reject
  null/blank raw text after consent validation and before authentication, quota, or
  provider execution. Controller validation remains unchanged; this closes the
  invariant that OCR never consumes AI quota or calls the provider with empty input.
 ProviderOcrServiceImplTest passed 11/11; full backend regression passed 850 tests
 with 0 failures, 0 errors, and 3 skipped. Commit `d5dbe714` is pushed to
 `medicare/main`.

- Vaccination mutation boundary checkpoint (2026-09-11): direct
  `updateScheduledDose` and `administerDose` calls now reject null payloads
  before dose lookup, authorization, or persistence, preventing a null-pointer
  failure from reaching the API as an internal error. `VaccinationServiceImplTest`
  passed 20/20; full backend regression passed 853 tests with 0 failures,
  0 errors, and 3 skipped. Commit `1ba85523` is pushed to `medicare/main`.

- S1-03 pagination/query-count recheck (2026-09-11): the existing article,
  community-group, group-request, governance-performance, WebMVC page-limit,
  and chat-page-default contracts passed 10/10 with 0 failures, errors, or
  skips. This strengthens bounded-query and page-size evidence only; it does
  not close the PostgreSQL staging latency/concurrency benchmark or legacy
  list rollout gate.

- Account-deletion authentication checkpoint (2026-09-11): the deletion
  service now rejects a missing or blank security principal with a bounded
  `AccessDeniedException` before canonical-email lookup, avoiding an internal
  null-pointer failure when the service boundary is called without an HTTP
  security context. `AccountDeletionServiceImplTest` passed 6/6; full backend
  regression passed 854 tests with 0 failures, 0 errors, and 3 skipped.
  Commit `a07cc34e` is pushed to `medicare/main`.

- Authentication-context boundary checkpoint (2026-09-11): direct service
  principal resolution now goes through `AuthenticationContext.requireName`,
  which rejects missing, inactive, blank, or anonymous authentication before
  user/family/booking/message repository access. The focused auth-context batch
  passed 117/117; full backend regression passed 856 tests with 0 failures,
  0 errors, and 3 skipped. No direct service dereference of
  `SecurityContextHolder...getName()` remains in the reviewed backend scope.
  Commit `6f1dfa01` is pushed to `medicare/main`.

- Family/account authentication checkpoint (2026-09-11): account deletion and
  `FamilySecurityUtil` now require an authenticated, non-anonymous principal
  before repository lookup. Missing, unauthenticated, and anonymous contexts
  return the existing 401 contract; family/profile security fixtures were
  aligned with the same Spring Security state model. Focused auth-boundary
  tests passed 30/30; full backend regression passed 859 tests with 0 failures,
  0 errors, and 3 skipped. Commit `eea1f10d` is pushed to `medicare/main`.

- Media authentication checkpoint (2026-09-11): private media ownership and
  article-media publishing now require an authenticated principal in addition
  to the existing owner/role checks. Media-focused tests passed; full backend
  regression passed 859 tests with 0 failures, 0 errors, and 3 skipped. Commit
  `2cf0bb82` is pushed to `medicare/main`.

- Appointment transition checkpoint (2026-09-11): `assignMember` now rejects
  reassignment after an appointment reaches `COMPLETED` or `CANCELLED`, after
  checking access but before loading the target profile or saving. Focused
  appointment matrix passed 39/39; full backend regression passed 860 tests
  with 0 failures, 0 errors, and 3 skipped. Commit `f73b34ad` is pushed to
  `medicare/main`.

- PostgreSQL account-deletion checkpoint (2026-09-11): authenticated Docker
  smoke testing found two real production-path defects that H2 tests did not
  expose. The anonymization flow detached a personal health profile while V16
  still rejected an ownerless active-looking row, and it nulled a NOT NULL
  password hash. V39 now permits ownerless profiles only when `deleted_at` is
  set, while the deleted account receives a random irrecoverable password hash.
  The focused deletion/migration/family tests passed; full backend regression
  passed 861 tests with 0 failures, 0 errors, and 3 skipped. In the rebuilt
  Docker stack, register/me/refresh/delete returned 201/200/200/200, and the
  PostgreSQL invariants were `deleted_users_with_password_null=0`,
  `ownerless_deleted_profiles=1`, and `invalid_ownerless_active_profiles=0`.
  The post-delete logout returned 400 because deletion had already revoked all
  refresh sessions; this is expected. Commit `f4fcba57` is now pushed to
  `medicare/main`.

- Observability secret-wiring checkpoint (2026-09-11): local monitoring logs
  exposed a real configuration defect: backend metrics used a 28-character
  environment token while Prometheus mounted a different 26-byte token, so the
  protected scrape returned 401 every 15 seconds and the target stayed down.
  Compose now mounts one file-backed token into the backend and reuses that
  secret for Prometheus; the backend accepts an environment fallback only for
  non-Docker deployments and fails fast if both sources disagree. Compose
  security contract passed 4/4, metrics filter tests 3/3, actuator security
  tests 11/11, and full backend regression passed 864 tests with 0 failures,
  0 errors, and 3 skipped. Runtime verification with the rebuilt artifact
  returned metrics 200, invalid token 401, Prometheus target `up` with an empty
  `lastError`, and no JWT warnings during valid scrapes. The standard
  production Dockerfile build timed out in its Maven dependency stage; the
  source remains release-blocked on one normal CI/image build before promotion.
  Commit `68b96d7e` is pushed to `medicare/main`.

- Backend image-build hygiene checkpoint (2026-09-11): the backend Docker
  context now excludes `target`, `.env`, `.secrets`, uploads and logs, reducing
  the local context from about 87 MB to 2.45 MB. BuildKit Maven cache mounts
  are present for dependency resolution and package compilation, and the
  release contract test covers those invariants. Host Maven packaging and the
  artifact runtime verification passed; the official Dockerfile build parsed
  successfully but remained in Maven `dependency:go-offline` resolution for
  about 10 minutes without further output and was stopped. Keep the image
  build gate open until CI or a registry-connected builder completes it.
  Source changes are committed in `ba67cf7c` and pushed to `medicare/main`.
  A second bounded retry with Docker `--network=host` reproduced the same
  stall and was stopped; no temporary image remained.

### Verified Snapshot And Status Rules

- Repository: D:/DoAn1/MediCare. Latest inspected main checkpoint:
  `a7bee063` (pushed); latest pushed checkpoint: `a7bee063`.
- Runtime isolation observation (2026-09-10): Docker currently has two
  explicitly isolated Compose projects: \`medicare\` from this repository
  (backend port 8080) and the legacy \`carenest\` project from
  \`D:/DoAn_MB1/CareNest\` (database host port 5433). No container was stopped
  or mutated during this audit; release/UAT commands must target the \`medicare\`
  project explicitly to avoid cross-project data or image confusion.
- Migration integrity checkpoint (2026-09-10): runtime startup exposed a real
  Flyway checksum drift after V20 had been edited post-deployment. V20 was
  restored byte-for-byte to the applied historical version, and the profile
  duplicate archival behavior moved to forward-only V37. The migration
  contract passed 2/2, full backend passed 784/784 with 0 failures/errors and
  3 skipped, and the patched backend started healthy against the configured
  development database without checksum errors. Commit \`f24a5b09\` is pushed.
  This closes the identified checksum drift; future migrations must never edit
  an applied version. A clean-deployment migration rehearsal remains open.
- Clean-deployment rehearsal (2026-09-10): a disposable PostgreSQL 16.13
  fixture with an empty schema ran the patched backend image using placeholder
  fixture secrets only. The current source contains forward-only V37 and V38;
  the current image validated and applied the chain through V38, then reached
  \`Started MediCareBackendApplication\` and healthy state. The backend and
  database fixtures were removed afterward. This closes the
  migration-chain/startup checkpoint for the current image; immutable image
  promotion, upgrade rehearsal with preserved data, and rollback evidence
  remain open.
- Runtime image promotion checkpoint (2026-09-10): the running backend now
  uses the migration/security-patched image digest
  \`f0123cbc39fa7f424493353833790904a90dab96a851f328f8e1a4a6f6257dbe\`;
  the running AI service uses rebuilt digest
  \`8038fb8f333ba0873097ac2e4c9f91748c3fc8fe61ecc5ada047bea4ae6cf66e\`.
  Both services are healthy and the backend readiness endpoint returned HTTP
  200 after the replacement. Backend Scout remains \`3C/0H/0M/0L\) from the
  unavailable Tomcat 10.1.58 fix; AI remains \`0C/0H/0M/0L\`.
- Runtime datasource identity check (2026-09-10): the container named
  \`medicare-db\` currently advertises the legacy \`carenest_db/carenest_user\`
  identity, while \`medicare-backend\` points to an external Neon
  \`neondb_owner\` datasource. No database credentials were printed or used
  for probing. PostgreSQL representative latency/query-count evidence is
  intentionally not claimed until the deployment wiring is reconciled to a
  MediCare-owned staging fixture.
- Runtime latency isolation checkpoint (2026-09-10): the backend was rebuilt
  from the current source as local image digest
  \`sha256:336de8a976270a98b5f03db061c6751f085afd69419a19a037b9ae56028837fe\`
  and redeployed without touching database or Redis
  data. The previously stale image returned HTTP 401 for public
  \`/articles/v2\`; the rebuilt image returned HTTP 200, confirming the route
  allowlist is present in the current source/image. Against the running Neon
  datasource, ten sequential \`/articles/v2?page=0&size=30\` samples all
  returned HTTP 200 but measured approximately 3.08-3.88 seconds (p95
  approximately 3.88 seconds), failing the provisional read p95 budget of
  1 second. Health checks remained approximately 73-226 ms. A disposable
  PostgreSQL 16 + Redis staging fixture using the same backend image then
  returned HTTP 200 for the same v2 route in 14.53-18.87 ms (p95 18.87 ms;
  ten samples), with the legacy article route also below 205 ms across five
  samples. This isolates the current latency risk to datasource/deployment
  topology or its network path, not a proven query regression. No production
  datasource was switched and all disposable resources were removed.
- Runtime configuration gate (2026-09-10): the canonical Compose file still
  requires explicit \`AI_SERVICE_TOKEN\` and \`METRICS_SCRAPE_TOKEN\` values;
  the repository \`.env\` did not satisfy those required variables during the
  first config validation. A controlled process-memory environment was used
  for the backend-only redeploy, without writing or printing secret values.
  Production-like datasource ownership, secret injection, and measured
  latency on the intended staging topology remain release blockers.
- Canonical Compose render checkpoint (2026-09-10): rendering
  \`infra/compose/docker-compose.yml\` with the tracked \`.env.example\`
  resolves PostgreSQL to \`medicare-db:5432/medicare_db\`, Redis to
  \`medicare-redis\`, and named volumes to \`medicare_postgres_data\` and
  \`medicare_redis_data\`. This proves the tracked deployment contract is
  internally consistent; the live local \`.env\`/containers still need an
  explicit, data-preserving migration or redeploy before runtime evidence can
  be treated as MediCare staging evidence.
- Release contract recheck (2026-09-10): the Compose security and rollback
  contract modules passed 5/5 with Python unittest. This validates the tracked
  fail-closed configuration/rollback assertions only; it does not replace a
  real staging migration, backup/restore, or rollback execution.
- Post-matrix backend regression checkpoint (2026-09-10): the current source
  at \`8548499b\` passed \`.\\mvnw.cmd -q test -DskipITs\` with 794 tests,
  0 failures, 0 errors, and 3 skipped. The working tree remained clean. This
  confirms no code regression from the PostgreSQL parameterization; it does
  not close production-like HTTP/E2E, datasource, recovery, device, or UAT
  gates.
- Compose identity checkpoint (2026-09-10): commit \`8354604b\` changes the
  tracked MediCare compose and env example defaults to
  \`medicare_postgres_data\` and \`medicare_redis_data\`. Legacy
  \`carenest_*\` volumes remain available only through explicit environment
  overrides for a verified migration; no runtime volume was deleted or
  changed. Compose security contracts passed 3/3 and
  \`docker compose config --quiet\` passed. Existing running containers still
  require a controlled redeploy before runtime identity evidence can be
  re-collected.
- Android UI checkpoint (2026-09-10): VaccinationTrackerScreen no longer uses
  platform placeholder drawables for its empty state or vaccine group header;
  both use the existing Material MedicalServices icon. The forced Android
  unit rerun passed 323/323 with 0 failures/errors/skips, and assembleRelease
  passed all 53 tasks with R8, resource shrinking and release lint. Commit
  63fce177 is pushed; device accessibility and UAT evidence remain open.
- Android localization checkpoint (2026-09-10): the OCR scan/confirmation
  flow now sources its user-facing labels, consent copy, validation feedback,
  save states, dynamic frequency text, and accessibility descriptions from
  Android resources. No OCR state, AI consent, parsing, or medication-save
  contract changed. Forced Android unit rerun passed 323/323 with 0
  failures/errors/skips; assembleRelease passed all 53 tasks with R8 and
  release lint. Commit 0109183e is pushed. Remaining localization scope,
  locale policy, device accessibility, and UAT evidence stay open.
- Authenticated HTTP E2E checkpoint (2026-09-10): a disposable PostgreSQL 16 +
  Redis + current backend image stack ran a synthetic owner/member/outsider
  flow through the real \`/api/v1\` HTTP boundary. Registration and login
  returned 201/200; family creation and join-by-code returned 201/200; both
  owner and member read the same family with the required \`X-Family-Id\`
  context and each saw exactly two personal profiles; outsider access returned
  403 and unauthenticated access returned 401; \`/auth/me\` and paged family
  listing returned 200. Tokens, passwords, and fixture identifiers were kept
  in process memory and not printed. The disposable containers and network
  were removed afterward. This closes the representative family/profile HTTP
  boundary checkpoint, while broader authenticated matrices, client rollout,
  datasource topology, recovery, device, and UAT gates remain open.
- Runtime log-sink checkpoint (2026-09-10): a sanitized scan of the recent
  backend container log (4,292 characters) found zero email, JWT, bearer
  token, secret assignment, or phone-number pattern matches. The check reports
  counts only and did not expose log content. This strengthens
  the later AUDIT-OBS-001 closure; a longer representative traffic window and
  centralized sink review remain separate operational evidence.
- Container security checkpoint (2026-09-10): backend dependency hardening is
  committed and pushed as 7246230e. Netty, Jackson, Guava, Log4j API, and
  Commons Lang were upgraded to the Docker Scout-advertised fixed versions.
  The follow-up Tomcat override now uses published 10.1.59 in commit
  b9c3c223. The rebuilt \`medicare-backend:tomcat-10.1.59\` image contains
  192 indexed packages and Docker Scout reports 0 critical, 0 high, 0 medium,
  and 0 low vulnerabilities. The AI image remains at 0 critical/0 high/0
  medium/0 low. S2-04 dependency/image subgate is closed; current secret
  rotation, longer runtime log-sink, and deployment evidence remain open.
- Full backend checkpoint (2026-09-09): \`.\\mvnw.cmd test -DskipITs\` passed
  783/783 tests with 0 failures, 0 errors, and 3 skipped after the Redis AOF
  Compose patch. This is a code/test checkpoint only; PostgreSQL production
  migration, live topology, device, and UAT gates remain open.
- Auth refresh checkpoint (2026-09-10): \`refreshToken\` now fails closed for
  inactive, locked, expired, or credential-invalid accounts before JWT
  validation and revokes all refresh sessions. The focused auth batch passed
  39/39 and the full backend suite passed 785/785 with 0 failures, 0 errors,
  and 3 skipped. Commit \`0d53eed5\` is pushed. Redis failure/recovery,
  replay/rotation, broader HTTP/E2E, device, and UAT evidence remain open.
- Auth/session HTTP E2E checkpoint (2026-09-10): a disposable PostgreSQL 16 +
  Redis + current backend image exercised two real \`/api/v1\` branches.
  Normal flow returned register 201, login 200, refresh 200, logout 200, and
  replay of the logged-out refresh token 400. Replay detection returned 400
  for the consumed token and also rejected the rotated token with 400 because
  the account's refresh sessions are revoked fail-closed. Invalid logout
  token returned 400. Tokens and passwords stayed in process memory; all
  disposable resources were removed. This closes the representative HTTP
  rotation/replay/logout checkpoint; Redis outage/recovery, account recovery,
  other domain transitions, device, and UAT gates remain open.
- Redis outage/recovery checkpoint (2026-09-10): the first real outage probe
  showed refresh waiting for the client timeout and surfacing HTTP 500. The
  bounded patch adds `REDIS_CONNECT_TIMEOUT=1s` and
  `REDIS_COMMAND_TIMEOUT=2s` defaults to dev/prod configuration and maps
  `RedisAtomicCounter` runtime failures to `DependencyUnavailableException`.
  With disposable PostgreSQL 16 + Redis and backend image
  `sha256:d9b0531a275bfcdc4887f52b2aea53e6357a6ecf84c464bafdbdc3e53b3578ba`,
  baseline register/login returned 201/200, refresh returned HTTP 503 in 2.06
  seconds while Redis was stopped, and returned HTTP 200 in 0.39 seconds after
  Redis recovery. Focused auth/rate-limit coverage passed 52/52; the full
  backend regression passed 828 tests with 0 failures, 0 errors, and 3 skips.
  Disposable resources were removed. Commit \`266c3b39\` is pushed to
  \`medicare/main\`; staging topology, off-host backup/restore, device, and
  UAT gates remain open.
- S1-02 bounded Antigravity audit checkpoint (2026-09-10): an isolated,
  read-only 80-file allowlist covered medication, vaccination, growth, and
  appointment source/tests. The appointment finding was rejected because the
  existing contract intentionally keeps a booking unchanged when a completed
  appointment's notes are edited; the medication finding was rejected because
  the existing contract intentionally fails closed when the cabinet stock
  snapshot no longer exists, preventing silent inventory drift. Two valid
  findings were patched: booster sentinel dose 99 is excluded from standard
  interval rescheduling, and negative growth age-months skip percentile
  lookup. Focused vaccination/growth tests passed 41/41; the full backend
  regression passed 830 tests with 0 failures, 0 errors, and 3 skips. Commit
  \`d763e0af\` is pushed to \`medicare/main\`. The isolated audit copy was
  deleted; broader S1-02 domain matrices remain open.
- S1-02 doctor/booking/consultation manual audit checkpoint (2026-09-10):
  source tracing found no new confirmed defect. Booking creation and schedule
  confirmation use deterministic patient/doctor locking plus active-session
  guards; consultation history/message access checks thread participation and
  booking state; doctor messaging additionally requires an active approved
  doctor; STOMP failures are sent to the caller's private error queue rather
  than the shared topic. Focused BookingServiceImplTest,
  ConsultationMessageServiceImplTest, ConsultationStompControllerTest, and
  DoctorVerificationServiceTest passed 49/49 with 0 failures, errors, or
  skips. Live HTTP/WebSocket reconnect and broader transition-race evidence
  remain open.
- Booking cancellation boundary checkpoint (2026-09-10): direct service calls
  with a positive booking ID and a null cancellation payload now fail with a
  bounded BadRequestException before authentication or repository access.
  BookingServiceImplTest passed 29/29 and the full backend regression passed
  831 tests with 0 failures, 0 errors, and 3 skips. Commit \`ed4b14f8\` is
  pushed to \`medicare/main\`; broader booking transition/race and HTTP
  evidence remain open.
- Medication payload boundary checkpoint (2026-09-10): direct service calls
  with null create/update medication payloads now fail with a bounded
  BadRequestException before authorization, repository lookup, or persistence;
  the existing optional-cabinet stock policy is unchanged and remains covered
  by explicit unit-mismatch, missing-item, and insufficient-stock tests.
  MedicationServiceImplTest passed 53/53 and the full backend regression passed
  838 tests with 0 failures, 0 errors, and 3 skips. Commit \`5e81e158\` is
  pushed to \`medicare/main\`; broader S1-02 medication HTTP/race evidence
  remains open.
- Privileged mutation payload checkpoint (2026-09-10): admin user status/role
  mutations and doctor-verification submit/reject mutations now reject null
  payloads with bounded BadRequestException before authentication, lookup,
  locking, or mutation. Focused admin/doctor-verification tests passed 25/25;
  the full backend regression passed 842 tests with 0 failures, 0 errors, and
  3 skips. Commit \`8da910ba\` is pushed to \`medicare/main\`; broader
  privileged HTTP/E2E and concurrency evidence remains open.
- Cabinet mutation payload checkpoint (2026-09-10): cabinet creation and
  medicine update now reject null payloads with bounded BadRequestException
  before authorization, lookup, locking, or inventory mutation. Existing
  add-medicine validation, cabinet locking, idempotency, and typed-stock
  behavior remain unchanged. MedicineCabinetServiceImplTest passed 23/23;
  the full backend regression passed 844 tests with 0 failures, 0 errors, and
  3 skips. Commit \`b56f76c1\` is pushed to \`medicare/main\`; broader cabinet
  HTTP/concurrency evidence remains open.
- Family transition payload checkpoint (2026-09-10): family creation, member
  invitation, invitation handling, join-by-code, role update, and ownership
  transfer now reject null payloads with bounded BadRequestException before
  authentication, repository lookup, locking, or mutation. This is a service
  boundary hardening patch only; multi-family membership, profile visibility,
  role transitions, and ownership rules are unchanged. FamilyServiceRole-
  ContractTest passed 43/43; the full backend regression passed 845 tests
  with 0 failures, 0 errors, and 3 skips. Commit \`30b13db4\` is pushed to
  \`medicare/main\`; broader family HTTP/E2E and concurrency evidence remains
  open.
- Community report payload checkpoint (2026-09-10): group-post and group-comment
  reporting now reject a missing report payload before authentication, entity
  lookup, duplicate-report checks, or persistence. Existing approved-post,
  group-membership, duplicate, and report-reason rules remain unchanged. The
  legacy missing-reason regression was updated to assert the new fail-fast
  boundary; CommunityKnowledgeServiceImplTest passed 69/69 and the full
  backend regression passed 846 tests with 0 failures, 0 errors, and 3 skips.
  Commit \`d38c9002\` is pushed to \`medicare/main\`; broader community HTTP,
  moderation concurrency, and UAT evidence remain open.
- Family identifier boundary checkpoint (2026-09-10): invitation and member
  identifiers are now required to be positive before authentication, locking,
  or repository lookup across invitation handling/cancellation, member role
  updates/removal, and ownership transfer targets. Multi-family membership,
  profile grants, role policy, and ownership transitions are unchanged.
  FamilyServiceRoleContractTest passed 44/44; the full backend regression passed
  847 tests with 0 failures, 0 errors, and 3 skips. Commit \`3a5e5ac9\` is
  pushed to \`medicare/main\`; broader family HTTP/E2E and concurrency evidence
  remains open.
- Auth payload boundary checkpoint (2026-09-10): register, login,
  current-user update, forgot/reset password, and Google login now reject null
  DTOs with bounded BadRequestException before authentication, persistence,
  Redis, token/session, mail, or Google verification work. Refresh-token
  replay/rotation/logout semantics remain unchanged. AuthServiceImplTest passed
  33/33 and RefreshTokenSessionServiceImplTest passed 6/6; the full backend
  regression passed 848 tests with 0 failures, 0 errors, and 3 skips. Commit
 \`276ffd16\` is pushed to \`medicare/main\`; broader authenticated HTTP,
  device/session-recovery, and UAT evidence remain open.
- Medical/booking transition boundary checkpoint (2026-09-10): vaccination
  plan creation now rejects a missing dose number before status/security or
  persistence work; booking creation rejects a missing doctor identifier
  before authentication or lock acquisition; medication date validation
  rejects an end date without a start date instead of allowing an NPE path.
  Focused BookingServiceImplTest, MedicationServiceImplTest, and
  VaccinationServiceImplTest passed 30/30, 54/54, and 18/18 respectively;
  the full backend regression passed 853 tests with 0 failures, 0 errors,
  and 3 skips. Commit \`e57dad00\` is pushed to \`medicare/main\`.
  Broader authenticated transition HTTP, race, device, and UAT evidence
  remain open.
- Auth/profile field boundary checkpoint (2026-09-10): reset-password now
  rejects null/blank OTP, new-password, and confirmation fields before Redis
  challenge access. Health-profile, full-health-profile, and medical-info
  update services now reject null payloads before authorization or persistence.
  AuthServiceImplTest and HealthProfileServiceImplTest passed 34/34 and
  32/32 respectively; the full backend regression passed 850 tests with
  0 failures, 0 errors, and 3 skips. Commit \`71e0c993\` is pushed to
  \`medicare/main\`; HTTP validation, broader transition, device, and UAT
  evidence remain open.
- Pagination guard checkpoint (2026-09-10): the global Spring MVC Pageable
  resolver remains bounded by the configured \`API_MAX_PAGE_SIZE\` (default
  100) and an absolute cap of 200, with invalid non-positive configuration
  clamped to 1. Focused pagination, community contract, and chat pagination
  tests passed. The new test-only checkpoint is local commit \`5a5e79c8\);
  it is included in the consolidated push to medicare/main. This closes the
  configuration-bound subgate, but S1-03 query-count/latency measurement on
  representative data and costly-operation budgets remain open.
- Community pagination checkpoint (2026-09-10): commit \`e3fc15fe\` adds
  additive database-paged group-directory contracts at
  \`/communities/v2\`, \`/communities/v2/my\`, and
  \`/communities/v2/discover\`, preserving the legacy list responses for
  compatibility. Focused pagination/module/fetch-plan coverage passed 83/83
  after the full backend regression passed 793 tests with 0 failures, 0
  errors, and 3 skipped. Member-directory, admin, article-comment, HTTP
  matrix, PostgreSQL latency, and legacy-client rollout/deprecation evidence
  remain open.
- Community member-directory checkpoint (2026-09-10): commit
  \`d3222189\` adds additive \`/communities/v2/{id}/members\` pagination
  with DB-level name filtering, an explicit count query, stable
  HOST/MODERATOR/MEMBER ordering, group-entry authorization, and the
  existing email-masking response policy. H2 integration coverage proves
  page boundaries, total counts, filtering, and business-role order;
  service coverage proves normalization and privacy masking. The full backend
  regression passed 797 tests with 0 failures, 0 errors, and 3 skipped. The
  legacy \`/{id}/members\` list remains for compatibility and is still a
  rollout/deprecation item.
- Article pagination checkpoint (2026-09-10): commit \`56d20f30\` adds
  additive \`/articles/v2\` and \`/articles/v2/{id}/comments\` contracts.
  Feed and comment reads now use DB-level Pageable queries with stable
  createdAt/id ordering, explicit count queries, and author/article fetch
  plans; the existing batch metadata mapper is shared by the legacy and
  versioned article feed. H2 integration and service/contract coverage passed,
  and the full backend regression passed 802 tests with 0 failures, 0
  errors, and 3 skipped. Legacy article list/comment routes remain for
  compatibility and still require client rollout/deprecation evidence.
- Group-request pagination checkpoint (2026-09-10): commit \`ad656769\`
  adds additive \`/group-requests/v2/mine\` and
  \`/admin/group-requests/v2\` contracts. Doctor-owned and admin-wide
  request reads now use DB-level Pageable queries with explicit count
  queries, stable createdAt/id ordering, requester/reviewer fetch plans,
  and role-bound service/controller authorization. H2 integration and
  service/module contract coverage passed, and the full backend regression
  passed 806 tests with 0 failures, 0 errors, and 3 skipped. Legacy
  group-request list routes remain for compatibility and still require
  client rollout/deprecation evidence.
- Booking history pagination checkpoint (2026-09-10): commit \`1383052e\`
  adds additive \`/bookings/doctor/v2\` and \`/bookings/patient/v2\`
  contracts. Doctor and patient booking reads now use DB-level Pageable
  queries with explicit count queries, stable createdAt/id ordering, and
  patient/doctor/health-profile/appointment fetch plans. Doctor approval
  and patient ownership checks remain in the service boundary, while
  verification metadata is batch-loaded for the page. Focused booking
  coverage and the full backend regression passed 809 tests with 0
  failures, 0 errors, and 3 skipped. Legacy booking list routes remain
  for compatibility and still require client rollout/deprecation evidence.
- Available-doctor pagination checkpoint (2026-09-10): commit \`7972c4b9\`
  adds additive \`/bookings/doctors/v2\`. The query now filters approved
  doctor verifications, active doctor accounts, and the DOCTOR role in the
  database before applying Pageable ordering and count; the existing
  certification masking is preserved in the response mapper. Contract and
  service coverage passed, and the full backend regression passed 811 tests
  with 0 failures, 0 errors, and 3 skipped. The legacy doctor list route
  remains for compatibility and still requires client rollout/deprecation
  evidence.
- Admin audit pagination checkpoint (2026-09-10): commit \`7f805863\` adds
  additive \`/admin/user-audit-logs/v2\` pagination. Actor and target users
  remain fetched with the page, ordering is stable by createdAt/id, and the
  response includes count metadata; the legacy recent-20 route remains
  unchanged for compatibility. Focused admin service coverage and the full
  backend regression passed 812 tests with 0 failures, 0 errors, and 3
  skipped. Legacy-client rollout/deprecation and production PostgreSQL
  latency evidence remain open.
- Consultation inbox pagination checkpoint (2026-09-10): commit \`2e8ddb13\`
  adds additive \`/bookings/consultation-inbox/v2\`. Participant threads are
  paged at the database with an EXISTS predicate requiring an eligible
  ONLINE_CHAT booking, so page counts exclude empty/ineligible threads;
  latest bookings are still batch-loaded per page and the legacy inbox route
  remains unchanged. Focused booking/contract coverage and the full backend
  regression passed 814 tests with 0 failures, 0 errors, and 3 skipped.
- Android consultation rollout checkpoint (2026-09-10): commit
  \`b2176758\` switches the legacy Android consultation inbox repository to
  \`/bookings/consultation-inbox/v2?page=0&size=30\` while preserving the
  existing domain/UI list contract. Android \`testDebugUnitTest\` passed
  323 tests with 0 failures and 0 errors. The server's legacy route remains
  available for compatibility; further page navigation and other v2 client
  rollouts require separate bounded tasks.
- Consultation message pagination checkpoint (2026-09-10): commit
  \`909d17ae\` adds \`/consultations/threads/{id}/messages/v2\`. History is
  paged at the database with an explicit count and sender fetch plan; existing
  thread-participant and doctor verification guards are reused, while the
  legacy route remains available for compatibility. Focused contract/service
  coverage and the full backend regression passed 817 tests with 0 failures,
  0 errors, and 3 skipped. Android client rollout and representative
  PostgreSQL query-count/latency evidence remain open.
- Android consultation message rollout checkpoint (2026-09-10): commit
  \`793e74b9\` switches the existing consultation-room repository to
  \`/consultations/threads/{id}/messages/v2?page=0&size=50\` while preserving
  the existing \`BookingDataSource\`, ViewModel, and UI list contracts. Android
  \`testDebugUnitTest\` passed 323 tests with 0 failures and 0 errors. Further
  message-history page navigation and representative device/UAT evidence
  remain open.
- Public article rollout security checkpoint (2026-09-10): commit
  \`32ec2b20\` adds \`/articles/v2\` to the same unauthenticated allowlist
  as the legacy public article feed. The security integration test verifies
  the v2 route returns success without credentials; the full backend
  regression passed 815 tests with 0 failures, 0 errors, and 3 skipped.
  Article comments remain authenticated by policy.
- Governance audit query checkpoint (2026-09-10): group governance history
  now applies a DB-level recent-window cap of 200 rows while preserving the
  existing list response and user fetch plan. Focused community tests and full
  backend regression passed. Commit \`1b630365\` is pushed to
  \`medicare/main\`.
- Governance audit index checkpoint (2026-09-10): baseline schema was left
  immutable; forward-only V38 adds
  \`(group_id, created_at DESC, id DESC)\` for the recent governance query.
  Migration contract, focused community tests, and full backend regression
  passed with 785 tests, 0 failures, 0 errors, and 3 skipped. Commit
  \`47c96862\` is included in the push to medicare/main; deployment migration
  evidence remains open.
- Compose secret hardening checkpoint (2026-09-10): legacy backend Compose no
  longer supplies a PostgreSQL fallback password or unauthenticated Redis;
  both now fail closed when the required variables are absent. Compose
  interpolation passed with \`.env.example\`, and the security/rollback
  contract batch passed 3/3. Commit \`adbe983a\` is pushed to
  \`medicare/main\`. Real secret rotation and runtime deployment evidence
  remain open.
- JWT configuration checkpoint (2026-09-10): the dev profile no longer embeds
  a shared fallback signing key; \`JWT_SECRET\` is now required. Compose and
  runtime-config contract tests passed, and Spring smoke/auth context tests
  passed. Commit \`4a54b41c\` is pushed to \`medicare/main\`. Actual secret
  rotation, revocation/replay evidence, and deployment verification remain
  operational gates.
- Query-budget evidence checkpoint (2026-09-10): a synthetic Spring/H2
  integration fixture created 205 governance audit rows; the recent query
  returned 200 rows and Hibernate statistics recorded one query execution.
  Full backend regression passed 786 tests with 0 failures, 0 errors, and 3
  skipped. Commit \`42d7a630\` is pushed to \`medicare/main\`. This closes
  the bounded-query/query-count subgate for this representative endpoint;
  PostgreSQL staging latency budgets, broader endpoint coverage, and runtime
  load evidence remain open.
- Auth dependency-failure checkpoint (2026-09-10): refresh-session Redis
  access now maps connection/data-access failures to a fixed
  \`DependencyUnavailableException\`; REST responses use HTTP 503 without
  exposing connection details. Focused auth/exception tests passed 22/22 and
  the full backend regression passed 795 tests with 0 failures, 0 errors, and
  3 skipped. Replay rejection, token rotation, and account-state behavior
  remain unchanged. Real Redis outage/recovery and broader HTTP lifecycle
  evidence remain open.
- S2-02 rollback contract checkpoint (2026-09-10): release rollback contract
  tests passed 4/4, Git Bash syntax validation passed for the rollback and
  backup/restore scripts, and merged release Compose validation passed with
  process-only placeholder secrets and local immutable image digests. The
  rollback script requires explicit confirmation, backend/AI \`@sha256\`
  references, \`--no-build\`, and \`--pull never\`, and contains no
  \`down\`/Flyway repair path. A live rollback rehearsal was intentionally not
  executed because the script targets the live \`medicare-backend\` and
  \`medicare-ai\` containers and the workspace \`.env.prod\` does not contain
  operational secret values. Approved immutable artifact selection,
  representative pre-release data replay, canary decision logging, and a
  non-production/staging rollback execution remain open.
- Full backend regression checkpoint (2026-09-10): \`.\\mvnw.cmd -q test
  "-DskipITs"\` completed with 784 tests, 0 failures, 0 errors, and 3
  skipped. The run included the pagination guard and bounded governance audit
  query. Test-generated warning/error log lines were expected assertions or
  simulated downstream failures; Maven exited successfully.
- Recovery contract recheck (2026-09-10): backup metrics tests passed 2/2,
  rollback contract tests passed 2/2, and Git Bash syntax validation passed
  for \`infra/backup/backup.sh\`, \`infra/backup/restore.sh\`, and
  \`infra/release/rollback.sh\`. This validates source contracts only; an
  off-host scheduled run and representative production restore remain open.
- Android regression recheck (2026-09-10): \`.\\gradlew.bat
  testDebugUnitTest --no-daemon\` completed successfully, but Gradle reported
  the test task \`UP-TO-DATE\`. A forced rerun with
  \`--rerun-tasks\` terminated at \`:app:processDebugResources\` with Windows
  exit code \`1073807364\`, before test execution and without assertion output.
  The generated \`apps/android-legacy/.kotlin/\` artifact was removed and the
  code worktree is clean. Treat Android fresh-rerun evidence as OPEN until the
  resource-toolchain environment is stable; do not classify this as a source
  test failure or a pass.
- Android controlled rerun (2026-09-10): after isolating
  \`:app:processDebugResources\` with one worker, the full
  \`.\\gradlew.bat testDebugUnitTest --no-daemon --rerun-tasks --max-workers=1\`
  passed with XML reports showing 323 tests, 0 failures, 0 errors, and 0
  skipped. This closes the source/test regression checkpoint in a bounded
  environment; the earlier default-worker resource crash remains an
  environment/CI hardening item, not a product assertion failure.
- Android release artifact checkpoint (2026-09-10): \`.\\gradlew.bat
  assembleRelease --no-daemon --max-workers=1
  -PRELEASE_BACKEND_URL=https://release.invalid/\` passed. The build executed
  R8 shrinking, resource shrinking, release lint-vital, packaging, and HTTPS
  release URL validation; 53 tasks completed with no failures. The unsigned
  APK remained local and was not staged or pushed; generated \`.kotlin/\` was
  removed. Signing, real environment configuration, device install, and UAT
  remain release gates.
- The health-profile validation patch is committed and pushed as 5ce83897;
  focused profile tests passed 31/31 with no failures or errors.
- Family identifier guards, profile grant isolation, member-removal isolation,
  dependent-editing authorization, and account-deletion family isolation are
  committed and pushed as e5f66010, dbad4fa8, dc99ce54, 0a81381a, 5332f44c,
  and b7f9f7c0; focused family contract tests passed 40/40 and the focused
  authorization integration test passed 6/6 on H2 and 6/6 on PostgreSQL 16.13.
- Account deletion/retention focused reports previously inspected: 7 passing tests.
- Vaccination service transition checkpoint (2026-09-08): direct service calls
  with null/blank/unknown dose status now fail with a bounded BadRequestException
  before security or persistence access. Focused VaccinationServiceImplTest
  passed 15/15 and full backend passed 751/751 with 0 failures and 3 skipped.
  Commit 3696fba9 is on medicare/main.
- Auth/session boundary checkpoint (2026-09-08): malformed and blank refresh
  tokens now map to a bounded BadRequestException, while unexpected runtime
  failures remain observable as infrastructure errors. Focused
  AuthServiceImplTest plus AuthRouteSecurityIntegrationTest passed 35/35;
  full backend passed 752/752 with 0 failures and 3 skipped. Commit 3289e5cb
  is on medicare/main. The route fixture isolates Redis rate limiting so this
  evidence proves the token contract without masking Redis availability failures.
- Medication transition checkpoint (2026-09-08): check-in service calls now
  reject a null request or missing status before medication-log lookup,
  authorization, stock deduction, or persistence. Focused
  MedicationServiceImplTest passed 51/51; full backend passed 754/754 with
  0 failures and 3 skipped. Commit 4c06c64a is on medicare/main. Stock
  deduction/reversal, terminal medication protection, schedule regeneration,
  and typed-dose invariants remain covered; broader HTTP and race evidence
  remains open.
- Booking transition checkpoint (2026-09-08): create, schedule-confirm and
  reject service calls now reject missing payloads before authentication,
  repository lookup, appointment mutation or notification. Focused
  BookingServiceImplTest passed 24/24; full backend passed 756/756 with
  0 failures and 3 skipped. Commit 37cd6845 is on medicare/main. Schedule
  conflict, ownership, terminal-state and consultation transitions remain
  covered; broader HTTP, concurrency and runtime evidence remains open.
- Growth transition checkpoint (2026-09-08): growth record writes now reject
  a missing request before authorization, profile locking, repository access or
  notification. Focused GrowthRecordServiceImplTest passed 22/22; full backend
  passed 757/757 with 0 failures and 3 skipped. Commit f2c21cd8 is on
  medicare/main. Same-day upsert, date-of-birth/future-date rules, BMI and
  anomaly behavior remain covered; broader HTTP and concurrency evidence stays
  open.
- Appointment transition checkpoint (2026-09-08): appointment mutations and
  notes/member operations now reject non-positive IDs and missing write
  payloads before repository or authorization access. Focused
  AppointmentServiceImplTest passed 30/30; full backend passed 759/759 with
 0 failures and 3 skipped. Commit b23eb244 is on medicare/main. Existing
 date, terminal-state, ownership and booking-reconciliation coverage remains
 intact; broader HTTP and race evidence remains open.
 - Appointment transition recheck (2026-09-11): terminal appointments now
   reject member reassignment after access verification and before target
   profile lookup or save. Focused appointment matrix passed 39/39; full
   backend regression passed 860 tests with 0 failures, 0 errors, and 3
   skipped. Commit f73b34ad is on medicare/main; broader HTTP and race
   evidence remains open.
- Consultation transition checkpoint (2026-09-08): consultation message reads
  now reject non-positive thread IDs, and sends reject invalid thread IDs or
  missing payloads before authentication/repository access. Focused
  ConsultationMessageServiceImplTest passed 6/6; full backend passed 761/761
  with 0 failures and 3 skipped. Commit e8ccfc13 is on medicare/main.
  Participant/doctor verification, active-session gating and message limits
  remain covered; WebSocket/runtime/reconnect evidence remains open.
- Earlier full-suite and image-scan results are historical evidence, not proof
  of the current working tree or current release security posture.
- Release verdict: NOT READY; no defensible total completion percentage yet.
- Use PLANNED, IN_PROGRESS, IMPLEMENTED_UNVERIFIED, VERIFIED, BLOCKED, or DEFERRED.
  A checked historical task stays checked; stale evidence creates a revalidation
  task instead of silently rewriting history. Parent epics close only when all
  required children and acceptance gates pass.
- Every new checkpoint records owner, linked existing task, allowed files,
  business invariant, test command/result, commit or diff, review and next action.
- Track stabilization, release gates, optional migration and post-release work
  separately. Never count deferred migration/features against stability progress.

### S0 - Restore A Reviewable Baseline (P0)

- [x] PLAN-S0-01 [VERIFIED] (2026-09-08): finished the interrupted userId
  validation patch. Link: AUDIT-VALIDATION-001. The three health-profile service
  entrypoints reject null/non-positive user IDs before repository access; invalid
  dependent creation also rejects the request before family/security lookup.
  HealthProfileServiceImplTest passed 31/31; full backend "mvn test -DskipITs"
  passed 741/741 with 0 failures and 3 skipped. Diff review and "git diff --check"
  passed. Commit 5ce83897 was pushed to medicare/main.
- [x] PLAN-S0-02 [VERIFIED] (2026-09-10): reconcile open findings, especially AUDIT-B07, with
  current source and tests. Produce a local matrix of finding, affected flow,
  implementation status, evidence freshness and remaining verification.
  Exit: no duplicate tasks or unsupported completion claims in the active queue.
  - Recheck note (2026-09-09): stale findings for active-profile reminder
    queries, WEEKLY medication cadence, family join duplicate handling,
    cabinet-medicine uniqueness, HealthProfile versioning, and WebSocket
    unknown-destination denial are present in current source/tests. They must
    be treated as VERIFIED/IMPLEMENTED-UNVERIFIED only after their original
    evidence is linked; the remaining release gaps are deployment/runtime
    evidence rather than permission to reopen speculative patches.
  - Reconciliation matrix (2026-09-10; local-only):
    - Reminder queries now exclude soft-deleted profiles and the processors
      guard deleted profiles: IMPLEMENTED_UNVERIFIED. Source evidence:
      MedicationLogRepository, AppointmentRepository, and both reminder
      processors. A production-like notification replay remains open.
    - WEEKLY cadence now returns a seven-day step and has focused regression
      coverage: VERIFIED for the bounded schedule rule. Long-horizon rolling
      replenishment and deployment timezone evidence remain open.
    - Multi-family repository access uses list/composite-key APIs; duplicate
      family IDs are de-duplicated and concurrent join races translate to a
      domain conflict: VERIFIED by FamilyServiceRoleContractTest and
      FamilySecurityUtilTest.
    - Cabinet medicine uniqueness is protected by the forward-only V5
      normalized unique index, service-side locking, and idempotency records:
      VERIFIED at source/contract level; live concurrent PostgreSQL evidence
      remains under S1/S2 runtime gates.
    - HealthProfile optimistic versioning and WebSocket unknown-destination
      denial are present with contract tests: VERIFIED at code/test level;
      device/reconnect and live topology evidence remain open.
    - Unauthorized consultation errors are sent to the sender's private
      queue, and only article media is public; other media is resolved through
      the authorized controller/service path: VERIFIED at source/test level.
    - AUDIT-B07 remains split by its existing B07A/B07B/B07C entries; no
      duplicate patch is created. Reachable-screen, device and UAT evidence
      remain tracked by PLAN-S3-01 and PLAN-S4-01.

### S1 - Prove Core Business Invariants (P1)

- [x] PLAN-S1-01 [VERIFIED] (2026-09-17): multi-family/profile HTTP and database integration
  scenarios. Link: AUDIT-TEST-001, TASK-023A. Cover owner/admin/member/outsider,
  switching family, explicit grants and revocation, member removal, dependent
  editing, account deletion and concurrent membership/profile changes.
  Exit: expected status, response fields and persisted state verified in isolated
  PostgreSQL fixtures; cross-family access denied and authorized sharing preserved.
  Current checkpoint (2026-09-08): family/profile service contracts cover positive
  family/profile identifiers, multi-family profile precedence and family-role
  boundaries. FamilyServiceRoleContractTest passed 40/40. A Spring Boot H2
  integration fixture proves a member can belong to two families, a personal
  profile is visible only to a family with an active grant, revocation removes
  visibility, and an outsider is denied. A second scenario calls
  FamilyService.removeMember() and proves removal from family A revokes only
  family A profile access while family B membership and visibility remain active.
  A third scenario proves only an owner/admin in the owning family can edit a
  dependent; a regular member and a member of another family are denied. A
  fourth scenario runs the real account-deletion workflow for a member of two
  families: personal grants and memberships are removed, the account is
  anonymized, and a family-owned dependent remains visible to the remaining
  family member. A fifth scenario runs two concurrent member-removal
  transactions and proves family locking yields one successful removal and one
  controlled missing-resource outcome with no active grant left behind. The
  focused integration suite passed 6/6 on H2 and 6/6 on an isolated PostgreSQL
  16.13 container. Full backend passed 751/751 with 0 failures and 3 skipped.
  Commit 3696fba9 is on medicare/main; the authenticated HTTP boundary coverage
  is now pushed.
  - Runtime PostgreSQL recheck (2026-09-09): an isolated PostgreSQL 16.13
    disposable fixture ran FamilyProfileAuthorizationIntegrationTest with the
    current source and passed 6/6, including concurrent member removal and the
    MockMvc family/profile authorization boundary. The fixture was removed
    after the run; this strengthens PLAN-S1-01 evidence but does not close the
    remaining cross-domain HTTP/E2E matrix.
  - PostgreSQL authorization recheck (2026-09-10): the current source ran
    FamilyProfileAuthorizationIntegrationTest against a fresh PostgreSQL 16
    disposable container with the PostgreSQL driver/dialect explicitly
    selected and passed 7/7. This includes multi-family visibility,
    grant/revocation, outsider denial, dependent ownership, account deletion,
    concurrent member removal, and the authenticated MockMvc boundary. The
    fixture was removed after the run; this is real PostgreSQL evidence, but
    PLAN-S1-01 remains open for the broader cross-domain HTTP/E2E matrix.
  - Family/profile HTTP boundary expansion (2026-09-13): the focused H2
    integration suite passed 9/9 after adding a detail-route scenario for a
    member who belongs to two families: an active personal-profile grant is
    readable in the granted family and denied after switching to the other
    family. The same suite now exercises dependent writes through HTTP: the
    owning-family owner succeeds, a regular member is denied, and a member of
    another family is denied. This confirms the selected-family context is
    enforced consistently for both profile reads and dependent writes; source
    and PostgreSQL staging evidence for the broader cross-domain matrix remain
    open.
  - Cross-domain PostgreSQL matrix checkpoint (2026-09-10): commit
    \`8548499b\` parameterizes seven Spring integration suites so H2 remains
    the default while the same tests can run against an explicit PostgreSQL
    driver/dialect. The matrix passed 21/21 on H2 and 21/21 on PostgreSQL 16
    with 0 failures, errors, or skips, covering actuator security, auth route
    boundaries, article pagination, group/member pagination, group-request
    scoping, and governance query behavior. This strengthens S1-01 evidence;
    production-like HTTP/E2E and client rollout evidence remain open.
  - Disposable HTTP smoke checkpoint (2026-09-10): the current backend image
    was started against disposable PostgreSQL 16 and Redis, then exercised
    through the real HTTP port without printing response bodies. Health and
    public \`GET /articles/v2?page=0&size=30\` returned 200; unauthenticated
    family, community and admin-report v2 routes returned 401. Raw protected
    responses included \`X-Content-Type-Options: nosniff\` and no-store cache
    control. This is server-level status/header evidence only; authenticated
    multi-user E2E, concurrency, and client rollout evidence remain open.
  - Family/profile regression recheck (2026-09-10): the focused H2 batch
    \`FamilyProfileAuthorizationIntegrationTest, FamilySecurityUtilTest,
    HealthProfileServiceImplTest\` passed 56/56 with 0 failures, errors, or
    skips. The multi-family visibility and ownership boundary remains covered;
    local backend containers were healthy and \`/api/v1/actuator/health\`
    returned HTTP 200. Broader cross-domain HTTP/E2E evidence remains open.
  - Authenticated family/profile HTTP E2E checkpoint (2026-09-11): against
    the healthy Docker stack, three synthetic users completed registration,
    family creation, join-by-code, owner/member family reads, and profile
    pagination. The member could see the owner's provisioned profile while an
    outsider received HTTP 403; ownership transfer via the real POST route
    returned HTTP 200. Synthetic family data was removed in a transaction and
    all three accounts were deleted through the API with HTTP 200. No token,
    email, or response body was printed. Broader cross-domain HTTP/E2E,
    concurrency and client rollout evidence remain open.
  - Family-profile pagination checkpoint (2026-09-10): commit \`6d39bad8\`
    adds additive \`/families/{familyId}/health-profiles/v2\` pagination. The
    repository query applies privacy-grant visibility and excludes a personal
    profile when a family-owned profile for the same member exists, so database
    page counts preserve the existing deduplication rule. HTTP integration
    coverage proves total count, preferred family profile, and outsider denial;
    the full backend regression passed 818 tests with 0 failures, 0 errors, and
    3 skipped. Legacy route compatibility and representative PostgreSQL
    latency/query-count evidence remain open.
  Broader cross-domain HTTP/E2E evidence is tracked under PLAN-S1-02 and is
  outside the family/profile exit above.
- [x] PLAN-S1-02 [VERIFIED] (2026-09-18): bounded flow batches for
  auth/session recovery; medication/vaccination/growth/appointments;
  doctor/booking/consultation; and group/post/comment/moderation. The exit
  matrix is now evidenced by focused service/controller tests, PostgreSQL race
  tests, real Redis rotation/outage recovery, and disposable authenticated HTTP
  batches. Auth/session covered register/login/me, refresh rotation/replay,
  logout, dependency failure and account cleanup; health domains covered
  ownership, terminal transitions, idempotency and same-day/schedule races;
  booking/consultation covered doctor scope, duplicate replay, schedule
  conflict and thread provisioning; community covered visibility, moderation,
  reports and cleanup. Current full backend regression is 929/929 with zero
  failures/errors/skips. Realtime reconnect, client/device/UAT and release
  promotion remain separate S3/S4/S2 gates and are not claimed by this exit.
  Map to existing audit IDs rather than duplicating fixes.
  - Partial checkpoint (2026-09-08): vaccination create-plan input now has a
    fail-closed service boundary for status parsing; valid pending/completed
    transitions, rescheduling and completed-dose overwrite protection remain
    covered by the focused suite. Auth/session and the remaining domain matrices
    are still open.
  - Partial checkpoint (2026-09-08): refresh-token input handling now has a
    service and HTTP boundary contract for malformed/blank tokens, with
    rejection metrics preserved and no token-session revocation on malformed
    input. Refresh rotation/replay, logout, disabled-account recovery and
    Redis failure/recovery matrices remain open.
  - Runtime bounded auth batch recheck (2026-09-09): AuthRouteSecurityIntegrationTest,
    AuthServiceImplTest, and RefreshTokenSessionServiceImplTest passed 38/38 with
    zero failures. Evidence covers malformed refresh/logout rejection, route
    protection, hashed refresh-session storage, atomic consume/replay rejection,
    rotation failure propagation, and bounded auth metrics. Real Redis
    failure/recovery, disabled-account recovery, and broader HTTP lifecycle
    evidence remain open.
  - Auth account-state checkpoint (2026-09-10): refresh-token rotation now
    rejects inactive/locked/expired/credential-invalid accounts before JWT
  validation and revokes all sessions. The focused auth batch passed 39/39;
  commit \`0d53eed5\` is on \`medicare/main\`. Redis failure/recovery,
  replay/rotation, and broader HTTP/E2E evidence remain open.
  - Auth dependency-failure checkpoint (2026-09-10): Redis failures in
    refresh-session issue/consume/revoke operations fail closed through a
    fixed HTTP 503 contract, with focused coverage for all three operations.
  Focused auth/exception tests passed 22/22; full backend passed 795/795
  with 0 failures, 0 errors, and 3 skipped. Live outage/recovery and
  broader HTTP lifecycle evidence remain open.
  - Live Redis rotation/replay checkpoint (2026-09-11): against the rebuilt
    Docker PostgreSQL/Redis stack, a synthetic account returned register 201,
    first refresh 200, replay of the consumed refresh token 400, and rejection
    of the rotated token after replay 400, proving replay-triggered session
    revocation through the real Redis path. Cleanup account deletion returned
    200. Tokens and synthetic email were not printed; this is runtime evidence,
    not a substitute for Redis outage/recovery and broader lifecycle tests.
  - Live Redis outage/recovery checkpoint (2026-09-11): a synthetic account
    was created against the healthy Docker stack, the `medicare-redis`
    container was stopped, and a valid refresh request returned HTTP 503.
    Redis was restarted and became healthy; the same refresh flow returned
    HTTP 200 and the synthetic account was deleted with HTTP 200. No token,
    email, or response body was printed. This closes the real Redis
    dependency-failure subgate; broader authenticated HTTP lifecycle,
    disabled-account recovery, retry/race, and realtime evidence remain open.
  - Authenticated notification HTTP checkpoint (2026-09-11): a synthetic
    account completed notification page read, unread-count read, mark-all-read,
    unread-count recheck, and account deletion through the real Docker HTTP
    boundary. No notification body, token, or synthetic email was printed.
    This adds notification read/ack evidence; generated event delivery and
    client rendering remain open.
  - Community runtime fixture checkpoint (2026-09-11): the authenticated
    discover endpoint returned three groups but zero public/unjoined groups in
    the current local dataset. The synthetic account was deleted successfully.
    A group/post lifecycle was therefore not fabricated; it remains open until
    a disposable public-group fixture or approved seeded membership is
    available. No group or post was created.
  - Cabinet runtime precondition checkpoint (2026-09-11): a synthetic account
    registered successfully but had no family in /families/my-list/v2, so a
    cabinet lifecycle could not start without creating a family that has no
    delete endpoint. The account was deleted successfully; no cabinet,
    medicine, or family fixture was created. Cabinet HTTP/idempotency evidence
    remains open pending a disposable family fixture.
  - Partial checkpoint (2026-09-08): medication check-in now has a fail-closed
    service boundary for missing requests/status before authorization or stock
    mutation. Focused medication tests passed 51/51 and full backend passed
    754/754 with 0 failures and 3 skipped. Retry/race and HTTP boundary
    matrices for medication remain open.
  - Partial checkpoint (2026-09-08): booking service boundaries now reject
    missing create/schedule/rejection payloads before auth or persistence.
    Focused booking tests passed 24/24 and full backend passed 756/756 with
    0 failures and 3 skipped. Schedule conflicts, retries/races and HTTP
    boundary matrices remain open.
  - Partial checkpoint (2026-09-08): growth record service now fails closed on
    a missing write request before authorization or persistence. Focused growth
    tests passed 22/22 and full backend passed 757/757 with 0 failures and
    3 skipped. Same-day concurrent upsert and HTTP boundary evidence remain
    open.
  - Partial checkpoint (2026-09-08): appointment service now fails closed on
    invalid IDs and missing mutation payloads across update/cancel/complete,
    member assignment and result notes. Focused appointment tests passed
    30/30 and full backend passed 759/759 with 0 failures and 3 skipped.
    Cross-endpoint schedule/reconciliation races and HTTP evidence remain open.
  - Partial checkpoint (2026-09-08): consultation message service now fails
    closed on invalid thread IDs and missing send payloads before auth or
    persistence. Focused consultation tests passed 6/6 and full backend
    passed 761/761 with 0 failures and 3 skipped. WebSocket/runtime and
    reconnect evidence remain open.
  - Domain-flow regression checkpoint (2026-09-11): the bounded S1-02 service
    and controller batch passed 278/278 with 0 failures, errors, or skips
    across auth/session, medication, vaccination, growth, appointment, booking,
    group knowledge, and moderation. This is test-level evidence; HTTP lifecycle,
    Redis outage/recovery, retry/race, and realtime evidence remain open and the
    plan is not closed.
  - Growth same-day upsert race checkpoint (2026-09-11):
    `GrowthRecordConcurrencyIntegrationTest` ran two concurrent writes for the
    same profile/date and proved both transactions complete through the locked
    profile path while exactly one record remains. The test passed on the
    default H2 fixture and on disposable PostgreSQL 16; the final measurement
    is one persisted record with one of the two valid last-write values. This
    closes the bounded growth upsert race subgate; broader medication,
    appointment, booking, and cross-domain retry/race evidence remains open.
  - Booking schedule race checkpoint (2026-09-11):
    `BookingScheduleConcurrencyIntegrationTest` ran two pending offline bookings
    for the same doctor and exact slot concurrently. Deterministic doctor/patient
    locking produced exactly one APPROVED booking, one bounded slot CONFLICT,
    and one persisted appointment. The test passed on H2 and disposable
    PostgreSQL 16; broader booking retry/idempotency, HTTP lifecycle, and
    consultation/realtime evidence remain open.
-  Runtime HTTP probe checkpoint (2026-09-11): the healthy Docker stack returned
  actuator health 200 and article feed 200 for 10/10 requests; observed article
  latency was min 5.23 ms, average 12.18 ms, p95 68.04 ms, max 68.04 ms.
  Protected family, community, and admin-report routes returned 401 without
  authentication. This is a small local smoke sample, not the representative
  PostgreSQL/concurrency benchmark required to close S1-01/S1-03.
-  Concurrent article-feed sample (2026-09-11): 50 parallel requests with a
  throttle of 10 all returned HTTP 200; latency was min 5.43 ms, average
  39.25 ms, p95 175.91 ms, max 176.41 ms. The local database at measurement
  time contained 0 articles, 3 groups, 3 posts, 0 article comments, and 22
  users, so this is a sparse-environment smoke sample only, not a release
  performance budget or representative dataset benchmark.
- [ ] PLAN-S1-03 [IN_PROGRESS]: measure query counts and latency on representative
  synthetic datasets, validate pagination and costly-operation limits.
  Link: AUDIT-PERF-001, TASK-023C/D. Exit: agreed budgets and measured results;
  repository annotations or mocked tests alone do not prove performance.
  - Pagination-bound subgate (2026-09-10): global request-page size is bounded
    by \`API_MAX_PAGE_SIZE\` with an absolute maximum of 200; focused tests
    passed and local commit \`5a5e79c8\` records the guard. Runtime query-count
    and latency measurements are still required before this plan can close.
  - Community listing audit (2026-09-10): group posts and comments already
    use bounded Pageable queries, and governance logs use a fixed recent
    window. Versioned database-paged contracts now cover group directories,
    member directories, article feeds/comments, group-creation requests, and
    doctor/patient booking histories.
    Legacy list responses remain for compatibility and must be measured,
    rolled out, and deprecated deliberately; do not replace them with a
    silent top-N cap that could hide authorized records.
  - Community/group-post regression checkpoint (2026-09-10): the bounded
    suite covering \`CommunityKnowledgeServiceImpl\`, admin moderation,
    community module/fetch-plan contracts, migration contracts, and governance
    query-budget integration passed 104/104 with 0 failures, errors, or skips.
  Post approval/rejection, membership/moderation boundaries, duplicate
  reports, soft-deleted comment exclusion, and interaction count queries
  remain covered. This is source/test evidence; HTTP matrix, PostgreSQL
  representative latency, and the unbounded list contracts remain open.
- PostgreSQL governance performance checkpoint (2026-09-10): the existing
  205-row synthetic governance audit query was run against disposable
  PostgreSQL 16.13, returned the newest bounded 200 rows, and Hibernate
  statistics reported exactly one select. The focused integration test passed
  1/1 and the disposable database was removed. This closes the PostgreSQL
  query-count check for this representative endpoint only; broader endpoint
  latency/concurrency budgets and legacy list rollout evidence remain open.
- Family-profile pagination query-budget checkpoint (2026-09-11): the new
  `HealthProfilePaginationPerformanceIntegrationTest` populated 205 synthetic
  family profiles and verified page size 200, total 205, totalPages 2, and
  exactly two Hibernate query executions for the content/count pair. This
  closes only the bounded repository query-count subgate on the default H2
  profile; PostgreSQL staging latency/concurrency and broader endpoint budgets
  remain open.
   - PostgreSQL disposable performance checkpoint (2026-09-13): the same three
     performance integration tests ran against PostgreSQL 16 with the test
     datasource override and passed 3/3 with zero failures, errors, or skips.
     This strengthens the bounded query-count evidence for community posts,
     governance audit logs, and family-profile pagination. Staging/Neon
     latency under representative concurrent load and legacy-client rollout
     evidence remain open.
   - Performance integration batch checkpoint (2026-09-11): the existing
     CommunityGroupPostPagePerformanceIntegrationTest,
     GroupGovernanceAuditLogPerformanceIntegrationTest, and
     HealthProfilePaginationPerformanceIntegrationTest passed 3/3 with zero
     failures, errors, or skips. The batch exercises bounded content/count
     queries on synthetic H2 datasets and confirms the current query-budget
     guards. PostgreSQL latency/concurrency, representative network topology,
     and legacy-client rollout evidence remain open.
   - Community group pagination checkpoint (2026-09-10): additive
    \`/communities/v2\`, \`/communities/v2/my\`, and
    \`/communities/v2/discover\` contracts now use repository-level
    \`Pageable\` queries. Visibility, discoverability, membership exclusion,
    keyword/category filters, stable ordering, and count queries are evaluated
    in the database; response mapping batches member IDs, member counts, and
    latest posts for the page only. H2 integration coverage proves public,
    joined-private, and hidden-private group boundaries. Focused community
    coverage passed 83/83 and full backend regression passed 793 tests with
    0 failures, 0 errors, and 3 skipped. Legacy unversioned list endpoints
    remain for compatibility and still require client rollout/deprecation
    policy; legacy-client rollout/deprecation, representative PostgreSQL
     query-count/latency evidence, and costly-operation budgets remain before
     PLAN-S1-03 can close.
   - PostgreSQL integration matrix checkpoint (2026-09-10): the parameterized
     cross-domain suite passed 21/21 on PostgreSQL 16 after also passing 21/21
     on the default H2 matrix. This validates database-dialect behavior for
     the selected security, pagination, and governance flows, but it is not a
     latency/query-count benchmark; representative performance budgets remain
     open for PLAN-S1-03.
   - Datasource isolation checkpoint (2026-09-10): the same backend image was
     measured against a disposable local PostgreSQL/Redis fixture and the
     running Neon datasource. \`/articles/v2?page=0&size=30\` measured p95
     18.87 ms locally versus approximately 3.88 s on Neon over ten sequential
     samples; both returned HTTP 200. This is useful topology evidence, not a
     release benchmark: concurrency, representative dataset size, query
     counts, and the intended staging network still need to be measured before
     accepting the SLO. Do not patch the article query or switch production
     datasource based on this result alone.
  - Family-profile list review (2026-09-10): the legacy family profile read
    intentionally remains unchanged. Its privacy-grant query can return both
    personal and family-owned profiles for one member, then applies business
    deduplication before mapping. A naive database page would make page counts
    and member visibility incorrect; a safe v2 requires a query-level identity
    projection or a two-stage stable-ID design plus HTTP/client evidence. No
    silent top-N cap or speculative endpoint was added.
  - Vaccination history pagination checkpoint (2026-09-10): commit
    \`6884b46c\` adds additive \`/health-profiles/{id}/vaccinations/v2\`
    database pagination with stable createdAt/id ordering and page-only batch
    dose loading. Android now consumes page 0 with size 50 while preserving
    the existing vaccination UI state and legacy route. Full backend passed
    819 tests with 0 failures, 0 errors, 3 skipped; Android passed 323 tests
    with 0 failures, 0 errors, 0 skipped. Further page navigation, HTTP
     matrix, and representative PostgreSQL performance evidence remain open.
   - Legacy article-feed bound checkpoint (2026-09-11): commit
     \`31b4c624\` adds a contract test that keeps the compatibility article
     route tied to the repository's explicit \`findTop100...\` bound while the
     versioned route remains database-paged. Full backend regression passed
     865 tests with 0 failures, 0 errors, and 3 skipped. This prevents an
     accidental future removal of the legacy cap; client rollout/deprecation
     and representative PostgreSQL latency evidence remain open.
   - Appointment history pagination checkpoint (2026-09-10): commit
     \`6cd9f666\` adds additive \`/health-profiles/{id}/appointments/v2\` and
     \`/appointments/upcoming/v2\` contracts. Both reads use database-level
     pagination, explicit count queries, stable appointmentDate/id ordering,
     and preserve the existing profile-read authorization check. The legacy
     Android client remains unchanged because it currently splits one full
     list into upcoming/history in memory; client page navigation is a
     separate bounded rollout task. Focused appointment service coverage
     passed 32/32 and full backend regression passed 826 tests with 0
     failures, 0 errors, and 3 skipped. HTTP matrix and representative
     PostgreSQL performance evidence remain open.
   - Medicine-cabinet pagination checkpoint (2026-09-10): commit
     \`6ae2fff1\` adds additive \`/cabinets/{id}/medicines/v2\` pagination
     for the existing \`all\`, \`expired\`, and \`low-stock\` filters. Each
     branch uses a database-level query with an explicit count query and
     deterministic ordering; family membership authorization remains before
     data access. The legacy Android cabinet call remains unchanged because
     it receives the cabinet aggregate and filters locally; client page
     navigation requires a separate bounded state/UI task. Focused cabinet
     coverage passed 21/21 and full backend regression passed 827 tests with
     0 failures, 0 errors, and 3 skipped. HTTP matrix and representative
     PostgreSQL performance evidence remain open.
   - Family-invitation pagination checkpoint (2026-09-10): commit
     \`c85e9201\` adds additive \`/invitations/received/v2\` and
     \`/invitations/sent/v2\` contracts. Both reads preserve the existing
     recipient user/email or sender scope, pending-expiry filtering, and
     response mapping while adding database-level pagination, explicit count
     queries, and deterministic createdAt/id ordering. Legacy invitation
     routes and Android contracts remain unchanged for compatibility. Focused
     family service coverage passed 41/41 and full backend regression passed
     828 tests with 0 failures, 0 errors, and 3 skipped. HTTP matrix,
     PostgreSQL query-count/latency evidence, and legacy-client rollout remain
     open.
   - Multi-family selector pagination checkpoint (2026-09-10): commit
     \`edfdaf3d\` adds additive \`/families/my-list/v2\` pagination with
     explicit count and stable joinedAt/id ordering. The legacy
     \`/families/my-list\` response remains unchanged for Android
     compatibility. Family member counts are batched once per page to avoid
     N+1 queries, and the existing multi-family membership semantics remain
     intact. Focused family service coverage passed 42/42 and full backend
     regression passed 829 tests with 0 failures, 0 errors, and 3 skipped.
     HTTP matrix, PostgreSQL query-count/latency evidence, and legacy-client
     rollout remain open.
   - Admin doctor-verification pagination checkpoint (2026-09-10): commit
     \`4537235e\` adds additive \`/admin/doctor-verifications/pending/v2\`
     and \`/admin/doctor-verifications/doctors/v2\` contracts. Pending
     requests use database paging with deterministic createdAt/id ordering;
     doctor summaries batch-fetch verification records only for the current
     user page. Existing admin routes and response semantics remain unchanged
     for compatibility. Focused doctor-verification coverage passed 12/12 and
     full backend regression passed 830 tests with 0 failures, 0 errors, and
     3 skipped. HTTP matrix, PostgreSQL query-count/latency evidence, and
     legacy-client rollout remain open.
   - Admin moderation-report pagination checkpoint (2026-09-10): commit
     \`f2de085b\` adds additive \`/admin/reports/v2\` metadata while keeping
     the legacy \`/admin/reports\` response unchanged. Status filtering,
     deterministic createdAt/id ordering, and the 100-item page-size guard
     remain enforced; the new contract exposes totalElements/totalPages/last
     for client navigation. Focused moderation-controller coverage passed 8/8
     and full backend regression passed 831 tests with 0 failures, 0 errors,
     and 3 skipped. HTTP matrix, PostgreSQL query-count/latency evidence, and
     legacy-client rollout remain open.
   - Growth-chart pagination checkpoint (2026-09-10): commit \`a7332a56\`
     adds additive \`/health-profiles/{id}/growth-chart/v2\` paging with
     explicit page metadata and deterministic recordDate/id ascending order.
     The legacy chart route remains unchanged for Android compatibility; the
     v2 contract enforces the existing page-size ceiling and performs the
     profile authorization check before the database page query. Focused
     growth-service coverage passed 23/23 and full backend regression passed
     832 tests with 0 failures, 0 errors, and 3 skipped. HTTP matrix,
     PostgreSQL query-count/latency evidence, and legacy-client rollout remain
     open.

### S2 - Recovery, Privacy And Release Security (P1)

- [ ] PLAN-S2-01 [IN_PROGRESS]: TASK-008C authoritative-database encrypted backup,
  real off-host copy, scheduled-run evidence and measured representative restore.
  Exit: approved RPO/RTO met, PITR/WAL or equivalent proven where required.
  - Backup scheduler contract checkpoint (2026-09-10): commit
    \`a060e323\` adds tests for the systemd service/timer contract, including
    external-database and secondary-copy requirements, daily persistent
    scheduling, jitter and hardening. Backup/restore shell syntax passed and
    the backup test suite passed 4/4; real host scheduling, off-host storage,
    and representative restore evidence remain open.
  - Disposable restore rehearsal (2026-09-10): external PostgreSQL 16 and a
    disposable media volume were populated with non-sensitive markers. The
    production backup script created encrypted PostgreSQL/media archives and
    verified SHA-256 checksums; restore ran with
    \`MANAGE_APPLICATION_SERVICES=false\`, recovered both markers, and emitted
    \`status=SUCCESS rpo_age_sec=21/900 rto_elapsed_sec=3/14400\`. Live
    MediCare services remained healthy. This closes the script/format/restore
    rehearsal subgate; off-host separate-device copy, scheduled execution and
    production representative-data restore remain open.
  - Linux script compatibility checkpoint (2026-09-11): a real `bash:5.2`
    container initially rejected the Windows checkout at the first CRLF
    `case ... in` token. Adding `*.sh text eol=lf` to `.gitattributes`
    and normalizing the checkout made all backup/release/monitoring scripts
    pass `bash -n`; backup contract tests remained 4/4. Commit `023f61cc`
    is pushed to `medicare/main`.
  - Backup EOL regression guard (2026-09-11): the backup contract suite now
    asserts the repository-wide `*.sh text eol=lf` rule; backup tests passed
    5/5 and release compose contracts passed 5/5. Commit `ef822cee` is
    pushed to `medicare/main`.
- [ ] PLAN-S2-02 [IN_PROGRESS]: TASK-008D/TASK-025 isolated clean deployment, upgrade
  and immutable-image rollback rehearsal. Exit: preserved data, healthy services,
  forward-only migration compatibility and recorded rollback decision.
  - Contract checkpoint (2026-09-10): rollback contract tests passed 4/4,
    Git Bash syntax validation passed for release and backup/restore scripts,
    and merged release Compose validation passed with process-only placeholder
    secrets and local immutable digests. Live rollback was not executed because
    the script targets the live backend/AI containers. Staging/disposable
    rollback, representative data replay, approved artifact selection, and
    canary decision evidence remain open.
- Rollback guard checkpoint (2026-09-10): commit \`28fbeaa9\` adds a required
  \`ROLLBACK_SCHEMA_VERSION\` input and read-only Flyway preflight. The release
  script now fails before container replacement when the database schema is
  newer than the selected backend artifact. Git Bash syntax passed and the
  Compose/rollback contract batch passed 5/5; the patch is pushed to
  \`medicare/main\`. The selected version must come from the approved signed
  artifact manifest during a real release.
- Rollback operator-doc checkpoint (2026-09-10): public README release guidance
  now names the immutable image, explicit confirmation, and schema-version
  requirements. Commit \`3cc11642\` is pushed; no internal checklist or secret
  was included.
- Compatible rollback artifact checkpoint (2026-09-10): a rollback candidate
  built from commit \`adbe983a\` (after V38 was added) contained the same V38
  migration chain. In a disposable PostgreSQL 16 fixture, current image ->
  candidate image -> current image all reached HTTP health 200; a marker
  inserted before rollback remained present after both transitions and
  Flyway remained at schema version 38. The temporary image digest was
  \`sha256:9d71e8795a81f0aa965a73d5d0626900130ae08d58c7ac400acb0c3591cc0eaa\`
  and was removed after the rehearsal. This is valid artifact-level rollback
  evidence; release promotion still requires an approved immutable registry
  reference and decision record.
- Rollback fixture checkpoint (2026-09-10): the current image migrated a
  disposable PostgreSQL 16 database, a test-only marker survived switching to
  immutable local image \`f0123cbc...\` and then back to the current image, and
  both image boots reached healthy state. The older image emitted a warning
  that schema version 38 is newer than its latest available migration 37.
  Therefore data preservation and process recovery are demonstrated, but the
  rollback gate remains open until the exact migration artifact/version is
  aligned and a release-approved rollback decision is recorded. All fixtures
  were removed.
- [ ] PLAN-S2-03 [BLOCKED: PRODUCT DECISION]: TASK-022/TASK-008E retention,
  consent, account deletion and recovery-window policy. Prepare concrete options
  for owner approval; then verify enforcement, including restored backups.
  - Owner decision packet prepared (2026-09-18; no option selected):
    - Option A — immediate irreversible anonymization: retain the current
      implementation contract. Revoke sessions and memberships immediately,
      anonymize the account, soft-delete and detach personal profiles, revoke
      their active privacy grants, cancel their active operational records, and
      queue owned verification media for purge. No self-service recovery window.
    - Option B — bounded recovery hold: on confirmed deletion, revoke sessions
      and access immediately but retain a restricted tombstone/recovery record
      for an owner-approved window (suggested 7 or 30 days). Restore requires a
      documented support/admin workflow, revalidation of family ownership and
      privacy grants, and an audit event; purge/anonymize irreversibly at expiry.
    - Option C — legal-hold variant: use the immediate access revocation from
      Option A, but retain only explicitly classified clinical/audit records for
      an owner-approved retention period or legal hold. Personal identifiers,
      grants, credentials, and verification media follow the shortest approved
      purge path; legal holds require an owner, reason, scope, and expiry/review.
    - Required owner decisions: selected option, recovery-window duration (if
      applicable), retained record classes and periods, legal-hold authority,
      restore approver, audit/notification requirements, and whether existing
      deleted accounts are grandfathered. Implementation and restored-backup
      verification remain blocked until these decisions are recorded.
- [ ] PLAN-S2-04 [IN_PROGRESS]: TASK-023B and AUDIT-OBS-001 current secret,
  dependency/SBOM/image scans and sanitized runtime-log verification.
  Exit: findings resolved or explicitly accepted with ownership and expiry.
  - Dependency/image subgate (2026-09-11): Docker Scout scanned 192 packages
    in `medicare-medicare-backend:latest` and 64 packages in
    `medicare-medicare-ai:latest`; both reported 0C/0H/0M/0L. The temporary
    Scout archive was removed after the scan. Remaining work is current-secret
    rotation evidence, a longer representative runtime log-sink review, and
    deployment evidence.
  - Sanitized runtime checkpoint (2026-09-11): the last 15 minutes of backend
    logs contained 6 lines, 0 warning lines, 0 error-like lines, and 0
    secret-like matches under the release scan patterns. Prometheus reported
    both `medicare-backend` and `medicare-backup` targets `up` with empty
    `lastError`. This is a short healthy-window check, not a long-term log
    retention or alert-delivery proof.

### S3 - Client Completeness And React Native Readiness (P2)

- [ ] PLAN-S3-01 [PLANNED]: AUDIT-UI-001/B07 reachable-screen matrices by domain:
  loading, empty, error, offline, unauthorized, retry and success; reconcile
  localization, destructive confirmations and accessibility semantics.
  Exit: no reachable no-op or false-success flows; device evidence remains separate.
  - Android client build checkpoint (2026-09-11): `testDebugUnitTest` passed
    323/323 with 0 failures, errors, or skips across the current feature
    ViewModels, navigation guards, network/session state, and screen contracts;
    `assembleDebug` also passed. This proves compile/unit-test stability only.
    Instrumentation/device smoke remains open: the SDK `adb.exe` is present,
    but `adb devices` reports no attached device and no local emulator binary
    or AVD is available in the current environment.
  - Locale-formatting checkpoint (2026-09-11): four Android screens now use
    explicit locale rules for date and BMI formatting; the four
    `DefaultLocale` lint warnings disappeared. `lintDebug`,
    `testDebugUnitTest`, and `assembleDebug` passed again. Commit
    `15516650` is pushed to `medicare/main`.
  - Android lint checkpoint (2026-09-11): the first lint run exposed 18 errors
    in Compose resource access and Scaffold inset handling. The focused patch
    hoisted callback strings through `stringResource` and consumed
    `paddingValues` in all Vaccination content branches. `lintDebug`,
    `testDebugUnitTest`, and `assembleDebug` now pass. Source commit
    `76ffea9e` was pushed to `medicare/main`; the push returned
    `ba67cf7c..76ffea9e` successfully.
- [ ] PLAN-S3-02 [PLANNED]: tested client-neutral contracts for family context,
  profile visibility, token refresh/logout, errors, pagination, timezones,
  idempotency, uploads/OCR, event ordering and reconnect. Map screens to endpoints
  and permissions with synthetic fixtures and version/compatibility rules.
  Exit: handoff package and executable contract coverage usable by a new client.
- [ ] PLAN-S3-03 [DEFERRED UNTIL S1-S3 GATES]: revisit TASK-016A for React Native
  using the completed foundation. Historical native-client decision remains valid
  for current stabilization; readiness work is authorized, migration is later.
  If approved, execute TASK-016B/017 foundation, TASK-018 canary, TASK-019/020
  domain parity, TASK-021 verification. Retire legacy only after TASK-015 gates.

### S4 - Device Evidence And Release Promotion (P3)

- [ ] PLAN-S4-01 [DEFERRED UNTIL CODE STABILITY]: TASK-007/UAT-000..012 and
  TASK-027 device/realtime/TalkBack/large-font/background/session-expiry replay.
  Exit: approved device matrix and regression results, explicit client go/no-go.
- [ ] PLAN-S4-02 [PLANNED]: TASK-024/026 signed immutable candidate, public
  operator/user documentation, checksums, environment/signing verification.
- [ ] PLAN-S4-03 [PLANNED]: TASK-028/029 canary with monitoring and rollback
  authority, then v1.0 promotion only after S1-S4 required gates pass.
  TASK-030/031 feature growth remains outside stabilization scope.

### Local checkpoint 2026-09-15 - Android client regression rerun

- Scope: current native Android client regression, without React Native
  migration or feature expansion.
- Evidence: `testDebugUnitTest` rerun with `--rerun-tasks` passed 326/326 with
  0 failures, errors or skips; `lintDebug` completed successfully. The lint
  report still contains 123 warnings and 5 hints (mostly dependency/API
  deprecations, duplicate/unused assets and Compose modernization), so this
  is build/unit-test evidence rather than a zero-warning release gate.
- Remaining: device/emulator, process restoration, accessibility/TalkBack,
  offline/realtime and UAT evidence remain open under PLAN-S3-01 and S4.

### Local checkpoint 2026-09-15 - Compose primitive state cleanup

- Scope: numeric local state in medicine scheduling, vaccination scheduling,
  admin group requests and post detail screens.
- Patch: replaced boxed `mutableStateOf` numeric state with primitive
  `mutableIntStateOf`/`mutableLongStateOf`; screen behavior and API payloads
  remain unchanged.
- Evidence: Android `testDebugUnitTest --rerun-tasks` passed 326/326 with zero
  failures, errors or skips; `lintDebug --rerun-tasks` passed and the five
  `AutoboxingStateCreation` hints are gone. The remaining 123 lint warnings
  are tracked separately as deprecation/dependency/asset cleanup; device and
  UAT evidence remain open.

### Execution And Reporting

- Codex owns business analysis and acceptance. Use Antigravity CLI for bounded
  allowlisted tasks under ANTIGRAVITY_WORKFLOW.md; verify actual diffs and results.
  Never infer completion from the agent's narrative. Exclude secrets and real data.
- No calendar deadline is implied: schedule batches by dependency and evidence.
  Next implementation batch is S0, then S1 domain batches; prepare S2 decisions
  and S3 contracts alongside the relevant domain work.
- CI stays reversibly disabled until explicitly re-enabled. Run required checks
  locally; small local commits are allowed, push consolidated verified batches.
- Keep this checklist, internal audits, prompts and evidence local-only. Publish
  only necessary code/test/config and approved public user/operator documentation.
- Report verified gates, open defects, blocked decisions and evidence gaps per
  phase. Calculate a percentage only after S0 reconciliation defines the denominator.

## Operating Rules

- One task per Antigravity invocation.
- Read `ANTIGRAVITY_WORKFLOW.md` before any sub-agent task.
- No feature expansion while a stabilization or migration checkpoint is open.
- No broad refactor task; each task names its allowed files and tests.
- Preserve API contracts, database migration order, and security boundaries.
- Stop on the first failed checkpoint and record the blocker.

## Checkpoint Contract

- CP0: scope, risk, allowed files, and acceptance criteria are explicit.
- CP1: current code and call sites are inspected; no assumptions are accepted.
- CP2: minimal patch is implemented only inside the allowed scope.
- CP3: focused tests and relevant full tests pass.
- CP4: independent review checks the diff, behavior, and security.
- CP5: evidence is recorded; task is closed or returned with a blocker.

## Phase 0 - Reproducible Baseline

- [x] TASK-001: Re-run backend, AI, Android, Compose, and image baseline.
  - Scope: tests/build commands only; no product changes.
  - Acceptance: fresh evidence report, clean secret scan, no unexplained
    regression from the fresh-history root commit.
  - Status: COMPLETE
  - Checkpoint evidence (2026-08-09): Antigravity Gemini 3.6 Flash Medium
    completed the bounded read-only run. Backend: 208 tests passed. AI:
    13 unittest tests passed (pytest unavailable; fallback used). Android:
    testDebugUnitTest passed with 26 actionable tasks. Docker daemon reachable.
    Release build passed with a non-secret command-line HTTPS placeholder;
    no production URL or credential was saved. Local tracked-source heuristic
    secret scan found no high-confidence credential markers. No source files
    were changed by the audit.
  - Next gate: TASK-002 adds a dedicated CI secret scanner and dependency gates.
- [x] TASK-002: Add missing AI/security/dependency checks to CI.
  - Depends on: TASK-001.
  - Acceptance: CI validates backend, AI, Android, secrets, dependencies, and
    container image policy without using real credentials.
  - Subtask TASK-002A: COMPLETE. Added isolated AI unittest job with Python
    3.11 and pinned requirements; 13 tests passed in CP4/CP5.
  - Status: COMPLETE. GitHub Actions run `31325028881` passed backend, AI,
    Android, Gitleaks, and both Docker Scout image gates; backend reported
    `0C/0H` and no vulnerable packages at the configured threshold.
  - Public identity/documentation gates completed; next gate is TASK-005 authenticated E2E.

## Phase 1 - Public MediCare Identity

- [x] TASK-003: Rename public product metadata from CareNest to MediCare. COMPLETE (2026-08-10)
  - Scope: README, app display name, package identifiers only where contract
    allows; no database or Flyway rename.
  - Acceptance: no stale public brand/URL, builds remain green.
  - Evidence: Antigravity final patch audit PASS (46 files, 63 hunks);
    backend 208/208, AI 13/13, Android testDebugUnitTest and assembleDebug PASS.
  - CI: GitHub Actions run 31326489993 PASS; backend, AI, Android, Gitleaks,
    backend Docker Scout, and AI Docker Scout all succeeded.
  - Compatibility: Java/Kotlin packages, application/theme class names, Maven
    coordinates, database/Flyway, Docker identifiers, env keys, and AI schema
    names remain unchanged.
- [x] TASK-004: Repair public README encoding and local run instructions. COMPLETE (2026-08-10)
  - Depends on: TASK-003.
  - Acceptance: README renders correctly and commands use the MediCare repo.
  - Evidence: root/backend README strict UTF-8 PASS, Markdown structure PASS,
    Docker Compose merged config PASS, all documented paths/wrappers exist.
  - Review: Antigravity final patch audit PASS; no secret, internal document,
    stale version, shared credential instruction, or speculative deployment remains.
  - CI: GitHub Actions run 31327396706 PASS; backend, AI, Android, Gitleaks,
    backend Docker Scout, and AI Docker Scout all succeeded.

## Release Gate Model

- R0 Baseline: reproducible builds, CI, public identity, core E2E, and AI
  service authentication. COMPLETE through TASK-006.
- R1 Contract Freeze: release operations contract plus one canonical AI
  boundary. No folder moves or client rewrite before this gate.
- R2 Repository Refactor: move one path domain at a time and keep every build
  green. No product behavior changes in this gate.
- R3 Client Strategy: choose native Android, React Native, Flutter, or another
  bounded client path only after final paths and API/AI contracts are stable.
- R4 Mobile Parity: migrate bounded vertical slices only if a replacement
  client is approved; Android remains the behavior reference and rollback
  client until parity is proven.
- R5 Production Hardening: observability, recovery, retention, privacy,
  security, performance, and staging rehearsal.
- R6 Release Candidate: final device matrix, legacy retirement, signed builds,
  canary, rollback decision, and release.

Gate order is strict: R0 -> R1 -> R2 -> R3 -> R4 -> R5 -> R6. Work inside a
gate may be split into bounded subtasks, but a later gate cannot remove the
rollback path of an earlier one.

## Current-To-Release Critical Path

This section extends the existing checklist; it does not replace task states or
repeat completed work. The task checkboxes in the phase sections remain the
source of truth. As of 2026-08-13, the release client is native Android and the
replacement-client tasks remain conditional.

### Wave 1 - Finish Core Observability

Execution order for the remaining operations recovery gates: `TASK-008C` -> `TASK-008D` -> `TASK-008E`.

- Sanitize Google verifier failures and prove one bounded Google-login outcome
  per request without identity, token, provider response, or exception labels.
- Instrument the Java-to-AI boundary with bounded latency and outcome metrics;
  never export prompts, OCR text, model output, credentials, or raw URLs.
- Select a protected scrape/alert platform, provision dashboards from versioned
  configuration, and prove warning/critical delivery plus recovery resolution.
- Exit evidence: focused tests, full service suites, protected scrape probes,
  dashboard queries, synthetic alert delivery, and a clean sensitive-label
  review. Metrics existing in code without a working alert path do not close
  this wave.

### Wave 2 - Close Data Safety And Recovery

Execution order: `TASK-008C` -> `TASK-008D` -> `TASK-008E` -> close `TASK-008`.

- Make PostgreSQL and user-owned uploads durable, encrypted, access-controlled,
  and included in a measured restore drill against the RPO/RTO contract.
- Rehearse application rollback and forward-only Flyway recovery using both a
  clean database and a copy of representative pre-release data. Migration
  history must never be rewritten.
- Implement retention, account deletion, family/profile ownership cleanup, and
  audit-data handling as explicit transactional workflows with authorization
  and referential-integrity tests.
- Exit evidence: restore duration and integrity hashes, rollback decision log,
  migration probes, deletion/retention test matrix, and no orphaned or
  cross-family-visible records.

### Wave 3 - Freeze Release Risk And Public Contract

Execution order: `TASK-022` -> `TASK-023` -> `TASK-024`.

- `TASK-022` fixes consent, privacy, medical disclaimer, data-controller,
  support, and incident-escalation behavior before release-candidate copy is
  frozen.
- `TASK-023A` re-audits authorization and data isolation, including one account
  in multiple families, profile visibility among authorized family members,
  role changes, invitation/revocation, and cross-family denial.
- `TASK-023B` closes secret, dependency, SBOM, container, SAST, authentication,
  session, upload, and infrastructure findings without suppressing gates.
- `TASK-023C` proves rate limits and abuse controls for auth, AI, uploads,
  notifications, community, and other costly or externally reachable actions.
- `TASK-023D` establishes performance budgets and runs API, scheduler, database,
  AI-boundary, and mobile startup/critical-flow load or soak checks.
- `TASK-024` publishes only user/operator-facing release and open-source policy;
  internal audits, agent workflows, credentials, QA data, dumps, and operational
  evidence remain local-only.
- Exit evidence: no open P0/P1 finding, explicitly accepted P2 residual risk,
  green CI/security gates, approved privacy text, and named operational owners.

### Upgrade Decision Window

After `TASK-008` and before `TASK-025`, review `UPGRADE-001` through
`UPGRADE-004` independently. Admit an upgrade to the v1.0 train only when it
removes a support/security risk and passes its own rollback checkpoint; defer
nonessential churn until after v1.0. `UPGRADE-005` is an evidence roll-up of
`TASK-008`, `TASK-023`, and `TASK-025`, not permission for a second broad
hardening rewrite.

### Wave 4 - Production-Like Staging Rehearsal

Execution target: `TASK-025`.

- Deploy immutable backend and AI images from a clean checkout using only
  environment-managed secrets and production-equivalent configuration.
- Prove clean install, upgrade from the previous supported schema, seeded and
  representative-data migration, backup/restore, forward recovery, service
  restart, dependency outage, and rollback authority.
- Exercise health/readiness, dashboards, alerts, logs, correlation IDs, and
  runbooks without exposing health data or credentials.
- Exit evidence: one reproducible rehearsal report tied to commit, image digest,
  schema version, configuration revision, and measured SLO/RPO/RTO results.

### Wave 5 - Mobile Release Candidate And Device Gate

Execution order for the approved native client: `TASK-026` -> `TASK-007` ->
`TASK-027`.

- Build signed, reproducible release candidates with strict development,
  staging, and production separation; no secret may be embedded in the app.
- Validate install/upgrade, Google auth, refresh/logout, multi-family switching,
  authorized profile sharing, push, deep links, camera/OCR, permissions,
  offline/resume, accessibility, crash reporting, and realtime reconnect,
  ordering, deduplication, and stale-event behavior on the approved matrix.
- `TASK-027` records the final go/no-go decision. `TASK-015` is executed only if
  a replacement client has passed `TASK-021`; it remains deferred when native
  Android is the release client.
- Exit evidence: signed artifact checksums, signing custody record, device/OS
  matrix, store metadata, privacy declarations, and zero unresolved release
  blocker.

### Conditional Replacement-Client Path

Historical plan note: the previous TASK-016A decision selected native Android.
The product owner superseded that decision on 2026-10-16: V1 is RN-only and the
legacy Android app is reference-only, not a supported rollback client. Treat
the conditions below as historical planning text unless re-approved under the
current release objective above.

`TASK-016B` through `TASK-021` are not v1.0 blockers while the decision in
`TASK-016A` remains native Android. If that decision changes, insert those tasks
before `TASK-026`, keep `apps/android-legacy` buildable as the rollback client,
and require `TASK-021` parity before `TASK-007` and `TASK-015`.

### Wave 6 - Canary And v1.0 Promotion

Execution order: `TASK-028` -> `TASK-029`.

- Release the exact staging-approved artifacts to a bounded canary cohort;
  monitor SLOs, authentication rejection/error ratios, scheduler failures,
  AI-boundary outcomes, crashes, and support signals through a fixed observation
  window.
- Exercise the rollback decision path during the canary rehearsal. Promotion is
  blocked on unknown migration state, unavailable restore, broken alerting,
  abnormal privacy/security events, or an unresolved P0/P1 defect.
- Promote immutable artifacts only; tag `v1.0.0`, publish checksums, migration
  and rollback notes, known limitations, support ownership, and the post-release
  monitoring window.

### v1.0 Definition Of Done

- Every mandatory task through `TASK-029` is complete, except explicitly
  conditional client-migration/retirement tasks that remain documented as
  deferred and do not weaken the selected native release path.
- CI is green from a clean checkout; focused, full, migration, contract,
  security, image, and device evidence is tied to the release commit.
- No credential or internal-only document is tracked, packaged, logged, exposed
  by metrics, or published with release artifacts.
- Production data has a tested encrypted backup/restore path; schema and app
  recovery have measured, owner-approved procedures.
- Dashboards and alerts are live, release SLOs are queryable, rollback authority
  is available, and the canary observation window passes.
- The main commit, release tag, mobile artifact, backend image, AI image, SBOMs,
  checksums, and public release notes identify the same immutable release.

## Product UI/UX And Business Logic Audit Gate (2026-08-13)

This gate is additive. It does not replace or reopen completed tasks above. The
audit was read-only and used local source evidence plus independent review
cross-checks. No source was sent to an external agent during this audit.

### Release Decision

- Status: OPEN; not release-ready.
- No confirmed cross-family data leak was found in the inspected authorization
  path: family membership and personal-profile grants are checked. This is a
  positive finding, but it still requires the explicit matrix in `TASK-023A`.
- The next task is blocked until all P1 items below have a bounded owner,
  allowed-file list, focused tests, and CP0-CP5 evidence.
- Realtime testing remains deferred until the core contract is repaired, as
  requested. The realtime protocol findings are therefore tracked, not tested
  as a release gate in this audit.

### P1 - Must Close Before Release-Candidate Work

- [x] `AUDIT-CORE-001`: remove `-1`/`0` invalid profile sentinels from Android
  navigation and repository mapping; make `GuardedProfileRoute` validate the
  profile and route invalid state to an explicit recovery UI. Evidence: tests
  proving no health request or screen starts with an invalid ID.
  - Completed: profile-dependent navigation now rejects missing/non-positive
    IDs with a visible recovery message; profile setup resolves a missing
    session ID from `/health-profiles/me`; family mappings reject invalid IDs.
  - Verification: `testDebugUnitTest` passed on 2026-08-13, including profile
    access guard and family repository ID-contract tests; sentinel scan returned
    no profile navigation/API fallback using `-1`.
   - Follow-up 2026-09-04: consultation inbox no longer substitutes `-1L` when session user ID is absent; patient-side rendering requires a real ID. Android full unit suite passed. Local commit `ab6fd7bb`.
   - Follow-up accessibility 2026-09-04: booking doctor selection and date/time picker controls now expose RadioButton/Button semantics; consultation inbox cards expose Button semantics. Full Android unit suite passed. Commits `d8e50b1f`, `fa9b9873`, `ab6fd7bb`, `0a2f6914` are code-only.
   - Follow-up 2026-09-04: family profile lists now return at most one non-dependent profile per member and prefer the family-scoped profile over a shared personal profile; dependent profiles remain distinct. Focused health-profile tests passed 27/27 and full backend passed 678/678 with 0 failures and 3 skipped. Local commit `5a2ac096`.
- [x] `AUDIT-CORE-002`: prevent medical writes from inventing height/weight
  values and preserve dependent/child profile semantics during edit. Missing
  measurements must remain missing or be rejected; an edit must not silently
  turn a dependent profile into a personal profile.
  - Completed: backend growth writes now keep an unavailable measurement and
    BMI as
ull` instead of manufacturing `160 cm / 55 kg`; Android profile
    edits send no `isChild` transition, so the backend preserves the stored
    dependent/personal classification.
  - Verification: Android `testDebugUnitTest` passed; backend targeted health
    profile tests passed `11/11`; full backend suite passed `255/255` on
    2026-08-13.
- [x] `AUDIT-SESSION-001`: make refresh single-flight, define the refresh-failure
  session-expired event, and verify logout, expiry, retry, and concurrent 401
  behavior. The app must leave protected navigation deterministically after
  unrecoverable expiry.
  - Completed: Android uses a generation-aware single-flight refresh
    coordinator; concurrent `401` responses reuse one refresh result, stale
    refreshes cannot overwrite or expire a newer login, and a rejected retry
    terminates the current session without an authentication loop.
  - Failure policy: invalid/revoked credentials (`400/401/403`) clear only the
    matching session and emit `SessionEvent.Expired`; rate limits, network
    failures, and `5xx` responses preserve credentials for a later retry.
  - Verification: Android `testDebugUnitTest` passed on 2026-08-13; coordinator
    tests passed `9/9` and generation/logout race tests passed `4/4`.
- [x] `AUDIT-AUTH-001`: canonicalize email at registration/login/reset,
  eliminate forgot-password account enumeration, and add OTP attempt/rate
  limits with tests. Decide and document whether email verification gates login.
  - Completed: account emails are trimmed/lowercased across registration,
    password login/reset, Google login, JWT user lookup, and dev/QA seed paths;
    migration `V18` canonicalizes existing rows, aborts on collisions, and adds
    a database check constraint.
  - Password reset: the endpoint returns one generic success response, mail is
    queued on a bounded async executor, Redis keys hash the email, OTP values are
    password-hashed and single-use, requests have per-email cooldown/hourly
    quotas, and the challenge locks after five invalid attempts.
  - V1 policy: local email verification remains informational and does not gate
    login until a complete verification/resend workflow exists. Google accounts
    remain provider-verified.
  - Verification: auth service tests passed `29/29`; full backend suite passed
    `265/265` on 2026-08-13, including controller, mail boundary, rate-limit,
    canonicalization, and migration contract tests.
- [x] `AUDIT-FAMILY-001`: define and implement the family lifecycle contract:
  leave family, remove member, transfer ownership, revoke profile visibility,
  invitation cancellation, and behavior when one user belongs to multiple
  families. Preserve authorized member profile viewing while making revocation
  family-specific and auditable.
  - Contract implemented: owner must transfer before leaving; owner/admin/member
    permissions are enforced; all lifecycle mutations lock the family row; target
    family membership is validated; invitation cancellation is pending-only.
  - Personal-profile grants are revoked only for the departing/removed user in
    the affected family. Lifecycle actions are stored without secrets.
  - Invitation accept/reject/cancel states are serialized; stale invitations
    become idempotently accepted when the user already joined by another path.
  - Verification: family contract and migration tests passed `20/20`; full
    backend suite passed `278/278` on 2026-08-13. Antigravity final read-only
    verification returned PASS with no remaining P0, P1, or P2 findings.
  - Follow-up 2026-09-07: generic health-profile reads now honor the active
    X-Family-Id context. Dependent profiles must belong to the selected
    family, and personal-profile grants are checked only in that selected
    family; requests without a family context retain legacy any-family
    compatibility. Multi-family isolation contract tests passed 9/9 and the
    full backend suite passed 720/720 with 0 failures and 3 skipped.
- [x] `AUDIT-DATA-001`: enforce database-level uniqueness/idempotency for
  personal profiles and same-profile growth records where the business rule
  requires it; add race-condition tests instead of relying only on service
  checks.
  - Added V20 precondition guards and PostgreSQL partial/compound unique
    indexes for active personal profiles and same-profile growth dates.
  - Growth writes now lock the profile row and upsert same-day records; missing
    DOB is handled without a runtime crash. Generic child creation is rejected
    in favor of the authorized dependent workflow.
  - Soft-deleting a profile revokes its active privacy grants; concurrent
    personal-profile conflicts map to a stable domain conflict.
  - Verification: focused data suite passed `21/21`; full backend suite passed
    `285/285` on 2026-08-19. Antigravity Gemini 3.7 Flash Medium final audit
    returned PASS with no remaining P0, P1, or P2 findings.
- [x] `AUDIT-PRIVACY-001`: replace sample Android backup/data-extraction rules
  with an explicit policy that excludes tokens, active family/profile context,
  and other sensitive state.
  - `backup_rules.xml` and Android 12+ `data_extraction_rules.xml` now exclude
    all `sharedpref` state from legacy backup, cloud backup, and device transfer;
    cloud backup also requires encryption capabilities. This prevents token
    leakage and avoids restoring Keystore-bound encrypted preferences without
    their device key.
  - Verification: Android `testDebugUnitTest` passed; the XML contract suite
    passed 2/2. Antigravity Gemini 3.7 Flash Medium read-only patch review
    returned PASS with no P0/P1/P2 findings. Physical restore/install replay is
    deferred to the release UAT/device gate and is not claimed complete here.
- [x] `AUDIT-API-001`: replace websocket error messages encoded as synthetic
  IDs with an explicit error event and review all client state transitions
  before enabling realtime release testing.
  - Consultation errors now use a typed `threadId/code/message/retryable` event
    over the private `/user/queue/consultation-errors` destination. Android
    filters by active thread and updates only the error state; normal message
    deduplication and reconnect behavior remain unchanged.
  - Verification: backend full suite passed `285/285`; Android
    `testDebugUnitTest` passed; Antigravity Gemini 3.7 Flash Medium read-only
    review returned PASS with no P0/P1 findings. Realtime device/UAT testing
    remains deferred to the final release gate.
- [ ] `AUDIT-UI-001`: complete reachable-screen state matrices for loading,
  empty, error, unauthorized, offline, retry, and success states; wire every
  reachable no-op action or explicitly remove/defer it.
  - `UI-001A` complete: medical profile loading failures now render a bounded
    error/retry state instead of an editable blank form. Verification: Android
    `testDebugUnitTest` passed; Antigravity Gemini 3.7 Flash Medium review
    returned PASS with no P0/P1/P2 findings. Remaining screens are still open.
  - `UI-001B` complete: Family Picker now tracks invitation loading/failure,
    preserves previously loaded invitation data on partial failure, and shows
    a bounded retry state instead of a false empty state. Verification: Android
    `testDebugUnitTest` passed; Antigravity Gemini 3.7 Flash Medium read-only
    review returned PASS with no P0/P1/P2 findings. Commit `87dcafc` pushed to
    `medicare/main`.
  - `UI-001C` complete: Home Dashboard errors now render a bounded retry state
    instead of a dead-end message. Verification: Android `testDebugUnitTest`
    passed; Antigravity Gemini 3.7 Flash Medium read-only review returned PASS
    with no P0/P1/P2 findings. Commit `4baa4b9` pushed to `medicare/main`.
  - `UI-001D` complete: appointment cancel/complete failures are now exposed
    through state, shown with a resync action, and duplicate actions are
    disabled while a request is pending. Verification: Android
    `testDebugUnitTest` passed; Antigravity Gemini 3.7 Flash Medium follow-up
    review returned PASS with no P0/P1/P2 findings. Commit `ce81ac9` pushed to
    `medicare/main`.
-  `UI-001E` complete: Post detail comment action now scrolls to the comment section; the prior reachable no-op callback was removed. Android full unit suite passed on 2026-09-02. Local commit `ce3a6894`.
-  `UI-001F` complete: PostCard like/comment controls expose merged Button semantics while retaining existing interaction callbacks. Android full unit suite passed on 2026-09-02. Local commit `ce3a6894`.
- UI-001G complete (2026-09-03): removed the editable emergency-contact field that was ignored by the personal-profile endpoint; email is read-only until a supported contract exists. The emergency-contact workflow remains in UserMedical with backend validation. Android full unit suite passed. Local commit 4dc8ddf9.
- UI-001H partial (2026-09-05): admin audit and current-user status badges are now static labels instead of disabled no-op click controls; full Android testDebugUnitTest passed. Commit `2f5e8568` pushed; remaining screen matrices and device checks stay open.
  - UI-001I partial (2026-09-06): notification center now rejects invalid/unknown notification IDs, ignores mark-read and mark-all responses from a superseded refresh, and clears action loading after stale/success/failure paths without losing valid rollback state. Focused NotificationsCenterViewModelTest (13 tests) and full Android testDebugUnitTest passed. Device accessibility/UAT and remaining screen matrices stay open.
  - UI-001J partial (2026-09-06): vaccination tracker now hides create-vaccination actions for invalid profile IDs and avoids applying scaffold insets twice; VaccinationViewModel rejects non-positive profile/dose IDs and ignores stale administer failures after profile changes. Focused VaccinationViewModelTest (12 tests) and full Android testDebugUnitTest passed. Device/UAT evidence and remaining screen matrices stay open.
  - UI-001K partial (2026-09-06): medication schedule toggle now rejects non-positive or unknown log IDs before optimistic state mutation or backend calls; focused MedicineViewModelTest (18 tests) and full Android testDebugUnitTest passed. Device/UAT evidence and remaining screen matrices stay open.
  - UI-001L partial (2026-09-07): medicine schedule entrypoints now reject invalid profile/schedule IDs, and schedule-list responses are ignored after a newer profile request. Focused MedicineViewModelTest (20 tests) and full Android testDebugUnitTest passed. Device/UAT evidence and remaining screen matrices stay open.
  - UI-001M partial (2026-09-07): notification rows with unknown types or invalid group targets now finish as a safe consumed action instead of remaining unread behind an unhandled no-op; no route is guessed and no unauthorized target is opened. Focused NotificationRoutingTest/NotificationsCenterViewModelTest (17 tests) and full Android testDebugUnitTest passed. Device accessibility/UAT and remaining screen matrices stay open.

- UI-001N partial (2026-09-07): notification lists now fail closed by filtering non-positive notification IDs before sorting/rendering; derived unread counts exclude malformed rows. Focused NotificationsCenterViewModelTest and full Android testDebugUnitTest passed; local commit `c81c9f59`. Device accessibility/UAT and remaining screen matrices stay open.

  - UI-001O partial (2026-09-07): ChatViewModel now fails closed for non-positive group IDs without starting observers, history/preview loads, or websocket connections; the unrecoverable error state offers a Back action instead of a retry no-op. Focused ChatViewModelTest and full Android testDebugUnitTest passed. Device/UAT evidence remains open.

- UI-001P partial (2026-09-07): DoctorProfileViewModel now fails closed for non-positive doctor IDs before repository/API access, so malformed notification/wiki/navigation targets cannot trigger a doctor lookup. Focused DoctorProfileViewModelTest and full Android testDebugUnitTest passed; device/UAT evidence remains open.
- UI-001Q partial (2026-09-08): UserMedicalViewModel now fails closed for non-positive profile IDs across profile/growth reads and medical/growth writes, clearing stale profile data and avoiding repository/API calls. Focused UserMedicalViewModelTest and full Android testDebugUnitTest passed; device/UAT evidence remains open.
- UI-001R partial (2026-09-08): Admin user-management pagination now renders an append-load failure with a bounded retry action instead of silently stopping after already loaded rows. Android full testDebugUnitTest passed; device accessibility/UAT and remaining screen matrices stay open.
- UI-001S partial (2026-09-08): Admin moderation pagination now renders an append-load failure with a bounded retry action instead of silently stopping after already loaded reports. Android full testDebugUnitTest passed; device accessibility/UAT and remaining screen matrices stay open.
- UI-001T partial (2026-09-08): Moderation empty-state rendering now defers to append-error state when the initial visible result is empty, preventing contradictory empty/error messaging. Full Android testDebugUnitTest passed; device accessibility/UAT and remaining screen matrices stay open.
- UI-001U partial (2026-09-08): Admin group-request approve/reject/freeze/unfreeze flows now await the data refresh in the same coroutine, preventing success banners and acting-state flags from being overwritten by a nested load. Focused AdminGroupRequestsViewModelTest and full Android testDebugUnitTest passed; device/UAT and remaining screen matrices stay open.

- [x] `AUDIT-UI-002`: decide whether appointment scheduling and AI Care are in
  v1 scope. A reachable screen saying “feature under development” is a release
  blocker; an out-of-scope feature must be hidden from navigation and tracked
  as deferred.
  - Scope decision recorded: appointment scheduling is in v1 and uses the
    production-backed `AppointmentListScreen` flow. AI Care remains deferred
    until a real provider and medical safety validation are available; its
    current reachable tab is an explicit disabled state with a redirect to
    doctor consultation, not a fake or unfinished workflow.

### P2 - Must Close Before Public v1.0 Promotion

- [ ] `AUDIT-ACCESS-001`: add content descriptions/roles/test tags for
  actionable Compose controls, replace clickable text used as primary actions,
  and run TalkBack plus large-font checks on the critical flows.
  - `ACCESS-001A` complete: Home Dashboard clickable family/member/shortcut/task
    controls and Appointment filters now expose Button/Tab semantics including
    selected filter state. Verification: Android `testDebugUnitTest` passed;
    Antigravity Gemini 3.7 Flash Medium review returned PASS with no P0/P1/P2
    findings. TalkBack and large-font device checks remain open. Commit
    `91400a7` pushed to `medicare/main`.
  - `ACCESS-001B` complete: FamilyFlow top-level tabs now expose `Role.Tab` and
    the selected state to accessibility services. Android `testDebugUnitTest` passed;
    device TalkBack and large-font checks remain open. Local commit `e43d12eb`.
  - `ACCESS-001C` complete: group post tabs now expose `Role.Tab` and selected
    state to accessibility services. Android full unit suite passed on 2026-09-02;
    device TalkBack and large-font checks remain open. Commit `b50c1f66`.

  - `ACCESS-001D` complete: PostCard like/comment actions expose merged Button semantics for accessibility services. Device TalkBack and large-font checks remain open. Local commit `ce3a6894`.
  - ACCESS-001E partial (2026-09-04): FamilyPicker add/select/bottom-sheet actions now expose Role.Button semantics; Android full unit suite passed. TalkBack and large-font device checks remain open.
  - ACCESS-001F partial (2026-09-04): Community top-level Wiki/Groups tabs now expose Role.Tab and selected state. Android full unit suite passed. TalkBack and large-font device checks remain open.
  - ACCESS-001G partial (2026-09-04): ProfileScreen medical-record, date-picker, logout, select-field, and settings actions now expose Role.Button semantics. Android full unit suite passed; device TalkBack and large-font checks remain open.
  - ACCESS-001H partial (2026-09-04): AddAppointmentScreen date and time selectors now expose Role.Button semantics; Android full unit suite passed. Device TalkBack and large-font checks remain open.
  - ACCESS-001I partial (2026-09-04): AddMedicine OCR entry and medicine-unit selectors now expose Button semantics, with selected state on unit options; Android full unit suite passed. Device TalkBack and large-font checks remain open.
  - ACCESS-001J partial (2026-09-04): MedicineScreen quick actions, cabinet rows, and sheet actions now expose Button role and content descriptions derived from visible labels. Android full unit suite passed; device TalkBack and large-font checks remain open. Local commit `c477a1c2`.
  - ACCESS-001K partial (2026-09-04): MedicineScheduleScreen medication-log rows now expose checked state through Checkbox toggle semantics while preserving the existing toggle callback. Android full unit suite passed; device TalkBack and large-font checks remain open. Local commit `c44cddb5`.
  - ACCESS-001L partial (2026-09-04): GroupPostPanes author, like, and comment actions now expose Button semantics with merged descendants where appropriate. Android full unit suite passed; device TalkBack and large-font checks remain open. Local commit `1359408a`.
  - ACCESS-001M partial (2026-09-04): GroupPostDetailScreen and CommunityWikiScreen doctor-author, like, and comment actions now expose Button semantics with merged action descendants. Android full unit suite passed; existing icon deprecation warnings remain unrelated. Device TalkBack and large-font checks remain open. Local commit `638f15a0`.
  - ACCESS-001N partial (2026-09-04): BookingCenterPane doctor cards now use RadioButton selectable semantics and expose selected state without changing booking selection behavior. Android full unit suite passed; device TalkBack and large-font checks remain open. Local commit `d8e50b1f`.
  - ACCESS-001O partial (2026-09-04): ConsultationInboxPane thread cards now expose Button semantics for opening a consultation room. Android full unit suite passed; device TalkBack and large-font checks remain open. Local commit `fa9b9873`.
- ACCESS-001P partial (2026-09-07): FamilyChat family selection/back controls, registration policy navigation, and admin summary cards now expose Button semantics without changing callbacks. Full Android testDebugUnitTest passed; TalkBack, large-font and device evidence remain open. Local commit `80d5f5d7`.

- ACCESS-001Q partial (2026-09-07): eKYC document preview, booking type options, group type options, and group-directory cards now expose Button/RadioButton selection semantics without changing actions. Full Android testDebugUnitTest passed; TalkBack, large-font and device evidence remain open. Local commit `aa9c50d8`.

- ACCESS-001R partial (2026-09-07): medical shortcut cards in UserMedicalScreen now expose Button semantics while preserving navigation callbacks. Full Android testDebugUnitTest passed; TalkBack, large-font and device evidence remain open. Local commit `c4c82888`.

- [ ] `AUDIT-LOCALIZE-001`: move user-facing Android strings out of Kotlin into
  resources, repair encoding, and define the supported locale policy.
  - `LOCALIZE-001A` complete: Family management titles, role labels, invitation statuses, action labels, validation text, and accessibility descriptions now use Android resources. ViewModel message contracts and backend authorization were unchanged.
  - Verification: focused FamilyViewModelTest and full Android testDebugUnitTest passed on 2026-09-03; remaining screens and locale policy stay open.
  - `LOCALIZE-001B` complete: FamilyPicker title, add-family actions, joined-family section, received-invitation copy, sender label, and accept/reject actions now use Android resources. State, authorization, and API contracts were unchanged.
  - Verification: full Android `testDebugUnitTest` passed on 2026-09-03; remaining screens, locale policy, and device accessibility checks stay open.
  - LOCALIZE-001C partial (2026-09-04): admin user-list, dialog, status, and audit copy now uses Android resources; Android full unit suite passed. Remaining screens and locale policy stay open.
  - LOCALIZE-001D partial (2026-09-04): notification center titles, state copy, group labels, and unread count now use Android resources; notification rows expose Button semantics. Android full unit suite passed. Remaining screens, locale policy, and device checks stay open.
  - LOCALIZE-001E partial (2026-09-04): FamilyPicker empty/error states, create/join options, member summary, and role labels now use Android resources; Android full unit suite passed. Remaining screens and locale policy stay open.
  - LOCALIZE-001F partial (2026-09-04): Community top-level tab labels and UserMedical placeholder copy now use Android resources; XML parsing and Android testDebugUnitTest passed. Remaining screens and locale policy stay open.
  - LOCALIZE-001G partial (2026-09-04): AddMedicineScreen title, OCR/manual-entry copy, validation copy, expiry guidance, and action feedback now use Android resources; XML parsing and Android full unit suite passed. Remaining screens and locale policy stay open.
  - LOCALIZE-001H partial (2026-09-04): AddAppointmentScreen labels, placeholders, profile/schedule validation copy, and save feedback now use Android resources; existing date/time Button semantics remain intact. Android full unit suite passed. Remaining screens and locale policy stay open.
  - LOCALIZE-001I partial (2026-09-04): MedicineScheduleScreen state copy, session labels, progress text, retry/back actions, and delete descriptions now use Android resources; retry safe-call warning was removed. XML parse and Android full unit suite passed. Local commit `8560c182`.
  - LOCALIZE-001J partial (2026-09-04): SocialFeedScreen and PostDetailScreen loading, retry, empty, action feedback, and accessibility copy now use Android resources; XML parse and full Android unit suite passed. Local commits `855d2d97`, `fba72371`.
  - LOCALIZE-001K partial (2026-09-04): PostCard, CommentItem, and CommentInputBar labels now use Android resources; reply action exposes Role.Button semantics and social interaction labels are localized. Full Android unit suite passed. Local commit `8630efc8`.
- LOCALIZE-001M partial (2026-09-07): PatientBookingCenterScreen now sources its title, back/retry actions, empty-state copy, and appointment CTA from Android resources; XML parsing and full Android testDebugUnitTest passed. Remaining booking-card strings, locale policy, device accessibility and UAT evidence stay open.
- LOCALIZE-001N partial (2026-09-07): AppointmentListScreen now sources filters, profile/empty/error states, destructive-action confirmations, status labels, Toast copy and icon content descriptions from Android resources; XML parsing and full Android testDebugUnitTest passed. Remaining appointment detail strings, locale policy, device accessibility and UAT evidence stay open.
- LOCALIZE-001O partial (2026-09-07): UserMedicalScreen now sources personal/vitals/health/emergency/growth form labels, placeholders, actions and growth empty/error/trend states from Android resources; XML parsing and full Android testDebugUnitTest passed. Emergency summary copy, remaining medical detail strings, locale policy, device accessibility and UAT evidence stay open.
- LOCALIZE-001P partial (2026-09-08): AdminModerationScreen visible dialog/report-card copy now uses Android resources, including dynamic content labels and preview accessibility text. XML parsing and full Android testDebugUnitTest passed; remaining screens, locale policy, device accessibility and UAT evidence stay open.
- LOCALIZE-001Q partial (2026-09-08): AdminEkycScreen tabs, loading/error/empty states, rejection dialog, actions and preview accessibility copy now use Android resources. XML parsing and full Android testDebugUnitTest passed; remaining screens, locale policy, device accessibility and UAT evidence stay open.
- LOCALIZE-001R partial (2026-09-08): DoctorWorkspaceScreen booking states, scheduling dialog, rejection flow, status badges, accessibility copy, and success messages now use Android resources without changing booking validation or action contracts. Full Android testDebugUnitTest passed; remaining screens, locale policy, device accessibility and UAT evidence stay open.
- LOCALIZE-001S partial (2026-09-08): AdminErrorState default message, error icon
  description, and retry label now come from Android resources; full `testDebugUnitTest`
  passed after resource merge. Remaining screens, locale policy, device accessibility and
  UAT evidence stay open.

- LOCALIZE-001T partial (2026-09-10): OcrScannerScreen scan/confirmation copy,
  consent notice, validation/save feedback, frequency labels, and image-row
  accessibility descriptions now use Android resources. Forced Android unit
  reports passed 323/323 and release build passed; remaining screens, locale
  policy, device accessibility and UAT evidence stay open. Commit 0109183e.

- LOCALIZE-001U partial (2026-09-13): PatientBookingCenterScreen booking-card
  doctor/type/metadata/status/CTA copy now uses Android resources; booking state,
  navigation, API calls and validation behavior were unchanged. Android
  `testDebugUnitTest` and `lintDebug` passed; remaining screens, locale policy,
  device accessibility and UAT evidence stay open. Patch is local and awaiting
  the next consolidated code batch.

- LOCALIZE-001V partial (2026-09-13): BookingCenterPane patient/doctor card
  actions, status labels and booking metadata now use Android resources. The
  booking ViewModel, validation constants, API calls and state transitions were
  unchanged. Android `testDebugUnitTest` and `lintDebug` passed; a pre-existing
  `Locale(String, String)` deprecation warning remains non-blocking. Remaining
  booking dialogs/screens, locale policy, device accessibility and UAT evidence
  stay open. Patch is local and awaiting the next consolidated code batch.

- LOCALIZE-001W partial (2026-09-13): BookingCenterPane headers, empty states,
  patient composer, doctor fallbacks, status progress, rejection/cancellation
  dialogs, and schedule-confirmation fields now use Android resources. Booking
  state, validation, callbacks, API calls, and navigation were unchanged.
  Android `testDebugUnitTest` passed 323/323 and `lintDebug` passed; the existing
  `Locale(String, String)` deprecation warning remains non-blocking. Remaining
  screens, locale policy, device accessibility and UAT evidence stay open.
  Commit `53a8ed2f`.

- LOCALIZE-001X partial (2026-09-13): GroupPostDetailScreen comment sheet,
  retry/empty states, report/edit/delete dialogs, member fallback, and
  navigation accessibility descriptions now use Android resources. The
  community ViewModel, content limits, callbacks, and mutation behavior were
  unchanged; ArrowBack also uses the RTL-aware AutoMirrored icon. Android
  `testDebugUnitTest` passed 323/323 and `lintDebug` passed. Remaining screens,
  locale policy, device accessibility and UAT evidence stay open. Commit
  `cb8580d6`.

- ACCESS-001S partial (2026-09-08): AdminErrorState keeps an actionable Button retry
  control and exposes a localized error description for the icon; full Android unit suite
  passed. TalkBack, large-font and device evidence remain open.
- [ ] `AUDIT-TEST-001`: add backend contract/E2E cases for multi-family access,
  profile grants/revocation, dependent editing, auth expiry, and validation;
  add Android UI tests for navigation guards, session expiry, and critical
  empty/error states. Current unit coverage is not sufficient evidence.
  - Partial evidence (2026-09-04): FamilyServiceRoleContractTest now locks family-specific profile precedence over a shared personal profile for multi-family members; focused suite passed 38/38. Backend E2E, Android navigation/session, and device evidence remain open.
  - Regression rerun (2026-09-08): apps/backend/.\mvnw.cmd test -DskipITs passed 749/749 with 0 failures and 3 skipped. The bounded Spring integration fixture covers multi-family profile grant/revocation, outsider denial, member-removal isolation, dependent-editing authorization, account-deletion family isolation, concurrent removal serialization, and the authenticated HTTP profile boundary; it passed on H2 fallback and isolated PostgreSQL 16.13. Broader HTTP/E2E, Android navigation/session, device and runtime evidence remain open.
- [x] `AUDIT-OBS-001` verified (2026-09-18): remove raw exception
  messages and identifiers from client-visible responses and logs where they can
  contain internal or health data; retain correlation IDs and bounded,
  reviewable outcome labels. Source/test review plus a disposable runtime
  exercised health, metrics auth/deny and authenticated safe-404 paths. The
  resulting log scan found zero raw secret, authorization/token/password,
  health/chat-content, stack-trace or `caused by` pattern lines, while the
  synthetic fixture was removed. Centralized retention, alert delivery and
  longer production traffic review remain separate operational gates.
- [x] `AUDIT-CONSISTENCY-001`: make profile detail and medical-info updates COMPLETE (2026-08-26)
  Evidence: added one transactional full-profile update contract, preserved legacy endpoints, and covered field assignment/transaction annotation with backend tests; Android editor now sends one request.
  rollback tests.
- [ ] `AUDIT-PERF-001`: remove avoidable N+1 family/profile authorization queries,
  measure profile-list and dashboard budgets, and add pagination limits.
  - Partial evidence (2026-09-04): family/profile and account-cleanup fetch plans now
    load family relations in batch; family/group notification recipients and group member
    lists now use explicit JOIN FETCH queries to avoid lazy N+1 lookups. Dashboard
    medication queries now use an exclusive upper time boundary, preventing a task at
    the start of day-after-tomorrow from appearing in tomorrow tasks. Booking list and
    consultation inbox responses now batch related verification/participant loads instead of querying per row; family/group chat and consultation history now fetch senders with the page/list query; article comment lists prefetch authors, and growth endpoints reuse the already-authorized profile instead of querying it again. Focused dashboard
    specialty/member group lead-doctor fetch plans now avoid lazy N+1 lookups; focused
    dashboard/booking/chat/community/fetch-plan tests and full backend regression passed 715/715 with 0 failures and 3 skipped on 2026-09-04.
    Runtime query budgets and remaining endpoint audit remain open.
  - `PERF-001C` partial (2026-09-08): group-post deletion now batches reported-comment
    lookups instead of querying once per comment, while preserving report status resolution
    and detachment semantics. Focused CommunityKnowledgeServiceImplTest passed 42/42 and
    full backend regression passed 730/730 with 0 failures and 3 skipped. Runtime query
    budget evidence and remaining endpoint audit remain open.
  - `PERF-001D` partial (2026-09-08): profile appointment reads now fetch the referenced
    health profile in the repository fetch plan before response mapping, preventing a lazy
    relation lookup from becoming a repeated mapping query. Appointment fetch-plan contract plus
    service tests passed 29/29; full backend regression passed 733/733 with 0 failures and
    3 skipped. Runtime query-budget evidence and remaining endpoint audit remain open.
  - `PERF-001E` partial (2026-09-08): upcoming profile appointment reads now use the
    same health-profile fetch plan as appointment history, so both response-mapping paths
    avoid lazy relation queries. Focused fetch-plan/service tests passed 30/30 and full backend
    regression passed 734/734 with 0 failures and 3 skipped. Runtime query-budget evidence
    and remaining endpoint audit remain open.
  - `PERF-001F` partial (2026-09-08): paged medication reads now fetch the health profile
    used by response mapping, preventing one lazy relation lookup per rendered medication row.
    Focused repository/service tests passed 50/50 and full backend regression passed 735/735
    with 0 failures and 3 skipped. Runtime query-budget evidence and remaining endpoint audit
    remain open.
  - `PERF-001G` partial (2026-09-08): notification list queries now fetch the user relation
    used by response mapping for both unfiltered and typed pages, preventing one lazy
    lookup per notification row. Focused tests passed 8/8 and full backend regression passed
    737/737 with 0 failures and 3 skipped. Runtime query-budget evidence remains open.
  - `PERF-001H` partial (2026-09-08): doctor directory mapping now loads all verification
    rows with one `findAllByUserIdIn` batch instead of one lookup per doctor, while preserving
    source order and null fields for unverified doctors. Focused tests passed 11/11 and full
    backend regression passed 738/738 with 0 failures and 3 skipped. Runtime query-budget
    evidence remains open.
- [ ] `AUDIT-VALIDATION-001`: align request validation for dependent profiles,
  medical text/phone fields, growth dates, and payload size limits across API
  and Android.
  - `VALIDATION-001A` complete: Android profile and dependent-name validation now match
    backend limits for name, phone, and strict date-of-birth checks; invalid data is
    rejected before network submission. Focused and full Android unit suites passed.
    Growth payload validation is now covered: client rejects dates before the
    profile DOB, backend-incompatible numeric precision, and oversized notes.
    Remaining device/UAT evidence and any future medical field additions stay
    outside this codebase patch.
  - VALIDATION-001B complete (2026-09-03): removed the reachable personal-profile emergency-phone no-op and made unsupported email editing read-only; medical-profile emergency phone and text limits remain aligned with the backend contract.
  - VALIDATION-001C partial (2026-09-08): backend FamilySecurityUtil now rejects non-positive family/profile IDs before user/profile repository access across read, write, and family-scoped authorization overloads. Focused 19/19 and full backend 730/730 tests passed; live API/runtime evidence remains open.
  - VALIDATION-001D partial (2026-09-08): all booking mutations and consultation provisioning now reject non-positive booking IDs before authentication or repository access. Focused BookingServiceImplTest 22/22 and full backend 731/731 tests passed with 0 failures and 3 skipped; live API/device/UAT evidence remains open.
  - VALIDATION-001E partial (2026-09-08): Android booking creation now shares the backend note/schedule length contract (2000/300 characters) and rejects oversized payloads before network submission. Focused BookingCenterViewModel/validation tests and full Android testDebugUnitTest passed; device/UAT evidence remains open.
  - VALIDATION-001F partial (2026-09-08): dependent health-profile creation now rejects null/non-positive family IDs before family/security/member repository access, including direct service-call bypasses. Focused HealthProfileServiceImplTest 28/28 and full backend 732/732 tests passed with 0 failures and 3 skipped; live API/runtime evidence remains open.
  - VALIDATION-001G partial (2026-09-08): Android admin group approve/reject/freeze/unfreeze actions now reject non-positive IDs before repository calls. Focused AdminGroupRequestsViewModelTest and full Android testDebugUnitTest passed; device/UAT evidence remains open.
  - VALIDATION-001H partial (2026-09-08): vaccination service direct calls now
    reject null/blank/unknown dose statuses with a bounded BadRequestException
    before family/security or persistence access. Focused vaccination tests passed
    15/15 and full backend passed 751/751 with 0 failures and 3 skipped. Live API,
    device and UAT evidence remain open.

### P3 - Release Polish

- [ ] `AUDIT-UX-001`: add Compose previews for representative states and a
  repeatable visual regression baseline.
- [ ] `AUDIT-UX-002`: standardize Vietnamese copy, error recovery language,
  confirmation dialogs, and destructive-action affordances.
- [ ] `AUDIT-OPS-001`: publish only operator/user-facing runbooks and support
  copy; keep this checklist, internal audits, agent prompts, dumps, and QA
  evidence local-only.

### Audit Evidence And Exit Criteria

- Confirmed source hotspots include the Android navigation/session/storage and
  family repositories, backend family/security/health-profile/auth services,
  websocket controllers, and Android backup-rule XML. The detailed findings
  remain in the Codex audit context; this local checklist is the execution
  source of truth and must not be committed.
- Exit requires every P1 item closed with CP0-CP5 evidence, P2 items either
  closed or explicitly accepted by the release owner, green focused and full
  suites, and a re-run of the cross-family/profile visibility matrix.
- Only after this gate is closed may `TASK-008B2B2C` resume and the release
  roadmap continue toward the next observability task.

### Domain-Batch Audit Delta

The following bounded Antigravity audits were run read-only. Their results were
cross-checked against local source before being admitted to this checklist.

- [x] `AUDIT-B01`: auth/onboarding/session/password-reset scan complete.
  - Added confirmed risks: no email-verification enforcement, inconsistent
    email canonicalization, concurrent refresh race, account enumeration, and
    process-local/trust-dependent auth throttling.
- [x] `AUDIT-B02`: family/multi-family/profile-sharing scan complete.
  - Added confirmed gaps: leave/remove/ownership-transfer lifecycle and join
    code generation race. Dependent summary ID collision remains P2 pending
    client-contract verification.
- [x] `AUDIT-B03`: medical/growth/vaccination/medication/OCR/appointment scan
  complete.
  - Added confirmed risks: unsupported OCR frequency can reject a whole batch,
    free-text dosage parsing can miscount cabinet stock, same-day growth writes
    are not idempotent, and profile soft-delete dependency cleanup is incomplete.
  - The hardcoded height/weight finding is already tracked as `AUDIT-CORE-002`;
    it is not marked complete by the CLI report.
- [x] `AUDIT-B04`: booking/doctor/consultation scan complete.
  - Added confirmed risks: duplicate active consultation race and doctor-rights
    revocation does not reconcile active bookings. The missing slot/reschedule
    flows are product-scope gaps, not implementation bugs until v1 scope is
    decided.
- [x] `AUDIT-B05`: chat/community/social scan complete.
  - Added UI/client gaps: silent unauthenticated send failure, missing client
    reconnect/sync behavior, unmapped notification destinations, and missing
    attachment flow where attachments are part of the intended product scope.
  - Antigravity's claim that topic subscription authorization is absent is
    rejected after local verification: `JwtChannelInterceptor` already checks
    family, group, and consultation subscriptions.
- GROUP-005 partial (2026-09-08): ChatViewModel now treats asynchronous STOMP publish failures as unsent: it removes the optimistic local row, restores the draft for explicit retry, and avoids claiming REST fallback or creating an uncertain duplicate. Focused ChatViewModelTest and full Android testDebugUnitTest passed; realtime device/UAT evidence remains deferred.
- GROUP-005B partial (2026-09-09): ChatViewModel now tags each send and ignores late socket/REST callbacks from superseded requests or cleared ViewModels, preventing old failures from clearing a newer draft/message state. Focused staleSocketFailure regression and full Android testDebugUnitTest passed; realtime device/UAT evidence remains deferred.
- GROUP-005C partial (2026-09-09): FamilyChatViewModel now tags each send and ignores late socket callbacks after a newer send, family rebind/unbind, or ViewModel clearing. Focused FamilyChatViewModelTest and full Android testDebugUnitTest passed; realtime device/UAT evidence remains deferred.
- [x] `AUDIT-B06`: admin/eKYC/notification/dashboard/media scan complete.
  - Added confirmed media lifecycle gap: no explicit deletion/purge endpoint
    for private eKYC documents. The reported Admin API prefix mismatch is
    rejected after local verification because `server.servlet.context-path` is
    `/api/v1`.
- [ ] `AUDIT-B07`: Android UX scan partially complete.
  - B07A and B07C complete; B07B care screens remain unverified because
    headless CLI permission matching still blocked the bounded read-only run.
  - Confirmed findings from completed slices: invalid profile guard is a no-op,
    auth forms lose state on recreation, OTP resend can double-submit,
    accessibility labels are incomplete, AI chat lacks retry UI, and unknown
    notification destinations fail silently.
- [x] `AUDIT-B08`: AI boundary scan complete.
  - Added confirmed risks: chunked request bodies can bypass Content-Length-only
    size checks, AI chat lacks idempotency, AI/OCR lack quotas/rate limits, raw
    medical text is sent to providers without programmatic PII scrubbing, and
    TTS is still mock audio.

### Newly Prioritized Remediation Tasks

- [x] `AUDIT-AUTH-002`: V1 explicitly does not advertise email verification;
  removed the unsupported field from the public backend/Android auth contract
  while retaining internal DB state for compatibility. Focused backend tests
  30/30, full backend 286/286, Android unit tests PASS, Antigravity review PASS.
- [x] `AUDIT-AUTH-003`: auth throttling now uses atomic Redis fixed-window
  counters by trusted source and hashed subject, covers refresh, and relies on
  Tomcat native forwarded-header handling with an explicit trusted-proxy regex.
  OTP request/attempt counters now set TTL atomically; generic forgot-password
  behavior remains covered. Focused tests 40/40, full backend 293/293, and
  Antigravity patch review PASS. Real-Redis concurrency remains a runtime gate
  because Docker was unavailable during this code-only phase.
- [x] `AUDIT-FAMILY-002`: join-code allocation is serialized across instances
  with a PostgreSQL transaction advisory lock, remains protected by the DB
  unique constraint, bounds collision retries, locks family rows for rotation,
  and rechecks manager permission after locking. Existing lifecycle contracts
  cover leave/remove/transfer/family-scoped grant revocation and invitation
  transitions. Focused family tests 24/24, full backend 297/297, Antigravity
  final patch review PASS; live PostgreSQL concurrency stays in the runtime gate.
- [x] `AUDIT-MEDICAL-002`: OCR responses now preserve the raw frequency, expose
  the mapped enum/times-per-day and flag ambiguous values for review. Android
  displays that state, imports inventory only, continues after per-item errors,
  and retains only failed rows for retry. The unreachable batch API that could
  reject all items or silently create DAILY/08:00 schedules was removed.
  Focused backend tests 24/24, full backend 296/296, Android unit suite PASS,
  and Antigravity final patch review PASS.
- [x] `AUDIT-MEDICAL-003`: replaced free-text dosage stock deduction with a
  typed `BigDecimal` quantity/unit contract. Stock mutation now fails closed
  for legacy/mismatched/insufficient inventory, uses pessimistic locks, and
  snapshots successful deductions for exact reversal after schedule edits.
  Android supports decimal cabinet quantities and explicit typed dose input.
  Focused backend tests 53/53, full backend 319/319, Android unit suite PASS,
  PostgreSQL 16 migration verification PASS, and Antigravity final review PASS.
- [x] `AUDIT-MEDICAL-004`: made same-day growth writes idempotent without
  duplicate anomaly alerts, historical metric imputation, or cross-date BMI.
  Health-profile soft-delete now revokes grants, cancels only nonterminal
  appointments/bookings/medications, preserves clinical history, filters
  deleted profiles from operational dashboard queries, and evicts family
  dashboard caches. Focused tests 29/29, full backend 328/328, and
  Antigravity final review PASS.
- [x] `AUDIT-CARE-002`: protect duplicate active consultations with a database
  invariant/lock and reconcile bookings when doctor rights are revoked.
  COMPLETE (2026-08-20).
  - Added deterministic pessimistic participant locks and a PostgreSQL partial
    unique index for one open online consultation per patient-doctor pair.
  - V22 repairs legacy duplicates while preserving the most progressed session,
    cancels only linked scheduled appointments, and preserves terminal history.
  - Doctor-right revocation now atomically cancels all open bookings and linked
    scheduled appointments, preserves consultation history, and notifies patients.
  - Focused tests passed 20/20; full backend passed 331/331. V22 passed a
    PostgreSQL 16 repair, rerun, appointment-preservation, and duplicate-rejection
    validation against an isolated temporary database.
- [x] `AUDIT-MEDIA-001`: add authorized eKYC media purge/delete with retention
  policy and physical-storage cleanup evidence.
  COMPLETE (2026-08-20).
  - [x] `AUDIT-MEDIA-001A`: unblock applicant uploads and bind submitted eKYC
    URLs to an existing owner-scoped file. COMPLETE (2026-08-20).
    - Role USER applicants can upload private verification media; submitted URLs
      are structurally validated, owner checked, existence checked, and
      canonicalized to the current application origin before persistence.
    - Focused media/verification tests passed 25/25; Antigravity full backend
      run passed 339/339 before the final import-only cleanup.
  - [x] `AUDIT-MEDIA-001B`: add tracked staged/committed/pending-delete lifecycle,
    retention staging, idempotent physical deletion, and authorized purge.
    - [x] `AUDIT-MEDIA-001B1`: track verification media ownership and lifecycle
      state, commit submitted assets, and queue replaced assets for deletion.
      COMPLETE (2026-08-20).
      - Added V23/media_files with database constraints, owner/category binding,
        pessimistic row locks, rollback disk cleanup, and nullable purged document
        metadata. Focused tests passed 30/30; full backend passed 344/344; V23
        passed isolated PostgreSQL 16 validation; Antigravity final audit PASS.
    - [x] `AUDIT-MEDIA-001B2`: add bounded retention staging, idempotent physical
      deletion, legacy orphan reconciliation, and owner/admin authorized purge.
      - [x] `AUDIT-MEDIA-001B2A`: add bounded retention staging and idempotent,
        path-safe physical deletion. COMPLETE (2026-08-20).
        - Added configurable hourly batches, isolated REQUIRES_NEW processors,
          deterministic selection, purge metadata, strict user/verification/media
          lock ordering, and approval/rejection race protection. Focused tests
          passed 39 with one Windows symlink permission skip; full backend passed
          373 with zero failures/errors and the same one skip; final audit PASS.
      - [x] `AUDIT-MEDIA-001B2B`: add owner/admin authorized purge and bounded
        legacy/untracked orphan reconciliation without exposing private paths.
        - [x] `AUDIT-MEDIA-001B2B1`: add asynchronous owner/admin purge requests
          with active-verification protection. COMPLETE (2026-08-20).
          - Authorization uses the tracked DB owner, active PENDING/APPROVED
            links are rechecked before both queuing and disk deletion, and
            REJECTED links are atomically detached. Focused tests passed 60/60;
            full backend passed 392 with zero failures/errors and one Windows
            symlink permission skip; final audit PASS.
        - [x] `AUDIT-MEDIA-001B2B2`: reconcile bounded legacy/untracked orphan
          files older than retention without following links or deleting any
          file still referenced by a verification record.
          COMPLETE (2026-08-20; no legacy eKYC volume to migrate).
          - Local storage inventory contains one article image and zero legacy
            doctor-verification files. V23 tracks every new eKYC upload before
            release, so no runtime filesystem crawler is required. A prior-volume
            import remains a deployment/restore gate: inventory and reconcile it
            offline before attachment rather than shipping a non-pageable local
            filesystem walk disguised as a bounded scheduler.
- [x] `AUDIT-AI-001`: enforce request limits for streamed/chunked bodies, add
  - AI-001B complete: authenticated Java chat/OCR services enforce configurable
    per-user minute and daily quotas through hashed Redis keys, fail closed on
    quota-store errors, and export only bounded operation/outcome metrics.
    Full Maven backend test suite passed on 2026-09-02.
  - AI-001C complete: chat and OCR accept payload-bound X-Idempotency-Key values
    with per-user hashed uniqueness, request-hash mismatch protection, in-progress
    duplicate rejection, completed replay, V24 migration and retention cleanup.
    Full Maven backend test suite passed on 2026-09-02.
  - AI-001D complete: both AI paths require explicit health-data consent at DTO
    and service boundaries; outbound gateway payloads contain only required chat
    or OCR fields, with no user identity, token, prompt metadata or raw URL logs.
    Provider-boundary and consent tests plus the full Maven suite passed.
  per-user quotas and idempotency keys, and document provider PII handling.
  - [x] `AUDIT-AI-001A`: enforce a hard configurable byte limit for declared,
    streamed, and chunked AI-service request bodies. COMPLETE (2026-08-20).
    - Added pure ASGI byte accounting with malformed/conflicting Content-Length
      rejection and bounded Compose configuration. Independent Docker execution
      passed all 38 AI tests; Antigravity final audit PASS.
  - [x] `AUDIT-AI-001B`: enforce configurable per-user chat/OCR minute and daily
    quotas at the authenticated Java boundary with bounded Redis keys/metrics.
  - [x] `AUDIT-AI-001C`: add payload-bound idempotency keys for costly AI calls
    and prevent duplicate provider charges and duplicate chat persistence.
  - [x] `AUDIT-AI-001D`: enforce explicit consent/minimization and provider PII
    handling in executable product/config contracts; keep internal notes local.
- [ ] `AUDIT-ANDROID-001`: finish B07B with a bounded local or interactive
  review, then add device evidence for rotation, offline/resume, accessibility
  and medical navigation states. B07B has now completed six read-only slices;
  device/runtime evidence remains open.

### B07B And Group/Post Audit Delta

- `GROUP-POST-001` complete: Android group-post mutations now reject unknown
  member roles before network submission and guard leave-group double-submit;
  regression coverage verifies one request per action and guard release.
  Full Android unit suite passed on 2026-09-02. Commit `b50c1f66` plus local
  prerequisite `a6d5c89e`; remaining server/runtime/UAT evidence stays open.

- `GROUP-POST-002` partial (2026-09-07): GroupPostDetailViewModel now rejects non-positive post/member IDs before mutation, comment loading, or repository calls; focused GroupPostDetailViewModelTest and full Android testDebugUnitTest pass. Device/UAT evidence remains open.
  - OBS-001A partial (2026-09-07): group and family STOMP clients now fail closed on malformed, blank, or non-positive message payloads; raw websocket payloads are never converted into visible chat messages. Focused ChatMessagePayloadParserTest and full Android testDebugUnitTest passed. Runtime log-sink verification remains open.
  - OBS-001B partial (2026-09-07): the shared chat payload contract now validates websocket, history, and REST message responses; malformed IDs/text are filtered and malformed REST sends fail with a bounded domain error. Focused ChatMessagePayloadParserTest and full Android testDebugUnitTest passed. Runtime/UAT evidence remains open.
  - LOCALIZE-001L partial (2026-09-07): UserMedicalScreen title, save/loading states, missing-profile/error states, tab labels, and schedule shortcuts now use Android resources. Full Android testDebugUnitTest passed; locale policy and device accessibility checks remain open.
- [x] `AUDIT-B07B`: Android care slices completed for family, health,
  medical/medicine, booking/doctor, doctor-role UI, and dashboard.
  - Confirmed: family invitation accept/reject double-submit, missing family
    member edit action, family role controls exposed to regular members,
    dependent ID fallback `0`, vaccine/growth UI gaps, non-functional vaccine
    persistence, appointment placeholder, unimplemented vaccine date picker,
    OCR sequential partial-save behavior, medicine schedule duplicate-submit
    windows, booking schedule dialog validation gaps, and consultation state
    loss across process recreation.
  - B07B-AUTH partial (2026-09-04): OTP resend is now single-flight at the ViewModel boundary and the resend control is disabled while loading; OTP-step error recovery preserves the current step. Android full unit suite passed; local commit `f2f2aa2c`.
  - B07B-AUTH-RESTORE partial (2026-09-04): ForgotPasswordScreen now preserves email, OTP, new password, and confirmation through configuration/process state restoration with `rememberSaveable`; full Android unit suite passed. Local commit `c3a87d52`.
  - B07B-AUTH-SUBMIT partial (2026-09-04): login, Google login, and register now reject concurrent ViewModel submissions through a shared request gate; completion releases the gate for success, failure, and cancellation. Android full unit suite passed. Local commit `2401c109`.
  - `B07B-AI-RETRY` partial (2026-09-07): AI chat now sends a client-generated `X-Idempotency-Key`, preserves the same key across transport-failure retry, rejects messages over the backend 4000-character limit before network submission, and gives explicit consent feedback on retry. Focused AiChatViewModelTest and full Android testDebugUnitTest passed; device/UAT remains open.
  - B07B is source-audit complete but not device-audit complete. Rotation,
    process death, offline/resume, TalkBack, date/timezone and WebSocket
    expiry behavior still require runtime evidence.
  - CONSULT-001 partial (2026-09-05): ConsultationRoomViewModel now binds provision/history/socket callbacks to a session generation, clears prior-room messages on open, and ignores stale results after opening another room or disposing the ViewModel. Focused ConsultationRoomViewModelTest (8 tests) and full Android testDebugUnitTest passed. Device/UAT evidence remains open.
  - CONSULT-002 partial (2026-09-05): consultation completion and messaging restriction actions now reject non-positive booking IDs, suppress duplicate submissions, ignore stale callbacks after room changes, and release the single-flight claim after success, failure, or thrown exceptions. Focused ConsultationRoomViewModelTest (11 tests) and full Android testDebugUnitTest passed. Device/UAT evidence remains open.
  - CARE-003F partial (2026-09-07): AppointmentViewModel now rejects non-positive appointment IDs and filters responses whose healthProfileId does not match the requested profile before rendering or action routing. Focused AppointmentViewModelTest and full Android testDebugUnitTest passed. Device/UAT evidence remains open.

  - MOBILE-003A partial (2026-09-07): VaccinationViewModel now filters non-positive record IDs and records whose healthProfileId differs from the requested profile before building tracker groups. Focused VaccinationViewModelTest and full Android testDebugUnitTest passed. Device/UAT evidence remains open.
- [x] `AUDIT-GROUP-POST`: group/community/post/chat audit completed.
  - Scope covered group creation approval/rejection, join/leave/kick, roles and
    governance, freeze/unfreeze, group chat, post/article/comment/reply,
    likes, reports, moderation cascades, pagination and Android feed states.
- CARE-003I partial (2026-09-08): DoctorWorkspaceViewModel now uses monotonic refresh tokens so constructor/screen duplicate refreshes cannot let stale booking responses overwrite newer state. Focused DoctorWorkspaceViewModelTest and full Android testDebugUnitTest passed; device/UAT evidence remain open.
- GROUP-003A partial (2026-09-08): real Redis probe exercised the production Lua counter with 8 concurrent clients (results 1..8, final value 8), then verified AOF persistence across a Redis restart (value 1 restored, next increment 2, TTL remained positive). Audit keys were deleted after each probe; multi-node backend topology evidence remains open.
  - Runtime/config recheck (2026-09-09): canonical release Compose now explicitly
    enables Redis AOF with \`--appendfsync everysec\`. Rendered Compose contained
    both flags, and a disposable Redis 7 fixture ran the same Lua counter with
    8 concurrent clients (results 1..8, final count 8, TTL positive), completed
    BGREWRITEAOF, restarted, and restored a TTL-bearing key
    (\`restored_value=1\`, \`restored_ttl_ms=26814\`). The fixture was removed;
    multi-node/topology and live deployment recreation evidence remain open.
    Commit \`af06b1e9\` is on \`medicare/main\`; the current running Redis
    container was not restarted by this checkpoint and must be recreated under
    the updated Compose during the deployment gate.
  - Live Compose recheck (2026-09-10): \`medicare-redis\` was recreated alone
    from the canonical Compose with the existing \`carenest_redis_data\`
    volume. The running command now includes \`--appendonly yes\` and
    \`--appendfsync everysec\`; Redis and backend remained healthy. A temporary
    TTL key survived a Redis restart (\`value=1\`, \`TTL=119\`) and was deleted
    afterward. The reconnect log contained only the expected brief connection
    refusal during the restart; multi-node and off-host recovery evidence remain
    open.
  - Historical findings from the initial audit are now closed for group chat and post moderation notifications, linked-report resolution on comment deletion, and Android single-item optimistic like handling; see AUDIT-GROUP-001, AUDIT-GROUP-002, and AUDIT-GROUP-004 with their regression-test evidence.
  - WIKI-001 partial (2026-09-05): Wiki article refreshes and comment load/submit paths now reject stale responses after refresh, article switch, or sheet close; focused CommunityWikiScreenTest and full Android testDebugUnitTest passed. Device/UAT evidence remains open.
  - COMMUNITY-006 partial (2026-09-05): create-group submission is now single-flight and request-list refreshes reject stale responses; focused CreateGroupRequestViewModelTest and full Android testDebugUnitTest passed. Device/UAT evidence remains open.
  - CHAT-003 partial (2026-09-05): group-directory mine/discover/preview refreshes reject stale responses, and join/join-from-preview are single-flight; focused ChatGroupDirectoryViewModelTest and full Android testDebugUnitTest passed. Commit `8094a658` pushed; device/UAT evidence remains open.
  - CHAT-004 partial (2026-09-05): family chat history, socket events, and send callbacks are bound to the active family session; stale responses after family switch/unbind are ignored. Focused FamilyChatViewModelTest and full Android testDebugUnitTest passed; device/UAT evidence remains open.
  - CHAT-005 partial (2026-09-05): FamilyChatViewModel now depends on a FamilyChatDataSource contract and rejects stale history/socket/send callbacks after family context changes or unbind. Focused FamilyChatViewModelTest and full Android testDebugUnitTest passed. Commit `13c25f29` is ready for the next grouped push; device/UAT evidence remains open.
  - CHAT-006 partial (2026-09-05): ChatViewModel now depends on a ChatDataSource contract; retry history/preview responses and stale group socket/send callbacks are ignored after a newer generation or ViewModel disposal. Focused ChatViewModelTest and full Android testDebugUnitTest passed. Device/UAT evidence remains open.
  - CHAT-007 partial (2026-09-08): ChatViewModel moderation actions now reject non-positive member/message IDs and blank reasons before repository access, trim accepted reasons, and use the injected dispatcher for REST fallback and moderation operations. Focused ChatViewModelTest and full Android testDebugUnitTest passed; device/UAT and runtime log-sink evidence remain open.
  - COMMUNITY-007 partial (2026-09-09): community core service entrypoints for create/update group posts, create post comments, and update member roles now reject null write payloads with bounded BadRequestException before authentication, locking, repository access, or mutation. CommunityKnowledgeServiceImplTest passed 46/46 and full backend passed 765/765 with 0 failures and 3 skipped. Commit \`e6c2629e\` is on \`medicare/main\`; HTTP/device/UAT and broader community concurrency evidence remain open.
  - COMMUNITY-008 partial (2026-09-09): article creation, article comments, and group-creation requests now reject null write payloads with bounded BadRequestException before authentication or repository access. CommunityKnowledgeServiceImplTest passed 49/49 and full backend passed 768/768 with 0 failures and 3 skipped. Commit \`8ebf5da5\` is on \`medicare/main\`; HTTP/device/UAT and broader community concurrency evidence remain open.
  - COMMUNITY-009 partial (2026-09-09): group/post moderation, mutation, reporting, like, and comment entrypoints now reject null/non-positive IDs at the service boundary; group lookups share the same positive-ID guard. CommunityKnowledgeServiceImplTest passed 55/55 and full backend passed 774/774 with 0 failures and 3 skipped. Commit \`0c48e8b7\` is on \`medicare/main\`; HTTP/device/UAT and broader community concurrency evidence remain open.
  - COMMUNITY-010 partial (2026-09-09): article like/comment IDs, group-creation request IDs, and governance target IDs now reject null/non-positive values before authentication or repository access. CommunityKnowledgeServiceImplTest passed 62/62 and full backend passed 781/781 with 0 failures and 3 skipped. Commit \`7a0af883\` is on \`medicare/main\`; HTTP/device/UAT and broader community concurrency evidence remain open.
  - COMMUNITY-011 partial (2026-09-09): article creation and article comments now normalize and reject null/blank title/content through bounded BadRequestException instead of dereferencing null or persisting blank text. CommunityKnowledgeServiceImplTest passed 64/64 and full backend passed 783/783 with 0 failures and 3 skipped. Commit 02d5d674 is on medicare/main; HTTP/device/UAT and broader community concurrency evidence remain open.
  - GROUP-005 partial (2026-09-04): governance member/role/audit refreshes now reject stale load responses through a monotonic request token, preventing an older refresh from overwriting newer group state. Focused invariant test and full Android testDebugUnitTest passed. Device/UAT evidence remains open.
  - AUDIT-GROUP-003 is now verified by the 2026-09-18 two-backend-node and
    Redis-restart runtime batch; the JwtChannelInterceptor subscription-isolation
    check remains confirmed. Device/UAT is still a separate client gate.
  - The reported missing STOMP subscription isolation is rejected: local
    `JwtChannelInterceptor` already validates family, group and consultation
    topic subscriptions.

- [x] GROUP-006 verified (2026-09-18): V33 adds a fail-closed precondition
  and partial unique index so one lead doctor cannot own multiple private clinic
  groups under concurrent approvals; existing duplicate data is not auto-deleted.
  Migration contract plus community tests passed, and the current backend image
  applied the full Flyway chain through version 40 on disposable PostgreSQL 16
  with all 38 migrations successful and health 200.

- [x] GROUP-007 verified (2026-09-18): V34 replaces the stale PostgreSQL
  membership role check so MODERATOR promotions accepted by the service are also
  accepted by the real schema; migration history is preserved. Focused
  migration/community tests passed 44/44, and the disposable live Flyway chain
  reached version 40 with all 38 migrations successful.

- [x] SCHEMA-001 verified (2026-09-18): V35 aligns
  `family_invitations.status` with the live InvitationStatus lifecycle and V36
  aligns `notifications.type` with the live NotificationType.CHAT path. Both
  are forward-only and fail closed on invalid existing rows; focused contract
  tests passed 2/2. The disposable live Flyway chain reached version 40 with all
  38 migrations successful and backend health 200.

### New Product-Completeness Tasks

- [x] AUDIT-MOBILE-002: keep growth tracking in v1; Android already has the
  screen, ViewModel, API/repository boundary, chart, loading, empty, error and
  retry states. Client validation now matches the backend date and numeric
  limits, including record-date >= profile DOB. Device/UAT evidence remains
  deferred to the final release gate.
- [x] `AUDIT-MOBILE-003`: replace fake vaccine persistence and hardcoded empty vaccine list with the real API/repository contract; implement the vaccine date picker and preserve pending/completed status during edit. COMPLETE (2026-09-02).
  vaccine list with the real API/repository contract; implement the vaccine
  date picker and preserve pending/completed status during edit.
- [ ] `AUDIT-MOBILE-004`: repair medical package ownership, OCR batch UX and
  partial-save recovery; show item-level results and retry/rollback behavior.
  - `MOBILE-004A` complete: OCR batch callbacks now release the in-flight action
    before starting the next item, preserving batch progression after success/failure.
    Focused and full Android unit suites passed. Ownership and rollback UX remain open.
  - `MOBILE-004B` complete: OCR cabinet writes now carry a scoped
    `X-Idempotency-Key`; backend claims and replays completed requests per user,
    cabinet, and payload hash, with V32 storage and retention cleanup. Manual
    cabinet adds remain backward-compatible when the header is absent.
  - Verification: backend 700 tests passed with 0 failures/errors and 3 skipped; full Android testDebugUnitTest passed on 2026-09-03. MOBILE-004C complete (2026-09-03): OCR batch item statuses are saveable, interrupted in-progress rows become retryable, completed rows are skipped with the same idempotency key, and saved rows cannot be edited/hidden. Server-side rollback and device/UAT evidence remain open.
  - `MOBILE-004D` partial (2026-09-07): OCR parsing now rejects blank text and serializes OCR with other medicine actions, preventing duplicate AI requests while one is in flight; retry after completion is covered by focused MedicineViewModelTest and the full Android unit suite. Device/process-restoration and UAT evidence remain open.
  - `MOBILE-004E` partial (2026-09-07): medicine cabinet mutations now verify that the loaded cabinet belongs to the active family and has a positive ID; a family switch during a pending refresh cannot submit a cross-family add/update/delete request. Focused MedicineViewModelTest and full Android testDebugUnitTest passed. Local commit `bef4edb3` is ready for the next grouped push; device/process-restoration and UAT evidence remain open.

  - Follow-up 2026-09-07: cabinet update/delete actions now reject non-positive medicine IDs before action state or network mutation. Focused MedicineViewModelTest and full Android testDebugUnitTest passed; device/process-restoration and UAT evidence remain open.
  - MOBILE-004F partial (2026-09-07): medication log responses now expose the owning healthProfileId; Android filters non-positive and explicitly cross-profile log/schedule rows while accepting null ownership for backward-compatible older servers. MedicationMapperTest (1), focused MedicineViewModelTest, backend full suite (717 tests, 0 failures, 3 skipped), and Android full testDebugUnitTest passed. Device/process-restoration and UAT evidence remain open.
- [ ] `AUDIT-MOBILE-005`: fix family role-based UI visibility, invitation
  action debouncing, process-restoration state and dependent ID mapping.
  - `MOBILE-005A` complete: dependent profile IDs remain nullable
    and never become synthetic `0`; selector fallback uses the profile ID only for UI
    addressing. Family repository and dashboard mapping tests passed.
  - MOBILE-005B complete: the existing editable-member affordance now opens the shared UserMedical route with a positive profile ID only; non-editable members and invalid IDs expose no edit action. Focused and full Android unit suites passed on 2026-09-02.
  - MOBILE-005C partial (2026-09-04): family invitation refreshes now use a monotonic request token, so a stale pre-action response cannot reinsert an accepted/rejected invitation; switching families also clears obsolete invitation loading state. Focused FamilyViewModelTest and full Android testDebugUnitTest passed. Device process-restoration and UAT evidence remain open.
  - MOBILE-005D partial (2026-09-04): family-list refreshes now use a monotonic request token, so an older in-flight list cannot overwrite a newer result after accept/join or manual refresh. Focused FamilyViewModelTest and full Android testDebugUnitTest passed. Device process-restoration and UAT evidence remain open.
  - MOBILE-005E partial (2026-09-04): group-post member-sheet refreshes now use a monotonic request token and closing the sheet invalidates in-flight responses, so stale member data cannot overwrite a newer reopen. Focused GroupPostDetailViewModelTest and full Android testDebugUnitTest passed. Device TalkBack/process-restoration and UAT evidence remain open.
  - MOBILE-005F partial (2026-09-07): invalid or non-positive persisted/selected family IDs are rejected before state mutation or network access, preventing an invalid family context from being saved or loaded. Focused FamilyViewModelTest and FamilyRepositoryContractTest plus full Android testDebugUnitTest passed. Device/process-restoration and UAT evidence remain open.
  - MOBILE-005G partial (2026-09-07): family invitation actions now reject non-positive invitation IDs, invite/dependent mutations reject invalid active-family context, and invalid calls expose recoverable UI errors before repository access. Focused FamilyViewModelTest and full Android testDebugUnitTest passed. Device/process-restoration and UAT evidence remain open.
  - MOBILE-005H partial (2026-09-07): FamilyRepository now fails closed on non-positive IDs in family lists, detail/create/join responses, and join-code responses, so malformed payloads cannot become an active family context. FamilyRepositoryContractTest/FamilyViewModelTest and full Android testDebugUnitTest passed. Device/process-restoration and UAT evidence remain open.
  - MOBILE-005I partial (2026-09-08): FamilyViewModel now reconciles the persisted active family against the authoritative family list; a revoked/missing family clears detail, invitation, join-code state, invalidates stale requests, and clears the persisted ID. Regression FamilyViewModelTest and full Android testDebugUnitTest passed; device/process-restoration and UAT evidence remain open. Commit `20a4904c` pushed to `medicare/main`.
- [ ] `AUDIT-CARE-003`: validate booking schedule date/time/location on every
  - CARE-003A complete: BookingCenter create/confirm/reject/cancel actions now
  - CARE-003B partial (2026-09-05): AppointmentViewModel now rejects concurrent create/cancel/complete mutations through one single-flight gate and releases it on validation, success, failure, or cancellation. Focused AppointmentViewModelTest and full Android testDebugUnitTest passed. Device/UAT evidence remains open.
  - CARE-003C partial (2026-09-05): DoctorWorkspace approve/confirm/reject actions now reject non-positive booking IDs, suppress duplicate actions for the same booking, and release the action claim when approve fails. Focused DoctorWorkspaceViewModelTest and full Android testDebugUnitTest passed. Device/UAT evidence remains open.
  - CARE-003D partial (2026-09-05): BookingCenter refreshes now use a monotonic request token and an injected IO dispatcher, so stale patient/doctor booking responses cannot overwrite a newer refresh. Focused BookingCenterViewModelTest and full Android testDebugUnitTest passed. Device/UAT evidence remains open.
  - CARE-003E partial (2026-09-07): Appointment cancel/complete now reject non-positive appointment and profile IDs with explicit errors before repository calls. Focused AppointmentViewModelTest and full Android testDebugUnitTest passed. Local commit `aac567c7` is pushed; device/UAT evidence remains open.
    use a shared single-flight guard and reject non-positive booking/profile IDs.
    Confirm-schedule paths retain the shared date/time/location validator and
    structured duplicate-consultation error contract. Focused and full Android
    unit suites passed; device/UAT evidence remains open.
  client path and preserve structured duplicate-consultation navigation.
  - CARE-003G partial (2026-09-07): booking creation now requires health-profile write authorization instead of read access, preventing read-only family members from creating appointments for another profile. Focused booking suite (25/25) and full backend suite (718 tests, 0 failures, 3 skipped) passed. Device/UAT evidence remains open.
  - CARE-003H partial (2026-09-08): BookingCenterViewModel now uses its injected IO dispatcher for create/confirm/reject/cancel mutations instead of hard-coding Dispatchers.IO, keeping refresh and mutation scheduling testable and lifecycle-consistent. Focused BookingCenterViewModelTest and full Android testDebugUnitTest passed; device/UAT evidence remains open.
- [x] `AUDIT-GROUP-001`: add notification events for group chat delivery and post moderation outcomes, with read/deep-link tests. COMPLETE (2026-09-02).
  post moderation outcomes, with read/deep-link tests.
- [x] `AUDIT-GROUP-002`: resolve report tickets when moderated comments are
  deleted and define authorized comment deletion/soft-delete semantics. COMPLETE (2026-09-02).
  - Group-post comment moderation soft-deletes the comment, resolves linked reports,
    retains the audit target, and Android now calls the matching endpoint. Backend
    regression and Android moderation tests passed.
- [x] `AUDIT-GROUP-003`: move slow-mode enforcement to a shared durable/rate
  limit store and verify multi-node/restart behavior. The implementation uses
  `RedisAtomicCounter` with atomic Lua INCR + PTTL/PEXPIRE and bounded group/user
  keys. A disposable PostgreSQL/Redis fixture with two backend nodes verified a
  member post returned 201 on node 1 and 429 on node 2; after Redis restart
  within the five-second TTL, the next post still returned 429. Synthetic
  accounts/group/posts and all disposable resources were removed. COMPLETE
  for the bounded runtime gate; production multi-node deployment/UAT remains
  a separate release gate.
- [x] `AUDIT-GROUP-004`: update Android feed likes optimistically or mutate a single item, preserving scroll position and avoiding a full refresh. COMPLETE (2026-09-02).
  single item, preserving scroll position and avoiding a full refresh.

No task in this delta is complete merely because Antigravity printed a
checkmark; completion still requires CP0-CP5 and independent local verification.

## Deferred Final User-Journey Validation Phase (Dogfooding/UAT)

Status: DEFERRED until all mandatory codebase, core-logic, data-safety,
security, and production-hardening tasks are complete. This phase runs after
the codebase gates and before the final `TASK-027` go/no-go decision.

Purpose: test MediCare as real users use it, not as isolated methods or API
endpoints. This phase validates the stabilized release candidate; it is not the
current execution phase and must not interrupt codebase remediation.

### UAT Operating Contract

- Test only against disposable local/staging data. Never use real patient PII,
  real doctor documents, production credentials, or personal notification
  tokens.
- Every run starts from a named persona, fixture revision, app build/commit,
  backend/AI image digest, database migration version, device/OS, and network
  condition.
- A bug record must contain: ID, persona, preconditions, exact steps, expected
  result, actual result, severity, reproducibility, screenshot/video, relevant
  client/server logs, affected data, and cleanup status.
- Severity is user-impact based: P0 data disclosure/loss or account takeover;
  P1 blocked core journey or medically unsafe data; P2 recoverable incorrect
  behavior; P3 polish/accessibility/copy.
- Static source evidence can create a test hypothesis, but only observed runtime
  behavior closes or confirms a UAT case.
- Antigravity may review one bounded journey's source, logs, and sanitized bug
  evidence. It cannot mark a GUI journey passed and must never receive secrets,
  real PII, raw tokens, private eKYC files, or the whole repository.
- Realtime testing remains deferred until `UAT-001` through `UAT-010` pass and
  the core data/session defects are repaired.

### Persona And Fixture Matrix

- `GUEST-01`: clean install, no onboarding/session state.
- `USER-01`: verified normal user with personal profile; member of `FAMILY-A`
  and `FAMILY-B`; active family can be switched.
- `OWNER-01`: owner of `FAMILY-A`, with one adult member and one dependent.
- `MEMBER-01`: regular member of `FAMILY-A`, must not see owner/admin controls.
- `DOCTOR-PENDING`, `DOCTOR-VERIFIED`, `DOCTOR-REVOKED`: one identity per doctor
  lifecycle state, with deterministic booking fixtures.
- `ADMIN-01`: system admin distinct from all family owners/admins.
- Data fixtures include pending/accepted/rejected invitations, active/revoked
  profile grants, medicines and schedules, growth/vaccine/appointment records,
  pending/approved/rejected posts, comments, reports, notifications, bookings,
  and one expired-session case.

### Entry Gate

- [ ] `UAT-000`: establish a reproducible user-test environment.
  - Start disposable PostgreSQL, Redis, backend and optional AI service from a
    clean checkout; record image/commit/schema identifiers.
  - Seed the complete persona/fixture matrix with synthetic data and a reset
    command that restores the same IDs and states.
  - Install a debug/release-candidate APK on at least one emulator/device and
    prove client-to-backend connectivity without disabling TLS/security rules.
  - Current preflight (2026-08-13): repository clean; Android SDK/ADB available;
    no device/emulator connected; Docker daemon unavailable. Status: BLOCKED on
    runtime environment, not a product defect.

### Journey Batches

- [ ] `UAT-001`: clean install, onboarding and public navigation.
  - Clean install -> onboarding -> register/login/policy/back navigation.
  - Verify loading, validation, keyboard, rotation, process recreation, large
    font, TalkBack labels, double taps, and network loss on every public form.
  - Gate: no dead control, crash, invisible error, lost required state, or route
    to an authenticated screen without a valid session.
- [ ] `UAT-002`: authentication, recovery and session lifecycle.
  - Email/password and Google login; wrong credentials; forgot/reset password;
    refresh; concurrent 401; logout; expired/revoked/disabled account; restart.
  - Gate: no account enumeration, refresh storm, protected-screen residue,
    token restoration after logout, or ambiguous recovery outcome.
- [ ] `UAT-003`: personal and dependent health-profile lifecycle.
  - Create/edit/read/delete personal/dependent profiles; missing fields; dates;
    owner/member permissions; switch active profile; invalid/deleted IDs.
  - Gate: no `0/-1` API request, dependent-to-personal mutation, invented health
    measurements, partial-save ambiguity, or unauthorized write/read.
- [ ] `UAT-004`: multi-family membership and profile visibility.
  - Create/join/invite/accept/reject; switch `FAMILY-A/B`; owner/admin/member UI;
    shared personal profile visibility; dependent access; leave/remove/transfer;
    revoke grant; stale headers; logout/login into another account.
  - Gate: authorized relatives can view intended profiles, but no data/action
    crosses family boundaries after switching or revocation.
- [ ] `UAT-005`: medicine, OCR, growth, vaccination and appointment ledger.
  - Cabinet CRUD, schedules/check-in/stock, custom dosage units, expired stock,
    OCR confirm/edit/partial failure/retry, growth same-day writes, vaccine
    add/edit/date/status and appointment create/update/cancel/complete.
  - Gate: no mock success, unsafe defaults, duplicate records, wrong inventory,
    silent partial import, or placeholder reachable in the approved v1 scope.
- [ ] `UAT-006`: group, post, article and community governance.
  - Doctor group request -> admin approve/reject; discover/join/leave/kick;
    host/member role rules; freeze/unfreeze; create/edit/delete/approve/reject
    post; comment/reply; like/unlike; report; moderation and pagination.
  - Gate: permissions match displayed actions; moderation resolves reports and
    notifies authors; rapid taps are idempotent; feed position/state survives
    mutations and process recreation.
- [ ] `UAT-007`: doctor verification and booking lifecycle.
  - Submit eKYC, approve/reject/revoke; discover doctor; patient booking;
    doctor approve/reject/confirm; duplicate booking; cancel/complete/restrict;
    revocation with active bookings and navigation to existing consultation.
  - Gate: no booking for unverified/revoked doctor, no duplicate active session,
    no invalid date/location, and private eKYC media follows purge policy.
- [ ] `UAT-008`: dashboard, notification and deep-link behavior.
  - Generate each notification type; unread/read/read-all; open from foreground,
    background and terminated app; stale/deleted target; wrong-role target;
    unknown destination; multi-family context on arrival.
  - Gate: notification opens only an authorized valid target or shows an
    explicit recoverable message; no silent consumption or context leak.
- [ ] `UAT-009`: admin operations and auditability.
  - User search/pagination; ban/reactivate; role change; last-admin/self guards;
    group requests; reports; content deletion; doctor approval/revocation;
    audit-log review and retry after failed mutations.
  - Gate: every privileged mutation is authorized, idempotent, visible in audit
    history, and leaves dependent data in a defined state.
- [ ] `UAT-010`: resilience, privacy, accessibility and device behavior.
  - Offline launch, network flap, timeout/5xx, background/resume, rotation,
    process death, low storage, permission denial, backup/restore, screenshots,
    large font, TalkBack, contrast and supported screen sizes.
  - Gate: no secret/health data in logs or backups, no crash/data corruption,
    all critical actions remain understandable and recoverable.
- [ ] `UAT-011`: deferred realtime and delivery testing.
  - Run only after `UAT-001` through `UAT-010`: family/group/consultation chat,
    reconnect, expiry, ordering, duplication, message ack/fallback, offline
    notification delivery and unauthorized subscription denial.
- [ ] `UAT-012`: regression replay and user go/no-go.
  - Re-run every P0/P1 reproduction plus the golden journeys on the same RC.
  - Gate: zero open P0/P1, accepted P2 owner/rationale, evidence linked to the
    immutable release artifacts, and explicit PM/engineering go/no-go.

### Execution Order

`UAT-000` -> `UAT-001` -> `UAT-002` -> `UAT-003` -> `UAT-004` ->
`UAT-005` -> `UAT-006` -> `UAT-007` -> `UAT-008` -> `UAT-009` ->
`UAT-010` -> `UAT-011` -> `UAT-012`.

Stop a batch on a new P0/P1, record the bug, repair it as a bounded task, replay
the exact reproduction, then continue from the interrupted checkpoint. This UAT
phase feeds `TASK-026`, `TASK-007`, and `TASK-027`; it does not replace them.

## Phase 2 - Core Baseline And Release Contract (R0-R1)

- [x] TASK-005: Re-verify authenticated backend E2E on a disposable environment. COMPLETE (2026-08-10)
  - Fixed protected `/auth/me` routes returning 403 to anonymous callers by
    replacing the broad public auth matcher with an explicit endpoint allowlist.
  - Fixed dependent-profile membership lookup argument order and aligned its
    unit-test stubs with the `(familyId, userId)` repository contract.
  - Added Flyway V16 so account-less family dependents are valid while a
    validated ownership constraint rejects every invalid ownerless profile.
  - Verification: Maven clean package passed 210/210 tests; disposable
    PostgreSQL/Redis E2E passed 52 assertions; SQL constraint probes passed;
    Antigravity CP4/CP5 final review APPROVE; disposable resources removed.
- [x] TASK-006: Deploy and verify the current AI image with a real service token
  in the target deployment shell. COMPLETE (2026-08-10)
  - Built `medicare-task006-ai:e7146cd` in Docker Desktop 29.5.2 from the
    current AI source; image unit tests passed 13/13.
  - Image metadata verified: non-root `carenest` user, healthcheck present,
    and no `AI_SERVICE_TOKEN` baked into image configuration.
  - Injected a random 64-character runtime-only service token and passed a
    30-assertion disposable runtime matrix: healthy with/without configured
    auth, unconfigured token 503, missing/wrong Bearer 401, valid root/chat
    200, oversized request 413, and valid auth after restart 200.
  - Token was absent from image config, response bodies, and container logs;
    host environment, test containers, and test ports were cleaned afterward.
  - GitHub Actions run 31329537859 passed `ai-test`, AI Docker Scout, and
    secret scan for commit `e7146cd`.
  - Boundary: external provider/model activation was intentionally disabled;
    this gate verifies the existing backend-to-AI service credential contract.
  - Antigravity source/matrix review was not run because the external-egress
    safety gate rejected both payloads; no source or auth contract was exported.
- [ ] TASK-007: Run Android realtime/device smoke and record the device matrix. DEFERRED (2026-08-10)
  - Deferred by user decision until core logic, AI boundary, and application
    structure are complete. For the selected native client, execute after
    TASK-026 and close it through TASK-027. If a replacement client is later
    approved, execute after TASK-021 and before the conditional TASK-015.
  - This remains a mandatory R6 release gate and cannot be waived by emulator
    or unit-test results.
- [ ] TASK-008: Production operations epic. Complete only when TASK-008A-E pass.
  - [x] TASK-008A: Define release SLO/SLI, environment ownership, RPO/RTO,
    retention classes, backup scope, and rollback authority. COMPLETE (2026-08-10)
    - Contract: `resources/docs/RELEASE_OPERATIONS_CONTRACT.md` (local-only).
    - Runtime evidence: 4 services; PostgreSQL is durable source of truth;
      Redis holds ephemeral refresh-session security state; uploaded media is
      currently at risk in the backend container filesystem.
    - Schema evidence: 39 tables, 67 FKs, 0 explicit `ON DELETE` actions, and
      only `health_profiles` has soft-delete; direct account deletion is
      structurally blocked and requires an explicit TASK-008E workflow.
    - Antigravity completed bounded runtime and schema audits. Accepted facts
      were independently checked; unsupported Actuator/user/timeout and
      reconstructability claims were rejected or downgraded to UNKNOWN.
  - [x] TASK-008B: Add structured logs, correlation IDs, health/readiness,
    metrics, and alert thresholds after repository paths are final. COMPLETE (2026-09-08).
    - [x] TASK-008B1: Add bounded request correlation and health/readiness
      contract. COMPLETE (2026-08-13).
      - Added safe `X-Request-Id` propagation with UUID fallback, MDC cleanup,
        and a console pattern carrying `requestId`; no auth headers, cookies,
        request bodies, credentials, or email addresses are logged by the new
        filter.
      - Exposes only Actuator `health`; liveness and readiness groups are
        available at `/api/v1/actuator/health/liveness` and
        `/api/v1/actuator/health/readiness`. Details remain hidden; `env`,
        `beans`, `configprops`, `mappings`, and `info` are not public.
      - Focused observability/security tests passed 9/9. Full Maven backend
        suite passed 226/226 after the final security tightening.
      - Independent review accepted the scope and `git diff --check` passed.
    - [x] TASK-008B2A: Add metrics export contract and minimum alert thresholds. COMPLETE (2026-08-13).
      - Added managed Spring Boot Micrometer Prometheus registry (`micrometer-registry-prometheus`) without hardcoding an unmanaged version.
      - Exposes only `health` and `prometheus` through Actuator (`management.endpoints.web.exposure.include=health,prometheus`). `/actuator/prometheus` is protected by Spring Security (`anyRequest().authenticated()`) and returns 401 Unauthorized when unauthenticated. Public health, liveness, and readiness endpoints remain public. No `env`, `info`, `beans`, `configprops`, or `mappings` endpoints are exposed.
      - Configured bounded `http.server.requests` percentile histograms
        (`percentiles-histogram.http.server.requests=true` and SLO buckets) for
        p95/p99 latency tracking without high-cardinality or sensitive
        user/family/token labels. Details remain hidden (`show-details: never`).
      - Updated local-only `RELEASE_OPERATIONS_CONTRACT.md` with concrete alert
        thresholds and explicit no-sensitive-label rules. Available metrics are
        distinguished from alert rules still awaiting a monitoring platform;
        missing sources are marked pending instrumentation.
      - Focused observability tests (`ActuatorHealthSecurityIntegrationTest`) passed 9/9. Full Maven backend suite passed 230/230 tests cleanly.
      - [x] TASK-008B2B: Add bounded domain metrics for scheduler delay,
        authentication anomalies, and AI/provider fallback; choose the protected
        scrape/alert platform and prove dashboards plus alert delivery. COMPLETE (2026-09-08).
      - [x] TASK-008B2B1: Add bounded reminder scheduler execution metrics. COMPLETE (2026-08-13).
        - Added timers for appointment/medication job execution, batch-size
          summaries, and completed/failed processor-invocation counters using
          only fixed `job` and `outcome` tags.
        - Preserved cron expressions, query windows, per-item failure isolation,
          processor transaction boundaries, and reminder idempotency.
        - True cron trigger delay remains deferred because the current
          zero-argument `@Scheduled` methods do not expose scheduled fire time.
        - Focused scheduler tests passed 12/12; full backend suite passed
          232/232; `git diff --check` passed.
      - [x] TASK-008B2B2: Add bounded authentication anomaly metrics without
          account-enumeration or sensitive/high-cardinality labels. COMPLETE (2026-09-08).
        - [x] TASK-008B2B2A: Instrument bearer JWT validation outcomes. COMPLETE (2026-08-13).
          - Added `carenest.auth.jwt.validation` with only bounded
            `outcome=success|rejected`; absent/non-Bearer headers and requests
            with existing authentication are not counted.
          - Replaced exception-derived JWT warning content with a fixed message.
            Metric registry failures cannot alter authentication or filter-chain
            behavior.
          - Focused JWT tests passed 8/8; full backend suite passed 239/239;
            `git diff --check` passed.
        - [x] TASK-008B2B2B: Add bounded password login and refresh/logout
          outcomes while separating expected rejection from system failure. COMPLETE (2026-08-13).
          - Added fixed `success|rejected|error` outcomes for password login,
            refresh rotation, and logout; no identity, token, request, or
            exception-derived labels are exported.
          - Preserved exact exception instances and existing response semantics,
            token validation, rotation/consume order, and session behavior.
            Metric registry failures remain fail-open.
          - Focused auth service tests passed 19/19; full backend suite passed
            247/247; `git diff --check` passed.
        - [x] TASK-008B2B2C: Remove raw Google verifier error details from API
          responses and add bounded Google login outcomes. COMPLETE (2026-08-13).
          - Replaced exception-derived Google verifier responses with the fixed
            message `Không thể xác thực ID Token từ Google`; no token, email,
            provider detail, exception message, or identity is logged/exported.
          - Added `carenest.auth.google.login` with only bounded
            `outcome=success|rejected|error`. Signature failures and invalid
            token payloads are rejected; I/O and downstream runtime failures are
            errors; successful responses are counted only after construction.
          - Network-free focused tests passed 25/25; full backend suite passed
            253/253; exact exception propagation, single-outcome counting,
            source leak scan, and `git diff --check` passed.
      - [x] TASK-008B2B3: Add bounded Java backend AI gateway latency and
        outcome metrics without prompts, OCR content, tokens, or raw URLs. COMPLETE (2026-08-23).
        - Added fixed operation/outcome metrics and latency timers for chat and OCR.
        - Tags are bounded to operation and outcome only; no prompt, OCR content, token,
          identity, or raw URL is recorded. Metric failures remain fail-open.
        - Contract tests cover success, configuration failure, upstream failure, bounded
          tags, and broken metric registries. Existing full backend verification passed.
      - [x] TASK-008B2B4: Select protected scrape/alert infrastructure and prove
        dashboards plus alert delivery. COMPLETE (2026-09-08).
        - Historical static CP3 (2026-09-07): monitoring secret preflight passed with temporary values and merged Compose configuration validated successfully without starting containers. At that time Docker runtime evidence was unavailable; the runtime gate was later rerun successfully on 2026-09-08.
        - Historical runtime recheck (2026-09-07): `docker desktop start` and Docker Desktop process launch did not create the Linux engine pipe; the local Docker Desktop environment blocked runtime evidence at that time; it is superseded by the 2026-09-08 runtime evidence below.
        Runtime evidence (2026-09-08): Docker Engine 29.7.2 is available; medicare-backend, PostgreSQL, Redis, Prometheus, Alertmanager, and Grafana are running, with backend/db/Redis healthy. Prometheus `/api/v1/query` reports `up{job="medicare-backend"}=1`; Prometheus readiness and rule-group health are OK.
        Grafana `/api/health` reports database `ok`, dashboard file `medicare-overview.json` is mounted, and provisioning completed without dashboard errors. Alertmanager readiness is OK; a synthetic alert was delivered to a temporary webhook receiver and its alert name was verified.
      - Runtime contract: Prometheus uses a protected bearer-token scrape of backend
          metrics; Alertmanager uses a secret-file webhook with resolved alerts;
          Grafana dashboard provisioning and Prometheus rule tests exist.
        - Static fix: the backend-unavailable alert now catches both an explicit
          `up == 0` and an absent scrape target; the absent-target vector is
          covered in `alerts_test.yml`.
        - Verification: monitoring YAML and merged Compose validate successfully; runtime scrape,
          dashboard provisioning, alert-rule health, and synthetic webhook delivery all passed
          on 2026-09-08.
  - [ ] TASK-008C: Implement encrypted backup and perform a measured restore
    drill for PostgreSQL and user-owned uploaded data.
    - Runtime recheck (2026-09-09): an isolated PostgreSQL 16 fixture with synthetic media was backed up to encrypted primary and secondary roots, verified by SHA-256, then restored through restore.sh with MANAGE_APPLICATION_SERVICES=false. The restored DB row and media payload matched exactly; the drill emitted RESTORE_DRILL_METRICS status=SUCCESS rpo_age_sec=2 rto_elapsed_sec=3. Temporary Docker network/container/volume and age material were removed after the drill. This confirms the local script path; off-host storage, scheduling, retention policy, and production-like data rehearsal remain deployment-owned gates.
    - Partial evidence (2026-09-08): encrypted PostgreSQL/media backup and staged restore scripts were exercised on isolated fixtures. SHA-256 archives passed; restored DB row and media SHA-256 matched; RPO was 58 seconds and RTO was 3 seconds. A bounded `MANAGE_APPLICATION_SERVICES=false` flag prevents external-database drills from stopping live services while production default remains true.
    - Partial instrumentation (2026-09-08): `backup.sh` now atomically writes a non-sensitive status file with last-attempt/last-success timestamps. A read-only Python exporter exposes bounded freshness metrics; Prometheus scrapes it and alerts on missing or stale backups. Python tests 2/2, Prometheus rule tests, Compose validation, shell checks, exporter container smoke, and backup status fixture passed. Commit `b2b7bbce` pushed to `medicare/main`.
    - Remaining release gates: schedule/retention execution, two recoverable copies including off-host storage, and a production-like representative-data rehearsal.
    - TASK-008C1 partial (2026-09-08): backup.sh now supports an encrypted
      secondary copy with atomic staging, checksum verification, separate-root
      validation, production separate-device enforcement, and retention pruning
      in both roots. Backup status/exporter metrics expose secondary freshness;
      Prometheus alerts cover missing/stale required copies. A systemd service
      and persistent daily timer provide the deployable schedule contract.
      Python exporter tests, Git Bash shell syntax, Prometheus rule tests, and
      production/monitoring Compose validation passed. Remaining gates are a
      real off-host destination, scheduled execution evidence, PITR/WAL or an
      approved equivalent <=15-minute recovery mechanism, and representative
      production-like restore rehearsal.
    - TASK-008C1A partial (2026-09-08): production systemd backup now also
      requires an explicit external PostgreSQL URL, preventing a silent
      fallback to an unused local database. Preflight failure and Compose
      validation passed. The external URL, off-host mount, and scheduled
      execution remain deployment-owned evidence.
  - [ ] TASK-008D: Rehearse application rollback and forward-only Flyway
    recovery without rewriting migration history.
    - Partial evidence (2026-09-08): source-built backend image applied clean Flyway history through V36 (34 successful entries, 0 failures) in an isolated PostgreSQL/Redis rehearsal. The older image failed closed on a V20 checksum mismatch without `repair` or history mutation; the current image then recovered healthy with history unchanged.
    - Remaining release gates: approved immutable rollback artifact/config decision, representative pre-release data replay, and an explicit canary/rollback decision log.
    - TASK-008D1 partial (2026-09-08): release-only Compose override and
      rollback.sh now require immutable backend/AI @sha256 images, explicit
      CONFIRM_ROLLBACK=YES, --no-build, --pull never, and no Flyway repair
      or down-migration path. Shell/Python contract tests and merged Compose
      validation passed; mutable-tag preflight fails closed. Actual rollback,
      representative-data replay, and canary decision evidence remain open.
  - [ ] TASK-008E: Enforce approved retention, account deletion, and audit-data
    handling rules with tests and evidence.
    - Partial code evidence (2026-09-04): auth retention now clears reset-password tokens at the exact expiry boundary (<= now); focused retention tests passed 2/2 and full backend passed 710/710 with 0 failures and 3 skipped. Account deletion recovery/purge/tombstone policy remains open pending TASK-022 approval.
    - Partial concurrency evidence (2026-09-08): account deletion now locks the user row by canonical email before password, family, and dependency checks; focused deletion tests passed 5/5 and full backend passed 727 tests with 0 failures and 3 skipped. This serializes repeated deletion requests without changing provider/password or shared-profile behavior. Recovery-window/tombstone policy remains open pending TASK-022 approval.

## Phase 3 - AI Contract Freeze (R1)

- [x] TASK-009: Confirm the canonical AI source inventory. COMPLETE (2026-08-10)
  - The project has no separate `ai-service` repository or branch.
  - `CareNest/ai` is the only in-scope AI source. No external AI repository was
    cloned, audited, compared, or imported.
  - Repository names or screenshots from unrelated projects must not be used as
    MediCare sources without an explicit project-specific confirmation.
- [x] TASK-010: Select one canonical AI source and version the boundary. COMPLETE (2026-08-10)
  - Acceptance: no duplicate service ownership; request/response schemas,
    provider policy, auth, timeouts, and errors are versioned and pinned.
  - `CareNest/ai` is the only canonical AI source; no external AI repository is
    part of MediCare.
  - OCR preserves `total_quantity` and remains pinned to
    `ocr.medication.v1`; structured chat responses now declare `chat.v1` and
    reject missing or unsupported provider versions with controlled 502 errors.
  - Backend gateway deadline is 15 seconds; AI provider attempts are 4 seconds
    inside a strict 13-second total budget with at most two retries.
  - Deterministic 4xx and malformed provider output fail without retry;
    retryable 408/429/5xx/network failures remain bounded, and provider response
    bodies are not exposed in service errors.
  - Provider credentials are available only to the AI service. Compose resolves
    the new settings with legacy aliases and passes validation.
  - Evidence: 29/29 AI tests from the built image, 210/210 backend tests,
    Compose config validation, Docker Scout 0C/0H/0M/0L, and GitHub Actions
    run `31370767986` completed successfully on commit `7962f17`.
- [x] TASK-011: Integrate and verify the selected AI service in one bounded
  task; preserve fail-closed auth and input limits. COMPLETE (2026-08-10)
  - Acceptance: backend-to-AI contract tests, provider-disabled fallback,
    provider-enabled staging smoke, image scan, and rollback evidence pass.
  - Five Java gateway contract tests verify bearer auth, canonical paths,
    `chat.v1`, `ocr.medication.v1`, `total_quantity`, fail-closed local token
    handling, generic upstream errors, and additive rollback compatibility.
  - Provider-disabled runtime smoke passed with authenticated chat/OCR fallback
    and unauthorized 401 behavior.
  - Provider-enabled deterministic smoke passed through the real Gemini HTTP
    client against an isolated synthetic provider; no live API key or Internet
    provider request was used. Live vendor smoke remains a TASK-025 release
    rehearsal gate because it requires controlled secret and cost approval.
  - Rollback image `medicare-task006-ai:e7146cd` started successfully and served
    authenticated chat/OCR responses; the new backend accepts its legacy
    payloads with the expected nullable additive fields.
  - Evidence: 215/215 backend tests, 29/29 AI image tests from TASK-010,
    provider-disabled/enabled runtime matrices, backend image build, and Docker
    Scout 0C/0H/0M/0L. Commit `dbc9e5a` is on `main`; GitHub Actions run
    `31378575332` completed successfully.

R1 exit: TASK-008A and TASK-009 through TASK-011 are complete; API v1, Flyway,
service auth, and AI schemas have named owners and change-control rules.

## Phase 4 - Repository Refactor (R2)

- [x] TASK-012: Inventory all path consumers and record an old-to-new path
  matrix before moving folders. COMPLETE (2026-08-10)
  - Acceptance: CI, Compose, Docker contexts, Maven, Gradle, scripts, README,
    ignore rules, and local tooling consumers are all accounted for.
  - Evidence: the accepted matrix is recorded in ignored local
    `FOLDER_REFACTOR_PLAN.md`; it covers intermediate and final resolution bases,
    move ownership, public documentation, runtime-relative uploads, and ignored
    IDE/local configuration.
  - Antigravity TASK-012A was independently reviewed. Valid path references were
    accepted; fabricated line counts and Compose paths that ignored the future
    `infra/compose` resolution base were rejected.
- [x] TASK-013: Move infrastructure and scripts with CI/Compose path updates.
  COMPLETE (2026-08-10)
  - One move set per commit; merged Compose config and security exposure must
    remain equivalent.
  - Root Compose files moved to `infra/compose`;
ame: carenest` preserves
    project, network, and volume identity after the resolution base changed.
  - Placeholder base/local normalized configs are byte-identical before and
    after the move. Both Compose image builds and Docker Scout 0C/0H/0M/0L
    passed.
  - Commit `a0bd998` is on `main`; GitHub Actions run `31396386842` completed
    successfully. No tracked script existed to move; ignored internal scripts
    remained local and unpublished.
- [x] TASK-014A: Move backend to `apps/backend` without package, API, Maven,
  Flyway, or runtime behavior changes. COMPLETE (2026-08-10)
  - All 406 tracked backend implementation/configuration/migration files were
    byte-identical before and after the move; all 408 backend paths were
    recorded as renames in commit `5892055`.
  - Clean backend tests passed 215/215. Fresh production PostgreSQL/Redis
    register, login, `/auth/me`, and family-list probes passed; Flyway reached
    V16. The V15-to-V16 upgrade probe completed with zero failed migrations.
  - Compose built the backend from `apps/backend`; local Scout reported
    0C/0H/0M/0L. GitHub Actions run `31398343507` passed backend, AI, Android,
    Gitleaks, and both Scout jobs.
- [x] TASK-014A1: Repair the pre-existing PostgreSQL QA `DatabaseSeeder`
  foreign-key defect before any further application move. COMPLETE (2026-08-10)
  - Acceptance: a disposable fresh database with `prod,qa` profiles seeds
    successfully; every `user_group_memberships` reference resolves to its
    persisted owner; seeded account login and authorization checks pass; tests
    cover ordering/transaction behavior without expanding product scope.
  - Root cause: baseline FKs for memberships and posts targeted retired
    `community_groups`, while the JPA relationships target `chat_groups`.
  - V17 copies/maps unambiguous referenced legacy groups by their unique name,
    rejects conflicting ID meanings, and repoints both FKs transactionally.
  - Fresh QA seed/login/community authorization passed. V16-to-V17 legacy data
    migration passed; the ambiguity probe failed as designed and rolled back to
    V16 with its row and old FK intact. Tests passed 217/217.
  - Commit `808779d` is on `main`; GitHub Actions run `31407091865` passed all
    required push jobs.
- [x] TASK-014B: Move the canonical AI service to `apps/ai` without schema,
  auth, provider, or image behavior changes. COMPLETE (2026-08-11)
  - All 18 tracked AI files remained byte-identical; the move was recorded as
    renames and no Python, Dockerfile, requirements, auth, or provider code was
    changed.
  - AI tests passed 29/29 before and after the move. Compose built the image
    from `apps/ai`; Scout passed 0C/0H/0M/0L with 65 packages and 27 MB.
  - Compose semantics were identical after normalizing only the expected build
    context. CI/README consumers now resolve `apps/ai`.
  - Commit `10428ea` is on `main`; GitHub Actions run `31459097099` passed
    backend, AI, Android, Gitleaks, and both Scout jobs.
- [x] TASK-014C: Move the current Android client to `apps/android-legacy` and
  keep its build as the migration reference and rollback artifact.
  - COMPLETE (2026-08-11): 247 tracked Android paths moved with `git mv`;
    only `.github/workflows/ci.yml` and the public `README.md` were updated as
    path consumers. No package, dependency, signing, API, or product behavior
    changed.
  - Independent verification: `:app:testDebugUnitTest` and
    `:app:assembleDebug` both passed from `apps/android-legacy`; rename
    detection is 100%, `git diff --check` is clean, and no active `frontend`
    path consumer remains.
- [ ] TASK-015: Retire and archive Android Compose only after TASK-021 and the
  deferred TASK-007 pass on the approved device matrix, and only after an
  explicit decision that a replacement client is ready or native Android is
  being retained as the release client.
  - Preserve the final Android commit/tag and signed rollback artifact for the
    first replacement-client release window, if migration is approved.

R2 exit: all build/test/deploy commands run from the transitional target
layout; no stale path remains and no application behavior changed.

## Phase 5 - Client Strategy And Optional Migration (R3-R4)

- [x] TASK-016A: Decide whether to retain native Android or add a replacement
  client (React Native, Flutter, or another approved option) from requirements:
  camera/OCR, push, Google auth, secure keychain, realtime, background
  behavior, Android/iOS ownership, team skills, and release cost.
  - COMPLETE (2026-08-11): native Kotlin/Compose remains the current release
    client. No RN/Flutter rewrite is approved in the stabilization window.
    Revisit only after an iOS/cross-platform requirement or a bounded canary
    demonstrates a material release benefit.
- [ ] TASK-016B: Create a fresh client shell only if TASK-016A approves a
  replacement client.
  - Use pinned toolchains, environment validation, and no application feature
    code until the shell builds in CI.
  - Any archive is read-only reference material; never copy its `.env`,
    dependencies, generated native output, or architecture blindly.
- [ ] TASK-017: Prove the selected client foundation, if migration is approved.
  - Secure token storage, refresh rotation/logout, typed API boundary,
    navigation, error mapping, server-state cache, offline policy, deep links,
    permissions, and telemetry hooks must pass before feature migration.
- [ ] TASK-018: Migrate family/profile/dashboard as the canary vertical slice
  only if a replacement client is approved.
  - Acceptance includes multi-family switching, shared profile visibility,
    cross-family isolation, loading/empty/error/offline states, accessibility,
    and contract tests.
- [ ] TASK-019: Migrate medication, vaccination, growth, and appointment
  vertical slices with notification and background-state contracts.
- [ ] TASK-020A: Migrate doctor, booking, consultation, admin/eKYC, community,
  and social slices only where they exist in the approved product scope.
- [ ] TASK-020B: Migrate realtime chat and notifications with reconnect,
  deduplication, ordering, stale-event, and background/resume tests.
- [ ] TASK-020C: Migrate AI chat, OCR/camera, and voice with explicit consent,
  payload limits, timeout/cancel, safety response, and manual-confirmation gates.
- [ ] TASK-021: Run complete parity, accessibility, performance, and release
  candidate checks on the selected replacement client.
  - Every approved feature must map to API, state, UI, test, and rollback
    evidence; unresolved parity items block TASK-007 and TASK-015.

TASK-016A starts immediately after R2. If a replacement client is approved,
Android and the replacement coexist through R4; otherwise the native Android
client remains the release client and the migration tasks stay deferred.

## Phase 6 - Production Hardening And Release (R5-R6)

- [ ] TASK-022: Define privacy/consent/medical-disclaimer product contracts.
- [ ] TASK-023: Complete TASK-008B-E and pass security, dependency, SBOM,
  secret, image, performance, rate-limit, and abuse-case gates.
  - [ ] TASK-023A: Re-audit authorization, multi-family membership, authorized
    profile sharing, invitation/revocation, and cross-family isolation.
  - [ ] TASK-023B: Close secret, dependency, SBOM, image, SAST, authentication,
    session, upload, and infrastructure security gates.
  - [ ] TASK-023C: Prove bounded rate limits and abuse controls on costly or
    externally reachable operations.
  - [ ] TASK-023D: Meet approved API, database, scheduler, AI-boundary, and
    mobile critical-flow performance/soak budgets.
- [ ] TASK-024: Publish the public MediCare release process and open-source
  policy without exposing internal audits, credentials, or operational data.
- [ ] TASK-025: Rehearse a clean staging deployment from zero, upgrade from the
  previous schema, backup/restore, and rollback/forward recovery.
- [ ] TASK-026: Build the signed release candidates for the selected client and
  validate environment separation, permissions, deep links, push, camera/OCR, realtime,
  crash reporting, and store metadata.
- [ ] TASK-027: Execute deferred TASK-007 and record the final client go/no-go;
  execute TASK-015 only when an approved replacement client has also passed
  the complete parity and device gates.
- [ ] TASK-028: Run canary release, monitor SLOs, exercise rollback authority,
  and promote the immutable release artifact.
- [ ] TASK-029: Tag and publish MediCare v1.0 with checksums, migration notes,
  known limitations, support ownership, and post-release monitoring window.

## Phase 7 - Post-Release Growth

- [ ] TASK-030: Prioritize new features only after v1.0 stability metrics and
  incident review are acceptable.
- [ ] TASK-031: Deliver approved features behind contracts, tests, telemetry,
  and staged rollout controls.

## Current Decision Log

- Superseding owner decision (2026-10-16): RN-only V1; legacy Android is
  reference-only and not a compatible rollback client for the current approval
  API contract. Historical native-Android and rollback assumptions below do
  not govern this release.
- Backend and database remain the stable product core during mobile migration.
- Any replacement client is a new implementation, not a blind copy of an
  incomplete archive.
- Repository refactor starts only after the canonical AI boundary and release
  operations contract are frozen at R1.
- A replacement client starts only after the R2 path refactor passes and the
  client strategy decision approves it; it is developed beside
  `apps/android-legacy` until parity is proven.
- Realtime/device testing is deferred to the final parity gate, but it remains
  mandatory before the Android rollback client can be retired.
- TASK-008 is an epic of five independently verified operations tasks, not one
  broad infrastructure change.
- Internal audits, agent workflow, QA data, dumps, and generated artifacts stay
  local-only.
- Existing API and Flyway contracts are preserved unless a versioned change is
  explicitly approved.
- Historical stabilization snapshot (superseded 2026-10-26): the next task was
  to begin PLAN-S1-02 domain transition batches for auth/session
  recovery, core health flows, doctor/booking/consultation, and community
  moderation, then advance to PLAN-S1-03 query budgets.
  R1, R2, TASK-016A, TASK-008B, TASK-008B2A, TASK-008B2B1, TASK-008B2B2,
  TASK-008B2B3, and TASK-008B2B4 are complete; the current release client
  was native Android at that historical checkpoint. Current V1 is RN-only.
  Release operations still follow TASK-008C ->
  TASK-008D -> TASK-008E -> the deferred TASK-007 device/realtime gate. The
  technical upgrade plan is recorded separately and deferred until
  stabilization is complete.

## Deferred Technical Upgrade Plan

This plan is recorded for the post-stabilization upgrade window. It is not
active during R2 path refactoring and must not be bundled into TASK-014C.

- [ ] UPGRADE-001: Move Java 17 to Java 21 in local runtime, Docker, and CI;
  verify Maven tests, image scan, migration probes, and rollback.
- [ ] UPGRADE-002: Align AI CI with the Python 3.12 runtime and perform a
  pinned dependency refresh with the 29-test AI contract suite.
- [ ] UPGRADE-003: Refresh Android dependencies in a separate maintenance
  batch, prioritizing alpha security components, CameraX, Coil, Retrofit/
  OkHttp, and the STOMP/RxJava 2 realtime path.
- [ ] UPGRADE-004: Pin PostgreSQL, Redis, and application base images by digest
  and retain the Docker Scout/SBOM gates.
- [ ] UPGRADE-005: Complete production hardening: structured observability,
  encrypted backup/restore drills, uploaded-media durability, Redis recovery
  policy, and release rollback rehearsal.

Upgrade order: UPGRADE-001/002 -> UPGRADE-003/004 -> UPGRADE-005. Each item is
an independent checkpointed task; no combined platform rewrite is approved.

## Active Task Log

### TASK-001

- State: COMPLETE
- Owner: Codex coordinates; Antigravity performs bounded sub-agent work.
- First action: authenticate Antigravity, then run the read-only baseline audit.
- Evidence: backend 208 tests, AI 13 tests, Android debug 26 tasks, Android
  release with non-secret placeholder, Docker daemon, and local tracked-source
  marker scan recorded.

### TASK-002

- State: COMPLETE
- Owner: Codex coordinates; Antigravity proposes and validates the bounded CI patch.
- Scope: CI only; add AI tests, secret scanning, dependency checks, and image
  policy without introducing credentials or changing product behavior.
- Evidence: GitHub Actions run `31325028881` completed successfully after the
  dependency and runtime remediations; backend Scout reported `0C/0H`, AI
  Scout passed, and all non-PR jobs were green.

### TASK-002A

- State: COMPLETE
- Evidence: `.github/workflows/ci.yml` adds only `ai-test`; Python 3.11,
  pinned `apps/ai/requirements.txt`, and `python -m unittest discover -s tests`.
  CP4/CP5: 13 tests passed; existing backend and Android jobs preserved.

### TASK-002B1

- State: COMPLETE
- Scope: CI secret scanning only; no application source, dependency, or image
  changes.
- Evidence: `secret-scan` uses Gitleaks Action v3, full history checkout,
  `contents: read`, comments/artifact uploads disabled; CP4/CP5 passed.

### TASK-002B2

- State: COMPLETE
- Scope: pull-request dependency review only; no application source or image
  changes.
- Evidence: `dependency-review` is PR-only, uses action v4, runtime/high
  threshold, `comment-summary-in-pr: never`, and `contents: read`; CP4/CP5
  passed.

### TASK-002B3

- State: COMPLETE
- Scope: Docker/Scout image policy only; no application source or workflow
  behavior outside the image gate.
- Evidence: `.github/workflows/ci.yml` builds the backend and AI images with
  `load: true`, `push: false`, then runs `docker/scout-action@v1` for critical
  and high CVEs with a failing exit code and no PR comment or artifact upload.
  Docker Hub login is secret-backed only and the job has `contents: read`.
  Antigravity CP4/CP5 review passed. Local AI image scan passed with 0
  critical/high findings; the backend local scan was blocked while downloading
  the Trivy Java DB due a network reset, not by a reported CVE.
- Prerequisites for remote verification: configure `DOCKERHUB_USERNAME` and
  `DOCKERHUB_TOKEN` repository secrets and enable the GitHub Dependency Graph.

### TASK-002C

- State: COMPLETE
- Scope: Run the resulting GitHub CI checks and record their outcomes only;
  no product or workflow changes unless a check exposes a reproducible defect.
- Acceptance: backend, AI, Android, Gitleaks, dependency review, and both
  Docker Scout matrix entries complete with evidence; no secret values are
  printed or committed.
- Evidence (2026-08-09): run `31322641265` proved both Docker Hub logins and
  image builds, with AI Scout passing; backend Scout found 42 vulnerabilities
  (6 critical, 36 high). Run `31322875732` confirmed the same backend findings
  after matrix serialization. Run `31323445623` passed backend tests, AI,
  Android, and Gitleaks while the dependency patch reduced the backend image
  to 9 vulnerabilities in 7 packages. Run `31323771302` passed image build,
  backend tests, AI, Android, and Gitleaks; the Alpine upgrade executed but
  Scout still reported the same 9 upstream residuals. Run `31325028881`
  passed every applicable push job; backend Scout reported `0C/0H` and no
  vulnerable packages after TASK-002G. Dependency review was correctly skipped
  because it is intentionally pull-request-only.

### TASK-002D

- State: COMPLETE
- Scope: `backend/pom.xml` dependency remediation only.
- Evidence: upgraded Spring Boot parent `3.3.5` to `3.3.12` and added verified
  BOM overrides for Jackson `2.18.8`, Netty `4.1.136.Final`, PostgreSQL
  `42.7.12`, and Tomcat `10.1.55`. Maven dependency tree resolved cleanly;
  backend full suite passed 208/208. Remote Scout reduced 42 findings to 9.

### TASK-002E

- State: COMPLETE
- Scope: decision review for a Spring Boot minor-line upgrade.
- Evidence: Antigravity CP0/CP1 returned NO-GO for `3.3.12` to `3.5.16` because
  the current residual findings have no published fixed versions and the
  minor-line move adds compatibility risk without verified security benefit.
  This conservative decision was later superseded when official advisories,
  the Spring Boot `3.5.16` BOM, 208 passing tests, and a green remote image scan
  supplied the missing compatibility and remediation evidence.

### TASK-002F

- State: COMPLETE
- Scope: `backend/Dockerfile` runtime OS update only.
- Evidence: added `apk upgrade --no-cache` before dropping root privileges.
  Remote build passed and non-security jobs remained green; Scout still found
  Alpine sqlite `3.51.2-r0`, confirming the upstream fix is unavailable.

### TASK-002G

- State: COMPLETE
- Scope: remove the remaining upstream CVEs without suppressing or weakening
  the critical/high gate.
- Evidence: Spring Boot `3.5.16` resolved Security `6.5.11`, Framework `6.2.19`,
  Micrometer `1.15.12`, and Jackson `2.21.4`; Springdoc moved to compatible
  `2.8.17`. Backend tests passed 208/208. The runtime moved from Alpine to the
  supported, digest-pinned distroless Java 17 Debian 13 nonroot image. Local
  SBOM contained no SQLite, and the runtime probe verified Java 17, UID/GID
  `65532:65532`, and writable uploads. GitHub Actions run `31325028881` built
  the full image and Docker Scout reported `0C/0H` with no vulnerable packages.

### TASK-014A

- State: COMPLETE
- Scope: move `backend/` to `apps/backend/` and update only path consumers.
- Evidence: 406 critical tracked files remained byte-identical; clean Maven
  tests passed 215/215; fresh and V15-to-V16 PostgreSQL migration probes passed;
  authenticated production API probes passed; local image build and Scout
  passed; commit `5892055` and CI run `31398343507` are green on `main`.
- Deferred finding: the existing QA seeder violates a PostgreSQL foreign key
  while inserting `user_group_memberships` on a fresh database. This was not
  caused by the path-only move and is isolated as TASK-014A1.

### TASK-014A1

- State: COMPLETE
- Owner: Codex owns business-rule analysis and verification; Antigravity may
  receive only bounded, non-sensitive file sets after the defect is reproduced
  and the task contract is fixed.
- Scope: correct QA seed persistence/FK integrity only; no feature expansion, schema
  redesign, public API change, or unrelated repository move.
- Antigravity handoff: CP1 was accepted. Its CP2 was rejected because it named
  a match-by-name strategy without a complete copy/remap algorithm or collision
  handling. Codex supplied and independently verified the stricter contract.
- Evidence: V17 repoints both membership/post FKs to `chat_groups`, preserves
  deterministic legacy references, and aborts ambiguous IDs transactionally.
  Fresh `prod,qa` startup reached V17, seeded 3 groups/7 memberships/3 posts,
  logged in a seeded user, and returned 2 authorized groups. The V16 upgrade
  preserved two membership/post relationships; the ambiguity probe retained
  V16, the old FK, and the original row. Maven passed 217/217. Commit `808779d`
  and CI run `31407091865` are green on `main`.

### TASK-014B

- State: COMPLETE
- Scope: move the canonical `ai/` service to `apps/ai/` and update path
  consumers only.
- Evidence: 18/18 tracked source/config/test hashes identical; AI tests passed
  29/29 before and after; Compose config matched after context normalization;
  image content/config remained unchanged; local Compose build and Scout
  passed 0C/0H/0M/0L. CI consumers and public README paths were updated.
- Exact stale-path and changed-line secret scans were clean. Commit `10428ea`
  is on `main`; GitHub Actions run `31459097099` is green. Internal docs remain
  ignored and local-only.

### Local checkpoint 2026-09-07 - Android family/profile ID normalization

- Scope: \`FamilyRepository.normalized()\` and dashboard member/profile mapping only.
- Finding: non-positive \`familyMemberId\`, \`profileId\`, or \`userId\` values could survive a
  family response and be reused as selectors or downstream request identifiers.
- Patch: normalize non-positive IDs to \`null\` at repository and selector boundaries; fallback only to positive IDs; keep the
  existing family/profile API contract unchanged.
- Evidence: focused \`FamilyRepositoryContractTest\` and \`DashboardViewModelTest\` passed;
  full \`:app:testDebugUnitTest\` passed. This checkpoint is local-only and must not be
  committed or pushed.

### Local checkpoint 2026-09-07 - account deletion verification media purge

- Scope: account deletion cleanup for personal doctor-verification documents only.
- Patch: clear persisted documentUrl and purge timestamp, then queue owned doctor-verifications media in PENDING_DELETE with reason ACCOUNT_DELETED; public article media policy remains unchanged.
- Evidence: focused AccountDeletionServiceImplTest passed 5/5; full backend mvn test -DskipITs passed 721 tests, 0 failures, 3 skipped. This checkpoint is local-only and must not be committed or pushed.

### Local checkpoint 2026-09-07 - AI chat conversation routing

- Scope: backend AI chat session selection and ownership validation only.
- Finding: request conversationId was included in the idempotency hash but ignored during session selection, so a user with multiple sessions could append to the wrong active session.
- Patch: resolve an explicitly requested session by current-user ownership, require ACTIVE status, validate before quota consumption, and pass the validated session into the chat flow; new-session behavior remains unchanged.
- Evidence: focused ProviderAiChatServiceImplTest passed 14/14; full backend suite passed 723 tests, 0 failures, 3 skipped. This checkpoint is local-only and must not be committed or pushed.

### Local checkpoint 2026-09-07 - AI chat idempotency ordering

- Scope: preserve completed idempotency replay while validating explicit conversation ownership before quota/provider execution.
- Patch: completed keyed requests replay before session revalidation; new or non-replayed requests still require the owned session to be ACTIVE before quota consumption.
- Evidence: focused ProviderAiChatServiceImplTest passed 15/15; full backend mvn test -DskipITs passed 725 tests, 0 failures, 3 skipped. This checkpoint is local-only and must not be committed or pushed.

### Local checkpoint 2026-09-07 - cross-stack verification after AI routing patch

- Evidence: backend mvn test -DskipITs passed 725 tests with 0 failures and 3 skipped; Android 	estDebugUnitTest completed successfully; AI/OCR python -m unittest discover -s tests passed 53/53.
- Repository state: main and origin/main are aligned at 590113fe; .github/workflows/ci.yml.disabled remains tracked as the reversible disabled workflow; this checklist remains local-only.

### Local checkpoint 2026-09-13 - group creation HTTP validation boundary

- Scope: community group creation request validation only; no domain behavior or API expansion.
- Patch: added controller-level coverage proving missing required fields and an oversized cover URL are rejected with the existing HTTP 422 contract before the community service is invoked.
- Evidence: focused `GroupCreationRequestControllerValidationTest` passed 2/2; the full backend regression passed 895 tests with 0 failures, 0 errors, and 3 skipped. Test-only commit `cbdd3632` was pushed to `medicare/main`.
- Remaining release gates: authenticated doctor/admin runtime flows, PostgreSQL/staging evidence, and Docker engine availability remain open; this checklist remains local-only.

### Local checkpoint 2026-09-13 - booking HTTP validation boundary

- Scope: booking request creation and rejection payload validation only; no scheduling or domain transition behavior changed.
- Patch: added controller-level coverage proving missing required create fields, non-positive health-profile IDs, and blank rejection reasons are rejected with the existing HTTP 422 contract before the booking service is invoked. The fixture uses the valid `ONLINE_CHAT` enum value.
- Evidence: focused `BookingControllerValidationTest` passed 8/8; the full backend regression passed 898 tests with 0 failures, 0 errors, and 3 skipped. Test-only commit `0193f091` was pushed to `medicare/main`.
- Remaining release gates: authenticated doctor/patient booking lifecycle, PostgreSQL/staging evidence, and Docker engine availability remain open; this checklist remains local-only.

### Local checkpoint 2026-09-13 - vaccination HTTP validation boundary

- Scope: vaccination plan creation, scheduled-dose update, and dose administration request validation only; no transition behavior changed.
- Patch: added controller-level coverage proving invalid status, missing scheduled date, and future administration date are rejected with the existing HTTP 422 contract before the vaccination service is invoked.
- Evidence: focused `VaccinationControllerValidationTest` passed 3/3; the full backend regression passed 901 tests with 0 failures, 0 errors, and 3 skipped. Test-only commit `e4aecf58` was pushed to `medicare/main`.
- Remaining release gates: authenticated vaccination lifecycle, PostgreSQL/staging evidence, and Docker engine availability remain open; this checklist remains local-only.

### Local checkpoint 2026-09-13 - doctor verification HTTP validation boundary

- Scope: doctor verification submission and admin rejection payload validation only; no approval, revocation, authorization, or media policy behavior changed.
- Patch: added controller-level coverage proving missing submission fields, non-HTTP document URLs, and blank rejection reasons are rejected with the existing HTTP 422 contract before the verification service is invoked.
- Evidence: focused `DoctorVerificationControllerValidationTest` passed 3/3; the full backend regression passed 904 tests with 0 failures, 0 errors, and 3 skipped. Test-only commit `f91d2143` was pushed to `medicare/main`.
- Remaining release gates: authenticated verification/admin lifecycle, PostgreSQL/staging evidence, and Docker engine availability remain open; this checklist remains local-only.

### Local checkpoint 2026-09-13 - admin user mutation HTTP validation boundary

- Scope: admin user status/role mutation payload validation only; no privilege or state-transition behavior changed.
- Patch: added controller-level coverage proving missing status/reason and blank role-update reason are rejected with the existing HTTP 422 contract before the admin service is invoked. Notification endpoints were reviewed as query/path-only operations and received no artificial payload tests.
- Evidence: focused `AdminControllerValidationTest` passed 2/2; the full backend regression passed 906 tests with 0 failures, 0 errors, and 3 skipped. Test-only commit `80e2f8ff` was pushed to `medicare/main`.
- Remaining release gates: authenticated admin lifecycle, PostgreSQL/staging evidence, and Docker engine availability remain open; this checklist remains local-only.

### Local checkpoint 2026-09-13 - health-profile HTTP validation boundary

- Scope: dependent/profile creation and medical-information update payload validation only; family/profile authorization and domain update behavior were not changed.
- Patch: added controller-level coverage proving missing dependent fields, future date of birth, and invalid emergency phone values are rejected with the existing HTTP 422 contract before the health-profile service is invoked.
- Evidence: focused `HealthProfileControllerValidationTest` passed 3/3; the full backend regression passed 909 tests with 0 failures, 0 errors, and 3 skipped. Test-only commit `03ee375a` was pushed to `medicare/main`.
- Remaining release gates: authenticated cross-family profile lifecycle, PostgreSQL/staging evidence, and Docker engine availability remain open; this checklist remains local-only.

### Local checkpoint 2026-09-13 - WebSocket chat failure contract

- Scope: group/family STOMP send failure handling only; no destination, authorization, persistence, or message schema expansion.
- Finding: family chat swallowed all service exceptions after logging, and both chat controllers silently returned when the authenticated application user could not be resolved. Clients could therefore retain an optimistic send without a server-visible failure signal.
- Patch: unauthenticated/unresolved send attempts now fail with `AccessDeniedException`; expected access/request failures propagate; unexpected failures are logged with only the exception class and surfaced as a generic `MessagingException` without internal details. Added four controller regression cases covering both transports.
- Evidence: focused `ChatStompControllerFailureTest` passed 4/4; full backend regression passed 913 tests with 0 failures, 0 errors, and 3 skipped; Android `testDebugUnitTest` and `lintDebug` passed. Commit `8a38f339` was pushed to `medicare/main`.
- Remaining release gates: realtime device/UAT/reconnect evidence and Docker/PostgreSQL runtime evidence remain open; this checklist remains local-only.

### Local checkpoint 2026-09-13 - restore safety contract

- Scope: recovery contract coverage only; no backup/restore runtime behavior,
  database schema, or deployment workflow was changed.
- Patch: added `infra/backup/test_restore_contract.py` to lock explicit
  destructive confirmation, encrypted-input/checksum validation, payload
  format checks, media archive path/type restrictions, isolated staging, and
  the ordering that validates payloads before stopping application services.
- Evidence: backup/recovery/release contract tests passed 16/16 with zero
  failures or errors; `git diff --check` passed. Code/test commit `a94ea766`
  was pushed to `medicare/main`. Live off-host backup, representative restore,
  Docker, staging, and release-operation evidence remain open.

### Local checkpoint 2026-09-13 - HEAD regression revalidation

- Evidence: from the current `a94ea766` source, the backend full Maven suite
  passed 913 tests with 0 failures, 0 errors, and 3 skipped. Android
  `testDebugUnitTest` and `lintDebug` completed successfully, and the
  backup/recovery/release contract suite passed 16/16. No source or generated
  build output was staged by this revalidation.
- Interpretation: code/test regression is green at the current HEAD; this does
  not close Docker, PostgreSQL staging, off-host recovery, device, realtime,
  accessibility, or UAT gates.

### Local checkpoint 2026-09-13 - accessibility selection semantics

- Scope: Compose accessibility semantics only in
  `CreateDependentBottomSheet` and `AddMedicineScheduleScreen`; callbacks,
  ViewModels, validation, API calls, and state transitions were unchanged.
- Patch: date/relation controls now expose Button semantics; gender, family
  member, medicine, and dose-unit selectors now expose RadioButton semantics
  with selected state.
- Evidence: focused tests passed, full Android `testDebugUnitTest` passed, and
  `lintDebug` passed. Code-only commit `4cc2a2a3` was pushed to
  `medicare/main`. TalkBack, large-font, device and UAT evidence remain open.

### Local checkpoint 2026-09-13 - family list action/localization

- Scope: `FamilyListScreen` accessibility and user-facing resource extraction;
  navigation callback and family state behavior were unchanged.
- Patch: family cards now expose Button semantics, and the chat hint plus empty
  state copy now come from Android resources.
- Evidence: full Android `testDebugUnitTest`, `lintDebug`, and `git diff --check`
  passed. Code/resource commit `eb5e93f1` was pushed to `medicare/main`.
  Remaining screen localization, TalkBack, large-font, device and UAT gates stay
  open.

### Local checkpoint 2026-09-13 - dependent profile form localization

- Scope: `CreateDependentBottomSheet` display strings and validation copy;
  callback values, ViewModel contract, date rules, and submit behavior were
  unchanged.
- Patch: moved all user-facing labels, gender/relation labels, save action, and
  validation messages into Android resources. Gender/relation resource labels
  remain separate from the existing Vietnamese contract values sent to the
  backend.
- Evidence: no user-facing string literals remain in the form Kotlin file;
  full Android `testDebugUnitTest`, `lintDebug`, and `git diff --check` passed.
  Code/resource commit `d4b8f73d` was pushed to `medicare/main`. Remaining
  screen localization, device accessibility, process restoration and UAT gates
  stay open.

### Local checkpoint 2026-09-14 - medication schedule form localization

- Scope: `AddMedicineScheduleScreen` visible copy and local schedule toasts;
  validation rules, default payload values, selected IDs, ViewModel calls, and
  navigation/state transitions were unchanged.
- Patch: moved the header, family/medicine selectors, dose/frequency/date/note
  labels and placeholders, back/save actions, and local success/missing-selection
  toasts into Android resources. Pure validation messages remain in the existing
  validation contract and are intentionally unchanged in this checkpoint.
- Evidence: UI literal scan found no hardcoded `Text`, field label,
  placeholder, content description, or toast literals in the screen; full
  Android `testDebugUnitTest`, `lintDebug`, and `git diff --check` passed.
  Code/resource commit `b268fcbf` was pushed to `medicare/main`. Device,
  accessibility, realtime, recovery and UAT gates remain open.

### Local checkpoint 2026-09-15 - doctor verification screen localization

- Scope: `DoctorVerificationScreen` visible copy for loading/error recovery,
  verification-status banners, certificate fields, actions, and pending state;
  upload selection, MIME launch, status transitions, submit eligibility,
  ViewModel calls, and backend error messages were unchanged.
- Patch: moved user-facing eKYC labels, explanations, fallback text, actions,
  and accessibility back description into Android resources. A server-provided
  rejection reason still takes precedence over the localized fallback.
- Evidence: screen literal scan found no hardcoded UI text/labels/placeholders/
  content descriptions; Android `testDebugUnitTest` and `lintDebug` passed,
  and `git diff --check` passed. Code/resource commit `090f92bb` was pushed to
  `medicare/main`. Device, TalkBack, large-font, runtime eKYC and UAT gates
  remain open.

### Local checkpoint 2026-09-15 - group post composer hardening

- Scope: `CreateGroupPostScreen` draft persistence, route-input validation, and
  visible copy; backend post payload limits (title 500, content 4000, tags 500),
  repository call, moderation flow, and success navigation were unchanged.
- Patch: form title/content/tags now use `rememberSaveable` so configuration or
  process recreation does not discard an unfinished post. Non-positive group IDs
  fail closed before repository access. User-facing composer labels, hints,
  actions, and fallback errors now use Android resources; the existing backend
  error message still takes precedence when available.
- Evidence: literal UI/error fallback scan was clean; full Android
  `testDebugUnitTest`, `lintDebug`, and `git diff --check` passed. Code/resource
  commit `c66f68ae` was pushed to `medicare/main`. Device process-restoration,
  accessibility, HTTP/runtime, and UAT evidence remain open.

### Local checkpoint 2026-09-15 - doctor profile booking localization

- Scope: `DoctorProfileScreen` visible profile/booking copy, image and verified
  doctor descriptions, and local snackbar/dialog fallbacks; profile selection,
  booking request payload, duplicate-consultation routing, and navigation were
  unchanged.
- Patch: moved profile labels, booking actions, retry/notice/dialog copy, and
  accessibility descriptions into Android resources. Pre-resolved local
  snackbar fallbacks remain bounded while server-provided error and duplicate
  consultation messages retain their existing precedence.
- Evidence: no hardcoded UI literal or inline `userMessage` fallback remains in
  the screen; full Android `testDebugUnitTest`, `lintDebug`, and
  `git diff --check` passed. Code/resource commit `be7bceff` was pushed to
  `medicare/main`. Device booking, accessibility, HTTP/runtime and UAT gates
  remain open.

### Local checkpoint 2026-09-15 - booking active-profile fail-closed guard

- Scope: the patient booking submit path from `DoctorProfileScreen` only.
- Finding: the button was gated by `activeProfileId`, but submit could fall
  back to the legacy `getProfileId()` if the active family/profile disappeared
  between opening the sheet and submission. That could send a booking for a
  stale or wrong profile.
- Patch: booking now resolves only the current active profile and stops before
  the repository when that ID is null or non-positive. Doctor ID, request type,
  note/schedule payload, duplicate-consultation routing, and API contract are
  unchanged.
- Evidence: Android `testDebugUnitTest`, `lintDebug`, and `git diff --check`
  passed. Code commit `f392b3a0` was pushed to `medicare/main`. Runtime family
  switching, authenticated HTTP booking, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - consultation thread response validation

- Scope: consultation thread provisioning boundary in
  `ConsultationRoomViewModel` and its regression test.
- Finding: a successful backend response with a non-positive thread ID could
  be used to load messages and open a WebSocket session for an invalid room.
- Patch: invalid thread IDs now stop loading and expose a bounded domain error
  before message loading or socket connection; the existing booking ID guard
  remains unchanged.
- Evidence: focused consultation test, full Android `testDebugUnitTest`,
  `lintDebug`, and `git diff --check` passed. Runtime WebSocket, authenticated
  HTTP, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - patient booking history stale-response guard

- Scope: `PatientBookingCenterViewModel.loadBookings()` and its focused
  regression test only.
- Finding: overlapping initial-load/retry requests could let an older booking
  history response overwrite the result of a newer request.
- Patch: each load now receives a monotonic request token; stale success and
  error completions are ignored while the latest request owns UI state.
- Evidence: focused patient booking test, full Android `testDebugUnitTest`,
  `lintDebug`, and `git diff --check` passed. The source/test patch is ready
  for the next coherent commit. Runtime retry, offline recovery, family
  switching, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - consultation booking ID fail-closed guard

- Scope: `ConsultationRoomViewModel.loadRoom()` and its focused regression
  test only.
- Finding: an invalid route booking ID (`<= 0`) was passed to consultation
  thread provisioning, leaving invalid navigation dependent on backend
  behavior and potentially stuck in the loading state.
- Patch: invalid booking IDs now clear the active consultation session,
  disconnect the socket, stop loading, and expose the existing invalid-request
  domain message before any repository call.
- Evidence: focused consultation test, full Android `testDebugUnitTest`,
  `lintDebug`, and `git diff --check` passed. Runtime WebSocket reconnect,
  authenticated HTTP, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - backend regression baseline rerun

- Scope: backend verification only; no source changes.
- Evidence: `./mvnw test -DskipITs` completed with 913 tests, 0 failures,
  0 errors, and 3 skipped. H2 integration coverage included authorization,
  family/profile isolation, booking, community, medication, and concurrency
  scenarios.
- Residual warnings: Mockito dynamic-agent/JDK notice, explicit legacy
  PostgreSQL dialect warning in dev tests, and dev-only SpringDoc exposure.
  These remain release-hardening follow-ups, not test failures.

### Local checkpoint 2026-09-15 - booking rejection service boundary

- Scope: `BookingServiceImpl.rejectBooking()` and its focused service test.
- Finding: DTO validation protected HTTP calls, but direct service invocation
  could persist a blank or overlong rejection reason.
- Patch: the service now rejects blank/whitespace reasons and reasons over
  2000 characters before authorization/lookup, and persists the trimmed value;
  the existing DTO/API contract is unchanged.
- Evidence: focused booking suite passed 31/31; full backend rerun passed 914
  tests with 0 failures, 0 errors, and 3 skipped. Runtime HTTP and PostgreSQL
  staging evidence remain tracked separately.

### Local checkpoint 2026-09-15 - booking cancellation service boundary

- Scope: `BookingServiceImpl.cancelBooking()` and its focused service tests.
- Finding: DTO validation protected HTTP calls, but direct service invocation
  could persist an overlong cancellation reason.
- Patch: the service now trims the optional reason and rejects values over 2000
  characters before authentication or repository access; cancellation remains
  idempotent and blank optional reasons remain valid.
- Evidence: focused booking suite passed 33/33; full backend rerun passed 916
  tests with 0 failures, 0 errors, and 3 skipped. Commit `9df7ae62` was pushed
  to `medicare/main`; runtime HTTP and PostgreSQL staging evidence remain open.

### Local checkpoint 2026-09-15 - booking schedule confirmation boundary

- Scope: `BookingServiceImpl.confirmSchedule()` and its focused service test.
- Finding: `confirmedLocation` and `confirmedNote` were bounded only by HTTP
  DTO validation; direct service calls could reach persistence with values
  outside the API contract and the location column limit.
- Patch: the service now trims both optional fields and rejects values over 300
  and 2000 characters respectively before authentication or repository access;
  offline bookings still require a nonblank location.
- Evidence: focused booking suite passed 34/34; full backend rerun passed 917
  tests with 0 failures, 0 errors, and 3 skipped. Commit `67141c3c` was pushed
  to `medicare/main`; runtime HTTP and PostgreSQL staging evidence remain open.

### Local checkpoint 2026-09-15 - booking creation service boundary

- Scope: `BookingServiceImpl.createBookingRequest()` and its focused service
  regression test.
- Finding: direct service calls could bypass DTO constraints for positive IDs,
  required request type/note, and note length before reaching security and
  persistence.
- Patch: the service now validates the complete minimum contract before auth or
  repository access, trims the required patient note and optional preferred
  schedule, and enforces the 2000/300 character limits.
- Evidence: focused booking suite passed 35/35; full backend rerun passed 918
  tests with 0 failures, 0 errors, and 3 skipped. Commit `c96a37f8` was pushed
  to `medicare/main`; runtime HTTP and PostgreSQL staging evidence remain open.

### Local checkpoint 2026-09-15 - community report service boundary

- Scope: `CommunityKnowledgeServiceImpl.reportPost/reportComment()` and the
  focused moderation service test.
- Finding: report DTO validation and the `report_tickets.reason` column both
  cap reasons at 500 characters, but direct service calls only normalized text
  and could fail later during persistence.
- Patch: both report paths now enforce the 500-character limit before auth or
  repository access and persist the same normalized reason value.
- Evidence: focused community suite passed 70/70; full backend rerun passed
  919 tests with 0 failures, 0 errors, and 3 skipped. Commit `169ad48c` was
  pushed to `medicare/main`; runtime HTTP/PostgreSQL staging and moderation
  concurrency evidence remain open.

### Local checkpoint 2026-09-15 - group post rejection normalization

- Scope: `CommunityKnowledgeServiceImpl.rejectGroupPost()` and its existing
  service regression test.
- Finding: group-post rejection checked blank input but persisted and notified
  with the untrimmed value, unlike group-request moderation.
- Patch: the rejection reason is normalized once before auth/repository access
  and the same value is used for persistence and the author notification.
- Evidence: focused community suite passed 70/70; full backend rerun passed
  919 tests with 0 failures, 0 errors, and 3 skipped. Commit `bdd08248` was
  pushed to `medicare/main`; runtime HTTP/PostgreSQL staging and moderation
  concurrency evidence remain open.

### Local checkpoint 2026-09-15 - appointment service boundary

- Scope: `AppointmentServiceImpl` create/update/assign/result-note paths and
  focused appointment service regression coverage.
- Finding: direct service calls could bypass positive profile IDs and DTO text
  limits, or submit blank/oversized result notes before persistence.
- Patch: appointment inputs now fail closed before security/repository access,
  text values are bounded and normalized, and linked booking fields receive the
  same normalized appointment values.
- Evidence: focused appointment suite passed 34/34; full backend rerun passed
  920 tests with 0 failures, 0 errors, and 3 skipped. Commit `412eaeba` was
  pushed to `medicare/main`; runtime HTTP/PostgreSQL staging and device/UAT
  evidence remain open.

### Local checkpoint 2026-09-15 - medication mutation boundary

- Scope: `MedicationServiceImpl` create/update/complete/delete/check-in paths
  and focused medication service regression coverage.
- Finding: direct service calls could pass non-positive medication/profile/log
  IDs or notes/dosage values beyond the DTO contract before repository access.
- Patch: mutation IDs now fail closed and medication/dosage/check-in note limits
  are enforced at the service boundary without changing schedule, stock
  deduction, reversal, or terminal-state rules.
- Evidence: focused medication suite passed 55/55; full backend rerun passed
  921 tests with 0 failures, 0 errors, and 3 skipped. Commit `74322e87` was
  pushed to `medicare/main`; runtime HTTP/PostgreSQL staging, stock concurrency,
  and device/UAT evidence remain open.

### Local checkpoint 2026-09-15 - vaccination dose service boundary

- Scope: `VaccinationServiceImpl` create/update/administer dose paths and
  focused vaccination service regression coverage.
- Finding: direct calls could pass invalid profile/dose IDs, null required
  dates, non-positive dose numbers, or text beyond DTO/entity limits.
- Patch: vaccination inputs now fail closed, required vaccine/date fields are
  validated, text is normalized and bounded, and existing pending/completed
  transition plus auto-reschedule behavior is preserved.
- Evidence: focused vaccination suite passed 21/21; full backend rerun passed
  922 tests with 0 failures, 0 errors, and 3 skipped. Commit `a4079ebc` was
  pushed to `medicare/main`; runtime HTTP/PostgreSQL staging, device and UAT
  evidence remain open.

### Local checkpoint 2026-09-15 - health profile/family identifier boundary

- Scope: `HealthProfileServiceImpl` profile/family read and mutation entrypoints
  plus focused ownership regression coverage.
- Finding: invalid profile/family IDs could reach authorization or user lookup;
  this was especially relevant to multi-family profile access boundaries.
- Patch: positive-ID guards now run before authorization/repository access for
  profile operations and optional family IDs are validated before user lookup;
  privacy grants, profile deduplication and ownership rules are unchanged.
- Evidence: focused health-profile suite passed 34/34; full backend rerun passed
  923 tests with 0 failures, 0 errors, and 3 skipped. Commit `522f3bf0` was
  pushed to `medicare/main`; broader authenticated HTTP, PostgreSQL staging,
  device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - health profile text service boundary

- Scope: health-profile and dependent-profile create/update/medical-info text
  fields, with focused profile service regression coverage.
- Finding: DTO limits for names, relationships, URLs, medical notes and
  emergency contacts were not enforced when services were invoked directly.
- Patch: service-level length guards now run before authorization/persistence;
  existing normalization, multi-family privacy grants and profile deduplication
  behavior remain unchanged.
- Evidence: focused health-profile suite passed 35/35; full backend rerun passed
  924 tests with 0 failures, 0 errors, and 3 skipped. Commit `d43894c4` was
  pushed to `medicare/main`; authenticated HTTP, PostgreSQL staging, device and
  UAT evidence remain open.

### Local checkpoint 2026-09-15 - growth record service boundary

- Scope: Growth record write/read entrypoints, measurement validation and
  focused service regression coverage.
- Finding: controller validation did not protect direct service callers from
  non-positive profile IDs, out-of-range measurements, excessive decimal
  precision or oversized notes.
- Patch: Growth now rejects invalid profile IDs and measurement/text payloads
  before authorization or persistence; same-day upsert, partial measurement
  updates, BMI calculation and anomaly notification behavior remain unchanged.
- Evidence: focused GrowthRecordServiceImplTest passed 26/26; full backend
  rerun passed 926 tests with 0 failures, 0 errors, and 3 skipped. Runtime
  PostgreSQL staging, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - group post/comment service boundary

- Scope: group post create/update and group post comment service entrypoints.
- Finding: HTTP `@Size` rules did not protect direct service callers from
  oversized title, content, tags, image URL or comment payloads.
- Patch: service-level bounded text validation now runs before authentication
  and persistence; group membership, moderation, reply, report and slow-mode
  rules remain unchanged.
- Evidence: focused CommunityKnowledgeServiceImplTest passed 72/72; full
  backend rerun passed 928 tests with 0 failures, 0 errors, and 3 skipped.
  Runtime PostgreSQL staging, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - article/comment service boundary

- Scope: article create and article-comment create service entrypoints.
- Finding: article DTO/entity limits for title, content, tags, image URL and
  comments were bypassable by direct service callers.
- Patch: bounded article/comment text validation now runs before authentication
  and persistence; article publication, author and interaction behavior remain
  unchanged.
- Evidence: focused CommunityKnowledgeServiceImplTest passed 74/74; full
  backend rerun passed 930 tests with 0 failures, 0 errors, and 3 skipped.
  Runtime PostgreSQL staging, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - group creation request boundary

- Scope: doctor group-creation request service entrypoint.
- Finding: bounded DTO/entity fields could be oversized when the service was
  invoked outside the HTTP validation layer.
- Patch: name, short description, category, group type, cover URL and
  moderation intent now use the existing contract limits before authentication
  and persistence; detailed purpose and community rules remain TEXT fields.
- Evidence: focused CommunityKnowledgeServiceImplTest passed 75/75; full
  backend rerun passed 931 tests with 0 failures, 0 errors, and 3 skipped.
  Runtime PostgreSQL staging, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - auth register/update service boundary

- Scope: local registration and current-user profile update payloads.
- Finding: controller validation for email, password, name, phone, avatar URL
  and birth date was bypassable through direct service calls.
- Patch: auth services now fail closed on invalid/oversized payloads before
  credential encoding, repository writes or profile synchronization; refresh
  token rotation, logout and reset-password flows remain unchanged.
- Evidence: focused AuthServiceImplTest passed 36/36; full backend rerun passed
  933 tests with 0 failures, 0 errors, and 3 skipped. Runtime PostgreSQL,
  account-recovery E2E, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - AI chat message service boundary

- Scope: AI chat request message validation before quota, idempotency and
  provider processing.
- Finding: the controller enforced the 4,000-character message limit, but a
  direct service caller could bypass it and reach the AI gateway/persistence.
- Patch: oversized messages now fail before user lookup, quota consumption,
  idempotency claims or external AI calls; consent and existing idempotency
  behavior remain unchanged.
- Evidence: focused ProviderAiChatServiceImplTest passed 17/17; full backend
  rerun passed 934 tests with 0 failures, 0 errors, and 3 skipped. Runtime AI
  provider, Redis/PostgreSQL staging, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - doctor verification service boundary

- Scope: doctor verification submission and admin rejection payloads.
- Finding: certification, specialty, hospital, document URL and rejection
  reason limits were only enforced by the controller; direct service calls
  could also reach locks and media binding with invalid text.
- Patch: required fields are normalized and bounded before lookup/locking;
  existing document canonicalization and approve/reject transitions remain
  unchanged.
- Evidence: focused DoctorVerificationServiceTest passed 16/16; full backend
  rerun passed 936 tests with 0 failures, 0 errors, and 3 skipped. Runtime
  PostgreSQL/media staging, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - family name/invite service boundary

- Scope: family create and member-invite mutation entrypoints.
- Finding: DTO constraints for family names and invite emails were bypassable
  by direct service callers; invalid invite email could reach authentication
  and family-lock paths.
- Patch: names and emails are normalized and bounded before authentication,
  persistence or locking; multi-family membership, role normalization and
  duplicate invitation checks remain unchanged.
- Evidence: focused FamilyServiceRoleContractTest passed 46/46; full backend
  rerun passed 938 tests with 0 failures, 0 errors, and 3 skipped. Runtime
  PostgreSQL staging, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - family join-code service boundary

- Scope: family join-by-code mutation entrypoint.
- Finding: a direct service caller could submit any non-blank string; malformed
  values reached authentication and the locked family-code lookup.
- Patch: generated join-code alphabet and six-character length are now enforced
  after whitespace normalization, before authentication or repository access;
  multi-family joining, role downgrading and expiry checks remain unchanged.
- Evidence: focused FamilyServiceRoleContractTest passed 47/47; full backend
  rerun passed 939 tests with 0 failures, 0 errors, and 3 skipped. Runtime
  PostgreSQL staging, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - doctor public profile identifier boundary

- Scope: public doctor-profile read service entrypoint.
- Finding: a direct caller could pass a null or non-positive doctor ID into
  the user repository instead of receiving the API's invalid-identifier error.
- Patch: doctor IDs are now validated before user or verification repository
  access; approved-doctor filtering and certification masking are unchanged.
- Evidence: focused DoctorProfileServiceTest passed 1/1; full backend rerun
  passed 940 tests with 0 failures, 0 errors, and 3 skipped. Runtime
  PostgreSQL staging, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - chat service identifier boundary

- Scope: family/group chat send, history read and group-message report service
  entrypoints.
- Finding: direct callers could pass null or non-positive family, group, user
  or message IDs before membership, authorization or repository checks.
- Patch: all chat IDs now fail closed before lookup; authenticated sender
  handling, family/group membership, frozen-group policy, duplicate reports,
  content limits and notifications remain unchanged.
- Evidence: focused ChatServiceImplTest passed 11/11; full backend rerun passed
  944 tests with 0 failures, 0 errors, and 3 skipped. Runtime PostgreSQL,
  WebSocket/reconnect, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - medicine cabinet service boundary

- Scope: cabinet create/read and medicine add/update/remove service entrypoints.
- Finding: direct callers could pass invalid cabinet/family/medicine IDs;
  medicine name/unit and notes limits were not consistently enforced outside
  HTTP validation, and invalid add/update payloads could reach cabinet locks.
- Patch: IDs now fail closed before security/repository access; cabinet names,
  medicine names, units and notes are normalized and bounded, while quantity,
  expiry, merge-unit, idempotency and family-authorization rules remain intact.
- Evidence: focused MedicineCabinetServiceImplTest passed 26/26; full backend
  rerun passed 947 tests with 0 failures, 0 errors, and 3 skipped. Runtime
  PostgreSQL, stock concurrency, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - notification read service boundary

- Scope: notification list, mark-read, mark-all-read and unread-count service
  entrypoints.
- Finding: direct callers could pass invalid notification or user IDs through
  to repository queries and update operations.
- Patch: all notification read/ack IDs now fail closed before repository access;
  ownership checks, unread semantics and internal notification creation remain
  unchanged.
- Evidence: focused NotificationServiceImplTest passed 7/7; full backend rerun
  passed 948 tests with 0 failures, 0 errors, and 3 skipped. Runtime
  PostgreSQL, generated-delivery, device and UAT evidence remain open.

### Local checkpoint 2026-09-15 - Compose modifier signature cleanup

- Scope: `FamilyFlowScreen` and `MainScreen` public composable signatures.
- Patch: required ViewModel parameters now precede optional callbacks and the
  `modifier` parameter follows Compose convention; all current call sites use
  named arguments, so navigation behavior is unchanged.
- Evidence: Android `testDebugUnitTest --rerun-tasks` passed 326/326 with zero
  failures, errors or skips; `lintDebug --rerun-tasks` passed and both
  `ModifierParameter` findings are gone. Remaining dependency/API/asset
  warnings and device/UAT gates stay open.

### Local checkpoint 2026-09-15 - Android UI ellipsis typography cleanup

- Scope: user-facing loading, placeholder, booking, family, OCR, eKYC and
  community strings in `apps/android-legacy/app/src/main/res/values/strings.xml`.
- Patch: replaced 26 ASCII three-dot sequences with the Unicode ellipsis
  character; no resource keys, translations, API contracts or behavior were
  changed.
- Evidence: Android `testDebugUnitTest --rerun-tasks` passed 326/326 with zero
  failures, errors or skips; `lintDebug --rerun-tasks` passed. `TypographyEllipsis`
  findings dropped from 26 to 0; 95 existing dependency/API/asset/style
  warnings remain and device/UAT/realtime gates stay open.

### Local checkpoint 2026-09-15 - low-risk Android KTX call-site cleanup

- Scope: color and telephone/URI construction in admin, medical OCR, profile
  and medical-contact presentation code.
- Patch: replaced six equivalent platform parsing calls with AndroidX KTX
  extensions; no persistence, navigation, API contract or user-visible flow
  changed.
- Evidence: Android `testDebugUnitTest --rerun-tasks` passed 326/326 with zero
  failures, errors or skips; `lintDebug --rerun-tasks` passed. `UseKtx` findings
  dropped from 26 to 20; 89 total lint warnings remain and device/UAT/realtime
  gates stay open.

### Local checkpoint 2026-09-15 - encrypted session preference KTX cleanup

- Scope: token, profile, family, onboarding and session-clear writes in
  `SecureSessionManager`.
- Patch: migrated preference writes to AndroidX `SharedPreferences.edit {}`;
  the extension keeps asynchronous `apply` behavior and preserves generation,
  flow-update and onboarding-retention logic.
- Evidence: Android `testDebugUnitTest --rerun-tasks` passed 326/326 with zero
  failures, errors or skips; `lintDebug --rerun-tasks` passed. `UseKtx` findings
  dropped from 20 to 0; 69 existing dependency/API/asset/style warnings remain
  and device/UAT/realtime gates stay open.

### Local checkpoint 2026-09-15 - full backend regression baseline

- Evidence: cached Maven `test -DskipITs` completed successfully with 948 tests,
  0 failures, 0 errors and 3 skipped. This confirms the current backend source
  and H2 integration baseline after the completed core validation batches.
- Runtime boundary: Docker Compose is installed but the Docker Desktop Linux
  daemon is unavailable (`dockerDesktopLinuxEngine` pipe missing), so live
  PostgreSQL/Flyway, Redis multi-node/restart, HTTP race, device and UAT gates
  remain open and are not treated as release evidence.

### Local checkpoint 2026-09-15 - Android dependency catalog normalization

- Scope: Android build dependency declarations only.
- Patch: moved the existing desugaring, Paging, Security Crypto, CameraX, ML
  Kit, Coil, STOMP, RxJava and Google Sign-In versions into
  `gradle/libs.versions.toml`; versions and dependency coordinates were kept
  unchanged.
- Evidence: Android `testDebugUnitTest --rerun-tasks` passed 326/326 with zero
  failures, errors or skips; `lintDebug --rerun-tasks` passed. `UseTomlInstead`
  findings dropped from 13 to 0 and total lint warnings from 69 to 56.
  Dependency upgrade, device/UAT and runtime gates remain open.

### Local checkpoint 2026-09-15 - Android dead-resource cleanup

- Scope: unused launcher foreground XML and three unreferenced onboarding PNG
  placeholders.
- Patch: removed four resources after repository-wide reference verification;
  active launcher and onboarding flows continue to use `medicare_logo_full`.
- Evidence: Android `testDebugUnitTest --rerun-tasks` passed 326/326 with zero
  failures, errors or skips; `lintDebug --rerun-tasks` passed. `UnusedResources`
  findings dropped from 4 to 0 and total lint warnings from 56 to 48.
  Device/UAT and runtime gates remain open.

### Local checkpoint 2026-09-15 - densityless logo resource placement

- Scope: `medicare_logo_full` and `medicare_logo_house` Android bitmap assets.
- Patch: moved both unchanged bitmap files from `drawable` to `drawable-nodpi`;
  resource names and all launcher/UI references remain unchanged, preventing
  density-dependent scaling of the same content asset.
- Evidence: Android `testDebugUnitTest --rerun-tasks` passed 326/326 with zero
  failures, errors or skips; `lintDebug --rerun-tasks` passed. Both
  `IconLocation` findings are gone; 46 warnings remain, including launcher
  shape/density findings that require an asset decision.

### Local checkpoint 2026-09-15 - Android plural resource normalization

- Scope: medicine count/alert and OCR save-result messages.
- Patch: moved four formatted count strings from `strings.xml` to `plurals.xml`
  with Vietnamese `other` forms, and updated Compose/callback callsites to use
  quantity-aware resource APIs. Visible Vietnamese text is unchanged.
- Evidence: Android `testDebugUnitTest --rerun-tasks` passed 326/326 with zero
  failures, errors or skips; `lintDebug --rerun-tasks` passed.
  `PluralsCandidate` and `LocalContextResourcesRead` findings are both 0;
  total lint warnings are down from 46 to 42.

### Local checkpoint 2026-09-16 - moderation report state transition

- Scope: admin dismissal of community report tickets.
- Finding: the dismiss endpoint accepted already `RESOLVED` or `DISMISSED`
  tickets, allowing an invalid backward lifecycle transition.
- Patch: only `PENDING` tickets can be dismissed; processed tickets now return
  a bounded bad request and remain unchanged. Added controller regression
  coverage.
- Evidence: focused moderation test passed 9/9; full backend regression passed
  949 tests with 0 failures, 0 errors and 3 skipped. PostgreSQL/Redis runtime,
  device/UAT and release gates remain open.

### Local checkpoint 2026-09-16 - operations contract recheck

- Scope: backup metrics, restore safety, systemd schedule, Compose security and
  immutable rollback contracts.
- Evidence: direct Python contract execution passed 16/16 tests across the five
  operations suites. The generic unittest discovery command was not used as
  evidence because these directories are intentionally not Python packages.
  Git Bash `-n` syntax validation also passed for all operations shell scripts;
  deployment/runtime and representative restore gates remain open.

### Local checkpoint 2026-09-16 - auth/session regression recheck

- Scope: JWT filter, authenticated route protection, password login/refresh/
  logout behavior and Redis-backed refresh-session rotation.
- Evidence: focused Maven batch passed 56/56 tests with 0 failures, errors or
  skips. No lifecycle drift was found after the moderation and operations
  checkpoints; live Redis outage/recovery and broader authenticated HTTP/UAT
  evidence remain separate release gates.

### Local checkpoint 2026-09-16 - repository hygiene recheck

- Scope: tracked-file inventory for internal documents, credentials and
  generated artifacts.
- Evidence: no internal audit/checklist/agent document, `.env`, secret key
  material, build output, target directory or local resource archive is in the
  Git index. Local-only files are ignored; no source change was necessary.

### Local checkpoint 2026-09-16 - Compose secret fail-closed validation

- Scope: release and monitoring Compose interpolation plus monitoring secret
  preflight.
- Evidence: missing local `AI_SERVICE_TOKEN` and secret-file paths correctly
  fail closed. With non-secret fixtures created only outside the repository,
  merged release Compose validation, merged monitoring Compose validation and
  `validate-monitoring-secrets.sh` all passed. No container was started and no
  real secret was written or printed; deployment credentials remain an
  environment-owned release gate.

### Local checkpoint 2026-09-16 - Docker runtime gate recheck

- Scope: opening the local PostgreSQL/Redis runtime gate without touching
  project data.
- Evidence: Docker Desktop was started, but the daemon stopped during backend
  initialization. The current host log identifies the blocker as the
  `sailor-ingest.sock` to `.stale` rename failing on a reparse/socket path.
  No socket, volume, image or Docker factory state was deleted or reset;
  live database, Redis and device gates remain deployment-host dependent.

### Local checkpoint 2026-09-16 - full regression recheck

- Scope: backend and Android unit regression after the community moderation
  lifecycle patch.
- Evidence: backend Surefire reports contain 944 tests with 0 failures, 0
  errors and 3 skipped; Android `testDebugUnitTest` contains 326 tests with 0
  failures, 0 errors and 0 skipped. No source or tracked product file changed
  during this verification; Docker/PostgreSQL/Redis and device gates remain
  open where live evidence is required.

### Local checkpoint 2026-09-16 - report lifecycle patch

- Scope: admin deletion of reported group-chat messages.
- Evidence: only pending reports are transitioned to `RESOLVED`; already
  `DISMISSED` or `RESOLVED` reports retain their status, resolver and timestamp
  while the message foreign-key reference is detached before deletion. Focused
  moderation tests pass and the full backend regression reports 946 tests with
  0 failures, 0 errors and 3 skipped. Source patch is ready for one grouped
  commit; this checklist remains local-only.

### Local checkpoint 2026-09-16 - family revoke mutation state

### Local checkpoint 2026-09-16 - linked appointment reschedule invariant

- Scope: appointment updates that are linked to a booking.
- Evidence: changing a linked appointment time now reuses the booking conflict
  guard for active booking states before persistence, then synchronizes the
  linked booking schedule. The focused appointment suite passes 35/35 and the
  full backend regression passes 952 tests with 0 failures, 0 errors and 3
  skipped. This checklist remains local-only.

### Local checkpoint 2026-09-17 - unauthenticated 401 session guard

- Scope: Android OkHttp token authenticator boundary.
- Evidence: a 401 response for a request without a bearer token now returns
  without refreshing or expiring the stored session. This prevents public or
  intentionally unauthenticated endpoints from logging out an otherwise valid
  user session. Focused auth/session tests passed; full Android
  testDebugUnitTest passed 330 tests with 0 failures and 0 errors;
  lintDebug passed. This checklist remains local-only.

- Scope: Android active-family reconciliation while a family mutation is
  pending.
- Evidence: revoking/removing the active family now clears `isBusy` together
  with the active-family context, preventing a stale mutation from leaving the
  family screen permanently disabled. The new revoke-during-mutation
  regression and the full Android `testDebugUnitTest` suite pass; device and
  process-restoration evidence remain under `AUDIT-MOBILE-005`.

### Local checkpoint 2026-09-16 - community request localization

- Scope: Android create-group request screen UI strings and accessibility
  content descriptions.
- Evidence: hardcoded user-facing labels, group-type descriptions, request
  status labels and action text now resolve through Android string resources.
  The payload/status codes and ViewModel error fallbacks were not changed.
  Compile, `testDebugUnitTest` (327 tests, 0 failures, 0 errors, 0 skipped)
  and `lintDebug` pass. This checklist remains local-only.

### Local checkpoint 2026-09-16 - group post pane localization

- Scope: Android approved-posts, my-posts and moderation-queue panes.
- Evidence: empty/error states, create/edit/delete/report/moderation actions,
  status badges, rejection reason, interaction labels and post statistics now
  resolve through Android string resources. Callbacks, moderation state,
  validation and payload contracts were unchanged. Compile,
  `testDebugUnitTest` (327 tests, 0 failures, 0 errors, 0 skipped) and
  `lintDebug` pass. This checklist remains local-only.

### Local checkpoint 2026-09-16 - chat screen localization

- Scope: Android chat room options, moderation dialogs, header states,
  medical disclaimer, loading/error/empty recovery states and composer labels.
- Evidence: visible UI strings and formatted member/count/wait text now resolve
  through Android resources. Session markers, ViewModel error handling,
  moderation callbacks and message payload behavior were unchanged. Compile,
  `testDebugUnitTest` (327 tests, 0 failures, 0 errors, 0 skipped) and
  `lintDebug` pass. This checklist remains local-only.

### Local checkpoint 2026-09-16 - backend regression and production exposure review

- Scope: current backend source after Android localization patches and
  production exposure configuration.
- Evidence: `.mvnw.cmd test -DskipITs` passed 953 tests with 0 failures,
  0 errors and 3 skipped. `application-prod.yml` keeps SpringDoc API docs
  and Swagger UI disabled by default, exposes only health/prometheus through
  actuator, hides health details, and uses readiness/liveness probes. Docker
  runtime, live Redis/PostgreSQL outage evidence and release UAT remain open.
  This checklist remains local-only.

### Local checkpoint 2026-09-16 - chat moderation mutation single-flight

- Scope: Android chat leave-group, kick-member and report-message mutations.
- Evidence: invalid group IDs now fail closed; each mutation uses a target-scoped
  single-flight claim, duplicate submissions receive a bounded busy result, and
  claims are released in `finally` after success or failure. Focused
  `ChatViewModelTest` and full `testDebugUnitTest` passed
  (328 tests, 0 failures, 0 errors, 0 skipped); `lintDebug` passed.
  Realtime/device UAT remains open. This checklist remains local-only.

### Local checkpoint 2026-09-16 - backend response boundary audit

- Scope: medication rollback errors that previously exposed a cabinet-medicine
  database ID and inventory-unit values through `BadRequestException`.
- Evidence: both inconsistency paths now return bounded Vietnamese business
  messages without internal identifiers or storage values. Focused backend
  exception and medication suites pass 71 tests with 0 failures, 0 errors and
  0 skipped. Full backend regression remains required before the next grouped
  push; this checklist remains local-only.

### Local checkpoint 2026-09-16 - dashboard localization and locale safety

- Scope: reachable Android home dashboard copy and notification accessibility
  label.
- Evidence: static user-facing dashboard labels now resolve through Android
  string resources, formatted greeting uses a resource placeholder, and
  uppercase stat labels use `Locale.ROOT` instead of the device default locale.
  Dashboard state, navigation callbacks, API payloads and family switching were
  unchanged. Android `testDebugUnitTest` and `lintDebug` passed; device,
  TalkBack and large-font evidence remain open. This checklist remains
  local-only.

### Local checkpoint 2026-09-16 - onboarding localization

- Scope: Android onboarding slide titles/descriptions and primary navigation
  actions.
- Evidence: onboarding copy now uses `@StringRes` contracts and Android
  resources; pager state, slide ordering, completion callback and images were
  unchanged. `testDebugUnitTest` passed 328 tests with 0 failures, 0 errors
  and 0 skipped; `lintDebug` passed. Device, locale-switch and accessibility
  evidence remain open. This checklist remains local-only.

### Local checkpoint 2026-09-17 - profile localization and locale safety

- Scope: Android account/profile screen labels, avatar descriptions, profile
  field options, settings rows and logout action.
- Evidence: user-facing copy now resolves through Android string resources;
  profile event handling, validation, upload flow, role-gated navigation and
  logout callback were unchanged. `SectionLabel` now uses `Locale.ROOT`.
  `testDebugUnitTest` passed 328 tests with 0 failures, 0 errors and 0
  skipped; `lintDebug` passed. Two existing deprecation warnings remain for
  `EventNote` and `menuAnchor`; device and accessibility evidence remain open.
  This checklist remains local-only.

### Local checkpoint 2026-09-17 - bounded bad-request response fallback

- Scope: backend `BadRequestException` response boundary.
- Evidence: null or blank exposed exception messages now resolve to the bounded
  client-safe fallback `Yêu cầu không hợp lệ.`; existing non-blank exposed
  business messages and hidden messages retain their previous behavior.
  Focused `GlobalExceptionHandlerTest` passed 17 tests; full backend
  `mvnw test -DskipITs` passed 954 tests with 0 failures, 0 errors and 3
  skipped. This checklist remains local-only and must not be committed.

### Local checkpoint 2026-09-17 - Compose deprecation cleanup

- Scope: Android profile screen Compose API maintenance.
- Evidence: booking-history now uses the auto-mirrored `EventNote` icon and
  the profile selector uses the typed `menuAnchor` overload with an explicit
  non-editable anchor and enabled state. Navigation, selected values, and
  profile event handling were unchanged. Android `testDebugUnitTest` passed
  328 tests with 0 failures, 0 errors and 0 skipped; `lintDebug` passed.
  This checklist remains local-only.

### Local checkpoint 2026-09-17 - validation field-message fallback

- Scope: backend validation response boundary.
- Evidence: null or blank Bean Validation field messages now map to the
  bounded client-safe fallback `Dữ liệu trường không hợp lệ.` while existing
  messages remain unchanged. Focused `GlobalExceptionHandlerTest` passed
  18 tests; full backend `mvnw test -DskipITs` passed 955 tests with 0
  failures, 0 errors and 3 skipped. This checklist remains local-only.

### Local checkpoint 2026-09-17 - locale-stable backend normalization

- Scope: admin role parsing, community role/group/search normalization and
  AI quota operation normalization.
- Evidence: all affected case conversion now uses `Locale.ROOT`, preventing
  Turkish/default-JVM locale from turning valid enum or search inputs into
  invalid values. The admin role regression under `tr-TR` passed. Focused
  admin/community/moderation/AI suite passed 106 tests; full backend
  `mvnw test -DskipITs` passed 956 tests with 0 failures, 0 errors and 3
  skipped. This checklist remains local-only.

### Local checkpoint 2026-09-17 - credential persistence durability

- Scope: Android secure session storage.
- Evidence: access and refresh token rotation, plus session clearing, now use
  synchronous encrypted-preference commits so process death cannot leave
  memory and disk session state out of sync immediately after login, refresh,
  or expiry. Full Android `testDebugUnitTest` passed 330 tests with 0
  failures and 0 errors; `lintDebug` passed. This checklist remains
  local-only.

### Local checkpoint 2026-09-17 - JWT token type separation

- Scope: backend REST, WebSocket, refresh, and logout token validation.
- Evidence: newly issued JWTs carry an explicit access or refresh token type.
  REST and WebSocket authentication accept access tokens only; refresh and
  logout accept refresh tokens only. Focused security tests passed 54/54 and
  full backend `mvnw test -DskipITs` passed 956 tests with 0 failures,
  0 errors, and 3 skipped. Existing tokens without the claim fail closed and
  require re-authentication after deployment. This checklist remains
  local-only.

### Local checkpoint 2026-09-17 - QR upload resource bound

- Scope: family join-by-QR upload boundary.
- Evidence: QR uploads now reject empty files, files above 2MB, and decoded
  images above 4096px in either dimension before barcode processing. Focused
  validation passed 2/2; full backend `mvnw test -DskipITs` passed
  958 tests with 0 failures, 0 errors, and 3 skipped. This checklist remains
  local-only.

### Local checkpoint 2026-09-17 - case-insensitive bearer parsing

- Scope: REST and WebSocket authorization header parsing.
- Evidence: bearer scheme parsing now follows case-insensitive HTTP semantics
  and trims the token before type validation. Focused security/auth tests
  passed 55/55; full backend `mvnw test -DskipITs` passed 959 tests
  with 0 failures, 0 errors, and 3 skipped. This checklist remains
  local-only.

### Local checkpoint 2026-09-17 - release compose gate recheck

- Scope: Docker runtime and production compose validation.
- Evidence: static compose security contract passed 6/6. Live Docker
  validation is currently blocked because the Docker daemon is unavailable;
  compose also fails closed when required deployment secrets and the metrics
  secret file are absent. No production gate is marked passed from this
  result. This checklist remains local-only.

### Local checkpoint 2026-09-17 - core regression after auth normalization

- Scope: multi-family authorization, concurrent growth/booking invariants, and
  bounded query-budget integration checks.
- Evidence: focused integration batch passed 14/14 with 0 failures, errors, or
  skips after commit 543606e1. The checklist remains local-only; runtime
  Docker, representative staging latency, client/device and release gates are
  still open.

### Local checkpoint 2026-09-17 - consultation UI localization

- Scope: consultation room visible text and accessibility labels only.
- Evidence: hardcoded consultation-room strings were moved to Android resources
  without changing ViewModel, API, or session behavior. Android unit tests passed
  330/330 with 0 failures, errors, or skips; lint reported 0 errors and 48
  non-blocking warnings. Commit b7fc6ceb was pushed. Remaining screens,
  locale policy, TalkBack, large-font and UAT evidence stay open. This
  checklist remains local-only.

### Local checkpoint 2026-09-17 - community wiki UI localization

- Scope: Community Wiki article, comment, empty/error, create-article and
  accessibility copy.
- Evidence: hardcoded visible strings and labels were moved to Android
  resources; repository calls, stale-response guards, and like/comment behavior
  were unchanged. Android unit tests passed 330/330 with 0 failures, errors, or
  skips; lint reported 0 errors and 51 non-blocking warnings. Commit 84ec9527
  was pushed. Remaining localization screens, locale policy, device
  accessibility and UAT evidence stay open. This checklist remains local-only.

### Local checkpoint 2026-09-17 - consultation inbox UI localization

- Scope: consultation inbox loading/error/empty states, section headers,
  status badges, action hints and avatar accessibility labels.
- Evidence: strings were moved to Android resources and the status mapper was
  localized without changing inbox data, filtering, or navigation. Android
  unit tests passed 330/330 with 0 failures, errors, or skips; lint reported
  0 errors and 51 non-blocking warnings. Commit 502e5a21 was pushed.
  Remaining localization screens, locale policy, device accessibility and UAT
  evidence stay open. This checklist remains local-only.

### Local checkpoint 2026-09-17 - group governance UI localization

- Scope: group governance headings, role/freeze actions, confirmation dialogs,
  audit empty state, and accessibility labels.
- Evidence: visible strings were moved to Android resources without changing
  authorization conditions, repository calls, mutation flow, or governance
  state handling. Android unit tests passed 330/330 with 0 failures, errors,
  or skips; lint reported 0 errors and 52 non-blocking warnings. The code and
  resource patch is ready for the grouped commit/push below. Remaining locale
  policy, device accessibility, runtime and UAT evidence stay open. This
  checklist remains local-only.

### Local checkpoint 2026-09-17 - family chat UI localization

- Scope: family chat directory, empty/error states, history pagination,
  family header and composer accessibility copy.
- Evidence: visible strings and content descriptions were moved to Android
  resources without changing family selection, active-family binding,
  pagination, connection handling, or message submission. Android unit tests
  passed 330/330 with 0 failures, errors, or skips; lint reported 0 errors and
  54 non-blocking warnings. Remaining locale policy, device accessibility,
  runtime and UAT evidence stay open. This checklist remains local-only.

### Local checkpoint 2026-09-17 - family invite placeholder localization

- Scope: family-management invite email placeholder.
- Evidence: the remaining hardcoded email example was moved to Android
  resources; invite validation, submission, active-family guard and busy state
  were unchanged. Android unit tests passed 330/330 with 0 failures, errors,
  or skips; lint reported 0 errors and 54 non-blocking warnings. This
  checklist remains local-only.

### Local checkpoint 2026-09-17 - backend regression and Docker gate recheck

- Scope: current backend regression and production compose prerequisites.
- Evidence: `apps/backend/.\\mvnw.cmd test -DskipITs` passed 959 tests with 0
  failures, 0 errors, and 3 skipped. Docker daemon remains unavailable at
  `npipe:////./pipe/dockerDesktopLinuxEngine`; compose also fails closed when
  the required deployment secrets and metrics secret-file path are absent.
  No PostgreSQL/Redis runtime or production release gate is marked passed from
  this result. This checklist remains local-only.

### Local checkpoint 2026-09-17 - AI chat UI localization

- Scope: AI chat input placeholder, send accessibility label and retry label.
- Evidence: three remaining hardcoded UI strings were moved to Android
  resources; consent state, send gating, retry behavior, request limits and
  AI API calls were unchanged. Android unit tests passed 330/330 with 0
  failures, errors, or skips; lint reported 0 errors and 54 non-blocking
  warnings. This checklist remains local-only.

### Local checkpoint 2026-09-17 - admin group governance UI localization

- Scope: admin group request and active-group tabs/cards, freeze/unfreeze/reject
  dialogs, status labels, navigation labels and accessibility text.
- Evidence: presentation strings were moved to Android resources. Approve,
  reject, freeze, unfreeze, admin authorization and request-state behavior were
  not changed. Android unit tests passed 330/330 with 0 failures, errors, or
  skips; lint reported 0 errors and 54 non-blocking warnings. This checklist
  remains local-only.

### Local checkpoint 2026-09-17 - admin eKYC and user-management UI localization

- Scope: eKYC verification cards and document preview, doctor revoke dialog,
  user-management cancel actions, and shared admin transient-banner dismissal.
- Evidence: presentation literals and accessibility descriptions were moved to
  Android resources; approval, rejection, revoke, role, status, audit-log and
  API behavior were unchanged. Android unit tests passed 330/330 with 0
  failures, errors, or skips; lint reported 0 errors and 54 non-blocking
  warnings. This checklist remains local-only.

### Local checkpoint 2026-09-17 - admin navigation and dashboard localization

- Scope: admin tab labels/icons, app-bar actions, dashboard headings, summary
  cards and trend empty state.
- Evidence: user-facing labels and accessibility descriptions were moved to
  Android resources; tab state, route callbacks, dashboard queries, statistics
  and logout behavior were unchanged. Android unit tests passed 330/330 with 0
  failures, errors, or skips; lint reported 0 errors and 54 non-blocking
  warnings. This checklist remains local-only.

### Local checkpoint 2026-09-17 - health profile detail localization

- Scope: health-profile title, navigation, growth placeholder, tabs, vital
  labels/values, BMI statuses, allergy/history empty states, and emergency-call
  accessibility text.
- Evidence: user-facing strings now use Android resources; enum/tag casing uses
  `Locale.ROOT`. Profile loading, selected-tab behavior, BMI calculation,
  profile data mapping and emergency dial action were unchanged. Android unit
  tests passed 330/330 with 0 failures, errors, or skips; lint reported 0
  errors and 54 non-blocking warnings. This checklist remains local-only.

### Local checkpoint 2026-09-17 - health profile growth and emergency UX

- Scope: growth trend empty/detail states, metric labels, emergency SOS action,
  emergency summary fallbacks and call accessibility text.
- Evidence: presentation strings use Android resources, and the SOS control
  exposes button semantics while retaining the `115` dial callback. Validation,
  profile loading, growth requests, measurement formatting and emergency data
  handling were unchanged. Android unit tests passed 330/330 with 0 failures,
  errors, or skips; lint reported 0 errors and 54 non-blocking warnings. This
  checklist remains local-only.

### Local checkpoint 2026-09-17 - UserMedical emergency copy and icon cleanup

- Scope: emergency call failure copy, growth metric/percentile labels, SOS
  button semantics, and RTL-aware growth icons.
- Evidence: callbacks, validation, API calls, selected state and medical data
  mapping were unchanged. Android unit tests passed 330/330 with 0 failures,
  errors, or skips; lint reported 0 errors and 54 non-blocking warnings. This
  checklist remains local-only.

### Local checkpoint 2026-09-17 - group directory action localization

- Scope: group-directory search clear, create-group, close, retry, and locked
  state labels/accessibility descriptions.
- Evidence: resource references were added without changing join, preview,
  navigation, membership, or refresh behavior. Android unit tests passed
  330/330 with 0 failures, errors, or skips; lint reported 0 errors and 54
  non-blocking warnings. This checklist remains local-only.

### Local checkpoint 2026-09-17 - chat hub accessibility and localization

- Scope: AI/doctor tab labels, tab semantics, disabled AI state copy, and the
  redirect action to doctor consultation.
- Evidence: the AI deferred-state policy and consultation navigation were
  preserved; the tab now exposes selected `Role.Tab` semantics and user-facing
  copy uses resources. Android unit tests passed 330/330 with 0 failures,
  errors, or skips; lint reported 0 errors and 54 non-blocking warnings. This
  checklist remains local-only.

### Local checkpoint 2026-09-17 - main navigation localization

- Scope: bottom-navigation labels and icon accessibility descriptions for home,
  family, community, chat, and profile.
- Evidence: route selection, refresh triggers, profile guards, and role-based
  navigation were unchanged. Android unit tests passed 330/330 with 0
  failures, errors, or skips; lint reported 0 errors and 54 non-blocking
  warnings. This checklist remains local-only.

### Local checkpoint 2026-09-17 - group directory copy completion

- Scope: group-directory tabs, search placeholder, empty/error states, preview
  fallbacks, frozen notice, member count, and join/view actions.
- Evidence: all remaining user-facing Compose copy in this screen now uses
  Android resources; join, preview, membership, navigation, filtering and
  refresh behavior were unchanged. Android unit tests passed 330/330 with 0
  failures, errors, or skips; lint reported 0 errors and 54 non-blocking
  warnings. This checklist remains local-only.

### Local checkpoint 2026-09-17 - typed chat fallback status

- Scope: REST fallback success classification and its ChatScreen rendering
  state.
- Finding: the UI inferred fallback success by searching the localized error
  message for `"Đã lưu"`, which coupled presentation logic to copy text.
- Patch: `ChatUiState.isFallbackSuccess` now carries the typed state; send,
  retry, socket, history and failure paths reset or set it explicitly. A
  focused regression test covers REST fallback success, and the existing chat
  protocol/actions remain unchanged.
- Evidence: focused ChatViewModelTest passed 8/8; full Android unit tests
  passed 331/331 with 0 failures, errors, or skips; lint reported 0 errors and
  54 non-blocking warnings. This checklist remains local-only.

### Local checkpoint 2026-09-17 - typed WebSocket retry event

- Scope: chat/family-chat WebSocket disconnect event propagation and ChatViewModel
  reconnect/error branching.
- Finding: ChatViewModel inferred retryable disconnects from the localized
  message text `"Đang kết nối lại"`.
- Patch: WebSocket and repository events now carry an explicit `retrying` flag;
  CLOSED events set it to true and terminal errors remain false. A regression
  test verifies both branches with arbitrary message text.
- Evidence: focused ChatViewModelTest passed 9/9; full Android unit tests
  passed 332/332 with 0 failures, errors, or skips; lint reported 0 errors and
  54 non-blocking warnings. This checklist remains local-only.

### Local checkpoint 2026-09-17 - family-chat disconnect state mapping

- Scope: FamilyChatViewModel rendering state for retryable versus terminal
  WebSocket disconnect events.
- Patch: retryable disconnects remain connection hints, while terminal
  disconnects become explicit errors and clear the hint. Family switching,
  reconnect scheduling, message loading and send behavior were unchanged.
- Evidence: focused FamilyChatViewModelTest passed 5/5; full Android unit tests
  passed 333/333 with 0 failures, errors, or skips; lint reported 0 errors and
  54 non-blocking warnings. This checklist remains local-only.

### Local checkpoint 2026-09-17 - family-chat interaction semantics

- Scope: family-chat directory selection, back navigation and message composer
  interaction semantics.
- Patch: active family cards now expose selected state and visual focus;
  navigation and send controls use semantic icon buttons; the message composer
  handles the keyboard Send action when sending is allowed. Domain contracts,
  networking and message state transitions were unchanged.
- Evidence: full Android unit tests passed 333/333 with 0 failures, errors, or
  skips; lint completed with 0 errors and 54 non-blocking warnings. This
  checklist remains local-only.

### Local checkpoint 2026-09-17 - chat duplicate message reconciliation

- Scope: group-chat and family-chat WebSocket message reconciliation.
- Finding: incoming messages matched every optimistic local message with the
  same text, so duplicate sends could lose messages; messages from another
  member with the same text could also remove a local pending message.
- Patch: only one optimistic message is removed, and only when the incoming
  event is marked as sent by the current user. Family optimistic IDs now use
  UUIDs to prevent same-millisecond collisions. No backend protocol or feature
  expansion was introduced.
- Evidence: focused chat tests passed; full Android unit tests passed 335/335
  with 0 failures, errors, or skips; lint completed with 0 errors and 54
  non-blocking warnings. This checklist remains local-only.

### Local checkpoint 2026-09-17 - group-chat keyboard send action

- Scope: group-chat message composer interaction.
- Patch: the Android group-chat composer now invokes the existing send action
  from the keyboard Send/IME action when the same send guards allow it. The
  button path, payload, rate limit and reconnect behavior are unchanged.
- Evidence: full Android unit tests passed 335/335 with 0 failures, errors, or
  skips; lint completed with 0 errors and 54 non-blocking warnings. This
  checklist remains local-only.

### Local checkpoint 2026-09-17 - duplicate chat ACK ordering

- Scope: duplicate WebSocket delivery after optimistic chat reconciliation.
- Finding: duplicate server IDs were checked only after optimistic matching,
  allowing a repeated ACK to remove a different pending message with the same
  text.
- Patch: server ID deduplication now runs before optimistic replacement for
  both group and family chat. Existing duplicate-text and foreign-sender
  regression coverage now also verifies repeated ACK delivery.
- Evidence: focused chat tests passed; full Android unit tests passed 335/335
  with 0 failures, errors, or skips; lint completed with 0 errors and 54
  non-blocking warnings. This checklist remains local-only.

### Local checkpoint 2026-09-17 - dashboard warning recovery

- Scope: dashboard partial-load warning state.
- Finding: when family data loaded but the dashboard endpoint failed, the UI
  displayed a warning without an in-place recovery action.
- Patch: the existing inline warning now exposes the localized dashboard retry
  action while preserving the family/member data already loaded. No endpoint,
  navigation or business calculation changed.
- Evidence: full Android unit tests passed 335/335 with 0 failures, errors, or
  skips; lint completed with 0 errors and 54 non-blocking warnings. This
  checklist remains local-only.

### Local checkpoint 2026-09-17 - AI session history ID guard

- Scope: AI chat session-history service boundary.
- Finding: direct service calls could pass a null or non-positive session ID
  before ownership lookup, producing an unbounded/incorrect query path.
- Patch: invalid session IDs now fail closed before current-user or repository
  access; the controller/API contract and pagination behavior are unchanged.
- Evidence: focused `ProviderAiChatServiceImplTest` passed 18/18; full backend
  regression passed 960/960 with 0 failures, errors, and 3 skips. This
  checklist remains local-only.

### Local checkpoint 2026-09-17 - bounded community legacy lists

- Scope: legacy community reads for group-creation request history and group
  member lists.
- Patch: these compatibility routes now load at most the first 100 records with
  deterministic ordering; their response shapes and existing `v2` paginated
  routes are unchanged. Existing entity-graph loading is preserved.
- Evidence: focused `CommunityKnowledgeServiceImplTest` passed 76/76; full
  backend regression passed 961/961 with 0 failures and 3 skipped. Runtime
  query-budget and broader legacy-list rollout evidence remain open. This
  checklist remains local-only.

### Local checkpoint 2026-09-17 - phase reset cleanup

- Removed 11 running/stale MediCare and legacy CareNest containers, their
  project networks, and 17 project/audit application images.
- Removed 13 repository-local generated build/cache directories. Source,
  migrations, environment files, secrets, backups, and internal notes were
  preserved; no tracked files changed.
- Stateful Docker volumes were intentionally retained because their contents
  were not verified as disposable. The user then explicitly authorized
  deletion of the old CareNest and temporary validation volumes; all four
  were permanently removed. Primary MediCare data volumes remain retained.
