# Audit MediCare RN trước buổi báo cáo · 29/11/2026

Phạm vi là bản RN và Spring Boot chạy local, dùng tài khoản và hồ sơ tổng hợp. Đối chiếu source RN, Kotlin legacy, endpoint backend và ảnh Android đã lưu. Kết quả API và kiểm tra component được ghi riêng với bước chạy giao diện.

## Đối chiếu luồng theo vai trò

| Vai trò | Đường vào trên RN và chức năng đã đối chiếu | Cần xem lại trên bản cài mới |
| --- | --- | --- |
| Khách | Splash → onboarding hoặc đăng nhập. Từ đăng nhập có đăng ký, khôi phục mật khẩu và Google. Sau đăng nhập, App kiểm tra role và trạng thái hồ sơ. | Bàn phím, lỗi mạng, Google offline, lần mở mới và phiên hết hạn. Dùng đăng nhập synthetic qua mật khẩu trong kịch bản chính. |
| PATIENT · gia đình | Home → Gia đình → chọn gia đình và người được chăm sóc. Quản lý gia đình có mời, phân quyền, mã/QR và hồ sơ phụ thuộc. Family Chat và Tủ thuốc là hai luồng riêng. | Chuyển gia đình A → B, chọn hồ sơ phụ thuộc, xem lại sau khi quay về Home. Kiểm quyền chỉ đọc, tên dài và chế độ chữ lớn. |
| PATIENT · chăm sóc | Home → lịch hôm nay/ngày mai, thuốc, lịch hẹn, tiêm chủng. Hồ sơ y tế có tab thông tin, tăng trưởng, khẩn cấp và lịch trình. RN có chỉnh lịch hẹn và ghi kết quả. | Chọn ngày/giờ bằng picker, cuộn khi mở bàn phím, đọc lại sau khi lưu, thử danh sách nhiều trang. |
| PATIENT · tư vấn | Trang cá nhân → Tư vấn bác sĩ → xem hồ sơ bác sĩ và đặt lịch. Tin nhắn hiển thị hồ sơ được chăm sóc, gia đình nếu có, trạng thái booking và phòng tư vấn. | Chờ duyệt chưa mở phòng. Sau duyệt, thử gửi/nhận và reconnect bằng hai tài khoản synthetic trên bản mới. |
| DOCTOR | Home → Hàng đợi đặt lịch, thấy tên hồ sơ được chăm sóc và gia đình theo booking, xử lý yêu cầu và vào tư vấn. Cộng đồng có form xin lập nhóm và xem yêu cầu đã gửi. | Trạng thái hàng đợi, xác nhận giờ, chat, xem kết quả yêu cầu nhóm sau khi ADMIN xử lý. |
| HOST/MODERATOR | Cộng đồng → nhóm đã quản lý → hàng bài chờ duyệt hoặc quản trị thành viên. RN có phân trang bài chờ và bình luận. | Duyệt/từ chối trên UI, xem lịch sử và kiểm tra thành viên thường không có thao tác duyệt. |
| ADMIN · công việc | Tổng quan có số liệu người dùng, bác sĩ, số hồ sơ bác sĩ, báo cáo và yêu cầu nhóm chờ. Thanh tab có Tổng quan, Người dùng, Bác sĩ, Báo cáo và Hội nhóm. | Cuộn ở 320dp và font 150%; tên dài, số lớn, trạng thái tải lỗi và nút làm mới. |
| ADMIN · hội nhóm | Hội nhóm → Chờ duyệt, Tất cả yêu cầu, Danh sách nhóm. Xem mục đích lập nhóm, duyệt/từ chối, xem lại lý do và người/thời gian xử lý. Danh sách nhóm mở thành viên, governance và khóa/mở khóa với lý do. | Nhấn từ Tổng quan và từ tab đều tới Chờ duyệt; sau thao tác, kiểm danh sách và số đếm. Lịch sử hỗ trợ xem lại quyết định đã xử lý. |
| ADMIN · bác sĩ, người dùng, báo cáo | Bác sĩ có hàng duyệt hồ sơ, phạm vi hành nghề, ngày hết hạn và thu hồi. Người dùng có tìm kiếm, đổi trạng thái/role và audit. Báo cáo có hàng chờ, đọc đầy đủ và xử lý nội dung. | Trình diễn hồ sơ tổng hợp. Kiểm date picker, nút dưới modal và logout rồi đổi role. |
| Vận hành | Tổng quan RN hiển thị 7 điểm xu hướng tài khoản lấy từ `/admin/dashboard-stats`. Hạ tầng có cấu hình Prometheus/Grafana riêng. Endpoint metrics trả 401 cho khách và chấp nhận phiên đã xác thực theo contract hiện tại. | Grafana và cảnh báo chưa được khởi chạy trong lượt demo này. Khi thuyết trình, dùng API health và trạng thái container cho phần vận hành. |

