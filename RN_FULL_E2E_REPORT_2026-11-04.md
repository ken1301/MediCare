# Báo cáo Full E2E MediCare RN — 2026-11-04

## Kết quả

- **API/logic:** 84/84 assertion đạt trên backend cô lập với PostgreSQL và Redis tạm; kiểm tra authentication, role isolation, dữ liệu gia đình, hồ sơ sức khỏe, lịch thuốc, tăng trưởng, vaccine, cuộc hẹn, thông báo, cộng đồng/kiểm duyệt, booking và quyền đọc phòng tư vấn.
- **UI trên Android Emulator:** đã thao tác trực tiếp bằng tài khoản synthetic thuộc PATIENT/USER, DOCTOR, ADMIN và USER có quyền host/moderator nhóm. Đăng nhập, điều hướng, tạo/duyệt booking, eKYC, kiểm duyệt báo cáo và gửi/nhận lại tin nhắn tư vấn đã kiểm tra.
- **Kết luận:** lượt E2E gốc xác nhận luồng nền tảng và ranh giới quyền API. Bốn finding UI/API được sửa trong worktree sau đó; source gate RN và test service booking đã đạt. Chưa chạy lại các thao tác UI sau đăng nhập cho bốn luồng trên emulator.

## Phạm vi và cách ly dữ liệu

- Android Emulator `emulator-5554`, MediCare RN, backend local trên cổng 8080.
- Lượt kiểm thử dùng PostgreSQL/Redis riêng, dữ liệu synthetic trên tmpfs. Không dùng tài khoản hay dữ liệu sức khỏe thật.
- Stack Docker demo gốc và volume dữ liệu của nó được giữ nguyên. Không deploy cloud, không commit/push.
- Google OAuth, AI/OCR (đang được hoãn), dark theme và production readiness không thuộc lượt kiểm thử này.

## Ma trận luồng đã kiểm tra

| Vai trò | Luồng UI/UX đã thao tác | Kết quả |
|---|---|---|
| PATIENT/USER | Đăng nhập; Home/family; hồ sơ, thuốc, danh sách cuộc tư vấn; mở phòng tư vấn và đọc tin bác sĩ gửi; điều hướng các tab đã kiểm tra | Đạt một phần; lỗi lưu thuốc UI và thiếu ngữ cảnh người được chăm sóc |
| DOCTOR | Đăng nhập; mở hàng đợi booking; xem yêu cầu, chấp nhận; mở phòng tư vấn, gửi tin | Đạt; tin nhắn được PATIENT đọc lại qua UI |
| ADMIN | Đăng nhập; vào khu vực quản trị; xem hồ sơ chờ; điền phạm vi/ghi chú; chọn ngày hết hạn bằng date picker; duyệt; xử lý báo cáo nội dung | Đạt; các trường cuối dialog cần cuộn để tới nút xác nhận |
| USER host/moderator | Đăng nhập; hoàn tất hồ sơ synthetic; mở danh sách nhóm và nhóm được quản lý | API quyền xem/duyệt đạt; RN chưa có UI hàng chờ/thao tác duyệt bài |

API test kiểm tra cả các trường hợp bị từ chối: anonymous, PATIENT gọi doctor inbox/duyệt booking, ADMIN gọi doctor inbox, thành viên thường truy cập moderation queue, người ngoài đọc phòng tư vấn, và nhóm đang đóng chặn đăng bài. Các endpoint được thử nghiệm đều trả đúng kết quả dự kiến trong script.

## Findings và trạng thái sửa

### P1 — Form thuốc không gửi được đơn vị liều — ĐÃ SỬA

Màn Medication cho nhập `Số lượng`, nhưng không có trường chọn `doseUnit`. Khi nhập số lượng, UI gửi `doseQuantity` mà thiếu `doseUnit`; backend từ chối với lỗi `doseQuantity và doseUnit phải cùng được cung cấp hoặc cùng để trống`. Vì vậy người dùng không thể lưu thuốc với số lượng/liều cụ thể từ UI. API tạo thuốc và ghi nhận uống đã đạt khi gửi đủ cặp dữ liệu.

