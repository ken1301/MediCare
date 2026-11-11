# 02 — Frontend React Native

Contract chung: [01_CONTRACT.md](01_CONTRACT.md). Lát cắt `GENERAL` hiện có trong `apps/mobile-rn`: entry ở Home, consent trước khi chat, khôi phục session active, xóa lịch sử, structured safety fields và thu hồi consent. Feature flag `RN_FEATURE_AI_CHAT_ENABLED` mặc định tắt. PROFILE, chọn giữa nhiều session và FAQ tĩnh chưa triển khai. Dùng kiến trúc navigation/state đang có trong `App.tsx`; không thêm thư viện cho màn này.

## Điểm vào và phạm vi role

- Chỉ role `USER` thấy lối vào “Trợ lý sức khỏe” trong khu vực chăm sóc. Không nhầm với `FamilyChatScreen`, `GroupChatScreen`, `ConsultationScreen` (chat bác sĩ). ADMIN/DOCTOR không có entry V1; BE chặn riêng.
- Khi flag client/server chưa sẵn sàng: không hiện nút gửi AI; có thể hiện FAQ tĩnh nếu sản phẩm cần. Không dùng stub response của Python như câu trả lời y tế.
- Header chat giữ cấu trúc context hiện tại: tên gia đình đang chọn và người đang chăm sóc, dễ nhận ra ngay. Phải có nhãn mode rõ, không chỉ dựa vào màu.
- Không tự chọn hồ sơ của người khác chỉ vì đang ở một family. Mặc định là `GENERAL`; `PROFILE` chọn đúng `careProfile.profileId` đã được BE cho phép hoặc chọn lại trong màn hồ sơ hợp lệ.

## Sơ đồ màn và thứ tự tương tác

```text
Home/Family -> Trợ lý sức khỏe
  -> trạng thái chưa cấp AI_CHAT_MESSAGE_PROCESSING: FAQ tĩnh + nút “Bắt đầu hỏi AI”
     -> màn giải thích xử lý nội dung chat -> đồng ý / quay lại
  -> GENERAL chat + nhãn “Tư vấn chung”
     -> “Dùng hồ sơ” -> chọn người -> xem loại dữ liệu -> đồng ý riêng
     -> PROFILE chat trong session mới + nhãn tên người
        -> “Dừng dùng hồ sơ” -> thu hồi/đóng session -> GENERAL session mới
  -> Lịch sử: chỉ session thuộc user; PROFILE có nhãn hồ sơ, thao tác xóa
```

**Màn chat:** thanh trên gồm Back, “Trợ lý sức khỏe”, nút thông tin/quyền riêng tư. Dưới header đặt một dòng context nhỏ: `Gia đình: ... · Chăm sóc: ...` theo `CareContextBanner` hiện có; dòng tiếp theo là chip `Tư vấn chung` hoặc `Dựa trên hồ sơ của <tên>`. Không dùng hero/card lớn chiếm nửa màn. Phần nội dung là transcript dạng chat với user bubble và assistant block đọc dễ, mỗi phản hồi có nhãn nguồn gọn và CTA xem nguồn; giữ message composer cố định trên bàn phím và safe area. Nút `Dùng hồ sơ`/`Dừng dùng hồ sơ` đặt gần chip context, không giấu trong menu ba chấm.

**Màn đồng ý:** full screen/modal có tiêu đề, mô tả ngắn “AI sẽ đọc gì”, “AI sẽ không làm gì”, ai xử lý dữ liệu, nơi xử lý, thời hạn/lưu trữ và cách rút lại. Grant `AI_CHAT_MESSAGE_PROCESSING` áp dụng theo tài khoản, không phụ thuộc family đang chọn; nêu rõ nội dung người dùng tự gõ vẫn có thể chứa dữ liệu sức khỏe. `PROFILE` hiển thị người được chăm sóc + các category với checkbox bỏ chọn mặc định; grant này riêng theo profile/family/category. Hai hành động rõ `Đồng ý dùng hồ sơ` và `Tiếp tục tư vấn chung`. Không gộp đồng ý chat text và đồng ý profile trong một checkbox. Gắn link chính sách chi tiết; một banner dài trong chat không thay cho bước đồng ý.

**Lịch sử:** phân biệt GENERAL/PROFILE bằng icon + text; không đưa nội dung nhạy cảm vào preview notification hoặc Android recent-app snapshot. Xóa hiển thị trạng thái đang xử lý và kết quả, không hứa đã xóa bản provider/backup khi chưa xác nhận được.

## Trạng thái bắt buộc

