# Giao diện chat của trợ lý (A4): kế hoạch thực hiện

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Người dùng hỏi và nhờ trợ lý bằng lời trong app, thấy việc đang chạy, rồi xem và xác nhận lịch thuốc hoặc phiếu khám ngay trong cuộc trò chuyện.

**Architecture:** Màn mới `CareAgentScreen` đứng cạnh `AiChatScreen`; màn cũ giữ nguyên hành vi. Hook `useAgentRun` lo việc gửi, hỏi tiến độ mỗi giây, dừng và gửi lại. Hai thẻ bản nháp dùng lại logic của màn quét đơn (`usePrescriptionDraft`, `FollowUpCard`), nên app chỉ có một đường xác nhận cho mỗi loại.

**Tech Stack:** React Native 0.87, React 19, TypeScript, Jest + React Test Renderer; Spring Boot 3.5 (một thay đổi nhỏ).

**Spec:** `docs/superpowers/specs/2026-12-29-care-agent-design.md` · **API:** `docs/ai-chat/01_CONTRACT.md` · **Mockup:** `docs/superpowers/specs/2027-01-01-agent-chat-ui-mockup.html`

## Quyết định cần Kiệt duyệt

1. **Vào thẳng trợ lý.** Nút "Trợ lý sức khỏe" ở Trang chủ mở trợ lý của hồ sơ đang chọn. Chat cũ còn một chạm qua "Hỏi chung". Hồ sơ "Chỉ xem", cờ tắt hoặc máy chủ chưa bật agent: mở chat cũ như hiện nay.
2. **Đồng ý một chạm.** Một màn liệt kê bốn mục dữ liệu đã tick sẵn, bỏ tick được, bấm "Đồng ý và bắt đầu". Không xin tiêm chủng và tăng trưởng, vì chưa công cụ nào dùng.
3. **Chọn sẵn giờ trống đầu tiên** trong buổi trợ lý đã soạn. Giờ hiện ngay trên nút gửi, nên phiếu đúng ý chỉ cần một chạm.
4. **Thoát màn là kết thúc cuộc trò chuyện** và dừng lượt đang chạy. Câu trả lời chứa dữ liệu sức khỏe không được giữ trên máy, giống chế độ hồ sơ hiện nay.
5. **Đổi API theo hướng thêm:** `GET /chat/capabilities` thêm `AGENT` vào `availableModes` khi cờ máy chủ bật. Nhờ đó app không xin đồng ý cho một tính năng đang tắt. Không có migration.

## Global Constraints

- `chat.v2` và màn trợ lý hiện nay giữ nguyên hành vi. Cờ mặc định tắt; tắt cờ thì app như trước.
- AI không lưu, không gửi yêu cầu khám. Chỉ nút trên thẻ mới xác nhận. AI không chẩn đoán, không kê liều.
- Chỉ role `USER`. Hồ sơ "Chỉ xem" không mở được trợ lý.
- Thẻ xác nhận luôn ghi tên người được chăm sóc. Trạng thái luôn có chữ, không chỉ có màu.
- App không tự đưa họ tên vào câu gửi đi: câu gợi ý không chứa tên hồ sơ.
- Không ghi câu hỏi, câu trả lời, tên thuốc hay dị ứng vào log hoặc bộ nhớ máy.
- Màu, chữ, bo góc từ `src/theme/tokens.ts`, thẻ dùng `cardSurface(colors)`. Vùng chạm ≥ 48dp, chữ ≥ 4,5:1, nút chính dùng được ở chữ 200%, mỗi nút có `accessibilityLabel` tiếng Việt.
- Commit message tiếng Anh, thể mệnh lệnh, không thêm dòng ghi công. File LF, chỉ `git add` đúng file đã sửa.
- Không gọi mô hình thật khi Kiệt chưa đồng ý từng lần.

## Review Focus