**Đã sửa:** thêm bộ chọn `doseUnit` theo các đơn vị backend hỗ trợ, hiển thị quantity cùng đơn vị, chỉ gửi cặp quantity/unit khi quantity hợp lệ và chặn quantity không dương. Có regression test cho trường hợp đủ cặp và để trống cả cặp.

Evidence: `RN_RUNTIME_EVIDENCE/20261104-full-e2e-medication-created-ui.png`, `RN_RUNTIME_EVIDENCE/20261104-full-e2e-medication-form-bottom.png`. Mã liên quan: `apps/mobile-rn/src/screens/MedicationScreen.tsx`.

### P1 — Phòng tư vấn không nêu người đang được chăm sóc — ĐÃ SỬA

PATIENT có thể mở cuộc tư vấn với bác sĩ và gửi/nhận tin thành công, nhưng thẻ trong Messages chỉ nhận diện bác sĩ; header phòng chỉ ghi “Phòng tư vấn / Đã kết nối”. Không hiện tên người được tư vấn hoặc gia đình nào đang chọn. Đây là thiếu ngữ cảnh quan trọng khi một tài khoản quản lý nhiều hồ sơ gia đình.

**Đã sửa:** booking response có thêm `familyName`; danh sách và phòng tư vấn nhận context booking, hiển thị hồ sơ được tư vấn, gia đình và bác sĩ. Khi mở bằng route chỉ có ID, màn tư vấn tự tải booking để dựng context. Có test RN và service test cho tên hồ sơ/gia đình.

Evidence: `RN_RUNTIME_EVIDENCE/20261104-full-e2e-patient-messages-after-chat.png`, `RN_RUNTIME_EVIDENCE/20261104-full-e2e-patient-consultation-readback.png`, `RN_RUNTIME_EVIDENCE/20261104-full-e2e-consultation-message-sent.png`. Mã liên quan: `apps/mobile-rn/src/screens/MessagesScreen.tsx`, `apps/mobile-rn/src/screens/ConsultationScreen.tsx`.

### P1 — Moderator nhóm không có giao diện duyệt bài trong RN — ĐÃ SỬA

API cho phép host đọc hàng chờ và duyệt bài; API kiểm thử đã xác nhận. Trong RN, host chỉ thấy danh sách nhóm/nội dung thường, không có hàng chờ hay nút duyệt/từ chối. Việc kiểm duyệt bài đang chờ vì thế không hoàn tất được từ app.

**Đã sửa:** thêm hàng chờ bài chờ duyệt cho ADMIN và host/moderator theo vai trò nhóm; thao tác duyệt/từ chối gọi API hiện có, yêu cầu lý do khi từ chối và cập nhật trạng thái/lỗi/tải lại. Có regression test cho host duyệt và từ chối.

Evidence: `RN_RUNTIME_EVIDENCE/20261104-full-e2e-moderator-group-list.png`; rà soát `apps/mobile-rn/src` không tìm thấy UI/action duyệt post cộng đồng.

### P2 — Màn Home của DOCTOR vẫn theo ngữ cảnh bệnh nhân/gia đình — ĐÃ SỬA

Tài khoản bác sĩ không có gia đình vẫn thấy “Gia đình đang xem / Chưa có gia đình” và các lối tắt chăm sóc gia đình. Hàng đợi booking chỉ mở được qua Tôi → Tư vấn bác sĩ, làm thao tác chính của DOCTOR khó tìm.

**Đã sửa:** Home phân nhánh theo role; DOCTOR thấy số booking chờ/đang hoạt động và CTA trực tiếp tới hàng đợi, không thấy dashboard gia đình của PATIENT. Có regression test cho Home DOCTOR.

Evidence: `RN_RUNTIME_EVIDENCE/20261104-full-e2e-doctor-home.png`, `RN_RUNTIME_EVIDENCE/20261104-full-e2e-doctor-booking-screen.png`.

## Kiểm tra UX bổ sung

