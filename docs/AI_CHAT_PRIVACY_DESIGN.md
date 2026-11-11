# MediCare AI Chat — thiết kế quyền riêng tư và hai chế độ trả lời

Trạng thái: đề xuất kiến trúc, chưa triển khai hoặc bật AI Chat. Cập nhật: 2026-11-11.

Bộ đặc tả FE/BE/AI service để triển khai: [docs/ai-chat/README.md](ai-chat/README.md). Contract chi tiết nằm ở [01_CONTRACT.md](ai-chat/01_CONTRACT.md); tài liệu này giữ vai trò tóm tắt quyết định kiến trúc.

## Kết luận thiết kế

Giữ **hai miền dữ liệu**: (1) kho kiến thức y tế chung đã được biên tập, có nguồn và ngày rà soát; (2) hồ sơ sức khỏe riêng tư đang thuộc quyền quản lý của backend MediCare. Có thể triển khai hai database vật lý sau này nếu yêu cầu vận hành, nhưng hai database tự chúng không tạo ra sự đồng ý hoặc ranh giới bảo mật. **Model và AI service không có thông tin đăng nhập database riêng tư.** Backend xác thực người dùng, quyền đối với đúng hồ sơ, trạng thái đồng ý và mục đích sử dụng; sau đó chỉ cấp một bản tóm tắt tối thiểu cho đúng lượt hỏi. Không sao chép toàn bộ hồ sơ sang vector store hoặc kho AI mặc định.

```text
RN Chat UI
  -> MediCare BE: auth + chọn mode + policy + consent + audit
      -> GENERAL: kho kiến thức chung -> AI gateway -> model
      -> PROFILE: kiểm tra quyền trên đúng healthProfileId
           -> đọc trường được phép từ DB sức khỏe
           -> tối thiểu hóa/ngữ cảnh một lượt -> AI gateway -> model

AI service/model: không kết nối DB, không tự chọn profile, không gọi SQL.
```

## Ba mức quyền cần tách rõ

| Mức | Dữ liệu được xử lý | UX và điều kiện |
|---|---|---|
| Không đồng ý xử lý nội dung chat bằng AI | Không gửi câu hỏi hay hồ sơ tới model/server AI | Chỉ hiển thị FAQ/kiến thức chung tĩnh, có nguồn; hoặc tắt gửi tin nhắn. |
| GENERAL, đồng ý xử lý câu hỏi | Chỉ câu hỏi người dùng nhập và đoạn kiến thức chung có liên quan; không đọc hồ sơ trong DB | Giải thích rõ nơi xử lý, bên nhận, lưu trữ và quyền xóa. Câu hỏi vẫn có thể tự chứa dữ liệu sức khỏe cá nhân; không gọi nó là “không có dữ liệu cá nhân”. |
| PROFILE, đồng ý riêng cho hồ sơ | Như GENERAL và ngữ cảnh tối thiểu từ một hồ sơ được chọn | Opt-in riêng theo hồ sơ, mục đích, phạm vi trường dữ liệu và thời hạn. Quyền đọc hồ sơ trong gia đình **không tự động** là quyền gửi hồ sơ cho AI. |

Khuyến nghị bản đầu: GENERAL là chế độ mặc định sau khi người dùng chấp nhận xử lý nội dung chat; PROFILE chỉ bật sau khi cấp quyền riêng. Nếu không chấp nhận xử lý chat, người dùng vẫn xem được FAQ tĩnh. Không dùng checkbox mặc định đã chọn, không buộc đồng ý PROFILE để dùng GENERAL.

## Consent và family context

