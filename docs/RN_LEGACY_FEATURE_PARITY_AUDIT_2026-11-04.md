# Đối chiếu chức năng Android Kotlin → React Native

## Cập nhật 2026-11-09 — kiểm tra parity và ổn định

**Mục tiêu hiện hành:** client RN phục vụ demo local với dữ liệu tổng hợp; Kotlin legacy là nguồn tham chiếu chức năng, không phải client phát hành. Các snapshot ngày 04–05/11 bên dưới giữ làm lịch sử; nhận định “comment và hàng chờ chỉ có trang đầu” đã được xử lý trong source.

| Luồng | Kết quả source hiện tại | Kiểm chứng |
| --- | --- | --- |
| DOCTOR Home | Đếm booking từ toàn bộ các trang `/doctor/bookings`, thay vì chỉ 30 booking đầu. | Jest có booking chờ ở trang 2. |
| Cộng đồng HOST/MODERATOR | Hàng chờ duyệt và bình luận có nút tải trang sau, giữ mục cũ, tránh trùng ID và cho thử lại nếu trang sau lỗi. | Jest cho bài/bình luận trang 2. |
| Chat gia đình | REST lịch sử theo đúng Spring `Page`, tải tin cũ, giữ room theo family, khử trùng lặp. Chuẩn hóa `_id` của backend thành `id` ở cả REST và WebSocket. | Đối chiếu `ChatController`/`ChatMessageResponse`; Jest cho REST và WebSocket. |
| DOCTOR Profile | Nhãn dịch vụ “Phòng khám của tôi” khớp nghiệp vụ Kotlin. | Kiểm tra source và Jest. |
| Hộp thư tư vấn | Khi mở cuộc tư vấn từ inbox, RN tìm booking liên quan qua các trang đến khi gặp ID hoặc hết danh sách; context hồ sơ được chăm sóc/gia đình không còn phụ thuộc trang đầu. | Jest có booking ở trang 2. |

**Gate kỹ thuật:** `Test-RnSource.ps1` pass đầy đủ: Prettier, TypeScript, ESLint, accessibility audit 221 nút/46 ô nhập, Metro bundle, Android `lintDebug` và `assembleDebug` trước lượt runtime này. Sau sửa Tủ thuốc/Tin nhắn, TypeScript/ESLint/Prettier pass; Jest 49 suites/200 tests pass. APK đã cài và mở trên `emulator-5554`; không có crash liên quan RN trong logcat sau thao tác PATIENT.

**Sửa build:** theme `windowLightNavigationBar` được chuyển sang resource API 27; SDK/NDK trong source gate dùng `D:\Android\Sdk`. File `android/local.properties` trên máy demo (ignored) được escape dấu `:` của Windows để lint đọc đúng, không chứa secret.

**Gate runtime cập nhật 2026-11-09:** Docker đã hoạt động lại; `medicare-backend`, `medicare-db`, `medicare-redis` đều healthy. `emulator-5554` đã kết nối BE qua ADB reverse. `Test-RnLocal.ps1` pass auth USER/DOCTOR/ADMIN, token rotation/logout và chặn sai role; `Test-RnLocalFeatures.ps1` pass USER read-only, DOCTOR booking, ADMIN moderation. Lượt `Invoke-RnFullE2E.ps1` đầu đạt 83/84 check nhưng không lưu tên check lỗi; lượt chạy lặp trên cùng DB synthetic gây 429 do rate limit và trùng fixture, không dùng lượt đó làm kết luận lỗi sản phẩm. Script đã đổi giờ uống 08:00 cố định sang giờ tương lai trong ngày theo múi giờ Việt Nam. Kiểm tra API riêng đã xác nhận log được tạo, check-in `TAKEN`, đọc lại và xóa thuốc synthetic. Cần chạy lại full suite một lượt trên DB synthetic mới để chốt gate API đầy đủ.

