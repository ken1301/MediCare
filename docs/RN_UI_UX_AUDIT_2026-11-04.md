# MediCare RN — audit UI/UX toàn diện (04/11/2026)

## Kết luận

**Kết luận audit ban đầu: chưa đạt nghiệm thu thiết kế.** Luồng API/E2E chạy được không chứng minh giao diện đã đạt. Ở viewport 350dp và font hệ thống 150%, Home làm vỡ nhãn ngữ cảnh, cắt tên gia đình và dồn nhãn tab thành hai dòng. Các màn form, danh sách và empty state còn thiếu phân cấp, lãng phí diện tích, hoặc không cho biết thông tin cần quyết định. Giữ màu xanh MediCare và màu nghiệp vụ hiện có; sửa cấu trúc thông tin, typography và bố cục thích ứng. Tình trạng sau lượt sửa nằm ở cuối tài liệu.

## Phạm vi và bằng chứng

- Rà toàn bộ **26 màn `*Screen.tsx`** trong `apps/mobile-rn/src/screens/`, `App.tsx`, `BottomTabBar`, `CareContextBanner`, theme tokens, cùng báo cáo E2E và ảnh trong `RN_RUNTIME_EVIDENCE/`.
- Chạy lại APK hiện tại trên emulator Android 1080×2400, density 420, backend Docker local healthy. Chụp Home chuẩn và tái hiện trực tiếp Home → Family → Tủ thuốc → Lịch thuốc ở **875×2000 px (~350dp), font scale 1.5**.
- Dùng ảnh E2E cùng ngày cho các màn doctor/admin và những form khác; một số ảnh cũ có thể khác nội dung sau V45 nhưng vẫn thể hiện bố cục hiện tại. Không khẳng định đã thao tác lại mọi role/màn ở lượt audit này.
- Mã bằng chứng: **L** = nhìn thấy trực tiếp ở emulator lượt này; **A** = ảnh E2E hiện có; **S** = đối chiếu source, cần xác nhận thêm trên thiết bị.
- Ảnh mới: `RN_RUNTIME_EVIDENCE/20261104-audit-current.png`, `20261104-audit-small-home.png`, `20261104-audit-small-family.png`, `20261104-audit-small-cabinet.png`, `20261104-audit-small-medication.png`.

## Findings ưu tiên

