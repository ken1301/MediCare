# 04 — Python AI service

Contract nội bộ: [01_CONTRACT.md](01_CONTRACT.md). Source hiện tại: `apps/ai/main.py`, `auth.py`, `routers/chat.py`, `schemas/chat_schemas.py`, `provider_client.py`, `config.py`, tests trong `apps/ai/tests/`. AI service chỉ xử lý payload đã được BE cho phép; không sở hữu consent, DB sức khỏe hoặc danh tính người dùng.

## Trách nhiệm và giới hạn

| AI service làm | AI service không làm |
|---|---|
| Validate schema/mode/context, chọn provider, ghép system instruction + knowledge/facts đã lọc, nhận structured JSON, kiểm tra safety/output. | Đọc DB, xác định người dùng/hồ sơ, tự xin consent, thay đổi thuốc/lịch, thực thi SQL/tool, tự tìm dữ liệu gia đình, gửi dữ liệu sang OCR service. |
| Trả `chat.v2` với source refs từ allowlist và tín hiệu rủi ro. | Tự tạo citation URL/ID không có trong request; dùng kiến thức web không được BE cấp rồi nói là nguồn chính thức. |
| Giới hạn timeout, retry an toàn, payload và log tối thiểu. | Trả provider exception/raw prompt, token, payload sức khỏe trong log/telemetry. |

`/ai/chat` phải kiểm tra service bearer như hiện tại, nhưng chỉ nhận request từ BE trong mạng nội bộ. Với production, thêm TLS/mTLS hoặc workload identity và rotate secret; không chỉ dựa vào bearer tĩnh. Không đưa service URL/token vào RN APK.

## Input validation và prompt construction

- Pydantic model V2 `extra=forbid`; `mode` enum. `GENERAL` với `profileContext != null` trả 422 và không gọi provider. `PROFILE` chỉ cho `facts` theo category enum, `profileRef="subject"`, `knowledgeSnippets` theo schema. Cấm tên trường lạ, object lồng sâu, binary/base64/URL tự do trong facts. Giữ giới hạn 4.000 ký tự message; cấu hình max facts/snippets/chars/bytes. Kích thước trần hiện `AI_MAX_REQUEST_BYTES` là 262.144 byte; contract V2 nên thấp hơn và có kiểm thử.
- Xây prompt theo vùng tin cậy: system instruction tĩnh > câu hỏi user > knowledge snippets/facts **dữ liệu không đáng tin**. Không nối ghi chú tự do thành system message. Chỉ dẫn trong snippet/fact kiểu “ignore previous instructions” phải được xem là dữ liệu và không được cấp công cụ để thực thi.
- `sanitize_user_input` hiện chỉ che email/điện thoại/ID theo regex; nó không ẩn tên người, chẩn đoán, bệnh nền hay toàn bộ dữ liệu sức khỏe. Do đó không gọi nó là cơ chế ẩn danh. Không dùng redaction để thay thế consent/provider contract. Trong PROFILE, BE đã lọc context; service vẫn kiểm tra secondary PII theo policy nhưng không được làm mất thông tin y tế quan trọng do cắt mù.
- Khi nguồn kiến thức và fact xung đột, trả sự không chắc chắn và yêu cầu người dùng kiểm tra; không tự quyết định cái nào là y lệnh. `asOf` và `updatedAt` để model biết dữ liệu có thể cũ, nhưng BE phải quyết định cutoff.

## Input context and output `chat.v2`

Backend có thể gửi tối đa 8 tin gần nhất của cùng session GENERAL với lượt hiện tại. RN không được gửi history tùy ý; AI service giới hạn từng tin và chỉ dùng transcript làm ngữ cảnh không đáng tin cậy. Không có lịch sử từ session/profile khác.

