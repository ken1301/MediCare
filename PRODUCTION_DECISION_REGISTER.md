# MediCare production decision register — owner decisions and pending proposals

**Updated:** 2026-10-28
**State:** P-01's data-location guardrail is owner-approved. The owner selected local Docker for the current demo and deferred the future production runtime (P-02) and budget (P-03). For P-04, the owner selected ADMIN approval as the application's feature gate; public clinical release still requires legal/clinical sign-off. P-05's document-only review scope is owner-confirmed, with legal/clinical sufficiency review pending. P-06 contacts are not appointed. P-07 targets and P-08 reliability work are deferred while the app is local-demo only and must be resolved before staging/production. Owner choices do not replace legal/clinical sign-off and this register does not authorize production data, cloud provisioning, paid services, migrations, or public release.

## Decisions already confirmed by the owner

- V1 client: React Native only. The legacy Android app is reference material,
  not a compatible production rollback client for the changed doctor-review API.
- V1 data/features: real users and health data are the eventual target; users
  enter health profiles; booking and clinical doctor chat are in scope. Doctors
  are independent partners, not facility accounts. AI/OCR stay off.
- Current demo hosting: run locally with Docker while there are no real users;
  production runtime selection is deferred.
- Current demo spending: defer the production budget decision and use local
  Docker only; do not create paid cloud resources for this phase.
- Reliability targets: defer production uptime/RPO/RTO targets while the app is
  local-demo only; decide and align backup controls before staging or production.
- Clinical feature activation: the owner selected a doctor's ADMIN approval
  as sufficient for the application's booking/chat gate. This does not
  authorize public release or replace legal/clinical approval of the service.
- Expiry-job hardening: defer until before staging or production; the current
  in-process job is for local synthetic demo use only.
- Doctor onboarding: independent doctors self-submit; ADMIN reviews documents
  uploaded in the app only. Expiry is inclusive through the printed day in
  `Asia/Ho_Chi_Minh`; no-expiry requires an explicit ADMIN attestation and
  reason. Expired providers are locked, future open care is cancelled and
  patients notified, while history is retained. Old approvals without a V43
  audit remain locked until reviewed. A revoked doctor cannot self-resubmit.
  The owner confirmed no external lookup or independent corroboration; describe
  the action as internal document review, not independent authentication.

## Production decision proposals and owner status

