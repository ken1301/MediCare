# 01 — Contract AI Chat V2

**Trạng thái:** contract mục tiêu; một phần RN/BE đã được triển khai nhưng đường gửi `chat.v2` và AI service chưa có. Đường dẫn public bên dưới tính từ `RN_API_BASE_URL`, hiện mặc định `/api/v1`. Không dùng chung `consentGiven` cũ sau khi chuyển sang V2. JSON public dùng `camelCase`; JSON nội bộ BE→AI cũng dùng `camelCase` để tránh alias âm thầm. Tất cả thời gian ISO-8601 UTC.

## Invariant

1. `GENERAL` không truy vấn health profile, medication, vaccination hoặc dữ liệu gia đình. Chỉ dùng câu hỏi người dùng nhập + knowledge snippets đã duyệt. Không tự phát hiện `profileId` từ lịch sử chat.
2. `PROFILE` yêu cầu `profileId`, quyền đọc hồ sơ **và** grant `AI_CHAT_PROFILE_CONTEXT` còn hiệu lực cho đúng principal, family, profile. Không có grant thì 403; không hạ xuống GENERAL trong cùng request.
3. Mọi request gọi AI phải có grant `AI_CHAT_MESSAGE_PROCESSING` còn hiệu lực; nếu không có, client chỉ cho xem FAQ tĩnh. Không coi hành động gõ tin là một grant.
4. Session khóa cứng `ownerUserId`, `mode`, `familyId` (nullable nếu hồ sơ cá nhân), `profileId` (chỉ PROFILE), `noticeVersion`. Một session không đổi mode/profile/family; chuyển ngữ cảnh tạo session mới. Không truyền lịch sử từ PROFILE sang GENERAL.
5. Grant có phạm vi thời gian, trạng thái và `consentVersion`; kiểm tra lại trước mỗi lần lấy context, trước khi gọi AI, trước khi lưu/trả response và trước khi đọc session/cached response. Lệnh thu hồi chặn các lần xử lý tiếp theo và vô hiệu các session PROFILE tương ứng.
6. AI service không được tự truy cập hồ sơ. Client không được truyền raw profile context, SQL hay prompt hệ thống. Provider và logs không nhận bearer/JWT của người dùng.

## Trạng thái và grant

`purpose`: `AI_CHAT_MESSAGE_PROCESSING` hoặc `AI_CHAT_PROFILE_CONTEXT`. `mode`: `GENERAL` hoặc `PROFILE`. `dataCategories` V1 chỉ gồm enum `BASIC_HEALTH`, `MEDICATION_SCHEDULE`, `VACCINATION_SCHEDULE`; không cấp mặc định `FREE_TEXT_NOTES`, ảnh, địa chỉ, liên hệ khẩn cấp, chat bác sĩ hoặc hồ sơ người khác. `BASIC_HEALTH` cho phép tuổi theo năm, dị ứng, bệnh nền nếu câu hỏi cần; không chuyển họ tên/ngày sinh chính xác. Chưa có category nào thì không gửi dữ liệu hồ sơ.

V1 grant gắn principal + purpose + profile/family đã chọn, có hạn tối đa 24 giờ và có thể thu hồi sớm. Khi đổi family/profile hoặc logout, RN xóa context ngay và gọi BE thu hồi grant/đóng session; BE không dựa vào thao tác client này để quyết định quyền của request khác. **Hạn chế hiện tại:** nếu logout offline, BE chưa nhận yêu cầu thu hồi; `/auth/logout` hiện chỉ tiêu thụ refresh token, không bảo đảm vô hiệu access token còn hạn. Vì vậy local demo dùng expiry + recheck, còn trước dữ liệu thật phải bổ sung binding grant với auth session có thể thu hồi ở server hoặc cơ chế tương đương, và test logout offline/stolen token. BE lưu audit grant/revoke bền vững nhưng không xem audit record đã hết hạn là quyền còn hiệu lực. Với người phụ thuộc, trước khi cho phép grant phải có chính sách xác định người đại diện hợp lệ; thiếu chính sách thì PROFILE cho hồ sơ đó trả 403. Thời hạn 24 giờ là quyết định sản phẩm kỹ thuật cho local V1, cần được rà lại cùng notice trước dữ liệu thật.

## Public endpoints

Mọi endpoint AI động yêu cầu Bearer user token và feature flag; `GET /chat/knowledge` có thể phục vụ nội dung chung tĩnh khi AI flag off, nhưng không nhận prompt. `X-Family-Id` chỉ gửi nếu đang trong family context. Không tiết lộ sự tồn tại của profile/session lạ trong thông báo lỗi.