**Emulator PATIENT đã kiểm chứng trực quan:** Home hiển thị đúng gia đình/hồ sơ đang chăm sóc; chuyển gia đình A → B và chọn hồ sơ phụ thuộc cập nhật context; Gia đình tải hai gia đình và danh sách thành viên; Tủ thuốc mở form, native date picker và lưu thuốc synthetic; lịch thuốc của hồ sơ phụ thuộc tải đơn đã seed; Lịch hẹn tải lịch sử và form ngày/giờ; Cộng đồng tải Cẩm nang/Hội nhóm; chat gia đình gửi/đọc lại tin; Tin nhắn mở đúng phòng tư vấn, gửi/đọc lại tin khi rời phòng và vào lại; Profile tải dữ liệu tài khoản. Tin nhắn đã bỏ card inbox trùng booking và loại lịch khám trực tiếp khỏi danh sách tư vấn. Tủ thuốc đã có trạng thái trống và CTA rõ hơn. Ảnh kiểm chứng ở `RN_RUNTIME_EVIDENCE/parity-20261109/` (ignored, local). Chưa kiểm chứng trực quan DOCTOR/ADMIN trên emulator trong lượt này; chưa nghiệm thu toàn bộ parity runtime.

**Khoảng trống đã biết:** upload avatar chưa có media contract `avatars` ở BE; công tắc nhắc lịch từ Kotlin chưa có contract lưu cấu hình; AI/OCR cố ý tắt và thuộc phase riêng. Chưa nghiệm thu cho dữ liệu sức khỏe thật hoặc phát hành production.

## Cập nhật source ngày 2026-11-05

**Phạm vi:** ứng dụng RN phục vụ demo local với dữ liệu tổng hợp. Bảng ngày 2026-11-04 phía dưới là snapshot lịch sử; trạng thái hiện hành ở đây có ưu tiên. Chưa xác nhận tương tác và hình ảnh trên emulator vì ADB không có thiết bị và Docker daemon không chạy trong lượt kiểm tra này.

| Mảng | Đã nối lại trong RN | Gate còn lại |
| --- | --- | --- |
| Tài khoản | Sửa hồ sơ, xóa tài khoản qua `DELETE /auth/me` với xác nhận, trang thông tin dữ liệu demo từ Register/Profile. | Upload avatar chưa có loại media `avatars` ở BE; chính sách pháp lý cho dữ liệu sức khỏe thật phải được phê duyệt riêng. |
| Gia đình | Quản lý thành viên/lời mời/người phụ thuộc; hiển thị QR của mã tham gia và chọn ảnh QR để vào gia đình. | Smoke picker/QR trên emulator và quyền nhiều gia đình. |
| Thuốc | Tủ thuốc, lịch uống, điểm danh, sửa, hoàn tất, xóa có xác nhận; phân trang đơn thuốc. | Smoke lịch nhắc thật, xóa và trạng thái sau refresh. |
| Lịch hẹn | Tạo/sửa/hủy/hoàn tất, gán hồ sơ gia đình được phép sửa, ghi kết quả khám qua endpoint riêng, phân trang. Ghi kết quả cho lịch `SCHEDULED` sẽ tự hoàn tất theo BE và UI đã nêu rõ. | Smoke picker, timezone, role và notes cho booking liên kết; BE có thể từ chối notes của USER khi booking đã gán bác sĩ. |
| Bác sĩ và tư vấn | Hồ sơ công khai, booking lifecycle xác nhận giờ/từ chối/hủy/hoàn tất, restrict/unrestrict; inbox tư vấn theo BE có phân trang. | Smoke role trên backend synthetic; inbox ở trang sau có thể thiếu thẻ thông tin booking trong chat. |
| Cộng đồng | Cẩm nang, xin tạo nhóm của DOCTOR, governance thành viên/audit, quản lý nhóm của ADMIN; bảng tin và “Bài của tôi” có sửa/xóa, phân trang nhóm/bài. | Smoke quyền HOST/MODERATOR/ADMIN, kiểm duyệt và bài bị từ chối; comment và hàng chờ hiện vẫn giới hạn trang đầu. |
| ADMIN | Dashboard, người dùng/audit, eKYC, báo cáo, nhóm/yêu cầu tạo nhóm. | E2E trên emulator; endpoint danh sách nhóm của ADMIN dùng quyền hệ thống, không bị lọc như USER. |
| AI/OCR | Cố ý tắt, phase riêng. | Không tính là lỗi parity trong phase này. |

**Gate kỹ thuật đã chạy:** `tsc --noEmit`, ESLint, 48 Jest suites / 192 tests đều pass. Đây là kiểm tra source, chưa thay thế E2E bằng thao tác thật. Các khoảng trống còn lại nêu ở cột cuối không được đánh dấu hoàn tất.

