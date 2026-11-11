# 01 — Contract AI Chat V2

**Trạng thái:** lát cắt local `GENERAL` có consent theo principal, session/history, xóa lịch sử, retention cấu hình được, tối đa 8 tin trước trong prompt, và nguồn allowlist tối thiểu cho an toàn thuốc trong structured response `chat.v2`. `PROFILE`, knowledge rộng đã qua rà soát lâm sàng và chọn giữa nhiều session chưa triển khai. Feature flags vẫn tắt mặc định; cần migration V46–V47 khi bật local. Đường dẫn public bên dưới tính từ `RN_API_BASE_URL`, hiện mặc định `/api/v1`. JSON public dùng `camelCase`; JSON nội bộ BE→AI cũng dùng `camelCase`. Tất cả thời gian ISO-8601 UTC.

## Invariant

1. `GENERAL` không truy vấn health profile, medication, vaccination hoặc dữ liệu gia đình. Chỉ dùng câu hỏi người dùng nhập + knowledge snippets đã duyệt. Không tự phát hiện `profileId` từ lịch sử chat.
2. `PROFILE` yêu cầu `profileId`, quyền đọc hồ sơ **và** grant `AI_CHAT_PROFILE_CONTEXT` còn hiệu lực cho đúng principal, family, profile. Không có grant thì 403; không hạ xuống GENERAL trong cùng request.
3. Mọi request gọi AI phải có grant `AI_CHAT_MESSAGE_PROCESSING` còn hiệu lực; nếu không có, client chỉ cho xem FAQ tĩnh. Grant này thuộc principal người dùng, áp dụng qua các family context, không gắn `familyId`, `profileId` hay category. Không coi hành động gõ tin là một grant.
4. Session khóa cứng `ownerUserId`, `mode`, `familyId` (nullable nếu hồ sơ cá nhân), `profileId` (chỉ PROFILE), `noticeVersion`. Một session không đổi mode/profile/family; chuyển ngữ cảnh tạo session mới. Không truyền lịch sử từ PROFILE sang GENERAL.
5. Grant có phạm vi thời gian, trạng thái và `consentVersion`; kiểm tra lại trước mỗi lần lấy context, trước khi gọi AI, trước khi lưu/trả response và trước khi đọc session/cached response. Lệnh thu hồi chặn các lần xử lý tiếp theo và vô hiệu các session PROFILE tương ứng.
6. AI service không được tự truy cập hồ sơ. Client không được truyền raw profile context, SQL hay prompt hệ thống. Provider và logs không nhận bearer/JWT của người dùng.

## Trạng thái và grant

`purpose`: `AI_CHAT_MESSAGE_PROCESSING` hoặc `AI_CHAT_PROFILE_CONTEXT`. `mode`: `GENERAL` hoặc `PROFILE`. `AI_CHAT_MESSAGE_PROCESSING` là grant theo principal, không theo family, profile hay category; notice phải giải thích rằng chính câu hỏi tự nhập vẫn có thể chứa dữ liệu cá nhân/sức khỏe. `AI_CHAT_PROFILE_CONTEXT` gắn với principal, family (nếu có), profile và các category đã chọn. `dataCategories` V1 chỉ gồm enum `BASIC_HEALTH`, `MEDICATION_SCHEDULE`, `VACCINATION_SCHEDULE`; không cấp mặc định `FREE_TEXT_NOTES`, ảnh, địa chỉ, liên hệ khẩn cấp, chat bác sĩ hoặc hồ sơ người khác. `BASIC_HEALTH` cho phép tuổi theo năm, dị ứng, bệnh nền nếu câu hỏi cần; không chuyển họ tên/ngày sinh chính xác. Chưa có category nào thì không gửi dữ liệu hồ sơ.

Grant V1 có hạn tối đa 24 giờ và có thể thu hồi sớm. `AI_CHAT_MESSAGE_PROCESSING` có `subjectProfileId: null`, `familyId: null`, `dataCategories: []`; `AI_CHAT_PROFILE_CONTEXT` gắn với profile/family đã xác thực và category đã chọn. Provider, processing region hoặc retention policy thay đổi theo cách làm notice cũ sai thì grant liên quan phải hết hiệu lực và cần consent theo notice/policy version mới trước lượt tiếp theo. Khi đổi family/profile hoặc logout, RN xóa context ngay và gọi BE thu hồi grant/đóng session; BE không dựa vào thao tác client này để quyết định quyền của request khác. **Hạn chế hiện tại:** nếu logout offline, BE chưa nhận yêu cầu thu hồi; `/auth/logout` hiện chỉ tiêu thụ refresh token, không bảo đảm vô hiệu access token còn hạn. Vì vậy local demo dùng expiry + recheck, còn trước dữ liệu thật phải bổ sung binding grant với auth session có thể thu hồi ở server hoặc cơ chế tương đương, và test logout offline/stolen token. BE lưu audit grant/revoke bền vững nhưng không xem audit record đã hết hạn là quyền còn hiệu lực. Với người phụ thuộc, trước khi cho phép grant phải có chính sách xác định người đại diện hợp lệ; thiếu chính sách thì PROFILE cho hồ sơ đó trả 403. Thời hạn 24 giờ là quyết định sản phẩm kỹ thuật cho local V1, cần được rà lại cùng notice trước dữ liệu thật.

