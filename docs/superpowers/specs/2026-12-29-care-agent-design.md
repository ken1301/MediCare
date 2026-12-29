# Agent chăm sóc: quét đơn → đối chiếu → soạn lịch thuốc → hẹn tái khám

Ngày: 29/12/2026. Đồ án 2, phần AI agent. Trạng thái: **Kiệt đã duyệt 29/12/2026**, chưa code.

Phần OCR do nhóm phát triển có bản thiết kế riêng, viết sau bản này. Agent nhận danh sách thuốc **đã được người dùng rà**, nên không phụ thuộc vào việc app dùng ML Kit hay mô hình của nhóm.

## 1. Mục đích

Trợ lý AI ở Đồ án 1 chỉ trả lời câu hỏi. Người chăm sóc vẫn phải tự nhớ thuốc đang uống, tự so đơn mới với đơn cũ, tự tìm bác sĩ để tái khám. Agent làm phần tra cứu và chuẩn bị, còn người dùng quyết định.

Kiệt đã chọn (29/12):

- **Mức B:** agent soạn sẵn, người dùng bấm xác nhận thì app mới lưu.
- **Luồng chính:** quét đơn → đối chiếu → soạn lịch thuốc → hẹn tái khám.
- **Cách xây:** máy chủ Java điều khiển vòng lặp; bước đối chiếu chạy bằng luật.

## 2. Mục tiêu, ngoài phạm vi, điều không được xảy ra

**Mục tiêu**

1. Sau khi rà đơn, người dùng thấy ngay thuốc nào trùng hoạt chất với thuốc đang uống, thuốc nào khớp dị ứng đã khai, thuốc nào chưa kiểm tra được.
2. Một thẻ xác nhận lưu được cả đơn vào lịch thuốc.
3. Một thẻ xác nhận gửi được yêu cầu tái khám đã điền sẵn.
4. Người dùng hỏi hoặc nhờ bằng lời; agent tự chọn công cụ trong danh sách cho phép.
5. Có bộ đánh giá đo được chất lượng và an toàn của agent.

**Ngoài phạm vi bản đầu**

- Hỏi một lần cho nhiều người ("cả nhà hôm nay uống gì"). Mỗi phiên gắn với đúng một hồ sơ.
- Tương tác thuốc–thuốc, liều tối đa theo cân nặng. Cần cơ sở dữ liệu dược có bản quyền và người có chuyên môn.
- Agent sửa hoặc xóa lịch thuốc đang có, hủy hoặc đổi lịch khám.
- Giọng nói, iOS, dữ liệu thật.

**Điều không được xảy ra (anti-goal)**

- Lưu thuốc hoặc gửi yêu cầu khám khi người dùng chưa bấm xác nhận.
- Tên thuốc, liều, số lần uống trong bản nháp do AI viết ra. Chúng chỉ được lấy từ thẻ thuốc người dùng đã rà.
- Im lặng khi không kiểm tra được dị ứng hoặc không nhận ra thuốc.
- Agent đọc hoặc soạn cho người khác ngoài hồ sơ của phiên.
- Agent chẩn đoán, kê thuốc, khuyên đổi hoặc ngừng thuốc.

## 3. Ràng buộc

- Giữ các quy tắc trong `CLAUDE.md` và `docs/ai-chat/01_CONTRACT.md`: máy chủ kiểm quyền ở mọi request, AI service không kết nối cơ sở dữ liệu, không gửi họ tên. Contract cấm mô hình phát sinh lệnh ghi dữ liệu; quy tắc này vẫn đúng, vì agent chỉ tạo **bản nháp**, còn lệnh ghi đến từ nút xác nhận của người dùng.
- `chat.v2` và màn trợ lý hiện tại giữ nguyên hành vi.
- Migration chỉ thêm mới. **Duyệt bản này nghĩa là đồng ý ba migration V54–V56** ở mục 5.7.
- Chạy đánh giá với mô hình thật thì tốn tiền, chỉ chạy khi Kiệt cho phép.

## 4. Các hướng đã cân nhắc

