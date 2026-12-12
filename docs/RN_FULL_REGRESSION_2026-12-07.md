# Kiểm thử toàn diện MediCare RN · 07/12/2026

Nhánh `test/full-regression` từ `main` @ `0896fecc` (sau Phase 0–4).
Dữ liệu: stack rn-local đang chạy, không seed lại (theo yêu cầu của Kiệt). Dữ liệu tạo trong lúc kiểm được ghi thẳng vào DB này.
Ảnh: `RN_RUNTIME_EVIDENCE/full-1207/` (không commit).

## Môi trường

| Mục | Giá trị |
| --- | --- |
| Emulator | `medicare_audit_361`, Android 16, 1080×2400 |
| Backend | Spring Boot, profile `qa`, migration mới nhất V47 |
| AI service | `medicare-ai` (OpenAI, dữ liệu giả lập) |
| Thư OTP | Mailpit local (127.0.0.1:8025) |
| Node | 25.6.1 (runbook khuyên 22; Jest/Metro vẫn chạy được) |
| Dữ liệu lúc bắt đầu | 6 tài khoản (1 ADMIN, 2 DOCTOR, 3 USER), 2 gia đình, 7 hồ sơ |

## Lớp tự động

| Bộ | Kết quả |
| --- | --- |
| RN tsc, ESLint | Đạt |
| RN Jest | 70 suite / 321 test đạt (sau các bản sửa ngày 07–08/12) |
| Backend `mvnw test` | 1103 test, 0 lỗi, 3 bỏ qua (symlink trên Windows), chạy lại sau bản sửa ngày 08/12 |
| AI service unittest | 63 test đạt (máy local và trong container) |
| `Test-RnLocal.ps1` | Đạt: đăng nhập, xoay vòng/thu hồi refresh token cho USER, DOCTOR, ADMIN |
| `Test-RnLocalFeatures.ps1` | Đạt: smoke đọc cho ba vai trò |
| `Test-RnRouteInventory.ps1` | Đạt: 23 màn được App.tsx import |
| `Test-RnAccessibility.ps1` | Lỗi → đã sửa (T-01), giờ đạt: 291 Pressable, 46 TextInput |
| `Test-RnSource.ps1` | Prettier lỗi 4 file → đã sửa (T-02). Bước Jest bị PowerShell 5.1 coi stderr là lỗi (T-03, giới hạn của script); chạy tay Jest, bundle Metro release và `lintDebug` đều đạt |

## E2E trên emulator

Trạng thái: Đạt, Lỗi, Bị chặn, Hoãn, Chưa chạy.

### Khách và phiên

| Ca | Phạm vi | Trạng thái | Ghi chú |
| --- | --- | --- | --- |
| AUTH-01 | Splash, Onboarding | Đạt | 3 trang; Back từ trang 2 về trang 1 (UX-01 cũ đã hết); hoàn tất vào Đăng nhập, mở lại không hiện lại. Ảnh AUTH01-* |
| AUTH-02 | Đăng nhập | Đạt | Trống → "Vui lòng nhập email và mật khẩu."; email sai dạng → báo ngay dưới ô (UX-02 cũ đã hết); sai mật khẩu → "Email hoặc mật khẩu không chính xác."; đúng → Trang chủ. Lỗi nhỏ E-01 |
| AUTH-03 | Đăng ký, chính sách, hoàn tất hồ sơ | Đạt | Trống, chưa tích đồng ý, xem chính sách và quay lại, đăng ký `reg1207a@…`, đăng nhập, lưu trống bị chặn, ngày sinh tự định dạng, lưu → Trang chủ; mở lại app vào thẳng Trang chủ (UX-07 cũ đã hết). Lỗi nhỏ E-02, E-03 |
| AUTH-04 | Quên mật khẩu, OTP | Đạt | Phase 4: Mailpit nhận thư, mã sai bị từ chối (chỉ hiện lỗi), mã đúng đổi được, không dùng lại được mã |
| AUTH-05 | Google | Hoãn | Kiệt hoãn; project OAuth riêng đã sẵn |
| AUTH-06 | Phiên, đổi vai trò | Đạt | Mở lại app giữ phiên; đăng xuất/đăng nhập USER, DOCTOR, ADMIN; xoay vòng và thu hồi refresh token đạt qua `Test-RnLocal.ps1` |

### USER

Tài khoản `reg1207a@…` (tạo ở AUTH-03) và patient@. Người được chăm sóc: "Be Test" trong "Gia dinh Test 1207".

