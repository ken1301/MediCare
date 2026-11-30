# Kế hoạch E2E qua giao diện MediCare RN

Theo dõi kết quả từng ca trong [checklist thực thi](RN_NATIVE_E2E_CHECKLIST.md).

Ngày lập 29/11/2026. Phạm vi chính là APK Android của MediCare RN với Spring Boot, PostgreSQL và Redis local, dùng hồ sơ tổng hợp. Ba vai trò nghiệm thu là PATIENT (`USER` trong hệ thống), DOCTOR và ADMIN. HOST, MODERATOR, chủ gia đình, thành viên chỉ đọc là quyền trong từng nghiệp vụ. Kế hoạch này thay cách nghiệm thu thao tác trong [kế hoạch visual cũ](RN_E2E_VISUAL_AUTOMATION_PLAN.md). Các kết quả API, Jest và ảnh cũ là bằng chứng tham khảo.

## 1. Cách chạy như người dùng

1. **Chốt bản chạy.** Ghi Git SHA và trạng thái working tree, hash APK, phiên bản hoặc digest BE, cấu hình feature flag, Android API, model thiết bị và múi giờ. Nếu dùng APK debug tải JavaScript từ Metro, ghi SHA của bundle đang chạy và workspace Metro. Ưu tiên APK có bundle đóng gói cho lượt nghiệm thu offline.
2. **Chạy trên bản cài thật.** ADB phải báo `device`, Android shell phản hồi, app chạy tới Login và nhận thao tác. Mở backend local, kiểm wiring của APK và xác nhận Docker khỏe. ADB hoặc runner được dùng để bấm nút, gõ, vuốt, Back, chụp và đợi theo nhãn truy cập. Tester kiểm lại các luồng chính bằng tay. Đừng thay một lần bấm Lưu bằng HTTP gọi từ script hoặc sửa DB.
3. **Tách dữ liệu chuẩn và dữ liệu ca chạy.** Chuẩn bị tài khoản, giấy tờ test, danh sách rỗng hoặc nhiều dữ liệu trước khi bắt đầu trên project Compose synthetic dành riêng cho E2E. Sau khi bắt đầu, mọi thao tác cần nghiệm thu được làm qua giao diện. Dùng mã ca kèm hậu tố run, ví dụ `E2E-1129-01-U10`, để phân biệt dữ liệu vừa tạo với seed. Giữ riêng database đang dùng trình bày.
4. **Đo tới kết quả cuối.** Mở màn qua đường đi tự nhiên, tạo hoặc sửa từ UI, đọc lại qua Back → mở lại → làm mới. Với xóa, thu hồi hoặc hủy, thử Hủy trong hộp thoại trước, rồi thực hiện trên bản ghi riêng. Với luồng nhiều vai trò, vai trò kế tiếp phải tự thấy trạng thái từ phiên đăng nhập của mình. Toast hoặc HTTP 200 chỉ là tín hiệu trung gian.
5. **Bảo toàn bằng chứng.** Một lỗi xuất hiện thì chụp và ghi bước hiện tại trước khi làm mới. Ghi thao tác đã phục hồi và chụp lại khi sửa. Chỉ dùng log BE và health để chẩn đoán chính thao tác đã thực hiện, theo mục 7.

### Tài khoản và dữ liệu

| Fixture | Dùng cho |
| --- | --- |
| PA là PATIENT chính, PB là PATIENT thứ hai | Mời và nhận lời mời, đối chiếu chat hai phiên, chuyển vai trò trong gia đình. PA có hai gia đình, một hồ sơ cá nhân và một hồ sơ phụ thuộc. PB có quyền chỉ đọc ở một ngữ cảnh và quyền chỉnh ở ngữ cảnh khác. |
| DR-A là DOCTOR hoạt động, DR-B là DOCTOR dự phòng | Booking, tư vấn, xuất bản Cẩm nang, gửi đề xuất nhóm. Dùng hai booking tách biệt cho duyệt và từ chối, thêm một booking nếu cần kiểm hủy. |
| C1, C2, C3 là tài khoản ứng viên synthetic | C1 hồ sơ có ngày hết hạn, C2 hồ sơ thiếu hoặc sai giấy tờ để từ chối rồi nộp lại nếu UI cho phép, C3 dùng cho hồ sơ không thời hạn và thu hồi. Giữ DR-A ổn định cho các ca booking. |
| ADM là ADMIN, UX-DEL và ADM-TARGET là USER dùng một lần | ADM chỉ xử lý dữ liệu đánh dấu test. UX-DEL dùng cho xóa tài khoản. ADM-TARGET dùng để đổi trạng thái và role, rồi xác minh đăng nhập từ phía người bị tác động. |
| Nhóm G1, G2, G3 | G1 có PA/PB và HOST hoặc MODERATOR, tối thiểu hai trang tin khi kiểm phân trang. G2 dùng cho tạo và duyệt mới. G3 dùng để khóa/mở, chuyển quyền hoặc rời. Giữ một nhóm không tham gia để kiểm đường link và ranh giới quyền. |
| Dữ liệu biên | Danh sách 0, 1, vừa hết một trang, dư một mục và 120+ khi có phân trang. Tên tiếng Việt nhiều dấu, nội dung nhiều dòng, một từ dài, 0 và số lớn hợp lệ. Có ảnh giả lập hợp lệ, ảnh không hỗ trợ, ảnh thiếu quyền đọc và một ảnh mờ để kiểm UX xem trước. |

