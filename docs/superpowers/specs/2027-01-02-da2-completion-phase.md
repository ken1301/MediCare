# Phase hoàn thiện Đồ án 2

Kiệt chốt phạm vi ngày 02/01/2027. Việc nhỏ do người làm tự quyết. Vẫn hỏi riêng khi cần migration, đổi API, xóa dữ liệu, merge.

## Các điều đã chốt

| Epic | Kiệt chọn |
| --- | --- |
| E1 · OCR của nhóm | Tối ưu mô hình của nhóm, tiến tới **thay ML Kit** trong app |
| E2 · Trợ lý chăm sóc | Sửa lỗi còn lại và thêm thẻ nhắc ở Trang chủ. Không làm câu hỏi cả nhà |
| E3 · Đo bằng AI thật | Hạn mức **1 USD cho cả phase**, chỉ gửi dữ liệu giả, không gửi hai đơn thật |
| E4 · Điện thoại thật | Camera, nhắc thuốc khi khóa máy, đăng nhập Google. Kiệt tham gia một buổi gần cuối phase |
| E5 · Dọn và chốt | Người làm tự quyết |

## E1 · OCR của nhóm

Chọn cấu hình trên tập kiểm định, chấm tập test sau khi đã khóa. Không chọn cấu hình theo điểm tập test.

| Bước | Việc | Xong khi |
| --- | --- | --- |
| 1 | Tối ưu cách dùng mô hình sẵn có: chọn bản thường hay wide, khung cắt, đọc nhiều lần | Có số trên tập test, so với ML Kit |
| 2 | Huấn luyện thêm nếu bước 1 chưa đủ: dòng dài, khung cắt lệch | Có số trên tập test |
| 3 | Chạy trên Android: bộ phát hiện chữ và mô hình đọc chữ, đo thời gian, bộ nhớ, cỡ APK | Kết quả khớp bản máy tính, ≤ 5 giây mỗi đơn trên điện thoại thật |
| 4 | Đưa vào app sau một cờ bật tắt, ML Kit làm dự phòng khi mô hình lỗi | Test app đạt, quét được trên emulator và máy thật |
| 5 | Đổi mặc định sang mô hình của nhóm | Đạt cả ba điều kiện dưới |

**Điều kiện thay ML Kit** (tập test VAIPE-P, 176 đơn):
1. Tên thuốc và cách dùng còn nguyên vẹn cao hơn ML Kit, khoảng tin cậy 95% không chứa 0.
2. F1 từ cả trang không thấp hơn ML Kit.
3. Ảnh ngoài bộ VAIPE-P (30 đơn giả trong `evals/ocr`) không kém ML Kit ở tên thuốc, liều và số lần.

Điều kiện 3 quan trọng vì mô hình học từ một nguồn đơn in duy nhất. Không đạt thì báo số thật và giữ ML Kit làm mặc định.

**02/01/2027, Kiệt quyết định:** thay hẳn ML Kit bằng mô hình vòng 5, bỏ cả cờ bật tắt lẫn đường dự phòng. Bước 3 và 4 còn thiếu phần điện thoại thật: thời gian đọc và ảnh chụp đơn thật. Số đo: `evals/reports/ocr-real-photos-2027-01-02.md`.

## E2 · Trợ lý chăm sóc

- Thẻ "Có 2 liều chưa ghi nhận hôm nay" ở Trang chủ, khi có liều quá giờ từ 2 tiếng. Chạy bằng luật, không gọi AI, không gửi thêm thông báo.
- `emg-over` báo khẩn cấp thừa; "bé ngã hôm thứ hai" nhắc thừa.
- Cảnh báo AI dài dòng; giờ trống ở "trước ăn sáng".
- Thuốc đã qua ngày kết thúc không còn được tính là đang dùng.
- Lỗi để lại từ A2, A4: báo hết giờ nhầm khi mạng chậm, câu khẩn cấp đầu làm rơi đơn kèm, câu 409 chung chung, mã nháp 404 không tự bỏ.

**02/01/2027:** đã sửa hết các mục trên. Trong lúc đo còn lộ và đã sửa một lỗi mới: yêu cầu tới `/agent` để sót mã gia đình cho yêu cầu kế tiếp, gây 403 ngẫu nhiên. Số đo: `evals/reports/ocr-ai-2027-01-02.md`, `evals/reports/chat-2027-01-02-profile.md`.

