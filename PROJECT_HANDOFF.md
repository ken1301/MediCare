# MediCare Handoff

## Current handoff checkpoint — 2026-11-04

[PR #3](https://github.com/ken1301/MediCare/pull/3) and its documentation
follow-ups [PR #4](https://github.com/ken1301/MediCare/pull/4) and
[PR #5](https://github.com/ken1301/MediCare/pull/5) are merged to `main`. The
historical post-merge migration checkpoint below was recorded at
`e0ee9509828a66c2fad433ceb330525d870c9c8a`; the active local checkout and RN
closure state are recorded under “Current Next Action”.
The PR recorded the full backend suite (**1,033 tests,
0 failures/errors, 3 skipped**), focused regression (**51/51**), RN source/build
gate (**35 suites / 146 tests** plus TypeScript, ESLint, accessibility, Metro,
Android lint/debug build), AI service (**55/55**), release-contract (**16/16**),
and hosted CI [run 40321590561](https://github.com/ken1301/MediCare/actions/runs/40321590561)
passing all eight jobs. PR #4's hosted CI [run 40331402961](https://github.com/ken1301/MediCare/actions/runs/40331402961)
and PR #5's hosted CI [run 40364302638](https://github.com/ken1301/MediCare/actions/runs/40364302638)
also passed all eight jobs. PR #5 merged on 2026-10-27.
The content of documentation PR #6 was fast-forwarded directly to `main` at
`778a395958f8446c3a6f2f77228ee48536fcd611` by owner direction. GitHub Actions
is temporarily paused for the local-demo phase; the current workflow is
preserved as `.github/workflows/ci.yml.disabled`. Prior green CI runs remain
historical evidence only.

The current V42–V44 migrations have now been rehearsed from a clean V41 schema
on disposable PostgreSQL 16.15 with synthetic records. V42 rejected a legacy
booking with a null profile and rolled back, then applied after the synthetic
profile was resolved. V43 blocked downgrading a legacy approved doctor while
an ACTIVE booking remained; after the synthetic booking was cancelled, V43/V44
applied and moved that unaudited legacy doctor to USER/PENDING. V44 uniqueness
indexes, duplicate rejection, and append-only audit behavior also passed
synthetic SQL checks.

The PostgreSQL container used tmpfs and no Docker volume. The temporary
container, builder, network, and downloaded PostgreSQL image were removed;
volume and container inventories match the recorded pre-test baseline. No
cloud, shared/staging/production database, or live data was accessed.

An additional dump/restore rehearsal on 2026-10-26 restored a synthetic V44
database to a second DB. All fixture counts and all 42 Flyway history/checksum
rows matched; migration validation passed with no pending migrations. Its
baseline had 51 volumes, including the pre-existing `codex-agent-ci-20261026`
volume, which was left untouched; volume, container, and network inventories
were unchanged after cleanup. Production remains **NO-GO**; actual target
schema/history, off-host backup/recovery and forward-fix, device UAT, signed
release artifact, and legal/clinical/operations approvals remain separate gates.

### Closeout evidence and remaining gates

- Backend targeted regressions: **51/51 passed**, including real
  `SimpleBrokerMessageHandler` topic fan-out with recipient resolution by
  session ID and null-profile denial.
- Full backend suite: **1,033 tests, 0 failures, 0 errors, 3 skipped**.
- RN source gate: **PASS**, 35 Jest suites / 146 tests plus Metro and Android
  `lintDebug`/`assembleDebug`.
- AI service and release-contract tests: **55/55** and **16/16** passed via
  Python `unittest`.
- Hosted CI passed for the PR head above. Do not mark production deployment
  ready from source tests and the disposable migration rehearsal: device UAT,
  production-like schema/history reconciliation, backup/recovery, signed
  release key/artifact, and legal/clinical/operations approvals remain open.

## Current objective — production readiness for real-user health data (owner decision 2026-10-16)

The target is now real users and real health data: user-entered health profiles,
doctor booking, and clinical chat where clinicians may advise, diagnose, or
treat. The selected V1 model is MediCare connecting **independent partner doctors
only**; facility partners, facility tenants and facility-staff accounts are
out of product scope for V1. **React Native is the only supported V1 client**;
the legacy Android app is reference-only and is not a compatible rollback client
for the new doctor-review API. AI/OCR remain disabled/deferred.
This changes the release target, but does **not** authorize cloud provisioning,
production-data migration, or public launch. Current status is NO-GO; see
`PRODUCTION_READINESS_STATUS.md` for evidence and blockers and
`PRODUCTION_DECISION_REGISTER.md` for proposals awaiting owner/legal/clinical
approval. Repository review
found doctor onboarding agreements and credential-validity enforcement were
not represented; current doctor eKYC and free-text hospital name are not proof
of a valid independent-provider status. The RN form now requires a concrete
expiry date or explicit no-expiry attestation/reason. Backend source includes
expiry enforcement, audit, access rechecks and operational handling; focused
and full local suites have passed, but this is not cloud/runtime or clinical
release evidence.
Counsel must still determine whether the real service requires a registered
practice location or other facility arrangement. The owner chose doctor
self-submission followed by MediCare ADMIN review of **uploaded documents only**
(no external registry lookup) before booking/chat is enabled. This records the
selected internal review method; it does not independently prove authenticity
or establish legal/clinical sufficiency. Local source records reviewer,
server decision time, uploaded-evidence snapshot, decision, free-text scope,
notes, and explicit credential validity; self-submission after a recorded
revocation is blocked until a reinstatement process is defined. The V43
migration source is designed to move legacy pre-V43 approvals without a
matching audit to locked PENDING/USER state without fabricated evidence; an
application missing or losing its old document may upload replacement
  evidence. A disposable PostgreSQL 16 rehearsal completed on 2026-10-23 with
  synthetic rows and a distinct migration identity, but it exercised the then-
  current V42/V43 migration contents only: V42 backfilled the single
  unambiguous consultation profile; an ambiguous two-profile case failed and
  rolled back to V41; V43 moved a legacy APPROVED doctor to PENDING/USER without
  fabricating audit records. That 2026-10-23 run does not verify the current
  V42/V43 hardening or V44. The 2026-10-26 rehearsal is recorded above; neither
  rehearsal reconciles or validates any actual shared, staging, or production
  database. RN
  and backend local gates pass. Qualified
legal and clinical owners must still
approve the evidence set, criteria, validity/recheck policy, reinstatement, and
doctor-platform terms; every doctor must fail closed until review is complete
and external release gates are satisfied. Detailed audit metadata (reviewer,
evidence snapshot, internal notes, and verified scope) is ADMIN-only; the
applicant-facing request response retains status and any rejection reason but
does not expose that audit record.

Production app replicas hard-force Flyway and baseline-on-migrate off and
Hibernate schema validation, even if environment properties attempt to change
them. A migration-only entrypoint is
now implemented in the backend artifact; it requires an explicit confirmation
flag, separate PostgreSQL migration credentials, and an explicit runtime
`SPRING_DATASOURCE_USERNAME` so it can fail closed unless identities differ.
It disables baseline/clean,
and starts without the API, JPA, or Redis. The first prod-profile rehearsal
found that API readiness configuration expected Redis even though the migration
context excludes it; a migration-only override now suppresses that irrelevant
  health-group membership check. Focused runner tests passed 4/4. The earlier
  disposable PostgreSQL replay did not cover revisions added after its
  2026-10-23 run; the separate 2026-10-26 replay below covers current V42–V44
  on disposable PostgreSQL. No hosting migration job is wired.

Current source also gates doctor-authored public articles and article-media
uploads on current credential eligibility, keeps patient access to historical
consultation inbox items after doctor expiry, and permits replacement evidence
for pending legacy applications with missing documents. RN/Admin copy describes
the result as an internal document review, not independent credential
authentication. Local regression suites cover these paths with synthetic data;
they do not replace staging or production acceptance.

Current owner decisions for credential validity (2026-10-16): an entered expiry
date is valid through that calendar day in `Asia/Ho_Chi_Minh`; a past date may
not be approved. If the uploaded credential has no printed expiry, ADMIN must
explicitly attest “no expiry” and record a reason; a blank date alone never
means indefinite validity. When a credential expires, provider booking/chat
must be locked, future open bookings/appointments cancelled with patient
notification, and history retained. Source implementation is now present, but
it is not yet runtime or release evidence. The owner also selected the rollout policy:
pre-V43 approved doctors without an audit remain locked until ADMIN reviews the
documents again and records a new validity decision. Do not backfill invented
reviewer identity or evidence. The current V42–V44 migration rehearsal passed
on disposable PostgreSQL 16.15 with synthetic fixtures on 2026-10-26, as
described above. No shared/staging/production migration or deployment was
performed.

## Historical scope priority — local-first đồ án (operator decision 2026-09-18; superseded for release target on 2026-10-16)

The following records the earlier local-first scope; its synthetic/local test
constraints remain applicable, but it no longer defines the final release
target.

Đồ án previously prioritized completion and acceptance locally with Docker Desktop.
Azure VM + Neon + Upstash + Azure Blob là kiến trúc mục tiêu cho production
sau báo cáo, chưa phải yêu cầu deploy ngay. Vì vậy các gate cloud, domain,
managed identity, secret manager, signed artifact, backup off-host và UAT
thiết bị thật được giữ ở trạng thái pending; chỉ chuẩn bị contract/preflight
offline và không dùng chúng để claim production evidence. Không cần gửi secret
cloud; local test chỉ dùng synthetic fixtures.

Current RN redesign checkpoint (2026-10-05; supersedes the older parity-only
visual wording below): retain MediCare blue `#00629D`, redesign typography,
layout and semantic care-domain accents while preserving routes, backend
contracts and permissions. `RN_UI_REDESIGN_MASTER_PLAN.md` is the active
screen-by-screen checklist. Appointment now accepts local Vietnamese date/time
and sends a validated backend `Instant`; Vaccination's create date also uses
local `DD/MM/YYYY`, and marking a dose complete requires review of the actual
date. Numeric keyboards auto-format date/time separators. The full RN source gate passed Prettier, TypeScript,
ESLint, 128-button/25-input accessibility audit, 23-screen route inventory,
111/111 Jest and Android Metro bundle. The QA Docker backend was restarted
without deleting volumes and health is `UP`; Metro and USB reverse 8080/8081
were restored. A synthetic PATIENT session survived RN force-stop/relaunch.
The new Appointment form/numeric keyboard and Vaccination create form were
inspected on Android in ignored `RN_RUNTIME_EVIDENCE`; no health record was
saved. The app was left on clean Home after final Metro reconnect
(`20261005-041557-home-after-vaccination-source-gate.png`).
Remaining: true authorized health-profile switching, other screen migrations,
large-font/width/role/device UAT, Vaccination confirmation visual check, and
performance/quality gates. AI/OCR stays disabled/deferred. No commit, push,
deployment or native rebuild was performed in this checkpoint.

Current RN checkpoint (2026-09-27): RN-1 and RN-4 are closed locally. The
physical APK reaches the Docker-local backend through ADB reverse, synthetic
login/session restore and session-expiry recovery pass, and the corrected P0
Home, Family, Profile, Notifications, Medicine and four-tab Medical Profile
surfaces have local runtime captures. Google Sign-In is registered for the RN
package/debug SHA-1 and both provider cancel and online success were verified
on the device. The backend now supports passwordless Google users through
Flyway V41 while preserving a database constraint that LOCAL users require a
password. Google first-login profile setup updates the backend-created profile
stub instead of attempting a duplicate insert. The repeatable RN source gate
passes Prettier, TypeScript, ESLint, accessibility (122 Pressable/23 TextInput),
all 23 routed screens, Jest 84/84 across 22 suites, Metro bundling, Android
`lintDebug` and `assembleDebug`. Full backend regression passes 979 tests with
0 failures/errors and 3 skips. Camera permission denial/retry, camera cancel,
gallery cancel and consultation hardware-Back origin behavior also pass on the
device. Runtime evidence stays in ignored `RN_RUNTIME_EVIDENCE/`; it includes
a real Google test identity and must not be committed. Remaining acceptance is
limited to Google offline handling, full DOCTOR/ADMIN role isolation, realtime
reconnect/chat, eKYC picker/upload/approval and cold-start/list performance.
AI/OCR runtime is intentionally deferred and disabled while that subsystem is
developed separately. Production/cloud remains deferred.

Current RN checkpoint (2026-09-23): the local synthetic fixture is now
reproducible without a volume reset. When explicitly enabled, the backend only
resynchronizes passwords for `@rn-local.example.test` personas; real domains
and primary volumes are not targeted. Backend regression passed 977 tests with
0 failures/errors and 3 existing skips. RN TypeScript, ESLint, Jest (63/63)
across 19 suites, Metro, Android lint and debug build are green. The new
session-restore Splash screen is source-tested. Remaining acceptance is
device-backed runtime/visual evidence and Google console/device smoke. RN eKYC
source is now implemented, but physical picker/upload and admin approval UAT
remain open. The RN session manager now notifies the root
when an active or restored refresh session is revoked, and Login renders an
accessible Vietnamese expiry notice; this behavior is covered by the RN tests.
The latest P0 component regression batch covers Home loading, Family empty,
Notifications empty, Medication profile guard and Profile doctor-role
visibility; the RN suite is now 63/63 across 19 Jest suites.
The shared structural icon layer now renders semantic icons through the pinned
`react-native-svg` dependency instead of Unicode/platform glyphs; RN
`lintDebug`, `assembleDebug` and the Metro release bundle passed after the
change. Login and onboarding symbols were migrated to the same vector boundary
as part of the batch. Inter/Manrope assets are now bundled and referenced by
the shared typography tokens; APK inspection confirmed both font files. Runtime
font rendering remains part of the pending device screenshot gate.
The screen-style token audit also removed remaining raw color literals from RN
screens; Jest 63/63, TypeScript, ESLint and a fresh Metro bundle passed after
that cleanup.
The follow-up P0 accessibility pass added explicit labels to Home retry,
Family actions, Medication frequency radios and medication save/cancel
controls without changing interaction flow or visual hierarchy. The P0
component batch remains 8/8 and the full RN suite remains 63/63. A source
Splash screen renders during session restore and is covered by
`SplashScreen.test.tsx`.
The subsequent P1/P2 interaction pass labeled appointment and booking actions,
community tabs/group/post actions, group chat selection, growth and vaccination
forms, medical-profile gender controls, OCR consent, registration consent and
password-recovery actions. The full RN suite remains 63/63; Prettier,
TypeScript, ESLint and Metro pass.
The follow-up P1 screen regression batch now covers vaccination profile guards,
pending-dose actions, growth profile guards/trend rendering and appointment
ownership filtering. The accessibility audit also labeled the family selector
and community comment submit control; `scripts/Test-RnSource.ps1` now enforces
the static contract for all 110 Pressable and 23 TextInput controls across
screens/components/ui. The full
source gate remains 63/63 across 19 suites. Onboarding now swallows a secure
marker persistence failure after notifying the parent, avoiding an unhandled
rejection while allowing the current session to continue.
The session loader also fails closed when Keystore reads fail, and onboarding
storage failures are treated as incomplete rather than crashing the root.
The App root regression batch now source-tests onboarding, login, profile setup,
admin isolation and the authenticated main shell without claiming device UAT.
`scripts/Test-RnSource.ps1` is now the repeatable local source gate; both
`-SkipAndroid` and the full host run passed Prettier, TypeScript, ESLint, Jest
63/63, Metro, `lintDebug` and `assembleDebug`. It does not claim device or
provider-backed evidence.
The gate now also checks the 23-screen App route inventory and rejects any
reintroduced placeholder screen.
Nested RN caches and the local debug keystore are ignored from the commit
surface; the runbook now documents per-machine SHA-1 derivation instead of
sharing the private keystore.
The repeatable `scripts/Test-RnDevice.ps1` entrypoint is ready to install the
debug APK, configure reverse ports 8080/8081 and launch the RN package once an
authorized ADB target is connected.
Android back navigation is now centralized in
`apps/mobile-rn/src/navigation/backNavigation.ts` and wired to the hardware
back handler. Four pure regression cases pass for consultation-to-booking,
OCR-to-medication, overlay closing before tab changes, and non-main-root OS
handling; physical back-button evidence remains pending until a device is
connected.
The latest source-only continuation also replaced the remaining decorative
Unicode symbols in screen content (heart, check, arrow, chevron and chart
markers) with semantic vector glyphs. The follow-up Jest run passed 63/63,
TypeScript and ESLint passed, Metro produced the Android bundle, and the
host-authorized `assembleDebug` rerun completed successfully. No device was
connected during this batch, so runtime visual, Google, camera and picker
evidence remain open.
Notification/deep-link routing now enforces the main-shell role boundary:
ADMIN and unknown roles cannot open family, medication, group or medical
profile destinations, while admin notifications are consumed only by ADMIN.
Three focused regression cases cover these denials; the full RN suite is now
63/63.
The OCR native boundary was then hardened to delete temporary camera files on
completion, cancellation, launch failure and bridge invalidation, close the ML
Kit recognizer on every terminal path, and avoid reusing a stale camera URI
for gallery/document results. Android `lintDebug` and `assembleDebug`, Jest
63/63, TypeScript, ESLint and Metro all pass after the change; physical
camera/picker lifecycle evidence remains pending.
The legacy Android regression was rerun on the same date: `testDebugUnitTest`
passed 358/358 with zero failures/errors/skips and `assembleDebug` passed via
an isolated generated build directory. No legacy source or Docker volume was
reset.

## Purpose

This file is a handoff for a new Codex chat or a later work session. Read it
before taking any action. It records the project state and operating rules
from the previous conversation. It is an internal file and must never be
committed or pushed to GitHub.

## Current Project Identity

- Product name: MediCare
- Active checkout for this session: `E:\Projects\DoAn1\MediCare`.
- `D:\DoAn1\MediCare` is a prior local path; use the checkout open in the
  current Codex workspace unless the owner explicitly switches it.
- Old path `D:\DoAn_MB1` is no longer the active project path.
- GitHub repository: `https://github.com/ken1301/MediCare.git`
- Default branch: `main`
- Current HEAD at handoff: `e3b2ffde` (`fix: prepare RN local demo environment`)
  on `main`.
- Git status at handoff: local, uncommitted RN responsive Login/empty-chat copy
  changes and updated local checklists. `PROJECT_HANDOFF.md` is internal and
  must not be committed or pushed.
- There is no separate AI-service repository for this project. Do not search
  for or use an unrelated `ai-service` repository.

## Product Direction

MediCare is a family health-management application with an Android client,
Spring Boot backend, REST APIs, and an independent AI/OCR service. The primary
objective is to finish and stabilize the existing product and business logic
before starting a new expansion phase. A future React Native migration is
planned, but it must be enabled by stable API contracts, domain rules, data
ownership, authorization, and test coverage. React Native work is not the
current phase unless the checklist explicitly reaches it.

## Non-Negotiable Operating Rules

1. Treat `PROJECT_EXECUTION_CHECKLIST.md` as the local execution source of
   truth. Preserve completed items and update status rather than deleting
   history.
2. Work on codebase correctness and business logic first. Defer the full
   runtime user-journey test phase until the codebase checklist is complete,
   unless a code task requires a focused reproduction.
3. Do not expand product scope during the stabilization phase. Fix confirmed
   defects, missing invariants, security issues, tests, and regressions only.
4. Codex owns the core design and final review. Google Antigravity CLI may be
   used as a sub-agent for bounded auth/security-source audits or patches when
   explicitly authorized, but never receive secret-bearing files or values.
5. Never give Antigravity a large unbounded task. Give it a precise allowlist
   of files, one objective, explicit forbidden areas, expected validation, and
   a required summary of changed files.
6. Review every Antigravity output and diff. Do not trust claims that a task
   was completed without inspecting the files and running the relevant tests.
7. Commit only source, tests, migrations, configuration templates, and other
   release-required files. Never commit internal audit notes, checklists,
   handoffs, local credentials, `.env` files, build output, caches, backups,
   `node_modules`, `.cxx`, or generated artifacts.
8. Keep commits local when useful, but group related work into a larger push to
   avoid consuming GitHub Actions quota. Push to `main` only after validation
   and a clean staged-file review.
9. Never expose or copy values from `.env`, `.env.prod`, `.secrets`, tokens,
   OAuth codes, Docker credentials, private keys, or API keys into chat,
   prompts, commits, logs, or handoff files.
10. Do not run global Docker cleanup commands such as `docker system prune`,
    `docker volume prune`, or builder-wide pruning. Other projects use the
    same Docker installation.

## Antigravity CLI Procedure

The installed CLI is:

```powershell
& "$env:LOCALAPPDATA\agy\bin\agy.exe"
```

For a bounded headless task, use the project directory explicitly and select
the configured economical model when available. Do not pass secrets or the
whole home directory as context. Example shape:

```powershell
& "$env:LOCALAPPDATA\agy\bin\agy.exe" --print "<bounded task prompt>" --add-dir "D:\DoAn1\MediCare" --model gemini-3.6-flash-medium --print-timeout 10m
```

If headless mode reports that a command permission was denied, fix the CLI
permission rule or ask the user to approve it. Do not bypass permissions
blindly for a code-changing task. Prefer read-only audit mode first. For a
patch, require the sub-agent to list the exact files changed and the commands
used for validation.

Recommended prompt contract:

```text
You are a bounded sub-agent for MediCare.
Read only the explicitly listed files under D:\DoAn1\MediCare.
Objective: <one objective>.
Do not expand scope, refactor unrelated code, modify secrets, docs, CI, or
dependencies unless explicitly listed.
Preserve existing APIs and business behavior unless the objective requires a
specific correction.
Before finishing, inspect the diff, run only the named focused tests, and
report: findings, files changed, invariants preserved, tests run, failures,
and remaining risks.
```

## Work Completed Before This Handoff

- Audited core logic, data integrity, authentication, family membership, and
  cross-family/profile visibility concerns.
- Established the compatibility-first direction: a member may belong to
  multiple families while family members can still view each other's allowed
  profiles through explicit membership and authorization rules.
- Refactored the repository identity and layout toward MediCare, including
  the application folders under `apps` and backend/infrastructure separation.
- Completed multiple bounded remediation batches covering community/group/post
  reads, AI session history validation, Android recovery, duplicate chat
  acknowledgement handling, streaming AI request limits, and related tests.
- CI/CD was disabled or hidden for the development phase rather than removed;
  preserve the workflow files for later reactivation unless the checklist says
  otherwise.
- Internal audit and execution documents remain local-only and must not be
  pushed. The tracked product README and security policy are release-facing;
  internal audit reports are not release documentation.
- Previous recorded verification included a full backend suite with 961 tests
  passing and 3 skipped, plus successful Android unit-test, lint, and debug
  build checks. Re-run focused and full checks after any new code change.

## Docker Cleanup State

The following stale or validation volumes were permanently deleted after
explicit user approval:

- `carenest_postgres_data`
- `carenest_redis_data`
- `medicare_runtime_validation_data`
- `medicare_runtime_validation_redis`

The primary MediCare data volumes were intentionally retained:

- `medicare_postgres_data`
- `medicare_redis_data`
- `medicare_media_data`
- `medicare_prometheus_data`
- `medicare_grafana_data`
- `medicare_alertmanager_data`

The Docker runtime repair on 2026-09-18 also rotated only the protected
runtime directories that held stale socket reparse points:

- `%LOCALAPPDATA%\Docker\run.stale-20260918-1724`
- `%LOCALAPPDATA%\docker-secrets-engine.stale-20260918-1724`

Fresh `run` and `docker-secrets-engine` directories were recreated. The
stale-directory backups are recoverable and contain runtime socket markers,
not project volumes. Docker Engine 29.7.2 then passed an Alpine disposable
smoke and the disposable MediCare topology passed Backend/AI/DB/Redis health,
HTTP actuator 200, Redis PONG, and Flyway V40; all exact disposable resources
were removed afterward. A fresh backend Docker build was separately stopped
after Maven dependency-offline stalled, so the runtime evidence reused the
existing cached backend image.

At handoff there were no related MediCare/CareNest containers or project
images. Do not delete the retained primary volumes without a new explicit
confirmation because that is destructive data loss.

## Internal Files and Release Boundary

The following are internal working materials and must remain local unless the
user explicitly changes the policy:

- `ANTIGRAVITY_WORKFLOW.md`
- `AUDIT_REMEDIATION_STATUS.md`
- `CORE_LOGIC_DATA_INTEGRITY_AUDIT.md`
- `FOLDER_REFACTOR_PLAN.md`
- `PRODUCTION_READINESS_AUDIT.md`
- `PROJECT_EXECUTION_CHECKLIST.md`
- `PROJECT_HANDOFF.md`
- local credentials, environment files, backups, generated reports, and test
  scratch data

The local Git exclude file contains the checklist exclusion. This handoff is
also excluded locally. Before any push, inspect `git status`, `git diff
--cached --name-status`, and the complete staged file list.

## How To Continue

1. Read this file and `D:\DoAn1\MediCare\PROJECT_EXECUTION_CHECKLIST.md`.
2. Inspect the current branch, remote, working tree, and the latest commits.
3. Find the first incomplete codebase task. Do not assume the entire checklist
   is complete just because prior audits passed.
4. For a low-risk task, dispatch a small Antigravity read-only audit with an
   exact file allowlist. For a patch, dispatch only after the intended fix and
   acceptance criteria are clear.
5. Review the sub-agent output and diff yourself. Check authorization,
   ownership, transaction boundaries, pagination/limits, null/duplicate data,
   idempotency, concurrency, error mapping, and backward compatibility.
6. Run focused tests, then the relevant module checks. Keep the full runtime
   user simulation phase for the final validation stage.
7. Update the local checklist, create a meaningful local commit, and push only
   a validated grouped batch. Verify the remote branch after pushing.
8. Before moving to a new phase, record residual risks and confirm that no
   secrets, internal documents, backups, build output, or unrelated files are
   staged.

## Current Next Action

### RN local demo closure — 2026-11-04

- The owner resumed the RN completion goal and approved local ADB/Docker work.
  Do not deploy to cloud; the active scope is local demo. AI/OCR remain
  disabled and owner-deferred.
- Docker Compose project `medicare` is running the backend, PostgreSQL and
  Redis; final health check returned `UP` and all three containers are healthy.
  Inspect it with
  `docker compose --env-file .env.rn-local -f infra/compose/docker-compose.yml -f infra/compose/docker-compose.local.yml -f infra/compose/docker-compose.rn-local.yml ps`;
  never reset existing volumes. The current RN Metro process for checkout D
  listens on port `8082`; the emulator debug host is `127.0.0.1:8081`, with ADB
  reverse mapping `8081 -> 8082` and backend port `8080 -> 8080`. This avoids
  disturbing the Metro process of checkout E.
- ADB target: `emulator-5554`, Android SDK 36. SDK/AVD live under `D:\Android`.
  Display overrides were restored: physical 1080x2400, font scale 1.0,
  auto-rotation enabled and user rotation 0.
- `LoginScreen.tsx` now reduces logo/spacing on compact or large-font layouts,
  keeps Google/Register scroll reachable, and caps centered wide-screen
  content at 600dp. The 320dp/150%-font portrait and landscape cases and
  tablet-sized portrait/landscape cases were visually checked. Evidence is in
  ignored `RN_RUNTIME_EVIDENCE/` and summarized in
  `RN_DEVICE_UAT_CHECKLIST.md`.
- One-off synthetic `GROUP_CHAT` notifications (IDs 122 and 123) were used for
  the initial and post-install route smoke. Both opened `Me va Be MediCare` and
  showed `Đã kết nối`; each row was deleted with exact guarded predicates and
  follow-up queries returned zero matches. No synthetic chat message was
  sent. The user explicitly authorized sign-in to the synthetic PATIENT
  account; its password was not written to output or documentation.
- The empty conversation copy was corrected from “Chưa có nhóm chat” to
  “Chưa có tin nhắn” and a relevant prompt; Metro Fast Refresh showed the new
  copy on the connected screen.
- The final local E2E follow-up closed the four RN findings: medication dose
  quantity/unit, consultation family/profile context, host moderation UI and
  DOCTOR Home. Pending bookings now have their own “Chờ xác nhận” section and
  role-specific guidance. V45 is applied to the RN-local synthetic DB; old
  bookings with ambiguous multi-family context remain unknown instead of being
  assigned to a guessed family. The migration-only runner uses the latest
  migration version from source and removes its temporary migration role and
  credentials after success.
- `scripts/Test-RnSource.ps1` passed: 37 suites / 153 tests, Prettier,
  TypeScript, ESLint, accessibility audit (145 Pressable / 29 TextInput), route
  inventory (23 screens), Metro bundle, Android lint and `assembleDebug`.
  `BookingServiceImplTest` passed 41/41; `Test-RnLocal.ps1` and
  `Test-RnLocalFeatures.ps1` passed synthetic auth and role smoke after V45.
- The final APK was installed on `emulator-5554`. Live checks confirmed family
  context in Messages and an archived consultation, the PENDING guidance,
  DOCTOR Home/booking CTA, and host moderation (one existing synthetic post
  approved; queue then empty). The earlier live medication save showed `1
  Viên`. Captures and scope notes are in `RN_FULL_E2E_REPORT_2026-11-04.md`
  and `RN_DEVICE_UAT_CHECKLIST.md`. `git diff --check` passed. No commit/push;
  production remains a separate NO-GO gate.

### Historical: Post-merge database migration rehearsal — 2026-10-26

- PR #3 is merged at `908cbffeff05f39cbc8eae9662668391a0ded492`; documentation
  PR #4 is also merged, and local `main` is at
  `b2dd60e466f46061251bedb5f6a43d15a492fa33`.
- A fresh Maven/JDK 17 build from the merged backend source succeeded with
  tests skipped. The migration-only runner applied the current V42–V44 set
  from a clean V41 schema on PostgreSQL 16.15 and validated the final V44
  schema. The 44 migration files validated; version numbering has gaps.
- V42's null-profile guard and V43's open-booking guard each failed with the
  expected diagnostic and transaction rollback. After resolving only the
  synthetic fixtures, V42–V44 completed; the legacy unaudited doctor became
  USER/PENDING and the V44 indexes were present.
- Synthetic SQL checks confirmed duplicate consultation-thread pairs,
  duplicate active bookings with a profile, duplicate active bookings with a
  NULL profile, and audit UPDATE mutation are rejected. Smoke-test rows were
  rolled back; migration fixtures stayed only in the disposable DB.
- Cleanup comparison: Docker volume inventory **50 before / 50 after**, no
  volume added or missing; all four pre-existing containers remained present
  and exited. The temporary builder, DB container, network, and newly pulled
  `postgres:16.15` image were removed. No cloud or shared database was touched.
- Next: resolve actual target schema/history and off-host backup/forward-fix
  ownership after the hosting target is approved; finish device UAT, signed
  release artifact, and legal, clinical, hosting, and operations approvals.
  Production remains **NO-GO**.

### Synthetic backup/restore and migration-history replay — 2026-10-26

- Built the backend artifact from current source with Maven/JDK 17; package
  succeeded with tests skipped. Applied the current migration set to a fresh
  PostgreSQL 16.15 database and seeded only synthetic user/profile/thread/
  booking rows.
- Created a custom-format `pg_dump` archive in container tmpfs, restored it to a
  second empty database, and verified matching counts: 2 users, 1 profile,
  1 consultation thread, and 1 booking. The archive was about 175 KB.
- Compared source and restored Flyway history: all **42 applied entries** and
  checksums matched. The migration-only runner validated all 44 migration files
  and reported the restored schema up to date.
- This run used no Docker volumes. Its baseline was 51 volumes, four
  pre-existing exited containers, and four networks. The
  `codex-agent-ci-20261026` volume already existed and was left untouched. All
  baseline inventories matched after cleanup; temporary containers, network,
  and `postgres:16.15` image were removed.
- This confirms local synthetic archive/restore and Flyway-history integrity
  only. Actual target schema/history, off-host backup, scheduled retention,
  measured service RPO/RTO, and forward-fix/production recovery remain open.

### Local source checkpoint — 2026-10-23

The last complete backend Maven regression on 2026-10-23 passed **1,027 tests,
0 failures, 0 errors, 3 skipped**, before the final migration-only readiness
override. The updated focused runner suite passed **4/4**. A clean-container
whole-suite replay stalled while Maven read remote dependency metadata and
produced no test result; its exact container/image were removed. The RN
source/build gate passed Prettier, TypeScript, ESLint, accessibility audit
(134 Pressable / 28 TextInput), 23-route inventory, Jest **35 suites / 146
tests**, Metro Android bundle, Android `lintDebug`, and `assembleDebug`. AI
service tests passed **55/55** and release-contract Python tests **16/16**;
`git diff --check` was clean at the previous checkpoint; rerun after this doc
update.

The backend Docker image also built successfully as a local validation image.
`apps/backend/.dockerignore` now explicitly excludes `pgdata/`; the build
context fell to 90.22 KB. The image ran as UID/GID 65532 when inspected, then
the exact temporary image was removed. Existing PostgreSQL files and Docker
volumes were left untouched. No Compose stack was started.

At this 2026-10-23 checkpoint, no device was attached during the ADB check.
Device UAT, large-text/TalkBack, and visual acceptance remained open then. The
local Bicep CLI,
Gitleaks, and Actionlint were unavailable; Bicep compile evidence remains the
historical 2026-10-16 run, and no hosted green run was available yet.
V42/V43 were rehearsed only against the isolated synthetic PostgreSQL 16
databases described above; no shared/staging/production schema was inspected or
changed. No current production/RN source changes were committed or pushed, and
no deployment or `what-if` was run.

Implemented in this source phase: independent-doctor approval validity/audit
rules, expiry/suspension handling, consultation/profile access rechecks, stale
socket/outbound-delivery filtering, patient read-only history after provider
ineligibility, newest-first history pagination, and a migration-only entrypoint
requiring separate PostgreSQL credentials and an operator confirmation flag.
Production API startup also hard-forces Flyway, AI chat, and OCR off regardless
of environment overrides; AI/OCR default-off behavior is tested in the Python
service too. Active CI includes backend, AI, Bicep, RN, Android, and secret-scan
jobs, but had not run on GitHub for this worktree at this checkpoint.

The separate OCR-doc push is on remote `main` at commit
`85ce22cdbfd9550a1be128289cf02b1cfc0fbb1d`. This local `main` remains at
`37cc620c5f6058ca213fafbd8b27f9981bc440f7`; it is 3 commits ahead and 8
behind `origin/main` after the fetch. Do not merge, reset, or rebase until the
dirty source changes have been reviewed and the owner chooses how to reconcile
branches.

At this checkpoint, remaining blockers were migration-history reconciliation
and backup/recovery rehearsal; RN device UAT; hosted CI and independent
security/release review; approved operator, legal and clinical controls;
hosting region/topology and recurring budget; and named human release
GO/NO-GO. The current checkpoint above records which repository gates have since
changed. Real data, public launch, cloud provisioning, and production migration
remain NO-GO.

### Authoritative continuation checkpoint — 2026-10-02

Continue device-free source/test/documentation work without repeating the
already accepted Google online/cancel, session-expiry, P0 screenshot, camera
cancel or hardware-Back cases. The RN source/build gate is green at 84/84 tests
across 22 suites plus Metro, Android lint and debug build; full backend
regression is green at 979 tests with 3 skips. Do not redesign the UI: Android
legacy and `RN_V2_BASELINE/` remain authoritative.

The 2026-10-02 device session installed/launched the current APK and recorded
three cold-start runs: 411 ms minimum, 424 ms median and 507 ms maximum. Docker
Engine was recovered for the session and the local backend was healthy. Synthetic
DOCTOR and ADMIN role isolation plus logout passed. Google offline reached the
native Google account chooser rather than returning an app-level offline error;
the chooser was canceled without selecting a real account. Chat open/back/reopen
cleanup passed, but realtime reconnect was not reachable because the seeded room
was not an online consultation. The approved DOCTOR fixture could not reach
pending eKYC picker/upload/admin approval, and no large synthetic page existed
for device performance. Keep the Google-offline, realtime reconnect, pending
eKYC and large-list evidence gates open. Production/cloud deployment remains
deferred.

During the same connected-device session, the capture helper stored the
phase-closure manifest in ignored `RN_RUNTIME_EVIDENCE/`: Login/provider states,
USER Home/notifications/messages/chat cleanup, DOCTOR root/profile/approved
verification and ADMIN root/logout. The phone was left logged out with network
restored. Do not repeat this role/provider/navigation matrix on the next cable
connection. First finish the bounded local follow-up—duplicate-key fix plus
deterministic pending-eKYC, online-consultation and large-page fixtures—then use
one final device session only for those remaining closure checks.

Local follow-up completed after capture: Home member chips now use unique
instance keys even when two fixture members share a name; Messages no longer
opens consultation for `OFFLINE_CLINIC` or `PENDING` bookings; and the eKYC
entrypoint/routing now matches legacy by exposing the applicant flow to USER,
not DOCTOR. Google Sign-In now performs a short backend and Google connectivity
preflight before opening the native provider, so offline handling is app-level
and testable even with ADB reverse active. The full RN source gate is green at
84/84 tests across 22 suites, Metro, lint, Android lint and debug assemble. The
RN-local compose override now
prepares a newest online consultation and 120 synthetic notifications for the
single final device session.

### Authoritative checkpoint — 2026-09-23

The active source HEAD is `37dcd4f9`; the working tree is not clean. Preserve
the pre-existing Google OAuth changes in `GoogleAuthClient.kt` and
`application.yml`. This turn changed local recovery tooling, isolated QA
configuration, RN planning documents, RN-1 foundation and the first Login
vertical slice. No legacy
Android/backend source was changed by the RN batch.

Docker Desktop 4.90.0 repeatedly fails with error 1920 while renaming its
AF_UNIX `.sock` entries. A normal Desktop stop/start reproduced the fault;
opening successfully once was not sufficient evidence of a permanent fix.
Two defects in the existing logon repair were confirmed: PowerShell 5 treated
the failed native `docker info` stderr as terminating, and the old repair only
looked for `.sock.stale` even though the failed rename left `.sock` unchanged.

`scripts/Start-MediCareDocker.ps1` now performs a bounded health probe, verifies
Docker process paths and known IPC entries, serializes recovery attempts and
quarantines the two IPC parent directories before restarting Desktop. It never
deletes VHDX, volumes or settings. The existing external logon wrapper at
`D:\DoAn1\medicare-docker-startup-repair.ps1` delegates to it. The task
`MediCare Docker Runtime Repair` now returns 0 on manual invocation; its
previous 2026-09-21 logon result was 1. This is local self-recovery, not an
upstream Docker fix. A real Windows reboot/logon acceptance remains pending.
During the 2026-09-22 retry, Docker recreated an allowlisted IPC parent during
the rename/check race; the recovery script initially aborted safely. The script
was then hardened to validate and preserve a recreated empty/allowlisted parent
without deleting or overwriting it. Direct cold recovery was then rerun and
returned `Docker Engine ready`; the local stack was started from the rebuilt
images and all four services became healthy. Auth smoke passed again and the
six synthetic accounts remained in the RN-local PostgreSQL volume. The
interrupted build session had already completed image export before it was
stopped; no source build artifact was added to Git.

RN-1 host preflight found PATH Java `1.8.0_401`; the installed JBR `17.0.14`
at `C:\Users\Hi\.jdks\jbr-17.0.14` is selected explicitly for Android/RN
builds. A portable Node `22.22.1` LTS was added under `D:\DoAn1\tooling` so
the system Node `25.6.1` is not used. RN `0.87.1` and CLI `20.2.0` were pinned;
the scaffold install, lint, Jest 1/1 and Android `assembleDebug` all passed.
After reconnect, the RN APK installed successfully, Metro reverse `8081`
worked and the Hermes/Fabric scaffold rendered without fatal/bundle-load
errors. RN-1 scaffold/build is underway. The token layer and typed local
health/auth API client are implemented; TypeScript, lint, Jest 3/3 and debug
build pass, and the physical-device Metro smoke remains valid. The Login
slice now persists sessions through Android Keystore (`react-native-keychain`)
and the API endpoint is build-time configurable without secrets. A host health
probe returns UP. The latest redacted auth smoke stopped at HTTP 401 because
the persistent synthetic PostgreSQL volume contains users seeded with an
earlier generated password; the current seeder does not replace passwords for
existing users. No volume reset was performed. At this historical checkpoint,
RN-1 still needed environment/device backend wiring and a clean synthetic auth
smoke; both were completed later and RN-1 closed on 2026-09-26.

In parallel, source-only RN-2 work has started: onboarding, Login, Register,
two-step Forgot Password, Keystore session persistence, patient profile setup
and single-flight refresh coordination are implemented and unit-tested. The
RN route now separates ADMIN from the patient/doctor shell, and the Profile
tab has a real profile summary plus backend/local logout path; this is a
partial role-routing implementation, not a completed permission guard. Google
flow, complete role guards, expiry UI and device evidence remain open. Metro
production bundling also passes after the latest role/profile batch.

The active Docker data root is now under `%LOCALAPPDATA%\Docker\wsl`, not the
old `D:\DockerData\DockerDesktopWSL` tree. The old approximately 29.5 GB D:
data disk remains untouched; do not assume current Engine can see its volumes.
No factory reset, uninstall, volume deletion or VHDX deletion was performed in
this turn. IPC quarantine directories remain recoverable on disk.

The RN fixture is isolated using ignored `.env.rn-local`, ignored
`.secrets/rn-local-metrics`, `scripts/Initialize-RnLocal.ps1` and the
`infra/compose/docker-compose.rn-local.yml` override. It uses `qa,prod`,
synthetic `@rn-local.example.test` accounts, separate `medicare_rn_local_*`
volumes, loopback-only host ports and disabled AI/OCR provider calls. Backend
and AI images built successfully. All four services became healthy and
`scripts/Test-RnLocal.ps1` passed health, anonymous denial and USER/DOCTOR/ADMIN
login/me/rotation/replay-wide revocation/fresh login/logout revocation. Six
synthetic accounts persisted through the first cold Desktop recovery. Image
build skipped tests; the separate release contract suite passed 15/15.
The new `scripts/Test-RnLocalFeatures.ps1` read-only smoke also passes patient
dashboard/family/notifications/profile-owned health paths/community/patient
booking, doctor booking and admin moderation list access without creating or
mutating records.

Read `RN_LOCAL_RUNBOOK.md` for commands. Direct cold recovery and post-recovery
stack/auth checks now pass. On 2026-09-23 the connected Xiaomi device
`ed2066d9` (`23013PC75G`, Android 13/API 33) was authorized, the APK launched
after a safe device reboot recovered the Keystore allocation issue, and
`adb reverse tcp:8080 tcp:8080` reached the healthy synthetic backend.
`RN_V2_BASELINE/` now contains the complete P0 patient capture set plus the
reachable community/messaging/form archive; `RN_V2_PARITY_BASELINE.md` records
the dimensions and gate result. RN-0 is closed. RN-1 foundation and the Login
vertical slice are implemented and build/test clean. Reconnect the device only
for the next visual/backend smoke: install the new APK, reverse ports 8080 and
8081, verify the login error/success states after the disposable fixture is
clean, then continue profile setup/session-expiry and Google auth. Do not
deploy cloud while the local-first RN goal is in progress.

Latest RN continuation on 2026-09-23: source-only role/profile work added
`AdminLandingScreen`, `ProfileScreen` and role-aware routing in `App.tsx`.
ADMIN no longer renders the patient five-tab shell; USER/DOCTOR retain it.
Profile logout calls the backend revoke endpoint when reachable and always
clears local Keystore credentials before returning to Login. Patient profile
setup now calls `/health-profiles` and updates the secure session state after
success. Prettier, ESLint, TypeScript, Jest 8/8, Metro production bundle and
`assembleDebug` pass. The native build requires protected Android SDK/NDK read
access on this host; a sandbox-only Gradle attempt fails inside
`NdkLocator`, while the approved host build succeeds. Session restore now
validates `/auth/me`, refreshes on 401 using the single-flight coordinator and
preserves the local session on temporary backend outage. The next source batch
is full role guards and P0 vertical slices. Google Sign-In source integration
also passes build/unit gates, but the RN package is `com.example.medicare.rn`
and needs its own Android OAuth client/SHA-1 registration before a real device
smoke; see `RN_LOCAL_RUNBOOK.md`. Physical device verification remains
deferred until the user reconnects the device.

The next RN-3 source batch added P0 API/screen slices for Family,
Notifications, Medication and Medical Profile. The Home notification bell opens
the notification center; the Family tab loads the current user's families and
selected members; the Home medication card opens today's medication logs and
supports check-in; Profile opens the current medical profile for read/edit/save;
Medication supports a bounded add/edit form wired to the backend frequency,
date and time-slot contract. Family supports create, join-by-code and received
invitation accept/reject actions. Notification taps route to Family, Medication
or Medical Profile. Authenticated 401 responses now invoke the single-flight
refresh coordinator, retry once with the new access token, and clear the local
session when refresh is rejected. Home now consumes `/dashboard/today` and
family detail data instead of hardcoded demo greeting, member list, metrics or
tasks. RN-4 source work has now started with the vaccination history/create/
administer slice; the Home vaccination card opens the new screen and its API
paths are covered by the RN client suite.
The API suite covers the new authenticated paths; the latest RN suite is 13/13
with lint, TypeScript and formatting clean, Metro release bundling and the
debug APK build passing. These are source/build gates only; Google console
registration, visual parity, fixture-backed data and device interaction are
still pending.

Latest RN-4 bounded source batch on 2026-09-23: `GrowthScreen` now loads typed
paginated growth records, exposes a bounded add-record form, and preserves
loading/error/empty states. The growth records/chart API contracts are typed;
Medical Profile opens Growth and notification references can route to it. The
existing vaccination slice remains wired from Home. The appointment slice now
wires Home's appointment card to a paginated appointment list, create form,
cancel/complete actions and notification routing. Prettier, ESLint,
TypeScript, Jest 13/13, Metro release bundling and Android `assembleDebug`
passed after this batch. This does not close RN-4: synthetic ownership/pagination
acceptance, consultation/realtime, Google/device smoke and
P0 visual parity remain open. No Docker volume reset or cloud deployment was
performed.

Continuation batch on 2026-09-23 added the bounded growth trend renderer and a
Doctor/Booking source slice. Profile opens role-aware booking: USER can load
doctors and patient requests, create or cancel a request; DOCTOR can load the
doctor queue and approve/reject requests. API paths use the existing paged v2
contracts and the source suite remains 13/13 with lint, TypeScript, Metro and
`assembleDebug` passing. The same batch adds HTTP consultation history/thread
provisioning and a native STOMP/WebSocket room with bounded reconnect and
unmount cleanup. Device runtime and ownership fixture evidence remain open.

The continuation also replaced the RN Community placeholder with a bounded
community slice: joined/discover group lists use `/communities/v2`, joining a
group uses the scoped join route, and joined groups support paginated posts,
create-post, like and paged post-comment actions with loading/error/empty
handling. Jest remains 13/13, lint and TypeScript pass, Metro bundling passes,
and `assembleDebug` passes. Group chat, moderation, OCR/native permissions and
device runtime evidence remain open.

The next RN-5 continuation replaced the Messages placeholder with a joined-group
chat slice. It loads paged history from `/communities/{groupId}/messages`, uses
the native STOMP topic `/topic/group/{groupId}` with bounded reconnect and
cleanup, and falls back to the REST send route when the socket is unavailable.
The GroupChatSocket contract test and API tests pass; the RN suite is now
14/14, lint and TypeScript pass, Metro bundling passes, and `assembleDebug`
passes. Device runtime, group-chat fixture/UAT, moderation, OCR and native
permission evidence remain open.

The following RN-5 continuation added Family Chat from the selected family
detail card. It loads `/families/{familyId}/messages`, subscribes to
`/topic/family/{familyId}`, sends to `/app/chat.sendMessage`, and cleans up with
bounded reconnect. FamilyChatSocket contract/API tests pass; the RN suite is
now 15/15, lint and TypeScript pass, Metro bundling passes, and `assembleDebug`
passes. Device runtime, fixture/UAT, moderation, OCR and native permission
evidence remain open.

The latest RN-5 moderation slice adds report actions for community posts,
post-comments and group-chat messages. Each action uses the existing backend
report contract and native reason selection; API coverage, lint and TypeScript
remain clean, the RN suite remains 15/15, Metro bundling passes, and
`assembleDebug` passes. Admin moderation UI, fixture/UAT, OCR, native
permissions and device runtime evidence remain open.

The latest bounded RN-5 continuation adds the OCR camera/gallery-to-review flow.
`OcrScreen` is reachable from the Medication screen, requests camera permission
only for the camera path, uses an Android-native FileProvider bridge plus Google
ML Kit to produce on-device raw text, then enforces the backend consent and
10,000-character limits before calling `/ocr/parse` with `X-Idempotency-Key`.
Parsed medication rows remain editable with frequency-review warnings and
item-level save retry state. The typed OCR client, API header support, native
package/manifest and contract test are included. Prettier, ESLint, TypeScript,
Jest 18/18 (including camera permission and gallery native-boundary tests),
Metro production bundle and `assembleDebug` pass. Physical-device
camera/gallery, permission-denied, lifecycle, fixture/UAT and end-to-end OCR
evidence remain open.

The same continuation adds the first RN Admin moderation vertical slice. The
ADMIN landing screen now opens a pending-report list from `/admin/reports/v2`;
each report can be dismissed or can delete the reported post, group comment or
group message through the existing role-protected routes. API contracts and
synthetic route coverage are included, and the source/build gates remain clean:
Prettier, ESLint, TypeScript, Jest 18/18, Metro production bundling, `lintDebug`
with 0 errors, and `assembleDebug` all pass. The lint warnings are limited to
existing AGP/RN/dependency deprecations. Admin fixture/UAT and device runtime
evidence remain open.

The notification parity batch now uses a typed, role-aware resolver for booking,
consultation, family, medication, group-chat and group-post references. Group
targets are passed into the corresponding RN tab so a notification opens the
same scoped group context as legacy; invalid scoped IDs are consumed without
opening an unrelated resource. Notification routing tests are included and the
RN suite was 21/21 before the guard batch; it is now 24/24. Device/UAT evidence
and the unimplemented RN eKYC upload
surface remain open.

Navigation root decisions are now centralized in a pure guard for onboarding,
login, profile setup, admin and authenticated roots. Role denial cases are
covered by the RN test suite; the latest suite is 24/24 after the guard and
notification-routing additions.

The RN-local auth fixture was repaired without resetting volumes. The QA seeder
now has an opt-in synthetic-password synchronization restricted to
`@rn-local.example.test`; the RN compose override enables it, the backend image
was rebuilt, and `scripts/Test-RnLocal.ps1` passed health, anonymous denial and
USER/DOCTOR/ADMIN login, identity, refresh rotation, replay-wide revocation,
fresh login and logout revocation. Real-domain accounts and primary volumes
are not targeted.

Antigravity 3.7 Flash medium supplied a bounded read-only CP0/CP1 checklist
audit. Accepted findings: P0 gate ordering and native toolchain compatibility.
Its suggestion about Google offline was qualified: Google login requires
provider connectivity; offline testing must verify a safe error, not a fake
success. The backend's existing refresh replay contract is HTTP 400 plus
revocation of all refresh sessions, so RN must implement single-flight refresh.

Latest continuation on 2026-09-23 completed the local source gate after adding
the RN Splash screen shown during session restoration. The full RN suite is
63/63 across 19 Jest suites; the static accessibility audit passed 110
Pressable and 23 TextInput controls; Prettier, TypeScript, ESLint, Metro, Android
`lintDebug` and `assembleDebug` all pass. `scripts/Test-RnLocal.ps1` also passed
backend health, anonymous denial and synthetic USER/DOCTOR/ADMIN login,
identity, refresh rotation, replay-wide revocation, fresh login and logout
revocation. The read-only `scripts/Test-RnLocalFeatures.ps1` smoke also passed
patient, doctor and admin feature-list access. The scoped secret scan and
`git diff --check` passed. No commit,
push, cloud deployment or Docker volume reset was performed.

The remaining next action is device-backed RN acceptance, not more source
scaffolding:
connect an authorized Android target, install the debug APK, reverse ports 8080
and 8081, then record auth/profile/session-expiry, role-routing, P0 visual and
native camera/picker evidence. `scripts/Capture-RnDeviceEvidence.ps1` is ready
to save one screenshot plus non-sensitive metadata for each manually prepared
state during that single connection. RN-1 is now closed; until a device is
connected, RN-2/RN-3/RN-5/RN-6 acceptance gates must remain open.
The ordered runtime matrix is recorded in `RN_DEVICE_UAT_CHECKLIST.md`.
The latest elevated ADB preflight still reports no devices attached, so no
device runtime or visual evidence is claimed.
Production deployment to Render/Neon/Upstash/Azure remains deferred.

### Historical verification below — not current runtime status

The current source HEAD is `f1ef67b1`. The distributed dependency verifier now
fails closed when Redis authentication returns an error containing `PONG`; its
positive/negative disposable smoke, Compose security contract, and 9 shell
syntax checks passed. Docker Engine 29.7.2 is currently healthy after the
runtime-directory repair, but Docker Desktop 4.90.0 can recreate stale socket
markers after a normal stop/start. With the owner decision for local-first
operation, the `MediCare Docker Runtime Repair` Scheduled Task is now
registered for user `Hi` at logon with highest available local privilege. It
checks engine health first, rotates only stale socket runtime directories when
needed, and starts Docker Desktop; it never touches MediCare volumes or
database data. A manual task run returned success and left the healthy engine
unchanged.
The Alertmanager delivery harness was also rerun after recovery and delivered
the synthetic alert successfully; its exact container and temporary receiver
files were removed.

The local backend regression was rerun after the local-first scope decision:
`apps/backend/mvnw.cmd test -DskipITs` passed 976 tests with zero
failures/errors and 3 existing skips. An Android rerun was blocked before
Gradle by the Codex sandbox's `Access is denied`; it is not a source/test
failure. The latest valid Android evidence remains 358/358 unit tests, lint
with 0 errors, and a passing debug assemble. Final APK/UAT verification should
be executed from the user's Android/Developer PowerShell when needed.

The Android unit gate was then rerun from that context with
`testDebugUnitTest --rerun-tasks`: XML reports aggregate to 358 tests with zero
failures, errors, or skips. The existing lint/debug-assemble pass remains valid
for the unchanged source; only non-blocking lint warnings remain.

After the latest Android API cleanup, the current source was rechecked again:
the full backend regression passed `976` tests with zero failures/errors and 3
existing skips; Android unit tests passed `358/358`, `lintDebug` passed with 0
errors, `assembleDebug` passed, and `assembleRelease` passed using a
synthetic one-day keystore created outside the repository. The release APK was
created locally and the synthetic signing fixture was removed immediately;
no real signing material was read or retained.

The local SDK contains `adb`, but no Android emulator binary was found and an
elevated `adb devices` check returned an empty device list. Manual device/UAT
execution is therefore not currently runnable in this workspace; this is an
environment gate, not an Android source failure. Android Studio itself is
installed, but the checked SDK has neither `emulator.exe` nor the command-line
`sdkmanager`, so installing an emulator requires an explicit environment setup
step.

The AI service contract suite was also rerun with the pinned requirements in a
temporary target outside the repository and passed 53/53. The target was
removed afterward; no provider credential or live provider call was used.

The local release/backup contracts were rerun with the bundled Python runtime:
`infra/release` passed 15/15 and `infra/backup` passed 12/12; all shell scripts
under `scripts/`, `infra/backup/`, and `infra/release/` passed `bash -n`.
These checks did not contact providers or perform a restore.

The same release/backup contract suites were rechecked on the current HEAD:
release `15/15`, backup `12/12`, and all 9 shell scripts passed syntax checks
using the installed Git Bash executable. The initial Windows `bash` command
resolved to a broken WSL shim; no source defect was involved.

The next planned phase is `Goal RN-V2`: a local-first React Native CLI +
TypeScript migration that preserves the current Android UI and behavior. The
RN checklist is recorded in `PROJECT_EXECUTION_CHECKLIST.md`, with the source
inspection evidence in `RN_V2_PARITY_BASELINE.md`. RN-0 has completed its
route, role, five-tab shell, API-family and design-token inventory; its gate
remains open only for P0 screenshots and final visual measurements on an
emulator or physical device. On 2026-09-20 no `adb`, emulator binary or
repository screenshot artifact was available, so this is an environment gate,
not a source failure. A follow-up after the operator connected a device still
found no `adb.exe` in the host tooling roots; do not infer that the device
itself is disconnected. No `apps/mobile-rn/` source has been created. Only
after RN-0 passes may that directory be created. At that historical checkpoint,
`apps/android-legacy` was considered the reference and rollback client; the
2026-10-16 owner decision supersedes that rollout assumption: RN-only V1, with
legacy Android reference-only. Cloud deployment was explicitly deferred.
ADB now recognizes device `ed2066d9` (`23013PC75G`), but Android rejected the
debug APK with `INSTALL_FAILED_USER_RESTRICTED`; the device owner must approve
USB installation before P0 screenshot capture can proceed.

The monitoring-secret validator also passed with three synthetic files and a
loopback HTTPS webhook URL; the temporary fixture directory was removed and no
real secret file was read.

A Docker-enabled local context also reran both distributed config-only
preflights successfully: dependency and release Compose merges passed with
synthetic values. No service started, image was pulled, migration ran, provider
was contacted, or synthetic secret value was printed; temporary fixture
material was removed.

The active Android booking/community client audit found no runtime calls to the
unbounded legacy list routes; only unused Retrofit declarations remained. They
were removed with their test-double overrides in local commit `9371a8a0`.
The orphaned `feature.social` `/groups` and `/posts` contract was deliberately
left pending owner decision. Android verification after the cleanup passed
358/358 unit tests, lint with 0 errors, and `assembleDebug`.

A follow-up audit removed the remaining same-route group-comment helper that
omitted `page/size`; the active `CommunityApi` now exposes only the paged
comment declaration. Local commit `7229e5f1` contains this cleanup and the
full Android gate passed again: 358/358 tests, lint with 0 errors, and
`assembleDebug`.

The local Android legacy-contract cleanup then removed unused Retrofit
declarations for growth records/chart, vaccination, appointments, admin eKYC,
admin audit/reports, and family list/invitation legacy routes. The domain
repository methods remain intact and continue to load through the paged v2
contracts. Growth cleanup is in commit `a4b7b845`; the admin/family/eKYC batch
is in commit `1e17f83f`. The current Android gate passed `358/358` unit tests
with zero failures/errors/skips, `lintDebug` passed with 0 errors, and
`assembleDebug` passed. The orphaned `feature.social` declarations remain
retained for source compatibility and are now covered by the deprecated
`SocialApi` decision recorded below.

The owner-safe decision for the orphaned SocialApi was applied locally in
commit `b96029ae`: the interface is retained for source compatibility but
marked deprecated with guidance to use `feature.community`. No route, screen,
DI, or runtime behavior was changed. The full Android gate after this change
passed `358/358`, lint with 0 errors, and `assembleDebug`.

The release artifact was rebuilt on `b96029ae` with the same synthetic
one-day signing fixture: `assembleRelease` passed and produced the local APK;
the fixture was removed after the build.

The three internal legacy SocialApi consumers now explicitly suppress the
intentional deprecation warning in commit `f1ef67b1`; new callers still see
the deprecation guidance. The current Android gate remains green at 358/358
unit tests, lint with 0 errors, and `assembleDebug`.

For the active local-first scope, the automated acceptance gates are now
current: Docker Engine 29.7.2 is healthy and the disposable Alpine smoke
returned `docker-smoke-ok`; the disposable MediCare topology evidence above
already covers PostgreSQL/Redis/AI/Backend/Caddy health, actuator 200, Redis
PONG, and Flyway V40; and the current Android source passed 358/358 unit
tests, `lintDebug` with 0 errors, and `assembleDebug`. The remaining local
work is manual device/UAT and report capture, plus the owner decision for the
orphaned `feature.social` SocialApi contract. Cloud inputs and provider-backed
gates remain deferred until the operator explicitly starts the production
phase.

PLAN-S1-01 is verified through the isolated PostgreSQL 16.13
`FamilyProfileAuthorizationIntegrationTest` run (9/9), including the bounded
concurrent membership-removal scenario. PLAN-S1-02 auth/session coverage is
expanded and its focused suite passes 51/51; PostgreSQL concurrency passes
4/4 and PostgreSQL pagination/query-budget passes 9/9. The authenticated
medication/cabinet runtime slice is now covered: after fixing the explicit
`status` request-parameter binding in commit `8ce5c920`, the real PostgreSQL/
Redis image returned 200 for both cabinet list routes and preserved page
metadata; focused cabinet tests pass 30/30 and the latest clean full backend
regression reports 929/929 with zero failures/errors/skips. The temporary
diagnostic-only exception-log line used during the cabinet investigation was
reverted and is not in the current source.
The medication/cabinet, community/group, and booking/consultation runtime
slices are now covered on disposable PostgreSQL/Redis fixtures. The community
batch passed moderation and cleanup transitions; booking passed create/
duplicate replay, correct-doctor approval, future scheduling, consultation
thread provisioning/replay, and paged inbox reads. The no-body cancel 500 was
reproduced as a harness media-type error and is now mapped to the existing 400
client-payload contract; JSON-empty cancel remains 200/idempotent. Current
source full backend regression passed 929/929 with zero failures, errors, or
skips, and all disposable domain resources were removed.

A further disposable HTTP batch covered the remaining health-domain slice:
vaccination create/schedule/administer plus completed-dose replay rejection,
growth same-day upsert with exactly one paged record, and appointment create/
update/cancel with idempotent cancel replay and upcoming exclusion. A second
synthetic user was denied the primary user's profile with HTTP 403. This adds
runtime evidence for vaccination/growth/appointment ownership and terminal
transitions; no production source changed and the fixture was fully removed.

PLAN-S1-03 now has bounded local HTTP smoke evidence: 50/50 concurrent 200s
for the main v2 reads with p95 below 45 ms on the disposable QA fixture, plus
legacy list samples below 18 ms. This is not representative staging/production
load evidence because the QA dataset is sparse. Unmapped legacy social routes
now fail with safe 404 responses instead of 500; the old Android social module
still references `/groups` and `/posts` while the active backend/client
community module uses `/communities`.

A representative article-feed fixture was also run with 205 synthetic articles:
the v2 page reported 7 pages and the final page 25 records; 50/50 concurrent
v2 requests returned 200 with p95 121.44 ms, while the legacy list returned
200 with p95 165.06 ms. This remains local topology evidence, not a staging
soak or production SLO sign-off.

The follow-up PostgreSQL mapping audit found the same OID risk on the remaining
TEXT-backed strings. Commit `076ca85e` removes `@Lob` from 9 fields across 6
entities while retaining explicit `TEXT` column definitions, and adds a
reflection contract regression. Focused mapping/article/community coverage
passed 22/22; the latest full backend regression passed 966/966 with zero
failures or errors and 3 existing skips. Rebuilt disposable PostgreSQL load
verification returned 205 article rows across 7 pages, 50/50 v2 HTTP 200
responses at p95 74.02 ms, and 10/10 legacy HTTP 200 responses at p95 139.34
ms. Exact disposable resources and synthetic token material were removed.
The full backend source inventory now finds no remaining `@Lob` mapping. This
remains local representative-data evidence; staging/production SLO and
release-owner sign-off remain open.

A matching representative community/booking fixture then contained 208
community rows and 211 patient-booking rows, including 205 synthetic rows per
domain. With throttle 10, 50/50 concurrent requests returned HTTP 200 for each
v2 endpoint; p95 was 68.37 ms for `/communities/v2` and 61.34 ms for
`/bookings/patient/v2`. Legacy `/communities` measured 88.27 ms p95 and
`/bookings/patient` 76.74 ms p95, also 50/50 HTTP 200. The exact disposable
containers, network, and harness were removed. This strengthens local
representative-data evidence but does not replace approved staging/production
soak or SLO sign-off.

The Android release-adjacent gate was rechecked: `testDebugUnitTest` 335/335,
`lintDebug` 0 errors with 54 non-blocking warnings, `assembleDebug` passed,
and `assembleRelease` passed with R8 using an HTTPS URL held only in process
memory. Release Gradle configuration now requires process-only keystore/alias
inputs and fails closed when signing material is absent. A synthetic JKS test
keystore produced an APK verified by `apksigner` with APK v2 and one signer;
the keystore and APK were not retained. Production signing custody, approved
certificate verification, and device/UAT evidence remain open.

Release infrastructure contracts were also rechecked: base Compose renders,
release override fails closed without immutable rollback digests, and the five
infra contract suites pass 16/16. This is contract evidence only; no external
backup/restore, signed-artifact custody, or production-like staging operation
was executed.

The local Alertmanager delivery gate was also executed with a synthetic webhook:
Alertmanager `v0.27.0` accepted a synthetic alert and delivered a payload whose
`alertname` matched the fixture. The disposable container and receiver were
removed. This closes only the local delivery path; secret rotation, approved
destination and retention, production delivery/recovery, and owner sign-off
remain external gates.

The production backup/restore scripts were then exercised against an isolated
PostgreSQL 16/container-volume fixture with synthetic markers and the official
age binary. Encrypted primary and secondary archives were created, database and
media were mutated, restore recovered both markers, and the script emitted
SUCCESS within the configured RPO/RTO budgets. The separate-device guard also
failed closed on the same Windows filesystem. This closes only the disposable
script/format/restore rehearsal; an approved off-host different-device copy,
scheduled run, and representative production restore are still required.

A fresh reachability audit confirmed that the active Android `MainScreen` and
`Navigation` use `feature.community`; the older `feature.social` module is
still compiled/tested but has no active navigation reference and still calls
unmapped `/groups` and `/posts` routes. Retrofit wiring registers 15 of 16
declared API interfaces; `SocialApi` is the only unregistered one. No
compatibility alias or migration was added. Keep this as an S1-03 product
compatibility/deprecation decision until an owner selects the supported
contract.

The current decision log independently confirms that existing APIs must be
preserved unless a versioned change is explicitly approved. Therefore the
unmapped `/groups` and `/posts` contract cannot be aliased or migrated by
assumption; an owner decision is required before this S1-03 gate can change.

The bounded auth batch was attempted through Antigravity with source paths only
(no `.env`, token, credential, private key, or user data). The CLI stopped before
the batch because its OAuth session is not authenticated. A GPT-5.6 Luna medium
read-only fallback completed CP0/CP1; Codex accepted the JWT/type validation,
refresh rotation and replay revocation, Redis fail-closed, and Android
concurrent-401 findings. Local backend auth/security focused tests passed 80/80.
The fallback correctly left family/profile ownership, SecureSessionManager CAS,
end-to-end concurrent refresh, and Android interceptor path-matrix coverage as
UNKNOWN/DEFERRED because those files or evidence were outside the bounded
packet. No auth source patch was accepted.

A disposable HTTP runtime batch then verified the auth envelope and legacy
route contracts: synthetic register/me/login returned 201/200/200, refresh
rotation issued a new refresh token, logout consumed it, logout replay and
pre-rotation refresh replay returned 400, and legacy `/articles`,
`/communities`, and `/bookings/patient` returned 200. Unmapped legacy social
`/groups` and `/posts/**` returned safe 404s. The first attempt exposed only a
harness ordering issue because replay correctly revokes all sessions; the
corrected rerun passed all checks. Exact disposable resources and the harness
were removed; no production source changed.

The Android client gap from the bounded auth audit is now covered locally:
`AuthInterceptor` keeps the active-family header policy in an `internal` pure
function, and `AuthInterceptorTest` covers all excluded public/auth/admin/media
routes plus representative family-scoped routes. Full Android
`testDebugUnitTest` passed 337/337 with zero failures/errors/skips; `lintDebug`
and `assembleDebug` passed. Commit `7d1f6368` contains only this source/test
batch. Runtime device/UAT and SecureSessionManager persistence evidence remain
separate gates.

The release signing review found that the current Gradle configuration-cache
report records the signing env inputs during configuration. The tracked Android
Gradle properties now disable configuration cache by default; do not override
this with `--configuration-cache` for a signed release. With a synthetic JKS
outside the repository and explicit `--no-configuration-cache`, `assembleRelease`
passed 54/54 tasks and `apksigner` verified APK v2 with one signer. The follow-up
Android run passed `testDebugUnitTest` 335/335, `lintDebug`, and `assembleDebug`.
Synthetic keystore/APK and cache/report artifacts were removed; no secret value
was printed or retained by the verification batch.

The current-host gate audit found no `.env.staging`, no rollback image/schema
inputs, and no `BACKUP_SECONDARY_ROOT`. The Android SDK contains `adb.exe`, but
`adb devices` reports zero online devices; `emulator.exe` and AVDs are absent.
The metrics secret file was identified by filename only and was not read.
These are external-state prerequisites for staging load/rollback, approved
off-host backup scheduling/restore, and device/UAT; do not fabricate evidence
until an operator supplies the approved topology/artifact/device.

The local Alertmanager delivery gate is now also verified: the disposable
Alertmanager `v0.27.0` accepted a synthetic alert and delivered it to a
loopback-only receiver. The exact test container and temporary files were
removed, and the portable harness changes are committed as `0b69eb10` and
`49826090` (portable routing plus fail-fast readiness diagnostics).

A bounded PLAN-S1-03 consultation-message query-budget test was then added in
commit `1e7ade8e`. It populated 205 synthetic messages and exercised the
authenticated v2 page service at size 200; H2 returned 200/205/two pages with
exactly four SQL statements (user, thread, content, count) and no per-row
sender queries. Focused coverage passed `1/1`, and the full backend regression
passed `972` tests with zero failures/errors and 3 skips. This strengthens local
query-budget evidence only; PostgreSQL/staging latency, concurrency, approved
SLO, and legacy-route rollout remain external gates.

The bounded booking follow-up in commit `c681cbdd` added
`PatientBookingPagePerformanceIntegrationTest`. With 205 synthetic bookings,
the authenticated `/bookings/patient/v2` service returned 200/205/two pages
using exactly four SQL statements (user, booking content/count, batched doctor
verification); response mapping preserved the health-profile name without
per-row queries. Focused coverage passed `1/1`, and the full backend regression
passed `973` tests with zero failures/errors and 3 skips. This is still local
query-budget evidence; PostgreSQL/staging latency, concurrency, approved SLO,
and legacy-route rollout remain external gates.

The consultation-inbox follow-up in commit `13a74aa4` added
`ConsultationInboxPagePerformanceIntegrationTest`. It populated 205 synthetic
threads/bookings and exercised the authenticated `/bookings/consultation-inbox/v2`
page at size 200; H2 returned 200/205/two pages with exactly four SQL
statements (user, thread content/count, batched latest bookings) and no
per-thread mapping queries. Focused coverage passed `1/1`, and the full backend
regression passed `974` tests with zero failures/errors and 3 skips. This is
local query-budget evidence only; PostgreSQL/staging latency, concurrency,
approved SLO, and legacy-route rollout remain external gates.

The available-doctor follow-up in commit `16eb09b8` added
`AvailableDoctorPagePerformanceIntegrationTest`. It populated 205 synthetic
approved active doctors and exercised the available-doctors page service at
size 200; H2 returned 200/205/two pages with exactly two SQL statements (the
user entity-graph content query and count), preserving specialty without
per-row user queries. Focused coverage passed `1/1`, and the full backend
regression passed `975` tests with zero failures/errors and 3 skips. This is
local query-budget evidence only; PostgreSQL/staging latency, concurrency,
approved SLO, and legacy-route rollout remain external gates.

The doctor-booking follow-up in commit `fdc95e14` added
`DoctorBookingPagePerformanceIntegrationTest`. It populated 205 synthetic
completed bookings for an approved doctor and exercised the authenticated
`/bookings/doctor/v2` page at size 200; H2 returned 200/205/two pages with at
most five SQL statements (user lookup, approval guard, booking content/count,
and batched doctor verification), preserving specialty and health-profile
name without per-row queries. Focused coverage passed `1/1`, and the full
backend regression passed `976` tests with zero failures/errors and 3 skips.
This is local query-budget evidence only; PostgreSQL/staging latency,
concurrency, approved SLO, and legacy-route rollout remain external gates.

The Android release-adjacent gate was rechecked from the current source after
the backend stabilization batch: `testDebugUnitTest` passed `358/358` with
zero failures/errors/skips, `lintDebug` reported zero errors and 54 warnings,
and `assembleDebug` completed successfully. No Android source change was made
by this recheck; device/UAT, signed release custody, and runtime staging
evidence remain external gates.

The AI service contract gate was also rechecked from the current source: the
complete unittest suite passed `53/53` using the pinned
`apps/ai/requirements.txt` dependencies in an exact temporary target outside
the repository. No provider credential or secret was used, and the temporary
target was removed afterward. Live provider, container-runtime, and deployment
evidence remain external release gates.

The optional follow-up Prometheus `promtool` recheck was not run in the latest
session: Docker Engine was unavailable (`com.docker.service` remained stopped)
after a non-destructive Docker Desktop relaunch attempt, and no host
`promtool` binary was installed. This does not invalidate the earlier
Prometheus rule/runtime evidence recorded below; retry only when Docker is
healthy, and do not reset or prune Docker data merely for this optional
recheck.

The next actionable batch is therefore the operator-owned S1-03/S2-01/S2-02/
S2-04 packet below; local evidence cannot replace approved staging topology,
off-host backup custody, immutable release references, current secret rotation,
retention, or device/UAT inputs.

The current HEAD then passed the full backend regression with `967` tests,
zero failures/errors, and `3` skipped using `-DskipITs`. This is a clean source
regression checkpoint only; it does not promote any external release gate.

The Android auth/session regression was rerun with the elevated Gradle launcher
policy and completed successfully: `337` tests, zero failures/errors/skips.
This revalidates the current `SecureSessionManager`,
`TokenRefreshCoordinator`, and `AuthInterceptor` contracts; device/UAT remains
external.

The follow-up auth header boundary hardening changed `AuthInterceptor` exclusions
from raw prefix matching to complete path-segment matching. Four near-miss path
regressions were added; `testDebugUnitTest` passed `338/338`, `lintDebug` and
`assembleDebug` passed, and commit `ccb9bf2b` contains only this source/test
batch. Existing public exclusions and active family-scoped routes are preserved.

The next auth hardening batch added a shared `hasUsableTokens()` invariant and
rejects blank access/refresh tokens in login, Google login, and register before
session persistence. Focused coverage passed, then full Android
`testDebugUnitTest` passed `339/339`; `lintDebug` and `assembleDebug` passed.
Commit `5d18a251` contains only this auth source/test batch, and no token values
were logged or recorded.

The follow-up local compatibility audit confirmed that the active Android
navigation reaches `feature.community`, whose Retrofit contract uses
`/communities`. The older `feature.social` module remains compiled/tested but
has no active navigation or DI wiring; its sole `SocialApi` interface still
references `/groups` and `/posts`. The backend intentionally exposes neither
legacy feed contract, and unmapped legacy probes remain safe 404s. No alias or
migration was added; keep the route choice as an owner-approved S1-03
compatibility/deprecation gate.

The backend auth response boundary now applies the same fail-closed token
invariant: `AuthServiceImpl.buildAuthResponse` rejects null/blank access or
refresh tokens before profile lookup or response construction. The focused
auth/security suite passed 58/58 and the full backend regression passed 969
tests with zero failures/errors and 3 skipped. No token values were logged.

An independent bounded PLAN-S1-03 audit confirmed that legacy community group,
booking, consultation-inbox, and consultation-message list routes still
materialize full authorized lists; their `/v2` equivalents are database-paged.
Codex did not add a silent top-N cap because that would hide authorized records
and violate the current compatibility rule. The remaining fix requires an
owner-approved rollout/deprecation or explicitly versioned limit contract,
followed by representative staging evidence.

The active Android `feature.community` group directory now uses the existing
paginated `/communities/v2/my` and `/communities/v2/discover` contracts. It
requests 30 records per page, appends near the end of each list with group-ID
deduplication, and resets pagination on refresh/search. Full Android
focused directory tests passed `3/3`, and full Android `testDebugUnitTest`
passed `340/340` with zero failures/errors/skips;
`lintDebug` reported 0 errors and 54 non-blocking warnings; `assembleDebug`
passed. Commit `48552066` contains only this source/test batch. The backend
legacy routes remain available for compatibility and still require the owner
decision and representative staging evidence described below.

The active Android booking/consultation client now consumes the existing paged
contracts for available doctors, patient bookings, doctor bookings, consultation
inbox, and consultation messages. Repository list ports fetch every page until
`last=true` with guards for malformed pagination; the inbox UI loads additional
pages as the grouped list is scrolled. Focused pagination tests passed `5/5`
for `BookingRepositoryPaginationTest` and `1/1` for
`ConsultationInboxViewModelTest`; full Android `testDebugUnitTest` passed
`346/346` with zero failures/errors/skips, `lintDebug` reported 0 errors and 54
non-blocking warnings, and `assembleDebug` passed. Commit `831f92fc` contains
this bounded source/test batch. Legacy Retrofit declarations remain for
compatibility only; no active repository call uses the unbounded legacy list
methods.

The active Android admin group-discovery flow and community compatibility
wrappers now also use the existing paged `/communities/v2/discover` and
`/communities/v2/my` contracts. They consume every page until `last=true` and
fail closed on malformed pagination. The community repository pagination and
admin regression tests passed; the latest full Android `testDebugUnitTest`
passed `347/347` with zero failures/errors/skips, `lintDebug` reported 0 errors
and 54 non-blocking warnings, and `assembleDebug` passed. Commit `a1648e7`
contains this bounded batch. Legacy Retrofit declarations remain only for
compatibility; no active repository call uses the unbounded group-list methods.

The active Android doctor/admin group-request wrappers now use the existing
`/group-requests/v2/mine` and `/admin/group-requests/v2` contracts, consume
every page until `last=true`, and preserve the existing list/UI contract.
Focused admin/community regression tests passed; the latest full Android
`testDebugUnitTest` passed `347/347` with zero failures/errors/skips,
`lintDebug` reported 0 errors and 54 non-blocking warnings, and `assembleDebug`
passed. Commit `ddfcf61b` contains this bounded batch. Legacy Retrofit
declarations remain for compatibility only; active Android repository calls no
longer use the unbounded group-request methods.

The active Android community content wrappers now consume paged responses for
group posts, pending/my posts, articles, article comments, group-post comments,
and group members until `last=true`, with focused coverage for multi-page
ordering. The latest full Android `testDebugUnitTest` passed `350/350` with zero
failures/errors/skips, `lintDebug` reported 0 errors and 54 non-blocking
warnings, and `assembleDebug` passed. Commit `beec7928` contains this bounded
batch. Legacy declarations remain only for compatibility; governance audit
logs are still unpaged because the backend has no v2 contract, so that owner
decision and representative staging evidence remain open under PLAN-S1-03.

The Android vaccination history flow now consumes all pages from the existing
`/health-profiles/{id}/vaccinations/v2` contract instead of only page 0. The
loader preserves record order, stops stale profile requests, and fails closed
on malformed page metadata. Focused vaccination coverage passed `15/15`, and
the latest full Android `testDebugUnitTest` passed `352/352` with zero
failures/errors/skips; `lintDebug` reported 0 errors and 54 non-blocking
warnings, and `assembleDebug` passed. Commit `67fea3e3` contains this bounded
batch. Remaining client v2 rollouts and representative staging evidence stay
active Android scope is complete; representative staging evidence and external
owner gates stay open under PLAN-S1-03.

The active Android appointment flow now consumes all pages from
`/health-profiles/{id}/appointments/v2` before splitting records into upcoming
and history sections. The existing sorting, profile filtering, stale-request
handling, and mutation flows remain unchanged. Focused appointment coverage
passed, and the latest full Android `testDebugUnitTest` passed `353/353` with
zero failures/errors/skips; `lintDebug` reported 0 errors and 54 non-blocking
warnings, and `assembleDebug` passed. Commit `be0ececd` contains this bounded
batch. Active Android v2 read rollouts are complete for this scope;
representative staging evidence and external owner gates stay open under
PLAN-S1-03.

The active Android medicine-cabinet loader now consumes all records from
`/cabinets/{id}/medicines/v2` with the `all` status instead of relying on the
unbounded aggregate medicine list. The existing cabinet state, UI filters,
and mutation flows remain unchanged. Focused medical coverage passed, and the
latest full Android `testDebugUnitTest` passed `354/354` with zero
failures/errors/skips; `lintDebug` reported 0 errors and 54 non-blocking
warnings, and `assembleDebug` passed. Commit `de29dfc5` contains this bounded
batch. Remaining client v2 rollouts and representative staging evidence stay
open under PLAN-S1-03.

The active Android family invitation repository now consumes all pages from
`/invitations/received/v2` and `/invitations/sent/v2`, preserving the existing
`Result<List<FamilyInvitationItem>>` contract used by the UI. Concrete
repository pagination coverage and family/dashboard regressions passed; the
latest full Android `testDebugUnitTest` passed `355/355` with zero
failures/errors/skips, `lintDebug` reported 0 errors and 54 non-blocking
warnings, and `assembleDebug` passed. Commit `7db13469` contains this bounded
batch. Remaining client v2 rollouts and representative staging evidence stay
open under PLAN-S1-03.

The active Android multi-family selector now consumes all pages from
`/families/my-list/v2`, preserving family ID validation and the existing
`Result<List<FamilySummary>>` contract. Concrete repository and dashboard
regressions passed; the latest full Android `testDebugUnitTest` passed `355/355`
with zero failures/errors/skips, `lintDebug` reported 0 errors and 54
non-blocking warnings, and `assembleDebug` passed. Commit `fdffb42b` contains
this bounded batch. Remaining client v2 rollouts and representative staging
evidence stay open under PLAN-S1-03.

The Android profile growth flow now consumes all pages for growth records and
the `/growth-chart/v2` contract before updating the existing medical-profile
state. Record/chart ordering, stale-request handling, and safe error mapping
remain unchanged. Focused profile/growth coverage passed; the latest full
Android `testDebugUnitTest` passed `356/356` with zero failures/errors/skips,
`lintDebug` reported 0 errors and 54 non-blocking warnings, and `assembleDebug`
passed. Commit `8729657b` contains this bounded batch. Remaining client v2
rollouts and representative staging evidence stay open under PLAN-S1-03.

The active Android admin moderation-report flow now consumes the existing
`/admin/reports/v2` metadata contract through `AdminRepository` and
`AdminReportPagingSource`, using `last=true` for page termination while
preserving the existing report-list UI contract. Focused admin suites passed;
the latest full Android `testDebugUnitTest` passed `356/356` with zero
failures/errors/skips, `lintDebug` reported 0 errors and 54 non-blocking
warnings, and `assembleDebug` passed. Commit `6f08ce6c` contains this bounded
batch. Remaining client v2 rollouts and representative staging evidence stay
open under PLAN-S1-03.

The active Android admin user-management audit-log flow now consumes all pages
from `/admin/user-audit-logs/v2` through a bounded repository adapter while
preserving the existing `List<AdminUserAuditLogItem>` UI contract. Focused
admin coverage verified multi-page ordering; the latest full Android
`testDebugUnitTest` passed `357/357` with zero failures/errors/skips,
`lintDebug` reported 0 errors and 54 non-blocking warnings, and `assembleDebug`
passed. Commit `1ec782fa` contains this bounded batch. Remaining client v2
rollouts for the active Android scope are complete; representative staging
evidence and external owner gates stay open under PLAN-S1-03.

The active Android admin eKYC flow now consumes all pages from
`/admin/doctor-verifications/pending/v2` and `/admin/doctor-verifications/doctors/v2`
through a bounded repository adapter, preserving the existing list contracts
and approval/rejection/revoke flows. Focused eKYC/admin coverage verified
multi-page pending ordering; the latest full Android `testDebugUnitTest` passed
`358/358` with zero failures/errors/skips, `lintDebug` reported 0 errors and 54
non-blocking warnings, and `assembleDebug` passed. Commit `988b5a3d` contains
this bounded batch. Active Android v2 read rollouts are complete for this
scope; representative staging evidence and external owner gates stay open
under PLAN-S1-03.

The next executable step is therefore the operator-input batch in the section
below: obtain references for approved staging topology/dataset/SLO and the
owner decision for legacy contracts, then run the bounded staging/runtime
evidence. The local distributed rollback preflight is now also implemented and
verified; until the operator supplies real immutable artifact references and
cloud access, do not claim PLAN-S1-03 or overall stabilization complete.

The operator has now approved a cost-constrained distributed staging shape:
Azure VM in Southeast Asia for Backend, AI, HTTPS reverse proxy, and persistent
media; Neon for PostgreSQL; Upstash for Redis; and Azure Blob Storage for
encrypted off-host backups. Deployment is intentionally staged: continue
development and contract verification with the existing local Docker Compose
first, then provision cloud resources only for real-topology latency, external
backup/restore, immutable-image rollback, and device/UAT evidence. No Azure,
Neon, Upstash, or Blob credential may be copied into the repository or chat.

Local implementation commit `45c4ea9d` adds the distributed Compose profile for
the application tier only, requiring external PostgreSQL/Redis references,
Redis username/TLS settings, loopback-only backend binding, and no public
database/cache ports. The release override also validates with synthetic
immutable image digests. The compose security contract passed 8/8 and the
full backend regression passed 966/966 with zero failures/errors and 3 skips.
No cloud resource was provisioned; the distributed env template is now
available without populated secrets. Commit `67c93b42` adds a provider-neutral
dependency preflight with config-only and real-smoke modes; the config contract
passed 10/10 and a disposable PostgreSQL/Redis smoke passed without printing
or retaining credentials. The distributed migration smoke then booted the
current application tier against disposable PostgreSQL 16/Redis 7, reached
backend health, and reported Flyway schema version `40`. An initial attempt
failed closed because its synthetic JWT was only 232 bits; the corrected rerun
used a synthetic key of at least 256 bits and passed. Exact resources were
removed. This remains local evidence; provider-neutral local verification is
complete for dependency config, migration boot, and rollback preflight. The
next external gates are Neon/Upstash connectivity, immutable artifact
references, off-host backup/restore, and real-topology/UAT evidence; do not
create cloud resources until the operator chooses to start that batch.

Local rollback checkpoint 2026-09-18: commit `ce00c26a` adds
`infra/release/rollback-distributed.sh`, a provider-neutral rollback contract
for the Backend/AI application tier. It requires immutable `@sha256` image
references, explicit `CONFIRM_ROLLBACK=YES`, an external PostgreSQL JDBC URL,
and a non-empty metrics-token file; it validates the merged distributed release
Compose contract, reads the current Flyway version through a disposable
PostgreSQL client, fails closed when the database is newer than the rollback
artifact, and supports a read-only `--preflight-only` mode. The shell syntax
and rollback contract suite passed 3/3. A disposable PostgreSQL fixture at
schema V40 passed the real preflight, while no application image was pulled or
started. The existing local-database rollback script was not changed. Cloud
rollback, signed artifact custody, and production approval remain open.

Local application-image build checkpoint 2026-09-18: both production
Dockerfiles built successfully with disposable tags after the earlier backend
Maven dependency-resolution stall. The backend image resolved to the pinned
distroless Java 17 runtime and ran as numeric non-root `65532:65532`; the AI
image ran as non-root `medicare`. The exact tags were inspected and removed.
This closes only the local reproducible build gate; registry push,
signing/provenance, immutable digest custody, and promotion remain external
gates.

Local distributed-edge checkpoint 2026-09-18: commit `f79f5be5` adds the Caddy
edge overlay and release proxy override. `infra/proxy/Caddyfile` contains no
domain or credential value; the deployment injects the domain and contact
email. The proxy is the only public edge on ports 80/443, Backend remains
loopback-only, and the proxy waits for backend health. Compose security
coverage passed 11/11, merged distributed/release config passed with
synthetic values, Caddy validation passed, and a disposable HTTP smoke
successfully routed an upstream response. Exact containers, network, token,
and Caddy image were removed. DNS, certificate issuance, firewall rules, and
real-domain HTTPS evidence remain cloud gates.

Local distributed-release preflight checkpoint 2026-09-18: commit `1672a972`
adds `scripts/verify-distributed-release.sh`. It validates the complete
distributed Compose merge (Backend, AI, external-state contract, Caddy proxy,
and immutable release overrides) in config-only mode. It requires only
presence/shape checks for external references, domain/TLS inputs, metrics-token
file, and immutable image digests; it never starts, stops, pulls, or migrates
services and does not print secret values. Contract coverage passed 12/12,
Bash syntax passed, and the synthetic full-merge preflight passed. Provider
connectivity, registry artifacts, and cloud rollout remain external gates.

Local backup off-host adapter checkpoint 2026-09-18: commit `2e4a11a5` extends
`infra/backup/backup.sh` to upload completed encrypted PostgreSQL/media
archives to an Azure Blob container through AzCopy managed identity. The Blob
container URL is read from a file, must be HTTPS on the Azure Blob endpoint,
and SAS/query strings are rejected. `fetch-azure-blob-backup.sh` downloads one
timestamped encrypted backup and verifies `SHA256SUMS`; it does not decrypt or
restore data. The systemd unit now requires the Blob secondary target for the
approved topology. Blob backup/fetch contracts passed 2/2 each, systemd 3/3,
restore 3/3, metrics 2/2, release 12/12 plus rollback 3/3, and backup shell
syntax passed. No Azure endpoint was contacted; managed-identity role
assignment, Blob lifecycle policy, upload, and restore evidence remain open.

Local distributed rollback checkpoint 2026-09-18: commit `e8c828ae` extends
`infra/release/rollback-distributed.sh` to require an immutable proxy digest,
merge the Caddy proxy/release overlays, and replace Backend, AI, and proxy as
one `--no-build --pull never --wait` operation. The proxy digest is exported
before Compose config validation; a review caught and fixed the ordering
issue. Rollback contract passed 3/3 and disposable PostgreSQL Flyway V40
preflight passed. No service/image was started or pulled; signed artifact
selection and real rollback approval remain external.

Local distributed topology smoke checkpoint 2026-09-18: commit `a12cc626`
corrects the Caddyfile bind path relative to the Compose file and adds a
regression assertion. A clean disposable PostgreSQL 16 / Redis 7 / Backend /
AI / Caddy topology was rebuilt locally: direct and edge
`GET /api/v1/actuator/health` returned HTTP 200, Flyway reached schema version
40, Redis returned `PONG`, and Backend was published only on
`127.0.0.1:18082`. The local Caddy fixture was corrected to listen on
container port 80 while mapping host port 18080; production domain behavior is
unchanged. Exact disposable resources and synthetic fixture files were removed
after verification. This remains local topology evidence, not Neon/Upstash,
real-domain HTTPS, signed-artifact, backup/restore, or UAT evidence.

Local distributed release recheck 2026-09-18: after `a12cc626`, all 9 shell
scripts under `infra/` and `scripts/` passed Git Bash `bash -n`, and
`scripts/verify-distributed-release.sh --config-only` passed the full
distributed/proxy/immutable-release Compose merge with synthetic values. It
performed no service start, pull, migration, or provider access; signed
artifact custody, secret-manager references, and cloud rollout remain open.

Local distributed dependency recheck 2026-09-18: the safe
`scripts/verify-distributed-dependencies.sh --config-only` path passed with
synthetic PostgreSQL/Redis references and a synthetic metrics-token file. It
performed no provider connection or disposable-client smoke; Neon/Upstash
connectivity and latency evidence remain external.

Local monitoring-secret contract recheck 2026-09-18: structural and semantic
runs of `scripts/validate-monitoring-secrets.sh` passed with synthetic metrics,
Grafana, and Alertmanager files. No secret value was printed; real rotation,
destination ownership, retention, and long-window sanitized-log evidence remain
PLAN-S2-04 external gates.

Local tracked-secret filename audit 2026-09-18: the repository contains 917
tracked files; only the safe `.env.example` template and the monitoring-secret
validator match the narrow secret-risk filename patterns. Local `.env`,
`.env.prod`, and `.secrets` remain untracked/local-only. This is a filename
hygiene check only; it does not replace secret rotation, dependency/image
scanning, or sanitized runtime-log evidence under PLAN-S2-04.

Local Alertmanager delivery recheck 2026-09-18: the existing
`scripts/verify-alertmanager-delivery.sh` passed with a synthetic alert,
bundled Python runtime, and disposable Alertmanager `v0.27.0` container.
The webhook receiver observed the expected synthetic alert payload and the
script removed its exact container/temp files. This proves local delivery
wiring only; real destination ownership, secret rotation, retention, and
long-window alert-delivery evidence remain PLAN-S2-04 external gates.

Local PLAN-S1-03 query-budget recheck 2026-09-18: focused H2 integration
performance tests for community post pages, post-comment pages, governance
audit pagination, and family-profile pagination passed `4/4` with zero
failures/errors/skips. This is local synthetic query-budget evidence only;
PostgreSQL/staging latency, approved SLO, and legacy-route rollout remain open.

Local PLAN-S1-03 PostgreSQL query-budget recheck 2026-09-18: the same four
focused integration tests passed `4/4` against disposable PostgreSQL 16.15
with 205-row synthetic fixtures, zero failures/errors/skips, and the exact
disposable container/volume removed afterward. The first attempt exposed a
host-only `Asia/Saigon` JDBC timezone incompatibility; rerun with process-only
JVM timezone `UTC` passed without source changes. This strengthens local
PostgreSQL query-count evidence but does not close staging/Neon latency,
concurrency, approved SLO, or legacy-route rollout gates.

Local PLAN-S1-03 portability/order fix 2026-09-18: `pom.xml` now fixes
Surefire fork timezone to UTC so PostgreSQL tests do not depend on host
timezone aliases, and the governance recent-window query now orders by
`createdAt DESC, id DESC` to make equal-timestamp results deterministic.
Focused governance coverage passed `1/1`, full backend regression passed
`971` tests with zero failures/errors and 3 skips, and the PostgreSQL
performance batch passed `4/4` after both changes. Staging/Neon latency,
concurrency, approved SLO, and legacy-route rollout remain external gates.

Local backup/release contract recheck 2026-09-18: with the bundled Python
runtime, seven focused suites passed `27/27`: Azure Blob backup/fetch, metrics
exporter, restore, systemd backup, Compose security, and distributed rollback.
This validates source contracts only; off-host upload, scheduled execution,
representative restore, signed artifact custody, and live rollback remain open.

Full backend regression recheck 2026-09-18: current HEAD `a12cc626` passed
`apps/backend/.\mvnw.cmd test -DskipITs` with 971 tests, zero failures/errors,
and 3 existing skips. This confirms the stabilization source remains clean
after the distributed release/backup batches; it does not substitute for
cloud topology, signed artifacts, owner decisions, or device/UAT evidence.

## Operator Input Packet For The Next External Batch

Provide references only; never paste secret values into chat, prompts, commits,
logs, or this handoff.

- PLAN-S1-03: approved staging base URL/topology, dataset fixture revision and
  target concurrency/SLO budget; owner decision for the legacy list contracts.
  The concrete unbounded legacy reads are `GET /communities`,
  `GET /communities/my`, `GET /communities/discover`, `GET /bookings/doctors`,
  `GET /bookings/doctor`, `GET /bookings/patient`,
  `GET /bookings/consultation-inbox`, and
  `GET /consultations/threads/{threadId}/messages`. Select retain-and-accept
  (with an approved cost budget), staged migration to the existing `/v2`
  contracts with client page navigation, or an explicitly versioned limit/
  failure contract. Also decide the orphan Android `SocialApi` `/groups` and
  `/posts` feed contract (retain compatibility, deprecate, or replace by an
  approved versioned contract); do not silently cap either family of routes.
  The active community group directory has already migrated to the existing
  paged `/communities/v2/my` and `/communities/v2/discover` client flow; this
  does not close the backend compatibility decision for other clients.
  The active Android booking/consultation client likewise consumes all pages
  from the existing booking and message `/v2` contracts; this does not remove
  legacy declarations or substitute for staging load evidence.
  The orphaned Android `feature.social` source was audited locally: its
  `SocialApi` still declares `/groups` and `/posts`, but no active navigation
  or dependency wiring references `SocialApi`, `SocialRepositoryImpl`,
  `SocialFeedScreen`, or `PostDetailScreen`; the active community flow uses
  the `/communities` contracts. No route rewrite or silent cap was applied.
The owner-safe local decision is to retain that orphan contract for source
compatibility but deprecate it; no new navigation or DI may wire to it. A
future production compatibility gate may still replace or remove it after
staged evidence.
  The active admin/community group wrappers now follow the same paged contract;
  the backend legacy compatibility decision remains owner-controlled.
  The active group-request wrappers also consume the existing paged contracts;
  legacy server routes remain available until an owner-approved deprecation.
- PLAN-S2-01: approved Azure Blob container URL reference, VM managed-identity
  role assignment, lifecycle/retention policy, scheduler host/time window,
  restore target, and operator-approved RPO/RTO values. Supply the URL through
  an ignored file/host secret manager only; never paste SAS/client secrets into
  chat or the repository.
- PLAN-S2-02: signed immutable backend/AI image references, matching schema
  version and rollback artifact manifest, plus the approved rollback decision
  owner. Do not provide private signing keys.
- PLAN-S2-04: approved secret-manager references and rotation window for current
  runtime secrets, metrics/alert destination, retention window, and log-review
  owner. Only presence/rotation result and bounded scan summaries belong in the
  evidence packet.
- RPO/cadence decision: the pre-remediation audit found a daily timer with
  15-minute jitter against the 900-second restore RPO. The local candidate fix
  now schedules `medicare-backup.timer` every 15 minutes with no randomized
  delay and one-second accuracy, preserving the existing RPO contract. Before
  production, the operator must approve backup capacity/retention impact and
  provide scheduled-run evidence, or explicitly select a PITR/two-tier or
  larger-RPO alternative. Commit `f8307993` contains the local timer/test
  remediation. Do not silently revert the cadence or nudge the RPO.
- PLAN-S4/device-UAT: attached device serial/OS/API-level matrix or approved
  emulator image, release APK reference, disposable persona/fixture revision,
  and network/process-death test window. Do not provide real patient data or
  production credentials.

Acceptance evidence must include timestamps, commit/image/schema identifiers,
HTTP/load summaries, RPO/RTO metrics, rollback health and data-marker results,
device/UAT pass/fail with issue IDs, and owner decision IDs. It must not include
secret contents, access tokens, private keys, or patient data.

A focused TASK-023C backend regression passed 139 tests with zero failures or
errors and two pre-existing skipped media cases. It covers auth rate limits,
Redis atomic counters, AI chat/OCR quotas, media-upload limits, community
cooldowns, and 429 mapping. A disposable PostgreSQL/Redis/backend HTTP fixture
also verified register source limiting as `201,201,201,201,201,429` and
same-subject login limiting as `401,401,401,401,401,429`; it used synthetic
payloads only and was fully removed.

A separate realtime/observability focused regression passed 38/38 with zero
failures, errors, or skips. It covers JWT STOMP authorization and destination
guards, consultation/family/group chat failure contracts, actuator health and
metrics authentication, request correlation, and notification service behavior.
Device reconnect/network recovery, alert delivery, and UAT remain external
gates.

`AUDIT-GROUP-003` is now verified for its bounded runtime gate. Two disposable
backend nodes sharing one Redis instance returned 201 for the first member post
and 429 for the next post through the other node; after Redis restart within the
five-second slow-mode TTL, the next post remained 429. The fixture used only
synthetic accounts/group/posts and was fully removed. Production topology and
device/UAT evidence remain separate gates.

The current backend image also passed a clean disposable PostgreSQL 16/Flyway
deployment: all 38 recorded migrations succeeded through version 40 and the
backend health endpoint returned HTTP 200. This provides the live migration
evidence for GROUP-006, GROUP-007 and SCHEMA-001; approved staging rollback,
representative data replay and production promotion remain separate gates.

The release contract suite was refreshed with the bundled Python runtime and
passed 16/16: Compose security 6/6, rollback 2/2, systemd backup 3/3, restore
3/3, and metrics exporter 2/2. No secret contents were read or printed; this
does not substitute for approved staging/production operations.

The AI service boundary suite was also refreshed using a disposable target with
the exact pinned requirements and passed 53/53. It covers auth, chat/OCR/voice
contracts, provider request handling and input limits without provider
credentials; the temporary dependency target was removed.

`AUDIT-OBS-001` is now verified for the bounded runtime sanitization gate. A
disposable backend exercised health, metrics auth/deny and authenticated safe
404; the resulting log scan found zero raw secret/authorization/token/password,
health/chat-content, stack-trace or `caused by` pattern lines. No log content was
printed and the synthetic fixture was removed. Centralized retention, alert
delivery and longer production traffic review remain operational gates.

The monitoring secret preflight also passed with three disposable synthetic
files and a valid HTTPS webhook URL; contents were not printed and the temporary
directory was removed. The bounded `scripts/verify-alertmanager-delivery.sh`
batch then passed with Alertmanager `v0.27.0`, a disposable bridge-network
container, and a loopback-only synthetic receiver; the expected synthetic alert
name was present in the delivered payload and all exact temporary resources were
removed. The harness now supports `PYTHON_BIN` and Git Bash/Docker Desktop path
and host routing. This verifies local delivery wiring only, not current-secret
rotation, approved destination/retention, production delivery/recovery, or
owner sign-off.

PLAN-S2-03 now has a local owner-decision packet in
`PROJECT_EXECUTION_CHECKLIST.md`, covering immediate irreversible
anonymization, a bounded recovery hold, and a legal-hold variant. No policy was
selected or implemented; retention classes, recovery duration, legal-hold
authority, restore approval, and audit/notification requirements still require
an owner decision before enforcement and restored-backup verification.

PLAN-S1-02 is now verified against its stated transition/permission-matrix
exit: the auth/session, health-domain, booking/consultation, and
community/moderation batches have runtime and test evidence, including the
relevant PostgreSQL races and Redis recovery. Realtime reconnect, client/device
UAT, and release promotion remain separate gates.

Continue with PLAN-S1-03 latency-under-load and legacy-client gates. The
legacy Android social client currently references `/groups` and `/posts`,
while the backend exposes `/communities`; treat this as a bounded compatibility
decision/verification gate, not permission to start a broad migration. The
active Android community group-directory pagination and booking/consultation
client pagination, including admin community discovery, are now verified, and the legacy list and auth
envelope/refresh/logout runtime subgate is otherwise verified;
active community content and group-request wrappers are also verified against
their paged contracts;
vaccination history now consumes all available v2 pages as well;
appointment history now consumes all available v2 pages before UI splitting;
the medicine-cabinet loader now consumes all available v2 medicine pages;
family invitations now consume all available v2 invitation pages;
the multi-family selector now consumes all available v2 family pages;
growth records and chart now consume all available v2 pages;
admin moderation reports now consume v2 metadata through the active paging
source;
admin user audit logs now consume all available v2 pages through the active
repository;
admin eKYC pending verifications and doctor directory now consume all available
v2 pages through the active repository;
community governance audit logs now consume all available pages from the new
`/communities/{id}/governance-audit-logs/v2` contract through the active
repository, while the legacy list route remains available for compatibility;
the focused community suite passed 20/20 and the latest full backend
regression passed 964/964 with zero failures/errors/skips; the full Android
gate remains 358/358 with lint and assembleDebug passing;
a disposable Docker runtime built from the current source also reached healthy
PostgreSQL/Redis/AI/backend status. Synthetic register/login/me/refresh/logout
and replay checks returned the expected 201/200/200/200/200/400 contracts;
protected v2 returned 401 without auth and authenticated `/groups` returned
404. The disposable backend/AI image IDs were
`sha256:ed735cfa50109fb57e96c4489f4033d1de3ff7c9918c28037ec4d4ed7757a656`
and `sha256:a680a8f4423fbe163b61c2796b6e5a2c2042ee9144f14b4de3f7bf0fd049bd9e`;
all exact containers, network, volumes, disposable images, and synthetic token
material were removed afterward. This is local runtime evidence, not approved staging/SLO
evidence;
The representative article-load rerun then exposed and fixed a real PostgreSQL
compatibility defect: `Article.content` was annotated as `@Lob` while the schema
column is `TEXT`, causing `/articles/v2` to return HTTP 500 with `Bad value for
type long`. Commit `64e69798` removes the OID-oriented mapping and adds a
regression contract. After rebuilding, 205 synthetic articles returned
`totalElements=205`, `totalPages=7`, a 25-row final page, and 50/50 v2 HTTP 200
responses with p95 74.02 ms; ten legacy `/articles` samples all returned 200
with p95 139.34 ms. The fixture and exact images/containers/network/volumes/
token file were removed afterward. This is local representative-data evidence,
not staging/production SLO sign-off;
remaining work is approved staging/production load evidence, the compatibility or
deprecation decision, and client/device/UAT gates. Do not claim PLAN-S1-03 or
the overall stabilization/release objective complete until the remaining
release evidence, client/device gates, and approved-topology runtime checks
are resolved.
Preserve the stabilization scope and prioritize bounded domain transition
matrices and cross-entity correctness.
Use Antigravity only for small bounded work, then verify patches locally. Do
not start React Native migration or broad feature expansion until the
stabilization checklist and release gates are complete.
Historical note: the immediate RN-0 action was device-backed capture of the
P0 baseline. That gate was completed on 2026-09-23; see the authoritative
checkpoint above and `RN_V2_PARITY_BASELINE.md` for the current RN-1 next step.

RN-0 device update on 2026-09-20: ADB is available from the protected Android
SDK and recognizes the connected Xiaomi device as `ed2066d9`. The existing
debug APK installed after device-side approval. Its first launch hit an
Android Keystore allocation failure during secure session initialization; a
device reboot restored startup without changing session-storage code. Valid
local captures now exist for Onboarding and Login in `RN_V2_BASELINE/`.
The remaining authenticated captures require a synthetic local backend reachable
from the phone. Docker is currently unavailable (`docker_engine` pipe missing),
and the physical-device config still has `HOST_IP=127.0.0.1`. Do not create
`apps/mobile-rn/` until that capture set and visual review are complete.
