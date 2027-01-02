# Mô hình OCR của nhóm: sửa quy tắc chọn mô hình, 2027-01-02

Tiếp theo `ocr-vaipe-vs-mlkit-2026-12-25.md`, cùng dữ liệu và cách chấm. Đo ngoài app, không huấn luyện lại. App vẫn dùng ML Kit.

## Thay đổi

Trước đây dòng có rộng/cao ≥ 10 luôn đọc bằng bản wide. Trên tập kiểm định, bản wide kém hẳn ở dòng 26–40 ký tự (đúng 29% so với 88% của bản thường, mẫu 160 dòng). Bản thường chỉ xuất được tối đa 40 ký tự nên không đọc nổi dòng dài hơn.

Quy tắc mới: dòng có rộng/cao ≥ 10 được đọc bằng cả hai, và chỉ lấy bản wide khi nó ra **hơn 40 ký tự**. Ngưỡng 40 chọn trên 774 dòng kiểm định trong 5 mức (34–42), rồi mới chấm tập test.

## Tập test, từng dòng (6.159 dòng)

| Chỉ số | Quy tắc cũ | Quy tắc mới |
| --- | --- | --- |
| Đúng hoàn toàn | 88,75% | **90,37%** |
| Lỗi ký tự | 7,12% | 6,99% |
| Tên thuốc đúng, bỏ qua dấu cách | 79,71% | **94,03%** |
| Cách dùng đúng, bỏ qua dấu cách | 97,55% | 97,87% |
| Dòng 26–40 ký tự đúng hoàn toàn | 43,62% | **76,85%** |
| Dòng trên 40 ký tự đúng hoàn toàn | 45,85% | 45,85% |

## Tập test, cả trang (176 đơn)

| Chỉ số | Quy tắc cũ | Quy tắc mới | ML Kit | Mới trừ ML Kit, KTC 95% |
| --- | --- | --- | --- | --- |
| Tên thuốc nguyên vẹn | 79,95% | **85,68%** | 68,97% | +11,1 đến +22,2 điểm |
| Cách dùng nguyên vẹn | 85,76% | **89,20%** | 78,56% | +6,5 đến +14,9 điểm |
| Số lượng nguyên vẹn | 100% | **100%** | 86,87% | +9,9 đến +16,7 điểm |
| Từ: precision | 75,34% | 76,33% | **79,58%** | −4,9 đến −1,7 điểm |
| Từ: recall | 80,63% | 81,54% | **86,20%** | −6,7 đến −2,7 điểm |
| Từ: F1 | 77,89% | 78,85% | **82,76%** | −5,7 đến −2,2 điểm |

Ba loại dòng app cần để lập lịch thuốc đều tốt hơn ML Kit. F1 cả trang vẫn kém, nên **chưa đạt điều kiện thay ML Kit**.

## Đã thử thêm, chỉ trên tập kiểm định (30 đơn)

- Cắt dòng dài thành đoạn rồi đọc bằng bản thường: kém hơn ở mọi độ dài đoạn đã thử. Mô hình đọc sai khi độ nén ngang khác lúc học.
- Đổi lề khung cắt: F1 từ 77,5% tới 82,8%. Mô hình nhạy với vị trí cắt.
- Đọc 7 lần với khung khác nhau rồi lấy kết quả đồng thuận: F1 82,1% → 83,6%, nhưng tốn khoảng 7 lần thời gian. Chưa chấm trên tập test.

## Còn yếu

- Dòng trên 40 ký tự, chủ yếu là chẩn đoán.
- Dòng ngắn cắt bởi bộ phát hiện chữ bị lặp hoặc rơi chữ ("Chiu 2 viên", "MmHgHg").

Cả hai là do mô hình chỉ học trên khung cắt theo nhãn với một kiểu nén, nên cần huấn luyện thêm với khung lệch và nhiều tỉ lệ.

## Giới hạn

Các giới hạn của lần đo trước vẫn còn: một nguồn đơn in duy nhất, và phần lớn nội dung tập test trùng mẫu với tập học. Chưa đo thời gian trên Android.