Các luồng đồng thời dùng hai thiết bị hoặc hai AVD ổn định, trỏ cùng BE. Nếu chỉ có một thiết bị, có thể kiểm đọc lại giữa hai phiên bằng đăng xuất và đăng nhập. Bằng chứng realtime đồng thời vẫn để **Blocked** đến khi chạy được hai phiên. ADB chưa liệt kê thiết bị lúc lập kế hoạch.

## 2. Chụp và phân tích theo bước

| Mốc | Bằng chứng tối thiểu |
| --- | --- |
| `00-entry` | Điểm vào trong menu, tiêu đề màn, vai trò và tên gia đình/hồ sơ/nhóm đang tác động. |
| `01-default` | Màn list/detail trước thao tác. Ca phân trang ghi thêm đầu danh sách, cuối trang và vị trí nút tải thêm. |
| `02-form` và `03-keyboard` | Form trống hoặc dữ liệu đang sửa, một ảnh lúc trường cuối focus. Cuộn đủ đến CTA, chụp phần đầu và cuối nếu quá một màn. |
| `04-picker` | Picker ngày/giờ/tệp hoặc dialog. Chụp trước và sau xác nhận để thấy giá trị thực đã điền. Giữ màn synthetic khi mở picker ngoài app, ghi hoạt động đang thấy nếu helper foreground không nhận picker. |
| `05-invalid` | Lỗi dữ liệu, bấm Hủy, permission denied hoặc mất mạng. Ghi lỗi xuất hiện cạnh trường nào, focus chuyển đến đâu và có giữ bản nháp không. |
| `06-saving` và `07-result` | Nếu trạng thái chờ nhìn thấy, chụp disable/tiến trình; chụp kết quả chính xác. Có thể quay clip ngắn nếu phản hồi quá nhanh để chụp frame. |
| `08-readback` và `09-handoff` | Rời rồi vào lại, khởi động lại nếu ca quan trọng, hoặc chuyển sang tài khoản nhận. Chụp duy nhất một bản ghi đúng mã run và đúng trạng thái sau tải lại. |

Dùng thư mục `RN_RUNTIME_EVIDENCE/native-e2e/<run-id>/<role>/<case-id>/<viewport-font>/`. Tên ảnh gồm mã ca, số bước và trạng thái, ví dụ `U11-04-picker`. [Helper capture Android](../scripts/Capture-RnDeviceEvidence.ps1) nhận `-Serial`, `-Name`, `-OutputDir` và lưu ảnh gốc kèm metadata. Với lỗi bố cục, lưu thêm ảnh đánh dấu vùng lỗi và bounds từ UI hierarchy khi có. Ghi lại video 10–30 giây cho lỗi chuyển màn, bàn phím, reconnect hoặc bấm kép. Ẩn bàn phím và giá trị mật khẩu/OTP trước ảnh xác nhận; loại token, cookie, đường dẫn giấy tờ và thông tin ngoài app khỏi artifact chia sẻ.

### Ma trận hình ảnh

| Cấu hình | Thực thi |
| --- | --- |
| 375–411dp, font 1.0, cài mới hoặc bản cập nhật | Chạy **toàn bộ** ca có thao tác trên mỗi role. Dùng 1 thiết bị làm baseline ảnh. |
| 320–360dp, font 1.0 và 1.5 | Mở lại từng màn và mỗi form/dialog có thao tác chính. Lặp các ca P0/P1 về context, picker, bàn phím, chat, booking, eKYC và quản trị. |
| 375–411dp, font 2.0, TalkBack | Chạy mỗi nhóm luồng qua focus, nút icon và lỗi. Không đánh dấu pass nếu CTA bị mất ở cỡ chữ 2.0. |
| Tablet hoặc ngang, bàn phím, gesture/3 nút, OS dark | Kiểm nếu target demo hỗ trợ. Ghi hành vi palette sáng hiện tại khi OS đổi sang dark; chấm dark theme riêng khi app có palette tương ứng. |

### Tiêu chí UI/UX quan sát được

- **Bố cục.** Không có tiêu đề, số tiền/giờ, trạng thái, nhãn lỗi hoặc nút mất chữ vì cắt khung. Mở nội dung dài bằng xuống dòng hoặc chi tiết rõ. Không tràn ngang ngoài picker/danh sách cuộn ngang có chủ đích. Kiểm cạnh phải/trái, cuối màn, safe area, thanh tab, FAB, bàn phím và đường cuộn tới CTA.
- **Mật độ và chữ.** Chụp cận card có ít dữ liệu và item dài. Đánh dấu nơi khung cao vượt xa nội dung, thông tin quan trọng bị chìm, dòng mô tả lặp hoặc label gãy bất thường. Giữ xanh MediCare và kiểu chữ hiện tại. Màu nghiệp vụ có chữ hoặc icon diễn nghĩa bổ sung. Với dashboard/biểu đồ, số, đơn vị và trạng thái phải đọc được khi tăng font.
- **Chạm và focus.** Dùng mục tiêu tối thiểu 48dp cho CTA và icon thao tác chính Android. Không đè vùng chạm, không kéo hệ thống Back thay cho nút logic. TalkBack đọc đúng tên, trạng thái chọn/disabled, lỗi, thứ tự focus và nút đóng dialog. Kiểm tương phản bằng mẫu màu đo từ màn thật hoặc token đang dùng, ghi vùng và tỷ lệ nếu phát hiện lỗi.
- **Form.** Date/time ưu tiên picker, thử nhập tay ở field hỗ trợ. Xác nhận Cancel giữ dữ liệu; đổi ngày có tác dụng đúng timezone; Enter/Next, keyboard mở và validation không che nút. Thử chạm Lưu liên tục, nhấn Back giữa thao tác và đổi ngữ cảnh. Kiểm mỗi khi phản hồi tới muộn hoặc hết hạn phiên.
- **Trải nghiệm.** Với mỗi ca ghi số chạm hợp lý theo đường đi, thời gian từ chạm đến feedback, phải cuộn mấy lần để tới CTA, có đọc được kết quả tiếp theo hay cần đoán. Ghi câu hỏi thực tế mà người dùng gặp, ảnh và tác động. Dùng đo pixel trên cùng viewport/font và trạng thái; khi dữ liệu động, giữ ảnh gốc và so vùng đã mask đồng hồ, pin, con trỏ hoặc giờ chat.