| Ca | Phạm vi | Trạng thái | Ghi chú |
| --- | --- | --- | --- |
| U02 | Chọn người, ngữ cảnh | Đạt | Tài khoản mới: danh sách trống có lối tạo gia đình; sau khi tạo, hồ sơ phụ thuộc hiện trong danh sách |
| U03 | Tạo gia đình, mã, QR | Đạt | Tạo "Gia dinh Test 1207"; mã mời và QR có hạn 7 ngày. Lỗi E-04 (lần chạm đầu khi bàn phím mở chỉ ẩn bàn phím) |
| U04 | Lời mời | Đạt | Mời patient@, patient@ chấp nhận, thấy 3 gia đình. Lỗi E-06 |
| U05 | Vai trò gia đình | Đạt | Đổi patient@ sang Quản trị có hộp xác nhận. Lỗi E-05 |
| U06 | Xóa thành viên | Đạt | Hủy rồi xác nhận; patient@ rời gia đình |
| U07 | Người phụ thuộc, hồ sơ y tế | Đạt | Thêm "Be Test" (Con, 01/06/2022); sửa chiều cao, cân nặng, nhóm máu, dị ứng, bệnh nền; Tổng quan hiện đúng. Lỗi E-07, E-08, E-09 |
| U08 | Tăng trưởng | Đạt | Lưu trống bị chặn; thêm 01/09/2026 16,1 kg 100 cm; danh sách và biểu đồ cập nhật. Màn không có sửa/xóa số đo (đúng thiết kế hiện tại). E-04 lặp lại ở form này |
| U09 | Tủ thuốc gia đình | Đạt | Tạo tủ, lưu trống bị chặn, thêm, sửa số lượng 2 → 1,5, hủy xóa, xóa. Lỗi E-13 |
| U10 | Lịch thuốc | Đạt sau sửa | Trước sửa: chọn 2 hoặc 3 lần/ngày không lưu được (E-10). Sau sửa: tạo 2 lần/ngày sinh hai liều 08:00 và 20:00, đánh dấu đã uống, sửa sang 3 lần/ngày, hủy xóa, xóa |
| U11 | Tiêm chủng | Đạt | Lưu trống bị chặn; thêm MMR; đổi lịch bằng picker ngày; ngày tiêm trong tương lai bị chặn; xác nhận đã tiêm |
| U12 | Lịch hẹn | Đạt sau sửa | Picker giờ chạy; thêm, sửa ghi chú, ghi kết quả khám. Bấm Hủy hủy ngay không hỏi (E-16), đã sửa: có hộp xác nhận, "Giữ lịch" giữ nguyên. Lỗi E-17 |
| U13 | Hồ sơ bác sĩ, gửi yêu cầu | Đạt | Thẻ tách "Khám cho Be Test" và người liên hệ; xem hồ sơ bác sĩ (số chứng chỉ che); gửi trống bị chặn; gửi tư vấn trực tuyến 10/12 09:00 → Đang chờ. Lỗi E-18 |
| U14 | Tin nhắn tư vấn | Chuyển H2 | Cần bác sĩ nhận yêu cầu trước |
| U15 | Chat gia đình | Đạt | Gửi trống không gửi; gửi tin, hiện giờ gửi. Lỗi E-19 |
| U16 | Chat nhóm | Đạt | Gửi tin trong "Me va Be MediCare" |
| U17 | Hội nhóm, bài viết | Đạt | Khám phá, tham gia, thích, bình luận, đăng bài → Chờ duyệt (để ADMIN/HOST duyệt ở H3). Lỗi E-20 |
| U18 | Cẩm nang, báo cáo | Đạt | Báo cáo bài: chưa chọn lý do thì không gửi; chọn lý do → "Đã gửi báo cáo". 08/12: patient@ đọc bài của bác sĩ, không thấy nút viết bài, thích (0 → 1, nút đổi thành "Bỏ thích") và bình luận hiện ngay |
| U19 | Thông báo | Đạt | Có thông báo lời mời được chấp nhận; bấm vào thì đánh dấu đã đọc, chấm đỏ mất. Lỗi E-21 |
| U20 | Tài khoản, chính sách, xóa tài khoản | Đạt | Sửa ngày sinh, giới tính; xem chính sách; tài khoản dùng một lần `del1207@…`: gõ "delete" thì nút không chạy, gõ "DELETE" → hộp xác nhận → bị đăng xuất, đăng nhập lại bị từ chối. Lỗi E-12, E-23 |
| U21 | AI chat, OCR | Đạt | Chưa đồng ý chỉ có FAQ và nút 115; chưa tích thì không đồng ý được; câu khó thở tím môi → thẻ "Cần hỗ trợ y tế khẩn cấp" + Gọi 115 + Đặt khám; đồng ý dùng hồ sơ → trả lời dựa trên hồ sơ (chưa có dị ứng); thu hồi → về Tư vấn chung. OCR: mở được màn quét từ form lịch thuốc |

### DOCTOR

| Ca | Phạm vi | Trạng thái | Ghi chú |
| --- | --- | --- | --- |
| D01 | Hàng đợi, lịch làm việc | Đạt | pediatric@: 3 số (cần phản hồi, hôm nay, đang tư vấn); thẻ gom người liên hệ, gia đình, hình thức, giờ, lý do |
| D02 | Hẹn giờ, từ chối | Đạt | Hẹn 10/12 09:00 cho Be Test; từ chối Be Na: thiếu lý do bị chặn, có lý do → Đã từ chối. Lỗi thiếu lý do hiện ngoài tầm nhìn (như E-18). Form hẹn giờ mặc định 09/12 chứ không lấy ngày người bệnh chọn. **08/12:** lỗi thiếu lý do hiện ngay dưới nút (kiểm trên emulator); form hẹn giờ lấy ngày giờ người bệnh ghi kiểu "9/12 · 10:30" (mới qua test, yêu cầu trên máy chỉ ghi "Buoi toi" nên form giữ mặc định là đúng) |
| D03 | Tư vấn, hạn chế, hoàn tất | Đạt | Bác sĩ gửi tin; hạn chế → phía người dùng chỉ xem, không có ô nhập; mở lại chat; hoàn tất có hộp xác nhận → Đã hoàn tất |
| D04 | Mất mạng, quay lại | Đạt, có ghi chú | Gỡ `adb reverse` 8080: phòng tư vấn báo "Mất kết nối", tin không gửi và giữ nguyên chữ; có mạng lại không tự kết nối, phải quay ra vào lại (E-24). **08/12:** dừng hẳn backend → "Mất kết nối. Đang thử lại...", sau 5 lần "Ứng dụng vẫn tự thử lại", có nút "Kết nối lại"; bật backend → tự về "Đã kết nối" không cần thao tác |
| D05 | Nộp eKYC từ USER | Đạt | reg1207a nộp số chứng chỉ, chuyên khoa, nơi công tác, ảnh → "Đang chờ duyệt" |
| D06 | Yêu cầu lập nhóm | Đạt (08/12) | Cộng đồng → "Đề xuất" → điền form → "Yêu cầu đã gửi; ADMIN sẽ xem xét.", thẻ "Đang chờ duyệt", chặn gửi thêm khi còn yêu cầu chờ |
| D07 | Cẩm nang | Đạt (08/12) | "Viết bài cẩm nang" → tiêu đề, nội dung, thẻ → bài hiện đầu danh sách với tên bác sĩ, ngày và thẻ |
| D08 | Quản trị nhóm HOST/MODERATOR | Đạt | moderator@ (Host): đổi Test Dang Ky thành Điều hành, bắt buộc lý do, nhật ký ghi lại; hàng chờ duyệt bài. Lỗi E-20, E-26 |

