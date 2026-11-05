# Kế hoạch E2E thao tác và kiểm tra giao diện MediCare RN

Ngày lập: 2026-11-05. Phạm vi: **demo Android RN local**, dữ liệu tổng hợp; AI/OCR tắt. Kế hoạch này là công việc tiếp theo sau commit parity `e7d8c551`, chưa phải báo cáo kết quả E2E. `scripts/Invoke-RnFullE2E.ps1` hiện kiểm tra API; nó **không** thay thế kiểm tra thao tác và ảnh trên app.

## 1. Điều kiện bắt đầu và kết quả phải lưu

- [ ] Docker local chạy, backend `/api/v1` khỏe; seed lại dữ liệu tổng hợp theo ID test run. Không dùng tài khoản hoặc hồ sơ sức khỏe thật.
- [ ] Emulator Android được ADB nhận; xác nhận `wm size`, `wm density`, API level, locale `vi-VN`, timezone `Asia/Ho_Chi_Minh`, chế độ sáng/tối, font scale, navigation mode và animation scale. Dùng cùng APK/commit cho toàn bộ baseline.
- [ ] Đăng nhập riêng các actor `USER`, `DOCTOR`, `ADMIN`, HOST/MODERATOR và thành viên gia đình có/không có quyền sửa. Test tạo dữ liệu qua seed/API, không hardcode mật khẩu trong repo hoặc ảnh.
- [ ] Mỗi run ghi `run-id`, commit, APK hash, Android/API, device dimensions/density, seed ID, BE version, kết quả từng bước và thời gian. Khi fail lưu screenshot PNG, UI hierarchy XML, logcat đoạn liên quan, API response đã che token/PII, diff PNG và video ngắn nếu có.
- [ ] Test không tự chấp nhận baseline mới. Người review duyệt ảnh chuẩn sau khi kiểm tra thủ công; baseline tách theo viewport/font/theme/locale. Baseline của trạng thái tải/error phải dùng network fixture ổn định.

## 2. Công cụ và thứ tự triển khai

1. Giữ `Invoke-RnFullE2E.ps1` làm lớp xác nhận BE/role/seed trước và sau UI run. Không chạy API mutation song song với luồng UI trên cùng seed.
2. Viết runner Android local cho thao tác theo **accessibility label** và text ổn định (ưu tiên Maestro hoặc UIAutomator; đánh giá khả năng nhận RN TextInput, picker và modal trên emulator trước khi chốt). Tránh tọa độ tuyệt đối cho thao tác thông thường. Dùng ADB chỉ cho cấu hình emulator, screenshot, hierarchy, keyboard/back và mô phỏng offline.
3. Mỗi step `wait until visible` với timeout cụ thể; thất bại thì chụp trước khi retry. Mỗi tác vụ ghi `before`, `action`, `after`, API/data assertion và ảnh `after`. Không dùng sleep cố định làm đồng bộ chính.
4. Tạo script so ảnh theo vùng cố định. Mask đồng hồ, pin, con trỏ, timestamp, avatar sinh ngẫu nhiên và animation. Kiểm tra thứ tự bằng vùng chữ/nhãn; pixel diff chỉ áp dụng cùng cấu hình và cùng fixture. Lưu cả ảnh gốc, ảnh chuẩn và heatmap diff.
5. Tạo báo cáo Markdown + JSON: pass/fail/skip, link artifact, màn/role/state, bounding box lỗi và ghi chú review. Dừng release demo khi còn P0; không tự đánh dấu pass nếu test bị skip.

## 3. Ma trận cấu hình

| Cấu hình | Mục đích | Phạm vi chạy |
| --- | --- | --- |
| 320×568 dp, font 1.0 | Máy hẹp, dễ tràn nút/chip/tab | Tất cả màn chính và form; ảnh mỗi trạng thái. |
| 360×800 dp, font 1.0 | Baseline Android nhỏ | Toàn bộ flow E2E mọi role. |
| 393×852 dp, font 1.0 | Baseline chính | Toàn bộ flow + ảnh chuẩn từng frame. |
| 412×915 dp, font 1.0 | Máy rộng | Màn chính, sheet, form, danh sách dài. |
| 600×960 dp, font 1.0 | Tablet nhỏ | Màn chính, navigation, modal và bảng ADMIN. |
| 360/393 dp, font 1.3/1.5/2.0 | Trợ năng chữ lớn | Header, tab, card, form, dialog, danh sách mọi role. |
| 393 dp, dark mode; bàn phím mở; gesture/3-button nav | Inset, tương phản và che form | Một lượt các screen đại diện + mọi form cần nhập. |

