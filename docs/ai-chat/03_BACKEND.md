# 03 — Backend Java/Spring

Nguồn chuẩn contract: [01_CONTRACT.md](01_CONTRACT.md). Source hiện hành ở `apps/backend/src/main/java/com/medicare/backend/features/aichat/`, gateway `features/ai/AiGatewayClient.java`, health profile `features/healthprofile/` và quyền gia đình `features/family/util/FamilySecurityUtil.java`. Không thay OCR hoặc booking/chat bác sĩ.

## Thứ tự xử lý một lượt chat

```text
1. Auth principal + role USER + feature flag.
2. Parse request, bắt buộc kiểm tra `X-Idempotency-Key`, rồi kiểm tra session mode/family/profile.
3. Kiểm tra grant AI_CHAT_MESSAGE_PROCESSING còn hiệu lực.
4. Nếu PROFILE: xác thực active family + quyền đúng profile + grant AI_CHAT_PROFILE_CONTEXT
   + category được phép; nếu người phụ thuộc thì kiểm tra quyền đại diện.
5. Kiểm tra quota trước truy vấn private data/provider call.
6. Đọc context bằng query có scope; tóm tắt/loại dữ liệu dư theo allowlist.
7. Lấy knowledge snippets đã duyệt; tạo request nội bộ chỉ có dữ liệu tối thiểu.
8. Kiểm tra grant/policy lần nữa, gửi AI service, validate chat.v2 và sourceRefs.
9. Kiểm tra grant/policy/session/context epoch lần cuối; nếu đã thu hồi/đổi context,
   bỏ phản hồi, không lưu nội dung và trả lỗi trạng thái phù hợp.
10. Lưu message + response metadata; trả về đúng modeApplied/profileId.
```

Không giữ transaction DB mở trong lúc chờ provider. Dùng trạng thái/phiên bản consent (`consentVersion` hoặc `revocationEpoch`) để phát hiện thay đổi giữa bước 4 và 8. Revocation được commit trước khi request in-flight có thể trả về; nếu revocation tranh chấp, lock hoặc compare-and-set trong transaction lưu response. Gọi provider đã bắt đầu có thể không hủy được, vì vậy thông báo cho người dùng và xử lý retention là bắt buộc; không tuyên bố đã rút dữ liệu vừa gửi đi.

## Migration DB đề xuất

Tạo Flyway V tiếp theo sau migration cao nhất **ở thời điểm implement**, không hard-code số trong docs. Dùng DB PostgreSQL hiện tại; không tạo bản sao hồ sơ riêng trong AI DB.

### `ai_chat_consents`

`id bigint PK`, `grantor_user_id FK users`, `subject_profile_id FK health_profiles NULL`, `family_id FK families NULL`, `purpose varchar(40)`, `data_categories jsonb NOT NULL DEFAULT []`, `notice_version varchar(80)`, `provider_policy_version varchar(80)`, `granted_at timestamptz`, `expires_at timestamptz`, `revoked_at timestamptz NULL`, `created_at`, `updated_at`, `version` cho optimistic lock. Check constraint: `AI_CHAT_MESSAGE_PROCESSING` ⇒ `subject_profile_id NULL`, `family_id NULL` và categories rỗng; `AI_CHAT_PROFILE_CONTEXT` ⇒ `subject_profile_id NOT NULL` và categories không rỗng (family null chỉ khi hồ sơ cá nhân, ngoài family); `expires_at > granted_at`. Index cho `(grantor_user_id, purpose, subject_profile_id, revoked_at, expires_at)` và `(subject_profile_id, purpose)`; tránh unique constraint buộc ghi đè lịch sử grant/revoke. Chỉ một grant active per principal+purpose+profile/family; chống tạo trùng bằng transaction và constraint phù hợp (expiry động không thể là partial-index predicate). **Trước dữ liệu thật**, bổ sung auth-session binding có thể thu hồi ở server; không coi `refresh token` logout hiện tại là đã thu hồi mọi access token/AI grant.

Phạm vi grant: `AI_CHAT_MESSAGE_PROCESSING` là principal-wide, không thay đổi theo `X-Family-Id`; nó cho phép xử lý nội dung người dùng tự nhập. `AI_CHAT_PROFILE_CONTEXT` được ràng buộc với principal + profile + family đã xác thực (nếu có) + categories. Grant đọc profile/family không thay thế consent AI. Không dùng `profileId`, `familyId` từ client để tự gán grantor hoặc suy ra đại diện.

