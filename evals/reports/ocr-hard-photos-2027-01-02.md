# Mô hình OCR của nhóm trên ảnh khó, 2027-01-02

Vòng huấn luyện 4 nhắm vào ảnh chụp khó: rung tay, mất nét, chữ nhỏ, thiếu sáng, bóng đổ, lóa, giấy nhăn, nghiêng nhiều, mực nhạt, con dấu và chữ ký đè lên chữ. **Mọi ảnh khó ở đây do máy dựng; chưa có ảnh chụp bằng điện thoại.**

## Cách làm

- Trước khi học, đo trên 80 đơn giả khó (227 thuốc). Cho sẵn vị trí dòng cũng không khá hơn, nên phần cần học thêm là bước đọc chữ, không phải bước tìm dòng.
- Học tiếp từ mô hình vòng 3: 10.000 bước, tốc độ học 2e-4. Khoảng 45% dòng chữ tự tạo và 20% dòng VAIPE được làm khó. Mã làm khó khi học viết riêng ở mức từng dòng, không dùng lại mã dựng ảnh kiểm tra.
- Chọn bước theo một công thức đặt trước khi học, tính trên các bộ phát triển. Bước được chọn là bước cuối, 10.000.
- Bộ kiểm tra cuối dựng và khóa bằng mã băm trước khi học: 156 đơn, 436 thuốc, 24 tên thuốc không có trong dữ liệu học. Một nửa số đơn dùng phông chưa từng dùng ở bộ nào. Có ba kiểu khó không có khi học: chụp màn hình, bản photocopy, hai lỗi chồng nhau. Chấm một lần, sau khi chốt mô hình.

## Bộ kiểm tra cuối

Đúng cả tên, liều và số lần, %. Cột "Vòng 4" và "ML Kit" chạy bằng mã của app trên emulator; cột "Vòng 3" chạy trên máy tính. Vòng 4 trên máy tính đạt 77,8%.

| Kiểu ảnh | Vòng 4 | Vòng 3 | ML Kit |
| --- | --- | --- | --- |
| Mất nét | 71,4 | 62,9 | 20,0 |
| Rung tay | 32,4 | 2,9 | 2,9 |
| Thiếu sáng | 78,8 | 72,7 | 42,4 |
| Bóng đổ | 67,7 | 77,4 | 45,2 |
| Lóa | 86,1 | 94,4 | 63,9 |
| Giấy nhăn | 94,3 | 94,3 | 71,4 |
| Nghiêng nhiều | 85,3 | 94,1 | 82,4 |
| Mực nhạt | 91,2 | 85,3 | 76,5 |
| Chữ nhỏ | 69,7 | 45,5 | 18,2 |
| Con dấu, chữ ký | 80,0 | 60,0 | 53,3 |
| Chụp màn hình (không có khi học) | 63,6 | 36,4 | 36,4 |
| Photocopy (không có khi học) | 100,0 | 96,7 | 80,0 |
| Hai lỗi chồng nhau (không có khi học) | 76,3 | 68,4 | 39,5 |
| **Tất cả** | **76,6** | 68,6 | 48,4 |

- Vòng 4 trừ ML Kit: +28,2 điểm (KTC 95% +22,0..+34,8).
- Vòng 4 trừ vòng 3: +8,0 điểm (+3,3..+13,0).
- Mỗi kiểu chỉ có 12 đơn, khoảng 30 thuốc, nên chênh lệch vài điểm ở một dòng không có ý nghĩa. Ở bóng đổ, lóa và nghiêng, vòng 4 thấp hơn vòng 3; chưa rõ là giảm thật hay do mẫu nhỏ.
- Trong các đơn tách đúng số thuốc, vòng 4 đọc ra một liều hoặc số lần **sai** ở 1,1% số thuốc, ML Kit 0,2%. Phần sai còn lại là sai tên hoặc để trống. Người dùng vẫn phải rà từng thuốc trước khi lưu.

## Ảnh thường

160 đơn của hai bộ trước (`hold2`, `hold3`), trên máy tính, đúng cả ba:

| | Vòng 4 | Vòng 3 |
| --- | --- | --- |
| Ảnh rõ | 96,6 | 96,6 |
| Ảnh chụp nhẹ | 92,3 | 90,5 |

Chênh chung +0,9 (−0,8..+2,7): không kém đi. F1 theo từ giảm nhẹ, 93,1 xuống 92,4.

Tập test VAIPE-P, 176 đơn, lần chấm thứ tư: tên thuốc 100%, cách dùng 99,67% (vòng 3: 99,84%), số lượng 100%, F1 93,06 (vòng 3: 92,19; ML Kit: 82,76).

## Thời gian trên emulator

Trung vị 0,47 giây một ảnh, lâu nhất 2,1 giây. Dung lượng mô hình không đổi.

## Còn lại

- Ảnh chụp thật từ điện thoại.
- Ảnh rung tay vẫn đúng chưa tới một phần ba. App nên nhắc chụp lại khi ảnh mờ.
- Công tắc `RN_FEATURE_OCR_GROUP_MODEL_ENABLED` vẫn mặc định tắt.