- Bản ghi đồng ý lưu ở BE, gồm `subjectProfileId`, `familyId`, `grantorUserId`, purpose, danh sách loại dữ liệu được phép, `noticeVersion`, `providerPolicyVersion`, `grantedAt`, `expiresAt`, `revokedAt` và bằng chứng thao tác. `providerPolicyVersion` trỏ tới snapshot bất biến gồm provider/processing region/retention policy đã công bố. Với `AI_CHAT_MESSAGE_PROCESSING`, `subjectProfileId: null`, `familyId: null`, `dataCategories: []`; grant áp dụng theo principal. `AI_CHAT_PROFILE_CONTEXT` được ràng buộc với đúng profile/family/category. Hai consent độc lập.
- Mỗi request xác thực lại người hỏi, gia đình đang chọn, người đang được chăm sóc, quyền đối với hồ sơ và consent hiện hành. Không tin `consentGiven`, `profileId` hoặc nội dung ngữ cảnh do client tự gửi làm bằng chứng quyền.
- Với hồ sơ trẻ em/người phụ thuộc, chỉ người có thẩm quyền hợp lệ mới được cấp quyền; quy tắc giám hộ và tranh chấp cần được xác định trước khi dùng dữ liệu thật. Thành viên gia đình không mặc nhiên có quyền đồng ý thay chủ thể dữ liệu.
- Thu hồi phải chặn **lượt đọc mới ngay**, vô hiệu session/cache PROFILE và trả UI về GENERAL. Dữ liệu đã gửi cho nhà cung cấp trước thời điểm thu hồi không thể được “thu hồi về” bằng thao tác kỹ thuật; chính sách lưu/xóa và xử lý yêu cầu với bên nhận phải được công bố và thực hiện.
- Khi đổi gia đình, người được chăm sóc hoặc tài khoản: khóa phiên PROFILE cũ, xóa ngữ cảnh trên client, yêu cầu xác nhận lại đúng hồ sơ. Mỗi câu trả lời phải hiển thị rõ `Đang trả lời chung` hoặc `Dựa trên hồ sơ: <tên người>`.

## Hợp đồng API đề xuất (chưa phải API hiện có)

`POST /chat/send` nhận `message`, `mode: GENERAL | PROFILE`, `conversationId?`, `profileId?`; `X-Idempotency-Key` là header bắt buộc, duy nhất cho mỗi thao tác logic. `POST /chat/consents` cũng bắt buộc key. Cùng key + payload chuẩn hóa giống nhau replay kết quả; key trùng payload khác trả conflict. Trong PROFILE, BE tự tìm consent hợp lệ theo principal và `profileId`; client không gửi dữ liệu hồ sơ vào payload. `GET /chat/consents?profileId=...` đọc trạng thái; `DELETE /chat/consents/{id}` thu hồi. Response gồm `modeApplied`, `contextProfileId?`, `sources[]`, `structured.safety`, `reply`; trả lỗi quyền/consent rõ ràng, **không tự rơi từ PROFILE sang GENERAL âm thầm**. Conversation gắn với mode và profile; chuyển mode tạo session mới. Không trộn lịch sử chat PROFILE vào prompt GENERAL.

Context builder ở BE dùng allowlist theo từng intent. Ví dụ câu hỏi về lịch thuốc có thể cần tên thuốc, liều đã lưu, giờ uống, ngày cập nhật; không cần số điện thoại, địa chỉ, giấy tờ, ảnh gốc, thông tin thành viên khác. Dữ liệu hồ sơ/ghi chú được coi là **dữ liệu đầu vào không đáng tin**, không được trở thành chỉ dẫn cho model. Context có giới hạn kích thước và thời gian sống trong bộ nhớ của lượt gọi. Nếu thiếu dữ liệu, câu trả lời nói rõ thiếu gì; không tự suy đoán.

## An toàn y tế và bảo mật

- AI chỉ cung cấp thông tin và hỗ trợ hiểu hồ sơ đã nhập; không chẩn đoán, kê đơn, tự sửa thuốc, liều hoặc lịch uống. Hành động ghi dữ liệu y tế phải được người dùng xác nhận ở một bước riêng. Dấu hiệu khẩn cấp cần ưu tiên hướng dẫn liên hệ cấp cứu/cơ sở y tế và không trì hoãn vì chat.
- Kho kiến thức chung cần nguồn, phiên bản, ngày rà soát, người phụ trách nội dung; câu trả lời trích nguồn và phân biệt dữ liệu từ hồ sơ với kiến thức chung. Không lấy web/RAG chưa kiểm duyệt làm lời khuyên chắc chắn.
- Chống prompt injection và rò rỉ chéo hồ sơ bằng policy ở BE, scoped query, allowlist context, quyền tối thiểu, kiểm tra output, kiểm thử nhiều người dùng/gia đình; prompt nhắc model giữ bí mật chỉ là lớp phụ.
- Mã hóa truyền tải/lưu trữ, giới hạn truy cập log và lịch sử chat; không ghi prompt hoặc dữ liệu sức khỏe vào telemetry mặc định. Tránh lưu bản tóm tắt riêng tư trong idempotency cache lâu hơn cần thiết. Định nghĩa retention, xóa/export lịch sử chat, backup và trách nhiệm nhà cung cấp trước khi có dữ liệu thật.
- Nếu gọi model bên ngoài, phải đánh giá chính sách retention/training, hợp đồng xử lý dữ liệu, nơi xử lý và chuyển dữ liệu xuyên biên giới trước khi gửi dữ liệu sức khỏe thật. Không suy ra an toàn chỉ vì provider quảng cáo “private”.

