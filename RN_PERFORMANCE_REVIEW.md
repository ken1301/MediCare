# RN-V2 performance review — local source gate

Date: 2026-11-04 (latest local closure update)

This review combines source-level checks and local emulator evidence for the
đồ án phase. It does not establish production SLO or cloud performance.

## Findings

| Area | Current evidence | Decision |
| --- | --- | --- |
| Large lists | Notifications uses a virtualized `FlatList` and requests 20 items per server page. A local-only fixture seeds 120 synthetic items; pagination deduplicates overlapping IDs. Device scroll reached item 1. | PASS for this local fixture and screen. Other feeds remain subject to their per-feature source/API bounds; evaluate any unbounded feed before production. |
| Pagination | Notification UI loads subsequent pages at end-reached, blocks duplicate concurrent requests, resets paging on refresh and keeps the existing first-page layout. Jest covers page progression and overlap deduplication. | PASS for Notifications in unit and physical-device runs; other paged clients remain source-contract evidence. |
| WebSocket lifecycle | All three RN STOMP clients send UTF-8 binary frames to preserve the NUL terminator. Consultation reconnected after a local backend stop/start; Family Chat connected and Back/reopen connected again. The synthetic GROUP_CHAT notification opened `Me va Be MediCare` on emulator and the room reported `Đã kết nối`. Deliberate unmount clears callbacks and retry timers. | PASS for local demo route/connectivity and the previously recorded consultation/family lifecycle. No synthetic message was sent. |
| Responsive Login | At 320dp with 150% font scale, portrait and landscape can scroll through Google and Register. Tablet-sized 800dp portrait and 1120dp landscape constrain content to 600dp and center it. Normal 1080x2400 phone composition is retained. | PASS on `emulator-5554`; captures are listed in `RN_DEVICE_UAT_CHECKLIST.md`. |
| Image/native resources | OCR and doctor verification use the native bridge only while an activity request is pending. OCR closes ML Kit recognizer; picker promises are cleared on cancel/error. The RN eKYC entrypoint follows USER applicant → ADMIN approval/revoke; device evidence is recorded in the UAT checklist. | PASS for the local eKYC demo flow. AI/OCR success remains owner-deferred and disabled. |
| Cold start | The measurement helper now requires live Metro, restores ADB reverse ports, waits for an accessible RN screen and fails on a RedBox. Three runs: Activity min/median/max 428/435/440 ms; RN-ready 4,147/4,200/5,426 ms. Metadata: `20261004-113340-cold-start.json`. | PASS as a local debug/Metro measurement. It is not a release-build or production SLO benchmark. The earlier 20261004-051606 result is invalid because Metro was stopped. |
| Image cache | No new remote image cache was introduced in RN-V2; current local baseline mostly uses bounded avatars/assets. | No unbounded cache risk identified; revisit with production image volume. |

## Local RN-6 closure

- No local-demo acceptance gate remains open. Responsive Login and the
  synthetic GROUP_CHAT notification route were completed on 2026-11-04; the
  other device checks and cold-start evidence are recorded in
  `RN_DEVICE_UAT_CHECKLIST.md`.
- AI/OCR remains disabled and owner-deferred. Local debug/Metro results do not
  establish cloud, signed-release or production SLO readiness.
