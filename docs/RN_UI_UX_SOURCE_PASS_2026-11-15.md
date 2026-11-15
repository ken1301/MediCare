# MediCare RN — lượt tối ưu UI/UX theo bản Kotlin (15/11/2026)

## Phạm vi

Đối chiếu luồng RN với bản Kotlin legacy và ảnh kiểm thử local trong `RN_V2_BASELINE/`, `RN_RUNTIME_EVIDENCE/`; giữ màu xanh MediCare, font và key visual hiện tại. Lượt này sửa source cho 31 màn RN cùng các thành phần context/header/tab. Không mở lại AI/OCR. `AppointmentScreen`, `VaccinationScreen`, `PolicyScreen` giữ cách trình bày đã kiểm ở lượt trước; các màn AI/OCR được quản lý ở phase riêng.

## Thay đổi

| Nhóm | Điều chỉnh |
| --- | --- |
| Home và chăm sóc gia đình | Thẻ tác vụ gọn hơn, nhận diện thuốc/lịch/tiêm bằng màu nghiệp vụ; hiển thị gia đình đang chọn ngay cả khi chưa chọn hồ sơ chăm sóc; làm rõ tủ thuốc gia đình và lịch thuốc theo hồ sơ. |
| Hồ sơ và biểu mẫu | Gộp nút mở native date picker vào trường ngày ở hồ sơ, tăng trưởng, lịch thuốc và quản lý gia đình; vẫn cho nhập tay, giữ định dạng ngày của từng API. Làm rõ nhãn, lỗi và thứ tự thao tác. |
| Đặt lịch và bác sĩ | Trạng thái lịch có màu theo ý nghĩa; hồ sơ bác sĩ, yêu cầu nhóm và quản trị nhóm giảm khung rỗng, giữ vùng chạm và thông tin cần quyết định. |
| Cộng đồng | Cẩm nang có phần xem trước/chi tiết và đường phục hồi khi rỗng hoặc lỗi; tiêu đề dài và thẻ tag xuống dòng; tác vụ bài viết không tràn hàng. |
| Chat và thông báo | Gom bong bóng liên tiếp cùng người gửi trong 5 phút; mỗi tin còn thời gian đầy đủ trong nhãn cho trình đọc màn hình; composer, hàng hội thoại và thông báo co giãn tốt hơn. Giữ nguyên nhãn truy cập ổn định của các luồng đã có. |
| ADMIN | Đưa hàng việc cần xử lý lên trước biểu đồ; báo cáo có tổng số, tải thêm và nội dung mở rộng; header, tab và card dài có vùng chạm và ngắt dòng phù hợp. Dùng đúng mô tả “rà soát hồ sơ bác sĩ” theo quy trình duyệt tài liệu nội bộ. |
| Đăng nhập | Thứ tự focus bàn phím, thông báo lỗi, CTA và nội dung onboarding/khôi phục mật khẩu gọn và rõ hơn. |

## Kiểm tra đã chạy

- `npx tsc --noEmit --pretty false`: đạt.
- `npx eslint src/screens src/components src/ui`: đạt, không warning.
- `npx jest --runInBand --silent`: 51/51 suites, 214/214 tests đạt. Ba test nhãn truy cập thất bại sau chỉnh chat/thông báo đã được sửa và chạy lại toàn bộ.
- `git diff --check`: đạt; Git chỉ cảnh báo chuyển LF/CRLF của working copy.

## Chưa nghiệm thu trực quan bản mới

ADB hiện không liệt kê thiết bị và Docker Desktop không có Linux engine pipe. Lượt khởi động emulator trước đó dừng ở QEMU/`crashpad_handler.exe`; vì vậy chưa có ảnh **sau** các thay đổi này, chưa có E2E ba vai trò hoặc đối chiếu pixel trên bản mới. Ảnh và báo cáo `RN_EMULATOR_VISUAL_AUDIT_2026-11-05.md` là baseline trước lượt sửa, không phải bằng chứng nghiệm thu hiện tại.

Khi runtime hoạt động trở lại, chạy ma trận trong `RN_E2E_VISUAL_AUTOMATION_PLAN.md` theo từng màn PATIENT, DOCTOR, ADMIN: 320/375/411dp, font 1.0/1.5, trạng thái rỗng/lỗi/dữ liệu dài, form với bàn phím, thao tác thành công/thất bại. Chụp lại bằng `scripts/Capture-RnDeviceEvidence.ps1` và sửa mọi tràn viền/khung phát hiện trước khi đánh dấu nghiệm thu UI/UX đầy đủ.

Không đưa ảnh synthetic, file môi trường hoặc font asset chưa theo dõi vào commit của lượt này.