## 3. Các hành trình cần đi hết bằng UI

| Hành trình | Thứ tự | Kết quả cuối để đóng |
| --- | --- | --- |
| H1 · Chăm sóc gia đình | PA tạo hoặc chọn gia đình → mời PB → PB nhận → PA tạo hồ sơ phụ thuộc → chọn → tạo lịch thuốc, tiêm hoặc lịch hẹn → PB mở đúng hồ sơ theo quyền. | Đúng gia đình và người được chăm sóc ở Home, ở form, sau khi lưu và ở phiên PB. Hồ sơ khác không thay đổi. |
| H2 · Từ đặt lịch đến hoàn tất tư vấn | PA mở hồ sơ bác sĩ → gửi → DR-A nhận → xác nhận theo loại booking → hai bên mở phòng → gửi khi đang hoạt động → hoàn tất → hai bên mở lại lịch sử. | Cùng booking, đúng hồ sơ, trạng thái đổi ở cả hai phía, chat chỉ ghi được khi được phép. Có ca riêng từ chối, hủy và hạn chế. |
| H3 · Vòng đời hội nhóm và kiểm duyệt | DR-A gửi đề xuất → ADM duyệt → DR-A thấy nhóm → PA tham gia theo quyền → PA/PB đăng bài hoặc gửi tin → báo cáo → ADM gỡ hoặc bỏ qua → PA/PB tải lại. | Nhóm và quyền xuất hiện đúng nơi. Báo cáo gắn đúng nội dung, đi đúng hàng lịch sử, người dùng nhận kết quả đúng sau tải lại. |
| H4 · Vòng đời bác sĩ | C1 nộp ảnh → ADM xem và duyệt có hạn → C1 đăng nhập lại/refresh phiên → PATIENT thấy bác sĩ trong danh sách → ADM thu hồi người test riêng → PATIENT và bác sĩ kiểm hậu quả. | Mỗi lần cập nhật đúng đối tượng. Tài khoản chờ hoặc bị thu hồi không có tác vụ bác sĩ. Thu hồi chặn tự nộp lại theo quyết định hiện tại. |
| H5 · Quản trị người dùng | ADM tìm ADM-TARGET → sửa trạng thái/role có lý do → ADM-TARGET làm mới/đăng nhập → ADM xem lịch sử rồi khôi phục trạng thái được phép. | Thay đổi thực sự có hiệu lực trong app. Lịch sử ghi đúng người, hành động và lý do. Đăng xuất chuyển role không giữ dữ liệu nhạy cảm của phiên cũ. |

## 4. Ca kiểm thử thao tác theo vai trò

Các dòng dưới đây là kịch bản thực thi. Tách happy path, lỗi dữ liệu và gián đoạn mạng thành subcase khi thực hiện. Mỗi subcase ghi đúng mốc ảnh ở mục 2 và kết quả đọc lại. Chữ nút dùng theo APK đang cài. Nếu không tìm thấy đường vào, lưu ảnh màn mà người dùng phải bắt đầu tìm và ghi `Gap FE`.

### Khách, đăng nhập và vòng đời phiên

| ID | Màn | Các bước chạm và tiêu chí đọc lại |
| --- | --- | --- |
| AUTH-01 | Splash, Onboarding | Mở app sạch → chụp logo và điều hướng cho từng trang → Back khi đang giữa onboarding → Tiếp/Hoàn tất hoặc Bỏ qua → Login → kill/mở lại. Onboarding đã hoàn tất không lặp. Logo, phân trang, nút cuối đọc được ở màn hẹp. |
| AUTH-02 | Login | Nhập email hỏng → chạm Đăng nhập → thấy lỗi đúng ô; sửa email, dùng mật khẩu sai một lần → thấy lỗi dễ hiểu; bật/tắt hiện mật khẩu trong phiên test nhưng không chụp giá trị; bấm Done trên bàn phím và login hợp lệ. So ba landing PATIENT, DOCTOR, ADMIN. Bấm Back từ shell không lộ Login với phiên đang hoạt động. |
| AUTH-03 | Register, Policy, ProfileSetup | Đăng ký có thiếu trường hoặc chưa đồng ý → xem policy → Back giữ form → tạo tài khoản riêng → qua setup hồ sơ → bỏ trống trường bắt buộc, thử ngày tương lai, chọn ngày và lưu. Mở lại app, dữ liệu vừa nhập còn đúng và đường vào Home hoạt động. |
| AUTH-04 | Forgot password, reset | Mở Quên mật khẩu → nhập email lỗi, email synthetic hợp lệ → kiểm lỗi format, thông báo và nút resend. Ghi thời điểm nhận và hạn OTP theo môi trường. Nếu có mail sink, thử OTP sai/hết hạn, sau đó đặt mật khẩu mới, login thử cũ và mới một lần. Nếu mail không được cấu hình, ghi Blocked cho phần nhận OTP, vẫn chạy phần UI trước đó. |
| AUTH-05 | Google | Mở chooser → hủy → về Login, giữ app ổn định. Thử không mạng và phục hồi. Chạy nhánh thành công bằng tài khoản test đã cấu hình nếu có, kiểm lần đầu và quay lại. Không chụp danh sách tài khoản cá nhân; không có account test thì Blocked cho nhánh thành công. |
| AUTH-06 | Phiên, chuyển role | Mở màn con → đưa app nền → quay lại; mở lại app với phiên còn hạn, rồi dùng fixture phiên hết hạn → xác nhận trạng thái tải lại hoặc về Login. Logout từ từng role → Back → login role khác → kiểm tab, thông báo, context, form và socket không thuộc phiên cũ. |