`provider_policy_version` trỏ tới snapshot bất biến do BE quản lý, gồm provider, processing region và retention policy version đã được đưa vào notice. Không nhận snapshot này từ client. Nếu provider/region/retention thay đổi trọng yếu, grant có notice/policy version cũ phải hết hiệu lực trước request tiếp theo.

Audit grant/revoke metadata riêng: actor, subject, purpose, notice version, category list, event time, client correlation ID và kết quả kiểm tra quyền. Không lưu prompt hoặc health facts trong audit. Quyền đọc consent: grantor của mình; quyền ADMIN support chỉ theo quy trình riêng, không mặc định đọc nội dung chat. Quyền cấp consent cho hồ sơ phụ thuộc phải tách khỏi `ProfilePrivacyGrant`: grant chia sẻ đọc hồ sơ **không** đại diện cho consent AI.

### `ai_chat_sessions` / `ai_chat_messages`

Thêm `mode`, `subject_profile_id`, `family_id`, `message_consent_id`, `profile_consent_id`, `context_epoch`, `notice_version`, `status` (`ACTIVE`, `CLOSED`, `REVOKED`, `LEGACY`), `last_activity_at`. Giữ `user_id` owner. Index `(user_id, status, last_activity_at)` và `(subject_profile_id, status)` cho revoke. Không tái sử dụng `findByUserIdAndStatus(... ACTIVE)` hiện tại vì nó không phân biệt mode/profile/family; tạo session đúng scope hoặc truyền sessionId rõ.

Messages hiện lưu `content TEXT` nguyên văn; trong V2 cần chính sách mã hóa at rest/backup, retention, xóa/export, quyền đọc và có thể lưu `structured`/`source_refs` đã validate. Không lưu toàn bộ context snapshot hoặc provider request trong bảng messages. Lịch sử PROFILE bị khóa sau thu hồi quyền đọc hồ sơ; chính sách xóa/giữ lịch sử phải được định nghĩa và giải thích trong notice. Legacy messages trước V2 không được đưa vào prompt V2.

V2 bắt buộc `X-Idempotency-Key` cho `POST /chat/send` và `POST /chat/consents`; key 1–128 ký tự sau trim, scope duy nhất theo principal + endpoint/operation. Lưu `keyHash = SHA-256(operation || ':' || normalizedKey)` để unique constraint hiện tại theo `(user_id, key_hash)` giữ được scope theo operation mà không lưu key thô. Cùng key với payload chuẩn hóa giống nhau replay kết quả nếu quyền/session/consent vẫn hợp lệ; nếu quyền đã đổi thì từ chối replay. Cùng key với payload khác trả `409 IDEMPOTENCY_KEY_REUSED`; key đang xử lý trong thời hạn lease trả `409 REQUEST_IN_PROGRESS`. `POST /chat/consents` hash cả purpose, profile/family scope, categories và notice version. Send hash cả message, mode, profile/family, session, notice version và principal binding. Không log key hoặc payload thô.

Tách `processing_lease_until` khỏi `expires_at` retention của record; lưu thêm `provider_started_at`, và migration phải mở rộng status check constraint. Lease dài hơn tổng deadline provider/backend cộng khoảng đệm cấu hình. Khi lease hết hạn trước dispatch, worker có thể claim lại an toàn; sau khi dispatch bắt đầu mà kết quả chưa được lưu, đánh dấu `UNKNOWN_UPSTREAM`, không tự gọi provider lần nữa. Cùng key ở trạng thái này trả `409 REQUEST_OUTCOME_UNKNOWN`; FE không tự sinh key mới. Các trạng thái V2 tối thiểu: `IN_PROGRESS`, `COMPLETED`, `FAILED_SAFE`, `UNKNOWN_UPSTREAM`. Lỗi được xác định chắc chắn xảy ra trước dispatch có thể retry cùng key; timeout sau dispatch mặc định là unknown.

`ai_chat_idempotency_records.response_json` hiện giữ response JSON 24 giờ. V2 không trả cached PROFILE response nếu consent hết hạn/bị thu hồi hoặc context epoch khác; trước khi replay vẫn phải kiểm tra quyền/session/consent hiện hành. Lưu cached response tối thiểu và áp dụng thời hạn ngắn/retention do policy quyết định. Retry sau timeout phải có trạng thái xử lý rõ, không gọi provider hai lần khi claim vẫn `IN_PROGRESS`.

## Policy và context builder