- Date picker trên Android hoạt động trong luồng ngày hết hạn eKYC; picker nằm trong dialog admin và các nút cuối dialog cần cuộn tới.
- Empty state của danh sách tư vấn và nhóm hiển thị; composer chat gửi thành công và nội dung được tải lại ở tài khoản còn lại.
- Một số ảnh giấy tờ synthetic không tải trong emulator do fixture trỏ `localhost` của máy host; đây là giới hạn dựng fixture, không tính là lỗi tải ảnh của môi trường thật.
- Các capture của lượt này nằm trong thư mục ignored `RN_RUNTIME_EVIDENCE/`; danh sách ảnh nêu tại từng finding.

## Tệp tái chạy và giới hạn

- Script API: [scripts/Invoke-RnFullE2E.ps1](scripts/Invoke-RnFullE2E.ps1). Script cần mật khẩu synthetic truyền vào lúc chạy; không ghi mật khẩu vào báo cáo hoặc source.
- API đạt 84/84 assertion trong lượt E2E gốc. UI đã được thao tác thật trên emulator cho bốn nhóm vai trò trước khi sửa findings; đây không phải exhaustive visual review mọi màn hình/viewport và không thay cho đánh giá trên thiết bị vật lý.
- Source follow-up và giới hạn xác minh sau sửa được ghi ở mục cuối báo cáo.
- Đây là local demo với dữ liệu tổng hợp, không phải nghiệm thu production hay xác nhận tuân thủ khi dùng dữ liệu sức khỏe thật.

## Khôi phục môi trường và phần dọn dẹp còn lại

- Các container/network thuộc project `medicare-rn-e2e-20261104025139` đã được tháo **không dùng `-v`**. `medicare-backend`, `medicare-db`, `medicare-redis` gốc đều đang chạy; Docker báo backend, DB và Redis `healthy`. App RN trên emulator đã được force-stop để không giữ phiên của DB tạm.
- `git diff --check` đạt. Không commit hoặc push.
- Công cụ tự động từ chối thao tác xóa file cục bộ với thông báo `blocked by policy`. Vì vậy các artifact sau vẫn còn trên máy: `$env:TEMP/medicare-rn-e2e-20261104025139.yml`, `$env:TEMP/medicare-rn-e2e-20261104025139-metrics`, image tag `medicare-rn-e2e-backend:20261104`, và ba ảnh màn hình đăng nhập synthetic trong `RN_RUNTIME_EVIDENCE/`: `20261104-full-e2e-password-debug.png`, `20261104-full-e2e-login-ready.png`, `20261104-full-e2e-doctor-login-result-3.png`. Các ảnh này không được đưa vào báo cáo hay commit; cần xóa thủ công sau lượt này vì công cụ đã chặn thao tác xóa.

## Fix follow-up — 2026-11-04

- Bốn finding phía trên đã được sửa trong source và có regression coverage tương ứng.
- `scripts/Test-RnSource.ps1` đạt: Prettier, TypeScript, ESLint, static accessibility audit (145 Pressable, 29 TextInput), route inventory (23 screen modules), Metro bundle, **37 Jest suites / 152 tests**, Android lint và `assembleDebug`.
- Backend `BookingServiceImplTest` đạt **41/41** trên JDK 17 trong container Maven; host JDK 25 không tương thích với compiler Lombok hiện tại nên test backend được chạy bằng JDK dự án.
- APK debug mới đã cài và khởi chạy trên `emulator-5554`. Capture `RN_RUNTIME_EVIDENCE/20261104-postfix-emulator.png` cho thấy màn Login hoạt động; token synthetic cũ đã hết hạn và app đưa về Login như thiết kế.
- Giới hạn: 84 API assertions là kết quả của lượt trước khi sửa, chưa chạy lại full API script sau follow-up. Cũng chưa phát lại sau đăng nhập các thao tác tạo thuốc, mở phòng tư vấn, duyệt bài bằng host và Home DOCTOR trên emulator. Vì vậy bốn lỗi đã được sửa và có test tự động, nhưng cần một lượt UI regression sau đăng nhập để xác nhận trực tiếp trước khi đóng UAT.