### PATIENT / USER

| ID | Màn | Các bước chạm và tiêu chí đọc lại |
| --- | --- | --- |
| U01 | Home · lịch theo ngày | Từ Home kiểm gia đình và hồ sơ → mở Hôm nay → Ngày mai → Xem thêm → Thu gọn. Chạm mục thuốc, lịch hẹn, tiêm đã gắn với hồ sơ đúng. Quay lại và đổi hồ sơ. Chụp cả rỗng và nhiều mục; không được dẫn sang hồ sơ khác. |
| U02 | Gia đình · chuyển ngữ cảnh | Tab Gia đình → mở A → chọn người phụ thuộc → Home → mở hồ sơ y tế → quay lại → chuyển B → chọn hồ sơ khác. Mở lại app kiểm lựa chọn hợp lệ hoặc thông báo cần chọn lại. Chụp header danh sách, context chính và tên thành viên dài. |
| U03 | Tạo gia đình, mã và QR | Tạo gia đình tên test, thử thiếu tên trước khi lưu → xem mã/QR trong quản lý → PB vào bằng mã sai rồi mã hợp lệ. Dùng một đối tượng khác kiểm chọn ảnh/giao diện QR và hủy picker. Đổi mã nếu quyền cho phép rồi kiểm mã cũ không dùng được và mã mới vào đúng gia đình. |
| U04 | Lời mời nhận/gửi | PA mời PB, thử email lỗi và mời trùng → PB thấy lời mời, từ chối ở một ca và đồng ý ở ca khác → PA mở thành viên và xem trạng thái. Gửi lời mời riêng rồi thu hồi từ danh sách đã gửi, PB làm mới xác nhận lời mời không dùng được. |
| U05 | Vai trò gia đình | Chủ gia đình mở Quản lý → đổi vai trò người test → đổi tài khoản để quan sát các tác vụ mới → thử chuyển chủ, hủy rồi xác nhận → chủ mới mở Quản lý. Kiểm người cũ mất quyền tương ứng. Với hồ sơ chỉ đọc, kiểm mọi form chăm sóc không có khả năng ghi. |
| U06 | Rời/xóa thành viên | Mở dialog rời hoặc xóa thành viên trên gia đình riêng → Hủy, kiểm vẫn còn → thực hiện với đối tượng đã định → kiểm cả hai phía sau refresh. Thử ca chủ cuối/đối tượng thiếu quyền bằng UI hợp lệ và ghi cách app chặn. Xóa thành viên là thao tác membership. |
| U07 | Hồ sơ phụ thuộc, Hồ sơ y tế | Tạo phụ thuộc tên dài → chọn từ Gia đình → Hồ sơ y tế → kiểm Thông tin, Tăng trưởng, Khẩn cấp, Lịch trình. Sửa tên, ngày sinh và trường y tế tổng hợp → lưu, rời màn, đọc lại. Hủy một lần chỉnh, thử quay lại khi keyboard còn mở. Nếu không có lối xóa hồ sơ phụ thuộc, ghi Gap FE riêng; không dùng xóa tài khoản để thay cho bước đó. |
| U08 | Tăng trưởng | Mở tab và biểu đồ rỗng → thêm bản ghi theo ngày → thử ngày/số sai và trường không bắt buộc → lưu → kiểm điểm mới, ngày, đơn vị và danh sách khi rời rồi mở lại. Kiểm tên/nhãn dài và fixture nhiều hơn một trang. Ghi riêng nếu UI chỉ cho thêm/xem hoặc thiếu tải trang sau. |
| U09 | Tủ thuốc | Gia đình → Tủ thuốc → tạo tủ trong gia đình chưa có → thêm thuốc tên test, số lượng và hạn dùng bằng picker → sửa số lượng → xem lại → xóa một thuốc, hủy trước rồi xác nhận. Kiểm tủ của B không đổi. Link sang lịch thuốc phải giữ đúng hồ sơ; xóa trong tủ không được hiểu là xóa lịch uống. |
| U10 | Lịch thuốc | Mở đúng hồ sơ → tạo lịch có tên, liều, đơn vị và giờ tương lai phù hợp múi giờ → thử số lượng thiếu đơn vị, giờ lỗi và bấm Lưu kép → xác nhận một lịch. Sửa ngày hoặc giờ → trở về danh sách → chấm Đã uống ở bản ghi đang chờ → làm mới kiểm trạng thái. Dùng hai lịch phụ để kiểm Hoàn tất và Xóa có xác nhận. Ghi gap nếu thao tác Bỏ qua không có trong UI. |
| U11 | Tiêm chủng | Thêm mũi chờ → chọn ngày mới từ picker, thử ngày dự kiến quá khứ → lưu → đọc lại danh sách. Mở Đổi lịch, hủy một lần rồi đổi ngày → mở lại xác nhận đúng mũi. Ghi nhận đã tiêm với ngày thực tế, thử ngày tương lai để kiểm lỗi. Kiểm mũi hoàn tất không còn thao tác đang chờ và trang tiếp theo giữ các bản ghi cũ. |
| U12 | Lịch hẹn | Tạo lịch tương lai qua picker ngày/giờ, nhập cơ sở, bác sĩ, ghi chú → lưu và tìm trong Sắp tới. Sửa giờ hoặc địa chỉ → đọc lại. Thử gán thành viên có quyền; xác nhận lịch xuất hiện ở hồ sơ đích. Dùng bản ghi riêng cho Hủy và lưu kết quả/Hoàn tất, kiểm nhãn trạng thái và lịch sử. Đặt fixture lịch gần nhất ngoài trang đầu danh sách tổng hợp để xác nhận khoảng trống API Sắp tới. |
| U13 | Hồ sơ bác sĩ, gửi booking | Tôi → Tư vấn bác sĩ → tạo yêu cầu → mở hồ sơ bác sĩ rồi Back giữ lựa chọn. Chọn hồ sơ phụ thuộc, tạo yêu cầu chat, thử gửi trống và lặp. PATIENT thấy Chờ xác nhận; chưa thể chat. Tạo ca khác cho lịch có giờ hoặc khám trực tiếp theo loại app hỗ trợ; kiểm lời mô tả, địa chỉ và điều kiện xác nhận. |
| U14 | Tin nhắn tư vấn | Từ inbox hoặc thông báo vào đúng booking đã được xử lý; kiểm tên hồ sơ và bác sĩ. Gửi một tin test, DR-A đọc và trả lời; logout/back vào lại, kiểm đúng thứ tự, ngày/giờ, nội dung dài, cũ/mới, trạng thái read-only. Tách ca PATIENT hủy hoặc đọc lại booking đã hoàn tất. |
| U15 | Chat gia đình | A → Chat gia đình → gửi PA, PB nhận → đảo chiều → tải tin cũ, cuộn và kiểm không nhảy vị trí → gửi khi mạng mất rồi khôi phục → quay lại A và mở chat B. B không hiển thị tin hay bản nháp của A. Thử logout khi socket đang hoạt động. |
| U16 | Chat nhóm | Cộng đồng → Hội nhóm → nhóm đã tham gia → Trò chuyện; gửi, nhận từ tài khoản thứ hai. Chụp trước và sau tải tin cũ; gây lỗi tải trang sau, bấm thử lại. Gửi lúc mất mạng rồi kiểm giữ bản nháp, vào lại nhóm và đọc tin gửi trong lúc mất kết nối. Nhấn báo cáo đúng một tin của người khác → xác nhận thông báo thành công → chuyển ADM sang A06. |
| U17 | Hội nhóm, bài viết | Mở Khám phá → xem nhóm chưa tham gia → thử thao tác dành cho thành viên → tham gia nhóm synthetic → tạo bài gắn mã run; tìm trong Bài của tôi và trạng thái chờ duyệt. HOST/Admin thao tác ở ca khác. Sửa sau duyệt theo contract, kiểm kết quả ở feed, sau đó xóa một bài của mình có xác nhận. Không có quyền sửa/xóa bài người khác. |
| U18 | Cẩm nang, tương tác và báo cáo | Vào Cẩm nang → mở chi tiết → kiểm tiêu đề, tác giả, thẻ dài, cuộn nội dung → like rồi bỏ like → thêm bình luận, đọc lại → kiểm trạng thái bình luận rỗng và tải thêm. Ở bài hội nhóm thử báo cáo bài và bình luận theo menu có sẵn, kiểm hàng chờ ADMIN. |
| U19 | Thông báo | Tạo thông báo từ H1/H2/H3 → chụp badge Home → mở danh sách nhiều trang → chọn từng loại có fixture (lời mời, booking/tư vấn, thuốc/lịch, chat/bài nhóm) → kiểm đối tượng và điểm quay lại. Đánh dấu một và tất cả, mở Home lại kiểm badge. Ca notification đã mất quyền hoặc nội dung đã gỡ phải có đường phục hồi dễ hiểu. |
| U20 | Tôi, chính sách và xóa tài khoản | Chỉnh tên/điện thoại/ngày sinh của tài khoản test → Hủy lần đầu → sửa và lưu → xem lại hồ sơ sau đăng nhập lại. Mở chính sách rồi Back. Với UX-DEL thử mở xác nhận xóa, hủy, mật khẩu sai và xác nhận hợp lệ, không chụp thông tin nhập. Sau xóa phải rời phiên và không vào lại được với tài khoản đó. |
| U21 | Cờ AI/OCR | Khi demo giữ hai tính năng tắt, kiểm nút OCR từ lịch thuốc và lối FAQ của Trợ lý sức khỏe nếu đang hiển thị. Không gửi ảnh hay dữ liệu hồ sơ bằng tính năng đã tắt. Kiểm FAQ, thông tin quyền riêng tư và Back hoạt động. Các flow consent và OCR khi bật thuộc bộ riêng. |

