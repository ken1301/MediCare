# Mô hình OCR của nhóm trên Android, 2027-01-02

Mô hình vòng 3 (`ocr-vaipe-finetune-2027-01-02.md`) chạy trong app bằng ONNX Runtime 1.32.0, không cần mạng. Công tắc `RN_FEATURE_OCR_GROUP_MODEL_ENABLED`, **mặc định tắt**: app vẫn đọc bằng ML Kit.

Cách chạy: bộ phát hiện chữ PP-OCRv5_mobile_det tìm dòng, nắn thẳng từng dòng, mô hình của nhóm đọc chữ, rồi ghép dòng theo độ nghiêng của trang. Lỗi khi chạy hoặc không thấy dòng nào thì chuyển sang ML Kit.

Đo trên emulator x86_64, 4 nhân, cùng mã Kotlin với app. **Chưa đo trên điện thoại thật và chưa thử ảnh camera.**

## Kết quả đọc

80 đơn giả mới (164 thuốc), dựng sau khi khóa mô hình. Phông và tên thuốc lấy từ cùng danh sách với bộ 80 đơn trước, không có khi học. Trong ngoặc là khoảng tin cậy 95% của nhóm trừ ML Kit (điểm phần trăm).

| Chỉ số | Ảnh rõ: nhóm | Ảnh rõ: ML Kit | Ảnh chụp: nhóm | Ảnh chụp: ML Kit |
| --- | --- | --- | --- | --- |
| Tên thuốc | 97,6% (−1..+8) | 94,5% | 84,8% (+5..+18) | 73,8% |
| Liều | 100% (+4..+15) | 90,9% | 88,4% (+7..+22) | 74,4% |
| Số lần | 100% (+6..+16) | 89,6% | 88,4% (+7..+20) | 75,6% |
| Đúng cả ba | **97,6%** (+12..+26) | 79,3% | **84,8%** (+12..+27) | 65,9% |
| Từ: F1 | 95,0% | 90,3% | 91,2% | 82,5% |

Cột ML Kit dùng cách ghép dòng cũ, là thứ app có trước thay đổi này.

Trên 80 ảnh chụp của bộ trước, bản Android đúng cả ba 84,1%, bản máy tính 81,7%.

## Ghép dòng theo độ nghiêng

Với ML Kit, 47/80 ảnh chụp được xếp lại dòng; số đơn có tuổi dính vào dòng thuốc giảm từ 5 xuống 0. Điểm "đúng cả ba" gần như không đổi: 65,9% lên 66,5% (−1,8..+2,6). Nhiều đơn hỏng vì lý do khác: mất dấu chấm sau số thứ tự ("1 Aldactone 25mg") nên bộ tách đơn không nhận ra thuốc.

## Thời gian

| | Nhóm | ML Kit |
| --- | --- | --- |
| Ảnh khoảng 1200 px, trung vị (lâu nhất) | 0,41 s (1,3 s) | 0,17 s |
| Ảnh 4000 px, trung vị (lâu nhất), 6 ảnh | 1,0 s (4,1 s) | 0,61 s |
| Nạp mô hình, mỗi lần quét | 3,2 s ở lần đo nguội | |

Quét một ảnh trong app, tính cả nạp mô hình: 2,8 s. Mục tiêu là 5 s.

## Dung lượng

Với điện thoại arm64: thư viện ONNX Runtime 34,6 MB (nén còn 13,1 MB) và hai mô hình 11,9 MB (nén còn 11,1 MB). Tổng khoảng 46 MB khi cài, khoảng 24 MB khi tải. Phần này có trong APK kể cả khi công tắc tắt.

## Còn lại trước khi đổi mặc định

- Tốc độ và bộ nhớ trên điện thoại thật.
- Ảnh camera thật.
- Giấy phép bộ dữ liệu VAIPE-P chưa rõ; cần rà trước khi phát hành ngoài đồ án.

## Bổ sung: số thứ tự mất dấu chấm

Bộ tách đơn giờ nhận "2 Galvus 50mg" là thuốc thứ hai khi số nối tiếp thuốc trước và sau số là tên kèm hàm lượng. Trước đó thuốc này bị bỏ qua, hoặc bị gộp vào hướng dẫn của thuốc trước mà không có cảnh báo.

Ảnh chụp, đúng cả tên, liều và số lần:

| Bộ đơn | Trước | Sau | Chênh, KTC 95% |
| --- | --- | --- | --- |
| 80 đơn trên, ML Kit đã ghép dòng theo độ nghiêng | 66,5% | 77,4% | +4,8..+18,5 |
| 80 đơn trên, mô hình của nhóm | 84,8% | 92,1% | +2,5..+13,1 |
| 80 đơn mới (162 thuốc), mô hình của nhóm, chạy trên máy tính | 80,2% | **92,0%** | +4,6..+19,9 |

Cách sửa dựa trên lỗi của bộ 80 đơn cũ; bộ mới dựng sau khi sửa. Ảnh rõ không đổi. Không đơn nào kém đi.