| ID | Mức | Bằng chứng | Vấn đề và tác động | Hướng sửa / điều kiện đạt |
|---|---|---|---|---|
| UX-01 | **P0** | L `audit-small-home.png`; `HomeScreen.tsx:214–273` | Thẻ gia đình xếp icon, nhãn, tên, chip thành một hàng. Ở 350dp/150%, nhãn “GIA ĐÌNH ĐANG XEM” vỡ nhiều dòng hẹp; tên thành “Gi…”. Người dùng không nhận diện được gia đình đang thao tác. | Tách ngữ cảnh thành hai hàng thích ứng; dành dòng riêng cho tên gia đình; chip thành viên xuống hàng khi thiếu chỗ; không cắt tên đang chọn trước khi có lối xem đầy đủ. Kiểm 320/350/375dp ở 100/150/200%. |
| UX-02 | **P0** | L `audit-small-home.png`, `audit-small-family.png`; `BottomTabBar.tsx:23–105` | Năm tab giữ chia đều, nhãn hai chữ bị ép xuống hai dòng, chiếm phần lớn chiều cao cuối màn. Tên tab đang chọn khó quét và phần nội dung trên bị giảm. | Thiết kế lại tab bar khi font lớn: giữ nhãn đọc được, tối đa hai dòng có khoảng thở, không cố định vùng nhãn 48dp gây chật; kiểm VoiceOver/TalkBack và vùng chạm ≥48dp. |
| UX-03 | **P1** | A `20261104-full-e2e-admin-approve-dialog.png`; `AdminEkycScreen.tsx:413–648,1084–1100` | Dialog duyệt bác sĩ chứa hai ô nhiều dòng, giải thích dài, picker và checkbox; nút cuối ở mép dưới bị cắt trong khung đầu. Người duyệt phải dò cuộn để hoàn tất hoặc hủy. | Chia thành phần đọc bằng chứng và phần quyết định; giữ hành động Hủy/Duyệt ở footer an toàn bàn phím, cuộn nội dung riêng; báo lỗi cạnh trường và đưa focus tới trường lỗi. Kiểm 320dp/150% và khi bàn phím mở. |
| UX-04 | **P1** | L `audit-small-medication.png`; S `CareContextBanner.tsx:24–54`, lời gọi ở Medication/Appointment/Growth/MedicalProfile/Vaccination | Banner chỉ hiện người được chăm sóc, không hiện gia đình; trong tài khoản có nhiều gia đình, người dùng thiếu ngữ cảnh kép khi ghi dữ liệu sức khỏe. `BookingScreen` đã truyền `familyName`, các màn còn lại chưa. | Truyền tên gia đình hiện hành cho mọi màn nghiệp vụ và hiển thị “Gia đình X · đang chăm sóc Y”; nếu không có family, nói rõ phạm vi hồ sơ cá nhân. Đổi family rồi kiểm lại từng màn. |
| UX-05 | **P1** | L `audit-current.png`; A `20261104-post-v45-doctor-home.png`; S `HomeScreen.tsx:295–408,497–575` | Khi không có lịch hôm nay, khối xanh thống trị nửa màn với số 0 và thông điệp lặp lại; không có hành động có ích theo tình huống. Home bác sĩ cũng dùng hero lớn cho 1 yêu cầu. | Thu gọn empty state thành một dòng/tile; ưu tiên hành động kế tiếp (tạo lịch, xem lịch sắp tới, mở yêu cầu chờ). Chỉ dùng hero lớn khi có việc khẩn/cần xử lý. |
| UX-06 | **P1** | A `20261104-post-v45-family-messages-fixed.png`; S `MessagesScreen.tsx:207–303` | Các thẻ tư vấn lặp tên bác sĩ và status, nhưng không hiển thị thời điểm/yêu cầu chủ đề; khó phân biệt nhiều phiên của cùng bác sĩ. Context gia đình/hồ sơ mới được thêm nhưng chưa đủ để quét danh sách. | Mỗi item: người được tư vấn, bác sĩ, thời điểm, chủ đề ngắn, trạng thái; ưu tiên status nhỏ, sắp xếp rõ “cần phản hồi/đang diễn ra/đã xong”. Kiểm tên dài ở 350dp/150%. |
| UX-07 | **P1** | A `20261104-024316-e2e-42-appointment-create-large.png`, `...46-vaccination-create-large.png`; S Appointment/Vaccination/PickerShortcut | Form cho cùng ngày/giờ bằng nút picker lớn **và** ô nhập gần nhau; tại 150% chiếm gần trọn một màn trước khi tới trường chính. Người dùng dễ tưởng phải nhập hai lần. | Một trường có giá trị + icon mở native picker, kèm tùy chọn nhập tay tách biệt nếu cần; nhãn, định dạng, lỗi thuộc cùng một field. Hiển thị các trường bắt buộc và CTA trong nhịp cuộn hợp lý. |
| UX-08 | **P1** | L `audit-small-family.png`; A `20261104-full-e2e-patient-family-final.png`; S `FamilyScreen.tsx` | Card gia đình phình to khi chữ lớn; nhóm thành viên và danh sách bắt đầu thấp, mô tả dài sát mép. Ảnh chuẩn có card báo 2 thành viên nhưng tiêu đề bên dưới “4 người”, chưa rõ danh sách theo gia đình hay toàn bộ tài khoản. | Nêu scope rõ ở tiêu đề; card 1–2 hàng gọn, trạng thái selected dễ nhận ra mà không cần chiếm quá nhiều diện tích; mô tả thành viên tóm tắt, chi tiết mở riêng. Đối chiếu số đếm theo family. |
| UX-09 | **P1** | L `audit-small-medication.png`; A `20261104-full-e2e-patient-community-final.png`; S Medication/Community | Empty state là thẻ rất lớn rồi phần còn lại trống. Thông điệp mô tả tình trạng nhưng chỉ Medication có CTA; Community không gợi được bước kế tiếp. | Empty state nhỏ, bám đầu vùng nội dung; có một CTA đúng quyền/role; đưa giá trị mẫu/hướng dẫn ngắn khi cần, không dựng khoảng trắng như một màn hoàn chỉnh. |
| UX-10 | **P1** | S `App.tsx:67–68`; A `20261104-021652-e2e-07-profile-dark-large.png` | `getColors('light')` cố định; khi Android dark mode, app vẫn là light. Đây là giới hạn thiết kế hiện tại, ảnh hưởng cảm giác nhất quán và tương phản system UI. | Hoặc hỗ trợ dark đầy đủ rồi đo contrast, hoặc định nghĩa rõ light-only và đồng bộ status/navigation bars theo light. Không coi dark là đã nghiệm thu. |
| UX-11 | **P2** | A `20261104-full-e2e-admin-home.png`; S `AdminLandingScreen.tsx:138–151` | Landing ADMIN căn giữa theo chiều dọc, tạo khoảng trống lớn phía trên, thiếu số hồ sơ/báo cáo đang chờ. | Đưa tiêu đề và hàng đợi cần xử lý lên đầu, thêm count và “cập nhật gần nhất”; đăng xuất giữ thứ bậc thấp. |
| UX-12 | **P2** | A `20261104-024353-e2e-46-vaccination-create-large.png`; S forms | Form dùng heading lớn, input cao, nhiều nhãn đồng cấp; nội dung quyết định và CTA phải cuộn xa. | Chuẩn hóa form density: tiêu đề gọn, nhãn 14–16sp, control hợp lý, chỉ mở rộng ô đa dòng; CTA rõ và không đè bàn phím. |
| UX-13 | **P2** | S `MessagesScreen.tsx:79–119`; A `20261104-024420-e2e-49-messages-ai-disabled-large.png` | AI Care đã tắt nhưng vẫn chiếm một nửa thanh tab; mở vào mới biết không dùng được. | Ẩn tab khi feature flag tắt hoặc hiển thị trạng thái “Sắp có” ngay tại vị trí có ý nghĩa, dành thanh này cho nội dung đang dùng. |
| UX-14 | **P2** | A `20261104-024325-e2e-43-appointment-date-picker-large.png`; báo cáo UAT | Native date picker dùng locale `en_US` trong app tiếng Việt. | Cấu hình locale thiết bị/app khi demo, kiểm định dạng ngày nhất quán trên form, picker và item lưu. |
| UX-15 | **P2** | L `audit-small-home.png`; S `HomeScreen.tsx:633–659` | Ba quick tile vẫn bị ép cùng hàng; ở 150% “Lịch thuốc”, “Tiêm chủng” chia dòng mạnh, nhìn như ba nút có độ ưu tiên bằng nhau dù tác vụ khác nhau. | Ở bề rộng hẹp/font lớn chuyển thành hàng 2+1 hoặc danh sách ngang có title/subtitle; giữ màu nghiệp vụ nhưng ưu tiên thông tin/hành động. |