1. Lưu lịch thuốc trong chat rồi mở lại màn quét: đơn cũ không được chào lưu lần hai (Task 6).
2. Mất mạng lúc gửi rồi bấm gửi lại: không tạo hai lượt (Task 2).
3. App xuống nền 5 phút khi đang chạy rồi mở lại: hiện kết quả đã có, không báo hết giờ (Task 2).
4. Phiên đăng nhập tự gia hạn giữa lượt: cuộc trò chuyện và giờ khám đã chọn còn nguyên (Task 2, 4).
5. Trợ lý soạn phiếu mới khi phiếu cũ còn trên màn: phiếu cũ không bấm gửi được; phiếu đã gửi vẫn ghi "Đã gửi" (Task 5).

## Cấu trúc file

| File trong `apps/mobile-rn` | Trách nhiệm |
| --- | --- |
| `src/api/agent.ts` (mới) | Ba lệnh gọi `/agent/*` và kiểu dữ liệu |
| `src/screens/useAgentRun.ts` (mới) | Danh sách lượt, gửi, hỏi tiến độ, dừng, gửi lại |
| `src/screens/useAllergyTicks.ts` (mới) | Tick xác nhận dị ứng, tách từ `OcrScreen` |
| `src/components/SafetyActions.tsx` (mới) | Gọi 115 và Đặt khám, tách từ `AiChatScreen` |
| `src/components/AgentMedicationCard.tsx` (mới) | Thẻ lịch thuốc trong chat |
| `src/components/AgentDraftCard.tsx` (mới) | Tải bản nháp theo mã, chọn đúng thẻ, xử lý nháp hết hiệu lực |
| `src/screens/AgentConsent.tsx` (mới) | Màn đồng ý một chạm |
| `src/screens/CareAgentScreen.tsx` (mới) | Ghép các phần trên |
| `src/components/FollowUpCard.tsx` | Nhận phiếu đã soạn sẵn |

---

### Task 1: Máy chủ báo trợ lý có bật hay không

**Files:**
- Modify: `apps/backend/src/main/java/com/medicare/backend/features/aichat/controller/AiChatController.java`, `apps/backend/src/main/java/com/medicare/backend/features/careagent/CareAgentFeature.java`, `docs/ai-chat/01_CONTRACT.md`
- Test: `apps/backend/src/test/java/com/medicare/backend/features/aichat/controller/AiChatControllerTest.java`

**Interfaces — Produces:** `CareAgentFeature.isEnabled(): boolean`; `availableModes` là `[GENERAL, PROFILE, AGENT]` khi chat sẵn sàng và cờ agent bật.

- [ ] **Bước 1: Test đỏ.** `capabilitiesListAgentOnlyWhenItsFlagIsOn`: chat sẵn sàng + cờ bật → đúng ba mode theo thứ tự trên; cờ tắt → `[GENERAL, PROFILE]`; cờ agent bật nhưng chat chưa sẵn sàng → rỗng.
  Run (tại `apps/backend`): `./mvnw.cmd test -Dtest=AiChatControllerTest` · Expected: FAIL ở test mới.
- [ ] **Bước 2: Sửa code**, thêm `CareAgentFeature` vào constructor của controller, ghi mode mới vào contract.
- [ ] **Bước 3:** Chạy lại lệnh trên. Expected: PASS.
- [ ] **Bước 4: Commit** `Report whether the care agent is available`

### Task 2: Gửi câu hỏi và theo dõi lượt chạy

**Files:**
- Create: `src/api/agent.ts`, `src/screens/useAgentRun.ts`
- Modify: `src/api/aiChat.ts`
- Test: `__tests__/agentApi.test.ts`, `__tests__/useAgentRun.test.tsx`

**Interfaces — Produces:**

