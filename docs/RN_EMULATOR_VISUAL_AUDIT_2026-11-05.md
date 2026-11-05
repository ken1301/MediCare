# MediCare RN — kiểm tra trực quan trên emulator (05/11/2026)

## Phạm vi và kết luận

Đã mở APK trên Android emulator 1080×2400 px, density 420 (~411dp), xem trực tiếp các màn PATIENT, DOCTOR và ADMIN với dữ liệu tổng hợp từ Docker local. Sau đó kiểm tra ADMIN ở 840×1867 px (~320dp), font scale 1.5. Ảnh nằm trong `RN_RUNTIME_EVIDENCE/visual-audit-20261105/` và được giữ local, không đưa dữ liệu thử nghiệm vào Git. `scripts/Capture-RnDeviceEvidence.ps1` lưu ảnh PNG cùng metadata thiết bị; không lưu logcat hay API body.

**Kết luận: đã sửa và xem lại các lỗi bố cục thấy được trong lượt này; chưa thể nghiệm thu toàn bộ ma trận E2E hình ảnh.** Docker Desktop ngừng hoạt động giữa lượt kiểm tra. WSL báo `MountDisk/HCS/E_ACCESSDENIED` khi gắn `D:\DockerData\DockerDesktopWSL\main\ext4.vhdx`; đã thử dừng Docker, `wsl --shutdown`, khởi chạy WSL thường và elevated nhưng vẫn lỗi. Không reset hoặc sửa VHDX/volume. Ảnh ADMIN ở 320dp/150% sau thời điểm này phản ánh đúng trạng thái backend offline.

## Ma trận màn đã xem trực tiếp

Ký hiệu **V**: đã xem ảnh emulator trong lượt này; **R**: đã xem lại sau sửa source; **O**: xem trạng thái offline sau khi Docker dừng. Đây là kiểm tra hình ảnh/trạng thái hiển thị, không thay thế toàn bộ E2E thao tác và xác nhận DB. Tên ảnh dưới đây có tiền tố ngày giờ trong thư mục evidence.

| Vai trò | Màn/trạng thái | Bằng chứng tiêu biểu | Kết quả |
| --- | --- | --- | --- |
| Public | Login | `095839-login-after-bundle.png` | V; chưa kiểm Google offline, bàn phím và toàn bộ validation ở lượt này |
| DOCTOR | Home | `100536-doctor-home-restored.png` | V |
| DOCTOR | Booking inbox, hàng hành động | `100610-doctor-bookings-online.png`, `101121-doctor-bookings-actions-fixed.png` | R; nút không còn phân bố lỏng lẻo; lỗi mạng không còn đi kèm empty state |
| DOCTOR | Messages và consultation | `100614-doctor-messages-online.png`, `101133-doctor-consultation.png` | V; chưa thử reconnect lúc backend rơi |
| DOCTOR | Articles, Groups | `100617-doctor-articles-online.png`, `101101-doctor-groups-no-shrink.png` | R; tiêu đề nhóm/số thành viên không còn đè khu vực chi tiết |
| DOCTOR | Group request, governance | `101223-doctor-group-request-form.png`, `101238-doctor-group-governance.png` | V; chưa kiểm mọi nhánh submit/permission |
| DOCTOR | Profile | `100624-doctor-profile-online.png`, `101304-doctor-profile-bottom.png` | V |
| PATIENT | Home, shortcuts, context | `101341-patient-home-after-login.png` | V; family và hồ sơ đang chăm sóc đọc được |
| PATIENT | Medication, Appointment, Vaccination | `101358-patient-medications.png`, `101401-patient-appointments.png`, `101404-patient-vaccination.png` | V |
| PATIENT | Vaccination form và native date picker | `101424-patient-vaccination-form.png`, `101435-patient-vaccination-datepicker.png` | V; picker mở được; chưa kiểm bàn phím ở mọi field |
| PATIENT | Family members, chat, management | `101450-patient-family-root.png`, `101507-patient-family-chat.png`, `101739-patient-family-management.png` | V |
| PATIENT | Family cabinet shortcut và tủ thuốc | `101623-patient-family-cabinet-compact.png`, `101637-patient-medicine-cabinet.png`, `101724-patient-cabinet-medicine-form.png` | R với shortcut; tủ thuốc/form V |
| PATIENT | Profile và hồ sơ y tế | `101753-patient-profile.png`, `101755-patient-medical-profile.png` | V |
| PATIENT | Tăng trưởng, khẩn cấp, timeline | `101931-patient-medical-growth-compact.png`, `101816-patient-medical-emergency.png`, `101818-patient-medical-timeline.png`, `101949-patient-growth-form.png` | R với shortcut tăng trưởng; các màn khác V |
| PATIENT | Messages, articles, groups | `102020-patient-messages.png`, `102023-patient-community-articles.png`, `102025-patient-community-groups.png` | V |
| PATIENT | Booking list/form, Notifications | `102046-patient-booking-list.png`, `102100-patient-booking-form.png`, `102132-patient-notifications-list.png` | V; `102116-patient-notifications.png` là nhãn ảnh đặt nhầm, không dùng làm bằng chứng Notifications |
| ADMIN | Landing, queue, links | `102259-admin-home-links-fixed.png` | R; mũi tên nhóm/người dùng nằm cùng hàng với nội dung |
| ADMIN | eKYC pending/approved, moderation | `102316-admin-doctor-verification.png`, `102328-admin-approved-doctors.png`, `102354-admin-moderation.png` | V; chưa kiểm duyệt bằng modal ở lượt này |
| ADMIN | Groups pending/active | `102357-admin-groups.png`, `102451-admin-active-groups-actions-fixed.png` | R; nút Thành viên/Tạm khóa không bị đẩy thành hai hàng |
| ADMIN | Users, history | `102516-admin-users.png`, `102530-admin-users-history.png`, `102601-admin-users-list-320dp.png` | V; card co giãn ở 320dp |
| ADMIN | Users 320dp, font 1.5, backend offline | `154921-admin-users-offline-retry-final-320-font150.png` | R/O; placeholder đọc đủ; một thông báo lỗi, có nút Tải lại |