### ADMIN

| Ca | Phạm vi | Trạng thái | Ghi chú |
| --- | --- | --- | --- |
| A01 | Tổng quan | Đạt | Số người dùng, bác sĩ; hàng việc (1 hồ sơ bác sĩ, 2 báo cáo); xu hướng 7 ngày |
| A02 | Người dùng, tìm kiếm | Đạt | Tìm theo email; reg1207a hiện vai trò Bác sĩ sau khi duyệt. Lỗi E-27 |
| A03 | Khóa/mở khóa, lịch sử | Đạt | Khóa và mở khóa reg1207a có lý do; tab Lịch sử ghi người làm, trạng thái, quyền, lý do. Chưa thử đổi quyền admin |
| A04 | Duyệt hồ sơ bác sĩ | Đạt | Xem ảnh phóng to; phê duyệt bắt buộc phạm vi, ghi chú, thời hạn và căn cứ; duyệt xong tự tạo "Phòng tư vấn - BS. Test Dang Ky". Bấm Back khi bàn phím mở làm đóng hộp duyệt và mất chữ (UX-05 cũ còn). **08/12:** đã sửa (E-04), mới qua test vì lúc kiểm lại không còn hồ sơ chờ duyệt |
| A05 | Hội nhóm | Đạt một phần | Xem chờ duyệt (rỗng), danh sách nhóm. Chưa thử tạm khóa |
| A06 | Báo cáo chờ xử lý | Đạt | Gỡ bài bị báo cáo (có hộp xác nhận); hai báo cáo cùng bài được xử lý cùng lúc |
| A07 | Lịch sử kiểm duyệt | Đạt | Khởi động lại app, tab Đã xử lý vẫn còn hai báo cáo, nội dung "không còn hiển thị" |
| A08 | Phiên quản trị | Đạt | Đăng xuất quản trị, đăng nhập lại các vai trò khác |
| A09 | Cẩm nang, theo dõi | Đạt (08/12) | Tab quản trị mới "Cẩm nang": thấy bài của bác sĩ kèm số lượt thích, bình luận; đăng bài "Lich tiem chung mua dong 1208" hiện đầu danh sách. Chữ 200%: thanh quản trị xếp 2 hàng × 3 tab |

### Gián đoạn và hành trình xuyên vai trò

| Ca | Phạm vi | Trạng thái | Ghi chú |
| --- | --- | --- | --- |
| X01 | Bấm Lưu hai lần | Đạt (08/12) | Tăng trưởng: ba lần chạm "Lưu" gần như cùng lúc → chỉ một bản ghi (đếm qua API). Ảnh x01-* |
| X02 | Mất mạng | Đạt một phần | Xem D04 |
| X03 | Đổi nhanh tab/vai trò | Đạt (08/12) | ADMIN 30 lần chạm qua 6 tab, USER 20 lần qua 5 tab xen mở màn con, DOCTOR 20 lần; đổi ADMIN → USER → DOCTOR → USER liên tục. Không lỗi JS/native trong logcat, dừng đúng màn cuối |
| X04 | Picker, bàn phím, modal | Đạt sau sửa | Picker ngày (tiêm chủng), giờ (lịch hẹn), ảnh (eKYC) chạy. Bàn phím che ô chat (E-19) và nuốt lần chạm đầu (E-04), đã sửa và kiểm lại trên emulator |
| X05 | Nội dung dài, danh sách lớn | Đạt sau sửa (08/12) | Cuộn hết 125 thông báo tới mục cuối, không lỗi. Thuốc tên ~150 ký tự trong tủ thuốc: tên xuống dòng đúng, nhưng nút Sửa/Xóa in cả tên và tràn viền (E-28, đã sửa) |
| X06 | Quyền đổi khi đang mở | Đạt một phần | Bác sĩ hạn chế chat → người dùng mở lại phòng thì chỉ xem |
| X07 | Hai actor | Đạt | Tư vấn hai chiều reg1207a ↔ pediatric@; thông báo lịch xác nhận và tin nhắn mới |
| H1 | Chăm sóc gia đình | Đạt | U03–U12 trên người phụ thuộc Be Test |
| H2 | Đặt lịch → hoàn tất tư vấn | Đạt | U13 → D02 → U14 → D03 |
| H3 | Hội nhóm, kiểm duyệt | Đạt | Đăng bài → Chờ duyệt → Host duyệt; báo cáo → ADMIN gỡ → lịch sử còn sau khởi động lại |
| H4 | Vòng đời bác sĩ | Đạt | USER nộp eKYC → ADMIN duyệt → vai trò Bác sĩ, có phòng tư vấn riêng |
| H5 | Quản trị người dùng | Đạt | Khóa, mở khóa, lịch sử; xóa tài khoản dùng một lần ở U20 |