```ts
// src/api/aiChat.ts
// ChatCapabilities.availableModes: (ChatMode | 'AGENT')[]; ChatMode giữ nguyên vì màn cũ không gửi AGENT
// ChatPurpose thêm 'AI_AGENT_ASSIST'; ChatDataCategory thêm 'MEDICATION_LOG' | 'DOCTOR_AVAILABILITY'

// src/api/agent.ts
type AgentRun = {
  runId: number; conversationId: number;
  status: 'RUNNING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';
  stage?: string | null; reply?: string | null; followUpQuestions: string[];
  needsDoctor: boolean; needsEmergency: boolean; incomplete: boolean;
  draftIds: number[]; errorCode?: string | null;
};
type AgentMessage = { message: string; profileId: number; conversationId?: number; prescriptionDraftId?: number };
sendAgentMessage(accessToken: string, body: AgentMessage, idempotencyKey: string, familyId?: number | null): Promise<AgentRun>
getAgentRun(accessToken: string, runId: number, familyId?: number | null): Promise<AgentRun>
cancelAgentRun(accessToken: string, runId: number, familyId?: number | null): Promise<AgentRun>

// src/screens/useAgentRun.ts
type AgentTurn = { key: string; question: string; run?: AgentRun; error?: string; canRetry: boolean };
useAgentRun(o: { accessToken: string; profileId: number; familyId?: number | null; prescriptionDraftId?: number; onConsentLost: () => void }):
  { turns: AgentTurn[]; isRunning: boolean; stageText: string | null; isReconnecting: boolean;
    send(question: string): void; retry(): void; stop(): void }
```

Quyết định:
- Hỏi tiến độ mỗi 1.000 ms, lượt sau chỉ bắt đầu khi lượt trước trả lời. App ở nền thì ngừng; về lại thì hỏi ngay rồi mới xét hết giờ.
- Quá 75 giây mà máy chủ vẫn báo `RUNNING`: gọi hủy, hiện lỗi hết giờ. Máy chủ tự dừng ở 60 giây; 15 giây dư cho lượt phải chờ hàng đợi.
- Hỏi tiến độ lỗi mạng: giữ lượt, sau ba lần liên tiếp bật `isReconnecting`.
- Gửi lại dùng **khóa cũ** khi không có câu trả lời hoặc lỗi 5xx khác 503. Dùng **khóa mới** khi lượt `FAILED`, lỗi 503 hoặc 4xx, vì khóa cũ chỉ trả lại đúng lỗi đó.
- Token đọc qua `ref`; đổi token không khởi động lại gì. Gỡ màn khi đang chạy thì gọi hủy, bỏ qua lỗi.
- 403 hoặc `CONSENT_REVOKED`: gọi `onConsentLost`. 409 khi hỏi tiến độ: bỏ `conversationId`, câu sau mở cuộc mới.

Chữ tiến độ: `THINKING` "Đang suy nghĩ…" · `get_medication_schedule` "Đang xem lịch thuốc…" · `get_dose_history` "Đang xem lịch sử uống…" · `find_doctor_slots` "Đang tìm bác sĩ còn chỗ…" · `check_prescription` "Đang đối chiếu đơn…" · `prepare_medication_draft` "Đang soạn lịch thuốc…" · `prepare_booking_draft` "Đang soạn phiếu khám…" · khác: "Đang xử lý…". Trước khi có `stage`: "Đang gửi…", hiện ngay lúc bấm.

Chữ lỗi: `AI_UNAVAILABLE` "Trợ lý chưa trả lời được. Bạn thử lại nhé." · `TIMEOUT` và quá 75 giây "Việc này lâu hơn dự kiến nên đã dừng. Bạn thử lại hoặc hỏi ngắn hơn." · `BUSY` "Trợ lý đang bận. Thử lại sau ít phút." · `ACCESS_LOST` "Bạn không còn quyền với hồ sơ này." (không cho gửi lại) · `INTERRUPTED`, `INTERNAL` "Có lỗi khi xử lý. Bạn thử lại nhé." · không có mạng "Chưa gửi được. Kiểm tra kết nối rồi thử lại." · 4xx: câu của máy chủ.

