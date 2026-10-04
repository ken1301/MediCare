# RN-V2 performance review — local source gate

Date: 2026-10-04

This is a source-level review for the local đồ án phase. It is not a claim of
device benchmark or production SLO evidence.

## Findings

| Area | Current evidence | Decision |
| --- | --- | --- |
| Large lists | Notifications uses a virtualized `FlatList` and requests 20 items per server page. A local-only fixture seeds 120 synthetic items; pagination deduplicates overlapping IDs. Device scroll reached item 1. | PASS for this local fixture and screen. Other feeds remain subject to their per-feature source/API bounds; evaluate any unbounded feed before production. |
| Pagination | Notification UI loads subsequent pages at end-reached, blocks duplicate concurrent requests, resets paging on refresh and keeps the existing first-page layout. Jest covers page progression and overlap deduplication. | PASS for Notifications in unit and physical-device runs; other paged clients remain source-contract evidence. |
| WebSocket lifecycle | All three RN STOMP clients send UTF-8 binary frames to preserve the NUL terminator. Consultation reconnected after a local backend stop/start; Family Chat connected and Back/reopen connected again. Deliberate unmount clears callbacks and retry timers. | PASS for physical consultation reconnect and family cleanup. GroupChat binary frame behavior is unit-tested; the device route still lacks a synthetic `GROUP_CHAT` notification fixture. |
| Image/native resources | OCR and doctor verification use the native bridge only while an activity request is pending. OCR closes ML Kit recognizer; picker promises are cleared on cancel/error. The RN eKYC entrypoint now follows legacy USER-applicant → ADMIN approval flow. | Accept source contract; pending eKYC device evidence remains open until the applicant fixture is submitted. |
| Cold start | The measurement helper now requires live Metro, restores ADB reverse ports, waits for an accessible RN screen and fails on a RedBox. Three runs: Activity min/median/max 428/435/440 ms; RN-ready 4,147/4,200/5,426 ms. Metadata: `20261004-113340-cold-start.json`. | PASS as a local debug/Metro measurement. It is not a release-build or production SLO benchmark. The earlier 20261004-051606 result is invalid because Metro was stopped. |
| Image cache | No new remote image cache was introduced in RN-V2; current local baseline mostly uses bounded avatars/assets. | No unbounded cache risk identified; revisit with production image volume. |

## Remaining before RN-6 sign-off

- Review the complete P0 screenshot set against `RN_V2_BASELINE/` at small or
  landscape dimensions and with large system text; the connected Xiaomi run
  used a 1080x2400 override and did not cover those variants.
- Exercise the GroupChat notification route on device after a synthetic
  `GROUP_CHAT` notification fixture is available. The fixture currently has
  the 120 performance items and an appointment notification only.
- Camera/gallery denial and cancellation, consultation hardware Back, Google
  offline, USER eKYC submission/ADMIN approval, role isolation/logout, online
  consultation reconnect, Family Chat Back/reopen, 120-item scroll, and a
  three-run cold launch now have local evidence in ignored
  `RN_RUNTIME_EVIDENCE/`.
- Keep production performance evidence separate; no cloud deployment or
  release-build SLO is implied by these local results.