Kích thước là **dp mục tiêu**; lưu pixel thực và density trong artifact. Khi emulator không hỗ trợ đúng size, dùng cấu hình gần nhất và ghi rõ sai lệch, không gộp baseline.

## 4. Quy tắc pass giao diện cho từng frame

- **P0 tràn/cắt:** không có Text hoặc control quan trọng nằm ngoài vùng nội dung nhìn thấy; không đè status/navigation bar, FAB, bottom tab hoặc bàn phím. Đo `bounds` từ hierarchy, xác nhận bằng screenshot khi RN không xuất đầy đủ node. Nội dung dài được wrap hoặc có đường mở đủ chữ; chip ngắn giữ nguyên một dòng khi đủ chỗ. Khoảng đệm an toàn tối thiểu 8dp giữa chữ/control và mép vùng chứa, trừ thành phần thiết kế tràn có chủ đích đã ghi baseline.
- **P0 thao tác:** nút chính/chọn ngày/giờ/back/tab có vùng chạm tối thiểu 48×48dp theo thiết kế RN; không có vùng chạm bị node khác che. Khi font 2.0, vẫn có đường cuộn tới mọi field và CTA. Picker ngày/giờ mở được; nhập tay được nếu form cung cấp và hiển thị lỗi gần field khi sai.
- **P0 nội dung:** tên gia đình và người được chăm sóc đúng context; không lộ dữ liệu role/hồ sơ khác sau chuyển context/logout. Loading → empty/data/error phân biệt; retry phục hồi. Dialog xóa/hủy nêu đối tượng và cần xác nhận.
- **P1 bố cục:** không có card cao bất thường so với nội dung. Tự động *gắn cờ review* khi phần trống dưới dòng nội dung cuối > 40dp hoặc card cao hơn gấp đôi chiều cao nội dung + padding, loại trừ hero/empty/chart/chat và card có minh họa; reviewer quyết định lỗi vì không có tỷ lệ cứng đúng mọi layout. Cùng loại card dùng padding/nhịp dọc thống nhất, không để dòng một chữ lẻ hoặc dấu phân cách thành hàng riêng không cần thiết.
- **P1 thẩm mỹ:** giữ màu xanh MediCare, semantic color theo nghiệp vụ, typography hierarchy, độ tương phản chữ thường mục tiêu ≥4.5:1 và chữ lớn ≥3:1; icon chỉ trang trí không tạo nút vô nhãn. Ảnh diff không thay đánh giá bố cục: reviewer xem cặp ảnh trước/sau theo từng frame.
- **Pixel diff:** trên baseline cố định, đánh dấu vùng thay đổi ngoài mask nếu >1% diện tích frame hoặc có cụm liên tục >12×12px. Đây là **ngưỡng phát hiện để review**, không phải auto-fail khi nội dung hợp lệ thay đổi. Lỗi tràn/che/khuất là fail dù tỷ lệ pixel khác biệt thấp.

## 5. Checklist luồng theo màn, vai trò và frame

Mỗi dòng phải lưu ảnh tại frame **mặc định / sau hành động / error hoặc empty / chữ dài / font lớn** khi phù hợp. Chạy tap rồi assert màn kế và dữ liệu BE, bấm Back để xác nhận đường quay lại.

### Public và xác thực

| ID | Màn/flow | Các bước và assertion chính |
| --- | --- | --- |
| AUTH-01 | Splash → Onboarding → Login | Mở app sạch; logo MediCare, CTA, pagination, back; screenshot từng frame. |
| AUTH-02 | Login | Sai định dạng email, sai mật khẩu, lỗi mạng, retry, loading/disable; không hiển thị mật khẩu hoặc token trong ảnh/log. |
| AUTH-03 | Register → Policy | Nhập đủ/thiếu field, chọn ngày sinh bằng picker, đọc thông tin dữ liệu demo, consent, tạo synthetic account; kiểm tra bàn phím và cuộn. |
| AUTH-04 | Forgot password | Submit email test, trạng thái thành công/lỗi, quay về Login; không leak tài khoản qua thông báo. |
| AUTH-05 | Google login offline | Mô phỏng offline trước khi mở Google, thông báo lỗi và đường retry; không mắc loading vô hạn. Không dùng account thật trong automation. |
| AUTH-06 | Session | Foreground/background, token hết hạn, logout; cache context và route riêng được dọn; role khác không thấy dữ liệu cũ. |