- [ ] **Bước 1: Test API đỏ.** `agentApi.test.ts`: đúng đường dẫn, method, header khóa và `familyId` cho cả ba lệnh.
- [ ] **Bước 2: Test hook đỏ** (`jest.useFakeTimers`, mock `src/api/agent`):
  - `shows progress at once, then the answer`: ngay sau `send` `stageText` là "Đang gửi…"; sau một nhịp là "Đang xem lịch thuốc…"; sau `COMPLETED` `isRunning` là `false` và có `reply`.
  - `keeps the conversation and the attached prescription on the next question`.
  - `resends with the same key after a lost answer`: lần gửi đầu ném `new Error()`; hai lần gọi có cùng khóa, một lượt trong `turns`.
  - `resends with a new key after a failed run` và `after a 503`.
  - `ignores a second send while running`.
  - `stop shows the answer when it had already arrived`: hủy trả `COMPLETED` → có câu trả lời, không ghi đã dừng.
  - `returning after five minutes shows the finished answer`: AppState nền rồi trở lại, máy chủ trả `COMPLETED` → không có lỗi, không gọi hủy.
  - `gives up after 75 seconds and cancels`.
  - `a renewed token keeps the turn`: đổi `accessToken` giữa lượt → không gửi thêm, lần hỏi sau dùng token mới.
  - `leaving cancels the running turn`; `reports lost consent`; `a poll error does not end the turn`.

  Run (tại `apps/mobile-rn`): `npx jest --runInBand agentApi useAgentRun` · Expected: FAIL vì thiếu module.
- [ ] **Bước 3: Viết code.**
- [ ] **Bước 4:** Chạy lại lệnh trên. Expected: PASS.
- [ ] **Bước 5: Commit** `Add the care agent client and run hook`

### Task 3: Thẻ lịch thuốc

**Files:**
- Create: `src/screens/useAllergyTicks.ts`, `src/components/AgentMedicationCard.tsx`
- Modify: `src/screens/usePrescriptionDraft.ts`, `src/screens/OcrScreen.tsx`
- Test: `__tests__/AgentMedicationCard.test.tsx`; giữ xanh `OcrPrescriptionDraft`, `PrescriptionCheckCard`

**Interfaces — Produces:**

```ts
useAllergyTicks(check?: PrescriptionCheckResult | null): { matches: number[]; acknowledged: number[]; hasAllTicks: boolean; toggle(index: number): void }
usePrescriptionDraft(...).open(draft: ActionDraft): void   // dùng nháp đã có, không tạo nháp mới
AgentMedicationCard(p: { colors; accessToken: string; profileId: number; familyId?: number | null; profileName: string;
  draft: ActionDraft; onSaved(): void; onClosed(status: 'CANCELLED' | 'EXPIRED'): void; onEdit(): void; onOpenSchedule(): void })
```

Quyết định: dòng tóm tắt mỗi thuốc lấy từ `CreateMedicationRequest` (giờ uống hoặc "Khi cần", số ngày). Khai dị ứng cũng đi qua `onEdit`, vì màn quét đã có phần này. Máy chủ báo kết quả đổi thì hiện kết quả mới, bỏ tick cũ và cần bấm lại.

- [ ] **Bước 1: Test đỏ.**
  - `names the person, the start date and every medicine`: có "Lịch thuốc cho Bé Na · chưa lưu", "2 thuốc, bắt đầu 02/01/2027"; nút "Lưu 2 thuốc cho Bé Na".
  - `needs the allergy tick before saving`: nút tắt; tick "Tôi đã hỏi bác sĩ hoặc dược sĩ về thuốc này" → xác nhận gửi đúng `acceptedCheckHash` và `acknowledgedAllergyItems`.
  - `asks again when the check changed`: 409 và nháp còn `PENDING` → "Kết quả đối chiếu đã thay đổi. Vui lòng xem lại.", tick bị bỏ.
  - `a repeated save after a lost answer shows it was saved once`.
  - `reports an expired draft`; `offers the schedule after saving`.

  Run: `npx jest --runInBand AgentMedicationCard` · Expected: FAIL.
