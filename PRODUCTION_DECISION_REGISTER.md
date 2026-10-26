# MediCare production decision register — proposals pending owner approval

**Updated:** 2026-10-16
**State:** Proposed defaults only. This register does not authorize production data, cloud provisioning, paid services, migrations, or public release. The owner will approve or revise each proposal before it becomes a release decision.

## Decisions already confirmed by the owner

- V1 client: React Native only. The legacy Android app is reference material,
  not a compatible production rollback client for the changed doctor-review API.
- V1 data/features: real users and health data are the eventual target; users
  enter health profiles; booking and clinical doctor chat are in scope. Doctors
  are independent partners, not facility accounts. AI/OCR stay off.
- Doctor onboarding: independent doctors self-submit; ADMIN reviews documents
  uploaded in the app only. Expiry is inclusive through the printed day in
  `Asia/Ho_Chi_Minh`; no-expiry requires an explicit ADMIN attestation and
  reason. Expired providers are locked, future open care is cancelled and
  patients notified, while history is retained. Old approvals without a V43
  audit remain locked until reviewed. A revoked doctor cannot self-resubmit.

## Recommended decisions for owner approval

| ID | Proposal | Why / boundary | Approval state |
| --- | --- | --- | --- |
| P-01 | Keep the current Azure/Neon/Upstash templates **synthetic-demo only**. For any real-user pilot, require backend, database, Redis, private media, backups, and operational logs to use one counsel-approved data jurisdiction/region, or document and approve each cross-border flow first. | Current sample puts the backend/Blob in Malaysia West and Neon/Upstash in Singapore. That split is not approved for health data. Counsel must decide the lawful data locations and transfers. | Pending |
| P-02 | Do not plan on Azure Container Apps until quota is positive. Prefer a managed, region-aligned production runtime and data services after cost/security review; treat a VM as a fallback to evaluate, not an automatic production choice. | Azure MCP read-only check on 2026-10-16: `ManagedEnvironmentCount` quota is 0 in Southeast Asia and Malaysia West. `Standard_B1s` and `Standard_B2s_v2` quotas are available, but a quota is not proof of VM capacity or production suitability. | Pending |
| P-03 | Do not host real health data on Azure for Students credits. Require an approved recurring budget and an alert/stop plan before any paid resource is created. | Current Azure retail Linux compute reference at 730 hours/month: B1s about USD 9.64/month; B2s_v2 about USD 77.38/month. These are compute-only estimates, excluding disks, IP/network, database, Redis, Blob, backups, logs, taxes, and other subscriptions. Credits and budget alerts are not hard spend caps. Current remaining credit was not verified by MCP. | Pending |
| P-04 | Keep booking and clinical chat inaccessible to public users until counsel and a named clinical owner approve the service model, clinician responsibilities/terms, consent and guardian flows, expected response times, documentation, urgent-symptom escalation, continuity, complaints, and adverse-event handling. | A source-level feature or eKYC approval is not clinical governance or legal authorization. Use synthetic users for any earlier staging. | Pending |
| P-05 | Keep the owner-selected document-only ADMIN review as an internal workflow, but do not describe it as independent credential authentication. Ask counsel/clinical owners to approve the document set and criteria; where legally available, prefer authoritative verification or documented independent corroboration. | The owner explicitly chose uploaded-document-only review. This proposal does not silently replace that decision; it is an additional release gate because source review cannot prove authenticity or legal scope. | Pending |
| P-06 | Name the actual MediCare operator, privacy owner, clinical owner, and doctor-side contacts; have counsel assign data-protection roles from the real purposes and control of each flow rather than assuming labels. Approve a purpose/recipient/retention/deletion/rights/incident matrix before real data. | No accountable legal entity, named privacy/clinical owner, or signed doctor/platform terms are recorded in the repository. | Pending |
| P-07 | Use a first-pilot reliability strawman of 99.5% monthly API availability, RPO ≤ 1 hour, and RTO ≤ 4 hours; require a documented human support/escalation path while clinical chat is advertised. Clinical owner and operator must approve targets and fund the controls before staging acceptance. | These are planning targets, not a promise or evidence that the current stack meets them. Revise if clinical risk analysis requires stricter targets. | Pending |
| P-08 | Run doctor-credential expiry processing independently of API replica availability, using an always-on worker or a platform-scheduled job; if the chosen host instead guarantees a minimum live replica, document and monitor that guarantee. | The current expiry/cancellation job runs inside the backend process, while the Azure demo template allows scale-to-zero. A stopped replica can delay cancellation and patient notifications even though request-time doctor access checks deny expired credentials. | Pending |

## Current read-only Azure evidence

- Subscription state: enabled Azure for Students subscription; no project
  resource group is present. Existing unrelated groups were not inspected or
  changed.
- Azure's subscription region list includes `southeastasia` and `malaysiawest`.
  Subscription quota checks report Container Apps `ManagedEnvironmentCount`
  limit 0 / used 0 in both regions.
- VM quota checks report `Standard_B1s` limit 4 / used 0 and
  `Standard_B2s_v2` limit 10 / used 0 in both regions. This is quota only; actual
  SKU capacity, pricing eligibility, and production suitability are unverified.
- Retail price query (USD, consumption, Linux meter, 2026-10-16) returned
  B1s at $0.0132/hour and B2s_v2 at $0.106/hour. The monthly figures above use
  730 hours and are not a full-stack quote.
- The available-credit balance and expiry were not returned by the Azure MCP
  queries. The earlier portal screenshot is not a current balance confirmation.

## Approval workflow

1. Owner approves or edits P-01 through P-08. RN-only V1 is already an
   owner-confirmed decision above, not a pending proposal.
2. Counsel and clinical owners sign the items assigned to them; a product-owner
   choice cannot substitute for those reviews.
3. Update this register with the decision date, approver role, evidence link,
   and any conditions. Until then, all proposals remain pending and production
   stays **NO-GO**.