## Lỗi tìm thấy

| Mã | Mức | Mô tả | Xử lý |
| --- | --- | --- | --- |
| T-01 | Trợ năng | Nút "Xem yêu cầu đã gửi" (Trang chủ) và nút Hủy của hộp báo cáo thiếu `accessibilityLabel` | Đã sửa, `267fa892` |
| T-02 | Công cụ | 4 file lệch Prettier làm `Test-RnSource.ps1` dừng | Đã sửa, `267fa892` |
| T-03 | Công cụ | `Test-RnSource.ps1` dừng ở bước Jest trên Windows PowerShell 5.1 vì Jest ghi ra stderr | Ghi nhận; chạy bằng PowerShell 7 hoặc chạy tay |
| E-01 | Thấp · giao diện | Đăng nhập: dòng lỗi email nằm sát nhãn "Mật khẩu" bên dưới | Đã sửa, `1b029649`; kiểm trên emulator |
| E-02 | Thấp · giao diện | Hoàn tất hồ sơ: gợi ý "Ngày sinh hợp lệ…" dính sát đáy ô ngày sinh | Đã sửa, `1b029649`; mới qua test (cần tài khoản mới chưa hoàn tất hồ sơ) |
| E-03 | Thấp · trợ năng | Hoàn tất hồ sơ: nút hiện "Tiếp tục" nhưng nhãn đọc là "Lưu hồ sơ sức khỏe" (tên hiển thị và tên đọc lệch nhau) | Đã sửa, `1b029649`; mới qua test |
| E-04 | Trung bình · thao tác | Lần chạm đầu vào nút hoặc ô khác khi bàn phím đang mở chỉ ẩn bàn phím (thiếu `keyboardShouldPersistTaps`). Gặp ở tạo gia đình, tăng trưởng, hộp duyệt eKYC | Đã sửa cho 13 màn có form, `6bdcd7ff`. Hộp duyệt eKYC: Back giờ ẩn bàn phím trước, không đóng hộp, `1b029649`; mới qua test |
| E-05 | Thấp · nội dung | Quản lý gia đình hiện "OWNER" thay vì "Chủ hộ" | Đã sửa, `1b029649`; kiểm trên emulator |
| E-06 | Thấp · thao tác | Bàn phím che nút "Gửi lời mời", màn không cuộn tới | Đã sửa, `1b029649`; kiểm trên emulator: bàn phím mở vẫn cuộn tới nút, "Đã gửi lời mời." hiện ngay dưới nút |
| E-07 | Thấp · trợ năng | Nút "Sửa thông tin hồ sơ" (~27×20 dp) và "Xem tất cả thuốc" (~45×28 dp) nhỏ hơn 48 dp | Đã sửa, `1b029649`; kiểm trên emulator (48×48 dp và 61×48 dp) |
| E-08 | Trung bình · phản hồi | Quản lý gia đình: lỗi và thông báo hiện ở đầu màn, lưu người phụ thuộc trống không thấy phản hồi | Đã sửa, `1b029649`; kiểm trên emulator: lỗi người phụ thuộc trống hiện dưới nút Lưu |
| E-09 | Thấp · giao diện | Ô nhập người phụ thuộc không có nền, Android vẽ gạch chân mặc định | Đã sửa, `1b029649`; kiểm trên emulator |
| E-10 | Cao · chức năng | Lịch thuốc: luôn gửi `timesPerDay: 1`, nên 2 hoặc 3 lần/ngày bị server từ chối với thông báo lộ mã `TWICE_DAILY`; ô giờ uống nuốt dấu phẩy khi gõ | Đã sửa, `c415288a` |
| E-11 | Thấp · trợ năng | Hai liều cùng thuốc trong ngày có cùng nhãn "Đánh dấu đã uống …", không nêu giờ | Đã sửa, `1b029649`; kiểm trên emulator ("… lúc 08:00", "… lúc 20:00") |
| E-12 | Thấp · dữ liệu | Tài khoản: "Ngày sinh: Chưa cập nhật" dù đã nhập ngày sinh lúc hoàn tất hồ sơ | Đã sửa, `edeae613` + `1b029649`; kiểm qua API và trên emulator với tài khoản mới reg1208a (Ngày sinh 15/03/1999). Hồ sơ đã nằm trong gia đình (dữ liệu seed) không chép ngược sang tài khoản |
| E-13 | Thấp · form | Tủ thuốc: ô hạn dùng không tự chèn "/" như các form khác; lỗi kiểm tra kèm nút "Tải lại tủ thuốc" không liên quan; nút hủy ở form thêm đọc là "Hủy sửa thuốc" | Đã sửa, `1b029649`; kiểm trên emulator ở chữ 100% và 200% |
| E-14 | Thấp · nhất quán | Ngày hiện theo nhiều kiểu: tăng trưởng 2026-12-08, lịch hẹn 9/12/2026, các màn khác 08/12/2026. Ba màn Tăng trưởng, Lịch thuốc, Tiêm chủng dùng ba kiểu header khác nhau | Đã sửa, `1b029649`; kiểm trên emulator: ngày DD/MM/YYYY, ba màn cùng `ScreenHeader` |
| E-16 | Trung bình · an toàn thao tác | Lịch hẹn: bấm Hủy hủy ngay, không hỏi xác nhận | Đã sửa, `0cc83a8c` |
| E-17 | Thấp · nghiệp vụ | Ghi kết quả khám được cho lịch hẹn chưa tới ngày (ngày mai), lịch chuyển sang Đã hoàn tất | Đã sửa, `edeae613` + `1b029649`: server từ chối, app ẩn ô kết quả và nút "Đã khám" trước ngày hẹn; kiểm trên emulator với lịch ngày mai |
| E-18 | Trung bình · phản hồi | Đặt khám: bấm "Gửi yêu cầu" ở thanh dưới khi thiếu lý do, lỗi hiện ở đầu màn (ngoài tầm nhìn), kèm nút "Thử lại" không liên quan, nội dung nói chung chung "chọn bác sĩ, hồ sơ và nhập nội dung" | Đã sửa, `1b029649`; kiểm trên emulator ở chữ 100% và 200%: lỗi hiện trong thanh gửi, nói rõ thiếu bác sĩ hay thiếu lý do |
| E-19 | Cao · thao tác | Android 16 (edge-to-edge) bỏ qua `adjustResize`: bàn phím che ô nhập và nút Gửi ở chat gia đình, chat AI (và nhiều khả năng chat nhóm, tư vấn); phải ẩn bàn phím mới bấm Gửi được. Có thể cùng gốc với E-06 | Đã sửa, `6bdcd7ff`; kiểm trên emulator: chat gia đình, chat nhóm, AI chat. Phòng tư vấn mới qua test. Gia đình (E-06) kiểm ngày 08/12 |
| E-20 | Thấp · nội dung | Hội nhóm: vai trò hiện "Host" (tiếng Anh); thành viên thường cũng thấy nút đọc là "Mở quản trị thành viên nhóm"; có nút "Báo cáo" trên bình luận của chính mình; nút "Hủy" soạn bài ~27×20 dp | Đã sửa, `1b029649`; kiểm trên emulator (Trưởng nhóm/Điều hành, "Xem thành viên nhóm", không có Báo cáo trên bình luận của mình, nút Hủy 51×48 dp) |
| E-21 | Thấp · điều hướng | Bấm thông báo "lời mời gia đình được chấp nhận" mở tab Sức khỏe, không mở Gia đình của tôi | Đã sửa, `1b029649`; mới qua test |
| E-23 | Thấp · nội dung | Xóa tài khoản: chữ xác nhận là "DELETE" tiếng Anh; ô mật khẩu chỉ có placeholder; nút không phản hồi gì khi chữ xác nhận sai | Đã sửa, `1b029649`; kiểm trên emulator với tài khoản thử (không xóa thật): chữ XÓA, nhãn mật khẩu, báo lỗi khi sai chữ, nhập "xoa" vẫn nhận |
| E-24 | Thấp · kết nối | Phòng tư vấn không tự kết nối lại khi có mạng, phải quay ra vào lại; kéo làm mới danh sách khi mất mạng không báo lỗi. Thông báo "tin nhắn tư vấn mới" mở danh sách yêu cầu, không mở thẳng phòng. Phía bác sĩ, phòng trống ghi "Bắt đầu cuộc trò chuyện với bác sĩ" | Đã sửa, `1b029649`; kiểm trên emulator: tự kết nối lại, thông báo mở thẳng phòng. Kéo làm mới khi mất mạng và chữ phòng trống phía bác sĩ mới qua test |
| E-25 | Cao · điều hướng | Từ `f8059981` tab bar DOCTOR bỏ Cộng đồng, ADMIN cũng không có. Server chỉ cho DOCTOR/ADMIN viết cẩm nang, nên trong app hiện không ai viết được cẩm nang; bác sĩ cũng mất lối gửi đề xuất lập nhóm | Đã sửa (08/12): bác sĩ có lại tab Cộng đồng (`1e894961`), ADMIN có tab Cẩm nang; kiểm trên emulator ở chữ 100% và 200% |
| E-26 | Trung bình · giao diện | Hội nhóm: nút nổi "Viết bài" đè lên nút "Từ chối" của bài thứ hai trong hàng chờ duyệt | Đã sửa, `1b029649`; kiểm trên emulator |
| E-27 | Trung bình · quản trị | ADMIN vẫn thấy "Mở khóa" và "Cấp quyền admin" cho tài khoản đã xóa ("Deleted user"); nhật ký hiện mã thô BANNED/ACTIVE/DOCTOR, ROLE_UPDATED | Đã sửa, `edeae613` + `1b029649`; kiểm trên emulator |
| E-28 | Thấp · giao diện | Tủ thuốc: nút Sửa/Xóa in cả tên thuốc, tên dài làm chữ tràn khỏi viền nút (tìm ở X05) | Đã sửa, `1b029649`: chữ hiện "Sửa"/"Xóa", tên thuốc giữ trong nhãn đọc; kiểm trên emulator |
| E-29 | Thấp · nội dung | Tăng trưởng: biểu đồ luôn ghi "6 lần ghi nhận gần nhất" dù chỉ có 1 lần | Đã sửa, `1b029649`; kiểm trên emulator |
| E-30 | Thấp · giao diện | Xóa tài khoản: tiêu đề thẻ lệch lề, ô mật khẩu không có nền nên Android vẽ gạch chân | Đã sửa, `1b029649`; kiểm trên emulator |

