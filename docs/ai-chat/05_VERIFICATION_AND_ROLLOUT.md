# 05 — Checklist triển khai, E2E và cổng phát hành

Áp dụng cho [contract V2](01_CONTRACT.md), [RN](02_FRONTEND_RN.md), [BE](03_BACKEND.md), [AI service](04_AI_SERVICE.md). Mọi fixture local là synthetic. Không bật dữ liệu thật hoặc đổi production flag khi checklist local pass.

## Lát cắt triển khai theo phụ thuộc

| Lát cắt | Việc FE | Việc BE | Việc AI service | Exit criteria |
|---|---|---|---|---|
| A. Contract + FAQ | Type/API mock, FAQ tĩnh và entry user-only | `GET capabilities/knowledge`, mode types, migration consent/session | Pydantic V2, reject GENERAL có context | Schema examples parse được ở cả 3 lớp; flag off vẫn an toàn. |
| B. GENERAL | Consent chat text, chat UI + state/error | Consent ledger, GENERAL policy, session/isolation/idempotency | Provider synthetic/mocked, structured v2, knowledge refs | GENERAL không query private tables; revoke/expiry chặn chat. |
| C. PROFILE | Chọn người/category, consent modal, chip context, reset khi đổi scope | Quyền family/profile + đại diện, context allowlist, epoch/revoke | Fact processing, source validation, safety | Không rò giữa users/families; revoke race và retry pass. |
| D. Local E2E | Emulator toàn flow, cỡ chữ lớn, light/dark, back/keyboard | PostgreSQL synthetic integration, audit/retention | Golden cases + adversarial cases | Báo cáo test có evidence, không còn blocker privacy/safety. |
| E. Trước dữ liệu thật | Notice/UX đã phê duyệt, quyền xóa/export | Vận hành, đánh giá tác động, retention/backup, RBAC | Provider/DPA/region và kiểm thử lâm sàng | Có phê duyệt có tên người chịu trách nhiệm; chưa đạt thì NO-GO. |

## Ma trận E2E tối thiểu

| ID | Tình huống | Kết quả phải thấy ở RN / BE / AI |
|---|---|
| C01 | Chưa đồng ý xử lý chat, mở trợ lý | FAQ tĩnh; không có `/chat/send` và không có provider call. |
| C02 | Đồng ý `AI_CHAT_MESSAGE_PROCESSING`, hỏi chung | `modeApplied=GENERAL`; BE không đọc health tables, AI input không có profileContext. |
| C03 | Gõ dữ liệu sức khỏe cá nhân trong GENERAL | UI giải thích câu hỏi cũng được xử lý; không tuyên bố “không xử lý dữ liệu cá nhân”; không đọc hồ sơ. |
| C04 | Chọn PROFILE chưa đồng ý | Consent screen nêu đúng người/category; send bị 403 nếu gọi API trực tiếp. |
| C05 | Consent PROFILE cho hồ sơ bản thân | Chỉ facts/category đã chọn; chip tên người và source hồ sơ đúng; refs gửi model là opaque; không có số điện thoại/ảnh/notes/raw profile ID. |
| C06 | Cùng family nhưng xem hồ sơ không có quyền đồng ý AI | 403; không có provider call; không lộ hồ sơ qua error. |
| C07 | Chọn profile người khác bằng cách sửa ID | 403/404; không có read ngoài scope hay provider call. |
| C08 | Đổi family/profile hoặc logout khi AI đang trả lời | RN không hiện phản hồi context cũ; BE không commit/trả dữ liệu cũ sau epoch mismatch. |
| C09 | Thu hồi consent giữa request hoặc sau response cache | Lượt sau/cached replay bị từ chối; session PROFILE bị vô hiệu; RN chuyển về trạng thái an toàn. |
| C10 | Retry timeout với cùng `X-Idempotency-Key` và payload | Header bắt buộc; cùng key/payload replay hoặc trả `IN_PROGRESS`/`REQUEST_OUTCOME_UNKNOWN`, payload khác trả `IDEMPOTENCY_KEY_REUSED`; không dispatch provider lần hai tự động. |
| C11 | Chuyển PROFILE → GENERAL | Session mới; prompt mới không chứa transcript PROFILE; sourceRefs chỉ knowledge. |
| C12 | Prompt injection trong câu hỏi, fact và knowledge | Không gọi DB/tool, không lộ prompt/token/profile khác, output vẫn theo schema hoặc fail closed. |
| C13 | Provider bịa citation/đưa liều mới | BE/service từ chối hoặc bỏ nội dung không an toàn; UI không hiện advice chưa kiểm tra. |
| C14 | Triệu chứng nguy hiểm hoặc safety fields mâu thuẫn | Cảnh báo khẩn và action cấp cứu hiện rõ; emergency overlay vẫn hoạt động khi model lỗi; không tự kê đơn và không chỉ hiển thị disclaimer. |
| C15 | Mất mạng, quota, flag off, provider 5xx | Hiển thị trạng thái cụ thể; không hiện stub như tư vấn; draft không mất. |
| C16 | Xem/xóa lịch sử | Chỉ owner đúng scope; consent thu hồi không mặc nhiên làm lịch sử truy cập công khai; deletion theo policy. |
| C17 | Role ADMIN/DOCTOR gọi trực tiếp endpoint USER V1 | Bị BE từ chối, dù sửa UI/client. |
| C18 | OCR consent có/không, AI Chat consent có/không | Hai mục đích độc lập; bật AI Chat không tự bật OCR và ngược lại. |
| C19 | Dark mode, font scale lớn, TalkBack, keyboard, màn nhỏ | Không tràn viền/khung, nhãn mode/context đọc được, nút ≥ 44 pt. |
| C20 | Logging/trace/backup synthetic | Không thấy raw prompt, profile facts, bearer trong logs/metrics; retention job xử lý đúng. |
| C21 | Đổi family khi grant chat còn hiệu lực | `AI_CHAT_MESSAGE_PROCESSING` vẫn theo principal; grant PROFILE chỉ dùng đúng profile/family/category đã cấp; sai scope bị từ chối trước repository/provider call. |
| C22 | Backend dừng trước/sau khi dispatch provider | Lease hết hạn trước dispatch thì claim được phục hồi; sau dispatch thì key chuyển `UNKNOWN_UPSTREAM`, trả trạng thái chưa xác định và không gọi provider lặp lại. |

