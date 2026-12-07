# Đối chiếu app với mockup · 07/12/2026

Nhánh `ui/redesign`, Android emulator API 36.1 (`medicare_audit_361`), backend RN-local V46, tài khoản fixture `@rn-local.example.test`.
Mockup: https://claude.ai/artifact/C8Vvc2usUh4Kdi37SJpW7N (7 màn).

## Chỗ lệch tìm thấy

| # | Vai trò · Màn | Mockup | App trước khi sửa | Trạng thái |
| --- | --- | --- | --- | --- |
| 1 | DOCTOR · Tab bar | Hàng đợi · Lịch làm việc · Tư vấn · Tài khoản | Dùng tab của USER (Sức khỏe, Khám bệnh, Cộng đồng) | Đã sửa (f8059981) |
| 2 | ADMIN · Tab bar | Nền trắng như USER, tab "Kiểm duyệt" | Nền xanh đậm, tab "Báo cáo" | Đã sửa (41d6fd6a) |
| 3 | USER · Trang chủ | Tiêu đề "Hôm nay của <tên>", "Việc hôm nay · Xem lịch", thẻ "Yêu cầu khám gần nhất", lối tắt Thuốc · Tiêm chủng · Tăng trưởng · Hỏi AI | "Hôm nay", "Lịch chăm sóc" kiểu hai nút Hôm nay/Ngày mai, link trơn "Xem yêu cầu đã gửi", lối tắt Lịch thuốc · Lịch hẹn · Tiêm chủng · Hỏi đáp | Đã sửa (1b91b484) |
| 4 | USER · Sức khỏe | Thẻ người (tuổi · giới tính · Sửa) + chỉ số + dị ứng, "Thuốc đang dùng", quét đơn thuốc, thẻ Tiêm chủng (x/y) và Tăng trưởng | Có chỉ số và 4 ô lối tắt; dị ứng "Không có" vẫn tô đỏ | Đã sửa. Nút quét đơn thuốc chưa thêm vì OCR còn tắt (bước 4). |
| 5 | USER · Đặt khám | Một banner "Khám cho … · người liên hệ … · Đổi", chọn Hình thức, chọn ngày + giờ, thanh tóm tắt cố định + "Gửi yêu cầu" | Hai banner trùng nhau, không có Hình thức, giờ là ô chữ tự do | Đã sửa. Không ghi "Giờ trống" hay "Bước 2/3" vì backend chưa có lịch trống và luồng không có bước 3: nhãn là "Giờ mong muốn", bác sĩ xác nhận giờ thật. |
| 6 | USER · Hội nhóm | Header gọn (tên, số thành viên, nút icon chat/thành viên), nút nổi "Viết bài", thẻ bài có nhãn trạng thái | Header lớn có mô tả và ba nút to; tag hiện chuỗi thô "a,b" | Đã sửa. Dòng "Có người kiểm duyệt" chưa hiện vì API nhóm chưa trả cờ này. |
| 7 | USER · Chọn người | Mỗi người có dòng phụ (tuổi · quyền), hai nút Tạo gia đình / Tham gia bằng mã, ghi chú quản lý ở Tài khoản | Một nút "Tạo, tham gia hoặc quản lý gia đình" | Đã sửa. Dòng phụ ghi quyền, chưa ghi tuổi vì API thành viên không trả ngày sinh. |
| 8 | DOCTOR · Trang chủ | Hàng đợi khám: 3 số liệu, "Cần phản hồi" với khung thông tin gom, "Hôm nay" | Màn chào cũ + lối vào hàng đợi | Đã sửa (f8059981) |
| 9 | DOCTOR · Thẻ hàng đợi | Thông tin gom vào một khung nhãn–giá trị | Các dòng rời | Đã sửa (f8059981) |
| 10 | ADMIN · Kiểm duyệt | Tiêu đề trong header, chip lọc có số đếm, gợi ý sắp xếp, thẻ có trích dẫn + chip lý do × n, nút Bỏ qua / Gỡ nội dung | Hai lớp header, nút lọc dạng ô | Đã sửa (41d6fd6a) |

## Ghi chú dữ liệu fixture

- Seed dùng chữ không dấu ("Khong co", "Me va Be MediCare"). Nên sửa trong seeder để demo đẹp hơn; chưa đụng trong lượt này.
- Fixture không có báo cáo chờ xử lý; cần tạo một báo cáo bằng USER để xem thẻ kiểm duyệt.

## Dữ liệu tạo thêm khi kiểm tra (chỉ trên stack local)

- Báo cáo bài viết 1 (family@, "Thông tin sai lệch") để xem thẻ kiểm duyệt.
- Yêu cầu khám #10: patient@ → bác sĩ nhi cho Be Na, tư vấn trực tuyến.
- Be Na: thuốc "Siro ho Prospan", một mũi Sởi - Quai bị - Rubella, một số đo tăng trưởng 30/11.