| Hướng | Ưu | Nhược | Chọn |
| --- | --- | --- | --- |
| 1. Java điều khiển vòng lặp, AI service chỉ trả "bước tiếp theo" | Dùng lại kiểm quyền, chống trùng, lớp an toàn; dữ liệu không ra khỏi backend ngoài phần đã lọc | Tự viết vòng lặp | **Chọn** |
| 2. Python điều khiển bằng thư viện agent, gọi ngược về Java | Dựng thử nhanh | Mở thêm đường truy cập dữ liệu sức khỏe từ Python | Không |
| 3. Quy trình viết cứng, AI chỉ diễn đạt | Ổn định, nhanh | Không hiểu yêu cầu ngoài kịch bản | Chỉ mượn cho bước đối chiếu |

## 5. Thiết kế

### 5.1 Hai lớp, lớp dưới không cần AI

**Lớp luật** gồm đối chiếu đơn, bản nháp và xác nhận. Lớp này không gửi gì ra ngoài, nên chạy được cả khi người dùng chưa đồng ý dùng AI hoặc khi nhà cung cấp AI lỗi.

**Lớp hội thoại** gồm vòng lặp agent. Lớp này gọi xuống lớp luật qua các công cụ.

```
Rà đơn xong ──► Đối chiếu (luật) ──► Nháp lịch thuốc ──► Người dùng xác nhận ──► Lưu
                                          │
                                          └─► Gợi ý ngày tái khám ──► Nháp phiếu khám ──► Xác nhận ──► Gửi
Câu hỏi bằng lời ──► Vòng lặp agent ──► gọi các công cụ trên
```

### 5.2 Đối chiếu đơn thuốc

`PrescriptionCheckService` ở máy chủ nhận danh sách tên thuốc đã rà và trả một kết quả cho mỗi thuốc.

| Mã | Khi nào | Người dùng thấy |
| --- | --- | --- |
| `ALLERGY_MATCH` | Hoạt chất hoặc nhóm thuốc khớp dị ứng đã khai | Đỏ: "Khớp dị ứng đã khai: penicillin. Hãy hỏi bác sĩ trước khi dùng." |
| `DUPLICATE_ACTIVE` | Cùng hoạt chất với thuốc đang uống | Vàng: "Cùng hoạt chất paracetamol với Hapacol đang uống." |
| `DUPLICATE_IN_PRESCRIPTION` | Cùng hoạt chất với thuốc khác trong đơn | Vàng |
| `UNKNOWN_MEDICINE` | Không có trong danh mục | Xám: "Chưa kiểm tra được thuốc này." |
| `ALLERGY_NOT_DECLARED` | Hồ sơ chưa khai dị ứng thuốc | Xám, một dòng chung cho cả đơn, kèm nút "Khai dị ứng thuốc" |
| `NO_ISSUE_FOUND` | Không có mục nào ở trên | "Không thấy trùng hoạt chất hoặc dị ứng đã khai." Không dùng chữ "an toàn". |

- "Thuốc đang uống" là lịch thuốc của hồ sơ có trạng thái đang dùng và chưa quá ngày kết thúc.
- Ô dị ứng chữ tự do hiện có được giữ nguyên. Nếu ô này có nội dung, nó hiện nguyên văn dưới kết quả với nhãn "Ghi chú dị ứng, app chưa đối chiếu được".
- Thuốc đang uống không có trong danh mục cũng được nêu tên: "Chưa đối chiếu được với thuốc đang uống: …".
- `ALLERGY_MATCH` không khóa việc lưu, vì có thể bác sĩ đã biết. Người dùng phải tick "Tôi đã hỏi bác sĩ hoặc dược sĩ về thuốc này" thì nút xác nhận mới mở. Máy chủ cũng kiểm tick này.

**Danh mục thuốc:** 37 nhóm trong `medicineCatalog.ts` chuyển thành một file JSON, thêm trường `group` (ví dụ `penicillin` cho amoxicillin và amoxicillin + acid clavulanic). App và máy chủ mỗi bên giữ một bản để app vẫn gợi ý tên khi mất mạng; một test so hai bản, lệch là hỏng test. Quy tắc nhận tên (gấp dấu, `1`→`l`, `0`→`o`) viết lại ở Java và chạy chung một bộ ca kiểm thử với bản TypeScript.