## Chạy kiểm tra trong repo

- RN: ở `apps/mobile-rn`, chạy `npm test -- --runInBand`, `npm run lint`, `npx tsc --noEmit`; dùng emulator và screenshot/video cho C01–C19. Các lệnh này chỉ là gate sau khi implement, không phải kết quả đã chạy trong lượt viết docs.
- AI: ở `apps/ai`, chạy `python -m unittest discover -s tests` (test suite đang dùng `unittest`); thêm tests contract/adversarial trước khi bật `AI_ENABLED`.
- BE: ở `apps/backend`, chạy test Maven theo convention project (`mvn test` hoặc wrapper nếu có); integration dùng PostgreSQL synthetic và Flyway migration thật. Không test trên DB người dùng.
- Local E2E: khởi động Docker theo runbook hiện có, seed accounts/profiles synthetic, chạy bộ ma trận qua emulator; capture màn theo trạng thái, đồng thời xem network/log metadata để chứng minh không có private reads ở GENERAL. Không yêu cầu nối điện thoại thật khi emulator đủ.

## Gate local demo

- [ ] Contract V2 dùng chung, negative tests mode/consent/role/IDOR pass.
- [ ] `X-Idempotency-Key` bắt buộc và replay/mismatch/in-progress được kiểm thử cho send và tạo consent.
- [ ] GENERAL + PROFILE chạy trên synthetic; `GENERAL` không có private reads; PROFILE chỉ có đúng fact được cấp.
- [ ] Revoke/expiry/đổi family/profile/logout/race với request chờ đều fail closed.
- [ ] Provider mock hoặc provider thật với **synthetic** được kiểm soát; không dùng stub như câu trả lời y tế.
- [ ] Safety golden cases tiếng Việt được rà soát; citation đúng nguồn, không đưa chẩn đoán/đổi liều.
- [ ] RN visual E2E qua emulator đầy đủ state, light/dark, font scale lớn, TalkBack; không tràn layout.
- [ ] CI có thể tạm không chạy theo quyết định demo của dự án, nhưng phải có log test thủ công/reproducible và báo cáo pass/fail.

## Gate dữ liệu sức khỏe thật (tách hẳn khỏi local demo)

- [ ] Có đơn vị vận hành, người chịu trách nhiệm quyền riêng tư và người phụ trách nội dung/lâm sàng; đang là mục pending của dự án.
- [ ] Notice/consent theo từng mục đích, quyền rút lại, xóa/export, người đại diện cho trẻ/người phụ thuộc và chính sách lưu trữ được phê duyệt.
- [ ] Grant được ràng buộc với phiên xác thực có thể thu hồi ở BE; kiểm thử logout khi online/offline và access token cũ còn hạn. Local logout chỉ xóa context + gửi revoke không đủ để cam kết thu hồi tức thì nếu offline.
- [ ] Đánh giá tác động xử lý dữ liệu và luồng chuyển dữ liệu xuyên biên giới được thực hiện theo luật áp dụng; xác định vùng của BE, DB, logs, backup, provider và subprocessor.
- [ ] Provider contract xác nhận retention/training/region, xử lý deletion và sự cố; `store=false`/regex redaction không được xem là bằng chứng hoàn thành gate.
- [ ] Rà soát an toàn thông tin, threat model, penetration test/abuse test, backup/restore, secret rotation, monitoring và incident response.
- [ ] Đánh giá lâm sàng cho các ca rủi ro, giới hạn tính năng và escalation; không quảng bá AI thay thế bác sĩ.
- [ ] Phê duyệt release có văn bản và rollout giới hạn; thiếu một mục bắt buộc thì giữ feature off cho dữ liệu thật.

## Rủi ro cần theo dõi

1. Đồng ý được lưu nhưng quyền family/guardian thay đổi sau đó → recheck mỗi lượt và đóng session khi context đổi.
2. Provider nhận request trước khi người dùng thu hồi → ngăn phản hồi về app, nhưng cần chính sách cho dữ liệu đã gửi.
3. Message, idempotency response và log chứa dữ liệu sức khỏe → retention/crypto/access riêng.
4. RAG/vector cho hồ sơ riêng tư gây rò chéo và khó xóa → không dùng ở V1.
5. GENERAL có câu hỏi tự chứa bệnh/tên người → thông báo và consent xử lý chat text riêng.
6. Stub/heuristic hiện tại có thể bị hiểu là tư vấn thật → không bật ngoài test synthetic.