## Lỗi trực quan đã sửa

1. `BookingScreen`: không hiển thị thông báo mạng cùng card “không có lịch”; hàng nút giữ hit area ≥48dp và khoảng cách gọn hơn.
2. `CommunityScreen`: ScrollView chọn nhóm giữ chiều cao theo font scale, title tối đa hai dòng; chấm dứt tình trạng nhóm chồng lên chi tiết.
3. `FamilyScreen` và `MedicalProfileScreen`: shortcut Tủ thuốc và Tăng trưởng thành card ngang gọn, cả card là vùng chạm; giảm khoảng trống so với nội dung.
4. `AdminLandingScreen` và `AdminGroupsScreen`: hàng điều hướng/hành động dài thích ứng với độ rộng, không đẩy mũi tên hoặc nút xuống hàng rời.
5. `AdminUsersScreen`: rút placeholder tìm kiếm cho 320dp/150%; khi API lỗi và danh sách rỗng, chỉ hiển thị một card lỗi có nút Tải lại.
6. `Capture-RnDeviceEvidence.ps1`: báo lỗi với ảnh 0 byte hoặc sai PNG signature, tránh lưu bằng chứng giả khi emulator khởi động lại.

## Cổng còn mở trước khi gọi là nghiệm thu E2E trực quan đầy đủ

- Khôi phục Docker/WSL và chạy lại ba vai trò với backend online sau các sửa cuối. Xác nhận AdminUsers retry từ offline sang online và trạng thái booking/network.
- Ma trận thiết bị của `RN_E2E_VISUAL_AUTOMATION_PLAN.md`: 320/350/375/411dp × font 1.0/1.5/2.0, bàn phím, TalkBack, landscape, iOS. Lượt này bao phủ chủ yếu 411dp/1.0 và riêng ADMIN 320dp/1.5.
- Chạy lại các thao tác biến đổi dữ liệu và trạng thái modal ở từng role: đăng ký/khôi phục mật khẩu, quản lý gia đình, thuốc/lịch, tư vấn realtime, duyệt eKYC, moderation, đổi quyền; đối chiếu response/DB. Các ảnh ở trên xác nhận bố cục nhìn thấy, không chứng minh toàn bộ logic E2E.
- Kiểm nội dung biên (tên/email dài, danh sách 120+, form lỗi, keyboard che CTA) và so trước/sau theo từng frame. Không suy ra “pixel perfect” từ Jest hoặc screenshot đơn lẻ.

## Kiểm tra kỹ thuật

- `npx tsc --noEmit`: pass.
- ESLint cho 7 screen thay đổi: pass.
- Prettier cho 7 screen thay đổi: pass.
- Jest: 48/48 suites, 192/192 tests pass.
- `git diff --check`: pass; chỉ có cảnh báo Git về chuyển LF/CRLF của working copy.

AI/OCR tiếp tục tắt theo phạm vi demo. Không có dữ liệu sức khỏe thật trong bộ ảnh kiểm thử này.