## Final regression sau sửa — 2026-11-04

- [x] Áp dụng migration V45 trên đúng PostgreSQL synthetic của RN-local bằng
  migration-only runner. Runner tạo backup trước khi chạy, dùng role migration
  tạm tách biệt với API runtime, xác thực schema ở V45, gỡ role/credential tạm,
  rồi xác nhận backend khỏe lại. `Run-RnLocalMigrations.ps1` được cập nhật để
  so sánh với version migration mới nhất trong source thay vì cố định V44.
- [x] Kiểm tra family snapshot qua API và emulator. Hai booking cũ của
  `family@rn-local.example.test` được migration điền `Gia dinh B`; Messages và
  phòng tư vấn đã lưu trữ hiển thị `RN Demo Family` + `Gia dinh B` + đúng bác
  sĩ. Ảnh: `20261104-post-v45-family-messages-fixed.png` và
  `20261104-post-v45-family-consultation-final.png`.
- Booking cũ của PATIENT thuộc hai gia đình vẫn để `familyName` rỗng vì không
  có dữ liệu cho biết family nào được chọn khi tạo. Đây là kết quả có chủ đích;
  API từ chối booking khi family không thuộc thành viên hoặc không khớp hồ sơ
  phụ thuộc. Booking mới gửi family đang chọn và backend lưu snapshot đó.
- [x] Kiểm tra Home DOCTOR trên emulator: có hàng chờ tư vấn và CTA mở lịch,
  không hiện thẻ/chỉ số gia đình. Ảnh:
  `20261104-post-v45-doctor-home.png`.
- [x] Kiểm tra host moderation trên emulator. Host mở hàng chờ, duyệt đúng một
  bài synthetic; hàng chờ sau đó báo không còn bài chờ duyệt. Ảnh:
  `20261104-post-v45-moderator-pending-queue.png` và
  `20261104-post-v45-moderator-approved.png`.
- Tài khoản moderator synthetic ban đầu chưa hoàn tất hồ sơ; để vào được nhóm,
  hồ sơ test được hoàn tất bằng ngày sinh giả lập 01/01/1995 và giới tính
  “Khác”. Không dùng dữ liệu cá nhân thật.
- [x] Sửa phân loại PENDING trong Messages: hàng chờ có mục “Chờ xác nhận”,
  bệnh nhân thấy “Đang chờ bác sĩ xác nhận yêu cầu”, bác sĩ thấy “Đang chờ bạn
  xác nhận yêu cầu”; thẻ không mở phòng chat trước khi bác sĩ duyệt. Kiểm tra
  trên emulator và regression test cho cả USER lẫn DOCTOR.
- [x] RN source gate cuối: Prettier, TypeScript, ESLint, accessibility audit
  (145 Pressable, 29 TextInput), 23 screen routes, Metro bundle, **37 Jest
  suites / 153 tests**, Android lint và debug APK build đều đạt. Backend
  `BookingServiceImplTest` trước đó đạt 41/41; sau khi áp dụng V45,
  `Test-RnLocal.ps1` và `Test-RnLocalFeatures.ps1` đều đạt cho USER, DOCTOR,
  ADMIN.
- APK cuối đã cài lên `emulator-5554`. Metro của checkout D đang chạy ở host
  port 8082; debug server của emulator dùng `127.0.0.1:8081` và ADB reverse
  chuyển 8081 tới 8082 để tránh đụng tiến trình Metro của checkout E.
- Dữ liệu synthetic tạo cho kiểm tra liều thuốc không còn trong RN-local DB;
  truy vấn exact-name xác nhận không có `RNE2E Dose Test`. Không có booking mới
  được tạo trong lượt cuối vì API phát hiện yêu cầu trùng với booking PENDING
  có sẵn. Bài host vừa duyệt là post synthetic đã có sẵn trong fixture.
- Backend, PostgreSQL và Redis đều khỏe; các volume demo cũ được giữ nguyên.
  Không deploy cloud, không commit/push. 84 API assertions ở phần đầu vẫn là
  baseline trước sửa, không được tính là lần chạy lại sau sửa.