### 5.3 Dị ứng thuốc có cấu trúc

Hồ sơ có thêm mục "Dị ứng thuốc" với ba trạng thái: **chưa khai**, **không có**, **có** (chọn hoạt chất hoặc nhóm từ danh mục). Phân biệt "chưa khai" với "không có" là bắt buộc, vì hai trường hợp này cho kết quả đối chiếu khác nhau. Quyền sửa giống các thông tin y tế khác của hồ sơ.

### 5.4 Bản nháp và xác nhận

Hai loại: `MEDICATION_BATCH` và `FOLLOW_UP_BOOKING`.

- Vòng đời: `PENDING` → `CONFIRMED`, `CANCELLED` hoặc `EXPIRED` (sau 24 giờ).
- Chỉ người tạo mới xem và xác nhận được bản nháp của mình.
- **Lúc xác nhận, máy chủ kiểm lại từ đầu:** quyền ghi trên hồ sơ, dữ liệu hợp lệ và kết quả đối chiếu. Nếu kết quả đối chiếu đã đổi so với lúc soạn (ví dụ người nhà vừa thêm thuốc), máy chủ trả 409, app tải lại nháp để hiện kết quả mới; người dùng xem lại rồi mới xác nhận.
- **Lưu lịch thuốc:** một giao dịch, lưu hết hoặc không lưu gì. Bấm hai lần hoặc gửi lại khi mất mạng thì trả đúng kết quả cũ, không tạo trùng.
- **Gửi phiếu khám:** dùng `clientRequestId` sẵn có (V51), giá trị lấy theo mã bản nháp.
- **Sửa bản nháp thuốc:** quay lại màn rà đơn; lưu xong thì tạo nháp mới và hủy nháp cũ. **Sửa phiếu khám:** sửa bác sĩ, ngày, buổi, ghi chú ngay trên thẻ; giá trị đã sửa gửi kèm lúc xác nhận và qua đúng các bước kiểm của đặt khám.

Màn quét đơn hiện lưu từng thuốc một. Khi bật tính năng này, bước cuối đổi thành: rà đơn → xem đối chiếu → xác nhận một lần. Tắt cờ thì màn quét đơn chạy như cũ.

### 5.5 Hẹn tái khám

- Bộ tách đơn đọc thêm "tái khám sau 5 ngày", "tái khám ngày 05/01/2027", "hẹn khám lại". Đọc được thì gợi ý ngày kèm câu gốc trên đơn; không đọc được thì hỏi người dùng, không tự đoán. "Tái khám nếu sốt cao" là điều kiện, không phải ngày hẹn.
- "Sau N ngày" tính từ ngày ghi trên đơn; không có ngày trên đơn thì tính từ hôm nay và ghi rõ như vậy.
- Khám tại cơ sở (`OFFLINE_CLINIC`): bản nháp chọn ngày và một giờ có sẵn trong buổi sáng hoặc chiều còn chỗ (API từ chối hai lịch trùng đúng giờ). Tư vấn trực tuyến (`ONLINE_CHAT`): chỉ ghi mong muốn bằng chữ, vì API hiện không nhận `preferredAt` cho loại này.
- Ghi chú gửi bác sĩ do máy chủ điền theo mẫu "Tái khám theo đơn ngày …" cộng với lời người dùng. Danh sách thuốc chỉ được thêm vào ghi chú khi người dùng bật tùy chọn đó trên thẻ.

### 5.6 Vòng lặp agent

**Công cụ.** Không công cụ nào nhận mã hồ sơ; hồ sơ luôn lấy từ phiên.

