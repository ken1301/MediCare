# OCR Integration Readiness & Implementation Plan

- **Status:** Draft for approval; implementation and production enablement are not approved by this document.
- **Decision today:** **GO** for offline/controlled proof of concept with synthetic or explicitly authorized, de-identified test data. **NO-GO** for direct integration or processing real user prescriptions in production.
- **Scope:** Assess the OCR research implementation in [NCKH_Mediacare- at commit 9564318](https://github.com/ken1301/NCKH_Mediacare-/tree/9564318a33dc9cff825c192a9696f3b719926c1d) against the MediCare React Native app and backend.

## 1. Objective and safety boundary

Integrate OCR only as a tool that prepares a **reviewable draft**. OCR output must not independently create a medication schedule, provide a diagnosis or treatment recommendation, or silently fill missing prescription details. A user must confirm the medication facts, and must choose reminder times when the prescription does not specify exact times.

This document records the proposed path and release gates. It does not authorize uploading real prescriptions, retaining OCR data, changing the app's current processing location, or enabling the feature in production.

## 2. Current state and blockers

### MediCare app

The RN flow currently scans an image on-device with ML Kit, sends recognized text to the authenticated OCR parse API after consent, presents parsed medication fields, and then calls the medication-create API. The app-facing OCR DTO and the medication-create request are separate contracts; the OCR result is not itself a valid create request. See [RN OCR API](apps/mobile-rn/src/api/ocr.ts), [OCR screen](apps/mobile-rn/src/screens/OcrScreen.tsx), and [app OCR contract](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/docs/09_APP_OCR_CONTRACT.md).

The current RN save flow needs to be corrected before any OCR provider is connected: it does not collect/send reminder time slots or dose quantity/unit, does not block save while frequency requires review, falls back to CUSTOM for unknown frequency even though scheduling does not support that value, and calculates an inclusive treatment end date with an off-by-one risk.

### Research OCR candidate

The research repository exposes a standalone image-to-OCR endpoint and uses a Windows/GPU-specific local runtime. Its prototype server has no app authentication or per-profile authorization, buffers request bodies without a size limit, and stores plan state in memory. It must not be exposed to real users or wired directly into RN. See [research server](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/src/server.mjs).

The research medication-understanding pipeline creates a draft focused on drug name/strength. Dose, frequency, duration, route, timing, and reminder times are not safely inferred; drafts remain subject to human review. That is appropriate for a prototype but does not yet satisfy the full prescription-to-reminder workflow. See [medication-understanding pipeline](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/src/pipeline/medication-understanding.mjs).

The repository reports multiple OCR runs and a separate structured evaluation. These results are not interchangeable, and the structured metrics cover only a subset of medication fields—not a complete, safety-oriented evaluation of dose, frequency, schedule, or relation errors. The reported test-crop recognition results and evaluation method must be reconciled against a frozen, held-out set before any quality claim is used for release. See [recognition readiness](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/reports/vaipe_p_recognition_readiness.md), [baseline](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/docs/07_VAIPE_BASELINE.md), and [structured evaluator](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/scripts/evaluate-vaipe-structured.mjs).

Dataset authorization also needs reconciliation: project documents describe research authorization, while the license remains unknown and another readiness report records access/provenance as unverified. Research-use status is not production-use approval. See [VAIPE access checklist](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/dataset/VAIPE_ACCESS_CHECKLIST.md).

## 3. Proposed integration architecture

### Recommended first path

1. Keep the current RN ML Kit path as the user-facing baseline.
2. Evaluate the research model offline against ML Kit on the same permitted, prescription-level held-out test set.
3. Do not send real user images to the research prototype. Use synthetic or authorized, de-identified samples for the proof of concept.
4. If the research model is selected, integrate it behind a MediCare-owned adapter and feature flag. RN must never call the research prototype directly.

### Processing-location decision — proposed default

Prefer on-device processing if the candidate can be converted to a supported Android runtime and meet size, latency, memory, and accuracy gates. The candidate's current GPU/Windows prototype does not prove Android readiness.

If server-side OCR is required, treat image upload as a new sensitive-data flow: authenticated MediCare API, explicit purpose-specific consent before upload, profile-level authorization, encrypted transport, short-lived encrypted temporary storage, automatic deletion, and no raw image/OCR text in application logs. Do not make this choice implicitly during model integration.

## 4. App-facing contract and scheduling rules

Keep research-internal entities, relations, catalog candidates, and model scores behind the adapter. The adapter should produce a versioned medication **draft** with, for each field where available:

- the extracted value and original prescription text/evidence;
- source location (line/box) when available;
- a review state and warnings;
- a distinction between prescribed facts and user-selected reminder settings.

Contract rules:

- Preserve the original text; never replace uncertain text with a guessed normalized value.
- Unknown or unsupported frequency must remain unresolved and block schedule creation. Do not map it to DAILY or CUSTOM.
- Do not invent dose, route, duration, or clock times.
- A phrase such as “morning/evening” may support a frequency candidate, but exact reminder times must be selected by the user unless explicitly written on the prescription.
- Keep dispensed total quantity as display/extraction data unless the app medication entity is extended to persist it.
- Compute an inclusive end date as start date + duration days − 1.
- Only create a medication after required fields are reviewed and validated. Keep OCR draft creation separate from the final medication-create request.
- Require explicit user confirmation before saving; retain an audit-safe record of the user's corrections without retaining the source image longer than the approved retention period.

The RN form must use date/time pickers where appropriate, and must distinguish “time prescribed” from “reminder time chosen by the user.”

## 5. Required work and release gates

### Gate A — data and evaluation

- [ ] Record dataset source, version, applicable terms, permitted use, and required citation. Resolve the conflicting access/provenance notes.
- [ ] Freeze a prescription-level train/validation/test split with no source-prescription leakage.
- [ ] Create or obtain independently reviewed reference annotations for the fields being evaluated; record reviewer qualifications and adjudication.
- [ ] Compare the candidate against current ML Kit using identical images, preprocessing policy, and evaluation protocol.
- [ ] Report OCR CER/WER and field-level exact accuracy; medication detection precision/recall; drug-to-instruction relation errors; missing/extra medications; confidence calibration or abstention/coverage; and critical-field error analysis.
- [ ] Pre-agree numeric acceptance thresholds with the product owner and an appropriately qualified medication-domain reviewer before final test evaluation. Do not derive release thresholds after seeing test results.

### Gate B — app contract and safety

- [ ] Repair RN save validation: block unresolved critical fields and unsupported frequency; collect required dose units and user-selected time slots.
- [ ] Apply inclusive duration-date calculation and test timezone/date-boundary cases.
- [ ] Add adapter contract tests for all supported frequency enums, ambiguous/unknown values, PRN, missing fields, duplicate/idempotent requests, and partial user edits.
- [ ] Verify that OCR failure, low-quality image, partial recognition, and cancellation never create or mutate a medication schedule.
- [ ] Keep AI/OCR disabled by default behind an explicit server-controlled release flag until gates pass.

### Gate C — security, privacy, and operations

- [ ] Put any server inference behind MediCare authentication and health-profile authorization; remove direct public access to the research prototype.
- [ ] Require explicit consent for the selected processing location and purpose; record consent version/time and allow cancellation before upload.
- [ ] Enforce request/image size limits, content sniffing, rate/quota limits, worker concurrency limits, timeouts, safe retries, and idempotency.
- [ ] Use ephemeral encrypted storage with guaranteed cleanup; redact image, raw text, tokens, and medication contents from logs and crash reports.
- [ ] Define retention/deletion, access audit, incident response, model/version traceability, monitoring, and a rollback/kill switch.
- [ ] Review third-party model/data rights for the intended product use before production.

### Gate D — production readiness

- [ ] Pass backend integration and API-contract tests.
- [ ] Pass RN tests for review/edit/confirm, permissions, cancellation, offline/error states, and accessibility.
- [ ] Measure end-to-end latency, error rate, memory/CPU/GPU, upload size (if server-side), and operating cost on target devices/hosting.
- [ ] Complete a limited internal pilot using only approved data; review all errors before expanding.
- [ ] Obtain product, security/privacy, and medication-domain sign-off. If any required sign-off or threshold is missing, remain **NO-GO** for production.

## 6. Phased execution plan

| Phase | Work | Exit condition |
|---|---|---|
| 0. Contract and rights | Reconcile data/model provenance, define processing location, freeze app contract and owners | Decisions and permitted test data documented |
| 1. Offline benchmark | Compare candidate with ML Kit on frozen, authorized test data; no app or production traffic | Reproducible report and approved thresholds |
| 2. Safe adapter | Implement adapter, RN review/scheduling corrections, backend validation, and tests behind a disabled flag | Contract and safety tests pass |
| 3. Non-production pilot | Exercise authenticated flow with synthetic/approved de-identified data; verify deletion and monitoring | Security/privacy and domain reviewers accept evidence |
| 4. Production decision | Review gates, operating cost, rollback and support readiness | Explicit go-live approval; otherwise keep disabled |

## 7. Proposed decisions for owner approval

1. **Processing location:** prefer on-device if technically viable; otherwise require a separately approved server-upload flow.
2. **Automation level:** OCR proposes only; user confirms medication facts and reminder times; no automatic schedule creation.
3. **Initial release:** remain disabled in production; begin with offline evaluation and synthetic/de-identified data only.
4. **Quality gates:** numeric thresholds to be agreed before the frozen test run with a qualified medication-domain reviewer.
5. **Data/model rights:** no production use of dataset-derived artifacts until permitted use and provenance are documented.

## 8. References

- [Research app OCR contract](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/docs/09_APP_OCR_CONTRACT.md)
- [Research integration adapter](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/src/integration/app-ocr-contract.mjs)
- [Medication plan schema](https://github.com/ken1301/NCKH_Mediacare-/blob/9564318a33dc9cff825c192a9696f3b719926c1d/schemas/medication_plan.schema.json)
- MediCare sources: \`apps/mobile-rn/src/api/ocr.ts\`, \`apps/mobile-rn/src/screens/OcrScreen.tsx\`, backend OCR and medication create DTO/service.
