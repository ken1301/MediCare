# MediCare production-readiness status

**Assessment date:** 2026-10-28
**Target confirmed by product owner:** real users and real health data
**Decision:** **NO-GO for production data or public release.** This work prepares the repository and release process; it does not deploy resources or authorize collecting real health data.

## Current local verification — 2026-10-26

- Full backend Maven suite: **1,033 tests, 0 failures, 0 errors, 3 skipped**.
  Focused new-risk regression: **51/51 passed**, covering consultation/
  WebSocket delivery, health-profile isolation, doctor decision/expiry, and
  migration contract checks.
- RN source/build gate: **PASS** — Prettier, TypeScript, ESLint, accessibility
  audit (134 Pressable / 28 TextInput), 23-route inventory, Jest **35 suites /
  146 tests**, Metro Android bundle, `lintDebug`, and `assembleDebug`.
  Physical-device UAT remains separate.
- AI service **55/55** and release-contract **16/16** passed via Python's
  built-in `unittest` runner.
- Current V42–V44 were rehearsed on disposable PostgreSQL 16.15 on 2026-10-26.
  A clean V41-to-V44 replay passed. Synthetic V42 null-profile and V43
  open-booking guard cases failed safely with rollback, then passed after the
  synthetic fixtures were resolved. V44 profile-scoped and NULL-profile
  uniqueness indexes, thread-pair uniqueness, and append-only audit mutation
  protection passed synthetic SQL checks. The database used tmpfs and no
  volume; temporary test resources were removed and the existing 50 volumes
  and four exited containers matched baseline afterward. No cloud or shared DB
  was touched.
- A second local recovery replay created a V44 custom-format PostgreSQL dump in
  tmpfs and restored it to a second DB. Synthetic counts (2 users, 1 profile,
  1 thread, 1 booking) matched; all 42 Flyway history/checksum entries matched,
  and the migration runner validated 44 files with no pending migration. For
  this run, 51 volumes were present before and after cleanup; the pre-existing
  `codex-agent-ci-20261026` volume was preserved. Four containers and all
  networks also matched. This is not hosted/off-site backup or production
  RPO/RTO evidence.