### USER / gia đình và chăm sóc

| ID | Màn/flow | Các bước và assertion chính |
| --- | --- | --- |
| U-01 | Home | Chụp header, context gia đình/người chăm sóc, quick actions, empty/full, danh sách dài 120 item; đổi context và kiểm dữ liệu/API. |
| U-02 | Family | Tab gia đình, chuyển gia đình, tạo/vào mã, lời mời nhận, rời; kiểm context ngay sau refresh. |
| U-03 | Family management | Mời, lời mời đã gửi/thu hồi, đổi vai trò, chuyển chủ, xóa thành viên, mã tham gia/QR; ảnh dialog và phân trang. USER không đủ quyền không có CTA hoặc nhận 403 an toàn. |
| U-04 | Dependent/profile | Tạo phụ thuộc, chọn hồ sơ, xem/sửa thông tin y tế, ngày sinh picker + nhập; đổi hồ sơ khi form đang mở, không ghi nhầm context. |
| U-05 | Growth/Vaccination | Tạo/sửa/xem biểu đồ/timeline, picker ngày, empty/data/error, mốc dài; đối chiếu BE và vị trí nhãn biểu đồ. |
| U-06 | Medicine cabinet | Tạo tủ, thêm/sửa/xóa thuốc, số lượng/hạn dùng, xác nhận xóa; từ tủ sang lịch uống đúng hồ sơ. |
| U-07 | Medication | Tạo/sửa lịch, chọn ngày/giờ, điểm danh, hoàn tất, xóa xác nhận, tải thêm; check lại sau restart. Ở font 2.0 mọi nút Sửa/Hoàn tất/Xóa vẫn chạm được. |
| U-08 | Appointment | Tạo/sửa/hủy/gán hồ sơ, lưu kết quả (cảnh báo tự hoàn tất), phân trang; validate ngày quá khứ/timezone và quyền profile. |
| U-09 | Doctor profile → booking | Lọc/chọn bác sĩ đã duyệt, xem chuyên khoa, đặt lịch, hủy có lý do, lịch sử; bệnh nhân không thấy nút duyệt lịch. |
| U-10 | Consultation/messages | Inbox trang 1/2, vào chat, gửi/nhận, offline/reconnect, rời phòng rồi vào lại; không trùng tin hoặc subscription. Kiểm tra thiếu context card ở inbox trang sau như gap audit. |
| U-11 | Community articles/groups | Feed, chi tiết, like, comment, report, xin tham gia nhóm, bài của tôi chờ duyệt/bị từ chối, sửa/xóa, tải thêm nhóm/bài; tag dài không vỡ chip. |
| U-12 | Family/group chat | Danh sách, gửi, reconnect, cleanup khi đổi gia đình/logout; tiêu đề và người nhận đúng context. |
| U-13 | Notifications | Danh sách 120+, tải thêm, mark read, điều hướng từ loại notification tới đúng đối tượng; quay lại giữ vị trí cuộn. |
| U-14 | Profile/Policy | Sửa tên/điện thoại/ngày sinh; đọc policy demo; logout; xóa tài khoản synthetic có xác nhận, trạng thái sau xóa. Không test xóa trên actor dùng chung của các case khác. |

### DOCTOR và quyền nhóm

| ID | Màn/flow | Các bước và assertion chính |
| --- | --- | --- |
| D-01 | Hồ sơ bác sĩ | Nộp giấy tờ synthetic bằng picker/upload, trạng thái pending/approved/revoked/expired; UI không khẳng định xác minh độc lập. |
| D-02 | Booking inbox | Chấp nhận/xác nhận giờ bằng picker, từ chối có lý do, hoàn tất, restrict/unrestrict; cập nhật hiện diện ở PATIENT. |
| D-03 | Chat tư vấn | Vào booking hợp lệ, trao đổi synthetic, offline/reconnect, dọn subscription; booking hết hạn/revoked không còn mở tư vấn. |
| D-04 | Xin tạo nhóm | Tạo yêu cầu, xem trạng thái phân trang, lỗi trùng/validation; không thấy bảng ADMIN. |
| D-05 | HOST/MODERATOR | Duyệt/từ chối bài, thành viên/role/remove/leave và audit theo quyền; lý do bắt buộc, bảo vệ HOST cuối. |
| D-06 | Isolation/logout | DOCTOR không vào route ADMIN và dữ liệu USER gia đình không được cấp; logout xóa chat/context. |