## Kiểm lại ngày 08/12

Sửa trong `edeae613` (backend) và `1b029649` (RN). Toàn bộ lỗi E-xx đã xử lý; X01, X03, X05 đã chạy. Ảnh `fix-*`, `x0*-*` trong `RN_RUNTIME_EVIDENCE/full-1207/`.

Chữ 200% đã xem lại: form tủ thuốc có lỗi, thanh gửi đặt khám có lỗi. Các màn còn lại chỉ kiểm ở 100%.

Dữ liệu tạo thêm trong DB local khi kiểm lại:

- Tài khoản `reg1208a@…` (ngày sinh 15/03/1999), mật khẩu sinh ngẫu nhiên, chỉ lưu trong scratchpad.
- patient@: một chỉ số tăng trưởng 08/12 (60 kg, 170 cm); lịch hẹn "Phong kham E17" đã hủy; bình luận "Cam on bac si" trong nhóm Me va Be MediCare.
- Gia dinh A: tủ thuốc gia đình (đang rỗng). Lời mời và thuốc thử đã xóa.

## Thanh tab quản trị (08/12)

Kiệt thấy thanh tab ADMIN 6 mục quá chật. Đã gộp còn 4 tab là Tổng quan · Người dùng · Bác sĩ · Cộng đồng (`05f3e99a`). Tab Cộng đồng có thanh chọn Báo cáo · Hội nhóm · Cẩm nang và mở sẵn ở Báo cáo. Bấm lại tab đang mở thì giữ nguyên mục đang xem. Thẻ "Cần xử lý" ở Tổng quan mở thẳng mục tương ứng. Đã kiểm trên emulator ở chữ 100% và 200%: một hàng, không còn chia hai hàng. Ảnh `admin-community-*` trong `RN_RUNTIME_EVIDENCE/full-1207/`.