| Endpoint | Tác dụng | Thành công |
|---|---|---|
| `GET /chat/capabilities` | Phiên bản notice, mode khả dụng, provider/region/retention đã công bố ở mức không nhạy cảm, feature state. `availableModes` có thêm `AGENT` khi cờ trợ lý bật. | 200 |
| `GET /chat/knowledge` | FAQ chung có nguồn, phiên bản, không đọc profile. | 200 |
| `GET /chat/consents?profileId=...` | Trạng thái grant của principal hiện tại; không trả consent của người khác. | 200 |
| `POST /chat/consents` | Tạo grant sau UI giải thích và opt-in rõ; idempotent theo request key. | 201 hoặc 200 nếu replay hợp lệ |
| `DELETE /chat/consents/{id}` | Thu hồi; chỉ grant thuộc principal; vô hiệu session liên quan. | 204 |
| `POST /chat/send` | Gửi câu hỏi theo đúng mode, session hoặc tạo mới. | 200 |
| `GET /chat/sessions?cursor=...` | Danh sách session của principal, metadata tối thiểu; filter mode/profile tùy chọn. | 200 |
| `GET /chat/sessions/{id}/messages` | Lịch sử phân trang, recheck quyền/mode/consent trước đọc PROFILE. | 200 |
| `DELETE /chat/sessions/{id}` | Yêu cầu xóa lịch sử AI của mình theo retention policy; không xóa hồ sơ y tế. | 204 hoặc trạng thái yêu cầu đang xử lý |

`POST /chat/consents` body ví dụ:

```json
{
  "purpose": "AI_CHAT_PROFILE_CONTEXT",
  "profileId": 42,
  "dataCategories": ["BASIC_HEALTH", "MEDICATION_SCHEDULE"],
  "noticeVersion": "ai-chat-notice.v1",
  "acknowledged": true
}
```

`AI_CHAT_MESSAGE_PROCESSING` phải có `profileId: null`, `dataCategories: []`. BE lấy `grantorUserId` từ auth, `familyId` từ context đã xác thực, provider/region/retention từ cấu hình được phê duyệt, không nhận các trường này từ client. Phản hồi grant: `id`, `purpose`, `profileId`, `dataCategories`, `grantedAt`, `expiresAt`, `revokedAt`, `noticeVersion`.

`POST /chat/send` body và response trong `ApiResponse.data`:

```json
{
  "message": "Lịch uống thuốc hôm nay của mẹ có gì?",
  "mode": "PROFILE",
  "profileId": 42,
  "conversationId": null
}
```

```json
{
  "conversationId": 9001,
  "messageId": 9102,
  "modeApplied": "PROFILE",
  "contextProfileId": 42,
  "reply": "Theo lịch đã lưu, có một mục cần kiểm tra...",
  "structured": {
    "schemaVersion": "chat.v2",
    "intent": "medication_guidance",
    "summary": "Thông tin dựa trên lịch đã lưu, không phải chỉ định mới.",
    "advice": ["Đối chiếu nhãn thuốc hoặc hỏi bác sĩ nếu lịch không khớp."],
    "riskLevel": "low",
    "followUpQuestions": [],
    "recommendedActions": [],
    "safety": {"needsDoctor": false, "needsEmergency": false, "disclaimer": "AI hỗ trợ thông tin; không thay thế bác sĩ."},
    "sourceRefs": ["profile:medication:201", "kb:medication-safety:v3"]
  },
  "sources": [
    {"ref": "profile:medication:201", "kind": "PROFILE", "title": "Lịch thuốc đã lưu", "updatedAt": "2026-11-10T08:00:00Z"},
    {"ref": "kb:medication-safety:v3", "kind": "KNOWLEDGE", "title": "Sử dụng thuốc an toàn", "url": "https://example.org/approved-source", "reviewedAt": "2026-10-01"}
  ]
}
```

Các giá trị trong ví dụ là synthetic, `example.org` chỉ là placeholder; nội dung knowledge thật phải được duyệt trước khi dùng. `sources` chỉ chứa mục đã thật sự được BE cấp cho AI; BE kiểm tra mọi `sourceRef` AI trả về thuộc allowlist và bỏ/không hiển thị claim không có căn cứ. `GENERAL` trả `contextProfileId: null`, không bao giờ có source `PROFILE`.

### Mã lỗi ổn định