### ADMIN

| ID | Màn/flow | Các bước và assertion chính |
| --- | --- | --- |
| A-01 | Dashboard | Số liệu theo seed, hàng chờ và trạng thái empty/long count; card không phình to chỉ chứa một số. |
| A-02 | Users/audit | Tìm kiếm, phân trang, đổi trạng thái/role với lý do, xem audit, sau back vẫn đúng filter. |
| A-03 | eKYC | Xem hồ sơ/ảnh, duyệt/từ chối/thu hồi synthetic; thiếu hạn giấy tờ bị chặn theo policy, hết hạn tự khóa; không có tài liệu thật. |
| A-04 | Moderation | Báo cáo bài/comment, quyết định có lý do, trạng thái sau refresh; quyền dữ liệu nhóm riêng. |
| A-05 | Groups | Duyệt/từ chối yêu cầu tạo nhóm, khóa/mở, governance/audit; danh sách ADMIN thấy đúng nhóm được backend trả về. |
| A-06 | Isolation/logout | ADMIN không vào inbox DOCTOR qua UI/API; logout rồi login USER không còn dashboard/admin cache. |

## 6. Kiểm tra từng frame và dữ liệu biên

- [ ] Với **mỗi màn có form**: chụp trước nhập, focus từng field, bàn phím phủ, picker mở, lỗi validation, đang lưu, thành công, API 400/403/500/offline. Đo vị trí field và CTA trước/sau keyboard; không để focus nằm ngoài vùng cuộn.
- [ ] Với **mỗi danh sách**: 0/1/30/31/120 item, label 1/80/200 ký tự, tên tiếng Việt có dấu và từ dài không ngắt; chụp đầu/giữa/cuối, tải thêm, refresh, error trang sau, giữ scroll khi back.
- [ ] Với **mỗi card**: kiểm vùng tiêu đề, metadata, trạng thái, nội dung, CTA; đo chiều cao/rộng, khoảng trống cuối, text bbox và vùng chạm; chụp ở 320dp + font 2.0 và báo card rỗng bất thường.
- [ ] Với **mỗi modal/dialog**: kiểm nút hủy/xác nhận, text dài, system Back, keyboard, safe area; tác vụ phá hủy không chạy khi bấm Hủy.
- [ ] Với **mỗi điều hướng**: tab → detail → back, notification deep link, đổi role/context khi màn con mở, process restart; xác nhận header/tab active và dữ liệu nguồn.
- [ ] Với **mỗi màu/theme**: link, nút, error, chip, disabled và status phải nhận ra được bằng chữ/icon bên cạnh màu; chụp light/dark đại diện.

## 7. Thứ tự thực thi và cổng chốt

1. Chốt runner và seed/reset idempotent; chạy AUTH/U-01/U-02/A-01 để chứng minh screenshot + hierarchy + API assertion cùng một run ID.
2. Chạy toàn bộ USER rồi DOCTOR/HOST/MODERATOR rồi ADMIN ở baseline 393dp; sửa P0 ngay, cập nhật ảnh chuẩn có review.
3. Chạy matrix kích thước/font và các trạng thái biên; kiểm tra clipping và card density theo quy tắc mục 4. Triaging theo `screen/role/state/device/font`, ghi file/line và ảnh before/after.
4. Chạy lại regression API `Invoke-RnFullE2E.ps1`, Jest, typecheck, lint; giữ CI GitHub tắt theo quyết định hiện tại, chạy local trước demo.
5. Chốt khi **0 P0**, P1 có quyết định rõ và ảnh chấp thuận; mỗi dòng U/D/A có pass hoặc skip có lý do, không còn test chưa chạy bị ghi là pass. Sau khi Docker/ADB hoạt động mới được điền kết quả thực nghiệm.

**Trạng thái lúc lập kế hoạch:** 48 Jest suite / 192 test pass; TypeScript và ESLint pass. ADB không liệt kê thiết bị, Docker daemon không chạy, vì vậy chưa có ảnh E2E mới và chưa có baseline được duyệt trong lượt này.