## Những chỗ đã sửa trong lượt audit

- **Hội nhóm dễ tìm và xử lý hơn.** Thêm tab riêng, mở thẳng hàng Chờ duyệt, và hiển thị số đếm trong Tổng quan. Endpoint `/admin/group-requests/v2` nhận thêm bộ lọc `status`, giữ kết quả mặc định đầy đủ khi bỏ bộ lọc. Một phản hồi đến muộn từ tab cũ không ghi đè danh sách đang xem. Chi tiết yêu cầu hiện mục đích, lý do từ chối và thông tin người/thời điểm xử lý mà backend đã trả về.
- **Đổi ngày mũi tiêm được nối lại.** Kotlin đã có thao tác và RN đã có hàm API. Bản mới mở form từ mũi đang chờ, ưu tiên native picker và cho nhập tay. Gửi đúng ID mũi, ngữ cảnh gia đình, giữ địa điểm/ghi chú, rồi thay bản ghi đang hiển thị bằng kết quả API. Script E2E cũng kiểm đúng mũi và ngày mới.
- **Khôi phục build Android sau khi chuyển checkout.** Cache autolinking chứa đường dẫn tuyệt đối sang ổ D khiến build không tìm thấy thư viện. Đổi tên đúng tệp JSON cache đã cũ để Gradle tạo lại theo checkout E. Sửa định dạng hai file AI Chat để toàn dự án qua Prettier. AI/OCR tiếp tục nằm ngoài kịch bản báo cáo.

## Kết quả kiểm tra bản hiện tại

| Cổng kiểm tra | Kết quả ngày 29/11 |
| --- | --- |
| RN source và Android | Prettier, TypeScript, ESLint, kiểm nhãn truy cập, route inventory, **219/219 test trong 51 suite**, Metro, Android lint và debug APK đều đạt. Metro có cảnh báo về import nội bộ của dependency React Native; Gradle cảnh báo API cũ. |
| Database và backend | Build từ source thành công. Cả hai database synthetic được migrate từ trống lên V46. Runtime audit ở 8080 trả `UP`; PostgreSQL và Redis healthy. |
| API E2E | **85/85 assertion** khi chạy bản script đã sửa trên database replay mới. Có sau đăng nhập, gia đình và quyền đọc, thuốc, tăng trưởng, đổi lịch tiêm, lịch hẹn, cộng đồng/kiểm duyệt, booking và quyền phòng tư vấn. |
| Hội nhóm và theo dõi ADMIN | **9/9 kiểm tra bổ sung**. DOCTOR gửi đề xuất, ADMIN thấy hàng chờ và duyệt. Yêu cầu rời hàng chờ, lịch sử có người/thời điểm duyệt, nhóm mới xuất hiện trong danh sách. Dashboard trả đủ 7 điểm xu hướng. DOCTOR bị chặn khỏi hàng chờ ADMIN. |
| Smoke phiên/role | `Test-RnLocal.ps1` và `Test-RnLocalFeatures.ps1` đạt cho USER, DOCTOR, ADMIN, gồm refresh rotation, revocation và logout qua API. |
| Giao diện bản mới | **Đang mở.** Hai AVD chưa cho chạy APK đến Home. Bằng chứng ảnh trong mục dưới là từ các lượt trước. |

Evidence local gồm `source-gate-final-20261129.log`, `api-e2e-final-20261129.json` và `migrations-replay-20261129.log` trong `RN_RUNTIME_EVIDENCE/`. Project replay và volume do lượt kiểm thử tạo đã được gỡ. Project audit ở cổng 8080 được giữ để chạy demo.

## Kịch bản báo cáo 6–7 phút

1. **45 giây · kiến trúc.** RN gọi Spring Boot. PostgreSQL lưu hồ sơ và lịch, Redis hỗ trợ phiên/lớp cache và xử lý giới hạn. Kiểm tra API health và backend/DB/Redis local trước khi mở app.
2. **2 phút · chức năng chính.** PATIENT chọn Gia đình A và một hồ sơ phụ thuộc, chỉ ra tên gia đình và người được chăm sóc trên Home, mở lịch. Minh họa đổi ngày một mũi tiêm đang chờ bằng picker và kiểm ngày vừa lưu.
3. **1 phút · DOCTOR.** Mở Hàng đợi đặt lịch, chỉ ra người được tư vấn. Có thể minh họa gửi đề xuất lập một nhóm tổng hợp để tiếp nối bước quản trị.
4. **2 phút · ADMIN.** Mở Tổng quan, chọn số yêu cầu nhóm, đọc mục đích, duyệt. Mở lại Tất cả yêu cầu xem quyết định, rồi Danh sách nhóm xem nhóm vừa tạo. Dành phần còn lại cho hàng hồ sơ bác sĩ hoặc báo cáo.
5. **45 giây · kết quả và giới hạn.** Trình bày checklist đã đạt trên API/source. Nêu các kiểm tra UI trực tiếp đã thực sự chạy trên bản demo, cùng phần AI/OCR ngoài phạm vi.