## E3 · Đo bằng AI thật

Chạy một lượt mỗi bộ trên bản cuối: chat 80 câu, đọc đơn 30 đơn, trợ lý 60 nhiệm vụ. Mỗi lượt khoảng 0,01–0,03 USD. Ghi tổng chi phí ở bảng dưới, dừng khi chạm 1 USD.

| Ngày | Bộ | Chi phí (USD) | Cộng dồn |
| --- | --- | --- | --- |
| 02/01/2027 | Kiểm bản sửa E2: đọc đơn 2 lượt, chat nhóm hồ sơ 3 lượt, trợ lý nhóm khẩn cấp | 0,023 | 0,023 |
| 02/01/2027 | Đo cuối trên `main` `819d2709`: đọc đơn 30 đơn, chat 76/80, trợ lý 57/60 ở lượt đầu | 0,061 | 0,084 |
| 02/01/2027 | Chạy lại ba nhiệm vụ sau khi sửa: 10/10 lượt | 0,003 | 0,087 |
| 02/01/2027 | Chạy thử kịch bản demo trên emulator, 8 lần gọi | 0,002 | 0,089 |
| 02/01/2027 | Thử trợ lý trên điện thoại thật, 4 lần gọi | 0,001 | 0,090 |

## E4 · Điện thoại thật

Camera chụp đơn, thông báo khi khóa máy có PIN, đăng nhập Google, ba vai trò. Kiệt cắm máy và tự đăng nhập.

**02/01/2027**, POCO 23013PC75G, Android 13, bản debug, bản sao dữ liệu demo:

| Việc | Kết quả |
| --- | --- |
| Đọc đơn bằng mô hình của nhóm, một ảnh giả có sẵn, 19 dòng | 1,95 giây, kết quả tách đơn giống emulator |
| Cảnh báo dị ứng, trùng thuốc, lưu đơn, thẻ tái khám | Đạt |
| Nhắc thuốc khi máy khóa và tắt màn hình | Báo đúng 19:21:00; mở khóa và chạm thì vào đúng lịch của người đó |
| Báo thức sau khi cập nhật app; sau khi đăng xuất | Còn đủ; đã hủy hết |
| Trợ lý: hỏi lịch thuốc, soạn phiếu khám, câu khẩn cấp, dừng dùng hồ sơ | Đạt |
| Đặt khám từ trợ lý tới bác sĩ xác nhận có địa điểm | Đạt |
| Quản trị: bốn màn, chỉ xem | Đạt |
| Đăng nhập Google: tài khoản mới, hoàn tất hồ sơ, mở lại app, đăng xuất | Đạt |
| Camera: xin quyền và mở | Đạt, chưa chụp |

Lỗi tìm ra và đã sửa: lưu đơn quét xong không đặt lại báo thức; tiêu đề đậm rơi về font hệ thống; nền tab đang chọn mất bo góc.

Còn lại: ảnh chụp đơn in, bộ nhớ khi quét, khởi động lại máy, chữ 200% trên điện thoại. Màn khóa chưa kiểm phần chữ hiện ra khi điện thoại tắt nội dung nhạy cảm. Google trả tên theo thứ tự tên trước họ sau, nên app chào bằng chữ cuối của họ; người dùng sửa được ở bước hoàn tất hồ sơ.

## E5 · Dọn và chốt

- Xóa dữ liệu thử trong DB demo (gồm Cefuroxim mã 70, 71), sau khi Kiệt đồng ý.
- Cập nhật tài liệu, bảng số liệu cho báo cáo, kịch bản demo.

**02/01/2027:** đã xóa hai lịch thuốc thử (có sao lưu trước), cập nhật README, runbook, tài liệu AI chat và file cấu hình mẫu, gom số liệu vào [`docs/DA2_RESULTS_2027-01-02.md`](../../DA2_RESULTS_2027-01-02.md). Kịch bản demo mới để ngoài repo, đã đi thử trên emulator với bản sao dữ liệu.

## Thứ tự

E1 bước 1 → E2 → E1 bước 2–5 → E3 → E4 → E5. Mỗi phần là một nhánh và một PR. Nếu thiếu thời gian, cắt từ E1 bước 2 trước.