### DOCTOR

| ID | Màn | Các bước chạm và tiêu chí đọc lại |
| --- | --- | --- |
| D01 | Home, hàng đợi | Login DR-A → kiểm trang riêng và số yêu cầu → mở Hàng đợi → phân biệt chờ duyệt và phiên đang hoạt động → tải trang sau nếu có. Làm mới sau khi PA gửi mới. Kiểm chữ tên bệnh nhân dài và quy tắc không lộ dữ liệu không được cấp. |
| D02 | Duyệt, giờ hẹn, từ chối | Chọn booking đúng mã từ PA → thử thoát dialog → chấp nhận theo loại yêu cầu → nếu cần ngày/giờ, kiểm picker, ngày quá khứ và sửa → PA làm mới để xem kết quả. Ca từ chối dùng booking khác, thử thiếu lý do rồi lưu lý do. |
| D03 | Tư vấn, restrict, hoàn tất | Mở phòng đúng booking đã duyệt → gửi/đọc lại với PA; hạn chế chat, PA kiểm composer bị khóa; mở lại và gửi; hoàn tất rồi kiểm lịch sử và quyền gửi ở cả hai phía. Xác nhận không còn hành động hợp lệ trên booking terminal. |
| D04 | Mất mạng, quay lại và cách ly | Trong chat đưa app nền hoặc tắt mạng → PA gửi tin → DR bật lại → đọc đúng tin một lần → Back → mở lại → logout. Thử từ thông báo của booking không còn truy cập được bằng hành vi UI bình thường. Ghi phản hồi và không dùng đường gọi API để giả lập quyền. |
| D05 | Nộp eKYC với ứng viên USER | C1 mở Hồ sơ bác sĩ trước khi có role, chọn ảnh test → hủy picker một lần → thử file không hợp lệ → chọn ảnh, nhập thông tin bắt buộc → nộp và mở lại thấy Chờ duyệt. ADM chạy A04. Sau khi duyệt, C1 làm mới phiên/login để kiểm quyền DOCTOR. C2 xem lý do từ chối và nộp lại nếu được phép. |
| D06 | Yêu cầu lập nhóm | DOCTOR mở Cộng đồng → tạo yêu cầu → điền tên/chuyên khoa/mục đích/nội quy theo form → thử thiếu trường và tên trùng → gửi → xem trạng thái Chờ duyệt. ADM chạy A05. DR làm mới, xem đúng lý do hoặc nhóm mới, kiểm lại từ danh sách của mình. |
| D07 | Cẩm nang | Mở Cẩm nang → soạn bài, thử trống và nội dung dài → đăng bài synthetic → PATIENT tìm bài và tương tác. Nếu không có sửa/xóa hoặc chọn ảnh cho thao tác nghiệp vụ cần thiết, đi tới hết đường điều hướng hiện có và ghi gap. Không coi nút gỡ nội dung ADMIN là CRUD của tác giả. |
| D08 | Governance với quyền HOST/MODERATOR | Vào nhóm đã có quyền → mở hàng bài chờ → duyệt một bài và từ chối bài khác có lý do → kiểm feed và Bài của tôi ở PA. Mở Thành viên/Audit → đổi role hoặc xóa đối tượng test khi được cấp → rời nhóm test riêng → đối chiếu phía thành viên. Kiểm HOST cuối và người chỉ là thành viên thường không có quyền tương đương. |