## Cẩm nang dạng bài đăng và nút thu hồi (08/12)

Theo góp ý của Kiệt (`2479914e`):

- Màn Cẩm nang hiển thị bài như bài đăng mạng xã hội. Mỗi thẻ có avatar, tác giả, vai trò hoặc chuyên khoa kèm thời gian tương đối, nội dung rút gọn và "Xem thêm". Dưới thẻ là dòng số lượt thích và bình luận, cùng hai nút Thích và Bình luận. Thích được ngay từ danh sách.
- Trang chi tiết hiện bình luận dạng bong bóng, có ô viết bình luận kèm nút gửi.
- Nút ở hồ sơ bác sĩ đã duyệt đổi thành "Thu hồi bác sĩ" để không bị cắt chữ.
- Đã kiểm trên emulator: ADMIN ở chữ 100% và 200%, USER ở 100%. Đã bấm thích rồi bỏ thích để giữ nguyên dữ liệu. Ảnh `articles-fb-*`, `revoke-label-100` trong `RN_RUNTIME_EVIDENCE/full-1207/`. DOCTOR chưa xem trên máy.

## Quản lý Cẩm nang (09/12)

Phạm vi Kiệt duyệt ngày 08/12. Migration `V48__manage_health_articles_and_comments.sql` (đã hỏi trước).

**Bài viết**

- Bác sĩ thao tác trên bài của mình: viết, sửa, xóa. ADMIN thao tác trên mọi bài: ghim (tối đa 3), xóa. ADMIN không sửa bài của người khác.
- Mỗi bài có tối đa 6 ảnh. Khi soạn được đổi thứ tự và gỡ ảnh. Ảnh hiện dạng lưới, bấm vào mở trình xem vuốt được.
- Xóa là xóa mềm. ADMIN xóa thì báo cáo liên quan chuyển sang đã xử lý và tác giả nhận thông báo. Tác giả tự xóa thì không có thông báo.
- USER và DOCTOR báo cáo được bài của người khác. Mỗi người chỉ báo cáo một bài một lần.

**Bình luận**

- Sửa và xóa bình luận của mình. Bình luận bị xóa mà còn trả lời thì hiện chỗ giữ.
- Trả lời một cấp, có tiền tố "@tên".
- Tim bình luận.
- Tác giả bài nhận thông báo khi có bình luận mới. Người được trả lời cũng nhận thông báo. Bấm thông báo mở thẳng bài.

**Liên kết với đặt khám**

- Bấm avatar tác giả mở thẻ tác giả. Từ thẻ có thể đặt khám (điền sẵn bác sĩ và ghi chú "Sau khi đọc bài …"), xem hồ sơ bác sĩ, mở nhóm của bác sĩ.
- Hồ sơ "Chỉ xem" không thấy nút đặt khám.
- Hồ sơ bác sĩ có danh sách 3 bài cẩm nang mới nhất. Back quay về bài đang đọc.

**Hội nhóm**

- Sửa, xóa và tim bình luận trong nhóm.

**Báo cáo quản trị**

- Báo cáo Cẩm nang hiện nhãn "Bài cẩm nang" hoặc "Bình luận cẩm nang" kèm tên bài. Sau khi gỡ, nhãn vẫn đúng trong lịch sử.

**Sửa thêm trong lúc kiểm**

- Nút Back cứng khi đang xem chi tiết bài đưa về Trang chủ. Đã sửa để quay lại danh sách.
- Tải bình luận nhóm vượt ngân sách 5 truy vấn. Đã gộp truy vấn tim thành một.

**Kiểm thử**

- Backend: `mvnw test` 1111 test, 0 lỗi, 3 bỏ qua. Có thêm `ArticleServiceImplTest` với 24 test.
- RN: tsc và lint sạch. Jest 71 suite, 338 test đều đạt.

**Đã kiểm trên emulator**