## Ma trận toàn bộ màn

| Nhóm | Màn trong source | Nhận định / bước kiểm tra tiếp |
|---|---|---|
| Bắt đầu & auth | Splash, Onboarding, Login, Register, ForgotPassword, ProfileSetup | Login đã có ảnh 320dp/150% và bản chuẩn; rà lại keyboard, lỗi inline, password manager, Google offline, bước onboarding và chọn ngày sinh. Source audit chưa phát hiện lỗi mới có bằng chứng đủ mạnh ở các màn chưa chụp lượt này. |
| Tab chính PATIENT/USER | Home, Family, Community, Messages, Profile | **UX-01/02/05/06/08/09/13/15**. Ảnh trực tiếp Home/Family và ảnh E2E các tab. Profile đang đưa dịch vụ xuống gần dưới tab bar; cần xem nội dung sau scroll với thông tin dài. |
| Gia đình & sức khỏe | FamilyChat, Medication, Appointment, Vaccination, Growth, MedicalProfile, Notification | **UX-04/07/09/12/14**; Growth/MedicalProfile đã có ảnh 375dp/150%. Kiểm thêm form có dữ liệu dài, lỗi nhiều trường, bàn phím, trạng thái read-only, danh sách 120 thông báo, và đổi family trong khi ở màn con. |
| Cộng đồng | Community, GroupChat | Community empty state yếu (**UX-09**); post/host moderation mới sửa ở E2E, cần recheck trực tiếp sau thay đổi source cuối cùng, tên nhóm dài, bàn phím chat và ảnh lỗi. |
| Tư vấn bác sĩ | Booking, Consultation, DoctorVerification | Home bác sĩ và booking có ảnh E2E; **UX-05/06**. Booking nên có thời điểm, người được tư vấn, lý do, status rõ ngay trong hàng đợi; cần kiểm thao tác xem hồ sơ → chấp nhận → chat ở 350dp/150%. |
| Quản trị | AdminLanding, AdminModeration, AdminEkyc | **UX-03/11**. Màn phê duyệt đang cần cuộn dài; kiểm thêm xử lý từ chối/thu hồi, preview tài liệu, trạng thái loading/error khi bàn phím mở. |
| Tính năng tạm tắt | Ocr | AI/OCR đang deferred; chỉ rà điểm vào và trạng thái disabled, không đánh giá output OCR. |