## Snapshot lịch sử ngày 2026-11-04

Ngày kiểm tra: 2026-11-04. Nguồn tham chiếu: `apps/android-legacy/app/src/main/java/com/example/medicare/core/presentation/navigation/Navigation.kt`, các Compose screen và REST controller trong `apps/backend`. Client phát hành V1 là `apps/mobile-rn`; Android Kotlin chỉ là tài liệu tham chiếu. AI/OCR đang được tắt và giao cho phase riêng.

Inventory source hiện có 46 file Compose `*Screen.kt` và 32 file RN `*Screen.tsx` (sau đợt khôi phục này). Hai con số không phải tỷ lệ parity: RN gộp một số màn tạo/sửa/chi tiết vào cùng component. Audit dựa trên khả năng truy cập và thao tác, không dựa riêng vào tên file.

## Cách đọc kết quả

- **Có**: RN có đường điều hướng và thao tác tương ứng; màn Compose có thể đã gộp vào màn RN.
- **Một phần**: RN chỉ làm được một số thao tác; không coi là đạt parity.
- **Thiếu**: chưa có màn/luồng RN có thể sử dụng, dù BE đã có endpoint.
- Kết quả dưới đây dựa trên source. Chưa phải xác nhận E2E trên máy thật cho từng luồng.