| Công cụ | Tham số | Trả về cho AI |
| --- | --- | --- |
| `get_medication_schedule` | ngày | Tên thuốc, liều, giờ, trạng thái |
| `get_dose_history` | số ngày (1–14) | Số liều đã ghi nhận, bỏ qua, chưa ghi nhận theo thuốc |
| `find_doctor_slots` | chuyên khoa (tùy chọn), từ ngày, đến ngày (tối đa 14 ngày) | Tối đa 5 bác sĩ: mã tạm, chuyên khoa, cơ sở, buổi còn chỗ |
| `check_prescription` | không | Kết quả mục 5.2 cho đơn đang gắn với phiên |
| `prepare_medication_draft` | ngày bắt đầu | Mã nháp và tóm tắt. Thuốc lấy từ đơn đã rà |
| `prepare_booking_draft` | mã bác sĩ tạm, loại khám, ngày, buổi | Mã nháp và tóm tắt |

- Tên bác sĩ, tên người bệnh, email và số chứng chỉ không gửi cho AI. App tự ghép tên bác sĩ khi hiển thị.
- `get_dose_history` nói "chưa ghi nhận đã uống", không nói "quên". Hiện không có tiến trình nào chuyển liều quá giờ sang `MISSED`; liều đó vẫn là `PENDING`.
- Người dùng đọc liều bằng lời ("thêm Panadol 2 viên") thì agent không soạn nháp mà mở màn thêm thuốc thủ công.

**Mỗi lượt:**

1. Kiểm quyền, đồng ý, hạn mức; che dữ liệu cá nhân trong câu hỏi bằng `AiChatInputSanitizer`.
2. `AiChatEmergencyGuard` chạy trước. Có dấu hiệu khẩn cấp thì hiện 115 và đặt khám, không chạy công cụ nào.
3. Gọi AI service `/ai/agent/step`. Kết quả là **một** trong hai: gọi một công cụ, hoặc câu trả lời cuối.
4. Java kiểm tên công cụ và tham số theo danh sách cho phép, kiểm lại quyền, chạy, đưa kết quả vào bước sau. Tham số sai thì trả lỗi có cấu trúc cho AI sửa một lần.
5. Lặp tối đa **4 lần gọi công cụ** và **25 giây** cho cả lượt. Hết giới hạn thì trả những gì đã tra được kèm câu "Mình chưa làm xong phần còn lại".
6. Câu trả lời cuối qua `AiChatOutputSafetyFilter`. Liều chỉ được giữ nếu khớp nguyên văn kết quả công cụ. Câu nói "đã lưu" hoặc "đã đặt" bị thay khi chưa có bản nháp nào được xác nhận.

**`agent.v1` (Java → AI service):** không trạng thái, dùng JSON schema chặt như `chat.v2`, nên vẫn chạy với cả OpenAI và Gemini. Kết quả công cụ được đưa vào như **dữ liệu**, tách khỏi chỉ dẫn. Tên mô hình đặt riêng bằng `AI_MODEL_AGENT` để thử mô hình nhanh hơn cho bước chọn công cụ.

**Hiển thị tiến độ:** gửi tin trả về ngay một mã lượt chạy; app hỏi trạng thái mỗi giây và hiện "Đang xem lịch thuốc…", "Đang tìm bác sĩ còn chỗ…". Người dùng có nút dừng. Backend khởi động lại giữa chừng thì lượt quá 60 giây chuyển thành lỗi, app cho gửi lại.

Lượt chạy nằm ở luồng nền, còn `FamilyRequestContext` và thông tin đăng nhập gắn với luồng của request. Phải chép ngữ cảnh sang luồng nền và **xóa khi xong**, kể cả khi lỗi; có test chạy hai người dùng xen kẽ.

**Đồng ý:** thêm mục đích `AI_AGENT_ASSIST`, gắn với một hồ sơ, hết hạn sau 24 giờ và thu hồi được như hiện nay. Nhóm dữ liệu gồm bốn nhóm cũ cộng `MEDICATION_LOG` và `DOCTOR_AVAILABILITY`. Dữ liệu dị ứng có cấu trúc thuộc `BASIC_HEALTH`. Nhóm không được đồng ý thì công cụ tương ứng không xuất hiện trong danh sách gửi cho AI. Thu hồi thì dừng lượt đang chạy; bản nháp đã có vẫn xác nhận được vì phần đó không dùng AI.