### Danh mục kiểm tra từng màn (26/26 source)

| Màn | Bằng chứng hiện có | Kết quả audit / việc còn phải xác nhận |
|---|---|---|
| Splash | S | Kiểm chuyển tiếp, first paint, logo trên màn nhỏ; chưa có finding trực tiếp. |
| Onboarding | S | Kiểm mật độ chữ, nút tiến/lùi, hoàn tất rồi Back; cần quay flow. |
| Login | A ảnh `015033-login-ready-after-metro` và ma trận responsive cũ | Bố cục chuẩn dễ đọc; kiểm lại lỗi inline/keyboard và font 200% sau khi type ramp thống nhất. |
| Register | S | Cần kiểm form dài, lỗi nhiều field, bàn phím và lối về Login. |
| ForgotPassword | S | Cần kiểm xác nhận gửi mail và trạng thái không lộ tài khoản, keyboard. |
| ProfileSetup | S | Cần kiểm ngày sinh picker, bước bắt buộc, nội dung dài và quay lại. |
| Home | **L** ảnh audit chuẩn/nhỏ | **UX-01/05/15**, ngữ cảnh gia đình đổ vỡ ở 350dp/150%. |
| Family | **L** ảnh audit nhỏ; A ảnh family chuẩn | **UX-08**, card phình, count/scope chưa rõ; tab phụ làm tăng chiều cao. |
| Community | A ảnh patient-community-final và moderation | **UX-09**, empty state thiếu hướng đi; cần kiểm post dài/ảnh/host queue live. |
| Messages | A ảnh post-v45-family-messages-fixed và font lớn | **UX-06/13**, item thiếu thời gian/chủ đề; AI tab tắt vẫn chiếm chỗ. |
| Profile | A ảnh patient-profile-post-api | Thông tin cá nhân ổn ở bản chuẩn nhưng các dịch vụ nằm thấp; kiểm scroll/giá trị dài/read-only. |
| FamilyChat | A ảnh `024440-e2e-51-family-chat-a-large` | Kết nối/empty đã được E2E; cần kiểm bàn phím, tin dài, mất mạng và thứ tự focus. |
| Medication | **L** ảnh audit-small-medication; A form thuốc | **UX-04/09/12**, banner thiếu gia đình và empty state chiếm chỗ. |
| Appointment | A ảnh `024316-e2e-42-appointment-create-large` | **UX-04/07/12/14**, picker + nhập tay lặp trên form. |
| Vaccination | A ảnh `024353-e2e-46-vaccination-create-large` | **UX-04/07/12**, ngày dự kiến chiếm hai control; form dày. |
| Growth | A ảnh `022412`/`023554` và source | **UX-04/12**, validation scroll đã sửa; kiểm chart/dữ liệu dài và unit. |
| MedicalProfile | A ảnh `022412-e2e-12-medical-profile-fixed-large` | **UX-04/12**, tab đã sửa nhưng form nhiều field và density lớn; cần kiểm read-only và cảnh báo khẩn. |
| Notification | A ảnh danh sách 120 item và font lớn | Pagination hoạt động; cần kiểm phân biệt đã đọc/chưa đọc, long title, grouping theo thời gian, route khi target không còn. |
| Booking | A ảnh doctor-booking-screen và E2E patient | Context đã có familyName; item doctor queue cần thêm thời điểm/lý do/trạng thái ở tầng đầu. |
| Consultation | A ảnh patient readback, doctor send | Context sau V45 đã bổ sung; cần kiểm composer khi keyboard, tin dài, reconnect và kết thúc phiên. |
| DoctorVerification | S + ảnh eKYC liên quan | Cần kiểm upload hai mặt giấy tờ, preview, retry, lỗi file, text dài và trạng thái pending/revoked. |
| AdminLanding | A ảnh full-e2e-admin-home | **UX-11**, khoảng trống đầu màn và thiếu số việc chờ. |
| AdminModeration | A ảnh full-e2e-admin-moderation | Cần kiểm lý do report dài, danh sách nhiều item, từ chối/duyệt và xác nhận sau thao tác. |
| AdminEkyc | A ảnh full-e2e-admin-approve-dialog | **UX-03**, CTA ở cuối dialog dài; kiểm lại keyboard/scroll/preview và các trạng thái. |
| GroupChat | A ảnh notification → group chat, host moderation | Empty/reconnect đã có bằng chứng; cần kiểm chat nhiều tin, attachment, keyboard và role. |
| Ocr | S | Tính năng đang tắt theo quyết định owner; chỉ kiểm điểm vào không mở luồng chưa hoàn thiện. |

