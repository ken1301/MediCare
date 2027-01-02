# AI Chat MediCare — bộ tài liệu triển khai

Trạng thái: **đã chạy trong demo với dữ liệu giả lập**, gồm AI chat và trợ lý chăm sóc. Đối chiếu source: 2027-01-02. Mọi cờ vẫn mặc định tắt; cách bật nằm trong [RN_LOCAL_RUNBOOK.md](../../RN_LOCAL_RUNBOOK.md#turning-on-ocr-ai-chat-and-the-care-assistant). Dữ liệu sức khỏe thật vẫn là NO-GO.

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
- Chỉ mở UI AI chat và trợ lý cho role `USER`; endpoint BE cũng phải chặn role khác ở policy, không dựa vào ẩn nút. ADMIN/DOCTOR giữ luồng hiện tại.
- OCR có phạm vi riêng; đồng ý AI Chat **không** đồng nghĩa đồng ý OCR hoặc ngược lại.

## Hiện trạng source

| Lớp | Đã có | Còn thiếu trước khi dùng dữ liệu thật |
|---|---|---|
| RN | Màn AI chat (chưa đồng ý, GENERAL, PROFILE) và màn trợ lý chăm sóc: chọn mục cho xem, câu gợi ý, phiếu khám và lịch thuốc soạn sẵn chờ xác nhận, thẻ khẩn cấp, dừng dùng hồ sơ. Dọn state khi đổi người dùng, gia đình hoặc hồ sơ. | Kiểm trên điện thoại thật. |
| BE | Consent, audit và phạm vi phiên (V46, V47), góp ý câu trả lời (V53), dị ứng thuốc có cấu trúc (V54), bản nháp hành động (V55), lượt chạy của trợ lý (V56). Kiểm quyền ở mọi request, lớp cảnh báo khẩn cấp và lớp kiểm câu trả lời ở máy chủ. `GET /chat/knowledge` trả 30 mục kiến thức có nguồn. | Phê duyệt thời hạn lưu lịch sử; job dọn có sẵn nhưng mặc định tắt. |
| AI | `chat.v2`, từng bước của trợ lý (`POST /ai/agent/step`) và tách đơn thuốc. Không kết nối DB, không nhận mã hồ sơ hay họ tên. | Xác minh Zero Data Retention với nhà cung cấp. |
| Cờ | `AI_ENABLED`, `APP_FEATURE_AI_CHAT_ENABLED`, `APP_FEATURE_CARE_AGENT_ENABLED`, `AI_CHAT_V2_COMPATIBLE`, `AI_CHAT_DISCLOSURES_APPROVED` ở máy chủ; `RN_FEATURE_AI_CHAT_ENABLED`, `RN_FEATURE_AI_AGENT_ENABLED` ở app. Tất cả mặc định false. | Quyết định bật cho người dùng thật. |

API xem và thu hồi consent vẫn hoạt động khi cờ tắt, để quyền rút lại không phụ thuộc trạng thái AI.

## Chất lượng đã đo

Lượt 2027-01-02 với `gpt-6-luna`: AI chat đạt 76/80 câu, trợ lý đạt 57/60 nhiệm vụ ở lượt đầu. Bảng đầy đủ, mức đặt trước và giới hạn nằm trong [số liệu Đồ án 2](../DA2_RESULTS_2027-01-02.md). Cách chạy lại: [evals/README.md](../../evals/README.md).

## Căn cứ

- [Luật Bảo vệ dữ liệu cá nhân 91/2025/QH15](https://vanban.chinhphu.vn/?classid=1&docid=214590&pageid=27160&typegroup=), có hiệu lực 01-01-2026: Điều 9 đồng ý rõ theo từng mục đích, Điều 10 rút lại, Điều 20 chuyển xuyên biên giới, Điều 26 thông tin sức khỏe.
- [Nghị định 356/2025/NĐ-CP](https://vanban.chinhphu.vn/?classid=1&docid=216387&pageid=27160) hướng dẫn thi hành.
- [WHO, Ethics and governance of AI for health](https://www.who.int/publications/i/item/9789240084759) cho quản trị, giới hạn phạm vi và giám sát rủi ro AI y tế.
- [OWASP LLM01](https://genai.owasp.org/llmrisk/llm01-prompt-injection/), [LLM02](https://genai.owasp.org/llmrisk/llm022025-sensitive-information-disclosure/), [LLM08](https://genai.owasp.org/llmrisk/llm082025-vector-and-embedding-weaknesses/) cho prompt injection, rò dữ liệu và RAG/vector.

Đây là tài liệu thiết kế kỹ thuật; cổng dùng dữ liệu thật vẫn cần người phụ trách pháp lý và lâm sàng phê duyệt.