### ADMIN

| ID | Màn | Các bước chạm và tiêu chí đọc lại |
| --- | --- | --- |
| A01 | Dashboard và navigation | Login ADM → chụp các chỉ số và xu hướng → mở từng lối tắt và đủ năm tab → Back hoặc bấm Tổng quan. Sau khi xử lý một hồ sơ bác sĩ, báo cáo và yêu cầu nhóm, đối chiếu hàng việc và số đếm sau refresh. Thử offline rồi phục hồi; số chưa tải không được hiểu là 0. |
| A02 | Users, tìm kiếm, phân trang | Mở Người dùng → tìm theo tên có dấu/email synthetic, thử không có kết quả, xóa ký tự nhanh, tải thêm trang và để phản hồi cũ đến muộn. Vào một card → Back → kiểm filter, vị trí cuộn và không mất object vừa chọn. |
| A03 | Đổi trạng thái/role và audit | Chọn ADM-TARGET → mở tác vụ, kiểm lý do bắt buộc → hủy → chạy thật → đối chiếu trạng thái, actor và lý do trong Lịch sử. Đăng nhập/cố gắng vào lại từ ADM-TARGET để kiểm thực thi quyền. Khôi phục trạng thái được phép qua UI. Kiểm tự chỉnh tài khoản quản trị và các chuyển role không được phép theo rule hiện hành. |
| A04 | Hồ sơ bác sĩ | Mở Bác sĩ → Chờ duyệt → xem ảnh phóng to và đóng → nhập phạm vi, ghi chú, ngày hết hạn. Thử thiếu ngày, ngày quá khứ, không thời hạn thiếu lý do; chạy cả nhánh có hạn và không thời hạn bằng các ứng viên khác nhau. Từ chối hồ sơ khác có lý do; vào Đã duyệt kiểm hồ sơ vừa xử lý. Thu hồi một tài khoản synthetic riêng, chuyển qua phía PATIENT/DOCTOR để kiểm quyền và lịch liên quan theo chính sách đã chọn. |
| A05 | Hội nhóm | Tab Hội nhóm → Chờ duyệt → mở chi tiết đề xuất → xác nhận nhóm, mục đích và người gửi. Duyệt một yêu cầu, từ chối yêu cầu khác với lý do → chuyển Tất cả yêu cầu xem lại người và thời điểm xử lý → Danh sách nhóm mở nhóm vừa duyệt. Tạm khóa rồi mở lại G3 có lý do, kiểm phía USER không gửi được khi khóa và lại thao tác được khi mở. Mở Thành viên/Audit và kiểm quyền. |
| A06 | Báo cáo · Chờ xử lý | Mở Báo cáo → tìm mục U16/U18 đúng mã. Với tin nhắn, bài và bình luận, chụp nội dung và lý do trước xử lý. Mở dialog gỡ rồi Hủy một lần; thực hiện gỡ trên đối tượng riêng. Dùng ca khác bấm Bỏ qua; phía người dùng tải lại, nội dung còn hay mất phải đúng quyết định. |
| A07 | Báo cáo · lịch sử | Chuyển Đã xử lý, Đã bỏ qua → đối chiếu mã báo cáo của A06, trạng thái, lý do và phần nội dung đã gỡ. Lịch sử không hiển thị thao tác gỡ/bỏ qua lần hai. Cuộn/tải thêm, refresh và chuyển tab nhanh để bắt lỗi trộn dữ liệu. |
| A08 | Phiên và quyền quản trị | Rời dialog khi chưa xác nhận → kiểm dữ liệu chưa đổi → đăng xuất từ màn con → Back → login PATIENT rồi DOCTOR → xác nhận thanh tab và nội dung ADMIN biến mất. Mở app khi phiên ADMIN hết hạn, ghi cách tới Login/refresh. |
| A09 | Cẩm nang và monitor | Từ shell ADMIN tìm đường vào Cẩm nang để đăng đúng quyền nếu có. Nếu không có, chụp menu và ghi Gap FE. Với monitor, chụp dashboard nghiệp vụ, trạng thái tải và xu hướng; kiểm tra nút dẫn vận hành nếu có trong scope. Grafana/metrics là kịch bản riêng nếu được đưa vào demo. |