## Thứ tự sửa và nghiệm thu

1. **Chặn lỗi layout:** UX-01/02/03/04. Tạo cùng một ma trận 320/350/375dp × font 100/150/200% cho Home, Family, mọi banner ngữ cảnh và dialog ADMIN; yêu cầu không cắt tên family/profile, không mất CTA, không có nhãn bị vỡ từng chữ.
2. **Sửa kiến trúc thông tin:** UX-05/06/08/09/13/15. Trên mỗi màn, người dùng phải hiểu “đang ở đâu, đang chăm sóc ai, việc tiếp theo là gì” trong một lượt nhìn; item danh sách phân biệt được khi cùng bác sĩ/nhiều family.
3. **Chuẩn hóa form:** UX-07/12/14. Một field ngày/giờ một nguồn sự thật, picker là cách nhập chính; lỗi gần field, CTA luôn truy cập được khi bàn phím mở.
4. **Chốt visual system:** xanh MediCare, màu thuốc/lịch/tiêm giữ vai trò semantic; định nghĩa type ramp, spacing, chiều cao control, radius, border/elevation, empty/loading/error state. So ảnh ngang hàng giữa PATIENT/DOCTOR/ADMIN.
5. **Lượt nghiệm thu cuối:** quay flow thực tế từng role và xem lại video; chuẩn + 350dp/150% + 320dp/200% + landscape; light/dark theo quyết định hỗ trợ; TalkBack, keyboard, nội dung dài/rỗng/lỗi. Không chốt bằng Jest, lint hoặc một ảnh chuẩn.

## Giới hạn kết luận

Lượt audit này không đo frame rate, contrast số học, mọi tap target, iOS hoặc toàn bộ flow admin/doctor live. Các mục có nhãn **S** là rủi ro cần xác nhận trong lượt sửa; không được ghi là đã tái hiện trực tiếp. Ảnh E2E cũ và source giúp bao phủ 26 màn, nhưng nghiệm thu thiết kế chỉ đạt khi từng màn được chạy lại trên emulator/thiết bị theo ma trận trên.

## Lượt sửa theo audit — 04/11/2026

**Trạng thái:** 15/15 finding gốc và 3 lỗi phát hiện thêm khi kiểm tra live đã có sửa source. Đây là trạng thái triển khai, **chưa phải** nghiệm thu UI đầy đủ trên thiết bị. Đã kiểm tra Android emulator ở 350dp/150% và một số đường đi ở 320dp/200%; iOS, TalkBack, landscape và toàn bộ ma trận role vẫn cần kiểm tra riêng. AI/OCR tiếp tục tắt theo phạm vi demo.