| Vai trò | Luồng Kotlin / BE | RN hiện tại | Trạng thái | Hướng xử lý |
| --- | --- | --- | --- | --- |
| Public | Onboarding, login, register, forgot password, Google login | `App.tsx`, các auth screen | Có | Giữ regression. |
| USER | Hồ sơ cá nhân `PUT /auth/me` | `ProfileScreen.tsx` trước đợt này chỉ đọc | Đã khôi phục trong đợt này | Sửa tên, điện thoại, ngày sinh bằng picker hoặc nhập, giới tính; đồng bộ session. Ảnh đại diện còn thiếu. |
| USER | Xóa tài khoản `DELETE /auth/me` | Không có UI/API | Thiếu | Thêm luồng xác nhận và xử lý phiên sau xóa. |
| USER | Điều chỉnh nhắc thuốc/nhắc lịch trong Profile Compose | Không có UI RN | Thiếu/contract chưa rõ | Xác định nơi lưu cài đặt; không thêm công tắc giả khi BE chưa có contract. |
| USER | Chính sách/quyền riêng tư `PolicyScreen` | Không có màn RN | Thiếu | Khôi phục nội dung và đường vào từ đăng ký/Profile. |
| USER | Hồ sơ y tế, tăng trưởng, vaccine, lịch hẹn | `MedicalProfileScreen`, `GrowthScreen`, `VaccinationScreen`, `AppointmentScreen` | Một phần | Màn cơ bản đã có; bổ sung lịch hẹn sửa/ghi chú/thành viên. |
| USER | Gia đình: chọn, tạo, vào mã, nhận lời mời | `FamilyScreen.tsx` | Có | Giữ context gia đình/người được chăm sóc. |
| USER | Gia đình: mời thành viên, lời mời đã gửi, thu hồi, đổi vai trò, chuyển chủ, rời/xóa thành viên, đổi mã và QR | `FamilyManagementScreen` thêm các thao tác quản trị, mã tham gia và phân trang lời mời trong đợt này | Một phần | QR chưa có; cần xác nhận E2E và rà soát chính sách quyền cho nhiều gia đình. |
| USER | Hồ sơ người phụ thuộc `POST /profiles/dependents` và danh sách theo gia đình | `FamilyManagementScreen` thêm form tạo, danh sách hiện qua `FamilyScreen` | Một phần | Cần kiểm tra tạo/chọn/xem hồ sơ sau refresh trên emulator. |
| USER | Tủ thuốc `MedicineScreen` / `/cabinets` | `MedicineCabinetScreen` riêng từ tab Gia đình, xem/tạo tủ, thêm/sửa/xóa thuốc tồn kho, phân trang; link sang lịch uống | Đã khôi phục source | Cần smoke trên emulator; ngày hết hạn được chọn bằng picker hoặc nhập. |
| USER | Lịch uống / thêm thuốc / điểm danh | `MedicationScreen` gộp nhiều màn | Một phần | Bổ sung hoàn tất/xóa thuốc và xác nhận luồng lịch. |
| USER | Lịch hẹn: sửa, ghi chú, gán thành viên | BE `AppointmentController`; RN mới tạo/hủy/hoàn tất | Một phần | Khôi phục chi tiết và các thao tác được phân quyền. |
| USER | Doctor profile công khai | RN booking mở hồ sơ từ danh sách bác sĩ, hiển thị chuyên khoa/cơ sở/trạng thái duyệt và chọn lại vào form | Đã khôi phục source | Cần smoke trên emulator với dữ liệu synthetic; trạng thái duyệt chỉ là duyệt hồ sơ nội bộ. |
| USER/DOCTOR | Booking, consultation, chat | `BookingScreen`, `ConsultationScreen` | Một phần | Bổ sung inbox, xác nhận giờ, hoàn tất, restrict/unrestrict theo role. |
| USER | Cẩm nang bài viết `ArticleController` | Tab `wiki` trước đây là placeholder; `CommunityArticlesScreen` nay có feed, chi tiết, like, bình luận và đăng bài cho DOCTOR/ADMIN | Đã khôi phục source | Cần xác nhận E2E trên backend synthetic và đánh giá nội dung thực tế. |
| DOCTOR | Xin tạo nhóm, xem yêu cầu của mình | BE `/group-requests`; RN không có đường vào | Thiếu | Form yêu cầu và trạng thái duyệt. |
| HOST/MODERATOR | Quản trị nhóm: thành viên, role, xóa, audit, leave | `CommunityScreen` có duyệt bài nhưng không có governance | Một phần | Khôi phục màn quản trị theo `GroupGovernanceScreen.kt`. |
| ADMIN | Dashboard thống kê | `AdminLandingScreen` trước đợt này chỉ hai số hàng chờ | Đã khôi phục số liệu chính trong đợt này | Dùng `/admin/dashboard-stats` cho người dùng, bác sĩ, xu hướng; giữ hàng chờ thao tác. |
| ADMIN | Quản lý người dùng và audit | `AdminUsersScreen` thêm tìm kiếm, phân trang, đổi trạng thái/role có lý do và lịch sử trong đợt này | Đã khôi phục source | Cần xác nhận E2E với ADMIN synthetic. |
| ADMIN | Duyệt hồ sơ bác sĩ | `AdminEkycScreen` | Có | Giữ regression role/expiry. |
| ADMIN | Kiểm duyệt báo cáo | `AdminModerationScreen` | Có | Giữ regression. |
| ADMIN | Yêu cầu tạo nhóm; khóa/mở nhóm | BE `/admin/group-requests/v2`, `/admin/groups/{id}/freeze` | Đã khôi phục trong đợt này | `AdminGroupsScreen` có duyệt/từ chối, khóa/mở với lý do; danh sách nhóm dùng `/communities/v2`, chỉ phản ánh nhóm mà endpoint cho phép ADMIN nhìn thấy. |
| All | AI/OCR | Cố ý tắt | Deferred | Không tính vào parity đợt này. |

## Thứ tự triển khai tiếp

1. **P0 Gia đình và quyền truy cập:** mời/quản lý thành viên, người phụ thuộc, transfer/leave, mã tham gia. Mỗi thao tác phải phản ánh quyền BE và giữ đúng context chăm sóc.
2. **P0 ADMIN:** người dùng, audit và dashboard thống kê; xác nhận màn hội nhóm bằng data synthetic.
3. **P1 Thuốc, lịch hẹn, bác sĩ:** tủ thuốc, thao tác lịch, doctor detail và booking lifecycle.
4. **P1 Cộng đồng:** articles, tạo nhóm của DOCTOR, governance và phân trang thực.
5. **P1 Tài khoản/pháp lý:** ảnh đại diện, xóa tài khoản, Policy; xác định contract trước khi bật các reminder switch.

Mỗi luồng chỉ được đánh dấu hoàn tất khi có: route RN dễ tìm, API đúng phiên bản và quyền, trạng thái loading/empty/error, test thao tác và smoke trên emulator với dữ liệu tổng hợp. Chưa dùng dữ liệu sức khỏe thật để kiểm thử.