`FamilySecurityUtil.checkCanReadHealthProfile` là điểm tái sử dụng để kiểm tra quyền đọc nhưng **chưa đủ** để cấp AI consent. Trong family profile, membership hiện có thể cho quyền đọc; luật cấp consent AI cho trẻ/người phụ thuộc cần dịch vụ riêng. Không suy ra quyền đại diện từ `isChild` hoặc vai trò family. Nếu chưa định nghĩa bằng chứng đại diện, trả `PROFILE_ACCESS_DENIED` cho profile phụ thuộc khi dùng dữ liệu thật.

Thiết kế `AiChatPolicyService.authorize(principal, mode, profileId, familyId, purpose, now)` và `ProfileContextBuilder.build(profileId, categories, resolvedIntent)` chỉ BE gọi. Trước khi truy vấn repository, một router xác định intent bằng quy tắc BE có phiên bản từ tin nhắn hiện tại; không dùng `intent` do model trả về để quyết định dữ liệu cần đọc. Router chỉ được thu hẹp categories trong grant, không mở rộng. Intent không rõ hoặc ngoài mapping thì không đọc profile facts và yêu cầu làm rõ; không tự chuyển PROFILE sang GENERAL. Query repository phải có `profile_id`, family scope và điều kiện xóa mềm; không load cả object graph rồi lọc ở prompt. V1 allowlist:

| Category | Dữ liệu có thể chuyển nếu liên quan | Loại trừ |
|---|---|---|
| BASIC_HEALTH | Nhóm tuổi, dị ứng, bệnh nền đã nhập, `asOf` | Tên, ngày sinh chính xác, số điện thoại, địa chỉ, emergency contact, `notes` tự do. |
| MEDICATION_SCHEDULE | Thuốc/lịch/liều **đã lưu** của một profile, trạng thái và ngày cập nhật | Ảnh toa gốc, đơn của profile khác, tự suy ra liều mới. |
| VACCINATION_SCHEDULE | Mũi đã ghi/lịch đã lưu của một profile, ngày cập nhật | Dữ liệu trẻ khác, lời khuyên lịch tiêm tự động chưa được kiểm duyệt. |

Nếu không có dữ liệu đúng category, gửi facts rỗng và buộc model trả trạng thái thiếu dữ liệu; không bù bằng hỏi DB rộng hơn. Không gửi `FREE_TEXT_NOTES` V1 vì có thể chứa thông tin người thứ ba hoặc prompt injection. Nếu sau này cần, tạo category, consent và kiểm soát riêng. Context facts có `ref`, `label`, `value`, `updatedAt`; `ref` opaque trong AI service, mapping nội bộ BE để dựng `sources` không lộ ID thô. Giới hạn số bản ghi, ký tự, token và độ tuổi dữ liệu; lỗi quá giới hạn trả fail closed, không cắt giữa liều/ngày.

`resolvedIntent` chỉ là tín hiệu chọn query tối thiểu, không phải quyền truy cập. Tập categories thực tế là giao giữa mapping intent và categories đã consent; khi phân loại không chắc chắn dùng tập rỗng. AI service/provider không bao giờ quyết định truy vấn nào được chạy.

Kho kiến thức chung: metadata `id`, `title`, `sourceUrl`, `sourceOrganization`, `version`, `reviewedAt`, `reviewer`, `activeFrom/Until`, `contentHash`, `text`. Chỉ `published` và chưa hết kỳ review được retrieval; truy vấn GENERAL không cần profile repo. V1 dùng tập FAQ/snippets nhỏ đã kiểm duyệt, không cần vector DB. Khi thêm RAG phải kiểm tra tenant filters, prompt injection, quyền nguồn và cập nhật/xóa embeddings.

## Controller/service/gateway thay đổi

- `AiChatController`: endpoint consent/capabilities/knowledge/session; `@PreAuthorize` USER cho send và consent; errors ổn định. Flag public và flag Python phải đồng bộ. `GET knowledge` có thể phục vụ khi AI flag off theo policy product.
- `ChatRequest`: thay `consentGiven` bằng `mode`, `profileId` nullable, `conversationId`; Bean Validation cross-field. Không nhận context/body tuỳ ý. Từ chối request thiếu `X-Idempotency-Key` trước quota/provider call.
- `ProviderAiChatServiceImpl`: tách orchestration, policy, session, repository, context builder; tránh một method chứa hết logic. `getSessionMessages` cũng reauthorize theo mode, không chỉ owner user.
- `AiGatewayClient.chat`: nhận DTO nội bộ V2; validate response schema và fail closed; không đưa raw provider message ra API. Không log body. Service auth hiện bearer tĩnh thích hợp demo local; dữ liệu thật cần TLS/network isolation và cơ chế secret rotation/identity riêng.
- `AiQuotaService`: quota theo principal + mode; định mức hợp lý, rate limit để bảo vệ provider. Không để quota error làm lộ có/không có hồ sơ.