Giữ envelope lỗi hiện có `success/message`; thêm `code` ổn định nếu cần. `401 AUTH_REQUIRED`, `403 CHAT_CONSENT_REQUIRED`, `403 PROFILE_CONSENT_REQUIRED`, `403 PROFILE_ACCESS_DENIED`, `409 CHAT_CONTEXT_MISMATCH`, `409 CONSENT_REVOKED`, `409 REQUEST_IN_PROGRESS`, `422 VALIDATION_ERROR`, `429 AI_QUOTA_EXCEEDED`, `503 AI_UNAVAILABLE`. Với profile không thuộc quyền, ưu tiên 404/not-found chung nếu convention security BE hiện tại dùng như vậy; FE chỉ hiển thị thông báo không tiết lộ profile.

Không trả nội dung provider exception, prompt, token hoặc profile data trong lỗi. Timeout sau khi provider đã nhận request là trạng thái không chắc chắn: retry chỉ với cùng idempotency key; BE không gọi provider lần hai nếu yêu cầu cũ còn đang xử lý.

## Contract BE → AI service (nội bộ, không cho RN gọi)

`POST /ai/chat` với service bearer. AI service nhận context **đã được BE lọc**, không nhận `consentId`, `userId` hay DB credentials. Phản hồi dùng `chat.v2`; BE không tin AI service về quyền và phải kiểm tra output lại.

```json
{
  "schemaVersion": "chat.v2",
  "mode": "PROFILE",
  "message": "Lịch uống thuốc hôm nay của mẹ có gì?",
  "locale": "vi-VN",
  "knowledgeSnippets": [{"ref": "kb:medication-safety:v3", "title": "Sử dụng thuốc an toàn", "text": "Nội dung đã duyệt..."}],
  "profileContext": {
    "profileRef": "subject",
    "asOf": "2026-11-11T03:00:00Z",
    "facts": [{"ref": "profile:medication:201", "category": "MEDICATION_SCHEDULE", "label": "Lịch thuốc đã lưu", "value": "...", "updatedAt": "2026-11-10T08:00:00Z"}]
  }
}
```

Trong `GENERAL`, `profileContext` phải là `null` hoặc không có; AI service từ chối payload có context khác null. `PROFILE` có thể nhận `facts: []` và phải nói thiếu dữ liệu. Không đưa tên người, ngày sinh chính xác, email/điện thoại/địa chỉ, nội dung các thành viên khác vào context. `profileRef` chỉ là nhãn trong request, không phải ID DB. Giới hạn text 4.000 ký tự, facts tổng độ dài và snippet count bằng cấu hình; reject quá giới hạn, không cắt âm thầm làm thay đổi ý nghĩa y tế. Không cho model phát sinh lệnh ghi dữ liệu.

## Tương thích và chuyển đổi

- `chat.v1` và `consentGiven` đang tồn tại trong BE/Python. Phát triển V2 sau flag; không chấp nhận `consentGiven=true` như grant V2. Sau khi RN V2 hoạt động, loại field cũ qua migration có kiểm thử; không mở endpoint v1 cho dữ liệu thật.
- Các session cũ không có `mode`/`profileId`: gắn `LEGACY` và chỉ hiển thị/cho xóa theo policy riêng, **không** dùng làm prompt V2 và không coi là GENERAL tự động. Local synthetic có thể dọn dữ liệu test bằng migration/routine có phạm vi rõ.
- Không thay OCR consent hoặc `/ai/ocr/...`; mọi thay đổi ở AI Chat chỉ thuộc namespace chat.

## Trợ lý chăm sóc (`agent.v1`)

Mode thứ ba của phiên chat là `AGENT`. Nó chỉ đi qua `/agent/*`; `POST /chat/send` từ chối mode này. Khác `PROFILE`, trợ lý không nhận sẵn hồ sơ mà xin từng công cụ, và BE quyết định có chạy hay không.

**Đồng ý.** Cần cả `AI_CHAT_MESSAGE_PROCESSING` và `AI_AGENT_ASSIST` cho đúng hồ sơ. `AI_AGENT_ASSIST` cần ít nhất một nhóm dữ liệu và nhận thêm hai nhóm riêng: `MEDICATION_LOG` (nhật ký uống thuốc) và `DOCTOR_AVAILABILITY` (tìm bác sĩ, soạn phiếu khám). Thu hồi grant làm phiên mất hiệu lực và lượt đang chạy dừng ở bước kế tiếp.

**Cờ.** Cần `APP_FEATURE_CARE_AGENT_ENABLED` và đủ điều kiện sẵn sàng của AI chat; thiếu một trong hai thì cả ba endpoint trả 404.