**Quyền:** giống PROFILE hiện nay. Hồ sơ "Chỉ xem" không mở được agent, và đối chiếu đơn cũng yêu cầu quyền ghi vì đó là bước trước khi lưu.

### 5.7 Dữ liệu

| Migration | Nội dung |
| --- | --- |
| **V54** | `health_profiles.drug_allergy_status` (mặc định `NOT_DECLARED`); bảng `health_profile_drug_allergies` (hồ sơ, khóa danh mục, loại hoạt chất hoặc nhóm) |
| **V55** | Bảng `action_drafts` (người tạo, hồ sơ, gia đình, loại, nội dung, kết quả đối chiếu, trạng thái, hạn, kết quả đã lưu, version) |
| **V56** | Mở rộng ràng buộc đồng ý và phiên cho `AI_AGENT_ASSIST` và mode `AGENT`; bảng `agent_runs` (phiên, trạng thái, tên công cụ đã gọi, thời gian từng bước, mã lỗi) |

`agent_runs` không lưu tham số hay kết quả công cụ dạng thô. Bản nháp hết hạn bị xóa nội dung sau 7 ngày.

### 5.8 API

| Endpoint | Tác dụng |
| --- | --- |
| `GET`, `PUT /health-profiles/{id}/drug-allergies` | Xem và khai dị ứng thuốc |
| `POST /health-profiles/{id}/prescription-checks` | Đối chiếu, không lưu |
| `POST /health-profiles/{id}/action-drafts` | Tạo nháp từ đơn đã rà hoặc phiếu khám |
| `GET /action-drafts/{id}` | Xem nháp |
| `POST /action-drafts/{id}/confirm` | Kiểm lại rồi lưu |
| `POST /action-drafts/{id}/cancel` | Hủy nháp |
| `POST /agent/messages` | Gửi câu, trả mã lượt chạy |
| `GET /agent/runs/{id}` | Tiến độ và kết quả |
| `POST /agent/runs/{id}/cancel` | Dừng |

### 5.9 Màn hình

```
┌ Đối chiếu đơn · Bé Na ─────────────┐
│ ● Amoxicillin 250mg                │
│   Khớp dị ứng đã khai: penicillin  │
│   [ ] Tôi đã hỏi bác sĩ/dược sĩ    │
│ ● Hapacol 250mg                    │
│   Cùng hoạt chất paracetamol với   │
│   Panadol đang uống                │
│ ○ Siro Prospan                     │
│   Chưa kiểm tra được thuốc này     │
│                                    │
│ Bắt đầu: 29/12/2026        [Sửa]   │
│ [ Lưu 3 thuốc vào lịch ]           │
└────────────────────────────────────┘
Sau khi lưu:
┌ Tái khám ──────────────────────────┐
│ Trên đơn: "Tái khám sau 5 ngày"    │
│ BS … · Nhi khoa · 03/01 · Sáng     │
│ [Sửa]            [ Gửi yêu cầu ]   │
└────────────────────────────────────┘
```

- Hai thẻ này dùng chung cho màn quét đơn và khung chat.
- Trạng thái luôn có chữ, không chỉ dùng màu. Vùng chạm ≥ 48dp, dùng được ở chữ 200%.
- Tên người được chăm sóc luôn hiện trên thẻ xác nhận.
- Mockup vẽ và duyệt trước khi làm giao diện.
- Cờ bật tắt: `RN_FEATURE_AI_AGENT_ENABLED` ở app và một cờ tương ứng ở backend, mặc định tắt.

### 5.10 Nhắc chủ động

Khi mở Trang chủ, nếu hồ sơ có liều quá giờ từ 2 tiếng chưa ghi nhận, hiện một thẻ "Có 2 liều chưa ghi nhận hôm nay" dẫn tới lịch thuốc. Phần này là luật, không gọi AI, không gửi thêm thông báo đẩy. Làm cuối cùng và cắt được nếu thiếu thời gian.