## 5. Tình huống sâu cần chạy lặp

| Mã | Tình huống | Điểm quan sát |
| --- | --- | --- |
| X01 | Bấm Lưu hai lần, Back lúc đang lưu | Chỉ có một thay đổi. Phản hồi tới muộn không ghi vào màn mới. Đọc lại đúng ID và số bản ghi. |
| X02 | Mạng mất trước tải, trước Lưu, trong lúc Lưu, khi cuộn trang hai | Mỗi ca tách riêng. Ghi trạng thái chờ/lỗi/empty, khả năng tiếp tục và bản nháp. Nếu timeout không biết đã lưu hay chưa, đọc lại bằng UI trước khi thử gửi lại. Với chat, ghi riêng tình huống server đã nhận nhưng mất phản hồi. |
| X03 | Tab/nhóm/gia đình/role đổi nhanh | Chặn dữ liệu stale, không giữ draft của ngữ cảnh khác. Kiểm heading, tab selected, back stack và nội dung ở cuối request. |
| X04 | Picker, bàn phím, modal | Hủy native picker, nhập tay sai, nhập đủ, Back trên keyboard rồi Back trên modal, mở form lại. Không ép chọn sai ngày do timezone hoặc hiện dialog sau khi rời màn. |
| X05 | Nội dung dài và danh sách lớn | Tên/email/ghi chú thực tế ở độ dài tối đa theo UI, các mục giống nhau khác ID, load-more/retry, thanh tab 5 mục, card ADMIN và nút cuối ở font lớn. |
| X06 | Quyền thay đổi khi đang mở | Thành viên mất quyền, nhóm bị khóa, phiên bị thu hồi, thông báo trỏ nội dung đã gỡ. Xác nhận sau khi làm mới và kiểm frame giữa lúc chuyển trạng thái. |
| X07 | Lặp giữa hai actor | Gửi trước và trong thời gian mất mạng, nhận ở actor kia, đóng/mở lại phòng, đảo vai gửi. Tin báo cáo xuất hiện đúng đối tượng. Chỉ ghi realtime PASS nếu cả hai phiên cùng hoạt động trong lần chạy đó. |

## 6. Kiểm soát phạm vi CRUD và danh sách màn

CRUD là **tạo, xem, sửa và xóa hoặc trạng thái kết thúc mà sản phẩm cung cấp**. Mỗi ca xóa/hủy/thu hồi phải có ảnh xác nhận và đọc lại. Gỡ bài của ADMIN không thay cho việc tác giả tự xóa. Hủy lịch hẹn hoặc hoàn tất tư vấn là trạng thái giữ lịch sử. Khi thiếu nút mà nghiệp vụ và quyền đã được chốt, ghi Gap FE. Khi backend cũng chưa cung cấp contract, ghi Gap sản phẩm/BE và mở quyết định riêng. Bản ghi bất biến như thông báo, báo cáo, audit không cần thêm nút sửa/xóa để đủ bốn ký tự CRUD.

| Cụm | Screen RN và ca bao phủ |
| --- | --- |
| Khởi động, auth | `SplashScreen`, `OnboardingScreen`, `LoginScreen`, `RegisterScreen`, `ForgotPasswordScreen`, `ProfileSetupScreen`, `PolicyScreen` · AUTH-01–06, U20 |
| Gia đình, tài khoản | `HomeScreen`, `FamilyScreen`, `FamilyManagementScreen`, `ProfileScreen`, `MedicalProfileScreen`, `FamilyChatScreen` · U01–07, U15, U20, D01 |
| Chăm sóc | `GrowthScreen`, `VaccinationScreen`, `AppointmentScreen`, `MedicineCabinetScreen`, `MedicationScreen` · U08–12 |
| Bác sĩ, tư vấn | `DoctorProfileScreen`, `BookingScreen`, `MessagesScreen`, `ConsultationScreen`, `DoctorVerificationScreen` · U13–14, D01–05, A04 |
| Cộng đồng, thông báo | `CommunityScreen`, `CommunityArticlesScreen`, `GroupChatScreen`, `GroupGovernanceScreen`, `GroupRequestScreen`, `NotificationScreen` · U16–19, D06–08, A05–07 |
| Quản trị | `AdminLandingScreen`, `AdminUsersScreen`, `AdminEkycScreen`, `AdminGroupsScreen`, `AdminModerationScreen` · A01–09 |
| Cờ tính năng | `AiChatScreen`, `AiChatConsentScreen`, `OcrScreen` · U21 kiểm trạng thái demo; screen phía sau cờ được ghi Deferred nếu cờ tắt |