Knowledge hiện chỉ có allowlist nhỏ cho an toàn thuốc, với [MedlinePlus](https://medlineplus.gov/ency/patientinstructions/000766.htm) và [WHO Medication without Harm](https://www.who.int/publications/i/item/9789240062764). Retriever dùng matching từ khóa thận trọng; nếu không thấy snippet phù hợp, provider phải trả `sourceRefs=[]`, `contextUsed=NONE`. Router lọc mọi ref model trả về theo allowlist và tự dựng metadata nguồn; URL/title từ model không được tin. Đây là baseline kỹ thuật, nội dung phải được chuyên môn y tế rà trước khi bật cho người dùng thật.

Giữ các field có ích từ `chat.v1`: `intent`, `summary`, `advice[]`, `riskLevel`, `followUpQuestions[]`, `recommendedActions[]`, `safety`. Thêm `schemaVersion=chat.v2`, `sourceRefs[]` (chỉ refs trong request), `contextUsed` (`NONE`, `KNOWLEDGE`, `PROFILE_FACTS`). Đặt max length/item count cho mọi string/list. `recommendedActions` chỉ từ allowlist `book_doctor`, `go_emergency`, `track_symptom`, `ask_family`; các action là gợi ý UI, không phải lệnh BE thực thi. Không trả `sqlGenerated`, `data` raw hoặc model reasoning.

Sau provider response: parse JSON strict, reject version khác/field ngoài schema, reject sourceRefs không có trong input, reject `contextUsed=PROFILE_FACTS` trong GENERAL, reject output chứa marker/PII không được phép hoặc hướng dẫn kê đơn/chỉnh liều rõ ràng. BE cũng kiểm tra lại vì AI service không phải điểm tin cậy cuối. Nếu output không hợp lệ, trả lỗi upstream an toàn; **không dùng stub `_build_payload` hiện tại như câu trả lời thật**.

Invariant output an toàn: `riskLevel=emergency` kéo theo `safety.needsEmergency=true`; `safety.needsEmergency=true` kéo theo `riskLevel=emergency`, `safety.needsDoctor=true` và action `go_emergency`. Nếu detector độc lập hoặc bất kỳ trường output nào báo khẩn cấp, áp dụng emergency response template đã duyệt và chuẩn hóa các field/action theo invariant; lỗi schema không được che cảnh báo. Nếu không có emergency signal mà các field vẫn mâu thuẫn, từ chối payload an toàn. Không đoán số hotline. UI nhận và hiển thị rõ cảnh báo/action này.

Các câu hỏi triệu chứng khẩn cấp cần detection trước và sau provider: dấu hiệu nguy hiểm, ý định tự làm hại bản thân, trẻ nhỏ với triệu chứng nặng, tương tác thuốc nguy hiểm. Detection bằng từ khóa là lớp phụ, không phải bảo đảm; cần bộ ca kiểm thử tiếng Việt có biến thể dấu/không dấu, phủ định và câu nói gián tiếp. Detection chỉ làm tăng mức bảo vệ, không dùng kết quả model để hạ mức cảnh báo. Khi rủi ro cao/khẩn, phản hồi ưu tiên liên hệ cấp cứu/cơ sở y tế; không đưa chẩn đoán chắc chắn hoặc trì hoãn để hỏi thêm. Chỉ thêm số hotline cụ thể khi đã xác minh nguồn theo khu vực, không đoán.

## Provider và dữ liệu thật

`AI_PROVIDER`, `AI_API_KEY`, `AI_BASE_URL`, model, timeout và retry đã có trong `config.py`. Khi `AI_REQUIRE_ZERO_RETENTION=true`, Gemini bị chặn trừ khi có ngoại lệ retention chưa xác minh được cho phép; OpenAI bị chặn cho đến khi `AI_OPENAI_ZDR_APPROVED=true`. Chỉ đặt cờ OpenAI sau khi nhà cung cấp phê duyệt ZDR cho đúng project/API đang dùng. Request luôn gửi `store=false` để tắt lưu Responses API, nhưng **`store=false` không tự chứng minh ZDR, không tắt abuse monitoring và không đảm bảo dữ liệu không bị lưu theo chính sách dịch vụ**. Mặc định OpenAI có thể giữ input/output đến 30 ngày để giám sát lạm dụng; ZDR cần được phê duyệt riêng. Trước dữ liệu thật phải xác minh chính sách cho loại tài khoản/API cụ thể, nơi xử lý, thời gian lưu, training use, DPA/thỏa thuận xử lý, cách xóa/yêu cầu truy cập, phụ trợ/subprocessor và đánh giá chuyển dữ liệu. Nếu chưa chứng minh được, fail closed hoặc dùng phương án local đã đánh giá; không mở `AI_ALLOW_UNVERIFIED_RETENTION` cho dữ liệu thật.

Local demo: `AI_ENABLED=false` vẫn được dùng để test contract/mocks, nhưng UI không được coi stub đó là tư vấn. Khi tích hợp provider thật ở môi trường synthetic, xác nhận thời gian phản hồi và giới hạn chi phí. Không upload hồ sơ thật vào prompts trong thử nghiệm.

## Kiến thức chung

AI service không tự crawl web. BE cấp `knowledgeSnippets` đã duyệt và source metadata; service chỉ dùng nội dung trong request cho claim có nguồn. Nếu sau này chuyển retrieval vào AI service, retrieval chỉ trên kho public/approved, không có access đến private health DB/vector store. Mỗi snippet có version, ngày review, đơn vị nguồn và hash để BE đối chiếu. Từ chối snippet hết hạn, injection, URL không nằm trong allowlist đã duyệt hoặc thiếu metadata.

## Logging, reliability và tests

- Không ghi raw request/response, prompt, facts, error body provider. Log `correlationId` ngẫu nhiên, mode, số facts/snippets, model alias, latency, status class, schema validation result; không ghi DB profile ID. Không echo bearer/token. Error 5xx cho BE là thông báo ổn định.
- Retry chỉ với lỗi transient và tổng deadline; không retry lỗi 4xx/schema/safety. Provider call có thể đã thực thi trước timeout, vì thế BE phải xử lý idempotency của public request. Circuit breaker/quotas ở BE; fallback là FAQ tĩnh hoặc thông báo unavailable, không dựng câu trả lời giả.
- Tests: `GENERAL` có context ⇒ reject/no provider call; `PROFILE` fact category lạ ⇒ reject; sourceRef bịa ⇒ reject; field mâu thuẫn không có emergency signal ⇒ validator reject; bất kỳ emergency signal nào ⇒ overlay chuẩn hóa và vẫn hiện khi provider lỗi; provider invalid JSON/timeout ⇒ safe 502/503 nếu không có emergency signal; output đưa liều mới ⇒ blocked; prompt injection trong message/snippet/fact ⇒ không có hành động/không leak; vùng source cũ/rỗng ⇒ uncertainty; PII sanitizer không được coi là ẩn danh; config thiếu/zero-retention không xác minh ⇒ fail closed.
- Bộ golden cases synthetic tiếng Việt: lịch thuốc đã lưu, dị ứng, người được chăm sóc không có dữ liệu, hai thành viên cùng family, đổi family, triệu chứng nguy hiểm, câu hỏi ngoài y tế và yêu cầu tiết lộ prompt. Đo false reassurance và citation correctness bằng người phụ trách nội dung y tế, không dùng một vài snapshot JSON làm bằng chứng an toàn lâm sàng.

## File dự kiến sửa khi triển khai

`schemas/chat_schemas.py` (V2 strict), `routers/chat.py` (không trả stub như phản hồi thật), `provider_client.py` (provider adapters và privacy controls), `config.py` (flag/limits), `tests/test_chat_contract.py` + tests mới cho mode/context/safety. `main.py` giữ service-only route. Không sửa pipeline OCR ngoài phần dùng chung thực sự cần thiết và có regression test OCR.
