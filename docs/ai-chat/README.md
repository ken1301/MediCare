# AI Chat MediCare — bộ tài liệu triển khai

Trạng thái: **contract mục tiêu và nền tảng triển khai một phần**. Đối chiếu source: 2026-11-12. Phạm vi hiện tại là app RN và Java backend trên dữ liệu synthetic; Python AI service chưa được thay đổi trong phase này. Giữ feature flag AI Chat tắt đến khi đạt checklist.

## Đọc theo thứ tự

1. [01_CONTRACT.md](01_CONTRACT.md) — nguồn chuẩn duy nhất cho mode, consent, request/response và lỗi.
2. [02_FRONTEND_RN.md](02_FRONTEND_RN.md) — màn hình, trạng thái, navigation, khả năng truy cập và client API.
3. [03_BACKEND.md](03_BACKEND.md) — DB, policy, giao dịch, context builder, retention và migration.
4. [04_AI_SERVICE.md](04_AI_SERVICE.md) — service contract, prompt boundary, provider, kiến thức và safety.
5. [05_VERIFICATION_AND_ROLLOUT.md](05_VERIFICATION_AND_ROLLOUT.md) — test matrix, thứ tự triển khai, gate local và gate dữ liệu thật.

Tài liệu nền: [AI_CHAT_PRIVACY_DESIGN.md](../AI_CHAT_PRIVACY_DESIGN.md). Khi có mâu thuẫn về wire format hoặc status code, **01_CONTRACT.md là nguồn chuẩn**; khi có mâu thuẫn về quyền, chọn phương án từ chối truy cập.

## Quyết định kiến trúc

- Hai **miền dữ liệu logic**: kiến thức y tế chung có nguồn và hồ sơ riêng tư trong DB của BE. Chưa cần DB vật lý thứ hai cho demo. AI service/model không có DB credential, không có SQL tool và không nhận JWT người dùng.
- Có ba trạng thái người dùng: chỉ xem FAQ tĩnh; AI `GENERAL` chỉ xử lý câu hỏi đã được đồng ý; AI `PROFILE` cần thêm quyền riêng cho đúng hồ sơ và phạm vi dữ liệu. Nội dung người dùng tự gõ vẫn có thể là dữ liệu cá nhân ngay trong `GENERAL`.
- Consent được BE lưu và thực thi; `profileId`, family context, `consentGiven` hoặc nhãn mode từ client không phải bằng chứng quyền. Dùng `X-Family-Id` theo convention RN hiện tại, nhưng BE kiểm tra giá trị đó và hồ sơ thuộc scope.
- AI là công cụ thông tin và giải thích hồ sơ do người dùng nhập, **không đưa ra quyết định lâm sàng**, không kê đơn, không tự sửa lịch thuốc hay hồ sơ. Chat với bác sĩ là luồng sản phẩm riêng.
- V1 chỉ mở UI AI Chat cho role `USER`; endpoint BE cũng phải chặn role khác ở policy, không dựa vào ẩn nút. ADMIN/DOCTOR giữ luồng hiện tại.
- Tài liệu OCR có scope riêng trong `docs/ocr/`; đồng ý AI Chat **không** đồng nghĩa đồng ý OCR hoặc ngược lại.

## Hiện trạng source đã xác minh

| Lớp | Đã có trong source | Chưa xong / cổng bật |
|---|---|---|
| RN | USER-only entry, typed client, màn FAQ/chat/consent, tách GENERAL và PROFILE, dọn state khi đổi user/family/profile. | Chưa thể nghiệm thu gửi chat E2E; `RN_FEATURE_AI_CHAT_ENABLED` mặc định false và BE báo chưa sẵn sàng. |
| BE | Migration V46 cho consent/audit/session scope, đã chạy qua PostgreSQL 16 synthetic trống; policy chỉ cho hồ sơ bản thân, context builder theo category; `GET /chat/capabilities` và `/chat/knowledge` trả trạng thái fail closed. | V46 chưa áp dụng trên DB demo hiện hữu; chưa có gateway `chat.v2`, idempotency send, safety/output validation, race-safe revoke, retention/xóa/export. `/chat/send` từ chối trước khi gọi AI. |
| AI | Service hiện tại vẫn là `chat.v1` với service bearer; phase này không sửa `apps/ai`. | Toàn bộ `chat.v2`, provider/safety/knowledge tests thuộc phase AI service riêng. |
| Flags | `APP_FEATURE_AI_CHAT_ENABLED=false`, `AI_ENABLED=false`, `RN_FEATURE_AI_CHAT_ENABLED` mặc định false; `application-prod.yml` đặt chat false. | Chỉ bật sau gate local synthetic và phê duyệt riêng; chưa đụng production. |

`GET /chat/knowledge` hiện trả danh sách rỗng; FAQ RN là nội dung tĩnh về trạng thái tính năng, không phải tri thức y tế đã duyệt. Không coi việc có consent schema là đã có dịch vụ AI hoạt động.
BE không nhận consent mới và không gửi câu hỏi khi `chat.v2` chưa sẵn sàng. API xem/thu hồi consent vẫn hoạt động khi flag tắt để quyền rút lại không phụ thuộc trạng thái AI.

## Căn cứ

- [Luật Bảo vệ dữ liệu cá nhân 91/2025/QH15](https://vanban.chinhphu.vn/?classid=1&docid=214590&pageid=27160&typegroup=), có hiệu lực 01-01-2026: Điều 9 đồng ý rõ theo từng mục đích, Điều 10 rút lại, Điều 20 chuyển xuyên biên giới, Điều 26 thông tin sức khỏe.
- [Nghị định 356/2025/NĐ-CP](https://vanban.chinhphu.vn/?classid=1&docid=216387&pageid=27160) hướng dẫn thi hành.
- [WHO, Ethics and governance of AI for health](https://www.who.int/publications/i/item/9789240084759) cho quản trị, giới hạn phạm vi và giám sát rủi ro AI y tế.
- [OWASP LLM01](https://genai.owasp.org/llmrisk/llm01-prompt-injection/), [LLM02](https://genai.owasp.org/llmrisk/llm022025-sensitive-information-disclosure/), [LLM08](https://genai.owasp.org/llmrisk/llm082025-vector-and-embedding-weaknesses/) cho prompt injection, rò dữ liệu và RAG/vector.

Đây là tài liệu thiết kế kỹ thuật; cổng dùng dữ liệu thật vẫn cần người phụ trách pháp lý và lâm sàng phê duyệt.