- [ ] **Bước 2:** Tách `useAllergyTicks` khỏi `OcrScreen`, viết thẻ.
- [ ] **Bước 3:** `npx jest --runInBand AgentMedicationCard OcrPrescriptionDraft PrescriptionCheckCard OcrScreen` · Expected: PASS.
- [ ] **Bước 4: Commit** `Add the medicine draft card for the agent chat`

### Task 4: Phiếu khám soạn sẵn

**Files:**
- Modify: `src/api/actionDrafts.ts`, `src/components/FollowUpCard.tsx`
- Test: `__tests__/FollowUpCard.test.tsx`

**Interfaces — Produces:**

```ts
type BookingSuggestion = { doctorId: number; requestType: BookingRequestType; date?: string | null; shift?: 'MORNING' | 'AFTERNOON' | null };
FollowUpDates.suggestion?: BookingSuggestion | null
// FollowUpCard: followUp thành tùy chọn; onSkip thành tùy chọn (không có thì ẩn "Để sau")
prepared?: { draftId: number; suggestion: BookingSuggestion; onSent(): void; onClosed(status: 'CANCELLED' | 'EXPIRED'): void }
```

Quyết định khi có `prepared`:
- Không tạo nháp; xác nhận đúng `draftId`. Bỏ khối trích đơn; đầu thẻ ghi "Phiếu khám cho {tên} · chưa gửi".
- Bác sĩ lấy từ `suggestion`. Không có trong trang đầu thì tải tiếp các trang; hết trang vẫn không có thì để người dùng chọn, ghi "Bác sĩ này hiện không nhận lịch. Chọn bác sĩ khác."
- Chỉ hiện giờ thuộc `shift`; bấm "Thay đổi" thì hiện đủ. Chọn sẵn giờ đầu tiên còn chỗ và chưa qua. Người dùng đã chọn giờ thì tải lại chỗ trống không đổi giờ đó, trừ khi giờ đó hết chỗ.
- Nút "Gửi yêu cầu lúc 14:00"; tư vấn trực tuyến: "Gửi yêu cầu tư vấn". Cả buổi hết chỗ: "Buổi này đã hết chỗ. Chọn buổi hoặc ngày khác.", nút gửi tắt.
- Nháp không còn `PENDING`: gọi `onClosed`, không tự tạo nháp thay thế.
- Không có `prepared` thì thẻ y như hiện nay.

- [ ] **Bước 1: Test đỏ.**
  - `sends the prepared booking with one tap`: hiện bác sĩ, ngày, 14:00 đã chọn; một lần bấm → `createActionDraft` không được gọi, `confirmActionDraft` nhận đúng `draftId`, `doctorId`, `preferredAt`.
  - `offers only the prepared shift until the user changes it`; `picks the next free hour when the first is full or past`; `says so when the shift is full`.
  - `finds a doctor beyond the first page`; `asks for another doctor when the prepared one is gone`.
  - `keeps the hour the user chose when the token is renewed`.
  - `a replaced booking closes instead of sending`: 409 và `CANCELLED` → `onClosed('CANCELLED')`, không gọi `createActionDraft`.

  Run: `npx jest --runInBand FollowUpCard` · Expected: test mới FAIL, 12 test cũ PASS.
- [ ] **Bước 2: Viết code.**
- [ ] **Bước 3:** Chạy lại. Expected: PASS toàn bộ.
- [ ] **Bước 4: Commit** `Let the follow-up card confirm a prepared booking`

### Task 5: Màn trợ lý

**Files:**
- Create: `src/components/SafetyActions.tsx`, `src/components/AgentDraftCard.tsx`, `src/screens/AgentConsent.tsx`, `src/screens/CareAgentScreen.tsx`
- Modify: `src/screens/AiChatScreen.tsx` (chỉ đổi chỗ import), `src/api/aiChat.ts`
- Test: `__tests__/CareAgentScreen.test.tsx`, `__tests__/AgentDraftCard.test.tsx`; giữ xanh `AiChatScreen`, `AiChatSafety`

