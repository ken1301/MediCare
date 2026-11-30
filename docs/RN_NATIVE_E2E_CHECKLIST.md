# Checklist thực thi E2E qua giao diện MediCare RN

Run **1129-01** · 29/11/2026 · APK Android và dữ liệu synthetic local. Dùng mã ca để mở từng kịch bản và kết quả mong đợi trong [kế hoạch E2E](RN_NATIVE_E2E_EXECUTION_PLAN.md).

**Tiến độ lượt đầu** · 19/51 ca đã có thao tác trên APK. 5 mã ca ghi nhận lỗi, 32 mã chưa chạy và 80 ảnh PNG có metadata đã xác minh.

Kết quả kiểm lại các lỗi UI/UX đã sửa nằm trong [báo cáo audit](RN_UI_UX_AUDIT_2026-11-29.md#kết-quả-sửa-theo-lộ-trình). Số liệu trên là mốc của lượt 1129-01.

Lượt 1130 kiểm riêng các nhánh cấp/thu hồi quyền và phê duyệt trên cả ba vai trò, với cây giao diện và ảnh PNG theo từng bước. [Báo cáo lượt 1130](RN_E2E_QUYEN_VA_PHE_DUYET_2026-11-30.md).

## Chuẩn bị bản chạy

- [x] Đối chiếu 51 mã ca với kế hoạch và lập checklist.
- [x] Ghi SHA Git, hash APK debug, hash bundle Metro và ID image backend trong nhật ký.
- [x] Android API 36 trên AVD mới, 1080 × 2340 px, 440 dpi (~393 × 851 dp), font 1.0.
- [x] Backend local có volumes riêng, DB V46, PostgreSQL/Redis/backend healthy; APK đã tới Login.
- [ ] Seed đã tạo đủ ba vai trò, phiên tư vấn hoạt động và 120 thông báo. Đã đăng nhập đủ ba vai trò bằng APK. Còn bổ sung fixture chuyên biệt theo ca.
- [ ] Đã chạy 5 tab ADMIN ở 327 dp/font 1.5. Còn USER/DOCTOR ở cấu hình hẹp, font 2.0, TalkBack và thiết bị thứ hai.

## Trạng thái từng ca

Chỉ đánh dấu đạt khi đã thực hiện các bước cần thiết trên app và lưu bằng chứng. Ghi từng bước đã chạy nếu toàn ca chưa đủ. Các trạng thái gồm Chưa chạy, Đang chạy, Đạt, Lỗi, Bị chặn và Hoãn.

### Khách và phiên

| Ca | Phạm vi | Trạng thái | Bằng chứng / lỗi |
| --- | --- | --- | --- |
| AUTH-01 | Splash, Onboarding | Lỗi | Đã chụp splash và 3 trang, hoàn tất rồi mở lại vào Login. Android Back từ trang 2 đẩy người dùng ra khỏi app. UX-01. Còn Bỏ qua và màn hẹp. |
| AUTH-02 | Login | Lỗi | Đã chạy trống, email sai, mật khẩu sai và vào được ba vai trò. Email sai hiện chuỗi lỗi kỹ thuật ở cuối form. UX-02. |
| AUTH-03 | Register, Policy, ProfileSetup | Lỗi | Đã mở Policy, đăng ký qua form, đăng nhập, gửi thiếu hồ sơ, hủy/chọn ngày sinh và lưu vào Home. Hai phiên synthetic quay lại form trống ngày sinh sau khi mở lại app. UX-07. |
| AUTH-04 | Forgot password, reset | Chưa chạy |  |
| AUTH-05 | Google | Chưa chạy |  |
| AUTH-06 | Phiên, chuyển role | Lỗi | Đã đăng xuất cả ba role và vào vai trò kế tiếp. Phục hồi phiên USER đã setup quay về sai màn. UX-07. Còn phiên hết hạn và socket. |

### PATIENT / USER

| Ca | Phạm vi | Trạng thái | Bằng chứng / lỗi |
| --- | --- | --- | --- |
| U01 | Home · lịch theo ngày | Đang chạy | Đã chụp Hôm nay và Ngày mai khi hồ sơ cá nhân chưa có mục; còn lịch có dữ liệu và đổi hồ sơ. |
| U02 | Gia đình · chuyển ngữ cảnh | Đang chạy | Đã mở tab Gia đình, thấy hai gia đình seed và thành viên đang chọn. |
| U03 | Tạo gia đình, mã và QR | Đang chạy | Đã thử trống, tạo, rời/mở lại thấy đúng gia đình, chọn gia đình và mở mã/QR. Còn PB nhập mã và luồng đổi mã. UX-03/04. |
| U04 | Lời mời nhận/gửi | Chưa chạy |  |
| U05 | Vai trò gia đình | Chưa chạy |  |
| U06 | Rời/xóa thành viên | Chưa chạy |  |
| U07 | Hồ sơ phụ thuộc, Hồ sơ y tế | Chưa chạy |  |
| U08 | Tăng trưởng | Chưa chạy |  |
| U09 | Tủ thuốc | Đang chạy | Đạt CRUD cơ bản trên tủ mới: chọn hạn bằng picker, thêm 11, sửa 17, hủy xóa, xóa và mở lại còn 0 thuốc. Còn so sánh gia đình B và lối sang lịch uống. |
| U10 | Lịch thuốc | Chưa chạy |  |
| U11 | Tiêm chủng | Chưa chạy |  |
| U12 | Lịch hẹn | Chưa chạy |  |
| U13 | Hồ sơ bác sĩ, gửi booking | Chưa chạy |  |
| U14 | Tin nhắn tư vấn | Chưa chạy |  |
| U15 | Chat gia đình | Chưa chạy |  |
| U16 | Chat nhóm | Chưa chạy |  |
| U17 | Hội nhóm, bài viết | Chưa chạy |  |
| U18 | Cẩm nang, tương tác và báo cáo | Chưa chạy |  |
| U19 | Thông báo | Chưa chạy |  |
| U20 | Tôi, chính sách và xóa tài khoản | Đang chạy | Đã mở Tôi trên PATIENT và thấy nút đăng xuất. Chưa sửa, kiểm chính sách và xóa tài khoản disposable. |
| U21 | Cờ AI/OCR | Chưa chạy |  |

### DOCTOR và ứng viên

| Ca | Phạm vi | Trạng thái | Bằng chứng / lỗi |
| --- | --- | --- | --- |
| D01 | Home, hàng đợi | Đang chạy | Đã chụp dashboard bác sĩ, số chờ và phiên hoạt động, mở hàng đợi thấy đúng hai loại trạng thái. |
| D02 | Duyệt, giờ hẹn, từ chối | Chưa chạy |  |
| D03 | Tư vấn, restrict, hoàn tất | Đang chạy | Đã hạn chế chat, mở lại hàng đợi thấy Đã hạn chế, sau đó gỡ và thấy Đang tư vấn. Còn PA đọc trạng thái và kiểm gửi/hoàn tất. |
| D04 | Mất mạng, quay lại và cách ly | Chưa chạy |  |
| D05 | Nộp eKYC với ứng viên USER | Chưa chạy |  |
| D06 | Yêu cầu lập nhóm | Đang chạy | Đã thấy lỗi thiếu trường, sau đó gửi đủ trường bắt buộc và thấy Chờ duyệt trên APK. Còn kiểm tên trùng và cập nhật trạng thái phía DOCTOR sau khi ADMIN xử lý. [Đề xuất đã gửi](../RN_RUNTIME_EVIDENCE/visual-ux/1129-03/DOCTOR/GROUP_REQUEST/393dp-font-1.0/07-submitted.png). |
| D07 | Cẩm nang | Chưa chạy |  |
| D08 | Governance với quyền HOST/MODERATOR | Chưa chạy |  |

### ADMIN

| Ca | Phạm vi | Trạng thái | Bằng chứng / lỗi |
| --- | --- | --- | --- |
| A01 | Dashboard và navigation | Đang chạy | Đã mở đủ năm tab, quay về Tổng quan và chụp chỉ số, hàng việc và xu hướng. Đã mở đủ năm tab ở 327 dp với cỡ chữ 150% và 200% sau khi sửa UX-06. Chỉ số yêu cầu tạo nhóm về 0 sau khi duyệt. Còn đối chiếu sau xử lý hồ sơ, báo cáo và khi offline. |
| A02 | Users, tìm kiếm, phân trang | Đang chạy | Đã tìm tài khoản synthetic theo email, thấy đúng tài khoản. Còn các bộ lọc và phân trang. |
| A03 | Đổi trạng thái/role và audit | Lỗi | Đã hủy, khóa, thấy audit ACTIVE → BANNED, thử đăng nhập bị từ chối, mở khóa, thấy audit và đăng nhập lại được. Android Back trong form lý do có thể đóng form. UX-05. Còn chuyển role. |
| A04 | Hồ sơ bác sĩ | Đang chạy | Đã mở Rà soát hồ sơ bác sĩ và thấy trạng thái rỗng Chờ duyệt. Còn ca upload/duyệt, từ chối và thu hồi. |
| A05 | Hội nhóm | Đang chạy | Đã mở hàng chờ từ Tổng quan với một đề xuất của DOCTOR synthetic, duyệt và xác nhận hàng chờ rỗng. Còn kiểm chi tiết đề xuất, từ chối, lịch sử, quản trị nhóm và đối chiếu quyền phía USER. [Hàng chờ sau duyệt](../RN_RUNTIME_EVIDENCE/visual-ux/1129-03/ADMIN/GROUPS/393dp-font-1.0/08-approved-empty-queue.png). |
| A06 | Báo cáo · Chờ xử lý | Đang chạy | Đã vào Báo cáo và thấy trạng thái rỗng Chờ xử lý. Còn tạo báo cáo từ người dùng và thực hiện kiểm duyệt. |
| A07 | Báo cáo · lịch sử | Chưa chạy |  |
| A08 | Phiên và quyền quản trị | Đang chạy | Đã hủy dialog giữ ACTIVE, đăng xuất từ màn Báo cáo, vào USER thấy màn setup thay cho tab ADMIN. Còn phiên hết hạn và xác nhận mọi đường Back. |
| A09 | Cẩm nang và monitor | Chưa chạy |  |

### Gián đoạn, thiết bị và chạy lặp

| Ca | Phạm vi | Trạng thái | Bằng chứng / lỗi |
| --- | --- | --- | --- |
| X01 | Bấm Lưu hai lần, Back lúc đang lưu | Chưa chạy |  |
| X02 | Mạng mất trước tải, trước Lưu, trong lúc Lưu, khi cuộn trang hai | Chưa chạy |  |
| X03 | Tab/nhóm/gia đình/role đổi nhanh | Chưa chạy |  |
| X04 | Picker, bàn phím, modal | Đang chạy | Đã kiểm bàn phím tại Login, tạo gia đình, modal ADMIN và chọn/hủy ngày sinh qua picker Android. Còn picker giờ và cấu hình chữ lớn. |
| X05 | Nội dung dài và danh sách lớn | Chưa chạy |  |
| X06 | Quyền thay đổi khi đang mở | Chưa chạy |  |
| X07 | Lặp giữa hai actor | Chưa chạy |  |

## Hành trình xuyên vai trò

| Ca | Hành trình | Trạng thái | Bằng chứng hai phía |
| --- | --- | --- | --- |
| H1 | Chăm sóc gia đình | Chưa chạy |  |
| H2 | Từ đặt lịch đến hoàn tất tư vấn | Chưa chạy |  |
| H3 | Vòng đời hội nhóm và kiểm duyệt | Chưa chạy |  |
| H4 | Vòng đời bác sĩ | Chưa chạy |  |
| H5 | Quản trị người dùng | Đang chạy | Đã kiểm xuyên vai trò với khóa tài khoản, từ chối đăng nhập, mở khóa và đăng nhập lại. Còn chuyển quyền. |

## Chốt bằng chứng

- [ ] Lưu ảnh trước, form, picker/bàn phím, lỗi, kết quả và đọc lại theo ca.
- [ ] Đối chiếu trao đổi giữa hai phiên, xác nhận dữ liệu đọc lại đúng vai trò và ngữ cảnh.
- [ ] Đo hoặc ghi rõ vùng tràn, nút bị che, mật độ chữ, focus, số chạm và cuộn phải thực hiện.
- [ ] Gắn lỗi BE với thao tác UI và log đã lọc, log chỉ dùng để chẩn đoán.
- [ ] Chạy lại các lỗi đã sửa, ghi ảnh mới và cập nhật kết quả cuối.

## Nhật ký chạy và phát hiện

Ảnh và metadata lưu trong thư mục local bỏ qua Git RN_RUNTIME_EVIDENCE/native-e2e/1129-01/.

### Các bước đã khép kín

- [x] PATIENT tạo gia đình, rời màn rồi mở lại và xem mã/QR quản lý.
- [x] PATIENT tạo tủ thuốc riêng, thêm thuốc với hạn chọn từ picker, sửa số lượng, hủy xóa, xóa và mở lại xác nhận không còn mục.
- [x] DOCTOR hạn chế chat, rời rồi mở lại kiểm trạng thái, sau đó gỡ hạn chế từ giao diện bác sĩ.
- [x] ADMIN tìm đúng tài khoản, hủy thử, khóa và đọc lịch sử. Tài khoản đích bị từ chối đăng nhập. ADMIN mở khóa và lịch sử ghi đúng người/lý do; tài khoản đích đăng nhập được.
- [x] ADMIN chuyển đủ năm tab ở baseline và 327 dp/font 1.5.

### Bản chạy

- Git HEAD 2d6237d0, working tree có thay đổi. APK debug SHA-256 f08b325d72c85e723ac70d2cfb73da25cb1d2e618b230f0b0800362a7666ac14. APK tải JavaScript từ Metro. Bundle Android dev với truy vấn chuẩn có SHA-256 2a6733210b2599efe357001e858839cfa4e1d0bbdade7df827004ee8929586d0.
- Backend image sha256:e65f8c477c5d650a176881832afb66942efd2afae666febfd7d71285e53bbe8c. Project Compose medicare-native-e2e-1129 dùng DB synthetic; AI/OCR tắt. Health trả UP. Android app đến backend qua ADB reverse cổng 8080, Metro qua 8081.
- Backend trên DB mới chỉ khởi động sau migration. Lần đầu Hibernate báo thiếu admin_user_audit_logs. Đã chạy migration-only đến V46 và gỡ role migration tạm trên DB riêng. Đây là lỗi trình tự chuẩn bị môi trường, không tính lỗi CRUD.
- Hai AVD có sẵn bị timeout ADB. AVD mới trên ổ D chạy được với cửa sổ emulator và GPU host. Ảnh baseline đo trên emulator-5558.

### Phát hiện UI/UX

| Mã | Mức | Tái hiện và tác động | Ảnh gốc |
| --- | --- | --- | --- |
| UX-01 | P2 | Ở trang 2 onboarding, nhấn Android Back đưa app ra nền, người dùng phải mở lại app để tiếp tục. Nút Tiếp theo/Bắt đầu đi được tới Login và mở lại không lặp onboarding. | GUEST/AUTH-01/baseline-font-1.0/02-onboarding-page-2.png; 07-login.png; 08-reopen-login.png |
| UX-02 | P2 | Điền bad-email rồi gửi. Login hiện “Dữ liệu không hợp lệ: {email=Email không đúng định dạng}” bên dưới Quên mật khẩu; ô sai không được đánh dấu. Lỗi đến từ validation backend và cách frontend hiển thị chuỗi lỗi nguyên dạng. Với email đúng/mật khẩu sai, thông báo tiếng Việt đọc rõ. | GUEST/AUTH-02/baseline-font-1.0/05-invalid-email.png; 05-wrong-password.png |
| UX-03 | P2 | Trong tab Gia đình, nút “Thêm gia đình” mở form “Tham gia bằng mã”. Để tạo, phải tìm nút dấu + riêng ở đầu danh sách. Hai nhãn hiện tại khiến người dùng dễ chọn nhầm đường đi. | PATIENT/U03/baseline-font-1.0/02-join-form-from-add-family.png |
| UX-04 | P2 | Sau khi gửi form tạo gia đình trống, cảnh báo yêu cầu nhập tên vẫn còn khi đã điền tên và bàn phím đang mở. Khi bấm xác nhận, tạo thành công và đọc lại được sau khi rời tab. | PATIENT/U03/baseline-font-1.0/05-create-blank.png; 03-create-keyboard.png; 08-created-readback.png |
| UX-05 | P2 | Modal khóa tài khoản có lý do hợp lệ. Khi bàn phím mở, Hủy và Xác nhận bị che. Android Back có thể đóng cả modal và mất lý do; nút mũi tên ẩn bàn phím của Android giữ được form và sau đó gửi thành công. | ADMIN/A03/baseline-font-1.0/03-reason-keyboard.png; 04-keyboard-hidden.png; 08-lock-audit.png |
| UX-06 | P2 | Ở 327 dp/font 1.5, dashboard ADMIN cắt mô tả “Kiểm tra giấy tờ và phạm vi h…” sau hai dòng. Tiêu đề Hội nhóm và nhãn lọc phải xuống 2–3 dòng. Điều hướng đủ 5 tab và vẫn đọc được tên hành động chính. | ADMIN/A01/327dp-font-1.5/01-dashboard.png; 01-groups.png |
| UX-07 | P1 | Sau khi lưu hồ sơ sức khỏe của tài khoản test và vào Home, dừng rồi mở lại app. Form thiết lập hiện lại với ngày sinh trống. Đã tái hiện trên tài khoản được mở khóa và tài khoản đăng ký mới qua UI. Nhập lần nữa vẫn có thể vào Home, nhưng người dùng phải khai lại. App.tsx đặt profileId và isProfileComplete trên state trong onCompleted. Phiên trong Keychain vẫn giữ giá trị trước khi lưu; restoreStoredSession chỉ cập nhật user. | PATIENT/AUTH-03/baseline-font-1.0/07-new-account-home.png; PATIENT/AUTH-06/baseline-font-1.0/08-verified-after-cold-start.png |

### Đối chiếu backend từ thao tác UI

- Email sai định dạng phát sinh log Validation failed với request ID eedf3ca7-fc9e-4966-b456-4efff219c4da. Mật khẩu sai phát sinh Bad credentials với request ID 3bb34864-1291-4539-85e7-11ccc85039db. Đây là phản hồi đúng cho ca âm; cách Login hiển thị lỗi email thuộc UX-02.
- Đăng nhập sau khi khóa tạo log Account locked với request ID eff3d5eb-0f9c-44a0-9fed-617963f1977b và app hiện thông báo tiếng Việt. Sau khi mở khóa, tài khoản đăng nhập được.
- UX-07 đã đối chiếu trên APK và code phục hồi phiên. Lượt kiểm thử chưa xác định hành vi sau khi access token hết hạn và được refresh.