| ID | Proposal | Why / boundary | Approval state |
| --- | --- | --- | --- |
| P-01 | Keep the current Azure/Neon/Upstash templates **synthetic-demo only**. For any real-user pilot, require backend, database, Redis, private media, backups, and operational logs to use one counsel-approved data jurisdiction/region, or document and approve each cross-border flow first. | Current sample puts the backend/Blob in Malaysia West and Neon/Upstash in Singapore. That split is not approved for health data. Counsel must decide the lawful data locations and transfers. | Owner approved proposal (2026-10-28); legal review of region and transfers pending |
| P-02 | Do not plan on Azure Container Apps until quota is positive. Prefer a managed, region-aligned production runtime and data services after cost/security review; treat a VM as a fallback to evaluate, not an automatic production choice. | Azure MCP read-only check on 2026-10-28: `ManagedEnvironmentCount` quota remains 0 in Southeast Asia and Malaysia West. `Standard_B1s` and `Standard_B2s_v2` quotas are available, but quota is not proof of VM capacity or production suitability. | Owner direction recorded: Docker local for current demo; future production runtime deferred (2026-10-28) |
| P-03 | Do not host real health data on Azure for Students credits. Require an approved recurring budget and an alert/stop plan before any paid resource is created. | Azure Retail Linux compute reference at 730 hours/month: B1s is about USD 9.64 in Southeast Asia and USD 8.69 in Malaysia West; B2s_v2 is about USD 77.38 in Southeast Asia. Compute-only estimates exclude disks, IP/network, database, Redis, Blob, backups, logs, taxes, and other subscription usage. Credits and budget alerts are not hard spend caps. Current balance and expiry were not returned by MCP. | Owner decision: defer production budget; run current demo locally and create no paid cloud resources (2026-10-28) |
| P-04 | Use ADMIN approval as the application's sufficient gate to enable booking or clinical chat for a doctor. Keep public real-user release gated on counsel and a named clinical owner's approval of the service model, clinician responsibilities/terms, consent and guardian flows, expected response times, documentation, urgent-symptom escalation, continuity, complaints, and adverse-event handling. | The owner selected ADMIN doctor approval as the application gate. A source-level feature or eKYC approval alone is not clinical governance or legal authorization; use synthetic users until the public-release gate is satisfied. | Owner selected ADMIN as sufficient application gate (2026-10-28); public legal/clinical release gate remains open |
| P-05 | Keep ADMIN review limited to documents uploaded in the app, and describe it as internal document review rather than independent credential authentication. Before booking/chat is exposed to real users, have counsel and clinical owners assess the sufficiency of the document set and approve the review criteria. | The owner confirmed there will be no external registry lookup or independent corroboration. Document review alone cannot establish authenticity or legal scope; this owner choice does not satisfy the remaining legal/clinical review. | Owner confirmed document-only scope, no independent cross-check (2026-10-28); legal/clinical review pending |
| P-06 | Name the actual MediCare operator, privacy owner, clinical owner, and doctor-side contacts; have counsel assign data-protection roles from the real purposes and control of each flow rather than assuming labels. Approve a purpose/recipient/retention/deletion/rights/incident matrix before real data. | No accountable legal entity, named privacy/clinical owner, or signed doctor/platform terms are recorded in the repository. | Owner confirms roles are not yet appointed (2026-10-28); pending |
| P-07 | Use a first-pilot reliability strawman of 99.5% monthly API availability, RPO ≤ 1 hour, and RTO ≤ 4 hours; require a documented human support/escalation path while clinical chat is advertised. Clinical owner and operator must approve targets and fund the controls before staging acceptance. | These are planning targets, not a promise or evidence that the current stack meets them. The restore script defaults to a 15-minute RPO, while Prometheus backup-stale alerts wait until backup age exceeds 26 hours plus a 15-minute hold. Align the restore guard, backup schedule, alerts, and owner-approved RPO after this proposal is resolved. | Owner defers production targets while scope is local-demo only (2026-10-28); define and align before staging/production |
| P-08 | Run doctor-credential expiry processing independently of API replica availability, using an always-on worker or a platform-scheduled job; if the chosen host instead guarantees a minimum live replica, document and monitor that guarantee. | The expiry/cancellation job runs daily inside the backend process, while the Azure demo template allows scale-to-zero. The job loads all expired credential IDs and processes them in one transaction, so one processing failure can roll back earlier work in that run. A stopped replica can delay cancellation and patient notifications even though request-time access checks deny expired credentials. Choose the execution guarantee and require bounded, observable, retry-safe processing before real users. | Owner defers hardening while app is local-demo only; complete before staging/production (2026-10-28) |

## Read-only Azure evidence — rechecked 2026-10-28

- The Azure for Students subscription is enabled. Project resource-group state
  was last checked on 2026-10-16 and was not re-queried on 2026-10-28;
  unrelated groups were not inspected or changed. No cloud write was performed
  during this review.
- Azure's subscription region list includes `southeastasia` and `malaysiawest`.
  Subscription quota checks report Container Apps `ManagedEnvironmentCount`
  limit 0 / used 0 in both regions.
- VM quota checks report `Standard_B1s` limit 4 / used 0 and
  `Standard_B2s_v2` limit 10 / used 0 in both regions. Quota does not guarantee
  regional SKU capacity, pricing eligibility, or production suitability.
- Azure Retail Pricing queries on 2026-10-28 returned Linux consumption prices
  of $0.0132/hour for B1s in Southeast Asia (~$9.64 at 730 hours) and
  $0.0119/hour in Malaysia West (~$8.69 at 730 hours); B2s_v2 in Southeast
  Asia was $0.106/hour (~$77.38 at 730 hours). The query returned no B2s_v2
  price row for Malaysia West; that is not proof the SKU is unavailable. All
  figures are compute-only and exclude disks, IP/network, database, Redis,
  Blob, backups, observability, tax, and other subscription usage.
- The current Azure for Students credit balance and expiry were not returned by
  MCP. The earlier portal screenshot is not a current balance confirmation.

## Approval workflow

1. Product choices and current-demo boundaries are recorded above. Revisit
   deferred production runtime, budget, reliability targets, and expiry-job
   hardening before staging or production; appoint accountable operator,
   privacy, clinical, and doctor-side contacts.
2. Counsel and clinical owners must sign the items assigned to them; product
   owner choices and ADMIN document review cannot substitute for those reviews.
3. Record each external approval with its date, approver role, evidence link,
   and conditions. Until the applicable gates are satisfied, production stays
   **NO-GO**.