| ID | Sửa đã triển khai | Bằng chứng sau sửa | Trạng thái nghiệm thu |
|---|---|---|---|
| UX-01 | Tách tên gia đình và số thành viên thành các dòng rõ, giữ đủ tên. | `20261104-audit-fix-home-v2.png`, `...audit-fix-home-320-200-v2.png` | Android live 350/150, 320/200 |
| UX-02 | Nhãn tab ngắn khi font lớn, một dòng, tên đầy đủ qua accessibility label. | Hai ảnh Home trên và ảnh Family 320/200 | Android live; TalkBack chưa đo |
| UX-03 | Dialog duyệt có vùng nội dung cuộn, footer cố định, focus trường lỗi; hàng nút card tự xuống dòng. | `...audit-admin-ekyc-bottom-320-200-v4.png`, `...audit-admin-ekyc-invalid-320-200.png`; test `AdminEkycScreen` | Android live 320/200 với bàn phím; chưa kiểm toàn bộ tổ hợp trường |
| UX-04 | Lấy tên family hiện hành trong `App.tsx`, truyền cho các màn sức khỏe; phạm vi cá nhân có nhãn riêng. | `...audit-fix-medication-context-320-200.png`, `...audit-vaccination-family-context.png`; test `BookingContext` | Medication và Vaccination live; các màn khác source/test |
| UX-05 | Home giảm khối lịch trống và đưa hành động tiếp theo lên trước; nhánh DOCTOR gọn hơn, không lặp số yêu cầu. | Hai ảnh Home sau sửa, `...audit-doctor-home-350-150.png` | PATIENT và DOCTOR Android live |
| UX-06 | Item tư vấn hiển thị bác sĩ, hồ sơ, family, thời điểm và chủ đề khi có dữ liệu; status không bị ép vào cột hẹp; font lớn bỏ avatar trang trí và dùng ngày/giờ ngắn. | `...audit-patient-postfix-messages-v2.png`, `...audit-patient-messages-350-150-v3.png`, `ParityScreens.test.tsx` | Android live 350/150 với nhiều phiên; cần kiểm tên/chủ đề dài hơn |
| UX-07 | Trường ngày/giờ gộp giá trị nhập và nút mở picker; không còn hai field cạnh tranh. | `...audit-appointment-form-350-150.png`, `...audit-vaccination-form-bottom-320-200.png`, `PickerShortcut.test.tsx` | Appointment và Vaccination Android live |
| UX-08 | Thu card gia đình, ghi rõ tài khoản và người được chăm sóc; tab phụ ngắn. | `...audit-fix-family-320-200-v2.png` | Android live 320/200 |
| UX-09 | Thu empty state Medication/Community, thêm CTA theo quyền. | Ảnh Medication sau sửa, `...audit-patient-community-350-150.png`, `ParityScreens.test.tsx` | Medication và Community Android live |
| UX-10 | Chốt light-only: Android theme/status/navigation bar và iOS interface style theo light. | `...audit-light-only-system-dark-home.png` | Android live với system dark; iOS chưa chạy |
| UX-11 | ADMIN lên đầu màn, có số việc chờ, thời điểm cập nhật và nút làm mới. | `...audit-admin-final-320-200.png` | Android live 320/200 |
| UX-12 | Rút chiều cao tiêu đề, nhãn và trường form ở Appointment/Vaccination. | Ảnh Appointment 350/150, `...audit-vaccination-form-350-150.png`, `...audit-vaccination-form-bottom-320-200.png`, test `P1Screens` | Appointment và Vaccination Android live; CTA form truy cập được khi cuộn |
| UX-13 | Ẩn tab AI Care khi tính năng tắt. | `...audit-patient-postfix-messages-v2.png`, `ParityScreens.test.tsx` | Android live |
| UX-14 | Android native picker nhận locale `vi-VN`; iOS picker có locale `vi-VN`. | `...audit-date-picker-vi-v2.png` | Android live; iOS chưa chạy |
| UX-15 | Quick actions Home chuyển thành hàng dọc khi màn hẹp/font lớn. | Hai ảnh Home sau sửa | Android live 350/150, 320/200 |