**Interfaces — Consumes:** Task 2, 3, 4. **Produces:**

```ts
// SafetyActions.tsx: SafetyActions (props như hiện nay), callEmergency(), emergencySigns
// aiChat.ts: isLiveChatConsent(consent, purpose, noticeVersion, profileId?) — chuyển từ AiChatScreen
AgentDraftCard(p: { colors; accessToken; profileId; familyId?; profileName; draftId: number; isSuperseded: boolean;
  onLoaded(type: ActionDraft['type']): void;   // để màn biết nháp nào cùng loại
  onEditPrescription?(): void; onOpenSchedule(): void; onMedicationSaved(): void })
CareAgentScreen(p: { colors; accessToken: string; profileId: number; familyId?: number | null; profileName: string;
  prescriptionDraftId?: number; onBack(): void; onOpenGeneral(): void; onOpenBooking(): void; onOpenSchedule(): void;
  onEditPrescription?(chatDraftId: number): void; onMedicationSaved(): void })
```

Quyết định:
- Mở màn: tải `capabilities` và `getChatConsents(token, undefined, familyId)` cùng lúc. Không có `AGENT` trong `availableModes` thì gọi `onOpenGeneral` ngay. Lỗi mạng: thông báo, "Thử lại", "Hỏi chung", khối gọi 115.
- Đồng ý: xin `AI_CHAT_MESSAGE_PROCESSING` trước nếu chưa có, rồi `AI_AGENT_ASSIST` với các mục còn tick. Phần nào đã cấp thì lần bấm lại không xin nữa; mỗi phần giữ khóa của nó. Bỏ hết tick thì nút tắt, ghi "Chọn ít nhất một mục."
- Bốn mục: `MEDICATION_SCHEDULE`, `MEDICATION_LOG`, `BASIC_HEALTH` ("Dị ứng thuốc và thông tin sức khỏe cơ bản"), `DOCTOR_AVAILABILITY`. Màn ghi nhà cung cấp, khu vực, thời gian lưu và link chính sách từ `capabilities`, cùng hạn 24 giờ.
- "Dừng dùng hồ sơ" thu hồi `AI_AGENT_ASSIST`, xóa cuộc trò chuyện trên màn, về màn đồng ý với chữ "Đã dừng. Trợ lý không còn xem hồ sơ này." Thu hồi lỗi thì vẫn dừng lượt, ẩn cuộc trò chuyện, hiện "Thử dừng lại".
- `needsEmergency`: thẻ đỏ "Cần cấp cứu ngay" và nút "Gọi 115" là thứ duy nhất trong lượt, không hiện bản nháp hay câu gợi ý, đọc ngay bằng `accessibilityLiveRegion="assertive"`. `needsDoctor`: thêm nút "Đặt khám". `incomplete`: ghi "Trợ lý chưa xem được hết dữ liệu nên câu trả lời có thể thiếu."
- Câu gợi ý lúc trống: "Hôm nay uống thuốc gì?", "Tuần này có liều nào chưa ghi nhận?", "Tìm bác sĩ còn chỗ ngày mai". Có đơn kèm: "Đơn này có gì cần lưu ý?", "Bắt đầu đơn này từ ngày mai", "Tìm bác sĩ còn chỗ ngày mai". Lượt cuối hiện tối đa ba câu hỏi tiếp.
- Đang chạy: vẫn gõ được, nút "Gửi" đổi thành "Dừng". Lượt đã dừng ghi "Đã dừng."
- Thẻ nháp: `isSuperseded` khi lượt sau có nháp cùng loại. Màn biết loại qua `onLoaded`. Nháp cũ chưa xác nhận: một dòng "Phiếu này đã được thay bằng phiếu mới bên dưới." Nháp đã xác nhận giữ "Đã gửi" hoặc "Đã lưu". Hết hạn: "Phiếu đã hết hạn. Bạn nhờ trợ lý soạn lại nhé."