## Public endpoints

Mọi endpoint AI động yêu cầu Bearer user token và feature flag; `GET /chat/knowledge` có thể phục vụ nội dung chung tĩnh khi AI flag off, nhưng không nhận prompt. `X-Family-Id` chỉ gửi nếu đang trong family context. Không tiết lộ sự tồn tại của profile/session lạ trong thông báo lỗi. `POST /chat/send` và `POST /chat/consents` bắt buộc có `X-Idempotency-Key` duy nhất cho mỗi thao tác logic (1–128 ký tự sau trim). BE chuẩn hóa key và lưu `keyHash = SHA-256(operation || ':' || normalizedKey)` để cùng key ở endpoint khác nhau không xung đột; scope hiệu lực là principal + endpoint/operation + key. Cùng scope + payload chuẩn hóa replay kết quả nếu quyền/session/consent vẫn hợp lệ; nếu quyền đã đổi, từ chối replay. Cùng key với payload khác trả `409 IDEMPOTENCY_KEY_REUSED`. Key đang chạy trả `409 REQUEST_IN_PROGRESS`. Không log key hoặc payload thô. `DELETE` thu hồi consent là idempotent theo resource và không cần key.

| Endpoint | Tác dụng | Thành công |
|---|---|---|
| `GET /chat/capabilities` | Phiên bản notice, mode khả dụng, provider/region/retention đã công bố ở mức không nhạy cảm, feature state. | 200 |
| `GET /chat/knowledge` | FAQ chung có nguồn, phiên bản, không đọc profile. | 200 |
| `GET /chat/consents` | Trạng thái grant của principal hiện tại; không trả consent của người khác. | 200 |
| `POST /chat/consents` | Tạo grant sau UI giải thích và opt-in rõ; bắt buộc `X-Idempotency-Key`. | 201 hoặc 200 nếu replay hợp lệ |
| `DELETE /chat/consents/{id}` | Thu hồi grant thuộc principal; không tự xóa lịch sử đã lưu. | 204 |
| `POST /chat/send` | Gửi câu hỏi theo đúng mode, session hoặc tạo mới; bắt buộc `X-Idempotency-Key`. | 200 |
| `GET /chat/sessions` | Danh sách session active của principal, metadata tối thiểu. | 200 |
| `GET /chat/sessions/{id}/messages` | Lịch sử phân trang; structured safety được giữ lại khi tải lại. | 200 |
| `DELETE /chat/sessions/{id}` | Xóa ngay tin nhắn, structured response và cache idempotency liên quan của session thuộc principal. | 204 |

Trong GENERAL, BE tự lấy tối đa 8 tin gần nhất từ đúng session và gửi cùng lượt hiện tại; RN không thể tự gửi lịch sử tùy ý. Session không hoạt động sẽ bị xóa sau `APP_AI_CHAT_HISTORY_RETENTION_DAYS` ngày (mặc định 30). Retention provider/backup nằm ngoài TTL của MediCare và cần policy provider riêng.

`POST /chat/consents` body ví dụ:

```json
{
  "purpose": "AI_CHAT_PROFILE_CONTEXT",
  "profileId": 42,
  "dataCategories": ["BASIC_HEALTH", "MEDICATION_SCHEDULE"],
  "noticeVersion": "ai-chat-notice.v2",
  "acknowledged": true
}
```

`AI_CHAT_MESSAGE_PROCESSING` phải có `profileId: null`, `familyId: null`, `dataCategories: []`. BE lấy `grantorUserId` từ auth; provider/region/retention lấy từ cấu hình đã phê duyệt, không nhận các trường này từ client. `AI_CHAT_PROFILE_CONTEXT` lấy family từ context đã xác thực và profile/category từ request sau khi kiểm tra quyền. Phản hồi grant: `id`, `purpose`, `profileId`, `familyId`, `dataCategories`, `grantedAt`, `expiresAt`, `revokedAt`, `noticeVersion`.

Body tạo grant `AI_CHAT_MESSAGE_PROCESSING` dùng `profileId: null`, `familyId: null` và `dataCategories: []`; `familyId` không thuộc grant này. Body grant PROFILE dùng `profileId` và danh sách category. Hai loại grant độc lập, không thay thế nhau. Cả hai request tạo grant đều cần header `X-Idempotency-Key`.

```json
{
  "purpose": "AI_CHAT_MESSAGE_PROCESSING",
  "profileId": null,
  "dataCategories": [],
  "noticeVersion": "ai-chat-notice.v2",
  "acknowledged": true
}
```

