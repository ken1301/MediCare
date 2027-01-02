# Mô hình OCR của nhóm học thêm từ ảnh chụp thật, 2027-01-02

Vòng huấn luyện 5 thêm dòng chữ cắt từ ảnh chụp thật, thay cho phần lớn ảnh do máy dựng. **Chưa có ảnh chụp đơn thuốc thật nào trong phép đo này**: ảnh thật ở đây là trang in tiếng Anh và biển hiệu, thông báo tiếng Việt; đơn thuốc vẫn là đơn giả do máy dựng.

## Vì sao

- 120 ảnh VAIPE-P lấy ngẫu nhiên ở mỗi tập học và kiểm tra đều là trang sạch như xuất từ máy tính, không phải ảnh chụp. Bốn vòng trước chưa từng học một ảnh chụp nào.
- Đo trên ảnh chụp thật, mô hình vòng 4 đọc đúng trọn vẹn 12,3% số dòng B-MOD và 14,6% số dòng VinText (phần phát triển).
- Bảng chữ cũ thiếu 53 ký tự, trong đó có `Ờ Ả Ậ Ớ Ể Ử W`, nên mô hình không thể viết ra chúng.

## Dữ liệu

| Bộ | Dùng để học | Để riêng để chấm | Điều khoản |
| --- | --- | --- | --- |
| [B-MOD](https://pero.fit.vutbr.cz/brno_mobile_ocr_dataset), trang in chụp bằng 23 loại điện thoại | 18.439 dòng ở giai đoạn 1, 120.000 dòng ở giai đoạn 2 | 841 dòng, 476 ảnh trang | Trang dự án: chỉ nghiên cứu phi thương mại. Zenodo: CC BY 4.0. Theo bản chặt hơn |
| [VinText](https://github.com/VinAIResearch/dict-guided), ảnh cảnh có chữ Việt | 10.392 dòng | 900 dòng lấy ngẫu nhiên từ 4.338 dòng của tập `unseen_test` | Chỉ nghiên cứu, giáo dục; không phân phối lại |

- Ảnh không nằm trong repo. **Mô hình học từ hai bộ này nên chỉ dùng cho nghiên cứu, học tập.** Phát hành thương mại thì phải xem lại.
- Chia theo cách chia của tác giả; không trang B-MOD nào nằm ở cả hai phía.
- Nhóm "hard" của B-MOD không được đưa vào học: phần lớn mắt người không đọc được, học vào dễ khiến mô hình đoán bừa.

## Cách làm

- Học tiếp từ vòng 4: 14.000 bước (2,5e-4), rồi 14.000 bước (2e-4). Mỗi lô gồm 40% dòng ảnh thật, 30% dòng tự tạo, 30% dòng VAIPE.
- Chọn mốc theo một công thức đặt trước, tính trên các bộ phát triển: bước 10.000 của giai đoạn 2.
- Các tập để riêng chấm một lần, sau khi chốt mô hình.

## Ảnh chụp thật, phần để riêng

Tỉ lệ dòng đúng trọn vẹn (bỏ qua khoảng trắng), %. Trong ngoặc là tỉ lệ ký tự sai.

| | Vòng 5 | Vòng 4 | ML Kit |
| --- | --- | --- | --- |
| B-MOD, dễ (500) | **87,0** (0,4) | 19,0 (10,2) | 50,8 (10,8) |
| B-MOD, vừa (288) | **22,9** (10,4) | 2,8 (41,3) | 7,3 (57,9) |
| B-MOD, khó (53) | 1,9 (44,6) | 1,9 (76,1) | 0,0 (97,8) |
| VinText, tiếng Việt (900) | **55,3** (12,4) | 18,2 (44,5) | 28,8 (28,1) |

- Vòng 5 trừ ML Kit: dễ +36,2 (KTC 95% +31,6..+40,6), vừa +15,6 (+11,1..+20,1), VinText +26,6 (+23,2..+30,3).
- So sánh này có lợi cho mô hình của nhóm: nó đã học ảnh cùng loại, và ML Kit được làm cho cả trang chứ không phải từng dòng cắt sẵn. ML Kit được đọc ở hai cỡ ảnh và lấy cỡ tốt hơn.
- Ở các dòng có chữ số, vòng 5 đọc ra số sai ở 10,9%, ML Kit 12,5%. ML Kit để trống 22,9% số dòng, vòng 5 chỉ 0,5%: khi ảnh quá mờ, mô hình của nhóm vẫn đưa ra một kết quả có thể sai.

## Đơn giả khó, bộ mới

156 đơn, 424 thuốc, sinh bằng hạt giống mới với 19 tên thuốc không có trong dữ liệu học. Đúng cả tên, liều và số lần, %. Cột "Vòng 5" và "ML Kit" chạy bằng mã của app trên emulator; "Vòng 4" chạy trên máy tính (vòng 5 trên máy tính đạt 87,0).

| Kiểu ảnh | Vòng 5 | Vòng 4 | ML Kit |
| --- | --- | --- | --- |
| Mất nét | 73,0 | 78,4 | 21,6 |
| Rung tay | 61,3 | 51,6 | 9,7 |
| Thiếu sáng | 88,2 | 85,3 | 23,5 |
| Bóng đổ | 100,0 | 90,6 | 68,8 |
| Lóa | 100,0 | 97,1 | 67,6 |
| Giấy nhăn | 100,0 | 96,9 | 71,9 |
| Nghiêng nhiều | 96,9 | 100,0 | 93,8 |
| Mực nhạt | 96,3 | 88,9 | 70,4 |
| Chữ nhỏ | 75,0 | 66,7 | 25,0 |
| Con dấu, chữ ký | 59,4 | 59,4 | 50,0 |
| Chụp màn hình | 100,0 | 81,1 | 73,0 |
| Photocopy | 93,5 | 90,3 | 74,2 |
| Hai lỗi chồng nhau | 62,1 | 72,4 | 24,1 |
| **Tất cả** | **85,1** | 81,4 | 51,4 |

- Vòng 5 trừ ML Kit: +33,7 (+27,4..+39,9). So trên cùng máy tính, vòng 5 trừ vòng 4: +5,7 (+2,4..+9,3).
- Đọc ra liều hoặc số lần sai: vòng 5 0,0%, ML Kit 0,0%, vòng 4 0,7%.
- Mỗi kiểu chỉ khoảng 30 thuốc, chênh vài điểm ở một dòng không có ý nghĩa.
- Trung vị 0,40 giây một ảnh trên emulator, lâu nhất 2,4 giây; ML Kit 0,15 giây.

## Không quên phần cũ

Các bộ này đã được chấm ở những vòng trước (VAIPE-P test: lần thứ năm), nên chỉ dùng để xem mô hình có kém đi không.

| | Vòng 5 | Vòng 4 |
| --- | --- | --- |
| Đơn giả thường, ảnh rõ (`hold2`, `hold3`, trên máy tính) | 99,4 | 96,6 |
| Đơn giả thường, ảnh chụp nhẹ | 96,9 | 92,3 |
| VAIPE-P test: tên thuốc | 99,76 | 100,0 |
| VAIPE-P test: cách dùng | 99,35 | 99,67 |
| VAIPE-P test: số lượng | 100,0 | 100,0 |
| VAIPE-P test: F1 theo từ | 92,67 | 93,06 |

Chẩn đoán trên VAIPE-P giảm từ 60,8% xuống 56,5% số dòng đúng; app không dùng dòng này.

## Sửa kèm trong app

Đơn in `SL: 34 viên` ở dòng riêng dưới tên thuốc làm app tưởng là một liều và để trống liều. Trên nguyên văn 22 đơn giả mới (79 thuốc), số thuốc đọc đủ tăng từ 79,7% lên 100%.

## Thay ML Kit trong app

Theo quyết định của Kiệt ngày 02/01/2027, app Android chỉ còn đọc đơn bằng mô hình này. Thư viện ML Kit, công tắc `RN_FEATURE_OCR_GROUP_MODEL_ENABLED` và đường dự phòng đã gỡ. Mô hình không chạy được thì app báo lỗi và người dùng nhập tay.

- **Ngưỡng nhắc chụp lại** đổi từ 0,60 sang 0,94. Mô hình này hiếm khi tự chấm dưới 0,8, nên ngưỡng cũ không bao giờ báo. Chọn trên `harddev`: 0,94 báo được 59% số đơn đọc hỏng (dưới nửa số thuốc đúng) và không báo nhầm đơn nào đọc đúng hết. Trên 156 đơn khó mới là 64% (7/11) và 0%. Khoảng một phần ba đơn đọc hỏng vẫn lọt, nên bước người dùng rà lại là bắt buộc.
- **Trên emulator**, bản dựng mới: đơn giấy nhăn 4 thuốc đúng hết; ảnh rung hiện cảnh báo chụp lại; đơn quá tối đọc được 2 thuốc nhưng một tên dính thêm chữ "120vên", app đánh dấu cần kiểm tra; ảnh trống, tệp hỏng và ảnh từ camera ảo đều báo đúng lỗi. Mỗi lần đọc 0,7–1,6 giây, tính cả nạp mô hình.

## Còn lại

- Ảnh chụp đơn thuốc thật từ điện thoại: 30 đơn giả (105 thuốc) đã soạn để in và chụp.
- Thời gian đọc và bộ nhớ trên điện thoại thật.