## Khoảng cách với source hiện tại

1. `ChatRequest.consentGiven` hiện bắt buộc `true` cho **mọi** câu hỏi; vì vậy chưa có GENERAL khi không cho phép đọc hồ sơ và chưa có consent bền vững theo hồ sơ/mục đích.
2. `ProviderAiChatServiceImpl` hiện lưu nguyên văn câu hỏi/đáp án và chuyển `message` đến `AiGatewayClient`; chưa lấy ngữ cảnh health profile dù interface comment nói như vậy. `AiGatewayClient.chat` chỉ gửi `message` và `conversationId`.
3. Python `apps/ai/routers/chat.py` chỉ nhận nội dung và gọi provider hoặc trả stub; chưa có ranh giới `GENERAL/PROFILE` và không nên cấp DB credentials cho service này.
4. AI Chat đang tắt theo mặc định (`app.features.ai-chat-enabled=false`; `application-prod.yml` cũng tắt). Giữ nguyên cho đến khi qua các gate bên dưới.

## Lộ trình và tiêu chí nghiệm thu

1. **Local synthetic:** sửa request/response mode, consent ledger, policy backend, UI chọn chế độ và hồ sơ, FAQ tĩnh; fixture chỉ chứa dữ liệu tổng hợp. Kiểm tra GENERAL không phát sinh truy vấn health profile, PROFILE không có consent bị từ chối.
2. **Tích hợp AI:** context builder theo allowlist, nguồn kiến thức đã duyệt, provider sandbox/local; kiểm thử rút quyền giữa phiên, đổi gia đình, IDOR, prompt injection, dữ liệu người khác, log, idempotency và lỗi provider. Xác nhận modeApplied và profile trên từng phản hồi.
3. **Trước dữ liệu thật:** chủ sở hữu dữ liệu và chuyên môn y tế phê duyệt nội dung/giới hạn sử dụng; hoàn tất notice/consent và đánh giá tác động; chốt provider, nơi xử lý, lưu/xóa, bảo mật vận hành, quy trình xử lý sự cố và kiểm thử lâm sàng. Cổng này **không được coi là đã đạt** chỉ vì local demo chạy được.

## Căn cứ nghiên cứu

- [Luật Bảo vệ dữ liệu cá nhân 91/2025/QH15](https://vanban.chinhphu.vn/?classid=1&docid=214590&pageid=27160&typegroup=), hiệu lực 01-01-2026: Điều 9 đồng ý theo từng mục đích; Điều 10 rút lại; Điều 20 chuyển dữ liệu xuyên biên giới; Điều 26 thông tin sức khỏe.
- [Nghị định 356/2025/NĐ-CP](https://vanban.chinhphu.vn/?classid=1&docid=216387&pageid=27160), văn bản hướng dẫn hiện hành; cần rà soát điều khoản áp dụng khi chốt triển khai dữ liệu thật.
- [WHO, Ethics and governance of AI for health: large multi-modal models](https://www.who.int/publications/b/70584): quyền riêng tư, giám sát, đánh giá an toàn và phạm vi sử dụng rõ ràng.
- [OWASP LLM01 Prompt Injection](https://genai.owasp.org/llmrisk/llm01-prompt-injection/), [LLM02 Sensitive Information Disclosure](https://genai.owasp.org/llmrisk/llm022025-sensitive-information-disclosure/) và [LLM08 Vector/Embedding Weaknesses](https://genai.owasp.org/llmrisk/llm082025-vector-and-embedding-weaknesses/): quyền tối thiểu, cô lập dữ liệu và rủi ro RAG/embedding.

Tài liệu này là đề xuất kỹ thuật và sản phẩm, không thay thế đánh giá pháp lý/lâm sàng cho việc dùng dữ liệu thật.