- DOCTOR:
  - Đăng bài 4 ảnh, đổi thứ tự ảnh, xem lưới 2×2 và trình xem ảnh.
  - Sửa bài, có nhãn "Đã chỉnh sửa". Gỡ ảnh còn 3.
  - Menu chỉ có Sửa và Xóa.
  - Bấm thông báo mở đúng bài. Trả lời lồng.
- USER:
  - Thẻ tác giả. Đặt khám điền sẵn, Back về bài.
  - Bình luận, tim, sửa bình luận.
  - Báo cáo bài; lần hai bị chặn.
  - Hồ sơ bác sĩ có danh sách bài.
  - Sửa và tim bình luận nhóm.
- ADMIN:
  - Báo cáo "Bài cẩm nang", gỡ nội dung.
  - Ghim bài, bài ghim lên đầu.
  - Menu không có Sửa.
- Chữ 200%: feed, thẻ tác giả, hồ sơ bác sĩ, bình luận.

**Chưa kiểm**

- Nút "Tham gia nhóm của bác sĩ": bác sĩ fixture chưa có nhóm.
- Điện thoại thật và iOS.

## Kiểm lại trên máy các mục mới qua test (09/12)

Kiểm trên emulator, dữ liệu thử dựng qua API: tài khoản `reg1209a@…` (USER) và `reg1209b@…` (hồ sơ bác sĩ chờ duyệt), một lời mời vào Gia dinh A, một yêu cầu tư vấn mới với doctor@. Mật khẩu sinh ngẫu nhiên, chỉ lưu trong scratchpad.

| Mục | Kết quả |
| --- | --- |
| E-02, E-03 hoàn tất hồ sơ | Đạt ở chữ 100% và 200%. Gợi ý ngày sinh tách khỏi ô nhập. Nhãn đọc của nút là "Tiếp tục" |
| E-04 hộp duyệt eKYC | Đạt. Bấm Back khi bàn phím mở chỉ ẩn bàn phím, chữ còn nguyên. Bấm Back lần hai thì đóng hộp |
| E-21 thông báo gia đình | Đạt. "Lời mời gia đình đã được chấp nhận" mở đúng Gia đình của tôi |
| E-19 phòng tư vấn | Đạt. Ô nhập và nút Gửi nằm trên bàn phím |
| E-24 kéo làm mới khi mất mạng | Đạt: hiện "Không thể tải danh sách tư vấn." và nút Thử lại. Phải dừng container backend mới thử được, vì app giữ kết nối keep-alive qua `adb reverse` |
| E-24 phòng trống phía bác sĩ | Đạt. Hiện "Gửi lời chào và hỏi thêm về tình trạng của người bệnh." |
| A03 đổi quyền admin | Đạt. Cấp rồi gỡ quyền cho reg1209a. Lịch sử ghi người làm, quyền trước và sau, lý do |
| A05 tạm khóa nhóm | **Lỗi, đã sửa** (xem E-31). Tạm khóa rồi mở khóa nhóm "Dinh duong tre nho 1208" đều có lý do |
| Thẻ tác giả, nhóm của bác sĩ | Đạt. Sau khi duyệt nhóm của pediatric@, thẻ tác giả hiện "Tham gia nhóm của bác sĩ" và mở nhóm chuyên khoa Nhi khoa |

Lỗi mới tìm thấy:

| Mã | Mức · nhóm | Mô tả | Trạng thái |
| --- | --- | --- | --- |
| E-31 | Trung bình · dữ liệu | Server gửi `isFrozen` và `isPrivate` dưới tên `frozen` và `private` (cách Jackson đặt tên boolean). App đọc `isFrozen` và `isPrivate` nên luôn hiểu là nhóm đang hoạt động. Hậu quả: admin tạm khóa xong, nhóm vẫn ghi "Đang hoạt động" và vẫn còn nút "Tạm khóa"; nhãn "Riêng tư" không bao giờ hiện; chat nhóm đã khóa vẫn cho gõ | Đã sửa: chuẩn hóa tên trường ở tầng API của RN, không đổi contract. Có test `communityGroupFlags`. Kiểm trên emulator: Đang khóa ↔ Mở khóa |
| E-32 | Thấp · giao diện | Nút "Đặt lịch với bác sĩ" ở Tin nhắn tư vấn bị cắt thành "Đặt lịch với bác" ở cả chữ 100% và 200%. Nguyên nhân: Android đo nhãn vừa một dòng, nhưng khi vẽ với chiến lược ngắt dòng `highQuality` lại đẩy chữ cuối sang dòng sau, và dòng đó bị khuất | Đã sửa: đặt `textBreakStrategy="simple"` cho nhãn và dùng margin thay cho `gap`. Kiểm trên emulator ở chữ 100% và 200% |
| E-33 | Thấp · giao diện | Thanh chọn Báo cáo · Hội nhóm · Cẩm nang của admin ở chữ 200%: "Cẩm nang" ngắt hai dòng, lệch hàng với hai mục kia | Đã sửa: căn giữa nhãn theo chiều dọc. Kiểm trên emulator ở chữ 100% và 200% |
| E-34 | Thấp · API | Gọi sai phương thức HTTP (ví dụ GET vào endpoint chỉ nhận POST) thì server trả 500 thay vì 405 | Đã sửa: trả 405 kèm header `Allow`. Có test |

Quét chữ 200% trên emulator. Ảnh nằm trong scratchpad, chưa chép vào `RN_RUNTIME_EVIDENCE/`.