## Chuẩn bị trước khi lên trình chiếu

- Kiểm tra ba container của project `medicare-rn-audit-20261129` và `http://127.0.0.1:8080/api/v1/actuator/health`. Database audit ở V46. Sau khi Docker khởi động lại, chạy từ thư mục gốc trên máy demo.

  ```powershell
  $env:BACKEND_PORT = '127.0.0.1:8080'
  docker compose --env-file .env.rn-local -f infra/compose/docker-compose.yml -f infra/compose/docker-compose.local.yml -f infra/compose/docker-compose.rn-local.yml -f RN_RUNTIME_EVIDENCE/compose-audit-20261129.yml -p medicare-rn-audit-20261129 up -d --no-build --wait medicare-backend
  ```

- Mở Metro từ `apps/mobile-rn` bằng `npm start`. Dùng APK debug trong `apps/mobile-rn/android/app/build/outputs/apk/debug/`. Khi ADB đã vào được Android shell, dùng `adb reverse tcp:8080 tcp:8080` và `adb reverse tcp:8081 tcp:8081`. Kiểm tra lại app mở được sau khi cài.
- Dùng ba tài khoản `patient@rn-local.example.test`, `doctor@rn-local.example.test` và `admin@rn-local.example.test`. Mật khẩu synthetic lưu trong `.env.rn-local`. Đã chuẩn bị một yêu cầu có tên `Nhom Demo Do An 29-11` ở trạng thái chờ duyệt. Giữ yêu cầu này cho lúc trình bày; khi chạy thử có thể xem nhóm đã duyệt trong lịch sử. Thử logout và đổi role trước khi bắt đầu, tránh chạy liên tiếp nhiều script đăng nhập trong một phút.
- Chạy thử UI chính ở 375/411dp và font chuẩn; kiểm 320dp/150% cho form lịch và ADMIN. Quan sát tràn chữ, khung, thanh tab 5 mục, vị trí nút khi mở bàn phím và cuộn modal. Nếu chưa có lượt chạy thành công, dùng ảnh lịch sử kèm ngày chụp thay vì gọi đó là ảnh của bản hiện tại.

### Ảnh dự phòng

Các ảnh sau lấy từ những lượt kiểm tra synthetic trước đây. Chúng minh họa luồng và giao diện tại thời điểm chụp. Ảnh này không thể hiện tab Hội nhóm và form đổi lịch mới.

| Minh họa | Tệp local trong `RN_RUNTIME_EVIDENCE/` |
| --- | --- |
| Hồ sơ phụ thuộc trên Home | `parity-20261109/patient-home-dependent.png` |
| Chọn hồ sơ gia đình | `parity-20261109/patient-family-profiles.png` |
| Hàng đợi bác sĩ | `visual-audit-20261105/20261105-101121-doctor-bookings-actions-fixed.png` |
| Dashboard ADMIN | `visual-audit-20261105/20261105-102259-admin-home-links-fixed.png` |

## Phần cần kiểm tiếp

- Chưa nghiệm thu từng pixel và thao tác trên APK hiện tại. AVD Android 36 xuất hiện trong ADB nhưng shell treo. AVD 36.1 mới trên ổ D thoát với mã `0xC0000005`. Các test JS kiểm component, state, navigation và payload. API E2E kiểm hành vi trên backend.
- Ưu tiên tiếp theo là chạy trực tiếp flow Hội nhóm và Đổi lịch tiêm trên một thiết bị ổn định. Giữ các mục còn mở trong [ma trận E2E giao diện](RN_E2E_VISUAL_AUTOMATION_PLAN.md) như TalkBack, realtime reconnect, danh sách lớn, quyền chỉ đọc, offline và viewport nhỏ.
- Trong kiểm tra parity, vẫn còn khâu chỉnh ảnh đại diện. Form Profile đang gửi lại `avatarUrl` hiện có và chưa có đường chọn/tải ảnh mới. Sau các luồng demo chính, tiếp tục kiểm từng endpoint theo nhóm và phân biệt chức năng thiếu với chức năng đã có nhưng nằm sâu trong điều hướng.