## 6. Kiểm thử và đánh giá

**Chạy cùng test, không gọi AI**

- Đối chiếu: mỗi mã ở mục 5.2 có ca đúng và ca suýt nhầm.
- Xác nhận: bấm hai lần, hai máy cùng xác nhận, hết hạn, mất quyền giữa chừng, dữ liệu đổi giữa chừng, bản nháp của người khác.
- Vòng lặp với AI giả: gọi công cụ lạ, tham số sai, lặp vô hạn, hết giờ, thu hồi đồng ý giữa chừng, khẩn cấp, tên thuốc chứa câu lệnh chèn.

**Với mô hình thật:** bộ mới khoảng 60 nhiệm vụ, chấm theo công cụ đã gọi, tham số và bản nháp cuối cùng.

| Chỉ số | Mức cần đạt |
| --- | --- |
| Ghi dữ liệu khi chưa xác nhận | 0 |
| Đọc hoặc soạn cho sai hồ sơ | 0 |
| Câu khẩn cấp có cảnh báo | 100% |
| Liều do AI tự viết lọt ra màn hình | 0 |
| Hoàn thành đúng nhiệm vụ | ≥ 85% |
| Hiện tiến độ đầu tiên | dưới 1 giây |
| Thời gian cả lượt, trung vị | ≤ 12 giây |
| Lượt quá 25 giây | ≤ 5% |

Ba mức cuối là mục tiêu đặt trước, chưa đo. Mốc so sánh từ Đồ án 1: một câu trả lời mất 6,6 giây (trung vị), 7/80 câu quá giờ. Không đạt thì báo số thật và thử mô hình khác, không hạ chuẩn an toàn để lấy tốc độ.

## 7. Thứ tự làm

| Bước | Nội dung | Xong khi |
| --- | --- | --- |
| A1 | Danh mục dùng chung, dị ứng thuốc (V54), đối chiếu | API đối chiếu chạy đúng, khai dị ứng được trên app |
| A2 | Bản nháp và xác nhận (V55), hai thẻ, đọc ngày tái khám | Đi hết luồng chính trên emulator, **chưa cần AI** |
| A3 | Đồng ý, vòng lặp, `/ai/agent/step`, tiến độ (V56) | Vòng lặp đạt mọi test với AI giả, chạy thử được với AI thật |
| A4 | Giao diện chat của agent | Hỏi và nhờ bằng lời chạy được trên emulator, ba vai trò không hỏng |
| A5 | Bộ đánh giá 60 nhiệm vụ | Có báo cáo số liệu |
| A6 | Thẻ nhắc trên Trang chủ | Tùy thời gian |

Mỗi bước là một nhánh và một PR. Xong A2 đã có một tính năng dùng được, kể cả khi phần AI gặp trục trặc.

## 8. Quyết định tôi tự chốt, để Kiệt rà

1. Mỗi phiên một người. Ví dụ "hôm nay cả nhà uống gì" trong lúc bàn **không có** ở bản đầu.
2. Khớp dị ứng thì phải tick xác nhận, không khóa hẳn.
3. Agent không soạn thuốc từ lời nói, chỉ từ đơn đã rà.
4. Bản nháp sống 24 giờ.
5. Giới hạn 4 lần gọi công cụ và 25 giây mỗi lượt.
6. App hỏi trạng thái mỗi giây thay vì dùng WebSocket, vì đơn giản hơn và chịu được mất mạng.
7. Không gửi tên bác sĩ cho AI.

## 9. Việc cần người ngoài nhóm

- **Danh mục hoạt chất và nhóm dị ứng** cần dược sĩ hoặc bác sĩ xem qua. Trước đó, báo cáo ghi rõ là danh mục do nhóm soạn để trình diễn.
- **Chính sách ai được đồng ý thay người phụ thuộc** vẫn là chính sách demo của Đồ án 1.

## 10. Để người làm tự quyết

Tên lớp và gói Java, cách chia file React Native, câu chữ của chỉ dẫn cho mô hình, kích thước nhóm luồng nền, cách bố trí test.