- **USER:** Trang chủ, Sức khỏe, form Đặt khám, Tin nhắn tư vấn, phòng tư vấn, Cộng đồng (nhóm, Cẩm nang, chi tiết bài, bình luận), Tài khoản, Thông báo, Gia đình, Lịch thuốc, Tiêm chủng, Tăng trưởng, Trợ lý sức khỏe.
- **DOCTOR:** Hàng đợi, Lịch làm việc, Tư vấn, Cộng đồng, Tài khoản.
- **ADMIN:** Tổng quan, Người dùng, Duyệt hồ sơ bác sĩ, Cộng đồng.
- Màn Đăng nhập và Hoàn tất hồ sơ.

Không còn chữ bị cắt và không còn nút bị che, ngoài E-32 và E-33. Một số dòng được rút gọn bằng "…" có chủ ý: tên bác sĩ trên thẻ yêu cầu ở Trang chủ, dòng tác giả trong Cẩm nang. Nhãn "Cân nặng" và "Chiều cao" ở biểu đồ tăng trưởng, và nhãn tab "Lịch làm việc" của bác sĩ, ngắt thành nhiều dòng nhưng vẫn đọc được. Lượt hai (09/12) đã xem nốt ở 200%: Onboarding, form thêm thuốc, form thêm tiêm chủng, form thêm chỉ số tăng trưởng, màn Quyền riêng tư của AI và màn chat sau khi đồng ý. Tìm thêm và đã sửa:

| Mã | Mức · nhóm | Mô tả | Trạng thái |
| --- | --- | --- | --- |
| E-35 | Thấp · giao diện | Onboarding trang 3 ở chữ 200%: chip "Khám tại cơ sở" tràn ra ngoài thẻ minh họa | Đã sửa: cho hàng chip xuống dòng. Kiểm trên emulator ở chữ 100% và 200% |
| E-36 | Thấp · giao diện | Biểu đồ tăng trưởng ở chữ 200%: nhãn "Cân nặng" và "Chiều cao" bị ngắt từng chữ | Đã sửa: cột nhãn rộng theo cỡ chữ. Kiểm trên emulator ở chữ 200% |
| E-37 | Thấp · nội dung | Màn Quyền riêng tư của AI ghi "nội dung PROFILE". Nhãn nguồn của câu trả lời dùng hồ sơ hiện tiếng Anh (ví dụ "Saved medication schedule") kèm ngày dạng ISO | Đã sửa: viết lại câu bằng tiếng Việt; app dịch nhãn nguồn sang tiếng Việt và hiện ngày DD/MM/YYYY, không đổi nhãn backend gửi cho LLM. Câu mới đã kiểm trên emulator. Nhãn nguồn mới qua test, vì cần gửi câu hỏi thật tới OpenAI mới xem được |

Còn một chỗ: dòng "Thời hạn lưu trữ" hiện "(store=false)". Chữ này lấy từ biến `AI_CHAT_RETENTION` trong `.env.rn-local`, là cấu hình local nên chưa sửa.

## Nhắc uống thuốc trên điện thoại (13/12)

Trước đây backend chỉ tạo nhắc thuốc trong mục Thông báo của app. Khi app đóng, điện thoại không hiện gì. Nay app tự đặt báo thức Android cho các liều của 7 ngày tới và hiện thông báo hệ thống khi đến giờ. Không đổi backend.

- **Nhắc cho ai:** mặc định là hồ sơ có quyền sửa; hồ sơ "Chỉ xem" tắt sẵn. Tài khoản → Nhắc uống thuốc có công tắc chung và công tắc từng hồ sơ.
- **Đồng bộ lịch:** khi đăng nhập, khi mở lại app và sau mỗi lần thêm, sửa, xóa thuốc hoặc đánh dấu đã uống. Liều đã đánh dấu uống hoặc bỏ thì không nhắc nữa. Các thuốc cùng giờ của một người gộp vào một thông báo.
- **Đăng xuất:** xóa mọi báo thức và thông báo trên máy.
- **Màn hình khóa:** chỉ hiện "Đến giờ uống thuốc".

| Mục | Kết quả trên emulator (API 36) |
| --- | --- |
| Xin quyền thông báo lần đầu | Đạt: hộp thoại hệ thống hiện khi đã có lịch để nhắc |
| Báo thức chính xác | Mặc định Android 14+ không cho, nên báo thức có thể trễ tới 10 phút. Nút "Cho phép báo đúng giờ" mở trang hệ thống; quay lại thì app đặt lại lịch với báo thức chính xác. Đạt |
| Thông báo đến giờ | Đạt: hiện đúng 04:25:00 với "Đến giờ uống thuốc · Be Na / Siro ho (5ml)" |
| Chạm thông báo khi app chạy nền | Đạt: mở Lịch uống thuốc của Be Na trong Gia dinh A |
| Chạm thông báo khi app đã bị hệ thống tắt | Lần đầu lỗi (app chỉ mở Trang chủ). Đã sửa: `MainActivity` giữ intent mới nhất cho JS đọc khi khởi động. Kiểm lại: đạt |
| Đăng xuất | Đạt: 0 báo thức đang chờ, thông báo bị gỡ |
| Công tắc chung / từng hồ sơ | Đạt: tắt chung còn 0 báo thức, bật lại có lại 4 |
| Chữ 200% | Đạt: không cắt chữ, công tắc vẫn bấm được |
| Khởi động lại máy | Đạt: 4 báo thức được đặt lại mà không cần mở app |

Chưa kiểm: màn hình khóa có mã PIN (emulator không đặt khóa), điện thoại thật. Lưu ý: "Buộc dừng" app trong Cài đặt sẽ xóa báo thức theo cách Android vận hành; mở lại app thì lịch được đặt lại.