- [ ] **Bước 1: Test đỏ.**
  - `AgentDraftCard`: `loads the draft and offers a retry`; `shows the right card for each type`; `a superseded draft cannot be confirmed`; `a sent booking stays sent when superseded`; `an expired draft says to ask again`.
  - `CareAgentScreen`:
    - `one tap grants both consents with the four categories`: hai lời gọi đúng thứ tự, đúng mục; sau đó ô nhập hiện ra.
    - `does not ask again for a consent that is live`; `a failed second consent is retried alone`; `an unticked category is not granted`.
    - `opens the general chat when the server has no agent`.
    - `starter questions never contain the profile name`.
    - `an emergency shows only the warning and the 115 button`: `draftIds: [9]` → không tải nháp.
    - `stopping profile use revokes, clears the conversation and asks again`; `a failed revoke hides the conversation and can be retried`.
    - `typing is possible while the agent works and the button stops it`.
    - `an answer without drafts or follow-ups shows only the reply`.

  Run: `npx jest --runInBand CareAgentScreen AgentDraftCard` · Expected: FAIL.
- [ ] **Bước 2:** Chuyển phần dùng chung ra khỏi `AiChatScreen`, chạy `npx jest --runInBand AiChat`. Expected: PASS như trước.
- [ ] **Bước 3: Viết màn và thẻ.**
- [ ] **Bước 4:** `npx jest --runInBand CareAgentScreen AgentDraftCard AiChat` · Expected: PASS.
- [ ] **Bước 5: Commit** `Add the care agent chat screen`

### Task 6: Nối vào app và màn quét đơn

**Files:**
- Modify: `App.tsx`, `src/navigation/backNavigation.ts`, `src/screens/OcrScreen.tsx`
- Test: `__tests__/App.test.tsx`, `__tests__/backNavigation.test.ts`, `__tests__/OcrPrescriptionDraft.test.tsx`

**Interfaces — Consumes:** `CareAgentScreen`. **Produces:** overlay `'care-agent'`; `resolveBackAction` nhận thêm `agentOpenedFromScan?: boolean`; `OcrScreen` nhận thêm `onAskAgent?: (draftId: number) => void`.

Quyết định:
- Trang chủ mở `'care-agent'` khi hai cờ `AI_CHAT_FEATURE_ENABLED`, `CARE_AGENT_FEATURE_ENABLED` bật, role `USER`, `canEdit` và có `profileId`. Còn lại mở `'ai-chat'`. Đổi người chăm sóc, gia đình hoặc tài khoản thì đóng cả hai.
- Màn quét: khi đơn đã đối chiếu xong và chưa lưu, có nút chữ "Hỏi trợ lý về đơn này" dưới nút lưu. Trợ lý dùng đúng hồ sơ và gia đình của màn quét. Quay lại thì về màn quét, đơn còn nguyên nhờ bản lưu mã hóa.
- Lưu thuốc trong chat xong (`onMedicationSaved`): xóa bản lưu của màn quét qua `prescriptionStore(...).save(null)`, hủy nháp gốc bằng `cancelActionDraft` (lỗi thì bỏ qua, nháp tự hết hạn). Nút quay lại khi đó về lịch thuốc.
- "Sửa trong đơn" (`onEditPrescription`): hủy nháp trong chat rồi về màn quét. Màn quét hủy không được nháp thì vẫn mở, vì nháp chat không còn hiện ở đâu. Ngày bắt đầu đã đổi trong chat không mang theo; màn quét có sẵn ô ngày.