## 7. Chẩn đoán lỗi backend từ thao tác UI

1. Ghi giờ theo đồng hồ máy test, mã ca, role, bước chạm và đối tượng synthetic; chụp UI ngay. Nếu lỗi biến mất sau retry, giữ cả hai lần.
2. Ghép log backend local theo cửa sổ thời gian hoặc request ID từ chính thao tác. Khi dùng logcat/quản lý mạng, chỉ lưu phần liên quan và che header, token, OTP, email ngoài fixture và nội dung sức khỏe. Ghi method/path, trạng thái, request ID, thời gian, loại lỗi; không đính kèm payload nhạy cảm. Đối chiếu xem thao tác có tạo request, trả kết quả hay rơi giữa chừng.
3. Đọc lại bằng UI cùng quyền và vai trò phía nhận. Health hoặc truy vấn **chỉ đọc** chỉ dùng để hỗ trợ chẩn đoán sau khi có lỗi. Không sửa fixture ở giữa ca để biến bước hỏng thành đạt.

| Quan sát | Nhãn triage |
| --- | --- |
| Không có request, nút không bấm được, chọn sai route/context | FE tương tác hoặc điều hướng. |
| Request gửi sai ID, trường hoặc scope, BE từ chối đúng rule | FE contract. Nếu contract tài liệu và hành vi mâu thuẫn, ghi chung Contract với bằng chứng. |
| Request hợp lệ nhưng BE trả lỗi ngoài dự kiến hoặc ghi sai trạng thái | BE hoặc dữ liệu. Ghi mã lỗi và request ID; xác minh môi trường và quyền trước. |
| BE trả đúng nhưng UI báo thành công sai, hiện stale hoặc render thiếu | FE state hoặc trình bày. |
| Cáp, emulator, Metro, app launch, mail sink hoặc provider không hoạt động | Môi trường, ghi Blocked cho nhánh bị ảnh hưởng. |

## 8. Thứ tự chạy, mẫu ghi nhận và điều kiện chốt

1. **Chuẩn bị và smoke.** Chốt môi trường, cài APK, xác nhận capture, AUTH-02 mỗi role, U02, D01, A01. Dữ liệu phân trang và actor phụ phải có trước khi vào vòng chính.
2. **Vòng chính.** Chạy PATIENT và H1, ghép H2 với DOCTOR, rồi H3/H4/H5 với ADMIN. Ghi dữ liệu đã tạo để người tiếp theo mở đúng mục. Chạy các ca xóa/thu hồi sau khi chụp đủ hoặc dùng đối tượng dành riêng.
3. **Vòng UI/UX và phục hồi.** Áp X01–X07, chạy matrix nhỏ/font lớn/TalkBack; xem ảnh từng mốc theo mục 2. Triage ngay lỗi lộ dữ liệu, mất dữ liệu, không thể hoàn tất, ứng dụng treo. Sửa và lặp đúng ca lỗi cùng ít nhất một ca liền trước/sau trong cùng hành trình.
4. **Chốt báo cáo.** Lập ma trận trạng thái `Not run`, `Pass`, `Fail`, `Blocked`, `Gap FE/BE`, `Deferred`. Giữ số ca theo role và cấu hình, link ảnh/clip, lỗi còn mở và thao tác nào đã chạy bằng hai phiên thật. Ước lượng cho bộ này là nhiều phiên kiểm tra. Chốt thời lượng sau smoke và tốc độ capture thực tế, ghi giờ theo từng lượt.

Mẫu ghi kết quả cho từng subcase:

```text
Run / APK / backend / thiết bị / viewport-font:
Ca / role / tài khoản synthetic / ngữ cảnh / dữ liệu:
Bước chạm theo thứ tự:
Mong đợi trên màn và sau khi mở lại:
Thực tế / thời gian / số lần bấm hoặc cuộn:
Ảnh trước / lỗi hoặc sau / đọc lại / ở actor khác:
Tác động UX và vùng lỗi:
Request ID / log đã lọc nếu cần:
Trạng thái / mức độ / kết quả chạy lại:
```

- **P0** gồm lộ dữ liệu vai trò khác, tác động nhầm hồ sơ, mất dữ liệu, crash hoặc khóa hẳn đường vào một role. Dừng nghiệm thu hành trình ảnh hưởng.
- **P1** gồm không hoàn tất một CRUD chính, trùng ghi, hiển thị sai trạng thái giữa hai actor, lỗi reconnect làm mất đường tiếp tục, nội dung hoặc CTA bị che ở cấu hình bắt buộc. Hoàn tất sửa và có bằng chứng chạy lại trước khi gọi hành trình đó đạt.
- **P2/P3** gồm ma sát UX có cách đi tiếp và lỗi trình bày nhỏ. Ghi ảnh có vùng lỗi, mức ảnh hưởng và quyết định trước demo.
- **Đạt demo** khi mọi đường trình bày chính chạy trọn bằng app, đọc lại được sau refresh hoặc đổi role và đủ ảnh hiện tại. **Đạt bộ UI E2E** khi tất cả ca bắt buộc đã được chạy, 0 P0/P1 mở, mỗi ca sửa có evidence mới, ca Blocked và Deferred có lý do. Hai mức này dùng để đánh giá build demo và mức bao phủ, không tự suy ra readiness production.