| Endpoint | Tác dụng | Thành công |
|---|---|---|
| `POST /agent/messages` | Nhận câu hỏi và chạy nền. Bắt buộc `X-Idempotency-Key`; gửi lại cùng khóa trả đúng lượt cũ. | 202 |
| `GET /agent/runs/{id}` | Tiến độ hoặc kết quả của một lượt. | 200 |
| `POST /agent/runs/{id}/cancel` | Dừng lượt; câu trả lời đến muộn bị bỏ. | 200 |

Chỉ vai trò `USER`. Body gửi: `message` (≤ 4.000 ký tự), `profileId`, `conversationId?`, `prescriptionDraftId?` (bản nháp đơn đã rà, đang chờ xác nhận).

```json
{
  "runId": 12, "conversationId": 9001,
  "status": "COMPLETED", "stage": null,
  "reply": "Hôm nay còn Paracetamol 1 viên lúc 20:00.",
  "followUpQuestions": ["Lịch ngày mai có gì?"],
  "needsDoctor": false, "needsEmergency": false, "incomplete": false,
  "draftIds": [], "errorCode": null
}
```

- `status`: `RUNNING`, `COMPLETED`, `FAILED`, `CANCELLED`. Khi đang chạy, `stage` là `THINKING` hoặc tên công cụ.
- `errorCode`: `AI_UNAVAILABLE`, `TIMEOUT`, `CONSENT_REVOKED`, `ACCESS_LOST`, `BUSY`, `INTERRUPTED`, `INTERNAL`.
- `incomplete: true`: hết thời gian hoặc AI lỗi giữa chừng; `reply` chỉ gồm những gì công cụ đã tìm được.
- `draftIds` là bản nháp chờ xác nhận. Chỉ `POST /action-drafts/{id}/confirm` do người dùng bấm mới lưu lịch thuốc hoặc gửi yêu cầu khám.
- Lỗi khi gửi: 400 thiếu khóa hoặc đơn không còn chờ; 403 thiếu đồng ý hoặc quyền; 409 lượt trước chưa xong, khóa đã dùng cho nội dung khác, hoặc phiên hết hiệu lực; 429 hết lượt; 503 quá tải.

**Khẩn cấp** được kiểm ở BE trước hạn mức và trước AI. Lượt trả về ngay ở trạng thái `COMPLETED` với `needsEmergency: true`, đồng thời dừng lượt đang chạy của phiên. Nếu chính mô hình nhận ra dấu hiệu nguy hiểm, BE thay cả câu trả lời bằng lời cảnh báo gọi 115 cố định.

**Giới hạn mỗi lượt:** 4 lần gọi công cụ, 25 giây, tham số sai được sửa một lần. Quyền và đồng ý được kiểm lại trước mỗi lần gọi AI, mỗi công cụ và trước khi lưu câu trả lời.

**BE → AI service:** `POST /ai/agent/step`, mỗi lần đúng một bước: gọi một công cụ hoặc trả lời. AI service không giữ trạng thái. Payload không có mã hồ sơ, tên người bệnh, tên bác sĩ hay mã bản nháp; bác sĩ được gọi là `doctor_1`, `doctor_2` và BE thay lại tên trước khi trả cho app. Sáu công cụ: `get_medication_schedule`, `get_dose_history`, `find_doctor_slots`, `check_prescription`, `prepare_medication_draft`, `prepare_booking_draft`. Lịch thuốc trả riêng `asNeeded` cho thuốc chỉ uống khi cần, vì chúng không có giờ. Trong một cuộc trò chuyện chỉ có một phiếu khám chờ xác nhận: phiếu soạn sau hủy phiếu trước; nếu phiếu trước vừa được gửi trong lúc soạn thì phiếu mới bị bỏ. Khi có phiếu đang chờ và người dùng cho phép nhóm `DOCTOR_AVAILABILITY`, payload có thêm `pendingBooking` (mã bác sĩ, hình thức, ngày, thứ, buổi) để mô hình đổi được phiếu đó; không có thì trường này bị bỏ hẳn. AI service tự thêm bảng ngày và thứ của 14 ngày tới vào prompt; nếu phiếu soạn ra rơi vào thứ khác với thứ người dùng nêu, BE trả lại cho mô hình sửa một lần.

**Lớp kiểm câu trả lời ở BE:** ngày đi liền với "hôm nay" luôn được sửa về đúng ngày Việt Nam; liều chỉ được giữ khi công cụ vừa trả đúng liều đó cho đúng thuốc đang nhắc; câu đổi/ngưng thuốc và chẩn đoán bị thay bằng lời khuyên hỏi bác sĩ; câu "đã lưu", "đã đặt lịch" bị thay khi người dùng chưa xác nhận. `agent_runs` chỉ lưu tên công cụ, kết quả thành/lỗi, thời gian và mã lỗi.