- No cloud deployment, shared/staging/production database, or live data was
  accessed. Hosted CI [run 40321590561](https://github.com/ken1301/MediCare/actions/runs/40321590561)
  passed all eight jobs at code commit `e39590cc1de093800ad446cfcf80ac4e69f1baa7`.
  PR #4 CI [run 40331402961](https://github.com/ken1301/MediCare/actions/runs/40331402961)
  and PR #5 CI
  [run 40364302638](https://github.com/ken1301/MediCare/actions/runs/40364302638)
  also passed all eight jobs. PR #2, PR #4, and PR #5 are merged; no deployment
  or public release was performed.
- On 2026-10-28, the owner temporarily paused GitHub Actions for the local-demo
  phase. The current workflow is preserved as
  `.github/workflows/ci.yml.disabled`; historical successful runs do not
  validate later commits. Re-enable CI or approve an equivalent release gate
  before staging or production.

The historical checkpoints below describe their dated revisions. Where they
conflict with this section, this current verification block is authoritative.

## Historical local verification — 2026-10-23 (superseded where noted below)

- Last complete backend Maven suite: **1,027 tests, 0 failures, 0 errors,
  3 skipped**, before the final migration-only readiness override. The updated
  focused migration-runner suite passed **4/4** afterward.
- RN source/build gate: Prettier, TypeScript, ESLint, static accessibility
  (134 Pressable / 28 TextInput), 23-route inventory, Jest **35 suites / 146
  tests**, Metro Android bundle, Android `lintDebug`, and `assembleDebug` all
  passed. No device was attached for runtime UAT.
- AI service: **55/55**; release-contract Python suite: **16/16**; tracked diff
  whitespace check: clean.
- Backend Dockerfile built successfully. Its build context was **90.22 KB**
  after explicitly excluding local `pgdata/`.
- Disposable PostgreSQL **16.15** rehearsal passed using only synthetic rows
  and a dedicated migration identity: V42 backfilled an unambiguous thread;
  a deliberately ambiguous thread caused V42 to fail and roll back fully at
  V41; V43 moved a legacy approved doctor to `PENDING/USER` without fabricated
  audit entries and preserved an existing pending request. Migration-runner
  focused JUnit tests passed **4/4** after a migration-only readiness fix.
- A clean-container whole-suite replay after that small override stalled while
  Maven read remote dependency metadata and produced no test result. The exact
  test container and image were removed; no volume/database was mounted. The
  1,027-test result above remains the last complete full-suite evidence.
- The rehearsal container, its new anonymous test-data volume, isolated
  network, and both uniquely tagged temporary build images were removed.
  Existing project PostgreSQL files and Docker volumes were not altered. The
  broader shared Docker BuildKit cache was left intact.
- At the 2026-10-23 checkpoint, no Compose startup, cloud deployment,
  deployment `what-if`, or push of that worktree had been performed; the OCR
  documentation commit was the only remote write recorded at that time.
- Local Bicep CLI, Gitleaks, and Actionlint were unavailable. Bicep compilation
  last passed locally on 2026-10-16; the current workflow had no hosted run as
  of that 2026-10-23 checkpoint. Hosted CI has since passed in runs listed in
  the current verification block above.

These are local source/build checks, not staging acceptance, clinical safety
approval, legal compliance, or production-readiness evidence.

## Scope and operating boundary

- Product-owner decision (2026-10-16): **RN is the only supported V1 client**; the legacy Android app is reference-only and is not a compatible rollback client for the new doctor-review API contract.
- Use synthetic fixtures only for local and staging verification. Never place patient records, prescription images, credentials, or production exports in test fixtures, logs, agent prompts, or repository artifacts.
- AI/OCR remain disabled and deferred to the separately developed subsystem. Do not enable them as part of this release track without a new privacy, safety, and product review.
- Product-owner clarification (2026-10-16): health-profile records are entered by users; doctor booking and clinical consultation over chat are included in the first real-user release, and clinicians may provide medical advice/diagnosis/treatment through that chat. This is a product-scope statement, not confirmation that the operator, workflow, or clinicians meet applicable requirements; qualified Vietnamese counsel and clinical owners must approve the actual service model before release.
- Product-owner clarification (2026-10-16): V1 provider type is **independent partner doctors only**; partner facilities, facility tenants, and facility-staff accounts are out of the product scope for V1. The doctor directly provides clinical consultation through MediCare. This product choice does not establish whether any physical/registered facility or other practice arrangement is legally required; qualified Vietnamese counsel and clinical owners must confirm that against the actual service design.
- Product-owner decision (2026-10-16): doctors self-submit eKYC; a MediCare ADMIN reviews **only the documents uploaded in the app**, without external registry lookup, before booking or clinical chat is enabled. Local source records reviewer, server decision time, uploaded-evidence snapshot, decision, free-text scope/notes, and assessed credential validity; submission after a recorded revocation is blocked pending a defined reinstatement process. The owner selected inclusive expiry dates (valid through the printed day in `Asia/Ho_Chi_Minh`, reject approval if already past), and requires ADMIN to explicitly attest “no expiry” with a recorded reason when the document has no date. A blank field is not indefinite approval. At expiry, provider booking/chat must be disabled, future open bookings/appointments cancelled, affected patients notified, and history retained. The owner also selected that pre-V43 approved doctors without a decision audit remain locked until ADMIN performs a new document review and records validity; never fabricate historical audit evidence. These are product decisions, not evidence that implementation or production operations are complete. Document-only review is not independent proof of authenticity or legal/clinical sufficiency; qualified Vietnamese legal and clinical owners must still approve the evidence standard, document set/criteria, partner terms, and appeal/recheck process. Until then the release remains NO-GO.
- The existing Azure templates are a synthetic-demo path, not an approved production topology. Quota and retail pricing were rechecked read-only on 2026-10-28; no provider resources were provisioned. Project resource-group state was last checked on 2026-10-16 and was not re-queried; unrelated groups were not inspected or changed.
- Azure MCP on 2026-10-28 again reported Container Apps `ManagedEnvironmentCount` quota 0 in Southeast Asia and Malaysia West. VM quota remains available (`Standard_B1s` 4 and `Standard_B2s_v2` 10, both unused in both regions); quota does not prove SKU capacity or production suitability. Current Linux compute prices at 730 hours are about USD 9.64/month for B1s in Southeast Asia, USD 8.69/month for B1s in Malaysia West, and USD 77.38/month for B2s_v2 in Southeast Asia. No B2s_v2 Malaysia West price row was returned. These exclude disks, networking, database, Redis, Blob, backup, observability, taxes, and other charges. Azure credit balance and expiry remain unavailable through the connected MCP. See `PRODUCTION_DECISION_REGISTER.md`; proposals remain pending approval and the split-region templates must not receive real health data.

## Department checkpoint

### Frontend

- Fixed the Family screen's initial selected-family context not being synchronized into the shared care context; added a regression test.
- Latest full RN source gate passed on 2026-10-23: Prettier, TypeScript, ESLint, accessibility audit (**134 Pressable / 28 TextInput controls**), 23-route inventory, Jest **35 suites / 146 tests**, Metro Android bundle, Android `lintDebug`, and `assembleDebug`. Gradle reports deprecation warnings from current Android/React Native plugin APIs; the debug APK is not a signed release artifact.
- The gate script creates a per-run Jest cache inside the ignored RN build directory and removes that exact cache after the run. The full gate passed when launched from the current PowerShell session.
- No Android target was attached in the 2026-10-23 ADB check. Device UAT, TalkBack/large-text review, and visual acceptance remain open; `assembleDebug` is not device acceptance.

### Backend and platform

- Production app startup hard-forces Flyway/baseline off, Hibernate `ddl-auto=validate`, and backend AI chat/OCR off, overriding environment attempts to change them. The RN OCR entrypoint is also disabled unless an explicit build-time flag is true. A separate one-shot mode exists in the backend artifact and requires `--run-database-migrations --confirm-migration-run`, distinct PostgreSQL `MIGRATION_DATASOURCE_URL/USERNAME/PASSWORD` credentials, and an explicit runtime username to prove the migration identity differs. It forces Flyway validation, disables baseline and clean, and starts without HTTP/JPA/Redis. Policy tests cover production overrides and nonproduction behavior; runner tests cover confirmation/credentials and migration-only readiness configuration. Current V42–V44 migration and synthetic dump/restore replays passed on PostgreSQL 16.15 on 2026-10-26. Local archive/history integrity passed; off-host backup/recovery, forward-fix, and actual target-history reconciliation remain open. No deployment job is wired. The eventual target database's migration history/schema are unknown; do not invoke the runner on shared or production data without a reviewed migration plan and separate approval.
- AI chat and OCR defaults are off in the backend, Python AI service, production profile, and RN entrypoint; explicit development opt-in remains available where configured. The Python service's default-off behavior has regression tests. AI service tests passed **55/55** locally and in hosted CI run 40321590561.
- Azure Blob uses a private container, disabled Shared Key/anonymous access, and a user-assigned identity in the templates. Managed Identity upload/read/delete and access-boundary behavior have not been verified against Azure.
- Backend tests do not prove cloud identity/storage integrations; Docker runtime image is digest-pinned while the Maven builder image is tag-pinned.
- Local source hardening binds consultation threads and active-consultation checks to `(patient, doctor, health profile)`, uses the selected editable family profile for RN bookings, removes message text from notification previews, denies non-participant ADMIN WebSocket subscriptions to consultation topics, and aligns the synthetic seeder. Current Flyway V42 backfills only a single unambiguous profile per existing thread and aborts with thread IDs if historical bookings make ownership ambiguous; it does not reassign or delete messages. The 2026-10-26 disposable PostgreSQL replay confirmed its null-profile guard and successful backfill after resolving the synthetic row.
- Doctor credential-validity source implementation is present: ADMIN approval requires a current/future printed expiry date or explicit no-expiry attestation plus a reason; an ADMIN-only append-only audit snapshots evidence and scope; date decisions use `Asia/Ho_Chi_Minh`; provider discovery/booking/profile/chat/article publishing and article-media uploads fail closed if the current audit and evidence do not match; expiry processing records EXPIRED, locks the provider, cancels future open care, notifies affected users, and retains history. Patient consultation inboxes preserve access to historical conversations after a doctor's eligibility expires, while the doctor's new consultation access is blocked. V43 returns legacy pre-V43 approvals lacking a matching reviewer-backed decision to PENDING/USER without inventing audit facts. A pending legacy application whose evidence is missing/purged can upload replacement evidence; an ADMIN can reject an unreviewable pending item so the doctor can submit again. Local backend tests exercise the decision and expiry paths. The 2026-10-26 disposable PostgreSQL replay confirmed the V43 open-booking guard and legacy USER/PENDING downgrade with synthetic rows; it does not validate actual historical data. No live-service run, review of actual historical data, or production credential review is implied. Uploaded-document review alone is not independent authenticity proof or legal/clinical production approval. Evidence: `apps/mobile-rn/src/screens/AdminEkycScreen.tsx`, `apps/mobile-rn/src/screens/DoctorVerificationScreen.tsx`, `apps/mobile-rn/src/api/doctorVerification.ts`, `apps/backend/src/main/java/com/medicare/backend/features/doctorverification/service/impl/DoctorVerificationServiceImpl.java`, `apps/backend/src/main/resources/db/migration/V43__add_doctor_verification_decision_audit.sql`.
- User-facing doctor status copy now says MediCare performed an internal document review/approval; it does not label that workflow as independent credential authentication.
- Consultation authorization now re-checks current family-profile access on REST reads/sends and WebSocket SUBSCRIBE, re-reads persisted account state for SUBSCRIBE/SEND/outbound delivery, drops stale deliveries to disabled accounts, blocks a former family member, and preserves patient read-only history after provider expiry/cancellation. Focused regression and the last complete full backend suite passed locally; the migration-only readiness adjustment added afterward passed its focused 4/4 runner suite. These synthetic tests are not a substitute for staged multi-account abuse testing. Evidence: `apps/backend/src/main/java/com/medicare/backend/config/websocket/JwtChannelInterceptor.java`, `apps/backend/src/main/java/com/medicare/backend/config/websocket/DoctorCredentialOutboundInterceptor.java`, and consultation service/repository tests.
- The backend Azure template has Startup and Readiness probes but no recurring Liveness probe. Central retained logs are intentionally absent in the demo template.
- Doctor credential expiry access checks fail closed by date, but cancellation and patient-notification work runs in a daily in-process scheduled job. The Azure demo template permits zero replicas/scale-to-zero, so that work can be delayed while no instance runs. Before real users, use an always-on worker/platform-scheduled job or an approved minimum replica, with monitoring and idempotency evidence; the demo template is not sufficient operational proof.
- The expiry job loads all expired credential IDs and wraps the entire run in one transaction. A failure while processing one doctor can roll back earlier doctors' audit/cancellation/notification work for that run; add bounded processing with explicit partial-failure and retry semantics before real users.
- Backup freshness policy is inconsistent: `infra/backup/restore.sh` defaults to rejecting backups older than 900 seconds (15 minutes), while `MediCareBackupStale` and the required-secondary alert use a 93,600-second (26-hour) threshold plus a 15-minute hold. The owner/operator's RPO is still pending under P-07; align the restore guard, schedule, and alert thresholds after approving the target RPO.
- The current local backend regression passed **1,033 tests, 0 failures, 0 errors, 3 skipped**; the focused new-risk regression passed **51/51**. AI service tests passed **55/55**, release-contract Python tests **16/16**, and the RN gate passed **35 suites / 146 tests** with TypeScript, ESLint, formatting, accessibility, Metro, Android lint, and debug build. Hosted CI run 40321590561 passed all eight jobs before GitHub Actions was paused by owner direction on 2026-10-28. Current V42–V44 migration and synthetic restore replays passed on isolated PostgreSQL 16.15 on 2026-10-26. No shared/staging/production migration was executed.
- The backend Docker image built successfully on 2026-10-23. `apps/backend/.dockerignore` now excludes the local PostgreSQL `pgdata/` directory; the build context was 90.22 KB. A temporary validation image was removed afterward; the existing `pgdata/` files and Docker volumes were preserved.

### QA / release assurance

- Independent read-only review concluded NO-GO. The latest recorded hosted CI
  runs were green before GitHub Actions was paused; historical device/UAT
  records do not establish a current immutable release candidate or
  cloud-backed deployment.
- The paused `.github/workflows/ci.yml.disabled` defines Gitleaks history scanning, fail-closed Flyway migration immutability checks, PR-only OSV dependency scanning, backend and AI tests, checksum-verified Bicep compilation, RN source checks, and Android lint/debug build. Hosted CI run 40321590561 passed all eight jobs before the pause. The workflow pins third-party actions by full commit SHA and Linux jobs to Ubuntu 24.04. Scheduled dependency monitoring, SBOM, provenance, and signed-release controls remain open; CI is a first release control, not the complete release process.
- Azure `main.bicep` and `backend.bicep` compiled in hosted CI run 40321590561 with checksum-verified Bicep CLI 0.48.1; prior Azure MCP schema checks matched the declared resource API versions. No deployment `what-if` has been run because hosting topology remains pending. Project resource-group state was last checked on 2026-10-16 and was not rechecked on 2026-10-28.
- RN Android debug builds now receive an ephemeral CI-only debug keystore. Release variants no longer reuse the public debug key; they are unsigned unless all four project-owned `MEDICARE_ANDROID_RELEASE_*` variables are configured with an existing keystore file. A project-owned release key and its custody/rotation have not been verified, and this workflow does not build or validate a signed release artifact.
- The existing execution checklist still has privacy, data governance, authorization, staging/recovery, and release gates open. The current client decision is RN-only for V1; historical Android instructions are reference material, not a supported rollback path.

## Blocking gates for real health data

1. **Legal identity and data governance:** name the accountable MediCare operator, privacy owner, and doctor-side contacts; map, per purpose and data flow, the roles and responsibilities of MediCare and each independent clinician rather than assuming a controller/processor label. Document health-data purposes, recipients, user and guardian rights, consent/other lawful basis, correction/export/deletion, retention and legal hold, clinician-device/system access, incident notification/coordination, complaint handling, and support escalation. Define written platform-doctor and data-sharing/processing terms before real data is shared. Have qualified Vietnamese privacy counsel review the actual flows and documents. This is not a legal opinion.
2. **Cross-border and supplier review:** choose the actual hosting/data locations and map every transfer/processor (including database, Redis, object storage, email, telemetry, crash reporting, OAuth, backups, and independent doctors' systems/devices). Record which party can access each data category and for what purpose. Obtain counsel's written determination of required filings/assessments and supplier/doctor terms before real data is transferred.
3. **Independent-doctor onboarding and eligibility:** product owner selected doctor self-submission and ADMIN review limited to uploaded documents (no external registry lookup) before booking/chat activation. Source implementation records explicit scope/notes, reviewer/time/evidence snapshot and decision in an append-only audit; revocation is distinct and self-resubmission is blocked pending reinstatement policy. The owner decided dates are valid through the printed day in `Asia/Ho_Chi_Minh`, past dates cannot be approved, and no-date credentials require an explicit ADMIN no-expiry attestation with reason. The 2026-10-26 V43/V44 replay confirmed the open-booking guard and legacy USER/PENDING downgrade with synthetic records. Actual historical data has not been reviewed, and no historical evidence may be invented. This internal review is not independent authenticity verification. Qualified counsel and clinical owners must decide whether the evidence standard/document set are sufficient, approve eligibility/scope and recheck/appeal rules, and define partner terms. Counsel must determine whether the service requires a practice-location/facility arrangement; facility accounts remain out of V1 product scope, but this checklist does not decide legal requirements.
4. **Clinical/product safety:** the first release includes user-entered health-profile storage, doctor booking, and clinical consultation by chat where independent partner doctors may provide medical advice/diagnosis/treatment; AI/OCR remain disabled. Qualified clinical owners and counsel must approve the permitted service scope and remote-consultation workflow; doctor responsibilities and platform boundary; patient or guardian identity and consent; response expectations and availability; clinical documentation/audit and record access; booking failure/cancellation and continuity when a doctor is suspended or leaves; urgent-symptom escalation; medication/prescription handling; complaints, adverse events, and human escalation. No source-code gate by itself establishes clinical governance or legal authorization.
5. **Data isolation and account lifecycle:** local tests cover current family-profile access, former-member denial, persisted active-account checks on subscription/send/delivery, role/participant checks, and retained patient history; they do not prove every invitation/consent/revocation, session expiry/replay, account deletion/export, or staged network behavior. Ensure doctors see only consultations assigned to them; there are no facility-staff accounts in V1. The staging acceptance matrix must include cross-family, cross-doctor, former-member, disabled patient/doctor, suspended/revoked provider, and stale-socket denial using synthetic accounts.
6. **Database release safety:** production app replicas now fail closed from startup migration (Flyway and baseline are disabled by default), and a separate confirmed, credential-isolated migration runner exists. Current V42–V44 migration, synthetic archive/restore, and restored-history validation passed on disposable PostgreSQL 16.15 on 2026-10-26. Before any shared or production target, reconcile its actual schema/Flyway history, review every pending migration, back up first, and rehearse off-host recovery/forward-fix; keep migration-owner credentials out of ordinary app replicas. No shared/staging/production database was accessed.
7. **Security and storage:** verify secret custody/rotation, TLS, least privilege, private eKYC media paths, upload type/size/content controls, malware strategy, encryption and key ownership, access/audit trails, rate limits, dependency/SBOM/image scans, and that application/infra logs never expose health data or bearer tokens.
8. **Approved hosting architecture:** resolve the documented VM + Neon + Upstash + Blob direction versus the current ACA demo template. Confirm region eligibility/quota, provider terms, network exposure, database/Redis TLS and allowlisting, backup locality, recovery, cost ceiling, monitoring and support ownership. A student credit balance is not a hard spend cap.
9. **Operations and resilience:** set approved availability, latency, RPO/RTO and support targets; configure retained privacy-safe logs, actionable alerts and incident runbooks; guarantee the credential-expiry/cancellation job runs even when API replicas scale to zero; execute backup restore and service-recovery drills in staging; test capacity and dependency failure behavior.
10. **Release evidence:** hosted CI run 40321590561 is green. Add scheduled dependency/security, SBOM and provenance controls. Configure a project-owned Android release key through approved secret custody, then produce signed/immutable artifacts with source commit, build provenance, image digest, migration set, test report and device/OS matrix. Complete synthetic staging UAT and record an explicit human GO/NO-GO.

## Recommended sequence

1. Local backend (**1,033 tests**), focused new-risk (**51 tests**), AI (**55 tests**), RN source/Android debug (**35 suites / 146 tests**), and release-contract (**16 tests**) gates pass. Hosted CI runs 40321590561 and 40331402961 passed all eight jobs. Current V42–V44 migration, synthetic dump/restore, and Flyway-history replay also passed on disposable PostgreSQL 16.15 on 2026-10-26. The local target has no access to any real target database; reconcile actual schema/history and rehearse hosted/off-site recovery only after topology and deployment approval.
2. Freeze product, client, AI/OCR and clinical-claim scope; name the accountable operator and privacy/clinical reviewers; define independent-doctor onboarding, responsibility and data-sharing terms with counsel/clinical owners.
3. Decide one hosting/data-residency topology, then amend the isolated IaC and operational runbooks to match it. Validate templates and `what-if` only; provision only after a separate explicit deployment approval.
4. Close independent-doctor eligibility and suspension controls, authorization, deletion/retention, migration, storage, secrets and security controls using disposable synthetic environments.
5. Build staging with synthetic data; exercise backup/restore, incident response, performance, provider integrations and device UAT.
6. Review legal/privacy/clinical sign-offs, evidence and costs; make a named release owner's explicit go/no-go decision. Only then consider production provisioning and real data, as a separate action.

Owner choices not yet approved are captured as proposals in
`PRODUCTION_DECISION_REGISTER.md`. The register does not authorize creating
resources or enabling clinical features.

## Regulatory sources to review with counsel

- Vietnam Law No. 91/2025/QH15 on Personal Data Protection, effective 2026-01-01: <https://vanban.chinhphu.vn/?classid=1&docid=214590&pageid=27160>
- Decree No. 356/2025/ND-CP implementing the Personal Data Protection Law, effective 2026-01-01: <https://vanban.chinhphu.vn/?docid=216387&pageid=27160>
- Decree No. 102/2025/ND-CP on health-data management, effective 2025-07-01: <https://vanban.chinhphu.vn/?classid=0&docid=213607&pageid=27160>
- Vietnam Law No. 15/2023/QH15 on Medical Examination and Treatment, effective 2024-01-01: <https://vanban.chinhphu.vn/?classid=1&docid=207396&pageid=27160>
- Decree No. 96/2023/ND-CP detailing implementation of the Medical Examination and Treatment Law, effective 2024-01-01: <https://vanban.chinhphu.vn/?classid=1&docid=209491&pageid=27160&typegroupid=4>

Decree 356 identifies health status as sensitive personal data and calls for restricted access, process controls, and security measures; it also expressly references processing through health-monitoring and healthcare apps. Counsel must determine which duties apply to MediCare's actual operator, service model, and data flows. These sources do not determine MediCare's legal classification or satisfy any compliance obligation by themselves.