- [ ] **Bước 1: Test đỏ.**
  - `App`: `home opens the agent for a profile the user may edit`; `a view-only profile opens the general chat`; `the flag off keeps the present assistant`; `a doctor never opens the agent`; `switching the care recipient closes the agent`.
  - `App`: `a prescription saved in the chat is not offered again by the scan`: sau khi lưu, `prescriptionStore.save` nhận `null`, `cancelActionDraft` nhận mã nháp gốc, quay lại thì tới lịch thuốc.
  - `backNavigation`: từ trợ lý mở bằng màn quét → `'ocr'`; mở từ Trang chủ → đóng.
  - `OcrPrescriptionDraft`: `offers the agent only for a checked prescription`: ẩn khi còn thẻ đang mở, đang đối chiếu, đã lưu hoặc không có `onAskAgent`.

  Run: `npx jest --runInBand App.test backNavigation OcrPrescriptionDraft` · Expected: test mới FAIL.
- [ ] **Bước 2: Viết code.**
- [ ] **Bước 3:** Chạy song song `npx tsc --noEmit`, `npm run lint`, `npm test -- --runInBand`. Expected: cả ba đạt, 648 test cũ còn nguyên.
- [ ] **Bước 4: Commit** `Open the care agent from home and from a scan`

### Task 7: Chạy trên emulator

**Files:** Modify: `docs/ai-chat/01_CONTRACT.md` nếu có chỗ lệch; ghi chú tiến độ của Kiệt (không commit).

Dùng **AI giả**: một container tạm trên mạng của compose, bí danh `medicare-ai`, trả sẵn kịch bản cho `/ai/agent/step`. Script nằm ở `D:\ClaudeData`, xóa sau khi xong. Không gọi OpenAI. Dữ liệu tạo ra lúc thử được dọn, đối chiếu số dòng từng bảng trước và sau.

- [ ] **Bước 1:** Build lại backend, bật hai cờ ở app và máy chủ, bật AI giả.
- [ ] **Bước 2: USER**, đếm số chạm và chụp màn hình từng mục:
  - Đồng ý lần đầu: từ Trang chủ tới gửi câu đầu ≤ 3 chạm.
  - "Hôm nay uống thuốc gì?": chữ tiến độ hiện dưới 1 giây.
  - Đặt khám chiều mai: từ lúc phiếu hiện tới "Đã gửi" 1 chạm; lịch có trong danh sách khám.
  - Đơn mẫu → "Hỏi trợ lý về đơn này" → đổi ngày bắt đầu → lưu; mở lại màn quét không còn đơn cũ, lịch thuốc không trùng.
  - "Bé khó thở, môi tím": có thẻ đỏ; nút 115 mở màn quay số, **không bấm gọi**.
  - Dừng giữa lượt; tắt mạng lúc gửi rồi gửi lại; xuống nền rồi mở lại; thu hồi quyền.
- [ ] **Bước 3:** Chữ 200%, giao diện tối, TalkBack đọc được cảnh báo và tiến độ. So với mockup, sửa chỗ lệch.
- [ ] **Bước 4: DOCTOR và ADMIN** đăng nhập, đi qua các tab chính, không có lối vào trợ lý. **Tắt cờ agent:** Trang chủ mở chat cũ.
- [ ] **Bước 5:** Bộ test backend đầy đủ, chia hai nửa song song. Expected: 0 lỗi.
- [ ] **Bước 6:** Dọn AI giả và dữ liệu thử. Commit phần sửa (nếu có) `Polish the care agent chat after the emulator run`

Sau Task 7: một người rà độc lập cả nhánh, sửa lỗi đáng kể, rồi **hỏi Kiệt** trước khi chạy vài câu với mô hình thật. Lần chạy đó kiểm luôn hai phần mới qua test: thuốc uống khi cần và đổi phiếu khám.

## Không làm trong A4

Bộ 60 việc chấm điểm (A5); thẻ nhắc ở Trang chủ (A6); giọng nói; lưu lịch sử trò chuyện; chuyển lời nhắc tái khám của đơn sang chat (người dùng vẫn nhờ được bằng câu "Đặt tái khám").