Các tên ảnh ở bảng nằm trong `RN_RUNTIME_EVIDENCE/` (thư mục ảnh kiểm thử local, không đưa vào Git). Android debug APK đã cài và mở trên emulator. Hồ sơ bác sĩ tổng hợp dùng để kiểm tra hàng chờ (ID 3) đã được **REJECTED** sau lượt test, không được duyệt thành bác sĩ.

### Kết quả kiểm tra kỹ thuật

- RN: **37/37 Jest suites, 155/155 tests**; `tsc --noEmit` và ESLint đạt; Android `installDebug` đạt sau sửa locale native. `git diff --check` không phát hiện lỗi whitespace.
- Kiểm tra thực tế: Home, Family, Medication context, Appointment picker, light-only trên Android dark, ADMIN landing, danh sách eKYC, dialog với bàn phím, Community, Messages, Vaccination và Home DOCTOR ở các cỡ nêu trên. Lượt PATIENT sau commit đầu phát hiện status ở Messages bị ép cột; đã sửa và chụp lại 350dp/150%.
- Chưa kết luận nghiệm thu toàn app: còn iOS, TalkBack, landscape và từng màn ở đủ 320/350/375dp × 100/150/200%. Không suy từ test source sang chất lượng hình ảnh trên những màn chưa chụp.

### Điều chỉnh kết luận audit gốc

- UX-02: `minHeight` của nhãn tab là kích thước tối thiểu, không phải chiều cao cố định; lỗi thực tế là nhãn và vùng tab bị ép khi font lớn.
- UX-08: “2 thành viên” và “4 người” trong ảnh cũ có thể là hai phạm vi khác nhau; chưa chứng minh có lỗi đếm. Sửa nhãn phạm vi để tránh hiểu nhầm.
- UX-14: ảnh trước sửa chứng minh picker hiện tiếng Anh, nhưng không đủ căn cứ khẳng định locale chính xác là `en_US`.

### Phát hiện thêm khi nghiệm thu live

| ID | Phát hiện | Sửa và bằng chứng |
|---|---|---|
| UX-16 | Nút Đăng xuất ở Profile có accessibility text đầy đủ nhưng hình ảnh chỉ vẽ “Đăng” vì chữ bị co. | Tăng cỡ chữ/dòng và giữ một dòng; `...audit-profile-bottom-v2.png` trước sửa, `...audit-profile-logout-v3.png` sau sửa. Android live. |
| UX-17 | Khi chưa chọn family, Home tự hiển thị family đầu tiên như “đang xem”, còn màn Tiêm chủng ghi “Hồ sơ cá nhân”. Điều này khiến người dùng hiểu sai phạm vi dữ liệu. | Home hiển thị “Hồ sơ cá nhân · Chọn gia đình” cho tới khi có lựa chọn thật, và dashboard không tự lọc theo family đầu tiên. Sau khi mở Family, lựa chọn được lưu và Home/Vaccination cùng hiện “Gia đình A”. Ảnh `...audit-home-personal-context.png`, `...audit-home-family-context-v2.png`, `...audit-vaccination-family-context.png`; test `P0Screens`. |
| UX-18 | Hàng đợi DOCTOR hiển thị mã `ACTIVE` bằng tiếng Anh, lặp specialty của bác sĩ dưới tên bệnh nhân và thiếu thời điểm để phân biệt yêu cầu. | Dịch trạng thái, hiển thị hồ sơ/family/giờ mong muốn hoặc ngày gửi, bỏ specialty của chính bác sĩ; nút hành động có vùng chạm tối thiểu 48dp và tự xuống dòng khi thiếu chỗ. Ảnh `...audit-doctor-booking-350-150.png` trước sửa, `...audit-doctor-booking-350-150-v2.png` và `...audit-doctor-booking-actions-350-150-v2.png` sau sửa; test `BookingContext`. |

Ở 320dp/200%, màn Tiêm chủng đã rút mô tả đầu trang và bỏ icon trang trí trong banner; tên family/profile vẫn hiện đủ, nút thêm lịch và footer form đều truy cập được sau cuộn. Bằng chứng: `...audit-vaccination-320-200-v2.png` và `...audit-vaccination-form-bottom-320-200.png`. Backend/API parity với Android cũ là task riêng, không nằm trong audit hình ảnh này.