| Trạng thái | UI/điều hướng |
|---|---|
| Chưa cấp `AI_CHAT_MESSAGE_PROCESSING` | FAQ tĩnh, không có composer gửi server; nút mở consent. |
| `AI_CHAT_MESSAGE_PROCESSING` đã cấp, PROFILE chưa cấp | GENERAL mở được; `Dùng hồ sơ` dẫn tới chọn profile + consent riêng. |
| PROFILE được cấp | Chip profile + category đang dùng; mỗi câu trả lời có nhãn nguồn hồ sơ và thời điểm dữ liệu. |
| Consent vừa thu hồi ở thiết bị khác | Dừng gửi, xóa draft/context PROFILE khỏi memory, đóng session, hiển thị `Quyền dùng hồ sơ đã kết thúc`; người dùng có thể mở GENERAL sau khi đủ grant chat. |
| Đổi family/profile hoặc logout | Hủy request đang chờ, xóa state tạm và không hiện transcript PROFILE của context cũ. Back về nơi an toàn. |
| Mạng mất/timeout | Giữ draft và cùng `X-Idempotency-Key` cho lần retry của đúng payload; không tạo key mới cho đến khi request có kết quả cuối. |
| Kết quả upstream chưa xác định | Hiện trạng thái chưa xác định; không tự gửi lại bằng key mới. Cho người dùng kiểm tra lịch sử và chủ động gửi request mới nếu cần. |
| Quota/AI service tắt | Không hiện nội dung stub như câu trả lời thật; gợi ý FAQ hoặc liên hệ bác sĩ nếu cần. |
| Dữ liệu hồ sơ không có/đã cũ | Nói rõ thiếu/cũ theo BE response; không thêm nhãn “đã kiểm tra hồ sơ” nếu không có fact được cấp. |
| Cảnh báo khẩn cấp | Phần cảnh báo dễ thấy, hành động liên hệ cấp cứu/cơ sở y tế; không che bởi CTA đặt lịch thường. |
| Nội dung dài, font lớn, keyboard mở | Transcript co giãn, text không tràn viền, composer luôn sử dụng được. |

## Gắn vào source

| Vị trí | Việc cần làm |
|---|---|
| `apps/mobile-rn/src/config/runtime.ts` | Thêm `RN_FEATURE_AI_CHAT_ENABLED`, mặc định false; không chứa provider key. |
| `apps/mobile-rn/src/api/aiChat.ts` | TypeScript types từ contract, wrappers dùng `requestJson`, `familyId`, `idempotencyKey`; không gửi `consentGiven` cũ hoặc raw profile data. |
| `apps/mobile-rn/src/screens/AiChatScreen.tsx` | Transcript, composer, chip mode/profile, safety/source details, error/empty/loading. |
| `apps/mobile-rn/src/screens/AiChatConsentScreen.tsx` | Disclosure + grant/revoke; không dùng consent OCR. |
| `apps/mobile-rn/App.tsx` và navigation helpers | Route user-only, reset khi `session`, `activeFamilyId`, `selectedCareProfile` đổi; back behavior không quay về transcript sai context. |
| `apps/mobile-rn/src/theme/tokens.ts` | Dùng token hiện tại: brand `#00629D`, AI semantic violet `#6E55A3` ở nhãn/ngữ cảnh; primary CTA vẫn brand blue. Giữ Manrope/Inter, scale/spacing/radius chung. Không thêm gradient hay hệ font mới. |

State server: consent/capabilities/sessions/messages lấy lại từ BE khi focus/reconnect; không chỉ tin cache client. State local: draft, expanded source, current mode selection. Không persist raw prompt/response/profile context vào AsyncStorage/MMKV; nếu cần lưu draft, chỉ lưu GENERAL sau khi đánh giá riêng. Hủy `AbortController` khi đổi context, nhưng BE vẫn phải tự chặn response của request đã chạy.

## Chi tiết UI/UX

- Thành phần chat có content density đủ: một header gọn, một hàng context/mode, transcript chiếm phần lớn màn. Tin nhắn AI gồm tóm tắt ở đầu, tối đa vài ý theo bullet, nguồn ở cuối. `recommendedActions` chỉ render hành động đã được FE hỗ trợ và BE cho phép; không có action tự ghi y tế.
- Nguồn hồ sơ hiển thị “Lịch thuốc đã lưu · cập nhật ...”, tránh hiện raw ID. Nguồn kiến thức có tên, đơn vị, ngày rà soát và link hợp lệ. Nếu không có nguồn, phản hồi phải hiển thị mức không chắc chắn; không giả lập tài liệu.
- Cảnh báo y tế không chỉ bằng màu: có nhãn chữ, icon hệ thống và hành động cụ thể. Tránh lặp disclaimer sau từng câu nếu đã có banner thường trực; trường hợp rủi ro vẫn hiển thị cảnh báo tại phản hồi.
- Có `accessibilityLabel` cho mode, profile, consent category, source, emergency CTA. Tappable area tối thiểu 44 pt, font scaling Android lớn, light/dark, landscape nếu app hỗ trợ. Kiểm tra TalkBack, thứ tự focus và announce khi mode đổi.
- Dùng list ảo hóa nếu transcript dài; không mount toàn lịch sử. Phân trang từ BE; tải cũ khi scroll. Kiểm tra keyboard, safe area, back Android và đổi app/khôi phục.

## Checklist FE

- [ ] USER thấy entry; DOCTOR/ADMIN không thấy; gọi endpoint trực tiếp bằng role sai vẫn bị BE từ chối.
- [ ] Không có grant `AI_CHAT_MESSAGE_PROCESSING` thì không gửi câu hỏi đến model; FAQ vẫn đọc được.
- [ ] GENERAL request không có `profileId`, không giữ history PROFILE.
- [ ] PROFILE yêu cầu chọn người/category và consent; tên hồ sơ hiển thị trên mọi phản hồi.
- [ ] Đổi family/profile/logout/revoke trong khi đang chờ phản hồi không hiển thị dữ liệu của context cũ.
- [ ] Tất cả state trong bảng trên được thử trên emulator với cỡ chữ lớn; không tràn khung, không chạm nhầm.
- [ ] OCR flow và consent độc lập; AI Chat flag không làm OCR tự bật.
