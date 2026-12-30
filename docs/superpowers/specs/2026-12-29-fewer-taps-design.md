# Ít chạm hơn: rút gọn thao tác toàn app

Ngày: 29/12/2026. Trạng thái: **chờ Kiệt duyệt**, chưa code. Mockup: https://claude.ai/artifact/PN2oYGAczX358uPhkaHkiR

## 1. Mục đích

Kiệt (29/12): trải nghiệm phải mượt, không rườm rà nhiều bước, "vì bất tiện là user còn chẳng dùng app". Kiệt chọn hướng C: rà toàn app, gồm cả 5 mục của hướng A.

Đo bằng số lần chạm từ Trang chủ tới khi xong việc, không tính thao tác trong camera hoặc trình chọn ảnh:

| Việc | Hiện nay | Sau khi sửa |
| --- | --- | --- |
| Đánh dấu một liều đã uống | 2 chạm, sang màn khác | 1 chạm tại Trang chủ |
| Quét đơn và lưu | 6 chạm | 3 chạm, cộng 1 cho mỗi thuốc khớp dị ứng |
| Gửi tái khám sau khi quét | chọn giờ, gửi, giữa một form dài | chọn giờ, gửi |
| Đặt khám với bác sĩ cũ | 6 chạm và phải gõ lý do | 5 chạm, không phải gõ |
| Đăng ký rồi vào app | nhập email và mật khẩu hai lần | một lần |

Số bước trên lấy từ emulator (USER, DOCTOR, ADMIN) và code tại `a225e8f8`.

## 2. Phạm vi

**Làm**

1. **Trang chủ**
   - Hai nút chính: Quét đơn thuốc, Đặt khám. Khi OCR tắt hoặc hồ sơ chỉ xem thì không có nút quét.
   - Mỗi liều có ô vuông để đánh dấu. Liều vừa đánh dấu ở lại danh sách, kèm thanh "Hoàn tác". Liều quá giờ ghi "Trễ giờ".
   - Dòng thuốc hiện cả liều ("1 gói").
2. **Quét đơn**
   - Rà thuốc và đối chiếu nằm chung một màn. App tự đối chiếu sau khi đọc ảnh và sau mỗi lần đóng phần sửa.
   - Mỗi thuốc là một thẻ gọn: tên, liều, số lần, số ngày, kết quả đối chiếu. "Sửa" mở đủ các mục.
   - Thẻ tự mở nếu còn lỗi hoặc có mục "Kiểm tra lại".
   - Chữ đọc được, tách lại và phân tích bằng AI nằm sau "Đọc chưa đúng?". Phần này tự mở khi không nhận ra thuốc nào.
   - Khi cờ agent tắt: vẫn dùng thẻ gọn, không có kết quả đối chiếu, lưu theo đường cũ.
3. **Tái khám:** hiện bác sĩ, hình thức, ngày trên một dòng cùng nút "Thay đổi". Lời nhắn nằm sau nút đó. Đơn không ghi rõ ngày thì ô ngày mở sẵn.
4. **Lịch uống thuốc**
   - Gom liều theo buổi, mỗi liều một dòng có ô vuông. "Đánh dấu cả buổi đã uống" chỉ hiện khi buổi đó đã tới giờ và còn từ 2 liều.
   - Hai nút Quét đơn và Nhập tay ở đầu màn.
   - Form nhập tay hiện tên, liều, số lần; phần còn lại sau "Thêm chi tiết".
5. **Đặt khám:** chọn sẵn bác sĩ của lần khám gần nhất cho đúng hồ sơ đó. Có gợi ý lý do để chạm, chữ gợi ý được điền vào ô lý do và sửa được. Ngày hiện "Khác" thay cho dải cuộn dài.
6. **Tab Tư vấn (người dùng):** đổi nhãn "Khám bệnh" thành "Tư vấn". Ca đã kết thúc thu còn một dòng.
7. **Đăng ký:** dùng luôn phiên máy chủ đã trả về, vào thẳng bước tạo hồ sơ.
8. **Bác sĩ, Lịch làm việc:** ca đã qua giờ mà chưa hoàn tất nằm ở mục "Cần hoàn tất" trên cùng. Ca đã xử lý thu còn một dòng, chạm để mở.

**Không làm:** đổi bộ màu hoặc font; đổi cấu trúc 5 tab; bỏ hộp thoại xác nhận khi xóa hoặc hủy; bỏ bước đồng ý trước khi dùng AI; màn admin (đã gọn, mỗi việc 1 chạm); cộng đồng, tiêm chủng, tăng trưởng (chưa thấy bước thừa đáng kể).

## 3. Không được phá

- Thuốc khớp dị ứng vẫn phải tick xác nhận. Lưu thuốc và gửi yêu cầu khám vẫn cần người dùng bấm.
- Khi đang đối chiếu, nút Lưu khóa. Không đối chiếu được thì báo rõ và có "Thử lại", không coi là ổn.
- Không câu nào nói một thuốc là an toàn.
- Mất trả lời rồi mở lại app: không lưu trùng, không báo nhầm bản sửa đã lưu. Giữ các test của PR 17 và PR 18.
- "Đã uống" chỉ cho người có quyền sửa hồ sơ. Đổi người chăm sóc giữa chừng thì không ghi nhầm hồ sơ.
- Vùng chạm từ 48dp, trạng thái có chữ, dùng được ở chữ 200%.

## 4. Cách làm

**Các cách đã cân nhắc**

- **A. Chỉ thêm lối tắt**, giữ nguyên màn cũ: nhanh, nhưng màn rà thuốc vẫn dài.
- **B. Rút gọn từng luồng trên màn hiện có** (chọn): giữ API, bản nháp và test an toàn; chia được thành nhiều PR nhỏ.
- **C. Thiết kế lại điều hướng:** thay đổi lớn, người dùng phải học lại, rủi ro cao.

**Backend:** không migration. Một thay đổi cộng thêm: điền trường `subtitle` có sẵn của việc `MEDICATION` ở trang chủ bằng liều ("1 gói"). Hoàn tác dùng API check-in với `PENDING`; máy chủ đã hỗ trợ và trả lại số lượng trong tủ thuốc.

**Tự đối chiếu:** mỗi lần đối chiếu tạo bản nháp mới thay bản cũ (`replacesDraftId`). Kết quả của lần cũ về muộn thì bỏ qua. Không gọi khi người dùng đang gõ.

**Chia đợt, mỗi đợt một PR**

| Đợt | Nội dung | Kiểm |
| --- | --- | --- |
| 1 | Trang chủ và Lịch uống thuốc (mục 1, 4) | Jest, backend, emulator |
| 2 | Quét đơn và Tái khám (mục 2, 3) | Jest, emulator, gồm mất trả lời và chữ 200% |
| 3 | Đặt khám, Tư vấn, Đăng ký, Bác sĩ (mục 5–8) | Jest, emulator cả USER và DOCTOR |

## 5. Xong khi

- Đếm lại trên emulator đạt số chạm ở mục 1.
- tsc, lint, Jest đạt; đợt 1 thêm `mvnw test`.
- Ảnh chụp ở chữ 100% và 200% khớp mockup.

## 6. Quyết định của Claude, chờ Kiệt xem

- "Đánh dấu cả buổi" không có trong 5 mục ban đầu. Thêm vì sáng thường có nhiều thuốc cùng giờ.
- Đặt khám không tự chọn ngày và giờ, tránh gửi nhầm lịch.
- Admin và cộng đồng để ngoài.