`POST /chat/send` body và response trong `ApiResponse.data`; gửi header `X-Idempotency-Key: <random-unique-key>`:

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
    "sourceRefs": ["fact:1", "kb:medication-safety:v3"]
  },
  "sources": [
    {"ref": "fact:1", "kind": "PROFILE", "title": "Lịch thuốc đã lưu", "updatedAt": "2026-11-10T08:00:00Z"},
    {"ref": "kb:medication-safety:v3", "kind": "KNOWLEDGE", "title": "Sử dụng thuốc an toàn", "url": "https://example.org/approved-source", "reviewedAt": "2026-10-01"}
  ]
}
```

Các giá trị trong ví dụ là synthetic, `example.org` chỉ là placeholder; nội dung knowledge thật phải được duyệt trước khi dùng. `fact:1` là alias opaque chỉ có hiệu lực trong một request AI; không mã hóa primary key/profile ID trong ref gửi cho model. BE giữ mapping nội bộ theo request và chỉ dựng metadata nguồn từ mapping đó. `sources` chỉ chứa mục đã thật sự được BE cấp cho AI; BE kiểm tra mọi `sourceRef` AI trả về thuộc allowlist và bỏ/không hiển thị claim không có căn cứ. `GENERAL` trả `contextProfileId: null`, không bao giờ có source `PROFILE`.

Quy tắc an toàn của response: `riskLevel=emergency` bắt buộc `safety.needsEmergency=true`; `safety.needsEmergency=true` bắt buộc `riskLevel=emergency`, `safety.needsDoctor=true` và có action `go_emergency`. FE phải hiển thị cảnh báo/action này nổi bật, không chỉ render `reply` hoặc disclaimer.

### Mã lỗi ổn định

Giữ envelope lỗi hiện có `success/message`; thêm `code` ổn định nếu cần. `400 IDEMPOTENCY_KEY_REQUIRED`, `401 AUTH_REQUIRED`, `403 CHAT_CONSENT_REQUIRED`, `403 PROFILE_CONSENT_REQUIRED`, `403 PROFILE_ACCESS_DENIED`, `409 CHAT_CONTEXT_MISMATCH`, `409 CONSENT_REVOKED`, `409 IDEMPOTENCY_KEY_REUSED`, `409 REQUEST_IN_PROGRESS`, `409 REQUEST_OUTCOME_UNKNOWN`, `422 VALIDATION_ERROR`, `429 AI_QUOTA_EXCEEDED`, `503 AI_UNAVAILABLE`. Với profile không thuộc quyền, ưu tiên 404/not-found chung nếu convention security BE hiện tại dùng như vậy; FE chỉ hiển thị thông báo không tiết lộ profile.

Không trả nội dung provider exception, prompt, token hoặc profile data trong lỗi. Timeout sau khi provider đã nhận request là trạng thái không chắc chắn: retry chỉ với cùng idempotency key; BE không gọi provider lần hai nếu yêu cầu cũ còn đang xử lý. Nếu trạng thái upstream không thể xác định sau khi lease xử lý hết hạn, cùng key trả `REQUEST_OUTCOME_UNKNOWN` và không gọi lại provider; RN báo kết quả chưa xác định, cho người dùng kiểm tra lịch sử rồi chỉ tạo request mới khi họ chủ động gửi lại.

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
    "facts": [{"ref": "fact:1", "category": "MEDICATION_SCHEDULE", "label": "Lịch thuốc đã lưu", "value": "...", "updatedAt": "2026-11-10T08:00:00Z"}]
  }
}
```

Trong `GENERAL`, `profileContext` phải là `null` hoặc không có; AI service từ chối payload có context khác null. `PROFILE` có thể nhận `facts: []` và phải nói thiếu dữ liệu. Không đưa tên người, ngày sinh chính xác, email/điện thoại/địa chỉ, nội dung các thành viên khác vào context. `profileRef` chỉ là nhãn trong request, không phải ID DB. Giới hạn text 4.000 ký tự, facts tổng độ dài và snippet count bằng cấu hình; reject quá giới hạn, không cắt âm thầm làm thay đổi ý nghĩa y tế. Không cho model phát sinh lệnh ghi dữ liệu.

## Tương thích và chuyển đổi

- `chat.v1` và `consentGiven` đang tồn tại trong BE/Python. Phát triển V2 sau flag; không chấp nhận `consentGiven=true` như grant V2. Sau khi RN V2 hoạt động, loại field cũ qua migration có kiểm thử; không mở endpoint v1 cho dữ liệu thật.
- Các session cũ không có `mode`/`profileId`: gắn `LEGACY` và chỉ hiển thị/cho xóa theo policy riêng, **không** dùng làm prompt V2 và không coi là GENERAL tự động. Local synthetic có thể dọn dữ liệu test bằng migration/routine có phạm vi rõ.
- Không thay OCR consent hoặc `/ai/ocr/...`; mọi thay đổi ở AI Chat chỉ thuộc namespace chat.