## Xóa, export, vận hành

Retention cần có chính sách riêng cho từng lớp dữ liệu. Hiện session/message được dọn sau 30 ngày không hoạt động mặc định (`APP_AI_CHAT_HISTORY_RETENTION_DAYS`); xóa thủ công xóa nội dung và cache idempotency liên quan. Trước khi dữ liệu thật, chủ sở hữu sản phẩm + privacy/legal vẫn phải rà lại thời hạn và cách xử lý backup/provider. Không suy diễn cùng một TTL cho mọi lớp. Chỉ dùng dữ liệu synthetic và giữ feature flag production tắt.

| Dữ liệu | Hiện trạng đã biết | Cần chốt trước dữ liệu thật |
|---|---|---|
| Session/message | Lưu nguyên văn; tự xóa sau 30 ngày không hoạt động theo mặc định cấu hình, người dùng có thể xóa session thủ công. Structured safety lưu cùng assistant message để khôi phục UI. | Rà thời hạn với chủ sở hữu sản phẩm/privacy/legal, thời gian backup hết hạn và quy trình xử lý xóa bên provider. |
| Idempotency response | `response_json` có TTL 24 giờ hiện tại. | Có giữ nguyên 24 giờ hay rút ngắn; bảo đảm purge payload response khi record hết hạn. |
| Consent audit | Grant/revoke audit cần bền vững; không phải quyền còn hiệu lực. | Thời hạn lưu tối thiểu, trường metadata được phép và căn cứ lưu sau khi grant hết hạn. |
| Logs/traces | Thiết kế yêu cầu metadata-only, không raw prompt/facts/token. | TTL, quyền truy cập và cách xác nhận không có log phụ chứa payload. |
| Backup/provider | Phụ thuộc backup lifecycle và hợp đồng/subprocessor. | Chu kỳ hết hạn backup, quy trình xóa/yêu cầu tới provider, vùng xử lý và bằng chứng hoàn tất. |

`DELETE /chat/sessions/{id}` trả 204 sau khi transaction xóa session, messages, structured response và cached idempotency response khỏi DB MediCare. Điều này không xác nhận bản sao do provider/backup giữ đã bị xóa; UI chỉ nói đã xóa khỏi MediCare.

- API xóa session/messages phải phân biệt xóa nội dung chat với thu hồi consent. Thu hồi có hiệu lực cho lần xử lý tiếp theo; yêu cầu xóa xử lý bản chính, cache, audit tối thiểu, backup/provider theo chính sách công bố và căn cứ pháp luật. Không hứa xóa tức thì khỏi backup khi chưa có khả năng đó.
- Metrics chỉ gồm operation/mode/outcome/latency/quota tổng hợp; không có message, profileId, tên hoặc nguồn fact. Trace/correlation ID không phải bearer. Alert khi số lỗi 403 bất thường, 5xx provider, timeout, prompt injection test fail hoặc sourceRef không hợp lệ.
- Feature flags mặc định off trong `application.yml` và `application-prod.yml`; local demo chỉ synthetic. Bật `PROFILE` sau khi `GENERAL` đã qua security/e2e gate, không bật hai mode bằng một flag nếu chưa nghiệm thu mode riêng.

## Test BE bắt buộc

Unit + integration với PostgreSQL synthetic cho: role sai, family sai, profile sai, member chỉ có quyền xem nhưng không được consent, grant thiếu/hết hạn/thu hồi, đổi profile giữa phiên, session owner khác, GENERAL zero profile repository calls, PROFILE chỉ query một profile, context loại `notes`/PII, provider timeout, idempotency thiếu key/replay/cùng key khác payload/replay sau revoke, revoke trong lúc provider chờ, concurrency hai send, classifier intent không rõ không đọc profile, xóa session và sourceRefs không thuộc input, migration legacy. Kiểm tra invariant emergency fields và response không leak qua cache/log/error. Test authorization phải chứng minh truy vấn của user A không thể thấy dữ liệu user B hoặc người khác cùng family khi không có quyền mục đích AI.
